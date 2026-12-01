package com.wasimaster.wmkeyboard.app

import com.wasimaster.wmkeyboard.core.settings.ToolbarBehavior
import com.wasimaster.wmkeyboard.core.settings.ToolbarPlacement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** When "Suggestion strip always visible" does something, and when its row is greyed out (#413). */
class StripAtRestReasonTest {

    @Test
    fun `it matters where the tools and the words share a row`() {
        assertNull(stripAtRestBlock(ToolbarBehavior()))
        assertNull(stripAtRestBlock(ToolbarBehavior(placement = ToolbarPlacement.STRIP)))
    }

    @Test
    fun `the strip already rests on the words everywhere else`() {
        for (placement in ToolbarPlacement.entries - ToolbarPlacement.STRIP) {
            assertEquals(
                placement.name,
                StripAtRestBlock.ALREADY_VISIBLE,
                stripAtRestBlock(ToolbarBehavior(placement = placement)),
            )
        }
    }

    @Test
    fun `it brings a folded strip back for the first words`() {
        assertNull(
            stripAtRestBlock(
                ToolbarBehavior(placement = ToolbarPlacement.ALWAYS_ROW, stripOnlyWithWords = true),
            ),
        )
        // The fold is read under Always alone.
        assertEquals(
            StripAtRestBlock.ALREADY_VISIBLE,
            stripAtRestBlock(
                ToolbarBehavior(placement = ToolbarPlacement.ON_DEMAND_ROW, stripOnlyWithWords = true),
            ),
        )
    }

    @Test
    fun `with no strip there is nothing to keep up`() {
        assertEquals(
            StripAtRestBlock.STRIP_OFF,
            stripAtRestBlock(
                ToolbarBehavior(
                    placement = ToolbarPlacement.ALWAYS_ROW,
                    showStrip = false,
                    stripOnlyWithWords = true,
                ),
            ),
        )
    }

    @Test
    fun `with the toolbar off the row is left as it was`() {
        for (placement in ToolbarPlacement.entries) {
            assertNull(stripAtRestBlock(ToolbarBehavior(enabled = false, placement = placement)))
        }
    }
}
