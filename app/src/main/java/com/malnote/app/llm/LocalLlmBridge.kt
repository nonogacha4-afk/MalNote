package com.malnote.app.llm

import android.os.SystemClock
import android.util.Log
import java.io.File

/**
 * Thread-safe JNI bridge to `libmalnote_llm_jni.so` (`arm64-v8a`, text-only `llama.cpp`)
 * for 100% offline Korean meeting minutes summarization with `Kanana-nano-2.1B-Instruct`.
 */
object LocalLlmBridge {

    private const val TAG = "MalNoteLLM"
    private val lock = Any()

    val isAvailable: Boolean = try {
        System.loadLibrary("malnote_llm_jni")
        true
    } catch (t: Throwable) {
        Log.w(TAG, "libmalnote_llm_jni.so unavailable on this ABI: ${t.message}")
        false
    }

    private var handle: Long = 0L
    private var loadedPath: String? = null

    private external fun nativeInit(modelPath: String, numThreads: Int, nCtx: Int): Long
    private external fun nativeGenerate(handle: Long, prompt: String, maxTokens: Int): String
    private external fun nativeRelease(handle: Long)

    fun ensureLoaded(modelFile: File, numThreads: Int = 4, nCtx: Int = 4096): Boolean {
        if (!isAvailable || !modelFile.exists()) return false
        synchronized(lock) {
            val target = modelFile.absolutePath
            if (handle != 0L && loadedPath == target) return true
            releaseLocked()
            val t0 = SystemClock.elapsedRealtime()
            val ptr = nativeInit(target, numThreads, nCtx)
            if (ptr == 0L) {
                Log.e(TAG, "nativeInit failed for $target")
                return false
            }
            handle = ptr
            loadedPath = target
            Log.i(TAG, "Local LLM loaded in ${SystemClock.elapsedRealtime() - t0}ms ($target)")
            return true
        }
    }

    fun generate(prompt: String, maxTokens: Int = 512): String {
        if (!isAvailable || prompt.isBlank()) return ""
        synchronized(lock) {
            if (handle == 0L) return ""
            val t0 = SystemClock.elapsedRealtime()
            val out = nativeGenerate(handle, prompt, maxTokens)
            Log.i(TAG, "LLM generated ${out.length} chars in ${SystemClock.elapsedRealtime() - t0}ms")
            return out.trim()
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
            loadedPath = null
        }
    }
}
