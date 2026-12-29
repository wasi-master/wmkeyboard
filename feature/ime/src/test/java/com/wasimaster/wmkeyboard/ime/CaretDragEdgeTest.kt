package com.wasimaster.wmkeyboard.ime

import org.junit.Assert.assertEquals
import org.junit.Test

/** Which arrow keys of a caret drag have somewhere to go (#2028). */
class CaretDragEdgeTest {

    private fun open(
        before: String,
        after: String,
        way: DragWay,
        steps: Int = 1,
        holdLine: Boolean = false,
        pending: Int = 0,
        sure: Boolean = true,
    ) = dragStepsOpen(before, after, way, steps, holdLine, pending, sure)

    @Test
    fun `no step goes past either end of the text`() {
        assertEquals(0, open("", "abc", DragWay.UP))
        assertEquals(0, open("", "abc", DragWay.LEFT))
        assertEquals(0, open("abc", "", DragWay.DOWN))
        assertEquals(0, open("abc", "", DragWay.WORD_ON))
        assertEquals(2, open("ab", "c", DragWay.LEFT, steps = 5))
        // Up on the first line still goes: the app takes it to the start.
        assertEquals(1, open("a", "bc", DragWay.UP))
    }

    @Test
    fun `a blank line is not left sideways right after a step up or down`() {
        assertEquals(1, open("a\n", "\nb", DragWay.RIGHT))
        assertEquals(0, open("a\n", "\nb", DragWay.RIGHT, holdLine = true))
        assertEquals(0, open("a\n", "\nb", DragWay.LEFT, holdLine = true))
    }

    @Test
    fun `text that may be from before the last keys is read again where it matters`() {
        assertEquals(DRAG_LOOK_AGAIN, open("", "abc", DragWay.UP, sure = false))
        assertEquals(DRAG_LOOK_AGAIN, open("ab", "c", DragWay.LEFT, pending = 2, sure = false))
        assertEquals(1, open("abcdef", "", DragWay.LEFT, pending = 2, sure = false))
        assertEquals(1, open("a\nb\nc\nd", "", DragWay.UP, pending = 1, sure = false))
        assertEquals(DRAG_LOOK_AGAIN, open("abcdef", "", DragWay.LEFT, holdLine = true, sure = false))
    }
}
