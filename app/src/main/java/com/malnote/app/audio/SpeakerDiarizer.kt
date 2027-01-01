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
import com.malnote.app.domain.SpeakerTurn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * 100% offline speaker diarizer powered by Pyannote Segmentation 3.0 + Alibaba CAM++ (3D-Speaker)
 * via bundled sherpa-onnx-2.0.4.aar.
 */
class SpeakerDiarizer(context: Context) {

    private val appContext = context.applicationContext
    private val initMutex = Mutex()
    private var diarizer: OfflineSpeakerDiarization? = null

    private suspend fun ensureDiarizer(): OfflineSpeakerDiarization = withContext(Dispatchers.IO) {
        initMutex.withLock {
            diarizer?.let { return@withLock it }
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
                    numClusters = -1,
                    threshold = 0.5f
                ),
                minDurationOn = 0.3f,
                minDurationOff = 0.5f
            )
            Log.i(TAG, "Initializing CAM++ + Pyannote OfflineSpeakerDiarization ...")
            val instance = OfflineSpeakerDiarization(assetManager = appContext.assets, config = config)
            diarizer = instance
            Log.i(TAG, "CAM++ diarizer ready in ${SystemClock.elapsedRealtime() - t0}ms")
            instance
        }
    }

    suspend fun diarize(samples16k: FloatArray): List<SpeakerTurn> = withContext(Dispatchers.IO) {
        if (samples16k.size < MIN_SAMPLES) {
            Log.i(TAG, "Skipping diarization: audio shorter than 2s (${samples16k.size} samples)")
            return@withContext emptyList()
        }
        val d = ensureDiarizer()
        val t0 = SystemClock.elapsedRealtime()
        val raw = d.process(samples16k)
        val turns = raw.map { seg ->
            SpeakerTurn(
                startMs = (seg.start * 1000f).toLong().coerceAtLeast(0L),
                endMs = (seg.end * 1000f).toLong().coerceAtLeast(0L),
                speaker = seg.speaker
            )
        }.sortedBy { it.startMs }
        Log.i(TAG, "CAM++ diarization done in ${SystemClock.elapsedRealtime() - t0}ms: ${turns.size} turns")
        turns
    }

    fun release() {
        runCatching { diarizer?.release() }
        diarizer = null
    }

    companion object {
        private const val TAG = "MalNoteASR"
        private const val ASSET_DIR = "diarization-campp"
        private const val MIN_SAMPLES = 32_000 // 2 seconds at 16kHz
    }
}
