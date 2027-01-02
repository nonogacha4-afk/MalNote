package com.malnote.app

import com.malnote.app.audio.AsrModelPackManager
import com.malnote.app.audio.AsrModelPackSpec
import com.malnote.app.audio.PackFileSpec
import com.malnote.app.domain.AsrModelMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class AsrModelPackManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun asrModelMode_exposesThreeLabelsInOrder() {
        assertEquals(
            listOf("SenseVoice", "Cohere 2.0", "Qwen3-ASR"),
            AsrModelMode.entries.map { it.label }
        )
    }

    @Test
    fun defaultSpecs_haveExactExpectedByteTotals() {
        assertEquals(555_294_343L, AsrModelPackManager.COHERE_SPEC.totalBytes)
        assertEquals(5, AsrModelPackManager.COHERE_SPEC.files.size)
        assertEquals(987_015_347L, AsrModelPackManager.QWEN3_SPEC.totalBytes)
        assertEquals(6, AsrModelPackManager.QWEN3_SPEC.files.size)
    }

    @Test
    fun isInstalled_validatesAllFilesAndNestedTokenizerDir() {
        val root = tempFolder.newFolder("models")
        val fakeCohere = AsrModelPackSpec(
            mode = AsrModelMode.COHERE_NANO,
            relativeDir = "cohere",
            repoId = "test/cohere",
            displayName = "Cohere Test",
            shortHint = "test",
            files = listOf(
                PackFileSpec("encoder.onnx", 100L, minBytes = 100L),
                PackFileSpec("encoder.onnx.data", 200L, minBytes = 200L)
            )
        )
        val fakeQwen = AsrModelPackSpec(
            mode = AsrModelMode.QWEN3_ASR,
            relativeDir = "qwen3",
            repoId = "test/qwen3",
            displayName = "Qwen3 Test",
            shortHint = "test",
            files = listOf(
                PackFileSpec("encoder.int8.onnx", 150L, minBytes = 150L),
                PackFileSpec("tokenizer/vocab.json", 50L, minBytes = 50L)
            )
        )
        val mgr = AsrModelPackManager(
            modelsRootDir = root,
            specsByMode = mapOf(
                AsrModelMode.COHERE_NANO to fakeCohere,
                AsrModelMode.QWEN3_ASR to fakeQwen
            )
        )

        assertFalse(mgr.isInstalled(AsrModelMode.COHERE_NANO))
        assertFalse(mgr.isInstalled(AsrModelMode.QWEN3_ASR))
        assertEquals(0L, mgr.installedBytes(AsrModelMode.COHERE_NANO))

        // Partial / truncated Cohere pack
        val cohereDir = mgr.packDir(AsrModelMode.COHERE_NANO).apply { mkdirs() }
        File(cohereDir, "encoder.onnx").writeBytes(ByteArray(100))
        File(cohereDir, "encoder.onnx.data").writeBytes(ByteArray(50))
        assertFalse(mgr.isInstalled(AsrModelMode.COHERE_NANO))
        assertEquals(150L, mgr.installedBytes(AsrModelMode.COHERE_NANO))

        // Complete Cohere pack
        File(cohereDir, "encoder.onnx.data").writeBytes(ByteArray(200))
        assertTrue(mgr.isInstalled(AsrModelMode.COHERE_NANO))
        assertEquals(300L, mgr.installedBytes(AsrModelMode.COHERE_NANO))

        // Nested tokenizer/ subdirectory check for Qwen3
        val qwenDir = mgr.packDir(AsrModelMode.QWEN3_ASR).apply { mkdirs() }
        File(qwenDir, "encoder.int8.onnx").writeBytes(ByteArray(150))
        assertFalse(mgr.isInstalled(AsrModelMode.QWEN3_ASR))

        val tokDir = File(qwenDir, "tokenizer").apply { mkdirs() }
        File(tokDir, "vocab.json").writeBytes(ByteArray(50))
        assertTrue(mgr.isInstalled(AsrModelMode.QWEN3_ASR))
        assertEquals(200L, mgr.installedBytes(AsrModelMode.QWEN3_ASR))

        // Delete only Cohere; Qwen3 remains installed
        assertTrue(mgr.deletePack(AsrModelMode.COHERE_NANO))
        assertFalse(mgr.isInstalled(AsrModelMode.COHERE_NANO))
        assertEquals(0L, mgr.installedBytes(AsrModelMode.COHERE_NANO))
        assertTrue(mgr.isInstalled(AsrModelMode.QWEN3_ASR))
    }
}
