package com.wasimaster.wmkeyboard.ime

import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputConnectionWrapper
import com.wasimaster.wmkeyboard.core.settings.HapticSettings
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.SmartChipSettings
import com.wasimaster.wmkeyboard.core.snippets.SnippetStore
import com.wasimaster.wmkeyboard.core.tools.SmartSuggest
import com.wasimaster.wmkeyboard.core.tools.SumAnswers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A tap on one of a sum's two chips (#1651) types only while the text it was
 * read from is still in front of the caret.
 */
@RunWith(RobolectricTestRunner::class)
class SumChipTapTest {

    private fun field(name: String) =
        WMKeyboardService::class.java.getDeclaredField(name).apply { isAccessible = true }

    private fun keyboard(connection: InputConnection): WMKeyboardService {
        val service = GlideKeyboard(connection)
        plantPersonalStores(service)
        val settings = KeyboardSettings(
            learnFromTyping = false,
            haptics = HapticSettings(enabled = false),
            smartChips = SmartChipSettings(twoForSums = true),
        )
        seedState(service, glideReadyState(settings = settings))
        return service
    }

    /** Puts up the chips for [text]. */
    private fun raise(service: WMKeyboardService, text: String): SumAnswers {
        val hit = SmartSuggest.detect(text, SmartSuggest.Context(twoForSums = true))
        assertNotNull(hit?.sum)
        seedState(service, service.uiState.value.copy(smart = hit))
        return hit!!.sum!!
    }

    @Test
    fun `add types after the sum and touches nothing else`() {
        val editor = RecordingEditor(initial = "so 2+4", after = " apples")
        val service = keyboard(editor)
        service.onSumChipTapped(raise(service, "so 2+4"), true)
        assertEquals("so 2+4=6", editor.text.toString())
        assertEquals(" apples", editor.textAfter)
        assertEquals(listOf("=6"), editor.commits)
        assertNull(service.uiState.value.smart)
    }

    @Test
    fun `replace puts the answer in the sum's place`() {
        val editor = RecordingEditor(initial = "so 2+4", after = " apples")
        val service = keyboard(editor)
        service.onSumChipTapped(raise(service, "so 2+4"), false)
        assertEquals("so 6", editor.text.toString())
        assertEquals(" apples", editor.textAfter)
        assertNull(service.uiState.value.smart)
    }

    @Test
    fun `nothing is typed once the text has changed`() {
        for (add in listOf(true, false)) {
            for (now in listOf("2+45", "12+4", "somewhere else", "")) {
                val editor = RecordingEditor(initial = now)
                val service = keyboard(editor)
                service.onSumChipTapped(raise(service, "2+4"), add)
                assertEquals(now, editor.text.toString())
                assertEquals(emptyList<String>(), editor.commits)
                assertNull(service.uiState.value.smart)
            }
        }
    }

    @Test
    fun `nothing is typed over a selection`() {
        for (add in listOf(true, false)) {
            val editor = RecordingEditor(initial = "2+4")
            val service = keyboard(editor)
            val sum = raise(service, "2+4")
            field("expectedSelStart").set(service, 3)
            field("expectedSelEnd").set(service, 8)
            service.onSumChipTapped(sum, add)
            assertEquals("2+4", editor.text.toString())
            assertEquals(emptyList<String>(), editor.commits)
            assertNull(service.uiState.value.smart)
        }
    }

    @Test
    fun `nothing is typed in a field that cannot be read`() {
        for (add in listOf(true, false)) {
            val editor = RecordingEditor(initial = "2+4")
            val service = keyboard(
                object : InputConnectionWrapper(editor, false) {
                    override fun getTextBeforeCursor(n: Int, flags: Int): CharSequence? = null
                },
            )
            service.onSumChipTapped(raise(service, "2+4"), add)
            assertEquals("2+4", editor.text.toString())
            assertEquals(emptyList<String>(), editor.commits)
            assertNull(service.uiState.value.smart)
        }
    }

    @Test
    fun `add adds nothing in front of an equals sign, and replace still works`() {
        val editor = RecordingEditor(initial = "2+4", after = "=")
        val service = keyboard(editor)
        val sum = raise(service, "2+4")
        service.onSumChipTapped(sum, true)
        assertEquals(emptyList<String>(), editor.commits)
        assertEquals(sum, service.uiState.value.smart?.sum)
        service.onSumChipTapped(sum, false)
        assertEquals("6", editor.text.toString())
        assertEquals("=", editor.textAfter)
    }

    @Test
    fun `a chip that has been replaced since does nothing`() {
        val editor = RecordingEditor(initial = "2+4")
        val service = keyboard(editor)
        val old = raise(service, "2+4")
        val shown = raise(service, "3+4")
        service.onSumChipTapped(old, true)
        assertEquals(emptyList<String>(), editor.commits)
        assertEquals(shown, service.uiState.value.smart?.sum)
    }

    @Test
    fun `what is still being composed stays as it is, with no snippet`() {
        for ((add, typed) in listOf(true to "12*e=", false to "")) {
            val editor = RecordingEditor(initial = "12*e").apply { setComposingRegion(3, 4) }
            val service = keyboard(editor)
            field("snippetStore").set(service, SnippetStore(null).apply { add("E", "expanded", trigger = "e") })
            field("composing").set(service, StringBuilder("e"))
            val sum = raise(service, "12*e")
            service.onSumChipTapped(sum, add)
            assertEquals(typed + sum.answer, editor.text.toString())
            assertEquals("", (field("composing").get(service) as StringBuilder).toString())
        }
    }

    @Test
    fun `a sum in a number field keeps its one chip`() {
        assertNull(KeypadSum("120", "*3").hit(degrees = true, precision = 8, decimals = true).sum)
    }
}
