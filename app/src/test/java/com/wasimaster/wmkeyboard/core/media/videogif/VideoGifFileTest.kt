package com.wasimaster.wmkeyboard.core.media.videogif

import com.wasimaster.wmkeyboard.core.media.GifEncoder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import javax.imageio.ImageIO
import javax.imageio.ImageReader
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Frames as a decoder would give them, through everything after it, to a GIF
 * read back by the JDK's reader (#1652). The decoder itself needs a phone.
 */
class VideoGifFileTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val width = 64
    private val height = 48

    private fun grey(level: Int): YuvFrame {
        fun plane(pixels: Int, rowStride: Int, value: Int) =
            YuvPlane(ByteBuffer.wrap(ByteArray(pixels) { value.toByte() }), rowStride, 1)
        val chroma = plane(width * height / 4, width / 2, 128)
        return YuvFrame(plane(width * height, width, level), chroma, chroma, 0, 0, width, height, twoBytes = false)
    }

    private fun ImageReader.delay(index: Int): Int {
        val nodes = getImageMetadata(index).getAsTree("javax_imageio_gif_image_1.0").childNodes
        val control = (0 until nodes.length).map { nodes.item(it) }.first { it.nodeName == "GraphicControlExtension" }
        return control.attributes.getNamedItem("delayTime").nodeValue.toInt()
    }

    @Test
    fun `the GIF shows the right frames and runs as long as the part does`() {
        // Two seconds at 25 frames a second, each frame a shade lighter than the last, from 0.5 s for 1 s.
        val part = VideoPart(2_000).startingAt(500).lasting(1_000)
        val plan = VideoGifPlan.of(VideoInfo(2_000, height, width, width.toLong() * height), part)
        assertEquals(height to width, plan.width to plan.height)
        val scaler = YuvScaler(plan.width, plan.height, rotation = 90)
        val color = VideoColor(VideoColor.Matrix.BT709, fullRange = true, VideoColor.Curve.SDR)
        val pixels = IntArray(plan.width * plan.height)

        val bytes = ScratchFile.create(folder.root).use { scratch ->
            val gif = GifEncoder(scratch.out, plan.width, plan.height)
            val picker = FramePicker<Int>(
                startUs = plan.startMs * 1000,
                slotUs = VideoGifLimits.FRAME_MS * 1000L,
                slots = plan.frames,
                show = { frame, turns ->
                    scaler.draw(grey(frame * 5), color, pixels)
                    gif.addFrame(pixels, turns * VideoGifLimits.FRAME_MS)
                },
                release = {},
            )
            for (frame in 0 until 50) {
                picker.add(frame, frame * 40_000L)
                if (picker.full) break
            }
            assertTrue(picker.finish(plan.toTheEnd))
            gif.finish()
            assertEquals(1_000, picker.given * VideoGifLimits.FRAME_MS)
            assertTrue("${scratch.size} of ${plan.maxBytes}", scratch.size <= plan.maxBytes)
            ByteArrayOutputStream().also { scratch.copyTo(it) }.toByteArray()
        }

        val reader = ImageIO.getImageReadersByFormatName("gif").next()
        reader.input = ImageIO.createImageInputStream(ByteArrayInputStream(bytes))
        val count = reader.getNumImages(true)
        assertEquals(10, count)
        assertEquals(List(count) { 10 }, List(count) { reader.delay(it) })
        // The frames on screen at 0.55 s, 0.65 s and so on.
        val shown = List(count) { reader.read(it) }
        assertEquals(List(count) { (550 + it * 100) / 40 * 5 }, shown.map { it.getRGB(5, 7) and 0xFF })
        assertEquals(setOf(height to width), shown.map { it.width to it.height }.toSet())
    }

    @Test
    fun `even pure noise, which GIF cannot shrink, stays under the size that was promised`() {
        val random = Random(1652)
        for ((w, h) in listOf(480 to 270, 377 to 212, 16 to 16, 1 to 1)) {
            val plan = VideoGifPlan(startMs = 0, frames = 2, width = w, height = h, toTheEnd = true)
            val out = ByteArrayOutputStream()
            val gif = GifEncoder(out, w, h)
            repeat(plan.frames) { gif.addFrame(IntArray(w * h) { (0xFF shl 24) or random.nextInt(1 shl 24) }, 100) }
            gif.finish()
            assertTrue("$w x $h: ${out.size()} of ${plan.maxBytes}", out.size() <= plan.maxBytes)
        }
    }
}
