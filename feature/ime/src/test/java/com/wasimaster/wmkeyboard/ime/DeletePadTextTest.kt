package com.wasimaster.wmkeyboard.ime

import org.junit.Assert.assertEquals
import org.junit.Test

/** Where a backspace swipe up and sideways has got to in the text before the cursor. */
class DeletePadTextTest {

    private fun lastWord(text: CharSequence): Int {
        val trimmed = text.trimEnd()
        return text.length - (trimmed.lastIndexOf(' ') + 1)
    }

    private fun firstWord(text: CharSequence): Int {
        val lead = text.length - text.trimStart().length
        val end = text.indexOf(' ', lead)
        return if (end < 0) text.length else end
    }

    private fun reach(
        text: String,
        lines: Int,
        units: Int = 0,
        wraps: List<Int> = emptyList(),
        edges: CharacterEdges? = null,
        byWord: Boolean = false,
    ) = DeletePadText.reach(
        text, lines, units, wraps, edges,
        back = { if (byWord) lastWord(it) else 1 },
        ahead = { if (byWord) firstWord(it) else 1 },
        grapheme = { if (it[0].isHighSurrogate()) 2 else 1 },
    )

    /** What would be left in front of the cursor. */
    private fun left(text: String, reach: DeletePadReach) = text.dropLast(reach.length)

    @Test
    fun `a line up stops straight above and not at the start of the line`() {
        val text = "first line here\nsecond"
        assertEquals("first ", left(text, reach(text, 1)))
    }

    @Test
    fun `a shorter line above ends at its end`() {
        val text = "ab\nlonger line"
        assertEquals("ab", left(text, reach(text, 1)))
    }

    @Test
    fun `an empty line is a line of its own`() {
        val text = "first\n\nabc"
        assertEquals("first\n", left(text, reach(text, 1)))
        assertEquals("fir", left(text, reach(text, 2)))
    }

    @Test
    fun `a cursor at the start of a line goes to the start of the one above`() {
        val text = "one\ntwo\n"
        assertEquals("one\n", left(text, reach(text, 1)))
    }

    @Test
    fun `left goes on from the place above`() {
        val text = "first line here\nsecond"
        assertEquals(DeletePadReach(1, 2, text.length - 4), reach(text, 1, units = 2))
        assertEquals("first line ", left("first line here\nlonger than it", reach("first line here\nlonger than it", 1, 1, byWord = true)))
    }

    @Test
    fun `right gives text back and stops at the cursor`() {
        val text = "first line here\nsecond"
        assertEquals("first li", left(text, reach(text, 1, units = -2)))
        val all = reach("ab\ncd", 1, units = -9)
        assertEquals(DeletePadReach(1, -3, 0), all)
    }

    @Test
    fun `past the first line is the start of the text`() {
        assertEquals(DeletePadReach(1, 0, 5), reach("hello", 3))
        assertEquals(DeletePadReach(2, 0, 5), reach("ab\ncd", 7))
        assertEquals(DeletePadReach(0, 0, 0), reach("", 2))
    }

    @Test
    fun `a wrapped line is a line`() {
        val text = "aaaa bbbb cccc"
        assertEquals("aaaa bbbb", left(text, reach(text, 1, wraps = listOf(5, 10))))
        // The end of a wrapped line is drawn at the start of the next one.
        assertEquals("aaaa", left(text, reach(text, 2, wraps = listOf(5, 10))))
    }

    @Test
    fun `the drawn place wins over the count`() {
        // Wide letters above, narrow ones below: four narrow are one wide.
        val text = "WWWW\niiii"
        val left = floatArrayOf(0f, 40f, 80f, 120f, 160f, 0f, 10f, 20f, 30f)
        val right = floatArrayOf(40f, 80f, 120f, 160f, 160f, 10f, 20f, 30f, 40f)
        assertEquals("W", left(text, reach(text, 1, edges = CharacterEdges(left, right))))
        // A line the editor said nothing about goes by the count.
        left[2] = Float.NaN
        assertEquals("WWWW", left(text, reach(text, 1, edges = CharacterEdges(left, right))))
    }

    @Test
    fun `an emoji is never cut in half`() {
        val text = "\uD83D\uDE00\uD83D\uDE00\nabc"
        assertEquals("\uD83D\uDE00", left(text, reach(text, 1)))
    }

    @Test
    fun `no lines is the plain sideways swipe`() {
        assertEquals("one ", left("one two", reach("one two", 0, 1, byWord = true)))
    }
}
