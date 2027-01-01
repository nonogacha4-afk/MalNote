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
            listOf("기본 (SenseVoice)", "고정밀 (BatiSay)"),
            AsrModelMode.entries.map { it.label }
        )
    }

    @Test
    fun isInstalled_falseWhenEmptyOrTruncated_trueWhenValid() {
        val dir = tempFolder.newFolder("batisay-pack")
        val mgr = WhisperPackManager(packDir = dir, minModelBytes = 100L)
        assertFalse(mgr.isInstalled())
        assertEquals(0L, mgr.installedBytes())

        val model = File(dir, WhisperPackManager.MODEL_NAME)
        model.writeBytes(ByteArray(40))
        assertFalse(mgr.isInstalled())

        model.writeBytes(ByteArray(120))
        assertTrue(mgr.isInstalled())
        assertEquals(120L, mgr.installedBytes())

        assertTrue(mgr.deletePack())
        assertFalse(mgr.isInstalled())
        assertEquals(0L, mgr.installedBytes())
    }
}
