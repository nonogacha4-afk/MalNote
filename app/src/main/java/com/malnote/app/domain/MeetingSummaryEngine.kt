package com.malnote.app.domain

/**
 * Pure domain engine for 60-minute Korean meeting minutes summarization using
 * `Kanana-nano-2.1B-Instruct` with automatic Map-Reduce chunking so zero content is dropped.
 */
object MeetingSummaryEngine {

    const val SINGLE_PASS_LIMIT_CHARS = 2_500
    const val CHUNK_MAX_CHARS = 2_200

    private const val BOS = "<|begin_of_text|>"
    private const val HDR_START = "<|start_header_id|>"
    private const val HDR_END = "<|end_header_id|>"
    private const val EOT = "<|eot_id|>"

    private fun wrapChat(systemPrompt: String, userPrompt: String): String =
        "$BOS${HDR_START}system$HDR_END\n\n$systemPrompt$EOT" +
            "${HDR_START}user$HDR_END\n\n$userPrompt$EOT" +
            "${HDR_START}assistant$HDR_END\n\n"

    /**
     * Splits long meeting transcripts cleanly along newline or sentence boundaries without
     * losing any characters.
     */
    fun splitTranscriptForSummary(transcript: String, maxChars: Int = CHUNK_MAX_CHARS): List<String> {
        val clean = transcript.trim()
        if (clean.isEmpty()) return emptyList()
        if (clean.length <= maxChars) return listOf(clean)

        val chunks = mutableListOf<String>()
        val lines = clean.lines()
        val buf = StringBuilder()

        fun flush() {
            val s = buf.toString().trim()
            if (s.isNotEmpty()) chunks.add(s)
            buf.setLength(0)
        }

        for (rawLine in lines) {
            var line = rawLine.trim()
            if (line.isEmpty()) continue
            while (line.length > maxChars) {
                if (buf.isNotEmpty()) flush()
                val cut = findSentenceBreak(line, maxChars)
                chunks.add(line.substring(0, cut).trim())
                line = line.substring(cut).trim()
            }
            if (line.isEmpty()) continue
            val addedLen = if (buf.isEmpty()) line.length else buf.length + 1 + line.length
            if (addedLen > maxChars && buf.isNotEmpty()) {
                flush()
            }
            if (buf.isNotEmpty()) buf.append('\n')
            buf.append(line)
        }
        flush()
        return chunks
    }

    private fun findSentenceBreak(text: String, maxChars: Int): Int {
        val searchStart = (maxChars * 2) / 3
        for (i in maxChars downTo searchStart) {
            val ch = text[i - 1]
            if (ch == '.' || ch == '?' || ch == '!' || ch == ' ') {
                return i
            }
        }
        return maxChars
    }

    fun buildSinglePassPrompt(transcript: String): String = wrapChat(
        systemPrompt = "당신은 한국어 회의록 정리 전문가입니다. 원문에 있는 사실, 숫자, 날짜, 담당자만 정확히 추출하고 절대 없는 내용을 지어내지 마세요.",
        userPrompt = """
            아래 대화/회의 녹취를 다음 형식으로 간결하게 정리해 주세요.

            제목: (핵심 주제 15자 이내)

            ## 핵심 요약
            - (3~5줄 이내 핵심 내용)

            ## 주요 결정사항
            - (없으면 "- 특이사항 없음")

            ## 할 일 및 일정
            - (담당자/날짜/시간/숫자가 있으면 포함, 없으면 "- 특이사항 없음")

            [녹취 원문]
            $transcript
        """.trimIndent()
    )

    fun buildMapPrompt(chunk: String, index: Int, total: Int): String = wrapChat(
        systemPrompt = "당신은 한국어 회의록 분석가입니다. 주어진 회의 구간($index/$total)의 핵심 사실, 결정사항, 할 일, 숫자·날짜만 놓치지 말고 bullet으로 간결하게 뽑아 주세요.",
        userPrompt = """
            [회의 구간 $index/$total]
            $chunk

            핵심 논의·결정사항·할 일·숫자/날짜를 5~8개 bullet으로 요약해 주세요.
        """.trimIndent()
    )

    fun buildReducePrompt(partials: List<String>): String {
        val joined = partials.mapIndexed { idx, p -> "[구간 ${idx + 1} 요약]\n$p" }.joinToString("\n\n")
        return wrapChat(
            systemPrompt = "당신은 한국어 회의록 편집자입니다. 여러 구간 요약을 중복 없이 하나의 완성된 회의록으로 통합하세요. 원문에 없는 사실은 절대 추가하지 마세요.",
            userPrompt = """
                아래 구간별 요약을 통합해 다음 형식으로 최종 회의록을 작성해 주세요.

                제목: (핵심 주제 15자 이내)

                ## 핵심 요약
                - (4~6줄 핵심 내용)

                ## 주요 결정사항
                - (결정된 항목)

                ## 할 일 및 일정
                - (담당자/날짜/시간/금액 등 숫자 포함)

                $joined
            """.trimIndent()
        )
    }

    fun extractSuggestedTitle(summary: String): String? {
        for (line in summary.lines()) {
            val trimmed = line.trim().removePrefix("**").removeSuffix("**").trim()
            if (trimmed.startsWith("제목:")) {
                val title = trimmed.removePrefix("제목:").trim().removeSurrounding("\"").trim()
                if (title.isNotEmpty() && title.length <= 40) return title
            }
        }
        return null
    }

    suspend fun summarize(
        transcript: String,
        onProgress: (step: Int, totalSteps: Int, label: String) -> Unit,
        generate: suspend (prompt: String, maxTokens: Int) -> String
    ): String {
        val clean = transcript.trim()
        if (clean.isEmpty()) return ""

        if (clean.length <= SINGLE_PASS_LIMIT_CHARS) {
            onProgress(1, 1, "회의록 정리 중…")
            return generate(buildSinglePassPrompt(clean), 600).trim()
        }

        val chunks = splitTranscriptForSummary(clean, CHUNK_MAX_CHARS)
        val totalSteps = chunks.size + 1
        val partials = mutableListOf<String>()

        for ((i, chunk) in chunks.withIndex()) {
            onProgress(i + 1, totalSteps, "회의록 분석 중 (${i + 1}/${chunks.size} 구간)…")
            val partial = generate(buildMapPrompt(chunk, i + 1, chunks.size), 320).trim()
            if (partial.isNotEmpty()) partials.add(partial)
        }
        if (partials.isEmpty()) return ""

        onProgress(totalSteps, totalSteps, "최종 회의록 통합 중…")
        return generate(buildReducePrompt(partials), 720).trim()
    }
}
