package com.malnote.app.domain

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Pure formatters for plain-text / Markdown note export and Korean filename date extraction
 * (e.g. Samsung Galaxy call recording filenames).
 */
object NoteExportFormatter {

    private val DISPLAY_DATE_FMT = DateTimeFormatter.ofPattern("yyyy년 M월 d일 HH:mm", Locale.KOREA)
    private val REGEX_8_DIGIT = Regex("""(20\d{2})(\d{2})(\d{2})[_-](\d{2})(\d{2})(\d{2})""")
    private val REGEX_DASHED = Regex("""(20\d{2})-(\d{2})-(\d{2})[-_\s](\d{2})-(\d{2})-(\d{2})""")
    private val REGEX_6_DIGIT = Regex("""(?<!\d)(\d{2})(\d{2})(\d{2})_(\d{2})(\d{2})(\d{2})(?!\d)""")

    fun formatPlainText(
        note: VoiceNote,
        segments: List<TranscriptSegment>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        if (com.malnote.app.bridge.BloodNativeBridge.isNativeActive) {
            val offsetMin = zoneId.rules.getOffset(Instant.ofEpochMilli(note.createdAtMillis)).totalSeconds / 60
            com.malnote.app.bridge.BloodNativeBridge.formatPlainText(note, segments, offsetMin)?.let { return it }
        }
        val dt = Instant.ofEpochMilli(note.createdAtMillis).atZone(zoneId).format(DISPLAY_DATE_FMT)
        val sourceLabel = if (note.source == NoteSource.IMPORTED) "불러온 파일" else "직접 녹음"
        return buildString {
            appendLine(note.title)
            appendLine("$dt · ${note.timeOfDay.label} · ${note.placeLabel} · ${TimestampFormatter.formatMs(note.durationMs)} · $sourceLabel")
            appendLine()
            val bodyLines = segments.filter { it.text.isNotBlank() }
            if (bodyLines.isNotEmpty()) {
                bodyLines.forEachIndexed { idx, seg ->
                    append("[${TimestampFormatter.formatMs(seg.startMs)}] ${seg.text.trim()}")
                    if (idx < bodyLines.lastIndex) appendLine()
                }
            } else {
                append(note.transcriptText.trim())
            }
        }.trimEnd()
    }

    fun formatMarkdown(
        note: VoiceNote,
        segments: List<TranscriptSegment>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        if (com.malnote.app.bridge.BloodNativeBridge.isNativeActive) {
            val offsetMin = zoneId.rules.getOffset(Instant.ofEpochMilli(note.createdAtMillis)).totalSeconds / 60
            com.malnote.app.bridge.BloodNativeBridge.formatMarkdown(note, segments, offsetMin)?.let { return it }
        }
        val dt = Instant.ofEpochMilli(note.createdAtMillis).atZone(zoneId).format(DISPLAY_DATE_FMT)
        val sourceLabel = if (note.source == NoteSource.IMPORTED) "불러온 파일" else "직접 녹음"
        return buildString {
            appendLine("# ${note.title}")
            appendLine()
            appendLine("> $dt · ${note.timeOfDay.label} · ${note.placeLabel} · ${TimestampFormatter.formatMs(note.durationMs)} · $sourceLabel")
            appendLine()
            val bodyLines = segments.filter { it.text.isNotBlank() }
            if (bodyLines.isNotEmpty()) {
                bodyLines.forEachIndexed { idx, seg ->
                    append("- **`${TimestampFormatter.formatMs(seg.startMs)}`** ${seg.text.trim()}")
                    if (idx < bodyLines.lastIndex) appendLine()
                }
            } else if (note.transcriptText.isNotBlank()) {
                append(note.transcriptText.trim())
            }
        }.trimEnd()
    }

    fun stripAudioExtension(fileName: String): String {
        com.malnote.app.bridge.BloodNativeBridge.stripAudioExtension(fileName)?.let { return it }
        val trimmed = fileName.trim()
        val dot = trimmed.lastIndexOf('.')
        val base = if (dot > 0) trimmed.substring(0, dot) else trimmed
        return base.ifBlank { "불러온 음성" }
    }

    fun parseDateMillisFromFileName(
        fileName: String,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long? {
        if (com.malnote.app.bridge.BloodNativeBridge.isNativeActive) {
            val offsetMin = zoneId.rules.getOffset(Instant.now()).totalSeconds / 60
            com.malnote.app.bridge.BloodNativeBridge.parseDateMillisFromFileName(fileName, offsetMin)?.let { (_, ms) ->
                return ms
            }
        }
        REGEX_8_DIGIT.find(fileName)?.let { m ->
            val (y, mo, d, h, mi, s) = m.destructured
            return toEpochSafely(y.toInt(), mo.toInt(), d.toInt(), h.toInt(), mi.toInt(), s.toInt(), zoneId)
        }
        REGEX_DASHED.find(fileName)?.let { m ->
            val (y, mo, d, h, mi, s) = m.destructured
            return toEpochSafely(y.toInt(), mo.toInt(), d.toInt(), h.toInt(), mi.toInt(), s.toInt(), zoneId)
        }
        REGEX_6_DIGIT.find(fileName)?.let { m ->
            val (yy, mo, d, h, mi, s) = m.destructured
            val year = 2000 + yy.toInt()
            return toEpochSafely(year, mo.toInt(), d.toInt(), h.toInt(), mi.toInt(), s.toInt(), zoneId)
        }
        return null
    }

    private fun toEpochSafely(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
        second: Int,
        zoneId: ZoneId
    ): Long? = runCatching {
        LocalDateTime.of(year, month, day, hour, minute, second).atZone(zoneId).toInstant().toEpochMilli()
    }.getOrNull()
}
