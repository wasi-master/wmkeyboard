package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.prediction.SuggestionEngine
import com.wasimaster.wmkeyboard.core.prediction.Trie
import com.wasimaster.wmkeyboard.core.prediction.UserLexicon
import com.wasimaster.wmkeyboard.core.settings.HapticSettings
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.transliteration.BengaliPhoneticIndex
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * #679: Shift locked after one tap, went down by itself, and changed the case
 * of a selection instead of unlocking.
 */
@RunWith(RobolectricTestRunner::class)
class ShiftPressTest {

    private val shift = Key("⇧", action = KeyAction.Shift)

    private fun keyboard(editor: RecordingEditor = RecordingEditor()): GlideKeyboard {
        val (service, _, _) = glideKeyboard(
            glideReadyState(
                settings = KeyboardSettings(learnFromTyping = false, haptics = HapticSettings(enabled = false)),
                fieldNoSuggestions = false,
            ),
            editor,
        )
        plant(
            service,
            "suggestionEngine",
            SuggestionEngine(
                Trie().apply { insert("a", 100) },
                BengaliPhoneticIndex(emptyList()),
                UserLexicon(null),
            ),
        )
        return service
    }

    private fun plant(service: GlideKeyboard, name: String, value: Any) =
        WMKeyboardService::class.java.getDeclaredField(name).apply { isAccessible = true }.set(service, value)

    @Test
    fun `two taps with nothing between them still lock`() {
        val service = keyboard()
        service.onKey(shift)
        service.onKey(shift)
        assertEquals(ShiftState.CAPS_LOCK, service.uiState.value.shiftState)
    }

    @Test
    fun `a letter between two quick taps means they are not a double tap`() {
        val service = keyboard()
        service.onKey(shift)
        service.onKey(Key("a"))
        assertEquals("fixture: the letter did not use the shift up", ShiftState.OFF, service.uiState.value.shiftState)
        service.onKey(shift)
        assertEquals(ShiftState.ON, service.uiState.value.shiftState)
    }

    @Test
    fun `the late echo of the letter before it leaves a pressed shift up`() {
        val service = keyboard()
        service.onKey(Key("a"))
        assertEquals("fixture: the letter is not composed", "a", service.uiState.value.composingPreview)
        service.onKey(shift)
        service.onUpdateSelection(0, 0, 1, 1, 0, 1)
        assertEquals(ShiftState.ON, service.uiState.value.shiftState)
    }

    @Test
    fun `a lock set by hand unlocks over a selection after an earlier re-case`() {
        val editor = object : RecordingEditor(initial = "WORD") {
            override fun getSelectedText(flags: Int): CharSequence = "WORD"
        }
        val service = keyboard(editor)
        // A re-case to capitals put the lock up and it has been used since.
        plant(service, "shiftFromRecase", ShiftState.CAPS_LOCK)
        // What a hold on Shift presses.
        service.onKey(shift.copy(action = KeyAction.CapsLock))
        assertEquals(ShiftState.CAPS_LOCK, service.uiState.value.shiftState)

        // Shift and an arrow key have selected the word since.
        plant(service, "expectedSelStart", 0)
        plant(service, "expectedSelEnd", 4)
        plant(service, "selectionAnchor", 0)
        service.onKey(shift)

        assertEquals("the selection was re-cased", emptyList<String>(), editor.commits)
        assertEquals(ShiftState.OFF, service.uiState.value.shiftState)
    }
}
