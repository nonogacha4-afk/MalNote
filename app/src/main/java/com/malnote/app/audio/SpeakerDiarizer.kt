package com.malnote.app.audio

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.k2fsa.sherpa.onnx.FastClusteringConfig
import com.k2fsa.sherpa.onnx.OfflineSpeakerDiarization
import com.k2fsa.sherpa.onnx.OfflineSpeakerDiarizationConfig
import com.k2fsa.sherpa.onnx.OfflineSpeakerSegmentationModelConfig
import com.k2fsa.sherpa.onnx.OfflineSpeakerSegmentationPyannoteModelConfig
import com.k2fsa.sherpa.onnx.SpeakerEmbeddingExtractorConfig
import com.malnote.app.domain.SpeakerCountHint
import com.malnote.app.domain.SpeakerTurn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * 100% offline precision speaker diarizer powered by Pyannote Segmentation 3.0 + Alibaba CAM++
 * (3D-Speaker) via bundled sherpa-onnx-2.0.4.aar.
 * Operates on raw DC-removed 16kHz PCM so noise floor stays distinct from speech, with a gentle
 * peak-normalized retry when quiet recordings yield 0 turns.
 */
class SpeakerDiarizer(context: Context) {

    private val appContext = context.applicationContext
    private val initMutex = Mutex()
    private var diarizer: OfflineSpeakerDiarization? = null
    private var loadedHint: SpeakerCountHint? = null

    private suspend fun ensureDiarizer(hint: SpeakerCountHint): OfflineSpeakerDiarization =
        withContext(Dispatchers.IO) {
            initMutex.withLock {
                val existing = diarizer
                if (existing != null && loadedHint == hint) {
                    return@withLock existing
                }
                runCatching { existing?.release() }
                diarizer = null
                loadedHint = null

                val t0 = SystemClock.elapsedRealtime()
                val config = OfflineSpeakerDiarizationConfig(
                    segmentation = OfflineSpeakerSegmentationModelConfig(
                        pyannote = OfflineSpeakerSegmentationPyannoteModelConfig(
                            model = "$ASSET_DIR/pyannote-seg.int8.onnx"
                        ),
                        numThreads = 2,
                        debug = false,
                        provider = "cpu"
                    ),
                    embedding = SpeakerEmbeddingExtractorConfig(
                        model = "$ASSET_DIR/campplus.onnx",
                        numThreads = 2,
                        debug = false,
                        provider = "cpu"
                    ),
                    clustering = FastClusteringConfig(
                        numClusters = hint.numClusters,
                        threshold = 0.55f
                    ),
                    minDurationOn = 0.25f,
                    minDurationOff = 0.15f
                )
                Log.i(TAG, "Initializing CAM++ + Pyannote diarizer (hint=${hint.name}, numClusters=${hint.numClusters}) ...")
                val instance = OfflineSpeakerDiarization(assetManager = appContext.assets, config = config)
                diarizer = instance
                loadedHint = hint
                Log.i(TAG, "CAM++ diarizer ready in ${SystemClock.elapsedRealtime() - t0}ms")
                instance
            }
        }

    suspend fun diarize(
        rawSamples16k: FloatArray,
        speakerCountHint: SpeakerCountHint = SpeakerCountHint.AUTO
    ): List<SpeakerTurn> = withContext(Dispatchers.IO) {
        if (rawSamples16k.size < MIN_SAMPLES) {
            Log.i(TAG, "Skipping diarization: audio shorter than 2s (${rawSamples16k.size} samples)")
            return@withContext emptyList()
        }
        val d = ensureDiarizer(speakerCountHint)
        val t0 = SystemClock.elapsedRealtime()
        var raw = d.process(rawSamples16k)
        if (raw.isEmpty() && rawSamples16k.size >= RETRY_MIN_SAMPLES) {
            Log.i(TAG, "0 turns on raw PCM; retrying CAM++ diarization with gentlePeakNormalize ...")
            val gentle = AudioDecoder16k.gentlePeakNormalize(rawSamples16k)
            raw = d.process(gentle)
        }
        val turns = raw.map { seg ->
            SpeakerTurn(
                startMs = (seg.start * 1000f).toLong().coerceAtLeast(0L),
                endMs = (seg.end * 1000f).toLong().coerceAtLeast(0L),
                speaker = seg.speaker
            )
        }.sortedBy { it.startMs }
        Log.i(TAG, "CAM++ diarization done in ${SystemClock.elapsedRealtime() - t0}ms: ${turns.size} raw turns")
        turns
    }

    fun release() {
        runCatching { diarizer?.release() }
        diarizer = null
        loadedHint = null
    }

    companion object {
        private const val TAG = "MalNoteASR"
        private const val ASSET_DIR = "diarization-campp"
        private const val MIN_SAMPLES = 32_000       // 2 seconds at 16kHz
        private const val RETRY_MIN_SAMPLES = 48_000 // 3 seconds at 16kHz
    }
}
