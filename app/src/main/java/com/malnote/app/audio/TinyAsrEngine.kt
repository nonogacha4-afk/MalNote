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
 * 3. Transcribe EACH speaker turn individually (splitting turns >25s at silence pauses) using:
 *    - `SenseVoiceSmall INT8` (bundled via `sherpa-onnx-2.0.4.aar`)
 *    - `Kanana-2-o-1.3b` (optional pack: FP16 ONNX encoder on ORT + `llama.cpp` Q4_K_M GGUF)
 */
class TinyAsrEngine(context: Context) : AsrEngine {

    private val appContext = context.applicationContext
    private val packManager = AsrModelPackManager(appContext)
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

    private fun resolveEffectiveMode(): AsrModelMode =
        if (activeMode == AsrModelMode.KANANA_2 &&
            KananaAsrBridge.isAvailable &&
            packManager.isInstalled(AsrModelMode.KANANA_2)
        ) {
            AsrModelMode.KANANA_2
        } else {
            AsrModelMode.FAST_SENSEVOICE
        }

    private suspend fun ensureSenseVoice(): OfflineRecognizer =
        withContext(Dispatchers.IO) {
            initMutex.withLock {
                // Release Kanana before loading SenseVoice to keep RAM bounded
                KananaAsrBridge.release()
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

    private suspend fun ensureKanana(): Boolean =
        withContext(Dispatchers.IO) {
            initMutex.withLock {
                // Release SenseVoice before loading Kanana to keep RAM bounded
                senseVoiceRecognizer?.let { prev ->
                    runCatching { prev.release() }
                    senseVoiceRecognizer = null
                    _isReady.value = false
                }
                val ok = KananaAsrBridge.ensureLoaded(packManager.packDir(AsrModelMode.KANANA_2), numThreads = 4)
                _isReady.value = ok
                ok
            }
        }

    override suspend fun transcribeFile(audioPath: String): List<TranscriptSegment> =
        withContext(Dispatchers.IO) {
            val tDecode0 = SystemClock.elapsedRealtime()
            val rawSamples = AudioDecoder16k.decodeRaw16kMonoFloat(audioPath)
            Log.i(TAG, "Decoded raw ${rawSamples.size} samples (16kHz) from $audioPath in ${SystemClock.elapsedRealtime() - tDecode0}ms")
            if (rawSamples.isEmpty()) return@withContext emptyList()

            var effectiveMode = resolveEffectiveMode()
            if (effectiveMode == AsrModelMode.KANANA_2 && !ensureKanana()) {
                Log.w(TAG, "Kanana init failed; falling back to SenseVoice")
                effectiveMode = AsrModelMode.FAST_SENSEVOICE
            }

            // Phase 1: Diarization-First (Pyannote 3.0 + CAM++ on raw PCM -> Blood merge_speaker_turns)
            if (diarizationEnabled && rawSamples.size >= MIN_DIARIZE_SAMPLES) {
                val rawTurns = runCatching { speakerDiarizer.diarize(rawSamples, speakerCountHint) }
                    .onFailure { err -> Log.w(TAG, "CAM++ diarization skipped: ${err.message}") }
                    .getOrDefault(emptyList())
                val mergedTurns = SpeakerAttributionEngine.mergeSpeakerTurns(rawTurns)
                Log.i(TAG, "Blood merged speaker turns: ${rawTurns.size} -> ${mergedTurns.size}")
                if (mergedTurns.isNotEmpty()) {
                    val turnSegments = transcribeTurns(effectiveMode, rawSamples, mergedTurns)
                    if (turnSegments.isNotEmpty()) {
                        return@withContext turnSegments
                    }
                }
            }

            // Fallback (diarization OFF, clip < 2s, or 0 turns detected): silence-boundary chunked ASR
            val normSamples = AudioDecoder16k.normalizeSpeechPcm(rawSamples.copyOf())
            transcribeChunked(effectiveMode, normSamples)
        }

    private suspend fun transcribeTurns(
        mode: AsrModelMode,
        rawSamples: FloatArray,
        turns: List<SpeakerTurn>
    ): List<TranscriptSegment> {
        val sr = AudioDecoder16k.TARGET_SAMPLE_RATE
        val padSamples = (sr * TURN_PAD_MS) / 1000
        val out = mutableListOf<TranscriptSegment>()
        val rec = if (mode == AsrModelMode.FAST_SENSEVOICE) ensureSenseVoice() else null

        for (turn in turns) {
            val startIdx = ((turn.startMs * sr) / 1000L).toInt().minus(padSamples).coerceIn(0, rawSamples.size)
            val endIdx = ((turn.endMs * sr) / 1000L).toInt().plus(padSamples).coerceIn(startIdx, rawSamples.size)
            if (endIdx - startIdx < sr / 5) continue

            val turnPcm = AudioDecoder16k.normalizeSpeechPcm(rawSamples.copyOfRange(startIdx, endIdx))
            val subBoundaries = computeChunkBoundaries(turnPcm, MIN_TURN_CHUNK_MS, MAX_TURN_CHUNK_MS)

            for (b in 0 until subBoundaries.lastIndex) {
                val s = subBoundaries[b]
                val e = subBoundaries[b + 1]
                val slice = turnPcm.copyOfRange(s, e)
                if (slice.size < sr / 5) continue
                val subStartMs = turn.startMs + ((s.toLong() * 1000L) / sr)
                val subEndMs = (turn.startMs + ((e.toLong() * 1000L) / sr)).coerceAtLeast(subStartMs + 200L)

                val cleaned = if (mode == AsrModelMode.KANANA_2) {
                    KananaAsrBridge.transcribe(slice, maxTokens = 512)
                } else {
                    decodeSenseVoiceSlice(rec!!, slice).cleanedText
                }
                if (cleaned.isNotEmpty()) {
                    out.add(
                        TranscriptSegment(
                            startMs = if (subBoundaries.size == 2) turn.startMs else subStartMs,
                            endMs = if (subBoundaries.size == 2) turn.endMs.coerceAtLeast(turn.startMs + 200L) else subEndMs,
                            text = "[화자 ${turn.speaker}] $cleaned"
                        )
                    )
                }
            }
        }
        Log.i(TAG, "[$mode] Diarization-first turn decode complete: ${out.size} segments")
        return out
    }

    private suspend fun transcribeChunked(
        mode: AsrModelMode,
        samples: FloatArray
    ): List<TranscriptSegment> {
        val sr = AudioDecoder16k.TARGET_SAMPLE_RATE
        val boundaries = computeChunkBoundaries(samples, MIN_CHUNK_MS, MAX_CHUNK_MS)
        val rec = if (mode == AsrModelMode.FAST_SENSEVOICE) ensureSenseVoice() else null

        val allSegments = mutableListOf<TranscriptSegment>()
        for (b in 0 until boundaries.lastIndex) {
            val start = boundaries[b]
            val end = boundaries[b + 1]
            val slice = samples.copyOfRange(start, end)
            val offsetMs = (start.toLong() * 1000L) / sr
            val chunkDurMs = (slice.size.toLong() * 1000L) / sr

            if (slice.size >= sr / 4) {
                if (mode == AsrModelMode.KANANA_2) {
                    val text = KananaAsrBridge.transcribe(slice, maxTokens = 512)
                    Log.i(TAG, "[Kanana] Chunk offset=${offsetMs}ms len=${chunkDurMs}ms text='$text'")
                    if (text.isNotEmpty()) {
                        allSegments.add(
                            TranscriptSegment(
                                startMs = offsetMs,
                                endMs = (offsetMs + chunkDurMs).coerceAtLeast(offsetMs + 200L),
                                text = text
                            )
                        )
                    }
                } else {
                    val decoded = decodeSenseVoiceSlice(rec!!, slice)
                    Log.i(
                        TAG,
                        "[SenseVoice] Chunk offset=${offsetMs}ms len=${chunkDurMs}ms text='${decoded.cleanedText}' tokens=${decoded.filteredTokens.size}"
                    )
                    allSegments.addAll(
                        TranscriptSegmentBuilder.buildSegments(
                            tokens = decoded.filteredTokens,
                            timestampsSec = decoded.filteredTimestamps,
                            chunkOffsetMs = offsetMs,
                            fallbackText = decoded.cleanedText,
                            chunkDurationMs = chunkDurMs
                        )
                    )
                }
            }
        }
        Log.i(TAG, "[$mode] Transcription done: ${allSegments.size} segments")
        return allSegments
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
        KananaAsrBridge.release()
        speakerDiarizer.release()
        _isReady.value = false
    }

    companion object {
        private const val TAG = "MalNoteASR"
        private const val SENSEVOICE_ASSET_DIR = "sensevoice-ko"
        private const val FRAME_MS = 100
        private const val MIN_CHUNK_MS = 18_000
        private const val MAX_CHUNK_MS = 26_000
        private const val MIN_TURN_CHUNK_MS = 18_000
        private const val MAX_TURN_CHUNK_MS = 25_000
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
