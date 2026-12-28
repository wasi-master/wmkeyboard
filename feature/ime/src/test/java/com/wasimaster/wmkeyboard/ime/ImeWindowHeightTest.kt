package com.wasimaster.wmkeyboard.ime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Whether the window spans the screen, over every combination of what decides it. */
class ImeWindowHeightTest {

    private val both = listOf(false, true)

    private fun eachCase(check: (blurring: Boolean, shadeUp: Boolean, pointerPanel: Boolean) -> Unit) {
        for (blurring in both) for (shadeUp in both) for (pointerPanel in both) check(blurring, shadeUp, pointerPanel)
    }

    @Test
    fun `without low memory mode the height is what it was before the mode`() {
        for (fullHeight in both) {
            for (blurring in both) for (shadeUp in both) {
                // The rule as it stood: a glass blur shortens it unless the
                // shade is up, and so does the user's own switch.
                val before = if (blurring && !shadeUp) false else fullHeight
                assertEquals(
                    "full $fullHeight, blurring $blurring, shade $shadeUp",
                    before,
                    imeWindowSpansScreen(fullHeight, shortForMemory = false, blurring, shadeUp, pointerPanel = false),
                )
            }
        }
    }

    @Test
    fun `a window the user keeps short never grows`() {
        eachCase { blurring, shadeUp, pointerPanel ->
            assertFalse(imeWindowSpansScreen(false, shortForMemory = false, blurring, shadeUp, pointerPanel))
        }
    }

    @Test
    fun `a window kept short for memory grows only for what draws above the board`() {
        eachCase { blurring, shadeUp, pointerPanel ->
            assertEquals(
                "blurring $blurring, shade $shadeUp, pointer $pointerPanel",
                shadeUp || (pointerPanel && !blurring),
                imeWindowSpansScreen(false, shortForMemory = true, blurring, shadeUp, pointerPanel),
            )
        }
    }

    @Test
    fun `a nudged inset always differs, and moves up where it can`() {
        assertEquals(389, nudgedInsetTop(390, 1))
        assertEquals(0, nudgedInsetTop(1, 1))
        assertEquals("a board at the window's top", 1, nudgedInsetTop(0, 1))
        for (top in 0..3) assertEquals("by nothing", top, nudgedInsetTop(top, 0))
    }

    @Test
    fun `a glass theme does not get a tall window for the pointer`() {
        for (shortForMemory in both) {
            assertFalse(imeWindowSpansScreen(true, shortForMemory, blurring = true, shadeUp = false, pointerPanel = true))
            assertTrue(imeWindowSpansScreen(true, shortForMemory, blurring = false, shadeUp = false, pointerPanel = true))
        }
    }
}
