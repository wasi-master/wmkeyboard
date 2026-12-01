package com.wasimaster.wmkeyboard.ime

import android.text.Editable
import android.text.Selection
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.BaseInputConnection
import com.wasimaster.wmkeyboard.core.settings.CursorWordSteps
import com.wasimaster.wmkeyboard.core.settings.HapticSettings
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.TextEditAction
import com.wasimaster.wmkeyboard.core.settings.TextEditingSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * #665: Shift and Word left selected a word, and Shift+Left after it took
 * characters off the right of the selection instead of growing it.
 */
@RunWith(RobolectricTestRunner::class)
class BackwardSelectionTest {

    /**
     * A field whose own Shift+arrow moves the second offset it holds.
     * [sorts] makes it put the two in order first, as Compose's value-based
     * fields and Chromium do. Otherwise it keeps them as given, as a TextView
     * does.
     */
    private class ArrowField(initial: String, private val sorts: Boolean) :
        BaseInputConnection(View(RuntimeEnvironment.getApplication()), true) {
        private val content: Editable = Editable.Factory.getInstance().newEditable(initial)
        override fun getEditable(): Editable = content

        val selection: Pair<Int, Int> get() = Selection.getSelectionStart(content) to Selection.getSelectionEnd(content)
        val keys = mutableListOf<Int>()

        override fun setSelection(start: Int, end: Int): Boolean =
            if (sorts) super.setSelection(minOf(start, end), maxOf(start, end)) else super.setSelection(start, end)

        override fun sendKeyEvent(event: KeyEvent?): Boolean {
            if (event?.action != KeyEvent.ACTION_DOWN || !event.isShiftPressed) return true
            val step = when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> -1
                KeyEvent.KEYCODE_DPAD_RIGHT -> 1
                else -> return true
            }
            keys += event.keyCode
            val (start, end) = selection
            return super.setSelection(start, end + step)
        }
    }

    private fun keyboardOn(field: ArrowField, caret: Int): GlideKeyboard {
        val service = GlideKeyboard(field)
        plantPersonalStores(service)
        seedState(
            service,
            glideReadyState(
                settings = KeyboardSettings(
                    learnFromTyping = false,
                    haptics = HapticSettings(enabled = false),
                    textEditing = TextEditingSettings(cursorWordSteps = CursorWordSteps.SPACES),
                ),
            ),
        )
        field.setSelection(caret, caret)
        report(service, field)
        return service
    }

    private fun report(service: GlideKeyboard, field: ArrowField) {
        val (start, end) = field.selection
        service.onUpdateSelection(start, end, start, end, -1, -1)
    }

    /** One press of [action] with Shift up, and the app's report after it. */
    private fun press(service: GlideKeyboard, field: ArrowField, action: TextEditAction) {
        service.onTextEdit(action, extendSelection = true, haptic = false)
        report(service, field)
    }

    @Test
    fun `left goes on growing a word selected to the left`() {
        val field = ArrowField("one two three", sorts = true)
        val service = keyboardOn(field, caret = 7)

        press(service, field, TextEditAction.WORD_LEFT)
        assertEquals("fixture: the word is not selected", 4 to 7, field.selection)

        press(service, field, TextEditAction.LEFT)
        assertEquals(3 to 7, field.selection)
        press(service, field, TextEditAction.LEFT)
        assertEquals(2 to 7, field.selection)
        press(service, field, TextEditAction.RIGHT)
        assertEquals(3 to 7, field.selection)
        assertEquals("an arrow key was sent as well", emptyList<Int>(), field.keys)
    }

    @Test
    fun `an app that keeps the direction still gets the arrow key`() {
        val field = ArrowField("one two three", sorts = false)
        val service = keyboardOn(field, caret = 7)

        press(service, field, TextEditAction.WORD_LEFT)
        assertEquals("fixture: the word is not selected backwards", 7 to 4, field.selection)
        press(service, field, TextEditAction.LEFT)

        assertEquals(7 to 3, field.selection)
        assertEquals(listOf(KeyEvent.KEYCODE_DPAD_LEFT), field.keys)
    }

    @Test
    fun `a word selected to the right still takes the arrow key`() {
        val field = ArrowField("one two three", sorts = true)
        val service = keyboardOn(field, caret = 4)

        press(service, field, TextEditAction.WORD_RIGHT)
        assertEquals("fixture: the word is not selected", 4 to 7, field.selection)
        press(service, field, TextEditAction.RIGHT)

        assertEquals(4 to 8, field.selection)
        assertEquals(listOf(KeyEvent.KEYCODE_DPAD_RIGHT), field.keys)
    }

    @Test
    fun `the swap makes the other end the one that moves, and back again`() {
        for (sorts in listOf(true, false)) {
            val field = ArrowField("one two three", sorts)
            val service = keyboardOn(field, caret = 4)
            press(service, field, TextEditAction.WORD_RIGHT)
            assertEquals("fixture: the word is not selected", 4 to 7, field.selection)

            press(service, field, TextEditAction.SWAP_SELECTION_END)
            press(service, field, TextEditAction.LEFT)
            assertEquals("sorts=$sorts", setOf(3, 7), field.selection.toList().toSet())

            press(service, field, TextEditAction.SWAP_SELECTION_END)
            press(service, field, TextEditAction.RIGHT)
            assertEquals("sorts=$sorts", setOf(3, 8), field.selection.toList().toSet())
        }
    }

    @Test
    fun `the swap leaves a caret alone`() {
        val field = ArrowField("one two three", sorts = true)
        val service = keyboardOn(field, caret = 4)
        press(service, field, TextEditAction.SWAP_SELECTION_END)
        assertEquals(4 to 4, field.selection)
    }

    @Test
    fun `a selection is noted only while it stands and the app took it`() {
        val backward = BackwardSelection()
        backward.set(anchor = 7, focus = 4)
        assertFalse("not reported yet", backward.stands(4, 7))
        backward.onReport(7, 7)
        backward.onReport(4, 7)
        assertTrue(backward.stands(4, 7))
        // The next step needs no report of its own.
        backward.set(anchor = 7, focus = 3)
        assertTrue(backward.stands(3, 7))
        // Another selection, and a caret somewhere else.
        assertFalse(backward.stands(3, 9))
        backward.onReport(2, 2)
        assertFalse(backward.stands(3, 7))

        backward.set(anchor = 7, focus = 4, standing = true)
        assertTrue(backward.stands(4, 7))
        // Past the fixed end it is an ordinary selection again.
        backward.set(anchor = 7, focus = 9)
        assertFalse(backward.stands(7, 9))
    }

    @Test
    fun `a step is one character as the user sees it`() {
        assertEquals(1, selectionStepChars("ab", back = true))
        assertEquals(1, selectionStepChars("ab", back = false))
        assertEquals(2, selectionStepChars("a😀", back = true))
        assertEquals(2, selectionStepChars("😀a", back = false))
        assertEquals(2, selectionStepChars("aé", back = true))
        assertEquals(0, selectionStepChars("", back = true))
        // Left is not always back beside Hebrew or Arabic.
        assertEquals(-1, selectionStepChars("של", back = true))
        assertEquals(-1, selectionStepChars("a م", back = true))
    }
}
