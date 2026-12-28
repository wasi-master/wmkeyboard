package com.wasimaster.wmkeyboard.core.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** [underLowMemory]: what low memory mode takes away, as a view. */
class LowMemorySettingsTest {

    /** Everything the mode takes away switched on by the user, whatever the defaults are. */
    private val full = KeyboardSettings(
        suggestionStrip = SuggestionStripSettings(neuralContext = true, largeNextWords = true),
        layoutBehavior = LayoutBehaviorSettings(fullHeightWindow = true),
        popup = KeyPopupSettings(windowBand = true),
    )
    private val low = full.copy(powerSaving = PowerSavingSettings(lowMemory = true))

    @Test
    fun `off, the very same settings come back`() {
        for (sdk in listOf(26, 30, 31, 36)) assertSame(full, full.underLowMemory(sdk))
        val saving = full.copy(powerSaving = PowerSavingSettings(manual = true, dropWarmModels = true))
        assertSame("power saving alone is not low memory mode", saving, saving.underLowMemory(36))
    }

    @Test
    fun `on, neither model is used`() {
        for (sdk in listOf(26, 30, 31, 36)) {
            val view = low.underLowMemory(sdk)
            assertFalse(view.suggestionStrip.neuralContext)
            assertFalse(view.suggestionStrip.largeNextWords)
        }
    }

    @Test
    fun `the window is only as tall as the keyboard from Android 12`() {
        assertTrue(low.underLowMemory(30).layoutBehavior.fullHeightWindow)
        assertFalse(low.underLowMemory(31).layoutBehavior.fullHeightWindow)
        val short = low.copy(layoutBehavior = low.layoutBehavior.copy(fullHeightWindow = false))
        assertFalse("never switched on", short.underLowMemory(30).layoutBehavior.fullHeightWindow)
    }

    @Test
    fun `and holds no band above the board for the key bubbles there`() {
        assertTrue(low.underLowMemory(30).popup.windowBand)
        assertFalse(low.underLowMemory(31).popup.windowBand)
        val without = low.copy(popup = low.popup.copy(windowBand = false))
        assertFalse("never switched on", without.underLowMemory(30).popup.windowBand)
    }

    @Test
    fun `nothing else changes and the stored settings are untouched`() {
        val view = low.underLowMemory(36)
        assertEquals(
            low.copy(
                suggestionStrip = low.suggestionStrip.copy(neuralContext = false, largeNextWords = false),
                layoutBehavior = low.layoutBehavior.copy(fullHeightWindow = false),
                popup = low.popup.copy(windowBand = false),
            ),
            view,
        )
        assertTrue(low.suggestionStrip.neuralContext)
        assertTrue(low.suggestionStrip.largeNextWords)
        assertTrue(low.layoutBehavior.fullHeightWindow)
        assertTrue(low.popup.windowBand)
    }

    @Test
    fun `it combines with power saving in either order`() {
        for (sdk in listOf(30, 31)) {
            assertEquals(low.underLowMemory(sdk).underPowerSaving(), low.underPowerSaving().underLowMemory(sdk))
        }
    }
}
