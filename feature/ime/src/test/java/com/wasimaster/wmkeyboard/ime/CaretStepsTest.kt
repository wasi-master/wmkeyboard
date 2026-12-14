package com.wasimaster.wmkeyboard.ime

import org.junit.Assert.assertEquals
import org.junit.Test

/** One read for a drag's worth of caret steps (#1474). */
class CaretStepsTest {

    @Test
    fun `plain characters are one step each`() {
        assertEquals(3, caretStepChars("hello", 3, backward = true))
        assertEquals(3, caretStepChars("hello", 3, backward = false))
    }

    @Test
    fun `an emoji is one step either way`() {
        val text = "a\uD83D\uDE00b"
        assertEquals(1, caretStepChars(text, 1, backward = true))
        assertEquals(3, caretStepChars(text, 2, backward = true))
        assertEquals(1, caretStepChars(text, 1, backward = false))
        assertEquals(3, caretStepChars(text, 2, backward = false))
    }

    @Test
    fun `an emoji of several characters is one step either way`() {
        val heart = "\u2764\uFE0F"
        val family = "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67"
        val text = "a$heart$family"
        assertEquals(family.length, caretStepChars(text, 1, backward = true))
        assertEquals(family.length + heart.length, caretStepChars(text, 2, backward = true))
        assertEquals(1 + heart.length, caretStepChars(text, 2, backward = false))
        assertEquals(text.length, caretStepChars(text, 3, backward = false))
    }

    @Test
    fun `a vowel sign is still a step of its own`() {
        assertEquals(1, caretStepChars("\u0995\u09BF", 1, backward = true))
        assertEquals(1, caretStepChars("\u0995\u09BF", 1, backward = false))
    }

    @Test
    fun `a plugin counts an emoji as one`() {
        val text = "a\uD83D\uDE00b"
        assertEquals(1, codePointChars(text, 1, fromEnd = true))
        assertEquals(3, codePointChars(text, 2, fromEnd = true))
        assertEquals(3, codePointChars(text, 2, fromEnd = false))
        assertEquals(4, codePointChars(text, 9, fromEnd = true))
        assertEquals(0, codePointChars(text, 0, fromEnd = true))
    }

    @Test
    fun `steps past the end of the text cover nothing more`() {
        assertEquals(2, caretStepChars("ab", 10, backward = true))
        assertEquals(0, caretStepChars("", 4, backward = false))
    }
}
