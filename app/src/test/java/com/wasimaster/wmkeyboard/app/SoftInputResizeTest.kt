package com.wasimaster.wmkeyboard.app

import android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
import android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
import org.junit.Assert.assertEquals
import org.junit.Test

/** Which adjust mode keeps a composer above the keyboard on which Android (#1806). */
class SoftInputResizeTest {

    @Test
    fun `the settings window resizes until Android 15 makes it edge to edge`() {
        for (sdk in 26..34) {
            assertEquals("Android SDK $sdk", SOFT_INPUT_ADJUST_RESIZE, SoftInputResize.adjustFor(sdk, edgeToEdge = false))
        }
        assertEquals(SOFT_INPUT_ADJUST_NOTHING, SoftInputResize.adjustFor(35, edgeToEdge = false))
        assertEquals(SOFT_INPUT_ADJUST_NOTHING, SoftInputResize.adjustFor(36, edgeToEdge = false))
    }

    @Test
    fun `an edge to edge window is told the inset from Android 11`() {
        assertEquals(SOFT_INPUT_ADJUST_RESIZE, SoftInputResize.adjustFor(29, edgeToEdge = true))
        assertEquals(SOFT_INPUT_ADJUST_NOTHING, SoftInputResize.adjustFor(30, edgeToEdge = true))
        assertEquals(SOFT_INPUT_ADJUST_NOTHING, SoftInputResize.adjustFor(34, edgeToEdge = true))
    }
}
