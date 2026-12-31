package com.malnote.app.audio

import android.content.Context
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import com.malnote.app.domain.AsrEngine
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
 * Bundled 100% offline Korean TinyASR engine backed by sherpa-onnx 2.0.4.
 * Processes audio in 28-second chunks so long (2h+) recordings stay well within mobile RAM.
 */
class TinyAsrEngine(context: Context) : AsrEngine {

    private val appContext = context.applicationContext
    private val initMutex = Mutex()

    private val _isReady = MutableStateFlow(false)
    override val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    private var recognizer: OfflineRecognizer? = null

    private suspend fun ensureRecognizer(): OfflineRecognizer = withContext(Dispatchers.IO) {
        initMutex.withLock {
            recognizer?.let { return@withLock it }
            val config = OfflineRecognizerConfig(
                featConfig = FeatureConfig(
                    sampleRate = AudioDecoder16k.TARGET_SAMPLE_RATE,
                    featureDim = 80
                ),
                modelConfig = OfflineModelConfig(
                    transducer = OfflineTransducerModelConfig(
                        encoder = "$ASSET_DIR/encoder.int8.onnx",
                        decoder = "$ASSET_DIR/decoder.int8.onnx",
                        joiner = "$ASSET_DIR/joiner.int8.onnx"
                    ),
                    tokens = "$ASSET_DIR/tokens.txt",
                    numThreads = 2,
                    debug = false,
                    provider = "cpu",
                    modelType = "tiny_asr"
                ),
                decodingMethod = "greedy_search"
            )
            val rec = OfflineRecognizer(assetManager = appContext.assets, config = config)
            recognizer = rec
            _isReady.value = true
            rec
        }
    }

    override suspend fun transcribeFile(audioPath: String): List<TranscriptSegment> =
        withContext(Dispatchers.IO) {
            val rec = ensureRecognizer()
            val samples = AudioDecoder16k.decodeTo16kMonoFloat(audioPath)
            if (samples.isEmpty()) return@withContext emptyList()

            val chunkSamples = CHUNK_SECONDS * AudioDecoder16k.TARGET_SAMPLE_RATE
            val allSegments = mutableListOf<TranscriptSegment>()
            var start = 0
            while (start < samples.size) {
                val end = (start + chunkSamples).coerceAtMost(samples.size)
                val slice = samples.copyOfRange(start, end)
                val offsetMs = (start.toLong() * 1000L) / AudioDecoder16k.TARGET_SAMPLE_RATE
                val chunkDurMs = (slice.size.toLong() * 1000L) / AudioDecoder16k.TARGET_SAMPLE_RATE

                // Skip trailing ultra-short slices below TinyASR minimum frame count (~0.25s)
                if (slice.size >= AudioDecoder16k.TARGET_SAMPLE_RATE / 4) {
                    val stream = rec.createStream()
                    try {
                        stream.acceptWaveform(slice, AudioDecoder16k.TARGET_SAMPLE_RATE)
                        rec.decode(stream)
                        val result = rec.getResult(stream)
                        val built = TranscriptSegmentBuilder.buildSegments(
                            tokens = result.tokens.toList(),
                            timestampsSec = result.timestamps,
                            chunkOffsetMs = offsetMs,
                            fallbackText = result.text,
                            chunkDurationMs = chunkDurMs
                        )
                        allSegments.addAll(built)
                    } finally {
                        stream.release()
                    }
                }
                start = end
            }
            allSegments
        }

    override fun streamLiveCaptions(pcmFrames: Flow<ShortArray>): Flow<List<TranscriptSegment>> =
        emptyFlow()

    override fun release() {
        runCatching { recognizer?.release() }
        recognizer = null
        _isReady.value = false
    }

    companion object {
        private const val ASSET_DIR = "tinyasr-ko"
        private const val CHUNK_SECONDS = 28
    }
}
