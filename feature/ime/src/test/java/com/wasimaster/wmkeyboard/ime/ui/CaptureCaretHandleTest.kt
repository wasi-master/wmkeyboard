package com.wasimaster.wmkeyboard.ime.ui

import com.wasimaster.wmkeyboard.core.layout.Layouts
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import com.wasimaster.wmkeyboard.ime.LayoutSet
import com.wasimaster.wmkeyboard.ime.PanelMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What a tap on one of the keyboard's own boxes tells the service. */
class CaptureCaretHandleTest {

    private val taps = mutableListOf<Int>()
    private val capture = CaptureCallbacks(onCaretTap = { taps += it })

    private val searching = KeyboardUiState(
        layouts = LayoutSet(Layouts.QWERTY, Layouts.SYMBOLS, Layouts.SYMBOLS_SHIFTED),
        panel = PanelMode.EMOJI,
        emojiSearchActive = true,
    )

    @Test
    fun `a tap on an empty box brings back keys that were put down, once`() {
        captureCaretHandle(searching.copy(captureLowered = searching.panelFieldKey()), capture).tapEmpty()
        assertEquals(listOf(0), taps)
    }

    @Test
    fun `with the keys up it does nothing`() {
        captureCaretHandle(searching, capture).tapEmpty()
        assertEquals(emptyList<Int>(), taps)
    }

    @Test
    fun `nor for keys put down for another box`() {
        val handle = captureCaretHandle(searching.copy(captureLowered = "CLIPBOARD_SEARCH"), capture)
        assertFalse(handle.keysDown)
        handle.tapEmpty()
        assertEquals(emptyList<Int>(), taps)
    }

    @Test
    fun `nor in a field that says nothing of its keys`() {
        CaptureCaretHandle(0, { taps += it }).tapEmpty()
        assertEquals(emptyList<Int>(), taps)
    }

    @Test
    fun `the handle has the focus switch only on a box that can let go of the keys`() {
        assertNotNull(captureCaretHandle(searching, capture).onFocusSwitch)
        assertFalse(captureCaretHandle(searching, capture).toApp)
        assertTrue(captureCaretHandle(searching.copy(captureToApp = searching.panelFieldKey()), capture).toApp)
        assertNull(captureCaretHandle(searching.copy(emojiSearchActive = false), capture).onFocusSwitch)
    }
}
