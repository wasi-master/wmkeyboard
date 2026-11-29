package com.wasimaster.wmkeyboard.core.vocab

import java.io.IOException
import java.util.Base64
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ZstdTest {

    // Both fixtures made with the zstd CLI from TEXT: `zstd -19` (checksum on),
    // and `zstd -1 --no-check`, a skippable frame and the -19 frame again.
    private val text = ("The quick brown fox jumps over the lazy dog. ".repeat(40) +
        "abhor benign castigate deride ephemeral ".repeat(30)).toByteArray()

    private val level19 = Base64.getDecoder().decode(
        "KLUv/WS4CpUCAEIFERGQPQZQ+kPpD6XP193V4/mvHE1M40yK5qaoacpNFUhVKsgfUs+MT5iGOECwXG/RblL9NBeeRmfXMzx/" +
            "GM5xRpSVNykEAgA3ZKn/FVv4qzKeEbWh",
    )

    private val framesAndSkippable = Base64.getDecoder().decode(
        "KLUv/WC4Cq0CAELFEReQpzqIwG4SRCkt+iLkww07u1uiYuw6B+f26Kjul9wXn51Jto44mUwfXsVxLowWIxJ3fGTeF9RLoSbw" +
            "QQNOBt3hAclG8BEQAgA3ZKn/FVv4qzJQKk0YAwAAAAECAyi1L/1kuAqVAgBCBRERkD0GUPpD6Q+lz9fd1eP5rxxNTONMiuam" +
            "qGnKTRVIVSrIH1LPjE+YhjhAsFxv0W5S/TQXnkZn1zM8fxjOcUaUlTcpBAIAN2Sp/xVb+KsynhG1oQ==",
    )

    @Test
    fun `one frame`() {
        assertArrayEquals(text, Zstd.decompress(level19))
    }

    @Test
    fun `several frames with a skippable frame between`() {
        assertArrayEquals(text + text, Zstd.decompress(framesAndSkippable))
    }

    @Test
    fun `one frame with something else straight after it`() {
        val input = (level19 + "more".toByteArray()).inputStream()
        val out = java.io.ByteArrayOutputStream()
        Zstd.decompressFrame(input, out)
        assertArrayEquals(text, out.toByteArray())
        assertArrayEquals("more".toByteArray(), input.readBytes())
    }

    /** `zstd --ultra -22 --long=27` of TEXT from a pipe: 128 MB of window for 3 KB, as some ZIM files have it. */
    @Test
    fun `a window past what may come out takes no more room than that`() {
        val frame = Base64.getDecoder().decode(
            "KLUv/QSIlQIAQgUREZA9BlD6Q+kPpc/X3dXj+a8cTUzjTIrmpqhpyk0VSFUqyB9Sz4xPmIY4QLBcb9FuUv00F55GZ9czPH8YznFG" +
                "lJU3KQQCADdkqf8VW/irMp4RtaE=",
        )
        assertArrayEquals(text, Zstd.decompress(frame, maxOutput = 1L shl 20))
    }

    @Test
    fun `an output that has enough can stop the frame`() {
        class Enough : RuntimeException()
        val long = ByteArray(1_000_000) { (it ushr 10).toByte() }
        // Stored blocks of 100,000 bytes after a frame header that names an 8 MB window.
        val frame = java.io.ByteArrayOutputStream()
        frame.write(byteArrayOf(0x28, 0xB5.toByte(), 0x2F, 0xFD.toByte(), 0, 0x68))
        for (block in 0 until 10) {
            val header = (100_000 shl 3) or if (block == 9) 1 else 0
            repeat(3) { frame.write(header ushr (8 * it)) }
            frame.write(long, block * 100_000, 100_000)
        }
        assertArrayEquals(long, Zstd.decompress(frame.toByteArray()))
        var seen = 0
        val sink = object : java.io.OutputStream() {
            override fun write(b: Int) = Unit
            override fun write(b: ByteArray, off: Int, len: Int) {
                seen += len
                if (seen >= 150_000) throw Enough()
            }
        }
        try {
            Zstd.decompressFrame(frame.toByteArray().inputStream(), sink)
        } catch (expected: Enough) {
            assertTrue(seen < 400_000)
            return
        }
        throw AssertionError("The frame was not stopped")
    }

    @Test
    fun `magic number sniff`() {
        assertTrue(Zstd.isZstd(level19))
        assertFalse(Zstd.isZstd("PK\u0003\u0004".toByteArray()))
    }

    @Test(expected = Zstd.OutputLimitException::class)
    fun `output past the limit is refused`() {
        Zstd.decompress(level19, maxOutput = 100)
    }

    @Test(expected = IOException::class)
    fun `truncated input is an error, not a short file`() {
        Zstd.decompress(level19.copyOf(level19.size - 10))
    }
}
