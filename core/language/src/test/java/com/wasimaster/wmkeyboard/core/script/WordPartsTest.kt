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

    @Test
    fun `marks of the user's own open a part wherever they stand (#1621)`() {
        val marks = WordParts.MARKS + "|•<>0123456789"
        for (text in listOf("a|", "|", "•", "<", "x>", "4", "2024")) {
            assertTrue(text, WordParts.opensPart(text, marks = marks))
        }
        // The built-in ones still want a word in front of them.
        assertFalse(WordParts.opensPart("-", marks = marks))
        assertFalse(WordParts.opensPart("https://", marks = marks))
        // And only the marks listed count.
        assertFalse(WordParts.opensPart("4"))
        assertFalse(WordParts.opensPart("a|"))
        assertFalse(WordParts.opensPart("well-", marks = "|"))
    }
}
