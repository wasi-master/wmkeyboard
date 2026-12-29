package com.wasimaster.wmkeyboard.ime.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** An emoji in the panel's grid is drawn whole: at its own size where it fits, smaller where it does not. */
class EmojiCellScaleTest {

    @Test
    fun `an emoji that fits is left at its own size`() {
        assertEquals(1f, emojiCellScale(35, 33, 47, 45), 0f)
        assertEquals(1f, emojiCellScale(35, 33, 35, 33), 0f)
    }

    @Test
    fun `it shrinks to the tighter side of its cell`() {
        // Eleven columns on a phone, then a row lower than the emoji is tall.
        assertEquals(34 / 44f, emojiCellScale(44, 41, 34, 53), 0f)
        assertEquals(36 / 41f, emojiCellScale(44, 41, 56, 36), 0f)
        for (width in 20..60) {
            for (height in 20..60) {
                val scale = emojiCellScale(44, 41, width, height)
                assertTrue("$width by $height", 44 * scale <= width + 0.01f && 41 * scale <= height + 0.01f)
            }
        }
    }

    @Test
    fun `nothing to draw needs no scaling`() {
        assertEquals(1f, emojiCellScale(0, 0, 0, 0), 0f)
    }
}
