package com.wasimaster.wmkeyboard.core.media.videogif

import android.media.MediaFormat
import com.wasimaster.wmkeyboard.core.media.videogif.VideoColor.Curve
import com.wasimaster.wmkeyboard.core.media.videogif.VideoColor.Matrix
import java.nio.ByteBuffer
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class YuvScalerTest {

    /** Full range and no tint, so a pixel is exactly its brightness. */
    private val plain = VideoColor(Matrix.BT709, fullRange = true, Curve.SDR)

    private fun grey(level: Int) = (0xFF shl 24) or (level shl 16) or (level shl 8) or level

    private fun channels(color: Int) = listOf(color shr 16 and 0xFF, color shr 8 and 0xFF, color and 0xFF)

    private fun plane(size: Int, rowStride: Int, pixelStride: Int = 1, fill: (Int) -> Int) =
        YuvPlane(ByteBuffer.wrap(ByteArray(size) { fill(it).toByte() }), rowStride, pixelStride)

    /** A frame with no colour, whose brightness at each point is [luma]. */
    private fun frame(width: Int, height: Int, luma: (x: Int, y: Int) -> Int): YuvFrame {
        val half = (width + 1) / 2
        val chroma = plane(half * ((height + 1) / 2), half) { 128 }
        return YuvFrame(
            plane(width * height, width) { luma(it % width, it / width) },
            chroma, chroma, 0, 0, width, height, twoBytes = false,
        )
    }

    private fun draw(frame: YuvFrame, width: Int, height: Int, rotation: Int = 0, color: VideoColor = plain): List<Int> {
        val out = IntArray(width * height)
        YuvScaler(width, height, rotation).draw(frame, color, out)
        return out.toList()
    }

    @Test
    fun `each pixel is the average of what it covers`() {
        assertEquals(listOf(grey(8)), draw(frame(4, 4) { x, y -> y * 4 + x }, 1, 1))
        // Three samples over two pixels: one, then the two that are left.
        assertEquals(listOf(grey(10), grey(45)), draw(frame(3, 1) { x, _ -> listOf(10, 30, 60)[x] }, 2, 1))
    }

    @Test
    fun `a picture is turned the way the video asks`() {
        val leftToRight = frame(4, 2) { x, _ -> if (x < 2) 10 else 200 }
        assertEquals(listOf(grey(10), grey(200)), draw(leftToRight, 2, 1, rotation = 0))
        assertEquals(listOf(grey(200), grey(10)), draw(leftToRight, 2, 1, rotation = 180))
        // A quarter turn clockwise puts the left side at the top.
        assertEquals(listOf(grey(10), grey(200)), draw(leftToRight, 1, 2, rotation = 90))
        assertEquals(listOf(grey(200), grey(10)), draw(leftToRight, 1, 2, rotation = 270))

        // And the top at the right.
        val topToBottom = frame(2, 4) { _, y -> if (y < 2) 10 else 200 }
        assertEquals(listOf(grey(200), grey(10)), draw(topToBottom, 2, 1, rotation = 90))
        assertEquals(listOf(grey(10), grey(200)), draw(topToBottom, 2, 1, rotation = 270))
    }

    @Test
    fun `only the picture inside the decoder's larger buffer is read`() {
        // 4 x 4 at (2, 2) of rows 16 long, with its colour planes taking turns in one buffer (NV12).
        val luma = plane(16 * 8, 16) { if (it % 16 in 2..5 && it / 16 in 2..5) 90 else 255 }
        val stride = 12
        val half = ByteArray(stride * 2 + 5) { 255.toByte() }
        for (row in 1..2) for (column in 1..2) for (part in 0..1) {
            val at = row * stride + column * 2 + part
            // The last row has no padding after it, as on a phone.
            if (at < half.size) half[at] = 128.toByte()
        }
        val u = YuvPlane(ByteBuffer.wrap(half), stride, 2)
        val v = YuvPlane(ByteBuffer.wrap(half, 1, half.size - 1).slice(), stride, 2)
        val frame = YuvFrame(luma, u, v, 2, 2, 4, 4, twoBytes = false)
        assertEquals(List(4) { grey(90) }, draw(frame, 2, 2))
    }

    @Test
    fun `10-bit samples are read by their high byte`() {
        // P010: low byte first, and the colour planes taking turns, two bytes each.
        val luma = plane(4 * 2 * 2, 8, 2) { if (it % 2 == 1) 150 else 0xC0 }
        val chroma = ByteArray(2 * 4) { if (it % 2 == 1) 128.toByte() else 0x40.toByte() }
        val u = YuvPlane(ByteBuffer.wrap(chroma), 8, 4)
        val v = YuvPlane(ByteBuffer.wrap(chroma, 2, chroma.size - 2).slice(), 8, 4)
        val frame = YuvFrame(luma, u, v, 0, 0, 4, 2, twoBytes = true)
        assertEquals(List(2) { grey(150) }, draw(frame, 2, 1))
    }

    @Test
    fun `odd sizes and single pixels work`() {
        assertEquals(List(9) { grey(77) }, draw(frame(3, 3) { _, _ -> 77 }, 3, 3))
        assertEquals(listOf(grey(5)), draw(frame(1, 1) { _, _ -> 5 }, 1, 1, rotation = 90))
    }

    private fun assertNear(expected: List<Int>, color: Int, within: Int = 2) {
        val actual = channels(color)
        assertTrue("expected $expected, got $actual", expected.indices.all { abs(expected[it] - actual[it]) <= within })
    }

    @Test
    fun `each standard's red is red, and black and white are black and white`() {
        val sd = YuvToArgb(VideoColor(Matrix.BT601, fullRange = false, Curve.SDR))
        assertNear(listOf(255, 0, 0), sd.convert(81, 90, 240))
        val hd = YuvToArgb(VideoColor(Matrix.BT709, fullRange = false, Curve.SDR))
        assertNear(listOf(255, 0, 0), hd.convert(63, 102, 240))
        for (converter in listOf(sd, hd)) {
            assertEquals(grey(0), converter.convert(16, 128, 128))
            assertEquals(grey(255), converter.convert(235, 128, 128))
            // Past the ends of the range, as video often is.
            assertEquals(grey(0), converter.convert(0, 128, 128))
            assertEquals(grey(255), converter.convert(255, 128, 128))
        }
        assertEquals(grey(16), YuvToArgb(plain).convert(16, 128, 128))
    }

    @Test
    fun `HDR greys stay grey, in order, with white below full`() {
        // The values that mean an ordinary white: 203 nits in PQ, and 75% in HLG.
        for ((curve, white) in listOf(Curve.PQ to 148, Curve.HLG to 191)) {
            val hdr = HdrToSdr(curve)
            assertEquals(grey(0), hdr.map(0, 0, 0))
            var last = 0
            for (level in 0..255) {
                val (red, green, blue) = channels(hdr.map(level, level, level))
                assertTrue("$curve $level: $red $green $blue", abs(red - green) <= 1 && abs(green - blue) <= 1)
                assertTrue("$curve $level is darker than the level below", green >= last)
                last = green
            }
            assertNear(listOf(244, 244, 244), hdr.map(white, white, white), within = 5)
            assertTrue("$curve at its brightest is $last", last in 250..255)
        }
    }

    @Test
    fun `what a video does not say about its colours is filled in`() {
        assertEquals(VideoColor(Matrix.BT601, false, Curve.SDR), VideoColor.of(null, null, null, 480, 360))
        assertEquals(VideoColor(Matrix.BT601, false, Curve.SDR), VideoColor.of(null, null, null, 576, 720))
        assertEquals(VideoColor(Matrix.BT709, false, Curve.SDR), VideoColor.of(null, null, null, 1080, 1920))
        assertEquals(
            VideoColor(Matrix.BT709, true, Curve.SDR),
            VideoColor.of(MediaFormat.COLOR_STANDARD_BT709, MediaFormat.COLOR_RANGE_FULL, MediaFormat.COLOR_TRANSFER_SDR_VIDEO, 320, 240),
        )
        assertEquals(
            VideoColor(Matrix.BT2020, false, Curve.HLG),
            VideoColor.of(null, MediaFormat.COLOR_RANGE_LIMITED, MediaFormat.COLOR_TRANSFER_HLG, 1920, 1080),
        )
        assertEquals(
            VideoColor(Matrix.BT2020, false, Curve.PQ),
            VideoColor.of(MediaFormat.COLOR_STANDARD_BT2020, null, MediaFormat.COLOR_TRANSFER_ST2084, 3840, 2160),
        )
    }
}
