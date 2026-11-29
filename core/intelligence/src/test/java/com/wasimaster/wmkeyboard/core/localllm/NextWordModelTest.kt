package com.wasimaster.wmkeyboard.core.localllm

import com.wasimaster.wmkeyboard.core.settings.NextWordModelChoice
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NextWordModelTest {

    @Test
    fun wordsKeepTheLibrarysOrder() {
        assertEquals(listOf("could", "had", "don't"), NextWordModel.parse("could\nhad\ndon't\n".toByteArray()))
    }

    @Test
    fun noAnswerIsNoWords() {
        assertTrue(NextWordModel.parse(null).isEmpty())
        assertTrue(NextWordModel.parse(ByteArray(0)).isEmpty())
    }

    @Test
    fun aModelIsKnownByItsNameAndItsSize() {
        for (model in NextWordModelChoice.entries) {
            val name = NextWordModelDownloads.modelFile(File("files"), model).name
            assertEquals(model, NextWordModelDownloads.named(name, NextWordModelDownloads.sizeBytes(model)))
            // Someone else's file of the same name, as SmolLM2-360M has.
            assertNull(NextWordModelDownloads.named(name, NextWordModelDownloads.sizeBytes(model) - 512))
        }
    }

    @Test
    fun noTwoModelsShareAFile() {
        val files = NextWordModelChoice.entries.flatMap { NextWordModelDownloads.filesOf(File("files"), it) }
        assertEquals(files.size, files.toSet().size)
    }
}
