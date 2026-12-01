package com.wasimaster.wmkeyboard.core.stickers

import com.wasimaster.wmkeyboard.core.media.gallery.edit.CropAspect
import com.wasimaster.wmkeyboard.core.media.gallery.edit.CropHandle
import com.wasimaster.wmkeyboard.core.media.gallery.edit.CropRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The sticker editor's crop frame while it is held to a shape (#1657). */
class StickerCropTest {

    private fun frame(left: Int, top: Int, width: Int, height: Int, w: Int, h: Int) = CropRect(
        left.toFloat() / w,
        top.toFloat() / h,
        (left + width).toFloat() / w,
        (top + height).toFloat() / h,
    )

    @Test
    fun `a frame of another shape becomes the largest of the new one, centred on it`() {
        // A tall frame near the right of a wide picture: full height, and slid back inside.
        val picked = StickerCrop.shaped(frame(900, 100, 100, 400, 1000, 500), CropAspect.SQUARE, 1000, 500)
        assertEquals(
            StickerCrop.Pixels(500, 0, 500, 500),
            StickerCrop.pixels(picked, CropAspect.SQUARE, 1000, 500),
        )
    }

    @Test
    fun `a frame that already has the shape stays where it is`() {
        val square = frame(120, 60, 300, 300, 1000, 500)
        assertEquals(
            StickerCrop.Pixels(120, 60, 300, 300),
            StickerCrop.pixels(
                StickerCrop.shaped(square, CropAspect.SQUARE, 1000, 500), CropAspect.SQUARE, 1000, 500,
            ),
        )
        // A kept 4:3 crop was rounded to whole pixels: 333 by 250 is not quite 4:3.
        val kept = frame(10, 20, 333, 250, 1000, 750)
        assertEquals(
            StickerCrop.Pixels(10, 20, 333, 250),
            StickerCrop.pixels(
                StickerCrop.shaped(kept, CropAspect.ORIGINAL, 1000, 750), CropAspect.ORIGINAL, 1000, 750,
            ),
        )
    }

    @Test
    fun `free leaves the frame exactly as it is`() {
        val any = CropRect(0.123f, 0.2f, 0.777f, 0.9f)
        assertEquals(any, StickerCrop.shaped(any, CropAspect.FREE, 1000, 500))
    }

    @Test
    fun `a square crop is square in whole pixels wherever its edges fall`() {
        for (step in 0..100) {
            val side = 100f + step * 0.37f
            val left = 11.3f + step * 0.71f
            val top = 7.6f + step * 0.13f
            val crop = CropRect(left / 1023f, top / 577f, (left + side) / 1023f, (top + side) / 577f)
            val pixels = StickerCrop.pixels(crop, CropAspect.SQUARE, 1023, 577)
            assertEquals(pixels.width, pixels.height)
        }
    }

    @Test
    fun `the whole picture as original is the whole picture`() {
        for ((w, h) in listOf(1024 to 768, 1023 to 577, 20 to 1024, 1024 to 1, 1 to 1)) {
            val whole = StickerCrop.shaped(CropRect.FULL, CropAspect.ORIGINAL, w, h)
            assertEquals(CropRect.FULL, whole)
            assertEquals(StickerCrop.Pixels(0, 0, w, h), StickerCrop.pixels(whole, CropAspect.ORIGINAL, w, h))
        }
    }

    @Test
    fun `the smallest frame is 32 pixels each way`() {
        val start = StickerCrop.shaped(CropRect.FULL, CropAspect.SQUARE, 1000, 500)
        for (handle in CropHandle.entries.filter { it != CropHandle.MOVE }) {
            val inward = if (handle.name.contains("LEFT")) 2f else -2f
            val down = if (handle.name.contains("TOP")) 2f else -2f
            val small = StickerCrop.dragged(start, handle, inward, down, CropAspect.SQUARE, 1000, 500)
            val pixels = StickerCrop.pixels(small, CropAspect.SQUARE, 1000, 500)
            assertEquals("$handle", 32, pixels.width)
            assertEquals("$handle", 32, pixels.height)
        }
    }

    @Test
    fun `very wide, very tall and tiny pictures stay inside their edges`() {
        for ((w, h) in listOf(1024 to 20, 20 to 1024, 1024 to 1, 1 to 1024, 1024 to 90, 50 to 40, 1 to 1)) {
            for (shape in listOf(CropAspect.ORIGINAL, CropAspect.SQUARE)) {
                var crop = StickerCrop.shaped(CropRect.FULL, shape, w, h)
                for (d in listOf(2f, -2f, 0.3f, -0.05f)) {
                    for (handle in CropHandle.entries) {
                        crop = StickerCrop.dragged(crop, handle, d, -d, shape, w, h)
                        assertTrue("$w x $h $shape $handle $crop", crop.left >= 0f && crop.top >= 0f)
                        assertTrue("$w x $h $shape $handle $crop", crop.right <= 1f && crop.bottom <= 1f)
                        val pixels = StickerCrop.pixels(crop, shape, w, h)
                        assertTrue(pixels.left >= 0 && pixels.left + pixels.width <= w)
                        assertTrue(pixels.top >= 0 && pixels.top + pixels.height <= h)
                        assertTrue(pixels.width >= 1 && pixels.height >= 1)
                        if (shape == CropAspect.SQUARE) assertEquals(pixels.width, pixels.height)
                    }
                }
            }
        }
    }
}
