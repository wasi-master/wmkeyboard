package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.ime.FieldCopy.Extracted
import com.wasimaster.wmkeyboard.ime.FieldCopy.Field
import com.wasimaster.wmkeyboard.ime.FieldCopy.Reach
import com.wasimaster.wmkeyboard.ime.FieldCopy.Selection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** What the keyboard's Copy and Cut take to be selected, whole, and all there (#1588). */
class FieldCopyTest {

    private val nothing: () -> Extracted? = { null }

    private val unread: () -> Extracted? = {
        fail("the extracted text is not needed here")
        null
    }

    private fun all(selection: Selection): String {
        assertTrue("$selection", selection is Selection.All)
        return (selection as Selection.All).text.toString()
    }

    private fun selection(
        read: CharSequence?,
        start: Int = -1,
        end: Int = -1,
        cut: Boolean = false,
        field: Field? = null,
        extracted: () -> Extracted? = nothing,
    ) = FieldCopy.selection(read, start, end, cut, field, extracted)

    // ---- is anything selected ----

    @Test
    fun `an answer is believed, and costs no other read`() {
        assertEquals(true, FieldCopy.selected(true, unanswered = false, -1, -1, unread))
        assertEquals(false, FieldCopy.selected(false, unanswered = false, 5, 5, unread))
        assertEquals(false, FieldCopy.selected(false, unanswered = false, -1, -1, unread))
    }

    @Test
    fun `no answer never means nothing is selected`() {
        assertNull(FieldCopy.selected(false, unanswered = true, 5, 5, unread))
        assertNull(FieldCopy.selected(false, unanswered = true, -1, -1, unread))
        assertEquals(true, FieldCopy.selected(false, unanswered = true, 9, 5, unread))
    }

    @Test
    fun `a reported selection the editor does not read out is settled by the extracted text`() {
        // The report is out of date: there is only a caret now.
        assertEquals(false, FieldCopy.selected(false, unanswered = false, 0, 5) { Extracted("hello", 0, 5, 5) })
        assertEquals(true, FieldCopy.selected(false, unanswered = false, 0, 5) { Extracted("hello", 0, 0, 5) })
        // Nothing else to go on: the report stands.
        assertEquals(true, FieldCopy.selected(false, unanswered = false, 0, 5, nothing))
        assertEquals(true, FieldCopy.selected(false, unanswered = false, 0, 5) { Extracted("hello", 0, -1, -1) })
    }

    // ---- the whole field ----

    @Test
    fun `text from both sides of the caret is the whole field when the extracted text agrees`() {
        assertEquals(Reach.WHOLE, FieldCopy.reach(3, 2, 3, Extracted("hello", 0, 3, 3)))
        // An editor that does not say where its text starts gave all of it.
        assertEquals(Reach.WHOLE, FieldCopy.reach(3, 2, -1, Extracted("hello", -1, 3, 3)))
        assertEquals(Reach.UNKNOWN, FieldCopy.reach(3, 2, 3, null))
        // A window of the text that fits inside what was read says nothing about the rest.
        assertEquals(Reach.UNKNOWN, FieldCopy.reach(3, 2, 3, Extracted("ell", 1, 2, 2)))
    }

    @Test
    fun `it is only part when the caret or the extracted text is further in`() {
        // 2,000 characters either side of a caret 30,000 into the field.
        assertEquals(Reach.PART, FieldCopy.reach(2_000, 2_000, 30_000, null))
        assertEquals(Reach.PART, FieldCopy.reach(2_000, 2_000, 30_000, Extracted("x".repeat(4_000), 0, 2_000, 2_000)))
        assertEquals(Reach.PART, FieldCopy.reach(3, 2, 3, Extracted("hello there", 0, 3, 3)))
        assertEquals(Reach.PART, FieldCopy.reach(3, 2, 3, Extracted("hello", 10, 3, 3)))
    }

    // ---- the selected text ----

    @Test
    fun `a read as long as the reported selection is all of it`() {
        assertEquals("hello", all(selection("hello", 0, 5, extracted = unread)))
        assertEquals("hello", all(selection("hello", 5, 0, cut = true, extracted = unread)))
        val long = "x".repeat(300_000)
        assertEquals(long, all(selection(long, 0, long.length, cut = true, extracted = unread)))
    }

