package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.input.composer.Composer
import com.wasimaster.wmkeyboard.core.input.composer.HangulComposer
import com.wasimaster.wmkeyboard.core.input.composer.VietnameseTelexComposer
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.snippets.Snippet
import com.wasimaster.wmkeyboard.core.snippets.SnippetStore
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * One backspace after a plain trigger's expansion puts back what was typed
 * (#1662), as it always has after an immediate, prefix or glided one.
 *
 * Typed through composers that keep their own buffer, the way
 * `ComposedSnippetTriggerTest` does, so the word is matched where an ordinary
 * text box matches it: in the buffer, at the space that ends it.
 */
@RunWith(RobolectricTestRunner::class)
class SnippetTriggerUndoTest {

    private val space = Key(label = "space", action = KeyAction.Space)
    private val backspace = Key(label = "", action = KeyAction.Delete)

    private fun keyboard(composer: Composer, vararg snippets: Snippet): Pair<GlideKeyboard, RecordingEditor> {
        val editor = RecordingEditor()
        val (service, _, _) = glideKeyboard(
            state = glideReadyState(
                settings = KeyboardSettings(learnFromTyping = false),
                fieldNoSuggestions = false,
            ).copy(composer = composer),
            editor = editor,
        )
        val field = WMKeyboardService::class.java.getDeclaredField("snippetStore")
        field.isAccessible = true
        val store = field.get(service) as SnippetStore
        snippets.forEach { store.add(it) }
        return service to editor
    }

    private fun GlideKeyboard.type(keys: String) {
        for (key in keys) onKey(if (key == ' ') space else Key(label = key.toString()))
    }

    private fun snippet(trigger: String, text: String) = Snippet(id = 0, label = trigger, text = text, trigger = trigger)

    @Test
    fun `the trigger comes back with its capital and its space`() {
        val (service, editor) = keyboard(VietnameseTelexComposer, snippet("np", "No problem!"))
        service.type("Np ")
        assertEquals("No problem! ", editor.text.toString())
        service.onKey(backspace)
        assertEquals("Np ", editor.text.toString())
        // The one press was the undo; the next deletes as usual.
        service.onKey(backspace)
        assertEquals("Np", editor.text.toString())
    }

    @Test
    fun `what comes back is the word the field showed and not its keys`() {
        val (service, editor) = keyboard(HangulComposer, snippet("안녕", "안녕하세요"))
        service.type("ㅇㅏㄴㄴㅕㅇ ")
        assertEquals("안녕하세요 ", editor.text.toString())
        service.onKey(backspace)
        assertEquals("안녕 ", editor.text.toString())
    }

    @Test
    fun `anything typed after the expansion keeps it`() {
        val (service, editor) = keyboard(HangulComposer, snippet("ㅎㅅ", "하세요"))
        service.type("ㅎㅅ ㅇ")
        service.onKey(backspace)
        assertEquals("하세요 ", editor.text.toString())
    }

    @Test
    fun `the same trigger typed again expands again`() {
        val (service, editor) = keyboard(HangulComposer, snippet("ㅎㅅ", "하세요"))
        service.type("ㅎㅅ ")
        service.onKey(backspace)
        assertEquals("ㅎㅅ ", editor.text.toString())
        service.type("ㅎㅅ ")
        assertEquals("ㅎㅅ 하세요 ", editor.text.toString())
    }
}
