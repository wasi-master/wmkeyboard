package com.wasimaster.wmkeyboard.ime

import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.settings.AutoTextSettings
import com.wasimaster.wmkeyboard.core.settings.HapticSettings
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * A caps lock lasts for the message it was put up for (#1819): sending takes
 * it down, whoever sends, and nothing else the field reports does. With Keep
 * Caps Lock after sending on it stays (#1687).
 */
@RunWith(RobolectricTestRunner::class)
class CapsLockAfterSendTest {

    private class ChatKeyboard(private val editor: InputConnection) : WMKeyboardService() {
        init { attachBaseContext(RuntimeEnvironment.getApplication()) }
        private val info = EditorInfo().apply {
            inputType = InputType.TYPE_CLASS_TEXT
            imeOptions = EditorInfo.IME_ACTION_SEND
        }
        override fun getCurrentInputConnection(): InputConnection = editor
        override fun getCurrentInputEditorInfo(): EditorInfo = info
    }

    private fun locked(editor: RecordingEditor, keep: Boolean = false): WMKeyboardService {
        val service = ChatKeyboard(editor)
        plantPersonalStores(service)
        seedState(
            service,
            glideReadyState(
                settings = KeyboardSettings(
                    learnFromTyping = false,
                    haptics = HapticSettings(enabled = false),
                    autoText = AutoTextSettings(capitalize = false, capsLockAfterSend = keep),
                ),
                shiftState = ShiftState.CAPS_LOCK,
            ).copy(shiftPressedByUser = true),
        )
        return service
    }

    private fun WMKeyboardService.shift() = uiState.value.shiftState

    @Test
    fun `sending with Enter takes the lock down`() {
        val editor = RecordingEditor(initial = "HELLO")
        val service = locked(editor)
        service.onKey(Key("\n", action = KeyAction.Enter))
        assertEquals("fixture: nothing was sent", listOf(EditorInfo.IME_ACTION_SEND), editor.editorActions)
        assertEquals(ShiftState.OFF, service.shift())
    }

    @Test
    fun `the app emptying its box takes the lock down`() {
        val editor = RecordingEditor(initial = "HELLO")
        val service = locked(editor)
        service.onUpdateSelection(4, 4, 5, 5, -1, -1)
        assertEquals("the lock left in the middle of the message", ShiftState.CAPS_LOCK, service.shift())
        editor.text.setLength(0)
        service.onUpdateSelection(5, 5, 0, 0, -1, -1)
        assertEquals(ShiftState.OFF, service.shift())
    }

    @Test
    fun `going to the top of the message keeps the lock`() {
        val service = locked(RecordingEditor(initial = "", after = "HELLO"))
        service.onUpdateSelection(4, 4, 5, 5, -1, -1)
        service.onUpdateSelection(5, 5, 0, 0, -1, -1)
        assertEquals(ShiftState.CAPS_LOCK, service.shift())
    }

    @Test
    fun `deleting the last letter by hand keeps the lock`() {
        val editor = RecordingEditor(initial = "H")
        val service = locked(editor)
        service.onUpdateSelection(0, 0, 1, 1, -1, -1)
        service.onKey(Key("", action = KeyAction.Delete))
        editor.text.setLength(0)
        service.onUpdateSelection(1, 1, 0, 0, -1, -1)
        assertEquals(ShiftState.CAPS_LOCK, service.shift())
    }

    @Test
    fun `the setting keeps the lock through both`() {
        val editor = RecordingEditor(initial = "HELLO")
        val service = locked(editor, keep = true)
        service.onUpdateSelection(4, 4, 5, 5, -1, -1)
        service.onKey(Key("\n", action = KeyAction.Enter))
        editor.text.setLength(0)
        service.onUpdateSelection(5, 5, 0, 0, -1, -1)
        assertEquals(ShiftState.CAPS_LOCK, service.shift())
    }
}
