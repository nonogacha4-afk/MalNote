package com.malnote.app.domain

/**
 * Pure Korean transcript segmenter converting SentencePiece/BPE tokens and timestamps
 * into readable phrase-level TranscriptSegment items with monotonic timestamps.
 */
object TranscriptSegmentBuilder {

    private const val PAUSE_SPLIT_SEC = 0.9f
    private const val MAX_SEGMENT_CHARS = 34
    private const val MIN_CHARS_FOR_PAUSE_SPLIT = 6
    private const val DEFAULT_TAIL_MS = 1200L

    fun buildSegments(
        tokens: List<String>,
        timestampsSec: FloatArray,
        chunkOffsetMs: Long = 0L,
        fallbackText: String = "",
        chunkDurationMs: Long = 0L
    ): List<TranscriptSegment> {
        com.malnote.app.bridge.BloodNativeBridge
            .buildSegments(tokens, timestampsSec, chunkOffsetMs, fallbackText, chunkDurationMs)
            ?.let { return it }
        if (tokens.isEmpty() || timestampsSec.isEmpty()) {
            val cleaned = fallbackText.trim()
            if (cleaned.isEmpty()) return emptyList()
            val end = (chunkOffsetMs + chunkDurationMs.coerceAtLeast(DEFAULT_TAIL_MS))
            return listOf(TranscriptSegment(startMs = chunkOffsetMs, endMs = end, text = cleaned))
        }

        val count = minOf(tokens.size, timestampsSec.size)
        val out = mutableListOf<TranscriptSegment>()
        val buf = StringBuilder()
        var segStartMs = chunkOffsetMs + (timestampsSec[0].coerceAtLeast(0f) * 1000f).toLong()
        var prevEndMs = segStartMs
        var prevTsSec = timestampsSec[0]

        fun flush(endMs: Long) {
            val text = buf.toString().trim().replace(Regex("\\s+"), " ")
            if (text.isNotEmpty()) {
                val safeStart = segStartMs.coerceAtLeast(chunkOffsetMs)
                val safeEnd = endMs.coerceAtLeast(safeStart + 200L)
                out.add(TranscriptSegment(startMs = safeStart, endMs = safeEnd, text = text))
            }
            buf.clear()
        }

        for (i in 0 until count) {
            val rawTok = tokens[i]
            val tsSec = timestampsSec[i].coerceAtLeast(0f)
            val tsMs = chunkOffsetMs + (tsSec * 1000f).toLong()

            if (buf.isNotEmpty()) {
                val gapSec = tsSec - prevTsSec
                val shouldSplitByPause = gapSec >= PAUSE_SPLIT_SEC && buf.length >= MIN_CHARS_FOR_PAUSE_SPLIT
                val shouldSplitByLen = buf.length >= MAX_SEGMENT_CHARS && rawTok.startsWith("▁")
                if (shouldSplitByPause || shouldSplitByLen) {
                    flush(prevEndMs + 350L)
                    segStartMs = tsMs
                }
            } else {
                segStartMs = tsMs
            }

            val piece = rawTok.replace('▁', ' ')
            buf.append(piece)
            prevTsSec = tsSec
            prevEndMs = tsMs

            val trimmed = rawTok.trim()
            if (trimmed.endsWith(".") || trimmed.endsWith("?") || trimmed.endsWith("!")) {
                flush(tsMs + 450L)
            }
        }

        val finalEnd = if (chunkDurationMs > 0L) {
            maxOf(prevEndMs + 450L, chunkOffsetMs + chunkDurationMs)
        } else {
            prevEndMs + 600L
        }
        flush(finalEnd)

        return out
    }

    fun deriveAutoTitle(transcript: String, fallbackTitle: String): String {
        com.malnote.app.bridge.BloodNativeBridge.deriveAutoTitle(transcript, fallbackTitle)?.let { return it }
        val cleaned = transcript.trim().replace(Regex("\\s+"), " ")
        if (cleaned.isEmpty()) return fallbackTitle
        val firstClause = cleaned.split(Regex("[.?!\\n]"))
            .firstOrNull { it.isNotBlank() }
            ?.trim()
            .orEmpty()
        if (firstClause.length < 3) return fallbackTitle
        return if (firstClause.length <= 22) {
            firstClause
        } else {
            firstClause.take(22).trimEnd() + "…"
        }
    }
}
