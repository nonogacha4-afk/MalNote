package com.malnote.app.llm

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
 * Manages optional on-demand download of Kakao `Kanana-nano-2.1B-Instruct` (`Q4_K_M`, ~1.30 GB)
 * for offline 60-minute meeting minutes summarization.
 */
class LlmPackManager(
    val packDir: File,
    private val minModelBytes: Long = MIN_MODEL_BYTES,
    private val modelUrl: String = MODEL_URL
) {
    constructor(context: Context) : this(File(context.filesDir, RELATIVE_DIR))

    fun modelFile(): File = File(packDir, MODEL_NAME)

    fun isInstalled(): Boolean {
        val f = modelFile()
        return f.exists() && f.isFile && f.length() >= minModelBytes
    }

    fun installedBytes(): Long {
        val f = modelFile()
        return if (f.exists() && f.isFile) f.length() else 0L
    }

    fun deletePack(): Boolean {
        if (!packDir.exists()) return true
        return packDir.deleteRecursively()
    }

    suspend fun downloadPack(
        onProgress: (DownloadProgressSnapshot) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        packDir.mkdirs()
        val targetFile = modelFile()
        val tmpFile = File(packDir, "$MODEL_NAME.part")
        var existing = if (tmpFile.exists()) tmpFile.length() else 0L
        if (existing > TOTAL_EXPECTED_BYTES) {
            tmpFile.delete()
            existing = 0L
        }

        var conn: HttpURLConnection? = null
        try {
            val startedMs = SystemClock.elapsedRealtime()
            var lastEmitMs = startedMs
            conn = (URL(modelUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 15_000
                readTimeout = 60_000
                setRequestProperty("User-Agent", "MalNote-Android")
                if (existing > 0L) setRequestProperty("Range", "bytes=$existing-")
            }
            val code = conn.responseCode
            val appendMode = (code == HttpURLConnection.HTTP_PARTIAL && existing > 0L)
            if (code == 416 && existing >= minModelBytes) {
                if (targetFile.exists()) targetFile.delete()
                tmpFile.renameTo(targetFile)
                return@withContext Result.success(Unit)
            }
            if (code !in 200..299 && !appendMode) {
                return@withContext Result.failure(IllegalStateException("AI 정리 모델 다운로드 실패 ($code)"))
            }

            var downloaded = if (appendMode) existing else 0L
            conn.inputStream.use { input ->
                FileOutputStream(tmpFile, appendMode).use { output ->
                    val buf = ByteArray(64 * 1024)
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
                            onProgress(DownloadProgressSnapshot(downloaded.coerceAtMost(TOTAL_EXPECTED_BYTES), TOTAL_EXPECTED_BYTES, rate))
                        }
                    }
                }
            }
            val rate = DownloadProgressTracker.computeRate(downloaded, SystemClock.elapsedRealtime() - startedMs)
            onProgress(DownloadProgressSnapshot(downloaded.coerceAtMost(TOTAL_EXPECTED_BYTES), TOTAL_EXPECTED_BYTES, rate))

            if (downloaded < minModelBytes) {
                return@withContext Result.failure(IllegalStateException("모델 파일이 불완전해요. 다시 시도해 주세요."))
            }
            if (targetFile.exists()) targetFile.delete()
            if (!tmpFile.renameTo(targetFile)) {
                return@withContext Result.failure(IllegalStateException("모델 파일 저장에 실패했어요."))
            }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            // Keep .part for seamless resume
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            conn?.disconnect()
        }
    }

    companion object {
        const val RELATIVE_DIR = "models/kanana-nano-2.1b"
        const val MODEL_NAME = "kanana-nano-2.1b-instruct.Q4_K_M.gguf"
        const val MODEL_URL =
            "https://huggingface.co/mradermacher/kanana-nano-2.1b-instruct-GGUF/resolve/main/$MODEL_NAME"
        const val TOTAL_EXPECTED_BYTES = 1_393_493_664L
        const val MIN_MODEL_BYTES = 1_350_000_000L
    }
}
