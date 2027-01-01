package com.malnote.app.audio

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import com.malnote.app.domain.AudioSessionController
import com.malnote.app.domain.AudioSessionPhase
import com.malnote.app.domain.AudioSessionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.sqrt

class AndroidAudioSessionController(context: Context) : AudioSessionController {

    private val appContext = context.applicationContext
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

    private var recorder: MediaRecorder? = null
    private var recordingFile: File? = null
    private var segmentStartMs: Long = 0L
    private var accumulatedMs: Long = 0L
    private var meterJob: Job? = null

    private var player: MediaPlayer? = null
    private var playbackJob: Job? = null

    override suspend fun startRecording(): Result<String> {
        return runCatching {
            stopPlayback()
            releaseRecorder()

            val dir = File(appContext.filesDir, "recordings").apply { mkdirs() }
            val outFile = File(dir, "malnote_${System.currentTimeMillis()}.m4a")
            val mr = createConfiguredRecorder(outFile, MediaRecorder.AudioSource.VOICE_RECOGNITION)
                ?: createConfiguredRecorder(outFile, MediaRecorder.AudioSource.MIC)
                ?: error("마이크를 초기화하지 못했어요")
            mr.start()
            recorder = mr
            recordingFile = outFile
            accumulatedMs = 0L
            segmentStartMs = SystemClock.elapsedRealtime()
            _amplitude.value = 0f
            _waveformHistory.value = List(WAVEFORM_BARS) { 0.08f }

            RecordingForegroundService.start(appContext)
            _state.value = AudioSessionState(
                phase = AudioSessionPhase.RECORDING,
                elapsedMs = 0L,
                activeAudioPath = outFile.absolutePath
            )
            startMeterLoop()
            outFile.absolutePath
        }.onFailure { err ->
            RecordingForegroundService.stop(appContext)
            releaseRecorder()
            _state.value = AudioSessionState(
                phase = AudioSessionPhase.ERROR,
                errorMessage = "마이크를 시작하지 못했어요: ${err.message ?: "권한을 확인해 주세요"}"
            )
        }
    }

    private fun createConfiguredRecorder(outFile: File, audioSource: Int): MediaRecorder? {
        val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(appContext)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        return runCatching {
            mr.apply {
                setAudioSource(audioSource)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(16_000)
                setAudioEncodingBitRate(48_000)
                setOutputFile(outFile.absolutePath)
                prepare()
            }
        }.onFailure {
            runCatching { mr.release() }
        }.getOrNull()
    }

    fun pauseRecording() {
        val mr = recorder ?: return
        if (_state.value.phase != AudioSessionPhase.RECORDING) return
        runCatching {
            mr.pause()
            accumulatedMs += SystemClock.elapsedRealtime() - segmentStartMs
            _amplitude.value = 0f
            _state.value = _state.value.copy(
                phase = AudioSessionPhase.PAUSED,
                elapsedMs = accumulatedMs
            )
        }
    }

    fun resumeRecording() {
        val mr = recorder ?: return
        if (_state.value.phase != AudioSessionPhase.PAUSED) return
        runCatching {
            mr.resume()
            segmentStartMs = SystemClock.elapsedRealtime()
            _state.value = _state.value.copy(phase = AudioSessionPhase.RECORDING)
        }
    }

    fun discardRecording() {
        meterJob?.cancel()
        meterJob = null
        val pathToDelete = recordingFile?.absolutePath
        runCatching { recorder?.stop() }
        releaseRecorder()
        RecordingForegroundService.stop(appContext)
        if (pathToDelete != null) {
            runCatching { File(pathToDelete).delete() }
        }
        recordingFile = null
        accumulatedMs = 0L
        _amplitude.value = 0f
        _waveformHistory.value = List(WAVEFORM_BARS) { 0.08f }
        _state.value = AudioSessionState(phase = AudioSessionPhase.IDLE)
    }

    override suspend fun stopRecording(): Result<Pair<String, Long>> {
        meterJob?.cancel()
        meterJob = null
        val file = recordingFile ?: return Result.failure(IllegalStateException("진행 중인 녹음이 없어요."))
        val finalDuration = if (_state.value.phase == AudioSessionPhase.RECORDING) {
            accumulatedMs + (SystemClock.elapsedRealtime() - segmentStartMs)
        } else {
            accumulatedMs
        }.coerceAtLeast(0L)

        val result = runCatching {
            recorder?.stop()
            Pair(file.absolutePath, finalDuration)
        }
        releaseRecorder()
        RecordingForegroundService.stop(appContext)
        recordingFile = null
        accumulatedMs = 0L
        _amplitude.value = 0f
        _waveformHistory.value = List(WAVEFORM_BARS) { 0.08f }
        _state.value = AudioSessionState(phase = AudioSessionPhase.IDLE)

        if (result.isFailure) {
            runCatching { file.delete() }
        }
        return result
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
        if (_state.value.phase == AudioSessionPhase.RECORDING || _state.value.phase == AudioSessionPhase.PAUSED) {
            return
        }

        // Fast path: same active note already loaded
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
        runCatching {
            player?.stop()
        }
        runCatching {
            player?.release()
        }
        player = null
        _isPlaybackPaused.value = false
        _playbackDurationMs.value = 0L
        if (_state.value.phase == AudioSessionPhase.PLAYING || _state.value.activeNoteId != null) {
            _state.value = AudioSessionState(phase = AudioSessionPhase.IDLE)
        }
    }

    fun release() {
        meterJob?.cancel()
        playbackJob?.cancel()
        runCatching { recorder?.release() }
        recorder = null
        runCatching { player?.release() }
        player = null
        RecordingForegroundService.stop(appContext)
    }

    private fun startMeterLoop() {
        meterJob?.cancel()
        meterJob = scope.launch {
            while (isActive) {
                val phase = _state.value.phase
                if (phase == AudioSessionPhase.RECORDING) {
                    val rawAmp = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)
                    val normalized = sqrt((rawAmp / 32767f).coerceIn(0f, 1f)).coerceIn(0.06f, 1f)
                    _amplitude.value = normalized
                    val prev = _waveformHistory.value
                    _waveformHistory.value = prev.drop(1) + normalized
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

    private fun releaseRecorder() {
        runCatching { recorder?.reset() }
        runCatching { recorder?.release() }
        recorder = null
    }

    companion object {
        const val WAVEFORM_BARS = 36
    }
}
