package com.malnote.app

import com.malnote.app.llm.LlmPackManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class LlmPackManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun companionConstants_pointToExpectedKananaNanoGguf() {
        assertEquals(1_393_493_664L, LlmPackManager.TOTAL_EXPECTED_BYTES)
        assertTrue(LlmPackManager.MODEL_URL.contains("kanana-nano-2.1b-instruct.Q4_K_M.gguf"))
        assertTrue(LlmPackManager.MIN_MODEL_BYTES < LlmPackManager.TOTAL_EXPECTED_BYTES)
    }

    @Test
    fun isInstalled_falseWhenEmptyOrTruncated_trueWhenValid_andDeletesCleanly() {
        val dir = tempFolder.newFolder("kanana-nano")
        val mgr = LlmPackManager(packDir = dir, minModelBytes = 100L)
        assertFalse(mgr.isInstalled())
        assertEquals(0L, mgr.installedBytes())

        val modelFile = File(dir, LlmPackManager.MODEL_NAME)
        modelFile.writeBytes(ByteArray(40))
        assertFalse(mgr.isInstalled())
        assertEquals(40L, mgr.installedBytes())

        modelFile.writeBytes(ByteArray(120))
        assertTrue(mgr.isInstalled())
        assertEquals(120L, mgr.installedBytes())

        assertTrue(mgr.deletePack())
        assertFalse(mgr.isInstalled())
        assertEquals(0L, mgr.installedBytes())
    }
}
