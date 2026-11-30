package com.wasimaster.wmkeyboard.core.media.videogif

import java.io.ByteArrayOutputStream
import java.util.concurrent.CancellationException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ScratchFileTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun files() = folder.root.list()!!.toList()

    @Test
    fun `it has no name from the moment it is made, so nothing can be left behind`() {
        val bytes = ByteArray(200_000) { it.toByte() }
        ScratchFile.create(folder.root).use { scratch ->
            assertEquals(emptyList<String>(), files())
            scratch.out.write(7)
            scratch.out.write(bytes)
            assertEquals(bytes.size + 1L, scratch.size)
            assertEquals(emptyList<String>(), files())
            repeat(2) {
                val copy = ByteArrayOutputStream()
                scratch.copyTo(copy)
                assertArrayEquals(byteArrayOf(7) + bytes, copy.toByteArray())
            }
        }
        assertEquals(emptyList<String>(), files())
    }

    @Test
    fun `it can be started again, as when a decoder fails`() {
        ScratchFile.create(folder.root).use { scratch ->
            scratch.out.write(ByteArray(5_000) { 1 })
            scratch.reset()
            assertEquals(0L, scratch.size)
            scratch.out.write(byteArrayOf(2, 3))
            val copy = ByteArrayOutputStream()
            scratch.copyTo(copy)
            assertArrayEquals(byteArrayOf(2, 3), copy.toByteArray())
        }
    }

    @Test
    fun `a cancel stops the copy and leaves nothing`() {
        var pieces = 0
        val copy = ByteArrayOutputStream()
        assertThrows(CancellationException::class.java) {
            ScratchFile.create(folder.root).use { scratch ->
                scratch.out.write(ByteArray(300_000))
                scratch.copyTo(copy) { if (++pieces == 3) throw CancellationException() }
            }
        }
        assertEquals(2 * 64 * 1024, copy.size())
        assertEquals(emptyList<String>(), files())
    }
}
