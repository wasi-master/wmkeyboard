package com.wasimaster.wmkeyboard.core.imagegen

import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** What an import is told about the model it checked, and which file may be the picture filter (#903). */
class ImageGenImportCheckTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `a model that passes is not mistaken for a check that ran out of time`() = runBlocking {
        // Completed as the app does it: CompletableDeferred(null) is one with no parent job, still waiting.
        val answer = CompletableDeferred<String?>().apply { complete(null) }
        assertNull(checkResult(answer, LONG_MS))
    }

    @Test
    fun `what is wrong with a model comes back as it is`() = runBlocking {
        assertEquals("unet.mnn is not an MNN model", checkResult(CompletableDeferred("unet.mnn is not an MNN model"), LONG_MS))
    }

    @Test
    fun `no answer in time is the timeout`() = runBlocking {
        assertEquals("the check took too long", checkResult(CompletableDeferred<String?>(), timeoutMs = 20L))
    }

    @Test
    fun `only the pinned file passes as the picture filter`() {
        val real = file("filter.mnn", "abc")
        // SHA-256 of "abc".
        val part = ImageGenModels.Part(
            "filter.mnn", 3L, "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
        )
        assertTrue(ImageGenModels.isSafety(real, part))
        assertFalse("same size, other contents", ImageGenModels.isSafety(file("other.mnn", "abd"), part))
        assertFalse("cut short", ImageGenModels.isSafety(file("short.mnn", "ab"), part))
        assertFalse("not there", ImageGenModels.isSafety(File(folder.root, "missing.mnn"), part))
    }

    private fun file(name: String, text: String) = File(folder.root, name).apply { writeText(text) }

    private companion object {
        const val LONG_MS = 60_000L
    }
}
