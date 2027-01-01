package com.malnote.app.audio

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineSenseVoiceModelConfig
import com.malnote.app.bridge.BloodNativeBridge
import com.malnote.app.domain.AsrEngine
import com.malnote.app.domain.AsrModelMode
import com.malnote.app.domain.SpeakerAttributionEngine
import com.malnote.app.domain.SpeakerCountHint
import com.malnote.app.domain.SpeakerTurn
import com.malnote.app.domain.TranscriptSegment
import com.malnote.app.domain.TranscriptSegmentBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Dual-engine 100% offline Korean ASR with **Diarization-First** CAM++ Speaker Separation:
 * 1. Decode raw DC-removed 16kHz PCM (no 8x noise boost)
 * 2. Run Pyannote 3.0 + CAM++ -> merge/filter/normalize turns in Blood (`diarize.blood`)
 * 3. Transcribe EACH speaker turn individually (with 120ms padding + per-turn RMS normalization)
 *    using either `BatiSay-ko-turbo Q5_0` (single-context whisper.cpp) or `SenseVoiceSmall INT8`.
 */
class TinyAsrEngine(context: Context) : AsrEngine {

    private val appContext = context.applicationContext
    private val whisperPack = WhisperPackManager(appContext)
    private val speakerDiarizer = SpeakerDiarizer(appContext)
    private val initMutex = Mutex()

    @Volatile
    private var activeMode: AsrModelMode = AsrModelMode.FAST_SENSEVOICE

    @Volatile
    private var diarizationEnabled: Boolean = true

    @Volatile
    private var speakerCountHint: SpeakerCountHint = SpeakerCountHint.AUTO

    private val _isReady = MutableStateFlow(false)
    override val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    private var senseVoiceRecognizer: OfflineRecognizer? = null

    fun setMode(mode: AsrModelMode) {
        activeMode = mode
    }

    fun setDiarizationEnabled(enabled: Boolean) {
        diarizationEnabled = enabled
    }

    fun setSpeakerCountHint(hint: SpeakerCountHint) {
        speakerCountHint = hint
    }

    private suspend fun ensureSenseVoice(): OfflineRecognizer = withContext(Dispatchers.IO) {
        initMutex.withLock {
            senseVoiceRecognizer?.let { return@withLock it }
            val t0 = SystemClock.elapsedRealtime()
            val config = OfflineRecognizerConfig(
                featConfig = FeatureConfig(
                    sampleRate = AudioDecoder16k.TARGET_SAMPLE_RATE,
                    featureDim = 80
                ),
                modelConfig = OfflineModelConfig(
                    senseVoice = OfflineSenseVoiceModelConfig(
                        model = "$ASSET_DIR/model.int8.onnx",
                        language = "ko",
                        useInverseTextNormalization = true
                    ),
                    tokens = "$ASSET_DIR/tokens.txt",
                    numThreads = 4,
                    debug = false,
                    provider = "cpu"
                ),
                decodingMethod = "greedy_search"
            )
            Log.i(TAG, "Initializing SenseVoiceSmall INT8 (ko) from assets/$ASSET_DIR ...")
            val rec = OfflineRecognizer(assetManager = appContext.assets, config = config)
            senseVoiceRecognizer = rec
            _isReady.value = true
            Log.i(TAG, "SenseVoice OfflineRecognizer ready in ${SystemClock.elapsedRealtime() - t0}ms")
            rec
        }
    }

