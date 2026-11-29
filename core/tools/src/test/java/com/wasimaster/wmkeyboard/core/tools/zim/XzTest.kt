package com.wasimaster.wmkeyboard.core.tools.zim

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.Base64
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class XzTest {

    // Made with the xz CLI from TEXT: `xz -9e`, and
    // `xz -0 -C none --lzma2=preset=0,lc=0,lp=2,pb=1`.
    private val text = ("The quick brown fox jumps over the lazy dog. ".repeat(40) +
        "abhor benign castigate deride ephemeral ".repeat(30)).toByteArray()

    private val level9 =
        "/Td6WFoAAATm1rRGBMBuuBchARwAAAAAAAAAANfDBJzgC7cAZl0AKhoIogMlZvFLeMWiBf8u5tnSIBqtNPjiHehBNvrcBmm7POQQ" +
            "NCcJ67Nm4+03mO2SrdUnRQgwXl1xJ47R09/Ggv5UCFdK2+wOpHgBKAIv42Y3yFLM4tEjACyS9jHDu50dFL4rhAAAAAAAvlprnqTE" +
            "1RUAAYoBuBcAAFMZsYCxxGf7AgAAAAAEWVo="

    private val otherProperties =
        "/Td6WFoAAAD/EtlBA8B0uBchAQwAAAAANkvksOALtwBsPwAqGgkHJJ7b3GoN4IVZB9XcIbYD9Qt389mu55qwGx6iQyNNc3eCHdU4" +
            "Osdy93NqvStOcjvo6cMROOa41XpU/dH8SECk1n/Ds/n5noGI/fs9Ne/H4KfDb95w9ljwMM7PjCF8R4eFkCcOATshAwAAAAGEAbgX" +
            "AAAjeLu6qAAK/AIAAAAAAFla"

    private fun inflate(data: ByteArray, limit: Int = 1 shl 20): ByteArray =
        ByteArrayOutputStream().also { Xz.decompressStream(data.inputStream(), it, limit) }.toByteArray()

    private fun decode(text: String): ByteArray = Base64.getDecoder().decode(text)

    @Test
    fun `streams of the xz tool`() {
        assertArrayEquals(text, inflate(decode(level9)))
        assertArrayEquals(text, inflate(decode(otherProperties)))
    }

    @Test
    fun `stored data, over several chunks`() {
        val data = ByteArray(200_000) { (it * 31 ushr 3).toByte() }
        assertArrayEquals(data, inflate(TestZim.xz(data)))
    }

    @Test
    fun `what follows the stream is left alone`() {
        assertArrayEquals(text, inflate(decode(level9) + "more".toByteArray()))
    }

    @Test
    fun `output past the limit is refused`() {
        val out = ByteArrayOutputStream()
        assertThrows(IOException::class.java) { Xz.decompressStream(decode(level9).inputStream(), out, 100) }
        assertEquals(0, out.size())
    }

    @Test
    fun `a stream cut short or damaged is an error`() {
        val good = decode(level9)
        for (size in 0 until good.size - 40 step 3) {
            assertThrows(IOException::class.java) { inflate(good.copyOf(size)) }
        }
        // Any byte of it changed: an error or other text, never a crash.
        for (at in good.indices) {
            for (value in intArrayOf(0, 1, 0x7F, 0x80, 0xFF)) {
                val bad = good.copyOf().also { it[at] = value.toByte() }
                try {
                    inflate(bad)
                } catch (_: IOException) {
                    // Refused.
                }
            }
        }
    }
}
