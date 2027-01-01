package com.malnote.app

import com.malnote.app.audio.WhisperPackManager
import com.malnote.app.domain.AsrModelMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class WhisperPackManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun asrModelMode_exposesKoreanLabelsInOrder() {
        assertEquals(
            listOf("기본 (SenseVoice)", "고정밀 (Whisper)"),
            AsrModelMode.entries.map { it.label }
        )
    }

    @Test
    fun isInstalled_falseWhenEmptyOrTruncated_trueWhenValid() {
        val dir = tempFolder.newFolder("whisper-pack")
        val mgr = WhisperPackManager(
            packDir = dir,
            minEncoderBytes = 100L,
            minDecoderBytes = 50L,
            minTokensBytes = 20L
        )
        assertFalse(mgr.isInstalled())
        assertEquals(0L, mgr.installedBytes())

        File(dir, WhisperPackManager.ENCODER_NAME).writeBytes(ByteArray(100))
        File(dir, WhisperPackManager.DECODER_NAME).writeBytes(ByteArray(10)) // too small
        File(dir, WhisperPackManager.TOKENS_NAME).writeBytes(ByteArray(20))
        assertFalse(mgr.isInstalled())

        File(dir, WhisperPackManager.DECODER_NAME).writeBytes(ByteArray(50))
        assertTrue(mgr.isInstalled())
        assertEquals(170L, mgr.installedBytes())

        assertTrue(mgr.deletePack())
        assertFalse(mgr.isInstalled())
        assertEquals(0L, mgr.installedBytes())
    }
}
