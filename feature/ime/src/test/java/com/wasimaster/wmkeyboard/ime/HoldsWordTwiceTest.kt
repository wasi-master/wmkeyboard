package com.wasimaster.wmkeyboard.ime

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A word typed again behind its own first letters, after the app ended the composition (Telegram 16680). */
class HoldsWordTwiceTest {

    @Test
    fun `a word behind its own first letters is there twice`() {
        assertTrue(holdsWordTwice("ininv", "inv", gap = 2))
        assertTrue(holdsWordTwice("hihi", "hi", gap = 2))
    }

    @Test
    fun `other text in front of the word is not a copy of it`() {
        assertFalse(holdsWordTwice("uninv", "inv", gap = 2))
        assertFalse(holdsWordTwice("a inv", "inv", gap = 2))
    }

    @Test
    fun `a short read or a field that moved on says nothing`() {
        assertFalse(holdsWordTwice("inv", "inv", gap = 2))
        assertFalse(holdsWordTwice("ininvi", "inv", gap = 3))
        assertFalse(holdsWordTwice("", "inv", gap = 2))
        assertFalse(holdsWordTwice("invinv", "inv", gap = 4))
    }
}
