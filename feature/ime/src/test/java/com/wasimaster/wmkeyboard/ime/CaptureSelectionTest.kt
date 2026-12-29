package com.wasimaster.wmkeyboard.ime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The keyboard's own fields hold a selection as well as a caret (#352): a long
 * press selects a word, handles stretch it, and every edit replaces it first,
 * the way a real field does.
 */
class CaptureSelectionTest {

    private val hello = CaretText("hello world", caret = 11, anchor = 6)

    @Test
    fun `a selection reads the same whichever end is the caret`() {
        val backwards = CaretText("hello world", caret = 6, anchor = 11)
        assertEquals(6, backwards.selectionStart)
        assertEquals(11, backwards.selectionEnd)
        assertEquals("world", backwards.selectedText)
        assertEquals("world", hello.selectedText)
    }

    @Test
    fun `typing replaces the selection`() {
        assertEquals(CaretText("hello there", 11), hello.typed("there"))
    }

    @Test
    fun `backspace and delete take the selection and nothing else`() {
        assertEquals(CaretText("hello ", 6), hello.deletedBackward())
        assertEquals(CaretText("hello ", 6), hello.deletedForward())
    }

    @Test
    fun `an arrow collapses the selection to the end it points at`() {
        assertEquals(CaretText("hello world", 6), hello.caretMoved(-1))
        assertEquals(CaretText("hello world", 11), hello.caretMoved(1))
    }

    @Test
    fun `shift and an arrow grow the selection from the anchor`() {
        val caret = CaretText("hello world", caret = 5)
        val grown = caret.caretMoved(-2, extend = true)
        assertEquals("lo", grown.selectedText)
        assertEquals(5, grown.anchorAt)
    }

    @Test
    fun `swapping its ends changes which one shift and an arrow move`() {
        val swapped = hello.withEndsSwapped()
        assertEquals("world", swapped.selectedText)
        assertEquals("o world", swapped.caretMoved(-2, extend = true).selectedText)
        assertEquals("orld", swapped.caretMoved(1, extend = true).selectedText)
        // A caret is both ends.
        assertEquals(CaretText("hello", 2), CaretText("hello", 2).withEndsSwapped())
    }

    @Test
    fun `a tap collapses the selection`() {
        assertFalse(hello.caretAt(2).hasSelection)
    }

    @Test
    fun `a strip pick and a glide replace the selection`() {
        assertEquals(CaretText("hello there ", 12), hello.replacedWordAtCaret("there", spaceAfter = true))
        assertEquals("hello there", hello.glided("there").text)
    }

    @Test
    fun `cut leaves the caret where the selection began`() {
        assertEquals(CaretText("hello ", 6), hello.withoutSelection())
    }

    @Test
    fun `select all takes the whole buffer`() {
        val all = CaretText("hello world", caret = 3).selectedAll()
        assertEquals("hello world", all.selectedText)
    }

    @Test
    fun `a long press selects the word under it`() {
        assertEquals(6 until 11, CaretText.wordSpanAt("hello world", 8))
        // Just past the last letter still means that word.
        assertEquals(0 until 5, CaretText.wordSpanAt("hello world", 5))
    }

    @Test
    fun `a long press between two spaces is on no word`() {
        assertEquals(null, CaretText.wordSpanAt("a  b", 2))
    }

    @Test
    fun `a word span keeps apostrophes inside and drops them at the edges`() {
        assertEquals(1..5, CaretText.wordSpanAt("'don't'", 3))
        assertNull(CaretText.wordSpanAt("", 0))
        assertNull(CaretText.wordSpanAt(" - ", 1))
    }

    @Test
    fun `the anchor is clamped like the caret`() {
        val stale = CaretText("hi", caret = 1, anchor = 40)
        assertEquals(2, stale.anchorAt)
        assertTrue(stale.hasSelection)
        assertEquals("i", stale.selectedText)
    }

    @Test
    fun `shift finds the word the caret is at the end of or inside`() {
        val word = { caret: Int, atEnd: Boolean, inside: Boolean ->
            CaretText("say hello now", caret).wordToRecase(atEnd, inside, ::isComposingWordChar)
        }
        assertEquals(4 until 9, word(9, true, false))
        assertEquals(4 until 9, word(6, false, true))
        assertNull("each switch covers its own place", word(9, false, true))
        assertNull(word(6, true, false))
        assertNull("a word that only starts at the caret", word(4, true, true))
        assertNull("a selection is re-cased as one", CaretText("hello", 5, 0).wordToRecase(true, true, ::isComposingWordChar))
    }

    @Test
    fun `shift finds the word before the space just typed`() {
        assertEquals(0 until 5, CaretText("wOrds ").wordBeforeSpace(::isComposingWordChar))
        assertNull(CaretText("words").wordBeforeSpace(::isComposingWordChar))
        assertNull(CaretText("done. ").wordBeforeSpace(::isComposingWordChar))
        assertNull(CaretText(" ").wordBeforeSpace(::isComposingWordChar))
    }

    @Test
    fun `a word re-cased where it stands keeps the caret`() {
        val next = CaretText("say hello now", 6).recasedAt(4 until 9) { it.uppercase() }
        assertEquals(CaretText("say HELLO now", 6), next)
        assertNull("nothing to change", CaretText("12", 2).recasedAt(0 until 2) { it.uppercase() })
        assertNull("a longer word would move the caret", CaretText("ß", 1).recasedAt(0 until 1) { "SS" })
    }

    @Test
    fun `a stored caret brings its anchor back only for the same text`() {
        val state = KeyboardUiState(
            dictionarySearchActive = true,
            dictionaryQuery = "hello world",
            captureCaret = CaptureCaret("DICTIONARY_SEARCH", at = 11, text = "hello world", anchor = 6),
        )
        assertEquals("world", state.captureCaretText()?.selectedText)
        assertEquals(6, state.captureAnchorIndex())
        val changed = state.copy(dictionaryQuery = "hello")
        assertFalse(changed.captureCaretText()!!.hasSelection)
    }
}
