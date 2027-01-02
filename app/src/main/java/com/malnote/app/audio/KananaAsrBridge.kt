package com.malnote.app.audio

import android.os.SystemClock
import android.util.Log
import java.io.File

/**
 * Thread-safe JNI bridge to `libkanana_jni.so` (`arm64-v8a`):
 * - Computes exact `running_max_log_mel` in C++ matching PyTorch `audio_features.py`
 * - Runs `kanana_audio_encoder.onnx` (FP16) on sherpa-onnx's bundled `libonnxruntime.so`
 * - Decodes text via `llama.cpp` with `decoder.gguf` (Q4_K_M)
 */
object KananaAsrBridge {

    private const val TAG = "MalNoteKanana"
    private val lock = Any()

    val isAvailable: Boolean = run {
        runCatching { System.loadLibrary("onnxruntime") }
        try {
            System.loadLibrary("kanana_jni")
            true
        } catch (t: Throwable) {
            Log.w(TAG, "libkanana_jni.so unavailable on this ABI: ${t.message}")
            false
        }
    }

    private var handle: Long = 0L
    private var loadedDirPath: String? = null

    private external fun nativeInit(
        encoderPath: String,
        filtersPath: String,
        decoderPath: String,
        numThreads: Int
    ): Long

    private external fun nativeTranscribe(
        handle: Long,
        samples16k: FloatArray,
        maxTokens: Int
    ): String

    private external fun nativeRelease(handle: Long)

    fun ensureLoaded(packDir: File, numThreads: Int = 4): Boolean {
        if (!isAvailable) return false
        synchronized(lock) {
            val targetPath = packDir.absolutePath
            if (handle != 0L && loadedDirPath == targetPath) return true
            releaseLocked()

            val encoder = File(packDir, "kanana_audio_encoder.onnx")
            val filters = File(packDir, "mel_filters.bin")
            val decoder = File(packDir, "decoder.gguf")
            if (!encoder.exists() || !filters.exists() || !decoder.exists()) {
                Log.w(TAG, "Kanana pack files missing under $targetPath")
                return false
            }
            val t0 = SystemClock.elapsedRealtime()
            val ptr = nativeInit(encoder.absolutePath, filters.absolutePath, decoder.absolutePath, numThreads)
            if (ptr == 0L) {
                Log.e(TAG, "nativeInit failed for Kanana pack at $targetPath")
                return false
            }
            handle = ptr
            loadedDirPath = targetPath
            Log.i(TAG, "Kanana 2.0 native engine loaded in ${SystemClock.elapsedRealtime() - t0}ms")
            return true
        }
    }

    fun transcribe(samples16k: FloatArray, maxTokens: Int = 512): String {
        if (!isAvailable || samples16k.size < 400) return ""
        synchronized(lock) {
            if (handle == 0L) return ""
            val t0 = SystemClock.elapsedRealtime()
            val raw = nativeTranscribe(handle, samples16k, maxTokens)
            Log.i(TAG, "Kanana decoded ${samples16k.size} samples in ${SystemClock.elapsedRealtime() - t0}ms (${raw.length} chars)")
            return raw.trim()
        }
    }

    fun release() {
        if (!isAvailable) return
        synchronized(lock) {
            releaseLocked()
        }
    }

    private fun releaseLocked() {
        if (handle != 0L) {
            runCatching { nativeRelease(handle) }
            handle = 0L
            loadedDirPath = null
        }
    }
}
