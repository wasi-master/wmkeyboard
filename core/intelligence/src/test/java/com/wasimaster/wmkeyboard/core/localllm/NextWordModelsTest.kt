package com.wasimaster.wmkeyboard.core.localllm

import com.wasimaster.wmkeyboard.core.settings.NextWordModelChoice
import java.io.File
import java.io.RandomAccessFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class NextWordModelsTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val filesDir by lazy { temp.newFolder("files") }

    private fun put(file: File): File = file.apply {
        parentFile?.mkdirs()
        writeText("GGUF")
    }

    private fun imported(name: String) = put(File(LocalLlmStore.customDir(filesDir), name))

    @Test
    fun itsOwnModelIsFoundOnceDownloaded() {
        val id = NextWordModelChoice.GEMMA3_270M.name
        assertNull(NextWordModels.file(filesDir, id))
        val file = put(NextWordModelDownloads.modelFile(filesDir, NextWordModelChoice.GEMMA3_270M))
        assertEquals(file, NextWordModels.file(filesDir, id))
    }

    @Test
    fun chatModelsAreOfferedWhereTheyAre() {
        val own = imported("my-model.gguf")
        imported("other.litertlm")
        val catalog = LocalLlmCatalog.models.first { it.format == ModelFormat.GGUF }
        val downloaded = put(LocalLlmStore.modelFile(filesDir, catalog))
        val models = NextWordModels.chatModels(filesDir)
        assertEquals(listOf(catalog.id to downloaded, "custom:my-model.gguf" to own), models.map { it.id to it.file })
        for (model in models) assertEquals(model.file, NextWordModels.file(filesDir, model.id))
        // Only llama.cpp has the word search.
        assertNull(NextWordModels.file(filesDir, "custom:other.litertlm"))
    }

    @Test
    fun aModelTooBigForTheKeyboardIsNotOffered() {
        val file = imported("big.gguf")
        assertNotNull(NextWordModels.file(filesDir, "custom:big.gguf"))
        // A sparse file: no disk is used.
        RandomAccessFile(file, "rw").use { it.setLength(NextWordModels.MAX_CHAT_BYTES + 1) }
        assertNull(NextWordModels.file(filesDir, "custom:big.gguf"))
        assertTrue(NextWordModels.chatModels(filesDir).isEmpty())
    }

    @Test
    fun aDeletedModelHasNoFile() {
        imported("gone.gguf").delete()
        assertNull(NextWordModels.file(filesDir, "custom:gone.gguf"))
        assertNull(NextWordModels.file(filesDir, "NOT_A_MODEL"))
        assertNull(NextWordModels.file(filesDir, ""))
    }

    @Test
    fun anIdNeverLeavesTheModelsFolder() {
        put(File(filesDir, "secret.gguf"))
        put(File(LocalLlmStore.modelsDir(filesDir), "secret.gguf"))
        LocalLlmStore.customDir(filesDir).mkdirs()
        for (id in listOf("custom:../secret.gguf", "custom:../../secret.gguf", "../secret.gguf", "${filesDir.path}/secret.gguf")) {
            assertNull(id, NextWordModels.file(filesDir, id))
        }
    }

    @Test
    fun noChatModelHasAChoicesName() {
        // The setting tells the two apart by these alone.
        for (model in LocalLlmCatalog.models) assertNull(NextWordModelChoice.of(model.id))
        for (choice in NextWordModelChoice.entries) assertEquals(choice, NextWordModelChoice.of(choice.name))
    }
}
