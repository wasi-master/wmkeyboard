package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.settings.HapticSettings
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.core.tools.SmartSuggest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
}
