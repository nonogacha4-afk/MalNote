package com.malnote.app.domain

import com.malnote.app.bridge.BloodNativeBridge

/**
 * Pure domain engine for 60-minute Korean meeting minutes summarization using
 * `Kanana-nano-2.1B-Instruct` with automatic Map-Reduce chunking and a **Blood Fact Firewall**.
 * Delegates splitting, prompt construction, title extraction, and grounding verification directly
 * to native Blood (`blood-core/summary.blood`) on `arm64-v8a` with identical JVM fallback.
 */
object MeetingSummaryEngine {

    const val SINGLE_PASS_LIMIT_CHARS = 2_500
    const val CHUNK_MAX_CHARS = 2_200

    private const val BOS = "<|begin_of_text|>"
    private const val HDR_START = "<|start_header_id|>"
    private const val HDR_END = "<|end_header_id|>"
    private const val EOT = "<|eot_id|>"

    private val FABRICATED_NAMES = listOf(
        "김대리", "박팀장", "이과장", "최부장", "홍길동", "미정 담당자", "강대리", "정팀장"
    )
    private val KOREAN_UNIT_SUFFIXES = listOf(
        "년", "월", "일", "시", "분", "원", "만", "억", "명", "개", "%", "주", "차"
    )

    private fun wrapChat(systemPrompt: String, userPrompt: String): String =
        "$BOS${HDR_START}system$HDR_END\n\n$systemPrompt$EOT" +
            "${HDR_START}user$HDR_END\n\n$userPrompt$EOT" +
            "${HDR_START}assistant$HDR_END\n\n"

    fun splitTranscriptForSummary(transcript: String, maxChars: Int = CHUNK_MAX_CHARS): List<String> {
        BloodNativeBridge.summarySplit(transcript, maxChars)?.let { return it }

        val clean = transcript.trim()
        if (clean.isEmpty()) return emptyList()
        val safeMax = if (maxChars < 64) CHUNK_MAX_CHARS else maxChars
        if (clean.length <= safeMax) return listOf(clean)

        val chunks = mutableListOf<String>()
        val buf = StringBuilder()

        fun flush() {
            val s = buf.toString().trim()
            if (s.isNotEmpty()) chunks.add(s)
            buf.setLength(0)
        }

        for (rawLine in clean.lines()) {
            var line = rawLine.trim()
            if (line.isEmpty()) continue
            while (line.length > safeMax) {
                if (buf.isNotEmpty()) flush()
                val cut = findSentenceBreak(line, safeMax)
                chunks.add(line.substring(0, cut).trim())
                line = line.substring(cut).trim()
            }
            if (line.isEmpty()) continue
            val addedLen = if (buf.isEmpty()) line.length else buf.length + 1 + line.length
            if (addedLen > safeMax && buf.isNotEmpty()) flush()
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
            if (ch == '.' || ch == '?' || ch == '!' || ch == ' ') return i
        }
        return maxChars
    }

    fun buildSinglePassPrompt(transcript: String): String {
        BloodNativeBridge.summaryBuildPrompt(0, transcript, 1, 1)?.let { return it }
        return wrapChat(
            systemPrompt = "너는 녹취 원문에서 사실만 뽑는 비서다.\n규칙:\n- 원문에 직접 적힌 사실만 쓴다.\n- 원문에 없는 날짜, 시간, 금액, 숫자, 사람 이름, 결정사항, 할 일을 절대 만들지 않는다.\n- 일정·할 일·담당자가 없으면 \"- 없음\"만 적는다.\n- 첫 줄은 \"제목: ...\"로 시작하고 마지막 줄 이후 설명을 덧붙이지 않는다.",
            userPrompt = "예시 원문:\n어제 비가 많이 와서 우산을 샀다.\n\n예시 출력:\n제목: 우산 구매\n\n## 대화 요약\n- 어제 비가 많이 와서 우산을 구매함\n\n## 확인된 일정·할 일\n- 없음\n\n---\n원문:\n$transcript"
        )
    }

    fun buildMapPrompt(chunk: String, index: Int, total: Int): String {
        BloodNativeBridge.summaryBuildPrompt(1, chunk, index, total)?.let { return it }
        return wrapChat(
            systemPrompt = "너는 회의 구간($index/$total)에서 사실만 뽑는 비서다.\n규칙:\n- 원문에 직접 적힌 사실·숫자·날짜·이름만 적는다.\n- 원문에 없는 날짜, 시간, 금액, 사람 이름, 결정사항, 할 일을 절대 만들지 않는다.",
            userPrompt = "[회의 구간 $index/$total]\n$chunk\n\n위 구간에 나온 사실만 4~7개 bullet으로 짧게 정리해라. 없으면 \"- 없음\"만 적어라."
        )
    }

