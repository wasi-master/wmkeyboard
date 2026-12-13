package com.wasimaster.wmkeyboard.core.script

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WordPartsTest {

    @Test
    fun `a mark after a word opens the next part`() {
        for (text in listOf("well-", "and/", "file_", "C\\", "3-", "R&")) {
            assertTrue(text, WordParts.opensPart(text))
        }
    }

    @Test
    fun `a mark with no word in front opens nothing`() {
        for (text in listOf("", "-", "- ", " -", "--", "https://", "well", "well.")) {
            assertFalse(text, WordParts.opensPart(text))
        }
    }

    @Test
    fun `only the text up to the end counts`() {
        assertTrue(WordParts.opensPart("well-known", 5))
        assertFalse(WordParts.opensPart("well-known", 6))
    }
}
