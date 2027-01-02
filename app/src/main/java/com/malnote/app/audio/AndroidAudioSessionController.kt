package com.malnote.app.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.SystemClock
import com.malnote.app.domain.AudioSessionController
import com.malnote.app.domain.AudioSessionPhase
import com.malnote.app.domain.AudioSessionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Crash-safe 16kHz mono PCM WAV recorder built on `AudioRecord`:
 * - Periodically patches the 44-byte RIFF/data header every ~4s so a crash at minute 55
 *   still leaves a valid, playable recording.
 * - Emits ~0.5s float PCM chunks on [pcmChunks] for real-time captions & progressive SenseVoice ASR.
 * - Requests AudioFocus and auto-pauses cleanly on incoming calls / focus loss.
 */
class AndroidAudioSessionController(context: Context) : AudioSessionController {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(AudioSessionState())
    override val state: StateFlow<AudioSessionState> = _state.asStateFlow()

    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    private val _waveformHistory = MutableStateFlow(List(WAVEFORM_BARS) { 0.08f })
    val waveformHistory: StateFlow<List<Float>> = _waveformHistory.asStateFlow()

    private val _playbackDurationMs = MutableStateFlow(0L)
    val playbackDurationMs: StateFlow<Long> = _playbackDurationMs.asStateFlow()

    private val _isPlaybackPaused = MutableStateFlow(false)
    val isPlaybackPaused: StateFlow<Boolean> = _isPlaybackPaused.asStateFlow()

