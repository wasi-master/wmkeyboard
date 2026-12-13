package com.wasimaster.wmkeyboard.ime.browser

import com.wasimaster.wmkeyboard.ime.CaretText
import com.wasimaster.wmkeyboard.ime.browser.PageFieldStep.Backspace
import com.wasimaster.wmkeyboard.ime.browser.PageFieldStep.Delete
import com.wasimaster.wmkeyboard.ime.browser.PageFieldStep.Select
import com.wasimaster.wmkeyboard.ime.browser.PageFieldStep.Type
import org.junit.Assert.assertEquals
import org.junit.Test

/** An edit of the keyboard's copy of a page's field, as the steps the page is told (#1783). */
class PageFieldEditTest {

    /** "|" is the caret; "[" is the fixed end of a selection that the caret closes. */
    private fun field(marked: String): CaretText {
        val anchor = marked.indexOf('[')
        val plain = marked.replace("[", "")
        val caret = plain.indexOf('|')
        return CaretText(plain.replace("|", ""), caret, if (anchor < 0) caret else anchor)
    }

    private fun assertSteps(before: String, after: String, vararg steps: PageFieldStep) =
        assertEquals("$before to $after", steps.toList(), PageFieldEdit.steps(field(before), field(after)))

    @Test
    fun `a letter is typed at the caret`() {
        assertSteps("hell|", "hello|", Type("o"))
        assertSteps("aa|a", "aaa|a", Type("a"))
    }

    @Test
    fun `nothing changed is nothing to do`() {
        assertSteps("same|", "same|")
    }

    @Test
    fun `one character back is the Backspace key`() {
        assertSteps("hello|", "hell|", Backspace)
        assertSteps("a[bc|d", "a|d", Backspace)
    }

    @Test
    fun `a word or an emoji back is a deletion`() {
        assertSteps("one two|", "one |", Delete(3))
        assertSteps("a😀|", "a|", Delete(2))
    }

    @Test
    fun `a deletion after the caret moves there first`() {
        assertSteps("a|bc", "a|c", Select(2, 2), Delete(1))
    }

    @Test
    fun `a correction replaces only what differs`() {
        assertSteps("teh|", "the |", Select(1, 3), Type("he "))
    }

    @Test
    fun `typing over a selection needs no selecting`() {
        assertSteps("a[bc|d", "aX|d", Type("X"))
    }

    @Test
    fun `an emoji is replaced whole`() {
        assertSteps("😀|", "😁|", Select(0, 2), Type("😁"))
    }

    @Test
    fun `the caret and the selection are moved alone`() {
        assertSteps("word|", "wo|rd", Select(2, 2))
        assertSteps("word|", "w[ord|", Select(1, 4))
    }
}
