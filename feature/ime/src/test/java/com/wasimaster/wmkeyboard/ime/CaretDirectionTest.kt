package com.wasimaster.wmkeyboard.ime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Left and right on the screen as offsets in the text (#1944). */
class CaretDirectionTest {

    private val salam = "\u0633\u0644\u0627\u0645" // four Arabic letters
    private val shalom = "\u05E9\u05DC\u05D5\u05DD" // four Hebrew letters

    @Test
    fun `right is on and left is back in left-to-right text`() {
        assertEquals(CaretWalk(2, 2), caretWalk("abc", "def", 2))
        assertEquals(CaretWalk(-2, 2), caretWalk("abc", "def", -2))
    }

    @Test
    fun `steps with no text left that way are not taken`() {
        assertEquals(CaretWalk(1, 1), caretWalk("abc", "d", 5))
        assertEquals(CaretWalk(0, 0), caretWalk("", "abc", -1))
    }

    @Test
    fun `an emoji is one step`() {
        assertEquals(CaretWalk(2, 1), caretWalk("a", "\uD83D\uDE00b", 1))
    }

    @Test
    fun `right is back and left is on in right-to-left text`() {
        assertEquals(CaretWalk(-1, 1), caretWalk(salam, "", 1))
        assertEquals(CaretWalk(0, 0), caretWalk(salam, "", -1))
        assertEquals(CaretWalk(1, 1), caretWalk("", salam, -1))
        assertEquals(CaretWalk(2, 2), caretWalk("\u0633", "\u0644\u0627\u0645", -2))
    }

    @Test
    fun `a right-to-left run in a left-to-right line goes by its own direction`() {
        // Drawn as "abc " and then the word from right to left, so the place
        // right of the space is in front of the word's last letter.
        assertEquals(CaretWalk(3, 1), caretWalk("abc ", shalom, 1))
        assertEquals(CaretWalk(-1, 1), caretWalk("abc \u05E9\u05DC", "\u05D5\u05DD", 1))
    }

    @Test
    fun `off the end of a line is the next one the text reads to`() {
        assertEquals(CaretWalk(1, 1), caretWalk("$salam\n$salam", "\n$salam", -1))
        assertEquals(CaretWalk(-1, 1), caretWalk("$salam\n", salam, 1))
    }

    @Test
    fun `a blank line between two in Arabic goes by them`() {
        assertEquals(CaretWalk(-1, 1), caretWalk("$salam\n", "\n$salam", 1))
        assertEquals(CaretWalk(1, 1), caretWalk("$salam\n", "\n$salam", -1))
        assertTrue(lineReadsRightToLeft("$salam\n", "\n$salam"))
    }

    @Test
    fun `held to its line a step does not leave it`() {
        assertEquals(CaretWalk(0, 0), caretWalk("a\n", "\nb", 1, stopAtBreak = true))
        assertEquals(CaretWalk(1, 1), caretWalk("a\n", "c\nb", 3, stopAtBreak = true))
        assertEquals(CaretWalk(0, 0), caretWalk("$salam\n", "\n$salam", 1, stopAtBreak = true))
    }

    @Test
    fun `a line goes by its first letter`() {
        assertTrue(lineReadsRightToLeft("$salam abc", ""))
        assertFalse(lineReadsRightToLeft("abc $salam", ""))
        assertFalse(lineReadsRightToLeft("$salam\nabc", ""))
        assertFalse(lineReadsRightToLeft("", ""))
    }

    @Test
    fun `the keyboard's own boxes go by the screen too`() {
        assertEquals(3, CaretText(salam, caret = 4).caretMovedOnScreen(1).at)
        assertEquals(1, CaretText("abc", caret = 0).caretMovedOnScreen(1).at)
        // A selection let go of with Left ends at its left side, which is its end here.
        assertEquals(3, CaretText(salam, caret = 3, anchor = 1).caretMovedOnScreen(-1).at)
    }
}
