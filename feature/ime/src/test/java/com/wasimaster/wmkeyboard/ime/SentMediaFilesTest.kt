package com.wasimaster.wmkeyboard.ime

import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SentMediaFilesTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun gif(pack: String, bytes: ByteArray, writtenAt: Long = 1_700_000_000_000): File =
        File(folder.root, "gif_packs/$pack/full/000/000001.webp").apply {
            parentFile!!.mkdirs()
            writeBytes(bytes)
            setLastModified(writtenAt)
        }

    @Test
    fun `the first gif of two packs does not share a name`() {
        val a = gif("a", byteArrayOf(1, 2, 3))
        val b = gif("b", byteArrayOf(4, 5, 6))
        assertNotEquals(SentMediaFiles.stem(a), SentMediaFiles.stem(b))
        assertEquals(SentMediaFiles.stem(a), SentMediaFiles.stem(File(a.path)))
        assertTrue(SentMediaFiles.stem(a).startsWith("000001_"))
    }

    @Test
    fun `a pack imported again in the place of another gets new names`() {
        val before = SentMediaFiles.stem(gif("a", byteArrayOf(1, 2, 3)))
        val longer = SentMediaFiles.stem(gif("a", byteArrayOf(1, 2, 3, 4)))
        val later = SentMediaFiles.stem(gif("a", byteArrayOf(9, 9, 9), writtenAt = 1_700_000_100_000))
        assertEquals(3, setOf(before, longer, later).size)
    }

    @Test
    fun `each gif goes out as a copy with its own bytes`() {
        val media = folder.newFolder("media")
        val a = SentMediaFiles.copyOf(gif("a", byteArrayOf(1, 2, 3)), media)
        val b = SentMediaFiles.copyOf(gif("b", byteArrayOf(4, 5, 6)), media)
        assertEquals(media, a.parentFile)
        assertEquals("webp", a.extension)
        assertNotEquals(a.name, b.name)
        assertArrayEquals(byteArrayOf(1, 2, 3), a.readBytes())
        assertArrayEquals(byteArrayOf(4, 5, 6), b.readBytes())
    }
}
