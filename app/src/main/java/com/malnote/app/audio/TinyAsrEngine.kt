package com.malnote.app.audio

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineSenseVoiceModelConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import com.malnote.app.bridge.BloodNativeBridge
import com.malnote.app.domain.AsrEngine
import com.malnote.app.domain.AsrModelMode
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
 * Dual-engine 100% offline Korean ASR backed by sherpa-onnx 2.0.4:
 * - FAST_SENSEVOICE: bundled SenseVoiceSmall INT8 (assets/sensevoice-ko)
 * - HIGH_PRECISION_WHISPER: optional downloaded Whisper large-v3-turbo INT8 (filesDir/models/whisper-turbo)
 * Splits long recordings at quiet pause boundaries computed by Blood's audio chunker.
 */
class TinyAsrEngine(context: Context) : AsrEngine {

    private val appContext = context.applicationContext
    private val whisperPack = WhisperPackManager(appContext)
    private val initMutex = Mutex()

    @Volatile
    private var activeMode: AsrModelMode = AsrModelMode.FAST_SENSEVOICE
    private var loadedMode: AsrModelMode? = null

    private val _isReady = MutableStateFlow(false)
    override val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    private var recognizer: OfflineRecognizer? = null

    fun setMode(mode: AsrModelMode) {
        activeMode = mode
    }

    private suspend fun ensureRecognizer(): OfflineRecognizer = withContext(Dispatchers.IO) {
        initMutex.withLock {
            val targetMode = if (activeMode == AsrModelMode.HIGH_PRECISION_WHISPER && whisperPack.isInstalled()) {
                AsrModelMode.HIGH_PRECISION_WHISPER
            } else {
                AsrModelMode.FAST_SENSEVOICE
            }
            val current = recognizer
            if (current != null && loadedMode == targetMode) {
                return@withLock current
            }
            runCatching { current?.release() }
            recognizer = null
            loadedMode = null
            _isReady.value = false

            val t0 = SystemClock.elapsedRealtime()
            val rec = if (targetMode == AsrModelMode.HIGH_PRECISION_WHISPER) {
                val config = OfflineRecognizerConfig(
                    featConfig = FeatureConfig(
                        sampleRate = AudioDecoder16k.TARGET_SAMPLE_RATE,
                        featureDim = 80
                    ),
                    modelConfig = OfflineModelConfig(
                        whisper = OfflineWhisperModelConfig(
                            encoder = whisperPack.encoderPath(),
                            decoder = whisperPack.decoderPath(),
                            language = "ko",
                            task = "transcribe"
                        ),
                        tokens = whisperPack.tokensPath(),
                        numThreads = 4,
                        debug = false,
                        provider = "cpu"
                    ),
                    decodingMethod = "greedy_search"
                )
                Log.i(TAG, "Initializing Whisper large-v3-turbo INT8 (ko) from ${whisperPack.packDir} ...")
                OfflineRecognizer(assetManager = null, config = config)
            } else {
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
                OfflineRecognizer(assetManager = appContext.assets, config = config)
            }
            recognizer = rec
            loadedMode = targetMode
            _isReady.value = true
            Log.i(TAG, "${targetMode.name} OfflineRecognizer ready in ${SystemClock.elapsedRealtime() - t0}ms")
            rec
        }
    }

    override suspend fun transcribeFile(audioPath: String): List<TranscriptSegment> =
        withContext(Dispatchers.IO) {
            val rec = ensureRecognizer()
            val tDecode0 = SystemClock.elapsedRealtime()
            val samples = AudioDecoder16k.decodeTo16kMonoFloat(audioPath)
            Log.i(TAG, "Decoded & normalized ${samples.size} samples (16kHz) from $audioPath in ${SystemClock.elapsedRealtime() - tDecode0}ms")
            if (samples.isEmpty()) return@withContext emptyList()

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

                // Skip trailing ultra-short slices (~0.25s)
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
                        Log.i(TAG, "[${loadedMode?.name}] Chunk offset=${offsetMs}ms len=${chunkDurMs}ms text='$cleanedFallback' tokens=${cleanedTokens.size}")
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
            Log.i(TAG, "[${loadedMode?.name}] Transcription done: ${allSegments.size} segments")
            allSegments
        }

    override fun streamLiveCaptions(pcmFrames: Flow<ShortArray>): Flow<List<TranscriptSegment>> =
        emptyFlow()

    override fun release() {
        runCatching { recognizer?.release() }
        recognizer = null
        loadedMode = null
        _isReady.value = false
    }

    companion object {
        private const val TAG = "MalNoteASR"
        private const val ASSET_DIR = "sensevoice-ko"
        private const val FRAME_MS = 100
        private const val MIN_CHUNK_MS = 18_000
        private const val MAX_CHUNK_MS = 26_000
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
