package com.wasimaster.wmkeyboard.core.stickers.telegram

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The WebM reader, against two files ffmpeg wrote: 16 by 16, three frames at
 * 30 a second, one with libvpx's alpha (`-pix_fmt yuva420p`, which is how
 * Telegram's own tools make video stickers) and one without.
 *
 * What is pinned is the part the platform's extractor gets wrong: every frame
 * of the transparent one must come back with its alpha bitstream attached.
 */
class WebmVideoTest {

    private fun fixture(name: String): ByteArray =
        checkNotNull(javaClass.classLoader?.getResourceAsStream("stickers/$name")) { name }.use { it.readBytes() }

    @Test
    fun `reads the frames and the alpha of a transparent VP9 sticker`() {
        val video = checkNotNull(WebmVideo.parse(fixture("alpha-vp9.webm")))
        assertEquals(16, video.width)
        assertEquals(16, video.height)
        assertEquals("V_VP9", video.codec)
        assertTrue(video.hasAlpha)
        assertEquals(3, video.frames.size)
        assertTrue(video.frames.all { it.alpha?.isNotEmpty() == true })
        assertTrue(video.frames.all { it.data.isNotEmpty() })
        assertEquals(listOf(0L, 33L, 67L), video.frames.map { it.timeMs })
    }

    @Test
    fun `an opaque video has no alpha`() {
        val video = checkNotNull(WebmVideo.parse(fixture("opaque-vp9.webm")))
        assertFalse(video.hasAlpha)
        assertEquals(3, video.frames.size)
        assertTrue(video.frames.all { it.alpha == null })
    }

    @Test
    fun `durations come from the gaps, and the last from the file`() {
        val video = WebmVideo.parse(fixture("alpha-vp9.webm"))!!
        val durations = video.durationsMs()
        assertEquals(3, durations.size)
        assertEquals(33, durations[0])
        assertEquals(34, durations[1])
        assertTrue("last ${durations[2]}", durations[2] in 30..40)
    }

    @Test
    fun `an alpha frame written before its block still belongs to it`() {
        val group = element(
            0xA0,
            element(0x75, 0xA1, body = element(0xA6, element(0xEE, byteArrayOf(1)), element(0xA5, "AL".toByteArray()))),
            element(0xA1, byteArrayOf(0x81.toByte(), 0, 0, 0) + "CO".toByteArray()),
        )
        val file = element(0x1A, 0x45, 0xDF, 0xA3, body = ByteArray(0)) + element(
            0x18, 0x53, 0x80, 0x67,
            body = element(
                0x16, 0x54, 0xAE, 0x6B,
                body = element(
                    0xAE,
                    element(0xD7, byteArrayOf(1)),
                    element(0x83, byteArrayOf(1)),
                    element(0x86, "V_VP9".toByteArray()),
                    element(0xE0, element(0xB0, byteArrayOf(2)), element(0xBA, byteArrayOf(2))),
                ),
            ) + element(0x1F, 0x43, 0xB6, 0x75, body = element(0xE7, byteArrayOf(0)) + group),
        )
        val video = checkNotNull(WebmVideo.parse(file))
        assertEquals(1, video.frames.size)
        assertTrue(video.hasAlpha)
        assertArrayEquals("CO".toByteArray(), video.frames[0].data)
        assertArrayEquals("AL".toByteArray(), video.frames[0].alpha)
    }

    /** An EBML element: its id's bytes, a one-byte size, then [children] one after another. */
    private fun element(vararg idAndChildren: Any, body: ByteArray? = null): ByteArray {
        val id = idAndChildren.filterIsInstance<Int>().map { it.toByte() }.toByteArray()
        val content = body ?: idAndChildren.filterIsInstance<ByteArray>().fold(ByteArray(0)) { all, child -> all + child }
        require(content.size < 0x7F)
        return id + byteArrayOf((0x80 or content.size).toByte()) + content
    }

    @Test
    fun `anything that is not a WebM is refused`() {
        assertNull(WebmVideo.parse(ByteArray(0)))
        assertNull(WebmVideo.parse("RIFF....WEBPVP8 ".toByteArray()))
        // A gzipped Lottie, which is the other thing a Telegram sticker can be.
        assertNull(WebmVideo.parse(byteArrayOf(0x1F, 0x8B.toByte(), 8, 0)))
    }

    @Test
    fun `a file cut short keeps the frames it holds and nothing made up`() {
        val whole = fixture("alpha-vp9.webm")
        for (cut in listOf(40, whole.size / 2, whole.size - 5)) {
            val video = WebmVideo.parse(whole.copyOf(cut)) ?: continue
            val full = WebmVideo.parse(whole)!!
            assertTrue(video.frames.size <= full.frames.size)
            video.frames.forEachIndexed { i, frame -> assertArrayEquals(full.frames[i].data, frame.data) }
        }
    }
}
