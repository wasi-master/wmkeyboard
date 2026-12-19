package com.wasimaster.wmkeyboard.core.stickers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Background removal by colour, on plain pixel arrays. */
class ColorKeyTest {

    private val white = 0xFFFFFFFF.toInt()
    private val black = 0xFF000000.toInt()
    private val red = 0xFFFF0000.toInt()

    /**
     * A 7 × 7 white picture with a black ring from 1 to 5, white inside the
     * ring: the white of an eye in its outline.
     */
    private fun ringPicture(): IntArray = IntArray(49) { index ->
        val x = index % 7
        val y = index / 7
        val onRing = (x in 1..5 && y in 1..5) && (x == 1 || x == 5 || y == 1 || y == 5)
        if (onRing) black else white
    }

    @Test
    fun `edges only keeps the background colour inside the subject`() {
        val alpha = ColorKey.alpha(ringPicture(), 7, 7, ColorKey.Spec(white, edgesOnly = true))
        assertEquals(0, alpha[0])
        assertEquals(255, alpha[1 * 7 + 1])
        // Inside the ring: white, but no path of white reaches the border.
        assertEquals(255, alpha[3 * 7 + 3])
    }

    @Test
    fun `everywhere removes the colour inside the subject too`() {
        val alpha = ColorKey.alpha(ringPicture(), 7, 7, ColorKey.Spec(white, edgesOnly = false))
        assertEquals(0, alpha[3 * 7 + 3])
        assertEquals(255, alpha[1 * 7 + 1])
    }

    @Test
    fun `the tolerance takes near colours and a soft band fades the rest`() {
        val nearWhite = 0xFFF0F0F0.toInt()
        val grey = 0xFFB4B4B4.toInt()
        val pixels = intArrayOf(nearWhite, grey, black)
        val alpha = ColorKey.alpha(pixels, 3, 1, ColorKey.Spec(white, tolerance = 0.1f, edgesOnly = false))
        assertEquals(0, alpha[0])
        assertEquals(255, alpha[2])
        // 75 of 255 per channel is about 0.29 of the way to black: past 0.1 and its 0.06 band.
        assertEquals(255, alpha[1])
        val faded = ColorKey.alpha(
            intArrayOf(0xFFE0E0E0.toInt()),
            1,
            1,
            ColorKey.Spec(white, tolerance = 0.05f, edgesOnly = false),
        )
        // 31 per channel is 0.12 away, past the 0.05 tolerance and its band: kept.
        assertEquals(255, faded[0])
        val partly = ColorKey.alpha(
            intArrayOf(0xFFE8E8E8.toInt()),
            1,
            1,
            ColorKey.Spec(white, tolerance = 0.05f, edgesOnly = false),
        )
        // 23 per channel is 0.09 away: in the band, so half kept or so.
        assertTrue(partly[0] in 1..254)
    }

    @Test
    fun `transparent pixels count as background and carry the spread`() {
        // Transparent border, red background inside it, black subject in the middle.
        val pixels = IntArray(25) { index ->
            val x = index % 5
            val y = index / 5
            when {
                x == 0 || y == 0 || x == 4 || y == 4 -> 0
                x == 2 && y == 2 -> black
                else -> red
            }
        }
        val alpha = ColorKey.alpha(pixels, 5, 5, ColorKey.Spec(red))
        assertEquals(0, alpha[1 * 5 + 1])
        assertEquals(255, alpha[2 * 5 + 2])
    }

    @Test
    fun `the output can be the input`() {
        val pixels = ringPicture()
        val alpha = ColorKey.alpha(pixels, 7, 7, ColorKey.Spec(white), out = pixels)
        assertEquals(255, alpha[3 * 7 + 3])
        assertEquals(0, alpha[0])
    }

    @Test
    fun `the edge colour is the border's most common colour`() {
        val pixels = ringPicture()
        pixels[0] = red
        assertEquals(white, ColorKey.edgeColor(pixels, 7, 7))
    }

    @Test
    fun `a border already cut out has no edge colour`() {
        val pixels = IntArray(16) { index -> if (index == 5 || index == 6 || index == 9 || index == 10) black else 0 }
        assertNull(ColorKey.edgeColor(pixels, 4, 4))
    }

    @Test
    fun `the wand takes only the patch it lands on`() {
        // Two white halves split by a black column: the same colour, not joined.
        val pixels = IntArray(15) { index -> if (index % 5 == 2) black else white }
        val alpha = ColorKey.floodAlpha(pixels, 5, 3, x = 0, y = 1)
        assertEquals(0, alpha[0])
        assertEquals(0, alpha[2 * 5 + 1])
        assertEquals(255, alpha[2])
        // The other half is the same white, and stays.
        assertEquals(255, alpha[1 * 5 + 4])
    }

    @Test
    fun `the wand takes the colour under the point, inside an outline too`() {
        val alpha = ColorKey.floodAlpha(ringPicture(), 7, 7, x = 3, y = 3)
        assertEquals(0, alpha[3 * 7 + 3])
        assertEquals(255, alpha[1 * 7 + 1])
        // The white outside the ring is not joined to the point.
        assertEquals(255, alpha[0])
    }

    @Test
    fun `the wand off the picture keeps everything`() {
        val alpha = ColorKey.floodAlpha(ringPicture(), 7, 7, x = 9, y = 3)
        assertTrue(alpha.all { it == 255 })
    }

    @Test
    fun `restore pixels are the opposite of the key`() {
        val pixels = ColorKey.asRestorePixels(intArrayOf(0, 255))
        assertEquals(0xFFFFFFFF.toInt(), pixels[0])
        assertEquals(0x00FFFFFF, pixels[1])
    }

    @Test
    fun `coverage counts the pixels kept at least half`() {
        assertEquals(0.5f, ColorKey.coverage(intArrayOf(0, 255, 128, 127)), 0.0001f)
    }
}
