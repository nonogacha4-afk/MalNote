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
    fun asrModelMode_exposesTwoLabelsInOrder() {
        assertEquals(
            listOf("SenseVoice", "Kanana 2.0"),
            AsrModelMode.entries.map { it.label }
        )
    }

    @Test
    fun kananaSpec_hasExactExpectedByteTotalAndUrls() {
        val spec = AsrModelPackManager.KANANA_SPEC
        assertEquals(3, spec.files.size)
        assertEquals(1_213_105_426L, spec.totalBytes)
        assertTrue(spec.files.first { it.relativePath == "decoder.gguf" }.url.startsWith("https://huggingface.co/"))
        assertTrue(spec.files.first { it.relativePath == "kanana_audio_encoder.onnx" }.url.contains("kanana-pack-v1"))
        assertTrue(spec.files.first { it.relativePath == "mel_filters.bin" }.url.contains("kanana-pack-v1"))
    }

    @Test
    fun isInstalled_validatesAllThreeKananaFilesAndDeletesCleanly() {
        val root = tempFolder.newFolder("models")
        val fakeKanana = AsrModelPackSpec(
            mode = AsrModelMode.KANANA_2,
            relativeDir = "kanana",
            displayName = "Kanana Test",
            shortHint = "test",
            files = listOf(
                PackFileSpec("decoder.gguf", "https://example.com/dec.gguf", 100L, minBytes = 100L),
                PackFileSpec("kanana_audio_encoder.onnx", "https://example.com/enc.onnx", 200L, minBytes = 200L),
                PackFileSpec("mel_filters.bin", "https://example.com/mel.bin", 50L, minBytes = 50L)
            )
        )
        val mgr = AsrModelPackManager(
            modelsRootDir = root,
            specsByMode = mapOf(AsrModelMode.KANANA_2 to fakeKanana)
        )

        assertFalse(mgr.isInstalled(AsrModelMode.KANANA_2))
        assertEquals(0L, mgr.installedBytes(AsrModelMode.KANANA_2))

        val dir = mgr.packDir(AsrModelMode.KANANA_2).apply { mkdirs() }
        File(dir, "decoder.gguf").writeBytes(ByteArray(100))
        File(dir, "kanana_audio_encoder.onnx").writeBytes(ByteArray(150))
        File(dir, "mel_filters.bin").writeBytes(ByteArray(50))
        assertFalse(mgr.isInstalled(AsrModelMode.KANANA_2))
        assertEquals(300L, mgr.installedBytes(AsrModelMode.KANANA_2))

        File(dir, "kanana_audio_encoder.onnx").writeBytes(ByteArray(200))
        assertTrue(mgr.isInstalled(AsrModelMode.KANANA_2))
        assertEquals(350L, mgr.installedBytes(AsrModelMode.KANANA_2))

        assertTrue(mgr.deletePack(AsrModelMode.KANANA_2))
        assertFalse(mgr.isInstalled(AsrModelMode.KANANA_2))
        assertEquals(0L, mgr.installedBytes(AsrModelMode.KANANA_2))
    }
}
