package com.malnote.app

import com.malnote.app.domain.MeetingSummaryEngine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun summarize_filtersHallucinationsOnCasualNote_andPreservesGroundedMeetingFacts() = runBlocking {
        // Case A: casual note with zero dates/owners — fabricated bullets must be dropped -> "- 없음"
        val casualOut = MeetingSummaryEngine.summarize(
            transcript = "오늘 점심은 김치찌개 먹었고 오후에는 잠깐 산책했다. 날씨가 좀 춥네.",
            onProgress = { _, _, _ -> },
            generate = { prompt, _ ->
                assertTrue(prompt.contains("예시 원문:"))
                """
                제목: 점심 식사
                
                ## 대화 요약
                - 김치찌개를 먹고 산책함
                
                ## 확인된 일정·할 일
                - 2027년 5월 12일 김대리 보고서 제출
                - 예산 500만원 집행
                ---
                이렇게 정리할 수 있습니다.
                """.trimIndent()
            }
        )
        assertFalse(casualOut.contains("5월 12일"))
        assertFalse(casualOut.contains("김대리"))
        assertFalse(casualOut.contains("500만원"))
        assertFalse(casualOut.contains("이렇게 정리"))
        assertTrue(casualOut.contains("- 없음"))

        // Case B: real meeting — keeps 350만원, 수요일 오후 2시, 민수님; drops invented 500만원 & 금요일 10시
        val meetingOut = MeetingSummaryEngine.summarize(
            transcript = "이번 분기 예산은 350만원으로 확정하고 다음 주 수요일 오후 2시에 시안 리뷰하기로 했습니다. 디자인 수정은 민수님이 맡아주세요.",
            onProgress = { _, _, _ -> },
            generate = { _, _ ->
                """
                제목: 예산 확정 회의
                
                ## 대화 요약
                - 예산 350만원 확정
                
                ## 확인된 일정·할 일
                - 다음 주 수요일 오후 2시 시안 리뷰
                - 민수님 디자인 수정
                - 추가 예산 500만원 신청
                - 10시 회의록 재전송
                """.trimIndent()
            }
        )
        assertTrue(meetingOut.contains("350만원"))
        assertTrue(meetingOut.contains("수요일 오후 2시"))
        assertTrue(meetingOut.contains("민수님"))
        assertFalse(meetingOut.contains("500만원"))
        assertFalse(meetingOut.contains("10시"))
        assertEquals("예산 확정 회의", MeetingSummaryEngine.extractSuggestedTitle(meetingOut))
    }

    @Test
    fun summarize_usesMapReduceForLong60MinTranscript() = runBlocking {
        val longTranscript = (1..260).joinToString("\n") { "회의 내용 $it 번: 예산 500만원 확정 및 금요일 보고." }
        val longSteps = mutableListOf<String>()
        var longCalls = 0
        val longOut = MeetingSummaryEngine.summarize(
            transcript = longTranscript,
            onProgress = { _, _, label -> longSteps.add(label) },
            generate = { prompt, _ ->
                longCalls++
                if (prompt.contains("같은 형식으로 통합해라")) "제목: 예산 확정 회의\n\n## 대화 요약\n- 예산 500만원 확정\n\n## 확인된 일정·할 일\n- 없음"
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
        assertNull(MeetingSummaryEngine.extractSuggestedTitle("## 대화 요약\n- 내용 없음"))
    }
}
