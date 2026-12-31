package com.malnote.app.audio

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.malnote.app.domain.NoteExportFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class ImportedAudioFile(
    val localPath: String,
    val displayTitle: String,
    val createdAtMillis: Long,
    val durationMs: Long
)

/**
 * Copies a user-selected audio file (call recording, M4A, MP3, WAV) into app-private storage
 * and extracts its display title, duration, and best-effort creation date.
 */
object AudioImportHelper {

    suspend fun importFromUri(context: Context, uri: Uri): Result<ImportedAudioFile> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cr = context.contentResolver
                var displayName = "imported_audio.m4a"
                var lastModifiedMs = 0L

                cr.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME, DocumentsContract.Document.COLUMN_LAST_MODIFIED),
                    null,
                    null,
                    null
                )?.use { c ->
                    if (c.moveToFirst()) {
                        val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIdx >= 0 && !c.isNull(nameIdx)) {
                            displayName = c.getString(nameIdx)
                        }
                        val modIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                        if (modIdx >= 0 && !c.isNull(modIdx)) {
                            lastModifiedMs = c.getLong(modIdx)
                        }
                    }
                }

                val ext = displayName.substringAfterLast('.', "m4a")
                    .lowercase()
                    .filter { it.isLetterOrDigit() }
                    .ifBlank { "m4a" }
                val dir = File(context.filesDir, "recordings").apply { mkdirs() }
                val outFile = File(dir, "import_${System.currentTimeMillis()}.$ext")

                val copiedBytes = cr.openInputStream(uri)?.use { input ->
                    FileOutputStream(outFile).use { output ->
                        input.copyTo(output)
                    }
                } ?: error("선택한 음성 파일을 열 수 없어요.")

                if (copiedBytes <= 0L || !outFile.exists()) {
                    outFile.delete()
                    error("비어 있는 음성 파일이에요.")
                }

                val durationMs = readDurationMs(outFile.absolutePath)
                val createdAtMillis = NoteExportFormatter.parseDateMillisFromFileName(displayName)
                    ?: lastModifiedMs.takeIf { it > 0L }
                    ?: System.currentTimeMillis()

                ImportedAudioFile(
                    localPath = outFile.absolutePath,
                    displayTitle = NoteExportFormatter.stripAudioExtension(displayName),
                    createdAtMillis = createdAtMillis,
                    durationMs = durationMs
                )
            }
        }

    private fun readDurationMs(audioPath: String): Long {
        val mmr = MediaMetadataRetriever()
        return try {
            mmr.setDataSource(audioPath)
            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        } catch (_: Throwable) {
            0L
        } finally {
            runCatching { mmr.release() }
        }
    }
}
