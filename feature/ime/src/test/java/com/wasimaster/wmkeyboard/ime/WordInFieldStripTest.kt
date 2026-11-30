package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.prediction.SuggestionEngine
import com.wasimaster.wmkeyboard.core.prediction.Trie
import com.wasimaster.wmkeyboard.core.prediction.UserLexicon
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.transliteration.BengaliPhoneticIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration

/** The strip answers for the word at the caret, or highlighted, wherever the field has it (#413). */
@RunWith(RobolectricTestRunner::class)
class WordInFieldStripTest {

    /** A field whose highlighted text can be set. */
    private class SelectionEditor(
        before: String = "",
        after: String = "",
        private val selected: String? = null,
    ) : RecordingEditor(initial = before, after = after) {
        override fun getSelectedText(flags: Int): CharSequence? = selected
    }

    private fun keyboardOn(editor: RecordingEditor, kind: FieldKind = FieldKind.TEXT): GlideKeyboard {
        val service = GlideKeyboard(editor)
        plantPersonalStores(service)
        WMKeyboardService::class.java.getDeclaredField("suggestionEngine").also { it.isAccessible = true }.set(
            service,
            SuggestionEngine(
                Trie().apply { for (word in listOf("hello", "help", "example")) insert(word, 5000) },
                BengaliPhoneticIndex(emptyList()),
                UserLexicon(null),
            ),
        )
        seedState(
            service,
            glideReadyState(
                settings = KeyboardSettings(learnFromTyping = false),
                fieldKind = kind,
                fieldNoSuggestions = false,
            ),
        )
        // Past the window in which a caret move still counts as a drag.
        ShadowSystemClock.advanceBy(Duration.ofSeconds(2))
        return service
    }

    @Test
    fun `a word right after the field's start is not a list of openers`() {
        val service = keyboardOn(SelectionEditor(after = "hello there"))
        service.onUpdateSelection(5, 5, 0, 0, -1, -1)
        settle { "hello" in service.uiState.value.suggestions }
        assertTrue("hello" in service.uiState.value.suggestions)
        assertFalse(service.uiState.value.caretAtFieldStart)
    }

    @Test
    fun `a highlighted word is answered in a browser's bar`() {
        val service = keyboardOn(SelectionEditor(selected = "hello"), FieldKind.URI)
        service.onUpdateSelection(0, 0, 0, 5, -1, -1)
        settle { service.uiState.value.suggestions.isNotEmpty() }
        assertEquals("hello", service.uiState.value.suggestions.firstOrNull())
    }

    @Test
    fun `a highlighted piece of an address is not`() {
        val editor = SelectionEditor(before = "https://", after = ".com/page", selected = "example")
        val service = keyboardOn(editor, FieldKind.URI)
        service.onUpdateSelection(0, 0, 8, 15, -1, -1)
        assertTrue(service.uiState.value.suggestions.isEmpty())
        val caretWord = WMKeyboardService::class.java.getDeclaredField("caretWord").also { it.isAccessible = true }
        assertEquals(null, caretWord.get(service))
    }
}