    override suspend fun transcribeFile(audioPath: String): List<TranscriptSegment> =
        withContext(Dispatchers.IO) {
            val tDecode0 = SystemClock.elapsedRealtime()
            val rawSamples = AudioDecoder16k.decodeRaw16kMonoFloat(audioPath)
            Log.i(TAG, "Decoded raw ${rawSamples.size} samples (16kHz) from $audioPath in ${SystemClock.elapsedRealtime() - tDecode0}ms")
            if (rawSamples.isEmpty()) return@withContext emptyList()

            val useBatiSay = activeMode == AsrModelMode.HIGH_PRECISION_WHISPER &&
                whisperPack.isInstalled() &&
                WhisperCppBridge.isAvailable

            // Phase 1: Diarization-First (Pyannote 3.0 + CAM++ on raw PCM -> Blood merge_speaker_turns)
            if (diarizationEnabled && rawSamples.size >= MIN_DIARIZE_SAMPLES) {
                val rawTurns = runCatching { speakerDiarizer.diarize(rawSamples, speakerCountHint) }
                    .onFailure { err -> Log.w(TAG, "CAM++ diarization skipped: ${err.message}") }
                    .getOrDefault(emptyList())
                val mergedTurns = SpeakerAttributionEngine.mergeSpeakerTurns(rawTurns)
                Log.i(TAG, "Blood merged speaker turns: ${rawTurns.size} -> ${mergedTurns.size}")
                if (mergedTurns.isNotEmpty()) {
                    val turnSegments = if (useBatiSay) {
                        WhisperCppBridge.transcribeTurns(
                            modelPath = whisperPack.modelPath(),
                            rawSamples16k = rawSamples,
                            turns = mergedTurns,
                            numThreads = 4
                        )
                    } else {
                        transcribeTurnsWithSenseVoice(rawSamples, mergedTurns)
                    }
                    if (turnSegments.isNotEmpty()) {
                        return@withContext turnSegments
                    }
                }
            }

            // Fallback (diarization OFF, clip < 2s, or 0 turns detected): full normalized ASR
            val normSamples = AudioDecoder16k.normalizeSpeechPcm(rawSamples.copyOf())
            if (useBatiSay) {
                Log.i(TAG, "Transcribing with BatiSay-ko-turbo Q5_0 (whisper.cpp JNI, full clip) ...")
                WhisperCppBridge.transcribe(whisperPack.modelPath(), normSamples, numThreads = 4)
            } else {
                transcribeWithSenseVoice(normSamples)
            }
        }

    private suspend fun transcribeTurnsWithSenseVoice(
        rawSamples: FloatArray,
        turns: List<SpeakerTurn>
    ): List<TranscriptSegment> {
        val rec = ensureSenseVoice()
        val sr = AudioDecoder16k.TARGET_SAMPLE_RATE
        val padSamples = (sr * TURN_PAD_MS) / 1000
        val out = mutableListOf<TranscriptSegment>()
        for (turn in turns) {
            val startIdx = ((turn.startMs * sr) / 1000L).toInt().minus(padSamples).coerceIn(0, rawSamples.size)
            val endIdx = ((turn.endMs * sr) / 1000L).toInt().plus(padSamples).coerceIn(startIdx, rawSamples.size)
            if (endIdx - startIdx < sr / 5) continue
            val slice = AudioDecoder16k.normalizeSpeechPcm(rawSamples.copyOfRange(startIdx, endIdx))
            val stream = rec.createStream()
            try {
                stream.acceptWaveform(slice, sr)
                rec.decode(stream)
                val result = rec.getResult(stream)
                val cleaned = stripSenseVoiceTags(result.text)
                if (cleaned.isNotEmpty()) {
                    out.add(
                        TranscriptSegment(
                            startMs = turn.startMs,
                            endMs = turn.endMs.coerceAtLeast(turn.startMs + 200L),
                            text = "[화자 ${turn.speaker}] $cleaned"
                        )
                    )
                }
            } finally {
                stream.release()
            }
        }
        Log.i(TAG, "[SenseVoice] Diarization-first turn decode complete: ${out.size} segments")
        return out
    }

