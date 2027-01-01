package com.malnote.app.domain

import com.malnote.app.bridge.BloodNativeBridge
import kotlin.math.max
import kotlin.math.min

data class SpeakerTurn(
    val startMs: Long,
    val endMs: Long,
    val speaker: Int
)

/**
 * Assigns normalized speaker labels ("[화자 1] ", "[화자 2] ", ...) to transcript segments
 * using Blood's pure native core on arm64-v8a (exact-parity JVM fallback elsewhere).
 */
object SpeakerAttributionEngine {

    private val SPEAKER_PREFIX_REGEX = Regex("""^\[화자 (\d+)\]\s*""")

    fun stripSpeakerPrefix(text: String): String =
        SPEAKER_PREFIX_REGEX.replaceFirst(text, "")

    /**
     * Parses a leading "[화자 N] " prefix for colored UI pill rendering.
     * Returns (speakerNumberOrNull, bodyWithoutPrefix).
     */
    fun parseSpeakerPrefix(text: String): Pair<Int?, String> {
        val m = SPEAKER_PREFIX_REGEX.find(text) ?: return null to text
        val num = m.groupValues[1].toIntOrNull()
        val body = text.substring(m.range.last + 1)
        return num to body
    }

    fun assignSpeakers(
        segments: List<TranscriptSegment>,
        turns: List<SpeakerTurn>
    ): List<TranscriptSegment> {
        BloodNativeBridge.assignSpeakers(segments, turns)?.let { return it }
        if (turns.isEmpty() || segments.isEmpty()) return segments

        val seen = mutableListOf<Int>()
        return segments.map { seg ->
            val clean = stripSpeakerPrefix(seg.text).trim()
            val rawSpeaker = pickSpeaker(seg.startMs, seg.endMs, turns)
            if (rawSpeaker != null) {
                val existingIdx = seen.indexOf(rawSpeaker)
                val labelId = if (existingIdx >= 0) {
                    existingIdx + 1
                } else {
                    seen.add(rawSpeaker)
                    seen.size
                }
                seg.copy(text = "[화자 $labelId] $clean")
            } else {
                seg.copy(text = clean)
            }
        }
    }

    private fun pickSpeaker(segStart: Long, segEnd: Long, turns: List<SpeakerTurn>): Int? {
        var bestOverlap = 0L
        var bestSpeaker: Int? = null
        for (t in turns) {
            val ov = max(0L, min(segEnd, t.endMs) - max(segStart, t.startMs))
            if (ov > bestOverlap) {
                bestOverlap = ov
                bestSpeaker = t.speaker
            }
        }
        if (bestSpeaker != null) return bestSpeaker

        val segMid = (segStart + segEnd) / 2L
        var bestDist = 1501L
        var nearSpeaker: Int? = null
        for (t in turns) {
            val dist = when {
                segMid < t.startMs -> t.startMs - segMid
                segMid > t.endMs -> segMid - t.endMs
                else -> 0L
            }
            if (dist < bestDist) {
                bestDist = dist
                nearSpeaker = t.speaker
            }
        }
        return nearSpeaker
    }

    fun mergeSpeakerTurns(
        turns: List<SpeakerTurn>,
        maxGapMs: Long = 600L,
        maxTurnMs: Long = 25_000L,
        minTurnMs: Long = 250L
    ): List<SpeakerTurn> {
        BloodNativeBridge.mergeSpeakerTurns(turns, maxGapMs, maxTurnMs, minTurnMs)?.let { return it }
        val sorted = turns.filter { it.endMs > it.startMs }.sortedBy { it.startMs }
        if (sorted.isEmpty()) return emptyList()

        val filtered = sorted.filter { it.endMs - it.startMs >= minTurnMs }
        val work = if (filtered.isNotEmpty()) filtered else sorted

        val merged = mutableListOf<SpeakerTurn>()
        var cur = work[0]
        for (i in 1 until work.size) {
            val nxt = work[i]
            val gap = nxt.startMs - cur.endMs
            val span = max(cur.endMs, nxt.endMs) - cur.startMs
            if (nxt.speaker == cur.speaker && gap <= maxGapMs && span <= maxTurnMs) {
                cur = cur.copy(endMs = max(cur.endMs, nxt.endMs))
            } else {
                merged.add(cur)
                cur = nxt
            }
        }
        merged.add(cur)

        val seen = mutableListOf<Int>()
        return merged.map { t ->
            val idx = seen.indexOf(t.speaker)
            val labelId = if (idx >= 0) {
                idx + 1
            } else {
                seen.add(t.speaker)
                seen.size
            }
            t.copy(speaker = labelId)
        }
    }
}
