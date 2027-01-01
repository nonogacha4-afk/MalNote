package com.malnote.app

import com.malnote.app.audio.AudioDecoder16k
import com.malnote.app.audio.TinyAsrEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

class AudioPipelineTest {

    @Test
    fun stripSenseVoiceTags_removesLanguageEmotionAndEventMarkers() {
        val raw = "<|ko|><|NEUTRAL|><|Speech|><|withitn|> 안녕하세요.   내일 오후 2시에 만나요. <|Applause|>"
        assertEquals("안녕하세요. 내일 오후 2시에 만나요.", TinyAsrEngine.stripSenseVoiceTags(raw))
        assertEquals("", TinyAsrEngine.stripSenseVoiceTags("<|ko|><|NOSPEECH|>"))
    }

    @Test
    fun normalizeSpeechPcm_removesDcOffsetAndBoostsQuietSpeech() {
        val samples = FloatArray(1600) { i ->
            0.08f + 0.02f * sin(i * 0.1).toFloat()
        }
        val out = AudioDecoder16k.normalizeSpeechPcm(samples)
        val mean = out.average()
        assertTrue("DC offset should be removed, got $mean", abs(mean) < 0.002)
        val rms = sqrt(out.sumOf { (it * it).toDouble() } / out.size)
        assertTrue("Quiet speech should be boosted near target RMS 0.10, got $rms", rms in 0.08..0.12)
    }

    @Test
    fun resampleWindowed_downsamplesAndPreservesExpectedLength() {
        val src = FloatArray(44_100) { i -> sin(i * 0.05).toFloat() * 0.5f }
        val dst = AudioDecoder16k.resampleWindowed(src, 44_100, 16_000)
        assertTrue("Expected ~16000 samples, got ${dst.size}", dst.size in 15_990..16_010)
        assertTrue(dst.all { it in -1f..1f })
    }

    @Test
    fun findSplitPointsJvm_picksLowestEnergyPauseInsideWindow() {
        val rms = FloatArray(50) { 0.25f }
        rms[22] = 0.005f // quiet pause inside [18..26]
        rms[41] = 0.004f // quiet pause inside [40..48]
        val splits = TinyAsrEngine.findSplitPointsJvm(
            frameRms = rms,
            frameMs = 1000,
            minChunkMs = 18_000,
            maxChunkMs = 26_000
        )
        assertEquals(listOf(22, 41), splits)
    }

    @Test
    fun computeFrameRms_returnsExpectedFrameCountAndEnergy() {
        val samples = FloatArray(3200) { i -> if (i < 1600) 0f else 0.5f }
        val frames = AudioDecoder16k.computeFrameRms(samples, frameMs = 100)
        assertEquals(2, frames.size)
        assertEquals(0f, frames[0], 0.0001f)
        assertEquals(0.5f, frames[1], 0.0001f)
    }
}
