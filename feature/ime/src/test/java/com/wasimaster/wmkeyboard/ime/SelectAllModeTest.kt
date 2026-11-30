package com.wasimaster.wmkeyboard.ime

import android.text.InputType
import android.view.inputmethod.EditorInfo
import com.wasimaster.wmkeyboard.core.layout.ClipboardKeyAction
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.settings.TextEditAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * #40: Select all, from Ctrl+A, a held A or Cmd+A as from the panel's key,
 * selects and leaves select mode alone, and the panel's own mode does not
 * follow the user into another field.
 */
@RunWith(RobolectricTestRunner::class)
class SelectAllModeTest {

    /** Keeps the editor's menu actions, which is how Select all reaches a plain field. */
    private class MenuEditor : RecordingEditor(initial = "hello there") {
        val menu = mutableListOf<Int>()
        override fun performContextMenuAction(id: Int): Boolean {
            menu += id
            return true
        }
    }

    private fun keyboard(state: KeyboardUiState = glideReadyState()): Pair<GlideKeyboard, MenuEditor> {
        val editor = MenuEditor()
        return glideKeyboard(state = state, editor = editor).first to editor
    }

    /** A keyboard that can be shown for a field, as [onStartInputView] needs. */
    private fun shownKeyboard(state: KeyboardUiState): GlideKeyboard {
        val service = keyboard(state).first
        plantWindowStores(service)
        WMKeyboardService::class.java.getDeclaredField("settingsRepository")
            .apply { isAccessible = true }
            .set(service, SettingsRepository(RuntimeEnvironment.getApplication()))
        return service
    }

    /** A password field: the one kind whose start asks for nothing [GlideKeyboard] is without. */
    private fun field() = EditorInfo().also {
        it.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
    }

    @Test
    fun `the shortcut selects all and turns no mode on`() {
        val (service, editor) = keyboard()
        service.onClipboardKey(ClipboardKeyAction.SELECT_ALL)
        assertEquals(listOf(android.R.id.selectAll), editor.menu)
        assertFalse(service.uiState.value.selectingText)
    }

    @Test
    fun `the shortcut leaves a mode the user switched on as it is`() {
        val (panel, _) = keyboard()
        panel.onTextEdit(TextEditAction.SELECT, haptic = false)
        panel.onClipboardKey(ClipboardKeyAction.SELECT_ALL)
        assertTrue(panel.uiState.value.textEditSelecting)

        val (tool, _) = keyboard(glideReadyState().copy(selectionMode = true))
        tool.onClipboardKey(ClipboardKeyAction.SELECT_ALL)
        assertTrue(tool.uiState.value.selectionMode)
        assertFalse(tool.uiState.value.textEditSelecting)
    }

    @Test
    fun `a new field ends the panel's mode and the tool's`() {
        val service = shownKeyboard(glideReadyState().copy(textEditSelecting = true, selectionMode = true))
        service.onStartInputView(field(), false)
        assertFalse(service.uiState.value.textEditSelecting)
        assertFalse(service.uiState.value.selectingText)
    }

    @Test
    fun `the same field starting again keeps both`() {
        val service = shownKeyboard(glideReadyState().copy(textEditSelecting = true, selectionMode = true))
        service.onStartInputView(field(), true)
        assertTrue(service.uiState.value.textEditSelecting)
        assertTrue(service.uiState.value.selectionMode)
    }
}
