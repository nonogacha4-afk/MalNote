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

    @Test
    fun mergeSpeakerTurns_filtersBlipsMergesGapsAndNormalizesIds() {
        val raw = listOf(
            SpeakerTurn(startMs = 2000L, endMs = 4000L, speaker = 9),
            SpeakerTurn(startMs = 0L, endMs = 1500L, speaker = 5),
            SpeakerTurn(startMs = 1600L, endMs = 1700L, speaker = 9), // 100ms noise blip
            SpeakerTurn(startMs = 1800L, endMs = 1950L, speaker = 5), // 150ms noise blip
            SpeakerTurn(startMs = 4500L, endMs = 6000L, speaker = 9)  // 500ms gap -> merges
        )
        val merged = SpeakerAttributionEngine.mergeSpeakerTurns(raw, maxGapMs = 600L, maxTurnMs = 25_000L, minTurnMs = 250L)
        assertEquals(2, merged.size)
        assertEquals(SpeakerTurn(0L, 1500L, 1), merged[0])
        assertEquals(SpeakerTurn(2000L, 6000L, 2), merged[1])
    }

    @Test
    fun speakerCountHint_exposesExpectedLabelsAndClusterCounts() {
        assertEquals(
            listOf("자동" to -1, "2명" to 2, "3명" to 3, "4명" to 4),
            com.malnote.app.domain.SpeakerCountHint.entries.map { it.label to it.numClusters }
        )
    }
}
