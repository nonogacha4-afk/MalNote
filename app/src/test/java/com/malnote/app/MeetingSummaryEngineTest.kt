package com.malnote.app

import com.malnote.app.domain.MeetingSummaryEngine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MeetingSummaryEngineTest {

    @Test
    fun splitTranscriptForSummary_preservesEveryLineOnLong60MinMeeting() {
        val lines = (1..300).map { "화자 ${(it % 3) + 1}: 안건 $it 번 항목에 대해 2027년 1월 ${it % 28 + 1}일까지 검토합니다." }
        val longTranscript = lines.joinToString("\n")
        assertTrue(longTranscript.length > 10_000)

        val chunks = MeetingSummaryEngine.splitTranscriptForSummary(longTranscript, maxChars = 2_200)
        assertTrue(chunks.size >= 5)
        chunks.forEach { assertTrue("chunk too large: ${it.length}", it.length <= 2_200) }

        val reconstructed = chunks.joinToString("\n")
        assertTrue(reconstructed.contains("안건 1 번"))
        assertTrue(reconstructed.contains("안건 300 번"))
        assertEquals(longTranscript.replace("\n", "").length, reconstructed.replace("\n", "").length)
    }

    @Test
    fun summarize_usesSinglePassForShortNotes_andMapReduceForLongMeetings() = runBlocking {
        val shortSteps = mutableListOf<String>()
        var shortCalls = 0
        val shortOut = MeetingSummaryEngine.summarize(
            transcript = "오늘 오후 3시에 디자인 리뷰를 진행합니다.",
            onProgress = { _, _, label -> shortSteps.add(label) },
            generate = { prompt, _ ->
                shortCalls++
                assertTrue(prompt.contains("<|begin_of_text|>"))
                assertTrue(prompt.contains("<|start_header_id|>assistant<|end_header_id|>"))
                "제목: 디자인 리뷰 일정\n\n## 핵심 요약\n- 오후 3시 진행"
            }
        )
        assertEquals(1, shortCalls)
        assertEquals(listOf("회의록 정리 중…"), shortSteps)
        assertEquals("디자인 리뷰 일정", MeetingSummaryEngine.extractSuggestedTitle(shortOut))

        val longTranscript = (1..260).joinToString("\n") { "회의 내용 $it 번: 예산 500만원 확정 및 금요일 보고." }
        val longSteps = mutableListOf<String>()
        var longCalls = 0
        val longOut = MeetingSummaryEngine.summarize(
            transcript = longTranscript,
            onProgress = { _, _, label -> longSteps.add(label) },
            generate = { prompt, _ ->
                longCalls++
                if (prompt.contains("최종 회의록")) "제목: 예산 확정 회의\n\n## 핵심 요약\n- 예산 500만원 확정"
                else "- 예산 500만원 보고"
            }
        )
        assertTrue("Expected Map-Reduce (>3 calls), got $longCalls", longCalls > 3)
        assertTrue(longSteps.first().startsWith("회의록 분석 중 (1/"))
        assertEquals("최종 회의록 통합 중…", longSteps.last())
        assertEquals("예산 확정 회의", MeetingSummaryEngine.extractSuggestedTitle(longOut))
    }

    @Test
    fun extractSuggestedTitle_returnsNullWhenMissing() {
        assertNull(MeetingSummaryEngine.extractSuggestedTitle("## 핵심 요약\n- 내용 없음"))
    }
}
