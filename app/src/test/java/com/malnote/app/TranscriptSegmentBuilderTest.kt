package com.malnote.app

import com.malnote.app.domain.TranscriptSegmentBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TranscriptSegmentBuilderTest {

    @Test
    fun buildSegments_joinsSentencePieceTokensAndAppliesChunkOffset() {
        val tokens = listOf("▁안녕", "하세요", "▁오늘", "▁날씨", "▁좋아요")
        val ts = floatArrayOf(0.1f, 0.3f, 0.6f, 0.9f, 1.2f)
        val segs = TranscriptSegmentBuilder.buildSegments(tokens, ts, chunkOffsetMs = 10_000L)
        assertEquals(1, segs.size)
        assertEquals("안녕하세요 오늘 날씨 좋아요", segs[0].text)
        assertEquals(10_100L, segs[0].startMs)
        assertTrue(segs[0].endMs >= segs[0].startMs)
    }

    @Test
    fun buildSegments_splitsOnPunctuationAndLongSilenceGaps() {
        val tokens = listOf("▁첫째", "▁문장.", "▁둘째", "▁문장", "▁계속", "▁그리고", "▁다음")
        val ts = floatArrayOf(0.0f, 0.4f, 0.8f, 1.1f, 1.4f, 3.0f, 3.3f)
        val segs = TranscriptSegmentBuilder.buildSegments(tokens, ts)
        assertEquals(3, segs.size)
        assertEquals("첫째 문장.", segs[0].text)
        assertEquals("둘째 문장 계속", segs[1].text)
        assertEquals("그리고 다음", segs[2].text)
        assertTrue(segs[1].startMs >= segs[0].startMs)
        assertTrue(segs[2].startMs > segs[1].startMs)
    }

    @Test
    fun buildSegments_fallsBackCleanlyWhenTokensEmpty() {
        val segs = TranscriptSegmentBuilder.buildSegments(
            tokens = emptyList(),
            timestampsSec = floatArrayOf(),
            chunkOffsetMs = 5000L,
            fallbackText = "안녕하세요 테스트입니다",
            chunkDurationMs = 3000L
        )
        assertEquals(1, segs.size)
        assertEquals("안녕하세요 테스트입니다", segs[0].text)
        assertEquals(5000L, segs[0].startMs)
        assertEquals(8000L, segs[0].endMs)
    }

    @Test
    fun buildSegments_returnsEmptyWhenBothTokensAndFallbackEmpty() {
        assertTrue(TranscriptSegmentBuilder.buildSegments(emptyList(), floatArrayOf()).isEmpty())
    }

    @Test
    fun deriveAutoTitle_usesFirstClauseAndTruncatesLongText() {
        assertEquals("오늘 병원 예약", TranscriptSegmentBuilder.deriveAutoTitle("오늘 병원 예약. 다음주 월요일 오전 10시", "기본 제목"))
        assertEquals("기본 제목", TranscriptSegmentBuilder.deriveAutoTitle("   ", "기본 제목"))
        val longTitle = TranscriptSegmentBuilder.deriveAutoTitle("이것은 아주 길어서 자동으로 잘려야 하는 음성 메모 제목 테스트입니다", "기본 제목")
        assertTrue(longTitle.endsWith("…"))
        assertTrue(longTitle.length <= 23)
    }
}
