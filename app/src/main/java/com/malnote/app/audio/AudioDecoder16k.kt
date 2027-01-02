package com.malnote.app.audio

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Decodes local audio files (M4A/AAC, MP3, WAV, etc.) into normalized 16kHz mono float PCM
 * (-0.98f..0.98f) using Android MediaExtractor + MediaCodec with anti-aliased downsampling.
 */
object AudioDecoder16k {

    const val TARGET_SAMPLE_RATE = 16_000
    private const val TARGET_RMS = 0.10f
    private const val MIN_ACTIVE_RMS = 0.002f
    private const val MAX_GAIN = 8.0f
    private const val SOFT_LIMIT = 0.98f

    suspend fun decodeTo16kMonoFloat(audioPath: String): FloatArray = withContext(Dispatchers.IO) {
        val raw = decodeRaw16kMonoFloat(audioPath)
        if (raw.isEmpty()) raw else normalizeSpeechPcm(raw.copyOf())
    }

    /**
     * Estimates how many [windowSeconds]-second chunks an audio file spans (fast heuristic for progress UI).
     */
    fun estimateWindowCount(audioPath: String, windowSeconds: Int): Int {
        val file = File(audioPath)
        if (!file.exists() || windowSeconds <= 0) return 1
        if (isPcm16kMonoWav(file)) {
            val dataBytes = (file.length() - 44L).coerceAtLeast(0L)
            val totalSec = dataBytes / (TARGET_SAMPLE_RATE * 2L)
            return ((totalSec + windowSeconds - 1) / windowSeconds).toInt().coerceAtLeast(1)
        }
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.absolutePath)
            var durUs = 0L
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                if ((f.getString(MediaFormat.KEY_MIME) ?: "").startsWith("audio/")) {
                    if (f.containsKey(MediaFormat.KEY_DURATION)) durUs = f.getLong(MediaFormat.KEY_DURATION)
                    break
                }
            }
            val totalSec = (durUs / 1_000_000L).coerceAtLeast(1L)
            ((totalSec + windowSeconds - 1) / windowSeconds).toInt().coerceAtLeast(1)
        } catch (_: Throwable) {
            1
        } finally {
            runCatching { extractor.release() }
        }
    }

    /**
     * OOM-free streaming audio decoder delivering DC-removed 16kHz mono float PCM chunks.
     * - Fast path for MalNote's 16kHz mono 16-bit PCM WAV (~3 MB heap regardless of meeting length)
     * - General streaming MediaExtractor+MediaCodec path for M4A/MP3/etc. (<= 15 MB peak heap)
     */
    suspend fun decodeChunked16kMonoFloat(
        audioPath: String,
        chunkSeconds: Int = 25,
        onChunk: suspend (chunkIndex: Int, offsetMs: Long, samples16k: FloatArray) -> Unit
    ) = withContext(Dispatchers.IO) {
        val file = File(audioPath)
        require(file.exists() && file.length() > 0L) { "음성 파일을 찾을 수 없어요: $audioPath" }
        val chunkSamples = (chunkSeconds.coerceAtLeast(1)) * TARGET_SAMPLE_RATE

        if (isPcm16kMonoWav(file)) {
            streamWav16kMono(file, chunkSamples, onChunk)
            return@withContext
        }

        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(file.absolutePath)
            var audioTrackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    format = f
                    break
                }
            }
            require(audioTrackIndex >= 0 && format != null) { "오디오 트랙을 찾을 수 없어요." }

            val mime = format.getString(MediaFormat.KEY_MIME)!!
            extractor.selectTrack(audioTrackIndex)
            var sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)

            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(format, null, null, 0)
                start()
            }

            var pending = FloatArray(chunkSamples)
            var pendingLen = 0
            var emittedSamples = 0L
            var chunkIndex = 0
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false

            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val size = extractor.readSampleData(inBuf, 0)
                            if (size < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, size, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(info, 10_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                    }
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                            val ch = channels.coerceAtLeast(1)
                            val frameCount = shortBuf.remaining() / ch
                            if (frameCount > 0) {
                                val mono = FloatArray(frameCount)
                                for (i in 0 until frameCount) {
                                    var sum = 0f
                                    for (c in 0 until ch) sum += shortBuf.get(i * ch + c) / 32768f
                                    mono[i] = (sum / ch).coerceIn(-1f, 1f)
                                }
                                val resampled = if (sampleRate == TARGET_SAMPLE_RATE) mono
                                else resampleWindowed(mono, sampleRate, TARGET_SAMPLE_RATE)

                                var srcPos = 0
                                while (srcPos < resampled.size) {
                                    val copy = minOf(resampled.size - srcPos, pending.size - pendingLen)
                                    System.arraycopy(resampled, srcPos, pending, pendingLen, copy)
                                    pendingLen += copy
                                    srcPos += copy
                                    if (pendingLen == pending.size) {
                                        val offsetMs = (emittedSamples * 1000L) / TARGET_SAMPLE_RATE
                                        val ready = removeDcOffset(pending.copyOf())
                                        onChunk(chunkIndex++, offsetMs, ready)
                                        emittedSamples += pendingLen
                                        pendingLen = 0
                                    }
                                }
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }
            if (pendingLen > 0) {
                val offsetMs = (emittedSamples * 1000L) / TARGET_SAMPLE_RATE
                val tail = removeDcOffset(pending.copyOf(pendingLen))
                onChunk(chunkIndex, offsetMs, tail)
            }
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun isPcm16kMonoWav(file: File): Boolean {
        if (file.length() < 44L || !file.name.lowercase().endsWith(".wav")) return false
        return runCatching {
            RandomAccessFile(file, "r").use { raf ->
                val hdr = ByteArray(44)
                raf.readFully(hdr)
                val bb = ByteBuffer.wrap(hdr).order(ByteOrder.LITTLE_ENDIAN)
                val riff = String(hdr, 0, 4, Charsets.US_ASCII)
                val wave = String(hdr, 8, 4, Charsets.US_ASCII)
                val audioFormat = bb.getShort(20).toInt()
                val numChannels = bb.getShort(22).toInt()
                val sampleRate = bb.getInt(24)
                val bitsPerSample = bb.getShort(34).toInt()
                riff == "RIFF" && wave == "WAVE" && audioFormat == 1 &&
                    numChannels == 1 && sampleRate == TARGET_SAMPLE_RATE && bitsPerSample == 16
            }
        }.getOrDefault(false)
    }

    private suspend fun streamWav16kMono(
        file: File,
        chunkSamples: Int,
        onChunk: suspend (chunkIndex: Int, offsetMs: Long, samples16k: FloatArray) -> Unit
    ) {
        val byteBuf = ByteArray(chunkSamples * 2)
        var chunkIndex = 0
        var totalSamples = 0L
        RandomAccessFile(file, "r").use { raf ->
            raf.seek(44L)
            while (true) {
                val read = raf.read(byteBuf)
                if (read <= 1) break
                val sampleCount = read / 2
                val samples = FloatArray(sampleCount)
                val bb = ByteBuffer.wrap(byteBuf, 0, sampleCount * 2).order(ByteOrder.LITTLE_ENDIAN)
                for (i in 0 until sampleCount) {
                    samples[i] = (bb.getShort() / 32768f).coerceIn(-1f, 1f)
                }
                val offsetMs = (totalSamples * 1000L) / TARGET_SAMPLE_RATE
                onChunk(chunkIndex++, offsetMs, removeDcOffset(samples))
                totalSamples += sampleCount
            }
        }
    }

    /**
     * Decodes local audio into DC-removed, anti-aliased 16kHz mono float PCM WITHOUT
     * aggressive 8x RMS gain boosting — ideal input for Pyannote/CAM++ speaker diarization.
     */
    suspend fun decodeRaw16kMonoFloat(audioPath: String): FloatArray = withContext(Dispatchers.IO) {
        val file = File(audioPath)
        require(file.exists() && file.length() > 0L) { "음성 파일을 찾을 수 없어요: $audioPath" }

        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(file.absolutePath)
            var audioTrackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    format = f
                    break
                }
            }
            require(audioTrackIndex >= 0 && format != null) { "오디오 트랙을 찾을 수 없어요." }

            val mime = format.getString(MediaFormat.KEY_MIME)!!
            extractor.selectTrack(audioTrackIndex)

            var sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)

            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(format, null, null, 0)
                start()
            }

            val monoChunks = mutableListOf<FloatArray>()
            var totalSamples = 0
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false

            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val size = extractor.readSampleData(inBuf, 0)
                            if (size < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, size, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(info, 10_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                    }
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                            val shortCount = shortBuf.remaining()
                            val frameCount = shortCount / channels.coerceAtLeast(1)
                            if (frameCount > 0) {
                                val mono = FloatArray(frameCount)
                                val ch = channels.coerceAtLeast(1)
                                for (i in 0 until frameCount) {
                                    var sum = 0f
                                    for (c in 0 until ch) {
                                        sum += shortBuf.get(i * ch + c) / 32768f
                                    }
                                    mono[i] = (sum / ch).coerceIn(-1f, 1f)
                                }
                                monoChunks.add(mono)
                                totalSamples += frameCount
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }

            val merged = FloatArray(totalSamples)
            var cursor = 0
            for (chunk in monoChunks) {
                System.arraycopy(chunk, 0, merged, cursor, chunk.size)
                cursor += chunk.size
            }
            if (merged.isEmpty()) return@withContext merged

            val resampled = if (sampleRate == TARGET_SAMPLE_RATE) {
                merged
            } else {
                resampleWindowed(merged, sampleRate, TARGET_SAMPLE_RATE)
            }
            removeDcOffset(resampled)
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    /**
     * Anti-aliased box-window averaging when downsampling (srcRate > dstRate),
     * linear interpolation when upsampling.
     */
    internal fun resampleWindowed(input: FloatArray, srcRate: Int, dstRate: Int): FloatArray {
        if (input.isEmpty() || srcRate <= 0 || dstRate <= 0 || srcRate == dstRate) {
            return input
        }
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        val outLen = (input.size / ratio).toInt().coerceAtLeast(1)
        val out = FloatArray(outLen)
        val maxIdx = input.size - 1
        if (srcRate > dstRate) {
            for (i in 0 until outLen) {
                val startPos = i * ratio
                val endPos = ((i + 1) * ratio).coerceAtMost(input.size.toDouble())
                val sIdx = startPos.toInt().coerceIn(0, maxIdx)
                val eIdx = endPos.toInt().coerceIn(sIdx, maxIdx)
                var sum = 0.0
                var weightSum = 0.0
                if (sIdx == eIdx) {
                    out[i] = input[sIdx]
                } else {
                    for (j in sIdx..eIdx) {
                        val lo = maxOf(startPos, j.toDouble())
                        val hi = minOf(endPos, (j + 1).toDouble())
                        val w = (hi - lo).coerceAtLeast(0.0)
                        if (w > 0.0) {
                            sum += input[j] * w
                            weightSum += w
                        }
                    }
                    out[i] = if (weightSum > 0.0) (sum / weightSum).toFloat() else input[sIdx]
                }
            }
        } else {
            for (i in 0 until outLen) {
                val pos = i * ratio
                val idx0 = pos.toInt().coerceIn(0, maxIdx)
                val idx1 = (idx0 + 1).coerceAtMost(maxIdx)
                val frac = (pos - idx0).toFloat()
                out[i] = input[idx0] + (input[idx1] - input[idx0]) * frac
            }
        }
        return out
    }

    private fun removeDcOffset(samples: FloatArray): FloatArray {
        if (samples.isEmpty()) return samples
        var mean = 0.0
        for (s in samples) mean += s
        val dc = (mean / samples.size).toFloat()
        for (i in samples.indices) {
            samples[i] = (samples[i] - dc).coerceIn(-SOFT_LIMIT, SOFT_LIMIT)
        }
        return samples
    }

    /**
     * Gentle peak normalization (max 3x gain) used only as a fallback retry for
     * Pyannote/CAM++ on very quiet recordings so noise floor stays separated from speech.
     */
    internal fun gentlePeakNormalize(
        samples: FloatArray,
        targetPeak: Float = 0.55f,
        maxGain: Float = 3.0f
    ): FloatArray {
        if (samples.isEmpty()) return samples
        var maxAbs = 0f
        for (s in samples) {
            val a = abs(s)
            if (a > maxAbs) maxAbs = a
        }
        if (maxAbs < 0.005f) return samples
        val gain = (targetPeak / maxAbs).coerceIn(1.0f, maxGain)
        return FloatArray(samples.size) { i ->
            (samples[i] * gain).coerceIn(-SOFT_LIMIT, SOFT_LIMIT)
        }
    }

    /**
     * Removes DC offset and applies safe RMS gain normalization (max 8x) so quiet speech
     * is decoded clearly without clipping loud transients.
     */
    internal fun normalizeSpeechPcm(samples: FloatArray): FloatArray {
        if (samples.isEmpty()) return samples
        var mean = 0.0
        for (s in samples) mean += s
        val dc = (mean / samples.size).toFloat()

        var sumSq = 0.0
        var maxAbs = 0f
        for (i in samples.indices) {
            val v = samples[i] - dc
            samples[i] = v
            sumSq += v * v
            val a = abs(v)
            if (a > maxAbs) maxAbs = a
        }
        val rms = sqrt(sumSq / samples.size).toFloat()
        if (rms < MIN_ACTIVE_RMS || maxAbs <= 0f) {
            return samples
        }
        val desiredGain = (TARGET_RMS / rms).coerceAtMost(MAX_GAIN)
        val peakSafeGain = (SOFT_LIMIT / maxAbs)
        val gain = minOf(desiredGain, peakSafeGain).coerceAtLeast(0.25f)
        for (i in samples.indices) {
            samples[i] = (samples[i] * gain).coerceIn(-SOFT_LIMIT, SOFT_LIMIT)
        }
        return samples
    }

    /**
     * Computes RMS energy per fixed frame (default 100ms at 16kHz = 1600 samples)
     * for Blood's natural silence-boundary chunker.
     */
    internal fun computeFrameRms(samples: FloatArray, frameMs: Int = 100): FloatArray {
        if (samples.isEmpty() || frameMs <= 0) return FloatArray(0)
        val frameSize = (TARGET_SAMPLE_RATE * frameMs) / 1000
        if (frameSize <= 0) return FloatArray(0)
        val frameCount = (samples.size + frameSize - 1) / frameSize
        val rmsOut = FloatArray(frameCount)
        for (f in 0 until frameCount) {
            val start = f * frameSize
            val end = (start + frameSize).coerceAtMost(samples.size)
            var sumSq = 0.0
            for (i in start until end) {
                val s = samples[i]
                sumSq += s * s
            }
            rmsOut[f] = sqrt(sumSq / (end - start).coerceAtLeast(1)).toFloat()
        }
        return rmsOut
    }
}
