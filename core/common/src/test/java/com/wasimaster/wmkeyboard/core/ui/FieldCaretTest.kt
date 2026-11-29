package com.wasimaster.wmkeyboard.core.ui

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Test

/** How tall the caret in the keyboard's own fields is, and how they scroll to it (#1633). */
class FieldCaretTest {

    private fun text(value: String, vararg sizes: Pair<IntRange, TextUnit>) = AnnotatedString(
        value,
        sizes.map { (range, size) -> AnnotatedString.Range(SpanStyle(fontSize = size), range.first, range.last + 1) },
    )

    private fun size(text: AnnotatedString, offset: Int) = caretFontSize(text, 14f, offset)

    @Test
    fun `plain text has the size of the field`() {
        assertEquals(14f, size(AnnotatedString(""), 0), 0f)
        assertEquals(14f, size(AnnotatedString("plain"), 3), 0f)
        val bold = AnnotatedString("bold", listOf(AnnotatedString.Range(SpanStyle(fontWeight = FontWeight.Bold), 0, 4)))
        assertEquals(14f, size(bold, 2), 0f)
    }

    @Test
    fun `a caret in a heading is as tall as the heading, at both ends of it`() {
        // "# " is hidden, as a note's Markdown is, and the heading is 21 sp.
        val note = text("# Title\nbody", 0..6 to 21.sp, 0..1 to 0.sp)
        assertEquals(21f, size(note, 2), 0f)
        assertEquals(21f, size(note, 4), 0f)
        assertEquals(21f, size(note, 7), 0f)
        // The next line is its own.
        assertEquals(14f, size(note, 8), 0f)
        assertEquals(14f, size(note, 12), 0f)
    }

    @Test
    fun `hidden characters and empty lines fall back to the size of the field`() {
        assertEquals(14f, size(text("# ", 0..1 to 0.sp), 1), 0f)
        val heading = text("Title\n\nbody", 0..4 to 21.sp)
        assertEquals(14f, size(heading, 6), 0f)
    }

    @Test
    fun `a relative size is of the size around it`() {
        assertEquals(28f, size(text("big", 0..2 to 2.em), 1), 0f)
        assertEquals(42f, size(text("big", 0..2 to 21.sp, 0..2 to 2.em), 1), 0f)
    }

    @Test
    fun `an offset out of the text is harmless`() {
        val note = text("ab", 0..1 to 21.sp)
        assertEquals(21f, size(note, 0), 0f)
        assertEquals(21f, size(note, 2), 0f)
        assertEquals(14f, size(note, 9), 0f)
    }

    @Test
    fun `a field scrolls no further than it takes to show the caret`() {
        fun scroll(at: Float, now: Int) = scrollToShowCaret(at, margin = 10f, now = now, viewport = 100, max = 200)
        assertEquals("in view already", 50, scroll(at = 100f, now = 50))
        assertEquals("off the right", 60, scroll(at = 150f, now = 50))
        assertEquals("off the left", 30, scroll(at = 40f, now = 50))
        assertEquals("the start", 0, scroll(at = 0f, now = 50))
        assertEquals("the end", 200, scroll(at = 300f, now = 50))
        assertEquals("not laid out yet", 7, scrollToShowCaret(90f, 10f, now = 7, viewport = 0, max = 0))
    }
}
