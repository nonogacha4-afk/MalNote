package com.malnote.app.audio

import android.os.SystemClock
import android.util.Log
import com.malnote.app.domain.SpeakerTurn
import com.malnote.app.domain.TranscriptSegment

/**
 * Thin JNI bridge to cross-compiled whisper.cpp (`libwhisper_jni.so`) for running
 * `batiai/batisay-ko-turbo` (Korean Whisper large-v3-turbo GGML Q5_0) fully offline.
 */
object WhisperCppBridge {

    val isAvailable: Boolean = try {
        System.loadLibrary("whisper_jni")
        true
    } catch (_: Throwable) {
        false
    }

    private external fun nativeInitContext(modelPath: String): Long
    private external fun nativeFreeContext(ctxPtr: Long)
    private external fun nativeTranscribeKorean(
        ctxPtr: Long,
        samples: FloatArray,
        numThreads: Int
    ): Array<String>?

    fun transcribe(
        modelPath: String,
        samples16k: FloatArray,
        numThreads: Int = 4
    ): List<TranscriptSegment> {
        if (!isAvailable || samples16k.isEmpty()) return emptyList()
        val t0 = SystemClock.elapsedRealtime()
        val ctx = nativeInitContext(modelPath)
        if (ctx == 0L) {
            Log.e(TAG, "Failed to initialize whisper.cpp context for $modelPath")
            return emptyList()
        }
        try {
            Log.i(TAG, "BatiSay whisper.cpp context loaded in ${SystemClock.elapsedRealtime() - t0}ms")
            val tInf = SystemClock.elapsedRealtime()
            val out = parseLines(nativeTranscribeKorean(ctx, samples16k, numThreads), 0L)
            Log.i(TAG, "BatiSay whisper.cpp decoded ${out.size} segments in ${SystemClock.elapsedRealtime() - tInf}ms")
            return out
        } finally {
            nativeFreeContext(ctx)
        }
    }

    /**
     * Diarization-First turn-aligned transcription: loads whisper.cpp context ONCE,
     * slices each speaker turn with 120ms padding + speech normalization, and emits
     * crisp `[화자 N] ...` segments in order.
     */
    fun transcribeTurns(
        modelPath: String,
        rawSamples16k: FloatArray,
        turns: List<SpeakerTurn>,
        numThreads: Int = 4
    ): List<TranscriptSegment> {
        if (!isAvailable || rawSamples16k.isEmpty() || turns.isEmpty()) return emptyList()
        val t0 = SystemClock.elapsedRealtime()
        val ctx = nativeInitContext(modelPath)
        if (ctx == 0L) {
            Log.e(TAG, "Failed to initialize whisper.cpp context for $modelPath")
            return emptyList()
        }
        try {
            Log.i(TAG, "BatiSay whisper.cpp loaded ONCE for ${turns.size} speaker turns in ${SystemClock.elapsedRealtime() - t0}ms")
            val sr = AudioDecoder16k.TARGET_SAMPLE_RATE
            val padSamples = (sr * TURN_PAD_MS) / 1000
            val out = mutableListOf<TranscriptSegment>()
            for (turn in turns) {
                val startIdx = ((turn.startMs * sr) / 1000L).toInt().minus(padSamples).coerceIn(0, rawSamples16k.size)
                val endIdx = ((turn.endMs * sr) / 1000L).toInt().plus(padSamples).coerceIn(startIdx, rawSamples16k.size)
                if (endIdx - startIdx < sr / 5) continue
                val normSlice = AudioDecoder16k.normalizeSpeechPcm(rawSamples16k.copyOfRange(startIdx, endIdx))
                val sliceLines = nativeTranscribeKorean(ctx, normSlice, numThreads)
                val turnText = parseLines(sliceLines, turn.startMs)
                    .joinToString(" ") { it.text.trim() }
                    .trim()
                if (turnText.isNotEmpty()) {
                    out.add(
                        TranscriptSegment(
                            startMs = turn.startMs,
                            endMs = turn.endMs.coerceAtLeast(turn.startMs + 200L),
                            text = "[화자 ${turn.speaker}] $turnText"
                        )
                    )
                }
            }
            Log.i(TAG, "BatiSay turn-aligned decode complete: ${out.size} segments")
            return out
        } finally {
            nativeFreeContext(ctx)
        }
    }

    private fun parseLines(lines: Array<String>?, offsetMs: Long): List<TranscriptSegment> {
        if (lines == null) return emptyList()
        val out = mutableListOf<TranscriptSegment>()
        for (line in lines) {
            val p1 = line.indexOf('|')
            val p2 = if (p1 >= 0) line.indexOf('|', p1 + 1) else -1
            if (p1 < 0 || p2 < 0) continue
            val startMs = (line.substring(0, p1).toLongOrNull()?.coerceAtLeast(0L) ?: 0L) + offsetMs
            val endMs = (line.substring(p1 + 1, p2).toLongOrNull()?.coerceAtLeast(0L) ?: 1000L) + offsetMs
            val text = line.substring(p2 + 1).trim()
            if (text.isNotEmpty()) {
                out.add(
                    TranscriptSegment(
                        startMs = startMs,
                        endMs = endMs.coerceAtLeast(startMs + 200L),
                        text = text
                    )
                )
            }
        }
        return out
    }

    private const val TAG = "MalNoteASR"
    private const val TURN_PAD_MS = 120
}
