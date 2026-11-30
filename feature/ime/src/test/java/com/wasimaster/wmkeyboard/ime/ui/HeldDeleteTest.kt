package com.wasimaster.wmkeyboard.ime.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What a held delete key takes at each repeat (#1643). */
class HeldDeleteTest {

    @Test
    fun `with words off every repeat takes a letter`() {
        val held = HeldDelete(words = false, lettersMs = 0)
        assertFalse(held.takesWord(1_000))
        assertFalse(held.takesWord(60_000))
    }

    @Test
    fun `with no time set the first repeat already takes a word`() {
        val held = HeldDelete(words = true, lettersMs = 0)
        assertTrue(held.takesWord(1_000))
        assertTrue(held.takesWord(1_140))
    }

    @Test
    fun `letters come first and words follow until the lift`() {
        val held = HeldDelete(words = true, lettersMs = 1_000)
        val repeats = (0L..1_200L step 50).map { held.takesWord(5_300 + it) }
        assertEquals("letters, one every 50 ms for a second", 20, repeats.takeWhile { !it }.size)
        assertTrue(repeats.drop(20).all { it })
    }

    @Test
    fun `the time runs from the first repeat`() {
        val held = HeldDelete(words = true, lettersMs = 1_000)
        assertFalse(held.takesWord(9_000_000))
        assertFalse(held.takesWord(9_000_999))
        assertTrue(held.takesWord(9_001_000))
    }

    @Test
    fun `a new hold starts with letters again`() {
        val first = HeldDelete(words = true, lettersMs = 500)
        first.takesWord(0)
        assertTrue(first.takesWord(500))
        assertFalse(HeldDelete(words = true, lettersMs = 500).takesWord(600))
    }
}
