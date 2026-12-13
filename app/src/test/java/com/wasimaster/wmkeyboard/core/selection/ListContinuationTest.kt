package com.wasimaster.wmkeyboard.core.selection

import com.wasimaster.wmkeyboard.core.selection.ListContinuation.Step
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ListContinuationTest {

    @Test
    fun `bullets carry on as they are`() {
        assertEquals(Step.Continue("- "), ListContinuation.onEnter("- milk", ""))
        assertEquals(Step.Continue("* "), ListContinuation.onEnter("* milk", ""))
        assertEquals(Step.Continue("+ "), ListContinuation.onEnter("+ milk", ""))
        assertEquals(Step.Continue("• "), ListContinuation.onEnter("• milk", ""))
    }

    @Test
    fun `numbers count on with their own delimiter`() {
        assertEquals(Step.Continue("2. "), ListContinuation.onEnter("1. milk", ""))
        assertEquals(Step.Continue("10) "), ListContinuation.onEnter("9) milk", ""))
    }

    @Test
    fun `a number counts on in its own digits`() {
        assertEquals(Step.Continue("২. "), ListContinuation.onEnter("১. দুধ", ""))
        assertEquals(Step.Continue("১০) "), ListContinuation.onEnter("৯) দুধ", ""))
        assertEquals(Step.Continue("২। "), ListContinuation.onEnter("১। দুধ", ""))
        assertEquals(Step.Continue("۲. "), ListContinuation.onEnter("۱. شیر", ""))
        assertEquals(Step.Continue("१००. "), ListContinuation.onEnter("९९. दूध", ""))
        // Outside the BMP, two chars a digit.
        assertEquals("\uD806\uDCE1\uD806\uDCE0", ListContinuation.nextNumber("\uD806\uDCE9"))
        assertEquals(Step.End(3), ListContinuation.onEnter("৩. ", ""))
        assertEquals("", ListContinuation.markerAfterApp("২. ", "২. ", "১. দুধ"))
    }

    @Test
    fun `indentation and the gap are kept`() {
        assertEquals(Step.Continue("  - "), ListContinuation.onEnter("  - milk", ""))
        assertEquals(Step.Continue("3.  "), ListContinuation.onEnter("2.  milk", ""))
    }

    @Test
    fun `a task carries on as an empty box`() {
        assertEquals(Step.Continue("- [ ] "), ListContinuation.onEnter("- [x] milk", ""))
        assertEquals(Step.Continue("☐ "), ListContinuation.onEnter("☑ milk", ""))
    }

    @Test
    fun `an empty item ends the list`() {
        assertEquals(Step.End(2), ListContinuation.onEnter("- ", ""))
        assertEquals(Step.End(5), ListContinuation.onEnter("  3. ", ""))
        assertEquals(Step.End(6), ListContinuation.onEnter("- [ ] ", ""))
    }

    @Test
    fun `an item split mid-line carries on`() {
        assertEquals(Step.Continue("2. "), ListContinuation.onEnter("1. mi", "lk"))
        assertEquals(Step.Continue("- "), ListContinuation.onEnter("- ", "milk"))
    }

    @Test
    fun `plain lines are left alone`() {
        assertNull(ListContinuation.onEnter("hello", ""))
        assertNull(ListContinuation.onEnter("", ""))
        assertNull(ListContinuation.onEnter("-milk", ""))
        assertNull(ListContinuation.onEnter("**bold**", ""))
        assertNull(ListContinuation.onEnter("2024. was long", ""))
        assertNull(ListContinuation.onEnter("1.5 litres", ""))
    }

    @Test
    fun `a caret inside the marker is a plain break`() {
        assertNull(ListContinuation.onEnter("-", " milk"))
        assertNull(ListContinuation.onEnter("1.", " milk"))
    }

    @Test
    fun `an app that carried the list on itself gets no second marker`() {
        assertEquals("", ListContinuation.markerAfterApp("- ", "- ", "- foo"))
        assertEquals("", ListContinuation.markerAfterApp("2. ", "2. ", "1. foo"))
        assertEquals("", ListContinuation.markerAfterApp("  - ", "  • ", "  - foo"))
    }

    @Test
    fun `an empty new line gets the whole marker`() {
        assertEquals("- ", ListContinuation.markerAfterApp("- ", "", "- foo"))
        assertEquals("  2. ", ListContinuation.markerAfterApp("  2. ", "", "  1. foo"))
    }

    @Test
    fun `an editor that only indents keeps its indent`() {
        assertEquals("- ", ListContinuation.markerAfterApp("  - ", "  ", "  - foo"))
        assertEquals("- ", ListContinuation.markerAfterApp("  - ", "\t", "  - foo"))
    }

    @Test
    fun `a field that has not caught up still gets the marker`() {
        assertEquals("- ", ListContinuation.markerAfterApp("- ", "- foo", "- foo"))
        assertEquals("- ", ListContinuation.markerAfterApp("- ", "something", "- foo"))
    }
}
