package com.wasimaster.wmkeyboard.ime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The first and last line as the app drew them, for the spacebar touchpad. */
class CaretEdgeLineTest {

    /** 60 characters with no line break, drawn as lines of 20. */
    private val wrapped = CaretEdgeLine.Drawn(0, 60, listOf(20, 40))

    private fun down(caret: Int, drawn: CaretEdgeLine.Drawn? = wrapped) =
        CaretEdgeLine.onEdge(drawn, caret, rest = 60 - caret, up = false)

    private fun up(caret: Int, drawn: CaretEdgeLine.Drawn? = wrapped) =
        CaretEdgeLine.onEdge(drawn, caret, rest = caret, up = true)

    @Test
    fun `down stays only on the last drawn line`() {
        assertEquals(false, down(5))
        assertEquals(false, down(39))
        assertEquals(true, down(40))
        assertEquals(true, down(55))
    }

    @Test
    fun `up stays only on the first drawn line`() {
        assertEquals(true, up(5))
        assertEquals(true, up(19))
        assertEquals(false, up(20))
        assertEquals(false, up(55))
    }

    @Test
    fun `lines before the last line break do not count`() {
        // Five short lines, the caret on the last, which starts at 40.
        val lines = CaretEdgeLine.Drawn(0, 50, listOf(10, 20, 30, 40))
        assertEquals(true, CaretEdgeLine.onEdge(lines, 45, rest = 5, up = false))
    }

    @Test
    fun `an app that has not said is not guessed for`() {
        assertNull(down(55, null))
        assertNull(up(5, null))
    }

    @Test
    fun `text out of view is not guessed for`() {
        assertNull(down(45, CaretEdgeLine.Drawn(20, 50, listOf(40))))
        assertNull(up(25, CaretEdgeLine.Drawn(22, 60, listOf(40))))
        assertNull(down(5, CaretEdgeLine.Drawn(20, 60, listOf(40))))
    }

    @Test
    fun `a wrapped line in view is enough to let the arrow go`() {
        assertEquals(false, down(25, CaretEdgeLine.Drawn(20, 50, listOf(40))))
    }
}
