package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.prediction.OctopusKind
import com.wasimaster.wmkeyboard.core.prediction.OctopusWord
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.RecentWordPlacement
import com.wasimaster.wmkeyboard.core.settings.RowSettings
import com.wasimaster.wmkeyboard.core.settings.SuggestionStripSettings
import com.wasimaster.wmkeyboard.core.settings.ToolbarBehavior
import com.wasimaster.wmkeyboard.ime.ui.clipWriteStripShown
import com.wasimaster.wmkeyboard.ime.ui.recentRowShown
import com.wasimaster.wmkeyboard.ime.ui.stripRowUp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Write a clip's box on a row of its own, and the strip it leaves to the clip's words (#1635). */
class ClipWriteRowTest {

    private fun writing(
        ownRow: Boolean = true,
        text: String? = "cap",
        toolbar: Boolean = true,
        suggestions: Boolean = true,
    ) = KeyboardUiState(
        settings = KeyboardSettings(
            suggestions = suggestions,
            rows = RowSettings(clipWriteOwnRow = ownRow),
            toolbarBehavior = ToolbarBehavior(enabled = toolbar),
        ),
        toolText = ToolTextEntries(clipWrite = text),
    )

    private fun KeyboardUiState.press() = stripPress(rowUp = stripRowUp(this), lockHidden = false)

    private fun KeyboardUiState.forced(shown: Boolean) =
        copy(stripOffers = stripOffers.copy(force = StripForce(shown, stripPlace)))

    @Test
    fun `off, the box takes the strip's place as it did`() {
        val off = writing(ownRow = false)
        assertFalse(KeyboardSettings().rows.clipWriteOwnRow)
        assertFalse(off.clipWriteInOwnRow)
        assertFalse(clipWriteStripShown(off))
        assertEquals(StripPress.ELSEWHERE, off.press())
    }

    @Test
    fun `on, the box has its row only while a clip is written`() {
        assertTrue(writing().clipWriteInOwnRow)
        assertTrue(writing(text = "").clipWriteInOwnRow)
        assertFalse(writing(text = null).clipWriteInOwnRow)
    }

    @Test
    fun `under an open tool the box is back in the strip's place`() {
        assertFalse(writing().copy(panel = PanelMode.EMOJI).clipWriteInOwnRow)
    }

    @Test
    fun `the strip and the keys belong to the clip`() {
        val state = writing()
        assertTrue(clipWriteStripShown(state))
        assertEquals(CaptureTarget.CLIP_WRITE, state.captureTarget())
        assertEquals("cap", state.captureBuffer())
        assertTrue(state.offersWords(CaptureTarget.CLIP_WRITE))
    }

    @Test
    fun `the app's own words are put away while the clip has its row`() {
        val words = mapOf('l'.code to listOf(OctopusWord('l'.code, "hello", 3, OctopusKind.COMPLETION, 0)))
        fun state(ownRow: Boolean, text: String?): KeyboardUiState {
            val base = writing(ownRow = ownRow, text = text)
            return base.copy(
                settings = base.settings.copy(
                    suggestionStrip = SuggestionStripSettings(recentWordBar = true),
                    rows = base.settings.rows.copy(recentWordPlacement = RecentWordPlacement.OWN_ROW),
                ),
                recentBar = listOf(RecentBarWord(0, "form", listOf("from"))),
                octopus = words,
            )
        }
        val on = state(ownRow = true, text = "cap")
        assertFalse(recentRowShown(on))
        assertTrue(on.octopusHere.isEmpty())
        // With the setting off, or once the clip is done, they are as they were.
        for (asBefore in listOf(state(ownRow = false, text = "cap"), state(ownRow = true, text = null))) {
            assertTrue(recentRowShown(asBefore))
            assertEquals(words, asBefore.octopusHere)
        }
    }

    @Test
    fun `a strip the settings keep off stays off until it is asked for`() {
        assertFalse(clipWriteStripShown(writing(suggestions = false)))
        val off = writing(toolbar = false)
        assertFalse(clipWriteStripShown(off))
        assertEquals(StripPress.SHOW, off.press())
        assertTrue(clipWriteStripShown(off.forced(shown = true)))
    }

    @Test
    fun `the strip can be hidden for more room, and only there`() {
        val state = writing()
        assertEquals(StripPress.HIDE, state.press())
        val hidden = state.forced(shown = false)
        assertFalse(clipWriteStripShown(hidden))
        assertEquals(StripPress.BACK, hidden.press())
        val done = hidden.copy(toolText = ToolTextEntries())
        assertEquals(null, done.fieldStripForce)
    }
}
