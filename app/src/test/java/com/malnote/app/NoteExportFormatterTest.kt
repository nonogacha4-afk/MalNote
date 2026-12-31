package com.malnote.app

import com.malnote.app.domain.NoteExportFormatter
import com.malnote.app.domain.NoteSource
import com.malnote.app.domain.TimeOfDayBucket
import com.malnote.app.domain.TranscriptSegment
import com.malnote.app.domain.VoiceNote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class NoteExportFormatterTest {

    private val zone = ZoneId.of("Asia/Seoul")

    private fun sampleNote(source: NoteSource = NoteSource.RECORDED): VoiceNote = VoiceNote(
        id = 10L,
        title = "병원 예약 통화",
        createdAtMillis = LocalDateTime.of(2026, 12, 31, 14, 30).atZone(zone).toInstant().toEpochMilli(),
        durationMs = 95_000L,
        timeOfDay = TimeOfDayBucket.AFTERNOON,
        placeLabel = "통화녹음",
        audioPath = "call.m4a",
        transcriptText = "다음주 화요일 오전 10시에 내원하시면 됩니다.",
        source = source
    )

    @Test
    fun formatPlainText_includesHeaderAndTimestampedSegments() {
        val segs = listOf(
            TranscriptSegment(startMs = 0L, endMs = 4000L, text = "안녕하세요 예약 확인합니다."),
            TranscriptSegment(startMs = 65_000L, endMs = 70_000L, text = "화요일 오전 10시입니다.")
        )
        val out = NoteExportFormatter.formatPlainText(sampleNote(NoteSource.IMPORTED), segs, zone)
        assertTrue(out.contains("병원 예약 통화"))
        assertTrue(out.contains("2026년 12월 31일 14:30 · 오후 · 통화녹음 · 01:35 · 불러온 파일"))
        assertTrue(out.contains("[00:00] 안녕하세요 예약 확인합니다."))
        assertTrue(out.contains("[01:05] 화요일 오전 10시입니다."))
    }

    @Test
    fun formatMarkdown_formatsTitleBlockquoteAndBulletTimestamps() {
        val segs = listOf(
            TranscriptSegment(startMs = 12_000L, endMs = 16_000L, text = "서류 지참 필요")
        )
        val md = NoteExportFormatter.formatMarkdown(sampleNote(), segs, zone)
        assertTrue(md.startsWith("# 병원 예약 통화"))
        assertTrue(md.contains("> 2026년 12월 31일 14:30 · 오후 · 통화녹음 · 01:35 · 직접 녹음"))
        assertTrue(md.contains("- **`00:12`** 서류 지참 필요"))
    }

    @Test
    fun formatMarkdown_fallsBackToTranscriptTextWhenSegmentsEmpty() {
        val md = NoteExportFormatter.formatMarkdown(sampleNote(), emptyList(), zone)
        assertTrue(md.contains("다음주 화요일 오전 10시에 내원하시면 됩니다."))
    }

    @Test
    fun stripAudioExtension_removesLastExtensionSafely() {
        assertEquals("통화 녹음 김철수", NoteExportFormatter.stripAudioExtension("통화 녹음 김철수.m4a"))
        assertEquals("meeting.v2", NoteExportFormatter.stripAudioExtension("meeting.v2.mp3"))
        assertEquals("불러온 음성", NoteExportFormatter.stripAudioExtension("   "))
    }

    @Test
    fun parseDateMillisFromFileName_parsesGalaxy6DigitAnd8DigitPatterns() {
        val sixDigit = NoteExportFormatter.parseDateMillisFromFileName("통화 녹음 삼성병원_261231_143025.m4a", zone)
        assertNotNull(sixDigit)
        val dt6 = Instant.ofEpochMilli(sixDigit!!).atZone(zone)
        assertEquals(2026, dt6.year)
        assertEquals(12, dt6.monthValue)
        assertEquals(31, dt6.dayOfMonth)
        assertEquals(14, dt6.hour)
        assertEquals(30, dt6.minute)

        val eightDigit = NoteExportFormatter.parseDateMillisFromFileName("REC_20261105-091500.wav", zone)
        assertNotNull(eightDigit)
        val dt8 = Instant.ofEpochMilli(eightDigit!!).atZone(zone)
        assertEquals(2026, dt8.year)
        assertEquals(11, dt8.monthValue)
        assertEquals(5, dt8.dayOfMonth)
        assertEquals(9, dt8.hour)
    }

    @Test
    fun parseDateMillisFromFileName_returnsNullForNonDateOrInvalidDates() {
        assertNull(NoteExportFormatter.parseDateMillisFromFileName("voice_memo_final.mp3", zone))
        assertNull(NoteExportFormatter.parseDateMillisFromFileName("call_20261399_250000.m4a", zone))
    }
}