    private suspend fun transcribeWithSenseVoice(samples: FloatArray): List<TranscriptSegment> {
        val rec = ensureSenseVoice()
        val frameRms = AudioDecoder16k.computeFrameRms(samples, FRAME_MS)
        val splitFrames = BloodNativeBridge.findSplitPoints(
            frameRms = frameRms,
            frameMs = FRAME_MS,
            minChunkMs = MIN_CHUNK_MS,
            maxChunkMs = MAX_CHUNK_MS
        ) ?: findSplitPointsJvm(frameRms, FRAME_MS, MIN_CHUNK_MS, MAX_CHUNK_MS)

        val samplesPerFrame = (AudioDecoder16k.TARGET_SAMPLE_RATE * FRAME_MS) / 1000
        val boundaries = buildList {
            add(0)
            splitFrames.forEach { f ->
                val idx = (f * samplesPerFrame).coerceIn(1, samples.size - 1)
                if (idx > last()) add(idx)
            }
            add(samples.size)
        }

        val allSegments = mutableListOf<TranscriptSegment>()
        for (b in 0 until boundaries.lastIndex) {
            val start = boundaries[b]
            val end = boundaries[b + 1]
            val slice = samples.copyOfRange(start, end)
            val offsetMs = (start.toLong() * 1000L) / AudioDecoder16k.TARGET_SAMPLE_RATE
            val chunkDurMs = (slice.size.toLong() * 1000L) / AudioDecoder16k.TARGET_SAMPLE_RATE

            if (slice.size >= AudioDecoder16k.TARGET_SAMPLE_RATE / 4) {
                val stream = rec.createStream()
                try {
                    stream.acceptWaveform(slice, AudioDecoder16k.TARGET_SAMPLE_RATE)
                    rec.decode(stream)
                    val result = rec.getResult(stream)
                    val cleanedFallback = stripSenseVoiceTags(result.text)
                    val cleanedTokens = result.tokens.map { tok ->
                        if (tok.startsWith("<|") && tok.endsWith("|>")) "" else tok
                    }
                    Log.i(TAG, "[SenseVoice] Chunk offset=${offsetMs}ms len=${chunkDurMs}ms text='$cleanedFallback' tokens=${cleanedTokens.size}")
                    val keepIndices = cleanedTokens.indices.filter { cleanedTokens[it].isNotEmpty() }
                    val filteredTokens = keepIndices.map { cleanedTokens[it] }
                    val filteredTs = if (result.timestamps.size >= result.tokens.size) {
                        FloatArray(keepIndices.size) { idx -> result.timestamps[keepIndices[idx]] }
                    } else {
                        FloatArray(0)
                    }
                    val built = TranscriptSegmentBuilder.buildSegments(
                        tokens = filteredTokens,
                        timestampsSec = filteredTs,
                        chunkOffsetMs = offsetMs,
                        fallbackText = cleanedFallback,
                        chunkDurationMs = chunkDurMs
                    )
                    allSegments.addAll(built)
                } finally {
                    stream.release()
                }
            }
        }
        Log.i(TAG, "[SenseVoice] Transcription done: ${allSegments.size} segments")
        return allSegments
    }

    override fun streamLiveCaptions(pcmFrames: Flow<ShortArray>): Flow<List<TranscriptSegment>> =
        emptyFlow()

    override fun release() {
        runCatching { senseVoiceRecognizer?.release() }
        senseVoiceRecognizer = null
        speakerDiarizer.release()
        _isReady.value = false
    }

    companion object {
        private const val TAG = "MalNoteASR"
        private const val ASSET_DIR = "sensevoice-ko"
        private const val FRAME_MS = 100
        private const val MIN_CHUNK_MS = 18_000
        private const val MAX_CHUNK_MS = 26_000
        private const val MIN_DIARIZE_SAMPLES = 32_000 // 2 seconds
        private const val TURN_PAD_MS = 120
        private val TAG_REGEX = Regex("""<\|[^|]*\|>""")

        internal fun stripSenseVoiceTags(raw: String): String =
            TAG_REGEX.replace(raw, "").trim().replace(Regex("\\s+"), " ")

        internal fun findSplitPointsJvm(
            frameRms: FloatArray,
            frameMs: Int,
            minChunkMs: Int,
            maxChunkMs: Int
        ): List<Int> {
            val out = mutableListOf<Int>()
            val n = frameRms.size
            if (n <= 0 || frameMs <= 0 || maxChunkMs <= 0) return out
            val minFrames = (minChunkMs / frameMs).coerceAtLeast(1)
            val maxFrames = (maxChunkMs / frameMs).coerceAtLeast(minFrames)
            var cursor = 0
            while (cursor + maxFrames < n) {
                val start = cursor + minFrames
                val end = cursor + maxFrames
                var bestIdx = end
                var bestEnergy = frameRms[end]
                for (i in start..end) {
                    if (frameRms[i] < bestEnergy) {
                        bestEnergy = frameRms[i]
                        bestIdx = i
                    }
                }
                out.add(bestIdx)
                cursor = bestIdx
            }
            return out
        }
    }
}
