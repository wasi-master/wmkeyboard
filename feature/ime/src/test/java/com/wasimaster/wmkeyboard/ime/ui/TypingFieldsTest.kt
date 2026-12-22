package com.wasimaster.wmkeyboard.ime.ui

import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import com.wasimaster.wmkeyboard.ime.UndoChips
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What the whole keyboard recomposes for while a word starts and ends. Robolectric for the state's Android types. */
@RunWith(RobolectricTestRunner::class)
class TypingFieldsTest {

    private val idle = KeyboardUiState()

    @Test
    fun `a word starting or ending is nothing to the whole keyboard`() {
        assertEquals(idle, idle.copy(wordComposing = true).withoutTypingFields())
        assertEquals(idle, idle.copy(caretAtFieldStart = true).withoutTypingFields())
    }

    @Test
    fun `nor are the chips about the last word`() {
        assertEquals(idle, idle.copy(joinSuggestion = "into").withoutTypingFields())
        assertEquals(idle, idle.copy(revisionSuggestion = "they're").withoutTypingFields())
        assertEquals(idle, idle.copy(correctionOffer = "the").withoutTypingFields())
        assertEquals(idle, idle.copy(undoChips = UndoChips(correctionUndo = "teh")).withoutTypingFields())
    }

    @Test
    fun `the AI's undo stays, as its panel reads it`() {
        val state = idle.copy(undoChips = UndoChips(correctionUndo = "teh", aiRewrite = true))
        assertEquals(UndoChips(aiRewrite = true), state.withoutTypingFields().undoChips)
    }

    @Test
    fun `under the compact dictation bar a word being typed still counts`() {
        val dictating = idle.copy(voice = idle.voice.copy(strip = true), wordComposing = true)
        assertTrue(dictating.withoutTypingFields().wordComposing)
    }
}
