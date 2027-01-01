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
 * Manages optional on-demand download of the Korean-fine-tuned `batiai/batisay-ko-turbo`
 * (Whisper large-v3-turbo GGML Q5_0, ~547 MB single file) stored under app filesDir.
 */
class WhisperPackManager(
    val packDir: File,
    private val minModelBytes: Long = MIN_MODEL_BYTES
) {
    constructor(context: Context) : this(File(context.filesDir, RELATIVE_DIR))

    private val modelFile get() = File(packDir, MODEL_NAME)

    fun modelPath(): String = modelFile.absolutePath

    fun isInstalled(): Boolean =
        modelFile.exists() && modelFile.length() >= minModelBytes

    fun installedBytes(): Long =
        if (modelFile.exists()) modelFile.length() else 0L

    fun deletePack(): Boolean {
        if (!packDir.exists()) return true
        return packDir.deleteRecursively()
    }

    suspend fun downloadPack(
        onProgress: (DownloadProgressSnapshot) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val tmpFile = File(packDir, "$MODEL_NAME.part")
        var conn: HttpURLConnection? = null
        try {
            packDir.mkdirs()
            tmpFile.delete()
            conn = (URL(MODEL_URL).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 15_000
                readTimeout = 60_000
                setRequestProperty("User-Agent", "MalNote-Android")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                return@withContext Result.failure(IllegalStateException("모델 다운로드 실패 ($code)"))
            }
            val expectedTotal = conn.contentLengthLong.takeIf { it > 0L } ?: TOTAL_EXPECTED_BYTES
            var downloaded = 0L
            val startedMs = SystemClock.elapsedRealtime()
            var lastEmitMs = startedMs

            conn.inputStream.use { input ->
                FileOutputStream(tmpFile).use { output ->
                    val buf = ByteArray(32 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buf)
                        if (read == -1) break
                        output.write(buf, 0, read)
                        downloaded += read
                        val nowMs = SystemClock.elapsedRealtime()
                        if (nowMs - lastEmitMs >= 150L) {
                            lastEmitMs = nowMs
                            val rate = DownloadProgressTracker.computeRate(downloaded, nowMs - startedMs)
                            onProgress(DownloadProgressSnapshot(downloaded, expectedTotal, rate))
                        }
                    }
                }
            }
            val elapsedMs = SystemClock.elapsedRealtime() - startedMs
            val rate = DownloadProgressTracker.computeRate(downloaded, elapsedMs)
            onProgress(DownloadProgressSnapshot(downloaded, expectedTotal, rate))
            if (downloaded < minModelBytes) {
                tmpFile.delete()
                return@withContext Result.failure(IllegalStateException("모델 파일이 불완전해요. 다시 시도해 주세요."))
            }
            if (modelFile.exists()) modelFile.delete()
            tmpFile.renameTo(modelFile)
            Result.success(Unit)
        } catch (ce: CancellationException) {
            tmpFile.delete()
            throw ce
        } catch (t: Throwable) {
            tmpFile.delete()
            Result.failure(t)
        } finally {
            conn?.disconnect()
        }
    }

    companion object {
        const val RELATIVE_DIR = "models/batisay-ko-turbo"
        const val MODEL_NAME = "ggml-batisay-ko-turbo-q5_0.bin"
        const val MODEL_URL = "https://huggingface.co/batiai/batisay-ko-turbo/resolve/main/$MODEL_NAME"
        const val MIN_MODEL_BYTES = 500_000_000L
        const val TOTAL_EXPECTED_BYTES = 574_041_195L
    }
}