    @Test
    fun `a copy keeps a read nothing contradicts, a cut needs something to agree`() {
        assertEquals("hello", all(selection("hello", extracted = unread)))
        assertEquals("hello", all(selection("hello", 0, 3, extracted = unread)))
        assertEquals(Selection.Part, selection("hello", cut = true))
        assertEquals(Selection.Part, selection("hello", 0, 3, cut = true))
        assertEquals("hello", all(selection("hello", cut = true) { Extracted("hello there", 0, 0, 5) }))
        assertEquals("hello", all(selection("hello", 0, 3, cut = true) { Extracted("hello there", 0, 0, 5) }))
        assertEquals(Selection.Part, selection("hello", cut = true) { Extracted("hello there", 0, 0, 4) })
    }

    @Test
    fun `a read shorter than the reported selection is not kept on its own`() {
        assertEquals(Selection.Part, selection("ell", 0, 5))
        assertEquals(Selection.Part, selection("ell", 0, 5, cut = true))
        // The extracted text has no selection to go by.
        assertEquals(Selection.Part, selection("ell", 0, 5) { Extracted("hello", 0, 3, 3) })
    }

    @Test
    fun `extracted text with all of the selection makes up for a short read`() {
        assertEquals("hello", all(selection("ell", 0, 5) { Extracted("hello there", 0, 0, 5) }))
        assertEquals("hello", all(selection("ell", 0, 5, cut = true) { Extracted("hello there", 0, 5, 0) }))
        // It says how much is selected without holding all of it.
        assertEquals(Selection.Part, selection("ell", 0, 5) { Extracted("hel", 0, 0, 5) })
    }

    @Test
    fun `a read shorter than an out of date report is kept`() {
        assertEquals("hello", all(selection("hello", 0, 11) { Extracted("hello there", 0, 0, 5) }))
        assertEquals("hello", all(selection("hello", 0, 11, cut = true) { Extracted("hello there", 0, 0, 5) }))
    }

    @Test
    fun `a window of a longer selection, short at both ends, is never all of it`() {
        // 40,000 characters are selected. The editor hands over the 10,000 around
        // the caret, and its extracted text is the same window.
        val window = "x".repeat(10_000)
        val extracted = { Extracted(window, 15_000, 0, 10_000) }
        assertEquals(Selection.Part, selection(window, 0, 40_000, extracted = extracted))
        assertEquals(Selection.Part, selection(window, 0, 40_000, cut = true, extracted = extracted))
        assertEquals(Selection.Part, selection(null, 0, 40_000, extracted = extracted))
        // The same from an editor that does not say where the window starts.
        assertEquals(Selection.Part, selection(window, 0, 40_000) { Extracted(window, 0, 0, 10_000) })
    }

    @Test
    fun `a selection that can't be read says so, and no selection says nothing`() {
        assertEquals(Selection.Unreadable, selection(null, 0, 5))
        assertEquals(Selection.Unreadable, selection("", field = Field(text = null, hasText = true)))
        assertEquals(Selection.None, selection(null))
        assertEquals(Selection.None, selection("", 5, 5, field = Field(text = null, hasText = false)))
        assertEquals("hello", all(selection(null, 0, 5) { Extracted("hello there", 0, 0, 5) }))
    }

    @Test
    fun `the whole field stands in for a selection not reported back yet`() {
        val field = Field(text = "hello there", hasText = true)
        assertEquals("hello there", all(selection(null, 0, 11, cut = true, field = field, extracted = unread)))
        // Once the editor does read it out, that is what is copied.
        assertEquals("hello world", all(selection("hello world", 0, 11, cut = true, field = field, extracted = unread)))
    }

    @Test
    fun `less than is known to be in the field is never all of it`() {
        val field = Field(text = null, hasText = true, atLeast = 100, byApp = true)
        val short = "x".repeat(99)
        assertEquals(Selection.Part, selection(short, field = field, extracted = unread))
        assertEquals(Selection.Part, selection(null, field = field) { Extracted(short, 0, 0, 99) })
        val enough = "x".repeat(100)
        assertEquals(enough, all(selection(enough, field = field, extracted = unread)))
        assertEquals(enough, all(selection(enough, cut = true, field = field) { Extracted(enough, 0, 0, 100) }))
    }
}
