package com.wasimaster.wmkeyboard.ime.floating

import com.wasimaster.wmkeyboard.core.accessibility.ScreenBox
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fitting a translation over its text, and telling what needs none (#1592). */
class ScreenTextFitTest {

    private fun box(left: Int, top: Int, width: Int, height: Int) = ScreenBox(left, top, left + width, top + height)

    private val area = box(0, 0, 1000, 2000)

    /** Letters as wide as the size and lines as tall as twice it, broken between [words]. */
    private fun measure(vararg words: Int): (Int, Int) -> TextRoom = { size, width ->
        var lines = 1
        var used = 0
        var widest = 0
        for (word in words) {
            val wide = word * size
            if (used > 0 && used + wide > width) {
                lines++
                used = 0
            }
            used += wide
            widest = maxOf(widest, used)
        }
        TextRoom(width = widest, height = lines * size * 2, word = words.max() * size)
    }

    @Test
    fun `a translation that fits keeps the original's size and box`() {
        val box = box(100, 100, 200, 40)
        assertEquals(PlacedText(box, 20, cut = false), ScreenTextFit.place(box, area, 20, false, measure(5)))
    }

    @Test
    fun `a little smaller beats taking more room`() {
        val box = box(100, 100, 100, 40)
        assertEquals(PlacedText(box, 16, cut = false), ScreenTextFit.place(box, area, 20, false, measure(6)))
    }

    @Test
    fun `a much longer one spreads, no wider than it needs, from the side it is read from`() {
        val box = box(100, 100, 100, 40)
        val room = box(0, 100, 300, 40)
        assertEquals(PlacedText(box(100, 100, 200, 40), 20, cut = false), ScreenTextFit.place(box, room, 20, false, measure(10)))
        // Read from the right, it keeps its right edge.
        assertEquals(PlacedText(box(0, 100, 200, 40), 20, cut = false), ScreenTextFit.place(box, room, 20, true, measure(10)))
    }

    @Test
    fun `a spread one is moved over when it would leave its room`() {
        val box = box(100, 100, 100, 40)
        val room = box(50, 100, 200, 40)
        val placed = ScreenTextFit.place(box, room, 20, false, measure(9))
        assertEquals(box(70, 100, 180, 40), placed.box)
    }

    @Test
    fun `what fits nowhere is cut at the smallest size, in all the room there is`() {
        val box = box(0, 0, 50, 20)
        val room = box(0, 0, 80, 20)
        assertEquals(PlacedText(room, ScreenTextFit.MIN_SP, cut = true), ScreenTextFit.place(box, room, 14, false, measure(5, 5, 5, 5)))
    }

    @Test
    fun `a word is never broken to fit`() {
        // Tall enough for many lines, too narrow for the word above size 10.
        val box = box(0, 0, 100, 400)
        assertEquals(PlacedText(box, 10, cut = false), ScreenTextFit.place(box, box, 20, false, measure(10)))
    }

    @Test
    fun `the original's size is its line's, else what fills its box, within limits`() {
        assertEquals(16, ScreenTextFit.originalSp(40, box(0, 0, 500, 200), 2f, measure(5)))
        assertEquals(ScreenTextFit.MAX_MEASURED_SP, ScreenTextFit.originalSp(400, box(0, 0, 500, 400), 2f, measure(5)))
        assertEquals(ScreenTextFit.MIN_SP, ScreenTextFit.originalSp(4, box(0, 0, 500, 40), 2f, measure(5)))
        assertEquals(15, ScreenTextFit.originalSp(0, box(0, 0, 500, 30), 2f, measure(5)))
        assertEquals(ScreenTextFit.MAX_GUESSED_SP, ScreenTextFit.originalSp(0, box(0, 0, 500, 300), 2f, measure(5)))
        assertEquals(ScreenTextFit.MIN_SP, ScreenTextFit.originalSp(0, box(0, 0, 5, 5), 2f, measure(5)))
    }

    @Test
    fun `room stops half way to a neighbour on each side`() {
        val middle = box(200, 100, 100, 40)
        val right = box(400, 100, 100, 40)
        val below = box(200, 160, 100, 40)
        val room = ScreenTextFit.roomAround(middle, listOf(box(0, 100, 100, 40), right, below), area)
        assertEquals(ScreenBox(150, 100, 350, 150), room)
        val other = ScreenTextFit.roomAround(right, listOf(middle), area)
        assertFalse(room.overlap(other) > 0f)
    }

    @Test
    fun `room is never out of the area, nor less than the box, nor without end`() {
        val edge = box(950, 1980, 50, 20)
        assertEquals(ScreenBox(850, 1980, 1000, 2000), ScreenTextFit.roomAround(edge, emptyList(), area))
        // One lying over it takes none of its own box.
        val box = box(100, 100, 100, 40)
        val room = ScreenTextFit.roomAround(box, listOf(box(120, 110, 20, 20)), area)
        assertEquals(box, box.within(room))
    }

    @Test
    fun `the direction is the text's own`() {
        assertTrue(ScreenTextFit.readsFromRight("مرحبا"))
        assertTrue(ScreenTextFit.readsFromRight("12. שלום hello"))
        assertFalse(ScreenTextFit.readsFromRight("Hello مرحبا"))
        assertFalse(ScreenTextFit.readsFromRight("নমস্কার"))
        assertFalse(ScreenTextFit.readsFromRight("123"))
    }

    @Test
    fun `a language is only told from enough of it`() {
        assertFalse(ScreenLanguages.enoughToTell("Home 1234567890"))
        assertTrue(ScreenLanguages.enoughToTell("Good morning everyone"))
        assertFalse(ScreenLanguages.enoughToTell("設定"))
        assertTrue(ScreenLanguages.enoughToTell("設定画面"))
    }

    @Test
    fun `only what is surely in the target already is left out`() {
        assertTrue(ScreenLanguages.same("en", "en"))
        assertTrue(ScreenLanguages.same("iw", "he") == ScreenLanguages.same("he", "he"))
        assertFalse(ScreenLanguages.same("", "en"))
        assertFalse(ScreenLanguages.same("fr", "en"))
        assertFalse(ScreenLanguages.same("hi-Latn", "hi"))
        assertFalse(ScreenLanguages.same("zh", "zh-TW"))
        assertFalse(ScreenLanguages.same("zh-Hans", "zh-CN"))
    }
}
