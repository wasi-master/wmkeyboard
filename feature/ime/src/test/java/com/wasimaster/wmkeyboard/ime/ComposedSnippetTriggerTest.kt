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
 * Snippet triggers on boards that build their letters out of the keys (#1615).
 *
 * The buffer there holds the keys and the field holds the word, and a trigger
 * is the word. Every such board skipped the lookup, so a Korean trigger never
 * expanded on Space; it only did once the layout had changed under the buffer.
 */
@RunWith(RobolectricTestRunner::class)
class ComposedSnippetTriggerTest {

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
        for (key in keys) {
            if (key == ' ') onKey(Key(label = "space", action = KeyAction.Space)) else onKey(Key(label = key.toString()))
        }
    }

    private fun snippet(trigger: String, text: String, immediate: Boolean = false) =
        Snippet(id = 0, label = trigger, text = text, trigger = trigger, immediate = immediate)

    @Test
    fun `a jamo trigger expands on space`() {
        val (service, editor) = keyboard(HangulComposer, snippet("ㅎㅅ", "하세요"))
        service.type("ㅎㅅ ")
        assertEquals("하세요 ", editor.text.toString())
    }

    @Test
    fun `a trigger of whole syllables is read as the field shows it`() {
        val (service, editor) = keyboard(HangulComposer, snippet("안녕", "안녕하세요"))
        service.type("ㅇㅏㄴㄴㅕㅇ ")
        assertEquals("안녕하세요 ", editor.text.toString())
    }

    @Test
    fun `an immediate jamo trigger fires on its last letter`() {
        val (service, editor) = keyboard(HangulComposer, snippet("ㅎㅅ", "하세요", immediate = true))
        service.type("ㅎㅅ")
        assertEquals("하세요", editor.text.toString())
    }

    @Test
    fun `a telex trigger is the word and not its keys`() {
        val (service, editor) = keyboard(
            VietnameseTelexComposer, snippet("tối", "tối nay"), snippet("toois", "wrong"),
        )
        service.type("toois ")
        assertEquals("tối nay ", editor.text.toString())
    }
}
