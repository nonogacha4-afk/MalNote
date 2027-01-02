package com.malnote.app.audio

import android.content.Context
import android.os.SystemClock
import com.malnote.app.domain.AsrModelMode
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

data class PackFileSpec(
    val relativePath: String,
    val url: String,
    val expectedBytes: Long,
    val minBytes: Long = (expectedBytes * 0.98).toLong().coerceAtLeast(1L)
)

data class AsrModelPackSpec(
    val mode: AsrModelMode,
    val relativeDir: String,
    val displayName: String,
    val shortHint: String,
    val files: List<PackFileSpec>,
    val totalBytes: Long = files.sumOf { it.expectedBytes }
)

/**
 * Unified on-demand pack manager for downloadable high-precision offline ASR models.
 * Currently manages Kakao `Kanana-2-o-1.3b` (`decoder.gguf` from Hugging Face +
 * `kanana_audio_encoder.onnx` FP16 & `mel_filters.bin` from GitHub Release `kanana-pack-v1`).
 * Supports resume-friendly per-file `.part` downloads, atomic rename, cancellation, and deletion.
 */
class AsrModelPackManager(
    val modelsRootDir: File,
    private val specsByMode: Map<AsrModelMode, AsrModelPackSpec> = DEFAULT_SPECS
) {
    constructor(context: Context) : this(File(context.filesDir, MODELS_DIR_NAME))

    fun specFor(mode: AsrModelMode): AsrModelPackSpec? = specsByMode[mode]

    fun packDir(mode: AsrModelMode): File {
        val spec = requireNotNull(specsByMode[mode]) { "No downloadable pack spec for $mode" }
        return File(modelsRootDir, spec.relativeDir)
    }

    fun fileFor(mode: AsrModelMode, relativePath: String): File =
        File(packDir(mode), relativePath)

    fun isInstalled(mode: AsrModelMode): Boolean {
        val spec = specsByMode[mode] ?: return false
        val dir = File(modelsRootDir, spec.relativeDir)
        return spec.files.all { fs ->
            val f = File(dir, fs.relativePath)
            f.exists() && f.isFile && f.length() >= fs.minBytes
        }
    }

    fun installedBytes(mode: AsrModelMode): Long {
        val spec = specsByMode[mode] ?: return 0L
        val dir = File(modelsRootDir, spec.relativeDir)
        return spec.files.sumOf { fs ->
            val f = File(dir, fs.relativePath)
            if (f.exists() && f.isFile) f.length() else 0L
        }
    }

    fun deletePack(mode: AsrModelMode): Boolean {
        val spec = specsByMode[mode] ?: return true
        val dir = File(modelsRootDir, spec.relativeDir)
        if (!dir.exists()) return true
        return dir.deleteRecursively()
    }

    suspend fun downloadPack(
        mode: AsrModelMode,
        onProgress: (DownloadProgressSnapshot) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val spec = specsByMode[mode]
            ?: return@withContext Result.failure(IllegalArgumentException("지원하지 않는 모델 팩이에요: $mode"))
        val dir = File(modelsRootDir, spec.relativeDir)
        dir.mkdirs()

        val totalExpected = spec.totalBytes
        var completedBytes = 0L
        val startedMs = SystemClock.elapsedRealtime()
        var lastEmitMs = startedMs

        try {
            for (fs in spec.files) {
                coroutineContext.ensureActive()
                val targetFile = File(dir, fs.relativePath)
                targetFile.parentFile?.mkdirs()

                if (targetFile.exists() && targetFile.length() >= fs.minBytes) {
                    completedBytes += targetFile.length()
                    val rate = DownloadProgressTracker.computeRate(completedBytes, SystemClock.elapsedRealtime() - startedMs)
                    onProgress(DownloadProgressSnapshot(completedBytes.coerceAtMost(totalExpected), totalExpected, rate))
                    continue
                }

                val tmpFile = File(dir, "${fs.relativePath}.part")
                tmpFile.parentFile?.mkdirs()
                var existing = if (tmpFile.exists()) tmpFile.length() else 0L
                if (existing > fs.expectedBytes) {
                    tmpFile.delete()
                    existing = 0L
                }

                var conn: HttpURLConnection? = null
                try {
                    conn = (URL(fs.url).openConnection() as HttpURLConnection).apply {
                        instanceFollowRedirects = true
                        connectTimeout = 15_000
                        readTimeout = 60_000
                        setRequestProperty("User-Agent", "MalNote-Android")
                        if (existing > 0L) {
                            setRequestProperty("Range", "bytes=$existing-")
                        }
                    }
                    val code = conn.responseCode
                    if (code == HttpURLConnection.HTTP_PARTIAL || (code == 416 && existing >= fs.minBytes)) {
                        if (code == 416) {
                            if (targetFile.exists()) targetFile.delete()
                            if (!tmpFile.renameTo(targetFile)) {
                                return@withContext Result.failure(IllegalStateException("파일 저장 실패: ${fs.relativePath}"))
                            }
                            completedBytes += targetFile.length()
                            continue
                        }
                    } else if (code in 200..299) {
                        existing = 0L
                    } else {
                        return@withContext Result.failure(
                            IllegalStateException("${spec.displayName} 다운로드 실패 ($code)")
                        )
                    }

                    val appendMode = (code == HttpURLConnection.HTTP_PARTIAL && existing > 0L)
                    var fileBytes = if (appendMode) existing else 0L

                    conn.inputStream.use { input ->
                        FileOutputStream(tmpFile, appendMode).use { output ->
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
                                    val totalDone = (completedBytes + fileBytes).coerceAtMost(totalExpected)
                                    val rate = DownloadProgressTracker.computeRate(totalDone, nowMs - startedMs)
                                    onProgress(DownloadProgressSnapshot(totalDone, totalExpected, rate))
                                }
                            }
                        }
                    }

                    if (fileBytes < fs.minBytes) {
                        return@withContext Result.failure(
                            IllegalStateException("${fs.relativePath} 파일이 불완전해요. 다시 시도해 주세요.")
                        )
                    }
                    if (targetFile.exists()) targetFile.delete()
                    if (!tmpFile.renameTo(targetFile)) {
                        return@withContext Result.failure(
                            IllegalStateException("${fs.relativePath} 저장에 실패했어요.")
                        )
                    }
                    completedBytes += targetFile.length()
                } finally {
                    conn?.disconnect()
                }
            }

            val elapsedMs = SystemClock.elapsedRealtime() - startedMs
            val rate = DownloadProgressTracker.computeRate(completedBytes, elapsedMs)
            onProgress(DownloadProgressSnapshot(completedBytes.coerceAtMost(totalExpected), totalExpected, rate))

            if (!isInstalled(mode)) {
                return@withContext Result.failure(IllegalStateException("${spec.displayName} 팩 검증에 실패했어요."))
            }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    companion object {
        const val MODELS_DIR_NAME = "models"
        const val KANANA_GH_BASE = "https://github.com/nonogacha4-afk/MalNote/releases/download/kanana-pack-v1"
        const val KANANA_HF_DECODER =
            "https://huggingface.co/JunhoKang/kanana-2-o-1.3b-asr-gguf/resolve/main/decoder.gguf"

        val KANANA_SPEC = AsrModelPackSpec(
            mode = AsrModelMode.KANANA_2,
            relativeDir = "kanana-2-o-1.3b",
            displayName = "Kanana 2.0",
            shortHint = "약 1.13 GB · 카카오 한국어 특화",
            files = listOf(
                PackFileSpec("decoder.gguf", KANANA_HF_DECODER, 946_011_552L),
                PackFileSpec("kanana_audio_encoder.onnx", "$KANANA_GH_BASE/kanana_audio_encoder.onnx", 266_990_962L),
                PackFileSpec("mel_filters.bin", "$KANANA_GH_BASE/mel_filters.bin", 102_912L)
            ),
            totalBytes = 1_213_105_426L
        )

        val DEFAULT_SPECS: Map<AsrModelMode, AsrModelPackSpec> = mapOf(
            AsrModelMode.KANANA_2 to KANANA_SPEC
        )
    }
}