    fun buildReducePrompt(partials: List<String>): String {
        val joined = partials.mapIndexed { idx, p -> "[구간 ${idx + 1} 요약]\n$p" }.joinToString("\n\n")
        BloodNativeBridge.summaryBuildPrompt(2, joined, 1, partials.size.coerceAtLeast(1))?.let { return it }
        return wrapChat(
            systemPrompt = "너는 여러 회의 구간 요약을 중복 없이 합치는 편집자다.\n규칙:\n- 입력된 구간 요약에 있는 사실·숫자·날짜·이름만 쓴다.\n- 없는 결정사항, 날짜, 담당자를 절대 만들지 않는다.\n- 일정·할 일이 없으면 \"- 없음\"만 적는다.\n- 첫 줄은 \"제목: ...\"로 시작하고 마지막 줄 이후 설명을 덧붙이지 않는다.",
            userPrompt = "아래 구간 요약을 같은 형식으로 통합해라.\n\n제목: (핵심 주제 15자 이내)\n\n## 대화 요약\n- (핵심 내용)\n\n## 확인된 일정·할 일\n- (각 항목 한 줄, 없으면 \"- 없음\")\n\n$joined"
        )
    }

    fun extractSuggestedTitle(summary: String): String? {
        BloodNativeBridge.summaryExtractTitle(summary)?.let { return it.ifBlank { null } }
        for (line in summary.lines()) {
            val trimmed = line.trim().removePrefix("**").removeSuffix("**").trim()
            if (trimmed.startsWith("제목:")) {
                val title = trimmed.removePrefix("제목:").trim().removeSurrounding("\"").trim()
                if (title.isNotEmpty() && title.length <= 40) return title
            }
        }
        return null
    }

    /**
     * Fact Firewall mirroring `blood-core/summary.blood`: drops hallucinated bullets containing
     * numbers/dates or fabricated generic Korean staff names absent from the original transcript.
     */
    fun verifySummaryGrounding(transcript: String, summary: String): String {
        BloodNativeBridge.summaryVerifyGrounding(transcript, summary)?.let { return it }

        val outLines = mutableListOf<String>()
        var inAction = false
        var keptActionBullets = 0

        for (raw in summary.lines()) {
            val trimmed = raw.trim()
            if (trimmed == "---" && outLines.isNotEmpty()) break

            if (trimmed.startsWith("## 확인된 일정") || trimmed.startsWith("## 할 일")) {
                inAction = true
                outLines.add(trimmed)
                continue
            }
            if (trimmed.startsWith("## ")) {
                if (inAction && keptActionBullets == 0) outLines.add("- 없음")
                inAction = false
                outLines.add(trimmed)
                continue
            }
            if (trimmed.startsWith("- ") || trimmed.startsWith("* ")) {
                if (trimmed == "- 없음" || trimmed == "* 없음") {
                    if (inAction) keptActionBullets++
                    outLines.add("- 없음")
                    continue
                }
                if (containsUngroundedNumber(trimmed, transcript) || containsFabricatedName(trimmed, transcript)) {
                    continue
                }
                if (inAction) keptActionBullets++
                outLines.add(trimmed)
                continue
            }
            outLines.add(raw)
        }
        if (inAction && keptActionBullets == 0) {
            outLines.add("- 없음")
        }
        return outLines.joinToString("\n").trim()
    }

    private fun containsFabricatedName(bullet: String, transcript: String): Boolean =
        FABRICATED_NAMES.any { bullet.contains(it) && !transcript.contains(it) }

    private fun containsUngroundedNumber(bullet: String, transcript: String): Boolean {
        val n = bullet.length
        var i = 0
        while (i < n) {
            if (!bullet[i].isDigit()) {
                i++
                continue
            }
            val start = i
            while (i < n && bullet[i].isDigit()) i++
            val tok = bullet.substring(start, i)
            val tail = bullet.substring(i)
            val hasUnit = KOREAN_UNIT_SUFFIXES.any { tail.startsWith(it) }
            if ((tok.length >= 2 || hasUnit) && !transcript.contains(tok)) {
                return true
            }
        }
        return false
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
            val raw = generate(buildSinglePassPrompt(clean), 600).trim()
            return verifySummaryGrounding(clean, raw)
        }

        val chunks = splitTranscriptForSummary(clean, CHUNK_MAX_CHARS)
        val totalSteps = chunks.size + 1
        val partials = mutableListOf<String>()

        for ((i, chunk) in chunks.withIndex()) {
            onProgress(i + 1, totalSteps, "회의록 분석 중 (${i + 1}/${chunks.size} 구간)…")
            val partialRaw = generate(buildMapPrompt(chunk, i + 1, chunks.size), 320).trim()
            val partialSafe = verifySummaryGrounding(chunk, partialRaw)
            if (partialSafe.isNotEmpty()) partials.add(partialSafe)
        }
        if (partials.isEmpty()) return ""

        onProgress(totalSteps, totalSteps, "최종 회의록 통합 중…")
        val finalRaw = generate(buildReducePrompt(partials), 720).trim()
        return verifySummaryGrounding(clean, finalRaw)
    }
}
