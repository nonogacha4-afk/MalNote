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
 * Fast 100% offline Korean ASR powered by bundled `SenseVoiceSmall INT8` (`sherpa-onnx-2.0.4.aar`):
 * - Supports live caption previews & progressive recording chunks via [transcribePcmSlice]
 * - Uses OOM-free streaming chunked decoding via [transcribeFile] (safe for 60-min+ meetings)
 * - Provides 5-minute windowed `CAM++` speaker diarization via [diarizeFileWindowed]
 */
class TinyAsrEngine(context: Context) : AsrEngine {

    private val appContext = context.applicationContext
    private val speakerDiarizer = SpeakerDiarizer(appContext)
    private val initMutex = Mutex()
    private val decodeMutex = Mutex()

    @Volatile
    private var diarizationEnabled: Boolean = true

    @Volatile
    private var speakerCountHint: SpeakerCountHint = SpeakerCountHint.AUTO

    private val _isReady = MutableStateFlow(false)
    override val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    private var senseVoiceRecognizer: OfflineRecognizer? = null

    fun setDiarizationEnabled(enabled: Boolean) {
        diarizationEnabled = enabled
    }

    fun setSpeakerCountHint(hint: SpeakerCountHint) {
        speakerCountHint = hint
    }

    private suspend fun ensureSenseVoice(): OfflineRecognizer =
        withContext(Dispatchers.IO) {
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
                            model = "$SENSEVOICE_ASSET_DIR/model.int8.onnx",
                            language = "ko",
                            useInverseTextNormalization = true
                        ),
                        tokens = "$SENSEVOICE_ASSET_DIR/tokens.txt",
                        numThreads = 4,
                        debug = false,
                        provider = "cpu"
                    ),
                    decodingMethod = "greedy_search"
                )
                Log.i(TAG, "Initializing SenseVoiceSmall INT8 (ko) from assets/$SENSEVOICE_ASSET_DIR ...")
                val rec = OfflineRecognizer(assetManager = appContext.assets, config = config)
                senseVoiceRecognizer = rec
                _isReady.value = true
                Log.i(TAG, "SenseVoice OfflineRecognizer ready in ${SystemClock.elapsedRealtime() - t0}ms")
                rec
            }
        }

    /**
     * Transcribes an in-memory 16kHz float PCM slice (used for live captions and progressive
     * background chunk transcription during 60-minute meetings).
     */
    suspend fun transcribePcmSlice(
        samples16k: FloatArray,
        offsetMs: Long = 0L
    ): List<TranscriptSegment> = withContext(Dispatchers.IO) {
        if (samples16k.size < AudioDecoder16k.TARGET_SAMPLE_RATE / 4) return@withContext emptyList()
        val rec = ensureSenseVoice()
        val norm = AudioDecoder16k.normalizeSpeechPcm(samples16k.copyOf())
        val sr = AudioDecoder16k.TARGET_SAMPLE_RATE
        val chunkDurMs = (norm.size.toLong() * 1000L) / sr
        decodeMutex.withLock {
            val decoded = decodeSenseVoiceSlice(rec, norm)
            if (decoded.cleanedText.isBlank()) return@withLock emptyList()
            TranscriptSegmentBuilder.buildSegments(
                tokens = decoded.filteredTokens,
                timestampsSec = decoded.filteredTimestamps,
                chunkOffsetMs = offsetMs,
                fallbackText = decoded.cleanedText,
                chunkDurationMs = chunkDurMs
            )
        }
    }

    /**
     * OOM-free streaming transcription for files of any length (e.g., 60-minute imported recordings).
     */
    override suspend fun transcribeFile(audioPath: String): List<TranscriptSegment> =
        withContext(Dispatchers.IO) {
            val rec = ensureSenseVoice()
            val sr = AudioDecoder16k.TARGET_SAMPLE_RATE
            val allSegments = mutableListOf<TranscriptSegment>()

            AudioDecoder16k.decodeChunked16kMonoFloat(
                audioPath = audioPath,
                chunkSeconds = STREAM_CHUNK_SECONDS
            ) { chunkIndex, offsetMs, rawChunk ->
                if (rawChunk.size < sr / 4) return@decodeChunked16kMonoFloat
                val norm = AudioDecoder16k.normalizeSpeechPcm(rawChunk)
                val boundaries = computeChunkBoundaries(norm, MIN_CHUNK_MS, MAX_CHUNK_MS)
                for (b in 0 until boundaries.lastIndex) {
                    val s = boundaries[b]
                    val e = boundaries[b + 1]
                    val slice = norm.copyOfRange(s, e)
                    if (slice.size < sr / 4) continue
                    val subOffsetMs = offsetMs + ((s.toLong() * 1000L) / sr)
                    val chunkDurMs = (slice.size.toLong() * 1000L) / sr
                    val decoded = decodeMutex.withLock { decodeSenseVoiceSlice(rec, slice) }
                    if (decoded.cleanedText.isNotBlank()) {
                        allSegments.addAll(
                            TranscriptSegmentBuilder.buildSegments(
                                tokens = decoded.filteredTokens,
                                timestampsSec = decoded.filteredTimestamps,
                                chunkOffsetMs = subOffsetMs,
                                fallbackText = decoded.cleanedText,
                                chunkDurationMs = chunkDurMs
                            )
                        )
                    }
                }
                Log.i(TAG, "[SenseVoice] Stream chunk #$chunkIndex @${offsetMs}ms done -> total=${allSegments.size} segments")
            }
            allSegments
        }

    /**
     * Runs Pyannote 3.0 + CAM++ speaker diarization in 5-minute streaming windows so even
     * 60-minute recordings stay well within mobile RAM limits.
     */
    suspend fun diarizeFileWindowed(
        audioPath: String,
        speakerCountHint: SpeakerCountHint = this.speakerCountHint,
        windowSeconds: Int = DIARIZE_WINDOW_SECONDS,
        onProgress: (windowIndex: Int, totalEstimate: Int) -> Unit = { _, _ -> }
    ): List<SpeakerTurn> = withContext(Dispatchers.IO) {
        val rawTurnsAll = mutableListOf<SpeakerTurn>()
        val estWindows = AudioDecoder16k.estimateWindowCount(audioPath, windowSeconds)
        var winCount = 0

        AudioDecoder16k.decodeChunked16kMonoFloat(
            audioPath = audioPath,
            chunkSeconds = windowSeconds
        ) { chunkIdx, offsetMs, rawWindow ->
            winCount = chunkIdx + 1
            onProgress(winCount, maxOf(estWindows, winCount))
            if (rawWindow.size < MIN_DIARIZE_SAMPLES) return@decodeChunked16kMonoFloat
            val windowTurns = runCatching {
                speakerDiarizer.diarize(rawWindow, speakerCountHint)
            }.onFailure { err ->
                Log.w(TAG, "Window #$winCount diarization failed: ${err.message}")
            }.getOrDefault(emptyList())
            val mergedWin = SpeakerAttributionEngine.mergeSpeakerTurns(windowTurns)
            mergedWin.forEach { t ->
                rawTurnsAll.add(
                    SpeakerTurn(
                        startMs = t.startMs + offsetMs,
                        endMs = t.endMs + offsetMs,
                        speaker = t.speaker
                    )
                )
            }
            Log.i(TAG, "CAM++ window #$winCount @${offsetMs}ms: ${mergedWin.size} turns")
        }
        SpeakerAttributionEngine.mergeSpeakerTurns(rawTurnsAll)
    }

    private fun computeChunkBoundaries(
        samples: FloatArray,
        minChunkMs: Int,
        maxChunkMs: Int
    ): List<Int> {
        val sr = AudioDecoder16k.TARGET_SAMPLE_RATE
        val maxSamples = ((maxChunkMs.toLong() * sr) / 1000L).toInt()
        if (samples.size <= maxSamples) return listOf(0, samples.size)

        val frameRms = AudioDecoder16k.computeFrameRms(samples, FRAME_MS)
        val splitFrames = BloodNativeBridge.findSplitPoints(
            frameRms = frameRms,
            frameMs = FRAME_MS,
            minChunkMs = minChunkMs,
            maxChunkMs = maxChunkMs
        ) ?: findSplitPointsJvm(frameRms, FRAME_MS, minChunkMs, maxChunkMs)

        val samplesPerFrame = (sr * FRAME_MS) / 1000
        return buildList {
            add(0)
            splitFrames.forEach { f ->
                val idx = (f * samplesPerFrame).coerceIn(1, samples.size - 1)
                if (idx > last()) add(idx)
            }
            add(samples.size)
        }
    }

    private data class DecodedSliceResult(
        val cleanedText: String,
        val filteredTokens: List<String>,
        val filteredTimestamps: FloatArray
    )

    private fun decodeSenseVoiceSlice(rec: OfflineRecognizer, slice: FloatArray): DecodedSliceResult {
        val stream = rec.createStream()
        return try {
            stream.acceptWaveform(slice, AudioDecoder16k.TARGET_SAMPLE_RATE)
            rec.decode(stream)
            val result = rec.getResult(stream)
            val cleanedText = stripSenseVoiceTags(result.text)
            val cleanedTokens = result.tokens.map { tok ->
                if (tok.startsWith("<|") && tok.endsWith("|>")) "" else tok
            }
            val keepIndices = cleanedTokens.indices.filter { cleanedTokens[it].isNotEmpty() }
            val filteredTokens = keepIndices.map { cleanedTokens[it] }
            val filteredTs = if (result.timestamps.size >= result.tokens.size) {
                FloatArray(keepIndices.size) { idx -> result.timestamps[keepIndices[idx]] }
            } else {
                FloatArray(0)
            }
            DecodedSliceResult(cleanedText, filteredTokens, filteredTs)
        } finally {
            stream.release()
        }
    }

    override fun streamLiveCaptions(pcmFrames: Flow<ShortArray>): Flow<List<TranscriptSegment>> =
        emptyFlow()

    override fun release() {
        runCatching { senseVoiceRecognizer?.release() }
        senseVoiceRecognizer = null
        speakerDiarizer.release()
        _isReady.value = false
    }

    fun releaseAsrOnly() {
        runCatching { senseVoiceRecognizer?.release() }
        senseVoiceRecognizer = null
        _isReady.value = false
    }

    companion object {
        private const val TAG = "MalNoteASR"
        private const val SENSEVOICE_ASSET_DIR = "sensevoice-ko"
        private const val FRAME_MS = 100
        private const val STREAM_CHUNK_SECONDS = 24
        private const val MIN_CHUNK_MS = 18_000
        private const val MAX_CHUNK_MS = 26_000
        private const val DIARIZE_WINDOW_SECONDS = 300 // 5 minutes
        private const val MIN_DIARIZE_SAMPLES = 32_000 // 2 seconds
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