    private val _pcmChunks = MutableSharedFlow<FloatArray>(
        replay = 0,
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val pcmChunks: SharedFlow<FloatArray> = _pcmChunks.asSharedFlow()

    @Volatile
    private var isRecordingLoopActive = false

    @Volatile
    private var isPausedFlag = false

    private var audioRecord: AudioRecord? = null
    private var recordingFile: File? = null
    private var recordJob: Job? = null
    private var meterJob: Job? = null
    private var segmentStartMs: Long = 0L
    private var accumulatedMs: Long = 0L

    @Volatile
    private var latestRmsAmp: Float = 0f

    private var focusRequest: AudioFocusRequest? = null
    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
            if (_state.value.phase == AudioSessionPhase.RECORDING && _state.value.activeNoteId == null) {
                pauseRecording()
            }
        }
    }

    private var player: MediaPlayer? = null
    private var playbackJob: Job? = null

    @SuppressLint("MissingPermission")
    override suspend fun startRecording(): Result<String> {
        return runCatching {
            stopPlayback()
            stopAndReleaseRecorderSync()

            val minBuf = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            require(minBuf > 0) { "마이크 버퍼를 초기화할 수 없어요." }
            val bufferBytes = maxOf(minBuf * 4, SAMPLE_RATE * 2) // >= 1s buffer

            val ar = createAudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, bufferBytes)
                ?: createAudioRecord(MediaRecorder.AudioSource.MIC, bufferBytes)
                ?: error("마이크를 초기화하지 못했어요")

            val dir = File(appContext.filesDir, "recordings").apply { mkdirs() }
            val outFile = File(dir, "malnote_${System.currentTimeMillis()}.wav")
            writeWavHeader(outFile, 0L)

            requestAudioFocus()
            ar.startRecording()
            audioRecord = ar
            recordingFile = outFile
            accumulatedMs = 0L
            segmentStartMs = SystemClock.elapsedRealtime()
            latestRmsAmp = 0f
            isPausedFlag = false
            isRecordingLoopActive = true
            _amplitude.value = 0f
            _waveformHistory.value = List(WAVEFORM_BARS) { 0.08f }

            RecordingForegroundService.start(appContext)
            _state.value = AudioSessionState(
                phase = AudioSessionPhase.RECORDING,
                elapsedMs = 0L,
                activeAudioPath = outFile.absolutePath
            )
            startRecordingIoLoop(ar, outFile)
            startMeterLoop()
            outFile.absolutePath
        }.onFailure { err ->
            abandonAudioFocus()
            RecordingForegroundService.stop(appContext)
            releaseAudioRecordOnly()
            _state.value = AudioSessionState(
                phase = AudioSessionPhase.ERROR,
                errorMessage = "마이크를 시작하지 못했어요: ${err.message ?: "권한을 확인해 주세요"}"
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun createAudioRecord(source: Int, bufferBytes: Int): AudioRecord? {
        return runCatching {
            val ar = AudioRecord(
                source,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferBytes
            )
            if (ar.state == AudioRecord.STATE_INITIALIZED) {
                ar
            } else {
                ar.release()
                null
            }
        }.getOrNull()
    }

    private fun startRecordingIoLoop(ar: AudioRecord, outFile: File) {
        recordJob?.cancel()
        recordJob = scope.launch(Dispatchers.IO) {
            val readShorts = ShortArray(READ_SAMPLES)
            val byteBuf = ByteBuffer.allocate(READ_SAMPLES * 2).order(ByteOrder.LITTLE_ENDIAN)
            val emitAccum = FloatArray(EMIT_SAMPLES)
            var emitCursor = 0
            var totalDataBytes = 0L
            var lastHeaderPatchBytes = 0L

            var raf: RandomAccessFile? = null
            try {
                raf = RandomAccessFile(outFile, "rw").apply {
                    seek(WAV_HEADER_SIZE.toLong())
                }
                while (isRecordingLoopActive && isActive) {
                    if (isPausedFlag) {
                        delay(40L)
                        continue
                    }
                    val n = ar.read(readShorts, 0, readShorts.size)
                    if (n <= 0) {
                        delay(15L)
                        continue
                    }

                    byteBuf.clear()
                    var maxAbs = 0f
                    for (i in 0 until n) {
                        val s = readShorts[i]
                        byteBuf.putShort(s)
                        val f = s / 32768f
                        val a = abs(f)
                        if (a > maxAbs) maxAbs = a
                        emitAccum[emitCursor++] = f
                        if (emitCursor == emitAccum.size) {
                            _pcmChunks.tryEmit(emitAccum.copyOf())
                            emitCursor = 0
                        }
                    }
                    latestRmsAmp = sqrt(maxAbs.coerceIn(0f, 1f)).coerceIn(0.06f, 1f)

                    val bytesLen = n * 2
                    raf.write(byteBuf.array(), 0, bytesLen)
                    totalDataBytes += bytesLen

                    if (totalDataBytes - lastHeaderPatchBytes >= HEADER_PATCH_INTERVAL_BYTES) {
                        patchWavHeader(raf, totalDataBytes)
                        lastHeaderPatchBytes = totalDataBytes
                    }
                }

                // Emit any remaining tail PCM >= 0.1s
                if (emitCursor >= SAMPLE_RATE / 10) {
                    _pcmChunks.tryEmit(emitAccum.copyOf(emitCursor))
                }
                patchWavHeader(raf, totalDataBytes)
            } finally {
                runCatching { raf?.close() }
            }
        }
    }

    fun pauseRecording() {
        val ar = audioRecord ?: return
        if (_state.value.phase != AudioSessionPhase.RECORDING) return
        runCatching {
            isPausedFlag = true
            ar.stop()
            accumulatedMs += SystemClock.elapsedRealtime() - segmentStartMs
            latestRmsAmp = 0f
            _amplitude.value = 0f
            _state.value = _state.value.copy(
                phase = AudioSessionPhase.PAUSED,
                elapsedMs = accumulatedMs
            )
        }
    }

    fun resumeRecording() {
        val ar = audioRecord ?: return
        if (_state.value.phase != AudioSessionPhase.PAUSED) return
        runCatching {
            requestAudioFocus()
            ar.startRecording()
            segmentStartMs = SystemClock.elapsedRealtime()
            isPausedFlag = false
            _state.value = _state.value.copy(phase = AudioSessionPhase.RECORDING)
        }
    }

    fun discardRecording() {
        val pathToDelete = recordingFile?.absolutePath
        scope.launch {
            stopAndReleaseRecorderSync()
            if (pathToDelete != null) {
                withContext(Dispatchers.IO) { runCatching { File(pathToDelete).delete() } }
            }
            recordingFile = null
            accumulatedMs = 0L
            _amplitude.value = 0f
            _waveformHistory.value = List(WAVEFORM_BARS) { 0.08f }
            _state.value = AudioSessionState(phase = AudioSessionPhase.IDLE)
        }
    }

    override suspend fun stopRecording(): Result<Pair<String, Long>> {
        val file = recordingFile ?: return Result.failure(IllegalStateException("진행 중인 녹음이 없어요."))
        val finalDuration = if (_state.value.phase == AudioSessionPhase.RECORDING) {
            accumulatedMs + (SystemClock.elapsedRealtime() - segmentStartMs)
        } else {
            accumulatedMs
        }.coerceAtLeast(0L)

        stopAndReleaseRecorderSync()
        recordingFile = null
        accumulatedMs = 0L
        _amplitude.value = 0f
        _waveformHistory.value = List(WAVEFORM_BARS) { 0.08f }
        _state.value = AudioSessionState(phase = AudioSessionPhase.IDLE)

        return if (file.exists() && file.length() > WAV_HEADER_SIZE) {
            Result.success(Pair(file.absolutePath, finalDuration))
        } else {
            runCatching { file.delete() }
            Result.failure(IllegalStateException("녹음된 데이터가 비어 있어요."))
        }
    }

    private suspend fun stopAndReleaseRecorderSync() {
        meterJob?.cancel()
        meterJob = null
        isRecordingLoopActive = false
        isPausedFlag = false
        runCatching { audioRecord?.stop() }
        val rj = recordJob
        recordJob = null
        withContext(Dispatchers.IO) {
            runCatching { rj?.join() }
        }
        releaseAudioRecordOnly()
        abandonAudioFocus()
        RecordingForegroundService.stop(appContext)
    }

    private fun releaseAudioRecordOnly() {
        runCatching { audioRecord?.release() }
        audioRecord = null
    }

    private fun requestAudioFocus() {
        runCatching {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setOnAudioFocusChangeListener(focusListener)
                .build()
            focusRequest = req
            audioManager.requestAudioFocus(req)
        }
    }

    private fun abandonAudioFocus() {
        runCatching {
            focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        }
        focusRequest = null
    }

    override suspend fun play(noteId: Long, audioPath: String, startMs: Long) {
        val file = File(audioPath)
        if (!file.exists()) {
            _state.value = AudioSessionState(
                phase = AudioSessionPhase.ERROR,
                errorMessage = "녹음 파일을 찾을 수 없어요."
            )
            return
        }
        if (_state.value.phase == AudioSessionPhase.RECORDING ||
            (_state.value.phase == AudioSessionPhase.PAUSED && _state.value.activeNoteId == null)
        ) {
            return
        }

        if (_state.value.activeNoteId == noteId && player != null) {
            runCatching {
                player?.seekTo(startMs.coerceAtLeast(0L).toInt())
                player?.start()
                _isPlaybackPaused.value = false
                _state.value = _state.value.copy(
                    phase = AudioSessionPhase.PLAYING,
                    playbackPositionMs = startMs.coerceAtLeast(0L)
                )
            }
            return
        }

        stopPlayback()
        runCatching {
            val mp = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                if (startMs > 0L) seekTo(startMs.toInt())
                setOnCompletionListener {
                    playbackJob?.cancel()
                    playbackJob = null
                    _isPlaybackPaused.value = false
                    _state.value = _state.value.copy(
                        phase = AudioSessionPhase.IDLE,
                        playbackPositionMs = 0L
                    )
                }
                start()
            }
            player = mp
            _playbackDurationMs.value = mp.duration.toLong().coerceAtLeast(0L)
            _isPlaybackPaused.value = false
            _state.value = AudioSessionState(
                phase = AudioSessionPhase.PLAYING,
                activeNoteId = noteId,
                activeAudioPath = file.absolutePath,
                playbackPositionMs = startMs.coerceAtLeast(0L)
            )
            startPlaybackPoll()
        }.onFailure { err ->
            stopPlayback()
            _state.value = AudioSessionState(
                phase = AudioSessionPhase.ERROR,
                errorMessage = "재생에 실패했어요: ${err.message ?: "파일 오류"}"
            )
        }
    }

    fun togglePausePlayback() {
        val mp = player ?: return
        runCatching {
            if (mp.isPlaying) {
                mp.pause()
                _isPlaybackPaused.value = true
                _state.value = _state.value.copy(
                    phase = AudioSessionPhase.PAUSED,
                    playbackPositionMs = mp.currentPosition.toLong()
                )
            } else {
                mp.start()
                _isPlaybackPaused.value = false
                _state.value = _state.value.copy(phase = AudioSessionPhase.PLAYING)
            }
        }
    }

    override suspend fun seekTo(positionMs: Long) {
        val mp = player ?: return
        val maxDur = _playbackDurationMs.value.coerceAtLeast(0L)
        val target = if (maxDur > 0L) positionMs.coerceIn(0L, maxDur) else positionMs.coerceAtLeast(0L)
        runCatching {
            mp.seekTo(target.toInt())
            _state.value = _state.value.copy(playbackPositionMs = target)
        }
    }

    override suspend fun stopPlayback() {
        playbackJob?.cancel()
        playbackJob = null
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        _isPlaybackPaused.value = false
        _playbackDurationMs.value = 0L
        if (_state.value.phase == AudioSessionPhase.PLAYING || _state.value.activeNoteId != null) {
            _state.value = AudioSessionState(phase = AudioSessionPhase.IDLE)
        }
    }

    fun release() {
        isRecordingLoopActive = false
        meterJob?.cancel()
        recordJob?.cancel()
        playbackJob?.cancel()
        releaseAudioRecordOnly()
        abandonAudioFocus()
        runCatching { player?.release() }
        player = null
        RecordingForegroundService.stop(appContext)
    }

    private fun startMeterLoop() {
        meterJob?.cancel()
        meterJob = scope.launch {
            while (isActive) {
                if (_state.value.phase == AudioSessionPhase.RECORDING) {
                    val norm = latestRmsAmp.coerceIn(0.06f, 1f)
                    _amplitude.value = norm
                    val prev = _waveformHistory.value
                    _waveformHistory.value = prev.drop(1) + norm
                    val elapsed = accumulatedMs + (SystemClock.elapsedRealtime() - segmentStartMs)
                    _state.value = _state.value.copy(elapsedMs = elapsed)
                }
                delay(60L)
            }
        }
    }

    private fun startPlaybackPoll() {
        playbackJob?.cancel()
        playbackJob = scope.launch {
            while (isActive) {
                val mp = player
                if (mp != null && _state.value.phase == AudioSessionPhase.PLAYING) {
                    val pos = runCatching { mp.currentPosition.toLong() }.getOrDefault(_state.value.playbackPositionMs)
                    _state.value = _state.value.copy(playbackPositionMs = pos.coerceAtLeast(0L))
                }
                delay(100L)
            }
        }
    }

    companion object {
        const val SAMPLE_RATE = 16_000
        const val WAVEFORM_BARS = 36
        private const val WAV_HEADER_SIZE = 44
        private const val READ_SAMPLES = 1600          // 100ms
        private const val EMIT_SAMPLES = 8000          // 0.5s chunks for live ASR
        private const val HEADER_PATCH_INTERVAL_BYTES = 128_000L // ~4s of 16kHz 16-bit mono

        internal fun buildWavHeaderBytes(dataBytes: Long, sampleRate: Int = SAMPLE_RATE): ByteArray {
            val byteRate = sampleRate * 2L
            val chunkSize = 36L + dataBytes
            return ByteBuffer.allocate(WAV_HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray(Charsets.US_ASCII))
                putInt(chunkSize.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
                put("WAVE".toByteArray(Charsets.US_ASCII))
                put("fmt ".toByteArray(Charsets.US_ASCII))
                putInt(16) // PCM subchunk size
                putShort(1) // AudioFormat = PCM
                putShort(1) // Mono
                putInt(sampleRate)
                putInt(byteRate.toInt())
                putShort(2) // BlockAlign
                putShort(16) // BitsPerSample
                put("data".toByteArray(Charsets.US_ASCII))
                putInt(dataBytes.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            }.array()
        }

        private fun writeWavHeader(file: File, dataBytes: Long) {
            RandomAccessFile(file, "rw").use { raf ->
                raf.seek(0L)
                raf.write(buildWavHeaderBytes(dataBytes))
            }
        }

        private fun patchWavHeader(raf: RandomAccessFile, dataBytes: Long) {
            val pos = raf.filePointer
            raf.seek(0L)
            raf.write(buildWavHeaderBytes(dataBytes))
            raf.seek(pos)
        }
    }
}
