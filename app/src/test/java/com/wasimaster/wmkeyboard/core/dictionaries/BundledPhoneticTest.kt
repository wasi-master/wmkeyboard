package com.wasimaster.wmkeyboard.core.dictionaries

import com.wasimaster.wmkeyboard.core.transliteration.BengaliPhoneticIndex
import com.wasimaster.wmkeyboard.core.transliteration.PhoneticTableBuilder
import java.io.File
import java.io.IOException
import java.io.OutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The phonetic table over a bundled list: packed once a version, and made again whenever it cannot be read. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BundledPhoneticTest {

    private val context = RuntimeEnvironment.getApplication()
    private val dir = File(context.filesDir, "dict/bundled")
    private val file = File(dir, "bn_phonetic.wmdict")
    private val entries = listOf("আমি" to 900, "ভালো" to 500, "ভাল" to 400, "আছি" to 700)
    private var written = 0

    @Before
    fun clear() {
        dir.deleteRecursively()
    }

    private fun write(out: OutputStream, revision: Int = BengaliPhoneticIndex.REVISION) {
        written++
        val builder = PhoneticTableBuilder(BengaliPhoneticIndex.FOLD, revision)
        BengaliPhoneticIndex.file(builder, entries)
        builder.write(out, "bn", entries.size)
    }

    private fun open() = DictionaryStore.bundledPhonetic(context, "bn", ::write)

    @Test
    fun `it is packed on the first run of a version and only mapped after that`() {
        repeat(3) {
            val index = BengaliPhoneticIndex(open()!!)
            assertEquals(listOf("আছি"), index.lookup("asi"))
            assertEquals(700, index.frequencyOf("আছি"))
        }
        assertEquals(1, written)
        // Another version of the app, whose list may be another.
        File(dir, ".version").writeText("1")
        assertNotNull(open())
        assertEquals(2, written)
        assertEquals(setOf(".version", file.name), dir.list().orEmpty().toSet())
    }

    @Test
    fun `a file cut short or of another fold is thrown away and packed at the next start`() {
        open()
        val whole = file.readBytes()
        for (length in listOf(0, 60, 200, whole.size / 2, whole.size - 1)) {
            file.delete()
            file.writeBytes(whole.copyOf(length))
            assertNull("$length", open())
            assertFalse(file.exists())
            assertNotNull(open())
        }
        file.delete()
        assertNull(DictionaryStore.bundledPhonetic(context, "bn") { write(it, revision = BengaliPhoneticIndex.REVISION + 1) })
        assertNotNull(open())
    }

    @Test
    fun `a full disk leaves nothing behind`() {
        assertNull(
            DictionaryStore.bundledPhonetic(context, "bn") {
                it.write(ByteArray(1000))
                throw IOException("no space left")
            },
        )
        assertTrue(dir.list().orEmpty().none { it != ".version" })
        assertNotNull(open())
    }
}
