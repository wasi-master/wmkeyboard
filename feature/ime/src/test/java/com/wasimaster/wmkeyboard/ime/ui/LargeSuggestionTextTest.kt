package com.wasimaster.wmkeyboard.ime.ui

import com.wasimaster.wmkeyboard.core.settings.PlainSuggestionTextScale
import com.wasimaster.wmkeyboard.core.settings.SuggestionTextScaleRange
import com.wasimaster.wmkeyboard.core.ui.LongWordFit
import com.wasimaster.wmkeyboard.core.ui.TextFitting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Issue #1480: how suggestion text past 160% is kept inside its row. */
class LargeSuggestionTextTest {

    /** Letters with a tail, which any word may have. */
    private val row = InkReach(above = 0.8f, below = 0.2f)

    /** A word of short letters: nothing above the x-height or below the line. */
    private val short = InkReach(above = 0.5f, below = 0f)

    @Test
    fun `the range goes past what is always drawn as asked`() {
        assertTrue(PlainSuggestionTextScale in SuggestionTextScaleRange)
        assertTrue(SuggestionTextScaleRange.endInclusive > PlainSuggestionTextScale)
    }

    @Test
    fun `a row with the room draws the size asked for`() {
        assertEquals(60f, fittedTextPx(wanted = 60f, plain = 32f, room = 80f, words = row, row = row), 0f)
    }

    @Test
    fun `a shorter row draws as much as fits`() {
        assertEquals(44f, fittedTextPx(wanted = 60f, plain = 32f, room = 44f, words = row, row = row), 0.001f)
    }

    @Test
    fun `the size does not follow the letters of each word`() {
        val tall = fittedTextPx(wanted = 60f, plain = 32f, room = 44f, words = row, row = row)
        val low = fittedTextPx(wanted = 60f, plain = 32f, room = 44f, words = short, row = row)
        assertEquals(tall, low, 0f)
    }

    @Test
    fun `text is only drawn under 160 percent where it would be cut off there`() {
        // A row too short for a tail at 160%, and a word without one.
        assertEquals(32f, fittedTextPx(wanted = 60f, plain = 32f, room = 24f, words = short, row = row), 0f)
        assertEquals(24f, fittedTextPx(wanted = 60f, plain = 32f, room = 24f, words = row, row = row), 0.001f)
    }

    @Test
    fun `text with nothing to measure keeps the size asked for`() {
        val nothing = InkReach(0f, 0f)
        assertEquals(60f, fittedTextPx(wanted = 60f, plain = 32f, room = 24f, words = nothing, row = nothing), 0f)
    }

    @Test
    fun `whatever the row, the words stay inside it`() {
        // Plain letters, Pinyin over a character, a mark under one.
        val reaches = listOf(short, row, InkReach(1.35f, 0.1f), InkReach(0.7f, 0.6f), InkReach(0.1f, 0.5f))
        for (room in listOf(10f, 24f, 31f, 44f, 60f, 80f, 108f)) {
            for (words in reaches) {
                val all = words.union(row)
                for (wanted in listOf(33f, 40f, 60f)) {
                    val size = fittedTextPx(wanted, plain = 32f, room = room, words = words, row = all)
                    val baseline = fittedBaselinePx(size, room, words, all)
                    val note = "$words in $room at $wanted"
                    assertTrue(note, size <= wanted)
                    assertTrue(note, baseline - words.above * size >= -0.01f)
                    assertTrue(note, baseline + words.below * size <= room + 0.01f)
                }
            }
        }
    }

    @Test
    fun `a taller row never draws smaller text`() {
        for (words in listOf(short, row, InkReach(1.35f, 0.1f))) {
            var last = 0f
            for (room in 10..110) {
                val size = fittedTextPx(60f, 32f, room.toFloat(), words, words.union(row))
                assertTrue("$words at $room", size >= last)
                last = size
            }
        }
    }

    @Test
    fun `ordinary letters sit in the middle of a row with room to spare`() {
        // 0.8 above and 0.2 below at 50 px is 40 and 10, so 25 px over each side of 100.
        assertEquals(65f, fittedBaselinePx(size = 50f, room = 100f, words = short, row = row), 0.001f)
    }

    @Test
    fun `a word too wide gives back what it has past 160 percent first`() {
        assertEquals(1f, easeLargeText(100f, 120f, plainShare = 0.6f), 0f)
        assertEquals(120f * 0.97f / 150f, easeLargeText(150f, 120f, plainShare = 0.6f), 0.001f)
        assertEquals(0.6f, easeLargeText(1000f, 120f, plainShare = 0.6f), 0f)
        // At 160% and under there is nothing to give back.
        assertEquals(1f, easeLargeText(1000f, 120f, plainShare = 1f), 0f)
    }

    @Test
    fun `easing comes before the way chosen for long words`() {
        // A word 150 px wide only has to lose some of its extra size.
        val eased = fitSuggestionText(150f, 120f, TextFitting(LongWordFit.CUT_OFF), plainShare = 0.6f)
        assertTrue(eased.fontScale < 1f)
        assertFalse(eased.condensed)
        // One still too wide at 160% is fitted from there as it is at 160%.
        val large = fitSuggestionText(1000f, 120f, plainShare = 0.6f)
        val plain = fitSuggestionText(600f, 120f)
        assertEquals(plain.fontScale * 0.6f, large.fontScale, 0.001f)
        assertEquals(plain.scaleX, large.scaleX, 0.001f)
    }
}
