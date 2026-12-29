package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.input.composer.PinyinComposer
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.ToolbarBehavior
import com.wasimaster.wmkeyboard.core.settings.ToolbarPlacement
import com.wasimaster.wmkeyboard.ime.ui.captureStripHeight
import com.wasimaster.wmkeyboard.ime.ui.captureStripShown
import com.wasimaster.wmkeyboard.ime.ui.clipboardStacked
import com.wasimaster.wmkeyboard.ime.ui.clipboardStackedStrip
import com.wasimaster.wmkeyboard.ime.ui.stripHeight
import com.wasimaster.wmkeyboard.ime.ui.stripRowHidden
import com.wasimaster.wmkeyboard.ime.ui.stripRowUp
import com.wasimaster.wmkeyboard.ime.ui.topBarHeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Where Show or hide suggestions acts, what a press does there, and where it stops (#413). */
class StripForceTest {

    private val toolbarOff = KeyboardSettings(toolbarBehavior = ToolbarBehavior(enabled = false))
    private val stripGivenUp = KeyboardSettings(
        toolbarBehavior = ToolbarBehavior(placement = ToolbarPlacement.ALWAYS_ROW, showStrip = false),
    )

    private val search = KeyboardUiState(panel = PanelMode.CLIPBOARD, clipboardSearchActive = true)
    private val combine = KeyboardUiState(
        panel = PanelMode.CLIPBOARD,
        clipCombine = ClipCombineDraft(ids = listOf(1L, 2L), joiner = ", "),
    )

    private fun KeyboardUiState.press() = stripPress(rowUp = stripRowUp(this), lockHidden = false)

    private fun KeyboardUiState.forced(shown: Boolean, place: PanelMode? = stripPlace) =
        copy(stripOffers = stripOffers.copy(force = StripForce(shown, place)))

    @Test
    fun `nothing changes until it is pressed`() {
        val state = KeyboardUiState()
        assertNull(state.fieldStripForce)
        assertNull(state.boxStripForce)
        assertNull(state.stripForceHere)
        assertTrue(stripRowUp(state))
        assertFalse(stripRowHidden(state))
        assertEquals(topBarHeight(state.settings), stripHeight(state))
        assertFalse(stripRowUp(KeyboardUiState(settings = toolbarOff)))
        assertTrue(stripRowHidden(KeyboardUiState(settings = stripGivenUp)))
    }

    @Test
    fun `a bar on screen is hidden, and the next press goes back`() {
        val state = KeyboardUiState()
        assertEquals(StripPress.HIDE, state.press())
        val hidden = state.forced(shown = false)
        assertTrue(stripRowHidden(hidden))
        assertEquals(StripPress.BACK, hidden.press())
    }

    @Test
    fun `a bar the settings hide is shown`() {
        for (settings in listOf(toolbarOff, stripGivenUp)) {
            val state = KeyboardUiState(settings = settings)
            assertEquals(StripPress.SHOW, state.press())
            val shown = state.forced(shown = true)
            assertTrue(stripRowUp(shown))
            assertTrue(stripHeight(shown).value > 0f)
            assertEquals(StripPress.BACK, shown.press())
        }
    }

    @Test
    fun `the toolbar stays off under a bar that was shown`() {
        val shown = KeyboardUiState(settings = toolbarOff).forced(shown = true)
        assertEquals(0f, topBarHeight(shown.settings).value, 0f)
    }

    @Test
    fun `a field that asked for no suggestions shows them on request, and only on the bar`() {
        val quiet = KeyboardUiState(fieldKind = FieldKind.URI, fieldNoSuggestions = true)
        assertTrue(quiet.stripSilenced)
        assertEquals(StripPress.SHOW, quiet.press())
        val shown = quiet.forced(shown = true)
        assertFalse(shown.stripSilenced)
        assertTrue(shown.composesWords)
        // What types, learns or sends text on its own still reads this.
        assertTrue(shown.fieldNoSuggestions)
        assertFalse(shown.allowsTypingIntelligence)
    }

    @Test
    fun `a password, a number box and a terminal are never given a bar`() {
        val password = KeyboardUiState(settings = toolbarOff, secureField = true)
        val terminal = KeyboardUiState(settings = toolbarOff, nullField = true)
        val number = KeyboardUiState(settings = toolbarOff, fieldKind = FieldKind.NUMBER)
        for (state in listOf(password, terminal, number)) {
            assertEquals(StripPress.NO_WORDS, state.press())
            // Nor does one put up before the field turned into that stay.
            assertNull(state.forced(shown = true).fieldStripForce)
            assertFalse(stripRowUp(state.forced(shown = true)))
        }
        val quiet = KeyboardUiState(secureField = true, fieldNoSuggestions = true)
        assertTrue(quiet.forced(shown = true).stripSilenced)
    }

    @Test
    fun `with Suggestions off there is nothing to show`() {
        val off = KeyboardUiState(settings = toolbarOff.copy(suggestions = false))
        assertEquals(StripPress.OFF, off.press())
        assertNull(off.forced(shown = true).fieldStripForce)
    }

    @Test
    fun `hiding changes nothing about typing`() {
        val state = KeyboardUiState(fieldNoSuggestions = true)
        val hidden = state.forced(shown = false)
        assertEquals(state.stripSilenced, hidden.stripSilenced)
        assertEquals(state.composesWords, hidden.composesWords)
        assertEquals(state.correctsWords, hidden.correctsWords)
    }

    @Test
    fun `a hidden bar comes back under an open tool`() {
        val hidden = KeyboardUiState().forced(shown = false, place = null)
        assertEquals(false, hidden.fieldStripForce)
        val toolOpen = hidden.copy(panel = PanelMode.MOON_PHASE)
        assertNull(toolOpen.fieldStripForce)
        assertFalse(stripRowHidden(toolOpen))
        // The press there still ends it, and a new one can't start.
        assertEquals(StripPress.BACK, toolOpen.press())
        assertEquals(StripPress.ELSEWHERE, KeyboardUiState(panel = PanelMode.MOON_PHASE).press())
    }

    @Test
    fun `the clipboard stacked over the keys can have the bar under it`() {
        val stacked = KeyboardUiState(panel = PanelMode.CLIPBOARD, clipboardWithKeys = true)
        assertTrue(clipboardStacked(stacked))
        assertNull(stacked.panelFieldTarget())
        // The panel has the bar's row, so nothing is up there yet.
        assertFalse(stripRowUp(stacked))
        assertFalse(clipboardStackedStrip(stacked))
        assertEquals(0f, captureStripHeight(stacked).value, 0f)
        assertEquals(StripPress.SHOW, stacked.press())
        // It is about the app's field, which the keys under the panel type into.
        val shown = stacked.forced(shown = true)
        assertNull(shown.stripForceHere?.place)
        assertEquals(true, shown.fieldStripForce)
        assertTrue(clipboardStackedStrip(shown))
        assertTrue(stripRowUp(shown))
        // The panel gives up the strip's row, so the keyboard keeps its height.
        assertTrue(captureStripHeight(shown) >= stripHeight(shown))
        assertTrue(captureStripHeight(shown).value > 0f)
        assertEquals(StripPress.BACK, shown.press())
        // The clipboard's search brings its own strip instead.
        assertFalse(clipboardStackedStrip(shown.copy(clipboardSearchActive = true)))
        // Full, the panel still has the bar's place.
        assertEquals(StripPress.ELSEWHERE, KeyboardUiState(panel = PanelMode.CLIPBOARD).press())
        assertFalse(clipboardStackedStrip(shown.copy(clipboardWithKeys = false)))
    }

    @Test
    fun `the bar stays where its candidates are how the language is typed`() {
        val pinyin = KeyboardUiState(composer = PinyinComposer)
        assertEquals(StripPress.NEEDED, pinyin.press())
        assertNull(pinyin.forced(shown = false).fieldStripForce)
        assertNull(search.copy(composer = PinyinComposer).forced(shown = false).boxStripForce)
    }

    @Test
    fun `a locked screen that keeps the bar off keeps it off`() {
        val locked = KeyboardUiState()
        assertEquals(StripPress.ELSEWHERE, locked.stripPress(rowUp = true, lockHidden = true))
    }

    @Test
    fun `a tool's box has its own answer`() {
        assertEquals(PanelMode.CLIPBOARD, search.stripPlace)
        assertEquals(StripPress.HIDE, search.press())
        assertTrue(captureStripShown(search))
        val hidden = search.forced(shown = false)
        assertFalse(captureStripShown(hidden))
        assertEquals(StripPress.BACK, hidden.press())
        // Not the app's field behind it, and not another tool's box.
        assertNull(hidden.fieldStripForce)
        val closed = hidden.copy(panel = PanelMode.NONE, clipboardSearchActive = false)
        assertNull(closed.fieldStripForce)
        assertFalse(stripRowHidden(closed))
        val emoji = closed.copy(panel = PanelMode.EMOJI, emojiSearchActive = true)
        assertNull(emoji.boxStripForce)
        assertTrue(captureStripShown(emoji))
    }

    @Test
    fun `Combine's boxes get words on request`() {
        assertEquals(CaptureTarget.CLIP_JOINER, combine.captureTarget())
        assertFalse(captureStripShown(combine))
        assertFalse(combine.offersWords(CaptureTarget.CLIP_JOINER))
        assertEquals(StripPress.SHOW, combine.press())
        val shown = combine.forced(shown = true)
        assertTrue(captureStripShown(shown))
        assertTrue(shown.offersWords(CaptureTarget.CLIP_JOINER))
        // With Suggestions off it would be an empty row.
        val off = shown.copy(settings = shown.settings.copy(suggestions = false))
        assertFalse(captureStripShown(off))
    }

    @Test
    fun `a box without words has the app's row while the app has the keys`() {
        val handed = combine.copy(captureToApp = "CLIP_JOINER")
        assertTrue(handed.captureHandedToApp)
        assertTrue(captureStripShown(handed))
        assertEquals(StripPress.HIDE, handed.press())
        assertFalse(captureStripShown(handed.forced(shown = false)))
        // Nothing to put in it: Suggestions off, a password, a number field.
        assertFalse(captureStripShown(handed.copy(settings = handed.settings.copy(suggestions = false))))
        assertFalse(captureStripShown(handed.copy(secureField = true)))
        assertFalse(captureStripShown(handed.copy(fieldKind = FieldKind.NUMBER)))
    }

    @Test
    fun `passwords, links and numbers never get words`() {
        val never = listOf(
            CaptureTarget.SEND_PASSWORD, CaptureTarget.SEND_LINK, CaptureTarget.SEND_INSTANCE,
            CaptureTarget.WMPASS_TEXT, CaptureTarget.KDE_HOST, CaptureTarget.CALC,
            CaptureTarget.CALC_SHEET, CaptureTarget.CONVERTER, CaptureTarget.TYPING_TEST,
            CaptureTarget.BROWSER_PLAIN, CaptureTarget.BROWSER_PROMPT,
        )
        for (target in never) {
            assertFalse(target.name, target.wordsOnRequest)
            assertFalse(target.name, combine.forced(shown = true).offersWords(target))
        }
        // Asking is only for the boxes that have none already.
        assertTrue(CaptureTarget.entries.none { it.takesWords && it.wordsOnRequest })
    }
}
