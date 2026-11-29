package com.wasimaster.wmkeyboard.ime

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Enter after a clipboard search result went into the app (#1178). */
class ClipSearchEnterTest {

    private val searching = KeyboardUiState(
        panel = PanelMode.CLIPBOARD,
        clipboardSearchActive = true,
        clipboardQuery = "address",
    )

    @Test fun `it is the search's until a result goes in, and the app's from then on`() {
        val enter = ClipSearchEnter()
        assertFalse(enter.goesToApp(searching))
        enter.inserted(searching)
        assertTrue(enter.goesToApp(searching))
        // As many times as it is pressed.
        assertTrue(enter.goesToApp(searching))
    }

    @Test fun `typing in the search, or opening it again, gives it back`() {
        val enter = ClipSearchEnter()
        enter.inserted(searching)
        assertFalse(enter.goesToApp(searching.copy(clipboardQuery = "addres")))
        enter.opened()
        assertFalse(enter.goesToApp(searching))
    }

    @Test fun `a clip put in with no search open says nothing about the next one`() {
        val enter = ClipSearchEnter()
        val browsing = KeyboardUiState(panel = PanelMode.CLIPBOARD)
        enter.inserted(browsing)
        assertFalse(enter.goesToApp(browsing))
        assertFalse(enter.goesToApp(searching.copy(clipboardQuery = "")))
    }

    @Test fun `a clip being edited keeps its own Enter`() {
        val enter = ClipSearchEnter()
        enter.inserted(searching)
        val editing = KeyboardUiState(panel = PanelMode.CLIPBOARD, clipEdit = ClipEdit(id = 1, original = "a"), clipboardQuery = "address")
        assertFalse(enter.goesToApp(editing))
    }
}
