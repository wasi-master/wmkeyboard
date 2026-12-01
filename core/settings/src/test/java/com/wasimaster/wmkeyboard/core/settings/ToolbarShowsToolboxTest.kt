package com.wasimaster.wmkeyboard.core.settings

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** When the toolbar starts with its toolbox button (#970, #1670). */
class ToolbarShowsToolboxTest {

    private fun settings(bar: Boolean, gone: Boolean = false, strip: Boolean = false, buttons: Boolean = true) =
        KeyboardSettings(
            emojiToolbar = buttons,
            toolbarBehavior = ToolbarBehavior(barToolbox = bar, barToolboxGone = gone, stripToolbox = strip),
        )

    @Test
    fun `it is there to begin with`() {
        assertTrue(KeyboardSettings().toolbarShowsToolbox(toolOpen = false))
        assertTrue(KeyboardSettings().toolbarShowsToolbox(toolOpen = true))
    }

    @Test
    fun `with one on the strip, only an open tool brings it back`() {
        val off = settings(bar = false, strip = true)
        assertFalse(off.toolbarShowsToolbox(toolOpen = false))
        assertTrue(off.toolbarShowsToolbox(toolOpen = true))
    }

    @Test
    fun `turned off as the only one, it stays gone with a tool open`() {
        val gone = settings(bar = false, gone = true)
        assertFalse(gone.toolbarShowsToolbox(toolOpen = false))
        assertFalse(gone.toolbarShowsToolbox(toolOpen = true))
    }

    /** Off from before #1670, or turned off while the strip still had one. */
    @Test
    fun `losing the one on the strip brings it back`() {
        assertTrue(settings(bar = false).toolbarShowsToolbox(toolOpen = false))
        assertTrue(settings(bar = false, strip = true, buttons = false).toolbarShowsToolbox(toolOpen = false))
    }
}
