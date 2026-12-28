package com.wasimaster.wmkeyboard.ime

import android.text.InputType
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SelectionSessionServiceTest {
    private fun checkMove(state: KeyboardUiState, shift: Boolean, transition: GlideKeyboard.() -> Unit) {
        val (service, editor) = glideKeyboard(state, RecordingEditor(initial = "hello"))
        service.transition()
        service.onCursorMove(-1)
        val left = editor.keyEvents.first { it.keyCode == KeyEvent.KEYCODE_DPAD_LEFT && it.action == KeyEvent.ACTION_DOWN }
        assertEquals(shift, left.isShiftPressed)
    }

    private fun field() = EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT }

    @Test
    fun aNewEditorWithoutAnInputViewStartsWithPlainCaretMovement() {
        for (state in listOf(
            glideReadyState().copy(textEditSelecting = true),
            glideReadyState().copy(selectionMode = true),
            glideReadyState().copy(selectionHold = true),
        )) {
            checkMove(state, shift = false) { onStartInput(field(), false) }
        }
    }

    @Test
    fun hidingTheViewEndsPanelSelection() {
        checkMove(glideReadyState().copy(textEditSelecting = true), shift = false) {
            plantWindowStores(this)
            onFinishInputView(false)
        }
    }

    @Test
    fun hidingTheViewPreservesAnExplicitToolbarToggle() {
        checkMove(glideReadyState().copy(selectionMode = true), shift = true) {
            plantWindowStores(this)
            onFinishInputView(false)
        }
    }

    @Test
    fun restartingTheSameEditorPreservesSelection() {
        checkMove(glideReadyState().copy(selectionMode = true), shift = true) { onStartInput(field(), true) }
    }
}
