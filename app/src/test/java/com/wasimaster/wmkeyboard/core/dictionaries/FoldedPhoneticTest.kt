package com.wasimaster.wmkeyboard.core.dictionaries

import com.wasimaster.wmkeyboard.core.prediction.PackedTrie
import com.wasimaster.wmkeyboard.core.prediction.PackedTrieCodec
import com.wasimaster.wmkeyboard.core.transliteration.PackedPhoneticTable
import com.wasimaster.wmkeyboard.core.transliteration.PhoneticTables
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The phonetic table the phone folds itself: made once for a list, and made again whenever it is not that list's. */
class FoldedPhoneticTest {

    @get:Rule val folder = TemporaryFolder()

    private val filesDir by lazy { folder.newFolder("files") }
    private val cacheDir by lazy { folder.newFolder("cache") }
    private val list by lazy { DictionaryStore.downloadedFile(filesDir, "el") }
    private val kept by lazy { DictionaryStore.foldedPhoneticFile(cacheDir, "el") }

    private val first = listOf("καλημέρα" to 900, "καλή" to 700, "καλοί" to 600, "θέλω" to 500)

    // As long as the first in the file: one letter and one count apart.
    private val second = listOf("καλημέρα" to 900, "καλή" to 700, "καλοί" to 800, "θέλω" to 500)

    @Before fun install() = install(first, modified = LIST_DATE)

    private fun install(words: List<Pair<String, Int>>, modified: Long) {
        list.parentFile!!.mkdirs()
        val part = File(list.path + ".part")
        part.outputStream().use { PackedTrieCodec.write(PackedTrie.of(words), it) }
        assertTrue(part.renameTo(list) && list.setLastModified(modified))
    }

    private fun open(): PackedPhoneticTable? = DictionaryStore.foldedPhonetic(filesDir, cacheDir, "el")

    private fun lookup(input: String) = PhoneticTables.index("el", open()!!).lookup(input)

    /** Whether [open] made the file anew: it dates the file back first, and a new one has today's date. */
    private fun folds(): Boolean {
        assertTrue(kept.setLastModified(LIST_DATE))
        assertNotNull(open())
        return kept.lastModified() != LIST_DATE
    }

    @Test fun `it is folded for a list once and only mapped after that`() {
        assertEquals(listOf("καλή", "καλοί"), lookup("kali"))
        assertFalse(folds())
        assertEquals(listOf("καλή", "καλοί"), lookup("kali"))
        assertEquals(listOf(kept.name), kept.parentFile!!.list()!!.toList())
    }

    @Test fun `another list folds again, of the same length or the same date`() {
        open()
        val length = list.length()
        install(second, modified = LIST_DATE + 1)
        assertEquals(length, list.length())
        assertEquals(listOf("καλοί", "καλή"), lookup("kali"))
        assertFalse(folds())
        install(second + ("ξέρω" to 400), modified = LIST_DATE + 1)
        assertEquals(listOf("ξέρω"), lookup("ksero"))
        assertFalse(folds())
    }

    @Test fun `a file cut short, or from another version of the app or of the fold, is folded over`() {
        open()
        val whole = kept.readBytes()
        for (length in listOf(0, 60, 200, whole.size / 2, whole.size - 1)) {
            kept.delete()
            kept.writeBytes(whole.copyOf(length))
            assertTrue("$length", folds())
            assertEquals(whole.toList(), kept.readBytes().toList())
        }
        val tag = open()!!.sourceTag
        kept.outputStream().use { PhoneticTables.write("el", second, it, "0" + tag.substring(tag.indexOf(':')), second.size) }
        assertEquals(listOf("καλή", "καλοί"), lookup("kali"))
        kept.outputStream().use { PhoneticTables.write("hi", listOf("कम" to 5), it, tag, 1) }
        assertEquals(listOf("καλή", "καλοί"), lookup("kali"))
    }

    @Test fun `with nowhere to write it, it is held in memory and leaves nothing behind`() {
        // A file where the folder should be: nothing can be written under it.
        File(cacheDir, "phonetic").writeText("")
        assertEquals(listOf("καλή", "καλοί"), lookup("kali"))
        assertEquals(listOf("phonetic"), cacheDir.list()!!.toList())
        File(cacheDir, "phonetic").delete()
        open()
        assertTrue(kept.isFile)
    }

    @Test fun `no list, no table, and none kept of one that was deleted`() {
        open()
        DictionaryStore.delete(filesDir, "el")
        assertNull(open())
        assertFalse(kept.exists())
        // One that no longer reads is a list with no words.
        list.writeText("not a word list")
        assertNull(open())
        assertFalse(kept.exists())
    }

    private companion object {
        /** A whole second, which every file system keeps. */
        const val LIST_DATE = 1_700_000_000_000L
    }
}
