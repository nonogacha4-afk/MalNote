package com.malnote.app

import com.malnote.app.domain.SpeakerAttributionEngine
import com.malnote.app.domain.SpeakerTurn
import com.malnote.app.domain.TranscriptSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpeakerAttributionTest {

    @Test
    fun assignSpeakers_matchesByMaxOverlapNormalizesAndIsIdempotent() {
        val segs = listOf(
            TranscriptSegment(id = 1L, startMs = 0L, endMs = 3000L, text = "[화자 9] 안녕하세요"),
            TranscriptSegment(id = 2L, startMs = 3500L, endMs = 6000L, text = "네 반갑습니다"),
            TranscriptSegment(id = 3L, startMs = 6200L, endMs = 8000L, text = "회의 시작할게요")
        )
        val turns = listOf(
            SpeakerTurn(startMs = 0L, endMs = 3100L, speaker = 7),
            SpeakerTurn(startMs = 3400L, endMs = 6100L, speaker = 2),
            SpeakerTurn(startMs = 6150L, endMs = 8200L, speaker = 7)
        )
        val assigned = SpeakerAttributionEngine.assignSpeakers(segs, turns)
        assertEquals("[화자 1] 안녕하세요", assigned[0].text)
        assertEquals("[화자 2] 네 반갑습니다", assigned[1].text)
        assertEquals("[화자 1] 회의 시작할게요", assigned[2].text)
        assertEquals(1L, assigned[0].id)
    }

    @Test
    fun assignSpeakers_fallsBackToNearestTurnWithin1500ms() {
        val segs = listOf(
            TranscriptSegment(startMs = 1000L, endMs = 2000L, text = "조금 뒤 말"),
            TranscriptSegment(startMs = 10000L, endMs = 11000L, text = "먼 구간")
        )
        val turns = listOf(SpeakerTurn(startMs = 0L, endMs = 200L, speaker = 3))
        val assigned = SpeakerAttributionEngine.assignSpeakers(segs, turns)
        assertEquals("[화자 1] 조금 뒤 말", assigned[0].text)
        assertEquals("먼 구간", assigned[1].text)
    }

    @Test
    fun parseSpeakerPrefix_extractsSpeakerNumberAndBody() {
        val (spk, body) = SpeakerAttributionEngine.parseSpeakerPrefix("[화자 2] 네 알겠습니다.")
        assertEquals(2, spk)
        assertEquals("네 알겠습니다.", body)

        val (noSpk, raw) = SpeakerAttributionEngine.parseSpeakerPrefix("화자 표시 없음")
        assertNull(noSpk)
        assertEquals("화자 표시 없음", raw)
    }
}
