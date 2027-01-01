package com.malnote.app.audio

import android.os.SystemClock
import android.util.Log
import com.malnote.app.domain.TranscriptSegment

/**
 * Thin JNI bridge to cross-compiled whisper.cpp (`libwhisper_jni.so`) for running
 * `batiai/batisay-ko-turbo` (Korean Whisper large-v3-turbo GGML Q5_0) fully offline.
 */
object WhisperCppBridge {

    val isAvailable: Boolean = try {
        System.loadLibrary("whisper_jni")
        true
    } catch (_: Throwable) {
        false
    }

    private external fun nativeInitContext(modelPath: String): Long
    private external fun nativeFreeContext(ctxPtr: Long)
    private external fun nativeTranscribeKorean(
        ctxPtr: Long,
        samples: FloatArray,
        numThreads: Int
    ): Array<String>?

    fun transcribe(
        modelPath: String,
        samples16k: FloatArray,
        numThreads: Int = 4
    ): List<TranscriptSegment> {
        if (!isAvailable || samples16k.isEmpty()) return emptyList()
        val t0 = SystemClock.elapsedRealtime()
        val ctx = nativeInitContext(modelPath)
        if (ctx == 0L) {
            Log.e(TAG, "Failed to initialize whisper.cpp context for $modelPath")
            return emptyList()
        }
        try {
            Log.i(TAG, "BatiSay whisper.cpp context loaded in ${SystemClock.elapsedRealtime() - t0}ms")
            val tInf = SystemClock.elapsedRealtime()
            val lines = nativeTranscribeKorean(ctx, samples16k, numThreads) ?: return emptyList()
            val out = mutableListOf<TranscriptSegment>()
            for (line in lines) {
                val p1 = line.indexOf('|')
                val p2 = if (p1 >= 0) line.indexOf('|', p1 + 1) else -1
                if (p1 < 0 || p2 < 0) continue
                val startMs = line.substring(0, p1).toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                val endMs = line.substring(p1 + 1, p2).toLongOrNull()?.coerceAtLeast(startMs + 200L) ?: (startMs + 1000L)
                val text = line.substring(p2 + 1).trim()
                if (text.isNotEmpty()) {
                    out.add(TranscriptSegment(startMs = startMs, endMs = endMs, text = text))
                }
            }
            Log.i(TAG, "BatiSay whisper.cpp decoded ${out.size} segments in ${SystemClock.elapsedRealtime() - tInf}ms")
            return out
        } finally {
            nativeFreeContext(ctx)
        }
    }

    private const val TAG = "MalNoteASR"
}
