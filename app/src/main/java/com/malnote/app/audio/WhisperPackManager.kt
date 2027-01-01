package com.malnote.app.audio

import android.content.Context
import android.os.SystemClock
import com.malnote.app.domain.DownloadProgressSnapshot
import com.malnote.app.domain.DownloadProgressTracker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

/**
 * Manages optional on-demand download of the Whisper large-v3-turbo INT8 Korean ASR pack
 * stored under app filesDir so the base APK stays lean.
 */
class WhisperPackManager(
    val packDir: File,
    private val minEncoderBytes: Long = MIN_ENCODER_BYTES,
    private val minDecoderBytes: Long = MIN_DECODER_BYTES,
    private val minTokensBytes: Long = MIN_TOKENS_BYTES
) {
    constructor(context: Context) : this(File(context.filesDir, RELATIVE_DIR))

    private val encoderFile get() = File(packDir, ENCODER_NAME)
    private val decoderFile get() = File(packDir, DECODER_NAME)
    private val tokensFile get() = File(packDir, TOKENS_NAME)

    fun encoderPath(): String = encoderFile.absolutePath
    fun decoderPath(): String = decoderFile.absolutePath
    fun tokensPath(): String = tokensFile.absolutePath

    fun isInstalled(): Boolean =
        encoderFile.exists() && encoderFile.length() >= minEncoderBytes &&
            decoderFile.exists() && decoderFile.length() >= minDecoderBytes &&
            tokensFile.exists() && tokensFile.length() >= minTokensBytes

    fun installedBytes(): Long =
        listOf(encoderFile, decoderFile, tokensFile)
            .filter { it.exists() }
            .sumOf { it.length() }

    fun deletePack(): Boolean {
        if (!packDir.exists()) return true
        return packDir.deleteRecursively()
    }

    suspend fun downloadPack(
        onProgress: (DownloadProgressSnapshot) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            packDir.mkdirs()
            val specs = listOf(
                Triple("$HF_BASE/$TOKENS_NAME", tokensFile, minTokensBytes),
                Triple("$HF_BASE/$DECODER_NAME", decoderFile, minDecoderBytes),
                Triple("$HF_BASE/$ENCODER_NAME", encoderFile, minEncoderBytes)
            )
            var completedBefore = 0L
            val startedMs = SystemClock.elapsedRealtime()
            var lastEmitMs = startedMs

            for ((urlStr, targetFile, minBytes) in specs) {
                if (targetFile.exists() && targetFile.length() >= minBytes) {
                    completedBefore += targetFile.length()
                    continue
                }
                val tmpFile = File(packDir, "${targetFile.name}.part")
                tmpFile.delete()
                var conn: HttpURLConnection? = null
                try {
                    conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                        instanceFollowRedirects = true
                        connectTimeout = 15_000
                        readTimeout = 60_000
                        setRequestProperty("User-Agent", "MalNote-Android")
                    }
                    val code = conn.responseCode
                    if (code !in 200..299) {
                        return@withContext Result.failure(IllegalStateException("모델 다운로드 실패 ($code)"))
                    }
                    var fileBytes = 0L
                    conn.inputStream.use { input ->
                        FileOutputStream(tmpFile).use { output ->
                            val buf = ByteArray(32 * 1024)
                            while (true) {
                                coroutineContext.ensureActive()
                                val read = input.read(buf)
                                if (read == -1) break
                                output.write(buf, 0, read)
                                fileBytes += read
                                val nowMs = SystemClock.elapsedRealtime()
                                if (nowMs - lastEmitMs >= 150L) {
                                    lastEmitMs = nowMs
                                    val totalDown = completedBefore + fileBytes
                                    val rate = DownloadProgressTracker.computeRate(totalDown, nowMs - startedMs)
                                    onProgress(DownloadProgressSnapshot(totalDown, TOTAL_EXPECTED_BYTES, rate))
                                }
                            }
                        }
                    }
                    if (fileBytes < minBytes) {
                        tmpFile.delete()
                        return@withContext Result.failure(IllegalStateException("모델 파일이 불완전해요. 다시 시도해 주세요."))
                    }
                    if (targetFile.exists()) targetFile.delete()
                    tmpFile.renameTo(targetFile)
                    completedBefore += fileBytes
                } catch (ce: CancellationException) {
                    tmpFile.delete()
                    throw ce
                } finally {
                    conn?.disconnect()
                }
            }
            val elapsedMs = SystemClock.elapsedRealtime() - startedMs
            val rate = DownloadProgressTracker.computeRate(completedBefore, elapsedMs)
            onProgress(DownloadProgressSnapshot(completedBefore, completedBefore.coerceAtLeast(TOTAL_EXPECTED_BYTES), rate))
            if (!isInstalled()) {
                return@withContext Result.failure(IllegalStateException("고정밀 모델 검증에 실패했어요."))
            }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    companion object {
        const val RELATIVE_DIR = "models/whisper-turbo"
        const val ENCODER_NAME = "turbo-encoder.int8.onnx"
        const val DECODER_NAME = "turbo-decoder.int8.onnx"
        const val TOKENS_NAME = "turbo-tokens.txt"
        const val HF_BASE = "https://huggingface.co/csukuangfj/sherpa-onnx-whisper-turbo/resolve/main"
        const val MIN_ENCODER_BYTES = 600_000_000L
        const val MIN_DECODER_BYTES = 300_000_000L
        const val MIN_TOKENS_BYTES = 500_000L
        const val TOTAL_EXPECTED_BYTES = 1_036_613_791L
    }
}
