package com.wasimaster.wmkeyboard.ime

import android.text.Editable
import android.text.Selection
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.BaseInputConnection
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.prediction.SuggestionEngine
import com.wasimaster.wmkeyboard.core.prediction.Trie
import com.wasimaster.wmkeyboard.core.prediction.UserLexicon
import com.wasimaster.wmkeyboard.core.settings.HapticSettings
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.TextEditAction
import com.wasimaster.wmkeyboard.core.transliteration.BengaliPhoneticIndex
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.shadows.ShadowSystemClock

/**
 * #1418: a word kept its underline after the caret had left it, and the next
 * letter typed replaced the word.
 *
 * The text edits are AOSP's own, through `BaseInputConnection` over a real
 * `Editable`. [ComposeField] adds what Compose's value-based text fields do.
 */
@RunWith(RobolectricTestRunner::class)
class ComposingRegionLeftBehindTest {

    /**
     * A field that works out an arrow key from the value it last drew, so the
     * region of that value comes back with the caret's new place. A selection
     * made by touch takes the region away.
     */
    private class ComposeField(initial: String) :
        BaseInputConnection(View(RuntimeEnvironment.getApplication()), true) {
        private val content: Editable = Editable.Factory.getInstance().newEditable(initial)
            .also { Selection.setSelection(it, it.length) }
        override fun getEditable(): Editable = content

        private var drawnStart = -1
        private var drawnEnd = -1

        val text: String get() = content.toString()
        val selStart: Int get() = Selection.getSelectionStart(content)
        val selEnd: Int get() = Selection.getSelectionEnd(content)
        val regionStart: Int get() = BaseInputConnection.getComposingSpanStart(content)
        val regionEnd: Int get() = BaseInputConnection.getComposingSpanEnd(content)

        fun draw() {
            drawnStart = regionStart
            drawnEnd = regionEnd
        }

        fun tap(at: Int) = Selection.setSelection(content, at)

        fun doubleTap(start: Int, end: Int) {
            BaseInputConnection.removeComposingSpans(content)
            Selection.setSelection(content, start, end)
        }

        override fun sendKeyEvent(event: KeyEvent?): Boolean {
            if (event?.action != KeyEvent.ACTION_DOWN) return true
            when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> Selection.setSelection(content, selStart - 1)
                KeyEvent.KEYCODE_DPAD_RIGHT -> Selection.setSelection(content, selEnd + 1)
                else -> return true
            }
            if (drawnStart >= 0) setComposingRegion(drawnStart, drawnEnd)
            return true
        }
    }

    private fun keyboardOn(field: ComposeField): GlideKeyboard {
        val service = GlideKeyboard(field)
        plantPersonalStores(service)
        // The caret only takes a word up again with a word list to offer for it.
        WMKeyboardService::class.java.getDeclaredField("suggestionEngine")
            .apply { isAccessible = true }
            .set(
                service,
                SuggestionEngine(
                    Trie().apply { insert("create", 100) },
                    BengaliPhoneticIndex(emptyList()),
                    UserLexicon(null),
                ),
            )
        seedState(
            service,
            glideReadyState(
                settings = KeyboardSettings(learnFromTyping = false, haptics = HapticSettings(enabled = false)),
                fieldNoSuggestions = false,
            ),
        )
        // Past the caret-scrub window, which Robolectric's clock starts inside.
        ShadowSystemClock.advanceBy(Duration.ofSeconds(2))
        return service
    }

    /** The selection update the field sends, with the region it has now. */
    private fun report(service: GlideKeyboard, field: ComposeField, from: Int) =
        service.onUpdateSelection(from, from, field.selStart, field.selEnd, field.regionStart, field.regionEnd)

    private fun type(service: GlideKeyboard, word: String) {
        for (letter in word) service.onKey(Key(label = letter.toString()))
    }

    @Test
    fun `a letter typed after the arrow key leaves the word the caret was on alone`() {
        val field = ComposeField("Create Album")
        val service = keyboardOn(field)

        field.tap(6)
        report(service, field, from = 12)
        assertEquals("fixture: the tap did not take the word up", "Create", service.uiState.value.composingPreview)
        assertEquals("fixture: no region over the word", 0 to 6, field.regionStart to field.regionEnd)
        field.draw()

        service.onTextEdit(TextEditAction.RIGHT, haptic = false)
        assertEquals("fixture: the region did not come back", 0 to 6, field.regionStart to field.regionEnd)
        report(service, field, from = 6)
        assertEquals("the region was left behind the caret", -1, field.regionStart)

        type(service, "x")
        assertEquals("create xalbum", field.text.lowercase())
    }

    @Test
    fun `an arrow into the word just typed does not let the next letter replace it`() {
        val field = ComposeField("")
        val service = keyboardOn(field)

        type(service, "album")
        assertEquals("fixture: the word is not composed", 0 to 5, field.regionStart to field.regionEnd)
        field.draw()
        service.onTextEdit(TextEditAction.LEFT, haptic = false)
        assertEquals("fixture: the region did not come back", 0 to 5, field.regionStart to field.regionEnd)
        report(service, field, from = 5)

        type(service, "x")
        assertEquals("albuxm", field.text.lowercase())
    }

    @Test
    fun `a word being typed is not written over other text selected by touch`() {
        val field = ComposeField("Create ")
        val service = keyboardOn(field)

        type(service, "album")
        assertEquals("fixture: the word is not composed", 7 to 12, field.regionStart to field.regionEnd)
        field.doubleTap(0, 6)
        report(service, field, from = 12)
        assertEquals("", service.uiState.value.composingPreview)

        // Any tool that ends a word being typed: Copy and Cut do it the same way.
        service.onTextEdit(TextEditAction.RIGHT, haptic = false)
        assertEquals("create album", field.text.lowercase())
    }

    @Test
    fun `only a region without the caret at its end counts`() {
        // An ordinary letter's echo, however late it comes.
        assertFalse(composingRegionOffCaret(6, 6, 0, 6))
        // No region, and an empty one.
        assertFalse(composingRegionOffCaret(6, 6, -1, -1))
        assertFalse(composingRegionOffCaret(6, 6, 2, 2))
        // Past it, inside it, in front of it, and a range over it.
        assertTrue(composingRegionOffCaret(7, 7, 0, 6))
        assertTrue(composingRegionOffCaret(3, 3, 0, 6))
        assertTrue(composingRegionOffCaret(2, 2, 4, 6))
        assertTrue(composingRegionOffCaret(0, 6, 0, 6))
    }
}
