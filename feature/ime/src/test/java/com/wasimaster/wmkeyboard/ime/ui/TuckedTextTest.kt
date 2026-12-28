package com.wasimaster.wmkeyboard.ime.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** A tucked clip's one line of text, made from the start of the clip alone (#1588). */
class TuckedTextTest {

    /** How it was made out of the whole clip. */
    private fun whole(text: String) = text.trim().replace(Regex("\\s+"), " ").take(80)

    @Test
    fun `it reads as the whole clip tidied would`() {
        val long = "word ".repeat(100_000)
        val texts = listOf(
            "",
            "   \n ",
            "one",
            "  one \n\n two\tthree  ",
            "x".repeat(79),
            "x".repeat(80) + " ",
            "x".repeat(81),
            long,
            " \n" + long,
            // Runs of space across and well past where each look ends.
            "a" + " ".repeat(158) + "b" + " ".repeat(500) + "c".repeat(100),
            "a" + " ".repeat(5_000) + "b",
            "a" + " ".repeat(5_000),
            "x".repeat(159) + " \n ".repeat(40) + "y",
            "a\u00A0\u2003b \u00A0" + "c ".repeat(200),
            "\uD83D\uDE00".repeat(100),
            "a \uD83D\uDE00\n".repeat(60),
        )
        for (text in texts) assertEquals(whole(text), tuckedText(text))
    }

    @Test
    fun `an upright stack gives the newest its whole circle and the rest what shows`() {
        // Circles of 26, each 11 further down than the one over it (#1942).
        assertEquals(0, tuckedColumnAt(0f, 26f, 11f, 4))
        assertEquals(0, tuckedColumnAt(26f, 26f, 11f, 4))
        assertEquals(1, tuckedColumnAt(27f, 26f, 11f, 4))
        assertEquals(2, tuckedColumnAt(40f, 26f, 11f, 4))
        assertEquals(3, tuckedColumnAt(200f, 26f, 11f, 4))
        assertEquals(0, tuckedColumnAt(200f, 26f, 11f, 1))
    }
}
