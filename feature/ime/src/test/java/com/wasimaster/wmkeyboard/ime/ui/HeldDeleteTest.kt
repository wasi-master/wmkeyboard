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
    fun `with no speed-up the pace stays the interval`() {
        val held = HeldDelete(words = true, lettersMs = 0)
        held.takesWord(1_000)
        assertEquals(140L, held.pace(1_000, 140))
        assertEquals(140L, held.pace(60_000, 140))
    }

    @Test
    fun `a sped-up hold climbs to its full speed and stays there`() {
        val held = HeldDelete(words = false, lettersMs = 0, speedUp = 4)
        held.takesWord(10_000)
        assertEquals("the first repeat waits the interval", 100L, held.pace(10_000, 100))
        assertEquals("half way up the climb", 40L, held.pace(10_000 + DELETE_SPEED_UP_RAMP_MS / 2, 100))
        assertEquals(25L, held.pace(10_000 + DELETE_SPEED_UP_RAMP_MS, 100))
        assertEquals(25L, held.pace(10_000 + 10 * DELETE_SPEED_UP_RAMP_MS, 100))
    }

    @Test
    fun `a sped-up hold never goes below the floor`() {
        assertEquals(DELETE_PACE_FLOOR_MS, heldDeletePace(20, 60_000, 5))
        assertEquals("an interval already under the floor is kept", 10L, heldDeletePace(10, 60_000, 5))
    }

    @Test
    fun `a new hold starts with letters again`() {
        val first = HeldDelete(words = true, lettersMs = 500)
        first.takesWord(0)
        assertTrue(first.takesWord(500))
        assertFalse(HeldDelete(words = true, lettersMs = 500).takesWord(600))
    }
}
