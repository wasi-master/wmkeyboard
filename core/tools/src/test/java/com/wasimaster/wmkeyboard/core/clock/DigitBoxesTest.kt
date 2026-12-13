package com.wasimaster.wmkeyboard.core.clock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A time or a timer typed into its boxes (#1571). */
class DigitBoxesTest {

    private fun DigitBoxes.typing(digits: String): DigitBoxes = digits.fold(this) { b, c -> b.type(c.digitToInt()) }

    private val twelve = DigitBoxes.time(16, 45, hour24 = false)
    private val full = DigitBoxes.time(16, 45, hour24 = true)

    @Test fun noLeadingZeroNeeded() {
        assertEquals(listOf(7, 30), twelve.typing("730").values)
        assertEquals(listOf(7, 30), full.typing("730").values)
    }

    @Test fun aLeadingZeroIsFineToo() {
        assertEquals(listOf(7, 30), twelve.typing("0730").values)
        assertEquals(listOf(0, 5), full.typing("0005").values)
    }

    @Test fun twoDigitHours() {
        assertEquals(listOf(12, 5), twelve.typing("1205").values)
        assertEquals(listOf(23, 59), full.typing("2359").values)
    }

    @Test fun aDigitThatCannotBeAnHourStartsTheMinutes() {
        // 14 is no hour on a 12-hour clock, 25 on none.
        assertEquals(listOf(1, 45), twelve.typing("145").values)
        assertEquals(listOf(2, 50), full.typing("250").values)
    }

    @Test fun aMinutePastFiftyNineIsOneDigit() {
        assertEquals(listOf(7, 8), twelve.typing("78").values)
    }

    @Test fun oneDigitIsAlreadyATime() {
        val one = twelve.type(1)
        assertEquals(listOf(1, 45), one.values)
        assertEquals(0, one.box)
        assertEquals("1", one.text(0))
    }

    @Test fun zeroTwiceIsNoHourOnTwelve() {
        val zero = twelve.type(0)
        // Nothing to save yet: the hour stays what it was.
        assertEquals(listOf(4, 45), zero.values)
        assertFalse(zero.accepts(0))
        assertEquals(zero, zero.type(0))
        assertTrue((1..9).all(zero::accepts))
        assertTrue(full.type(0).accepts(0))
    }

    @Test fun theLastBoxStartsOver() {
        assertEquals(listOf(7, 15), twelve.typing("73015").values)
    }

    @Test fun typingIntoOneBoxLeavesTheOthers() {
        assertEquals(listOf(4, 20), twelve.select(1).typing("20").values)
    }

    @Test fun timers() {
        val t = DigitBoxes.duration(0, 0, 0)
        assertEquals(listOf(1, 30, 0), t.select(0).typing("0130").values)
        assertEquals(listOf(0, 5, 0), t.select(1).type(5).select(2).values)
        assertEquals(listOf(0, 0, 45), t.select(2).typing("45").values)
    }

    @Test fun backspaceEmptiesThenGoesBack() {
        val t = DigitBoxes.duration(1, 20, 30, box = 2)
        val emptied = t.backspace()
        assertEquals(listOf(1, 20, 0), emptied.values)
        assertEquals(2, emptied.box)
        assertEquals(1, emptied.backspace().box)
        // An hour from 1 to 12 has no empty: it keeps its number and gives the box up.
        val hour = twelve.type(1).backspace()
        assertEquals(listOf(1, 45), hour.values)
        assertEquals("", hour.typed)
    }

    @Test fun twelveHourClock() {
        assertEquals(listOf(12, 12, 11, 1), listOf(0, 12, 23, 13).map(DigitBoxes::hourOn12))
        assertEquals(listOf(0, 12, 23, 1), listOf(12 to false, 12 to true, 11 to true, 1 to false).map { (h, pm) -> DigitBoxes.hourOf12(h, pm) })
    }
}
