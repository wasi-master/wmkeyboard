package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.settings.HapticSettings
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A word picked off the strip of one of the keyboard's own boxes goes in the
 * way its chip reads under the shift (#679). The chips there are drawn with
 * [displayCaseForShift], and the pick used to put the word in without it.
 */
@RunWith(RobolectricTestRunner::class)
class CapturePickCaseTest {

    /** Translate's box after "hel" is typed, [shift] goes up and [pick] is picked. */
    private fun picked(shift: ShiftState, pick: String): GlideKeyboard {
        val settings = KeyboardSettings(learnFromTyping = false, haptics = HapticSettings(enabled = false))
        val state = glideReadyState(settings = settings).copy(panel = PanelMode.TRANSLATE, mediaSearchActive = true)
        val (service, _, _) = glideKeyboard(state)
        for (letter in "hel") service.onKey(Key(label = letter.toString()))
        seedState(service, service.uiState.value.copy(shiftState = shift, shiftPressedByUser = shift != ShiftState.OFF))
        service.onCaptureSuggestion(pick)
        return service
    }

    @Test
    fun `shift pressed after the letters capitalizes the pick, and is spent`() {
        val service = picked(ShiftState.ON, "hello")
        assertEquals("Hello ", service.uiState.value.mediaQuery)
        assertEquals(ShiftState.OFF, service.uiState.value.shiftState)
    }

    @Test
    fun `caps lock puts the pick in capitals, and stays`() {
        val service = picked(ShiftState.CAPS_LOCK, "hello")
        assertEquals("HELLO ", service.uiState.value.mediaQuery)
        assertEquals(ShiftState.CAPS_LOCK, service.uiState.value.shiftState)
    }

    @Test
    fun `with shift down, and for an address, the pick goes in as it is`() {
        assertEquals("hello ", picked(ShiftState.OFF, "hello").uiState.value.mediaQuery)
        assertEquals("Helsinki ", picked(ShiftState.OFF, "Helsinki").uiState.value.mediaQuery)
        assertEquals("hel@example.com ", picked(ShiftState.ON, "hel@example.com").uiState.value.mediaQuery)
    }
}
