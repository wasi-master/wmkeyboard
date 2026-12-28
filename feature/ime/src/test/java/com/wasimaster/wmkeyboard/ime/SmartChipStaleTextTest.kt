package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.settings.HapticSettings
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.core.tools.SmartSuggest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A chip whose text was put together from the word being typed and the text
 * read before it ([SmartTextAhead]) deletes only what it answered.
 */
@RunWith(RobolectricTestRunner::class)
class SmartChipStaleTextTest {

    /** A keyboard on [editor] with the chip for [text] up, which nothing read back. */
    private fun keyboard(
        editor: RecordingEditor,
        text: String,
        context: SmartSuggest.Context = SmartSuggest.Context(),
    ): WMKeyboardService {
        val service = GlideKeyboard(editor)
        plantPersonalStores(service)
        val hit = SmartSuggest.detect(text, context)
        assertNotNull(hit)
        val settings = KeyboardSettings(learnFromTyping = false, haptics = HapticSettings(enabled = false))
        seedState(service, glideReadyState(settings = settings).copy(smart = hit))
        WMKeyboardService::class.java.getDeclaredField("smartAssumed").apply { isAccessible = true }.set(service, text)
        return service
    }

    @Test
    fun `the answer goes in while the text is as it was`() {
        val editor = RecordingEditor(initial = "so 2+4")
        keyboard(editor, "so 2+4").onSmartSuggestionTapped()
        assertEquals("so 6", editor.text.toString())
    }

    @Test
    fun `nothing is deleted once the app has changed it`() {
        val editor = RecordingEditor(initial = "a name")
        val service = keyboard(editor, "so 2+4")
        service.onSmartSuggestionTapped()
        assertEquals("a name", editor.text.toString())
        assertEquals(emptyList<String>(), editor.commits)
    }

    @Test
    fun `opening the tool leaves text the chip did not answer`() {
        val editor = RecordingEditor(initial = "a name")
        keyboard(editor, "so 2+4").onSmartSuggestionOpen()
        assertEquals("a name", editor.text.toString())
    }

    @Test
    fun `a field that writes capitals of its own still gives up the word`() {
        val editor = RecordingEditor(initial = "open CALCULATOR")
        val context = SmartSuggest.Context(enabledTools = listOf(ToolbarTool.CALCULATOR))
        keyboard(editor, "open Calculator", context).onSmartSuggestionOpen()
        assertEquals("open ", editor.text.toString())
    }

    private val comma = "thanks, "
    private val cycle = listOf(", ", ". ", "? ")

    private fun field(name: String) =
        WMKeyboardService::class.java.getDeclaredField(name).also { it.isAccessible = true }

    private fun method(name: String) =
        WMKeyboardService::class.java.declaredMethods.single { it.name == name }.also { it.isAccessible = true }

    /** A keyboard whose space key has just turned `thanks ` into `thanks, `. */
    private fun afterComma(editor: RecordingEditor): WMKeyboardService {
        val service = GlideKeyboard(editor)
        plantPersonalStores(service)
        val settings = KeyboardSettings(learnFromTyping = false, haptics = HapticSettings(enabled = false))
        seedState(service, glideReadyState(settings = settings))
        field("spaceCycleStep").set(service, 0)
        field("spaceCycleTail").set(service, comma)
        field("expectedSelStart").set(service, comma.length)
        field("expectedSelEnd").set(service, comma.length)
        return service
    }

    private fun tapSpace(service: WMKeyboardService) =
        service.onKey(Key(label = " ", action = KeyAction.Space, spaceCycle = cycle))

    /** What the first letter of the next word would be looked up with, null for a read of the field. */
    private fun textForNextLetter(service: WMKeyboardService): String? {
        val ahead = field("smartAhead").get(service) as SmartTextAhead
        val word = field("composing").get(service) as StringBuilder
        return ahead.textFor(word, field("inputStarts").getInt(service), comma.length + 1, "s", 48)
    }

    @Test
    fun `a space key that changes its mark has the field read again`() {
        val editor = RecordingEditor(initial = comma)
        val service = afterComma(editor)
        method("keepSmartAhead").invoke(service, method("smartTextSource").invoke(service), comma)
        assertEquals("thanks, s", textForNextLetter(service))
        tapSpace(service)
        assertEquals("thanks. ", editor.text.toString())
        assertNull(textForNextLetter(service))
    }

    @Test
    fun `a mark that takes the keyboard's space has the field read again`() {
        val text = "regular "
        val editor = RecordingEditor(initial = text)
        val service = afterComma(editor)
        method("keepSmartAhead").invoke(service, method("smartTextSource").invoke(service), text)
        assertEquals("regular s", textForNextLetter(service))
        val took = method("takeBackAutoSpace").invoke(service, editor, ")", glideReadyState(), true)
        assertEquals(true, took)
        assertEquals("regular", editor.text.toString())
        assertNull(textForNextLetter(service))
    }

    @Test
    fun `a read under way when the mark changes is not kept`() {
        val editor = RecordingEditor(initial = comma)
        val service = afterComma(editor)
        val source = method("smartTextSource").invoke(service)
        tapSpace(service)
        assertEquals("thanks. ", editor.text.toString())
        method("keepSmartAhead").invoke(service, source, comma)
        assertNull(textForNextLetter(service))
    }
}
