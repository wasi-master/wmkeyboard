package com.wasimaster.wmkeyboard.ime

import org.junit.Assert.assertEquals
import org.junit.Test

class DeleteLinesTest {

    @Test
    fun `the whole line goes with one break and leaves no empty line`() {
        // The break after it, wherever in the line the caret is.
        assertEquals(1 to 3, DeleteLines.whole("one\nt", "wo\nthree"))
        assertEquals(0 to 4, DeleteLines.whole("one\n", "two\nthree"))
        // The last line has none after it, so the one in front goes.
        assertEquals(4 to 0, DeleteLines.whole("one\ntwo", ""))
        // An empty line is only its break, and a lone line is only itself.
        assertEquals(0 to 1, DeleteLines.whole("one\n", "\ntwo"))
        assertEquals(2 to 1, DeleteLines.whole("on", "e"))
        assertEquals(0 to 0, DeleteLines.whole("", ""))
    }

    @Test
    fun `back takes the line up to its start, then the line above with its break`() {
        val before = "one\ntwo\nthr"
        assertEquals(3, DeleteLines.step(before, forward = false))
        assertEquals(listOf(3, 7, 11), DeleteLines.reach(before, 5, forward = false))
    }

    @Test
    fun `back at a line's start takes the line above and its break`() {
        assertEquals(4, DeleteLines.step("one\ntwo\n", forward = false))
    }

    @Test
    fun `forward takes the rest of the line, then the break and the line below`() {
        val after = "abc\ndef\ngh"
        assertEquals(listOf(3, 7, 10), DeleteLines.reach(after, 3, forward = true))
    }

    @Test
    fun `back goes a drawn line at a time through a wrapped paragraph`() {
        // Drawn as "the quick " / "brown fox " / "jumps".
        val before = "the quick brown fox jumps"
        val wraps = listOf(10, 20)
        assertEquals(5, DeleteLines.step(before, forward = false, wraps = wraps))
        assertEquals(listOf(5, 15, 25), DeleteLines.reach(before, 5, forward = false, wraps = wraps))
    }

    @Test
    fun `forward goes a drawn line at a time, then takes the break as before`() {
        val after = "the quick brown fox jumps\nnext"
        val wraps = listOf(10, 20)
        assertEquals(listOf(10, 20, 25, 30), DeleteLines.reach(after, 5, forward = true, wraps = wraps))
    }

    @Test
    fun `a wrap on a hard line start changes nothing`() {
        assertEquals(4, DeleteLines.step("\nabc", forward = true, wraps = listOf(1)))
        assertEquals(4, DeleteLines.step("one\ntwo\n", forward = false, wraps = listOf(4)))
    }

    @Test
    fun `nothing to take is no step`() {
        assertEquals(0, DeleteLines.step("", forward = true))
        assertEquals(emptyList<Int>(), DeleteLines.reach("", 2, forward = false))
    }

    @Test
    fun `an arm's lines follow the finger out and back`() {
        // Reached at 22 px, then a line per 32 px further.
        assertEquals(1, DeleteLines.linesForTravel(22f, slopPx = 22f, stepPx = 32f))
        assertEquals(1, DeleteLines.linesForTravel(53f, slopPx = 22f, stepPx = 32f))
        assertEquals(2, DeleteLines.linesForTravel(54f, slopPx = 22f, stepPx = 32f))
        assertEquals(4, DeleteLines.linesForTravel(118f, slopPx = 22f, stepPx = 32f))
        // Back towards the key, never below the first line.
        assertEquals(1, DeleteLines.linesForTravel(10f, slopPx = 22f, stepPx = 32f))
    }

    @Test
    fun `travel is measured along the arm's bearing`() {
        // Screen y grows down: a finger 50 px up is 50 px along the up arm.
        assertEquals(50f, DeleteLines.travelAlong(0f, 0f, -50f), 0.01f)
        assertEquals(40f, DeleteLines.travelAlong(180f, 3f, 40f), 0.01f)
        assertEquals(-40f, DeleteLines.travelAlong(0f, 0f, 40f), 0.01f)
    }
}
