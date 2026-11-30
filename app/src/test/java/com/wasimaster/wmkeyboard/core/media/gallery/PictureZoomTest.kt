package com.wasimaster.wmkeyboard.core.media.gallery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What a zoomed viewer decodes of a picture, and where that is in the file (#1644). */
class PictureZoomTest {

    private fun look(
        width: Int = 4000,
        height: Int = 3000,
        scale: Float,
        panX: Float = 0f,
        panY: Float = 0f,
        shownWidth: Int = 720,
        viewWidth: Int = 720,
        viewHeight: Int = 1640,
    ) = PictureZoom.visible(width, height, viewWidth, viewHeight, scale, panX, panY, shownWidth)

    @Test
    fun `a zoomed photo is read around its middle, at least as finely as the screen`() {
        // 720 across for 4000: 0.18 at rest, 0.45 zoomed, so 1600 of its pixels fill the width.
        val view = look(scale = 2.5f)!!
        assertEquals(1200.0, view.part.left.toDouble(), 1.0)
        assertEquals(2800.0, view.part.right.toDouble(), 1.0)
        assertEquals(0 to 3000, view.part.top to view.part.bottom)
        assertEquals(2, view.sample)
        assertEquals(1, look(scale = 6f)!!.sample)
    }

    @Test
    fun `dragging the photo right brings in more of its left`() {
        // 360 screen pixels are 800 of the photo's.
        val dragged = look(scale = 2.5f, panX = 360f)!!.part
        assertEquals(400.0, dragged.left.toDouble(), 1.0)
        assertEquals(2000.0, dragged.right.toDouble(), 1.0)
        // Past the edge there is nothing to read.
        assertEquals(0, look(scale = 2.5f, panX = 540f)!!.part.left)
        assertNull(look(scale = 2.5f, panX = 5000f))
    }

    @Test
    fun `a picture that is already all there is not read again`() {
        assertNull(look(width = 600, height = 800, scale = 6f, shownWidth = 600))
        assertNull(look(scale = 0f))
        assertNull(look(scale = 2f, viewWidth = 0))
    }

    @Test
    fun `a decode no sharper than what is drawn is left out`() {
        // Just over 1x the sample is 4, and 4000 / 4 is what is drawn already.
        assertNull(look(scale = 1.05f, shownWidth = 1000))
        assertNotNull(look(scale = 2.5f, shownWidth = 1000))
    }

    @Test
    fun `a tall screenshot is read where it is looked at`() {
        val view = look(width = 1080, height = 20_000, scale = 6f, shownWidth = 88)!!
        assertEquals(2, view.sample)
        assertEquals(0, view.part.left)
        assertEquals(1080, view.part.right)
        assertTrue(view.part.height in 3300..3400)
    }

    @Test
    fun `what is read stays within the limit on any picture and screen`() {
        for (width in listOf(1000, 4000, 8000, 16_320)) {
            for (height in listOf(1000, 3000, 12_240, 30_000)) {
                for (screen in listOf(720 to 1640, 1080 to 2400, 1440 to 3200, 2560 to 1600)) {
                    var scale = 1f
                    while (scale <= 6f) {
                        val view = look(width, height, scale, viewWidth = screen.first, viewHeight = screen.second, shownWidth = 1)
                        assertNotNull(view)
                        val pixels = (view!!.part.width.toLong() / view.sample) * (view.part.height / view.sample)
                        assertTrue("$width x $height at $scale: $pixels", pixels <= PictureZoom.MAX_PIXELS)
                        scale += 0.25f
                    }
                }
            }
        }
    }

    @Test
    fun `a part already read covers a smaller one at the same or a coarser sample`() {
        val drawn = PictureView(PicturePart(100, 100, 900, 900), sample = 2)
        assertTrue(drawn.covers(PictureView(PicturePart(200, 200, 800, 800), sample = 2)))
        assertTrue(drawn.covers(PictureView(PicturePart(100, 100, 900, 900), sample = 4)))
        assertFalse(drawn.covers(PictureView(PicturePart(200, 200, 800, 800), sample = 1)))
        assertFalse(drawn.covers(PictureView(PicturePart(50, 200, 800, 800), sample = 2)))
    }

    @Test
    fun `a part is found in the file behind every EXIF turn`() {
        val fileWidth = 5
        val fileHeight = 3
        for (degrees in listOf(0, 90, 180, 270)) {
            for (mirror in listOf(false, true)) {
                val turn = MediaPrep.Orientation(degrees, mirror)
                val width = if (degrees % 180 == 0) fileWidth else fileHeight
                val height = if (degrees % 180 == 0) fileHeight else fileWidth
                for (y in 0 until fileHeight) {
                    for (x in 0 until fileWidth) {
                        val (upX, upY) = upright(x, y, fileWidth, fileHeight, turn)
                        val found = PictureZoom.inFile(PicturePart(upX, upY, upX + 1, upY + 1), width, height, turn)
                        assertEquals("$turn", PicturePart(x, y, x + 1, y + 1), found)
                    }
                }
                assertEquals(PicturePart(0, 0, fileWidth, fileHeight), PictureZoom.inFile(PicturePart(0, 0, width, height), width, height, turn))
            }
        }
    }

    /** Where the file's pixel lands once mirrored and then turned clockwise, as `MediaPrep.upright` does it. */
    private fun upright(x: Int, y: Int, width: Int, height: Int, turn: MediaPrep.Orientation): Pair<Int, Int> {
        var at = (if (turn.mirror) width - 1 - x else x) to y
        var w = width
        var h = height
        repeat(turn.degrees / 90) {
            at = (h - 1 - at.second) to at.first
            w = h.also { h = w }
        }
        return at
    }

    @Test
    fun `a smaller copy has the same shape, and a turned one does not`() {
        assertTrue(PictureZoom.sameShape(4000, 3000, 720, 540))
        assertTrue(PictureZoom.sameShape(1080, 20_000, 88, 1640))
        assertFalse(PictureZoom.sameShape(4000, 3000, 540, 720))
        assertFalse(PictureZoom.sameShape(4000, 3000, 0, 0))
    }
}
