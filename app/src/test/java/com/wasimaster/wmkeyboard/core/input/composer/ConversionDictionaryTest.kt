package com.wasimaster.wmkeyboard.core.input.composer

import java.io.File
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The reading→candidates table: lookup order, prefixes, and pack-scale loading. */
class ConversionDictionaryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun dict(vararg lines: String) = ConversionDictionary.parse(lines.asSequence())

    @Test
    fun `exact returns a reading's words most frequent first`() {
        val d = dict(
            "# comment",
            "nihao\t你好\t900",
            "ni\t尼\t100",
            "ni\t你\t800",
            "nihao\t泥壕\t5",
        )
        assertEquals(listOf("你", "尼"), d.exact("ni"))
        assertEquals(listOf("你好", "泥壕"), d.exact("nihao"))
        assertEquals(emptyList<String>(), d.exact("wo"))
        assertFalse(d.isEmpty)
    }

    @Test
    fun `candidates fall back to shorter prefixes of the buffer`() {
        val d = dict("ni\t你\t800", "nihao\t你好\t900")
        // The whole reading first, then what its prefixes offer.
        assertEquals(listOf("你好", "你"), d.candidates("nihao"))
        // An unknown tail still surfaces the prefix's candidates.
        assertEquals(listOf("你"), d.candidates("nix"))
        assertEquals(emptyList<String>(), d.candidates(""))
    }

    @Test
    fun `candidates de-duplicate and respect the limit`() {
        val d = dict("a\t啊\t10", "ab\t啊\t20", "ab\t吧\t30", "abc\t阿布\t40")
        assertEquals(listOf("阿布", "吧", "啊"), d.candidates("abc"))
        assertEquals(listOf("阿布"), d.candidates("abc", limit = 1))
    }

    @Test
    fun `malformed and empty input is skipped`() {
        assertSame(ConversionDictionary.EMPTY, ConversionDictionary.parse(emptySequence()))
        assertSame(ConversionDictionary.EMPTY, dict("", "   ", "# only a comment", "notabs", "hao\t"))
        // A row with no frequency column still loads, ranked as zero.
        assertEquals(listOf("好"), dict("hao\t好").exact("hao"))
        // Surrounding whitespace is trimmed off the row, not treated as a missing field.
        assertEquals(listOf("好"), dict("  hao\t好\t3  ").exact("hao"))
        assertTrue(ConversionDictionary.EMPTY.isEmpty)
    }

    @Test
    fun `rows arriving out of order are still found`() {
        val d = dict("zi\t子\t10", "an\t安\t20", "mi\t米\t30", "an\t按\t5")
        assertEquals(listOf("安", "按"), d.exact("an"))
        assertEquals(listOf("子"), d.exact("zi"))
        assertEquals(listOf("米"), d.exact("mi"))
    }

    private fun rowsOf(d: ConversionDictionary) =
        List(d.size) { listOf(d.reading(it), d.word(it), d.frequency(it), d.wordLength(it)) }

    @Test
    fun `a merged table reads the same from the file it is kept in`() {
        val pack = dict("ni\t你\t900", "ni\t尼\t100", "hao\t好\t700")
        val rows = listOf(
            ConversionDictionary.Row("ni", "泥", 50),
            ConversionDictionary.Row("hao", "好", 950, raises = true),
            ConversionDictionary.Row("ji", "𠮷", 7),
        )
        val merged = pack.plus(rows)
        val cache = ConversionDictionary.Cache(File(folder.root, "pack.tsv.mine.wmcd"), UUID(-5, 9))
        assertNull(ConversionDictionary.openCached(cache))
        for (table in listOf(pack.plus(rows, cache), ConversionDictionary.openCached(cache)!!)) {
            assertEquals(rowsOf(merged), rowsOf(table))
            assertEquals(merged.totalFreq, table.totalFreq)
            assertEquals(listOf("你", "尼", "泥"), table.exact("ni"))
        }
        // Made from other lists, it is not the table asked for.
        assertNull(ConversionDictionary.openCached(ConversionDictionary.Cache(cache.file, UUID(-5, 10))))
        assertNull(ConversionDictionary.openCached(ConversionDictionary.Cache(cache.file, UUID(5, 9))))
        // Nothing new: the pack itself, and no file for it.
        val none = ConversionDictionary.Cache(File(folder.root, "none"), UUID(1, 1))
        assertSame(pack, pack.plus(listOf(ConversionDictionary.Row("ni", "你", 1)), none))
        assertFalse(none.file.exists())
        // Nowhere to write it: the table is merged all the same.
        val nowhere = ConversionDictionary.Cache(File(folder.root, "deleted/x.wmcd"), UUID(1, 1))
        assertEquals(rowsOf(merged), rowsOf(pack.plus(rows, nowhere)))
    }

    @Test
    fun `a list edited, renamed or added is another merge`() {
        val pack = folder.newFile("pack.tsv").apply { writeText("ni\t你\t900") }
        val list = folder.newFile("mine.txt").apply { writeText("泥 ni") }
        val stamp = ConversionWordLists.mergeStamp(pack, listOf(list))
        assertEquals(stamp, ConversionWordLists.mergeStamp(pack, listOf(list)))
        val other = folder.newFile("other.txt")
        assertNotEquals(stamp, ConversionWordLists.mergeStamp(pack, listOf(list, other)))
        assertTrue(list.setLastModified(list.lastModified() - 5_000))
        assertNotEquals(stamp, ConversionWordLists.mergeStamp(pack, listOf(list)))
        val moved = ConversionWordLists.mergeStamp(pack, listOf(list))
        pack.writeText("ni\t你\t9000")
        assertNotEquals(moved, ConversionWordLists.mergeStamp(pack, listOf(list)))
    }

    /**
     * The `ja_kana` pack is 1.08M rows: a `Map<String, List<String>>` of it runs
     * past 160 MB and dies on a phone's 256 MB heap, which the loader then
     * swallows as "no dictionary" — the whole reason Japanese conversion offered
     * only kana on device. Readings here are deliberately unsorted (`row10` sorts
     * before `row2`) so the load path's sort carries the full row count too.
     */
    // System.gc() below is the measurement, not a hint: the assertion is about
    // what the table *retains*, so the garbage from building it has to be gone
    // before the heap is read.
    @Test
    @Suppress("ExplicitGarbageCollectionCall")
    fun `a pack-sized table loads and stays small enough to query`() {
        val rows = 1_081_860
        val lines = Sequence {
            object : Iterator<String> {
                private var i = 0
                override fun hasNext() = i < rows
                override fun next(): String {
                    if (i >= rows) throw NoSuchElementException()
                    i++
                    return "reading$i\t漢字$i\t${i % 1000}"
                }
            }
        }

        // Measured against the heap as it stood before the parse: the test JVM
        // is shared with every other :app test class (no forkEvery), and what
        // they leave in statics is not this table's. Read whole, the heap grew
        // with the suite past the budget while the table stayed ~70 MB.
        val runtime = Runtime.getRuntime()
        System.gc()
        val before = runtime.totalMemory() - runtime.freeMemory()
        val d = ConversionDictionary.parse(lines)
        System.gc()
        val retainedMb = (runtime.totalMemory() - runtime.freeMemory() - before) / (1024 * 1024)

        assertFalse(d.isEmpty)
        assertEquals(listOf("漢字1"), d.exact("reading1"))
        assertEquals(listOf("漢字$rows"), d.exact("reading$rows"))
        assertEquals(listOf("漢字540930"), d.exact("reading540930"))
        assertEquals(emptyList<String>(), d.exact("reading${rows + 1}"))
        // ~47 MB of text and ~22 MB of row arrays; the old layout needed >160 MB.
        assertTrue("retained ${retainedMb}MB for $rows rows", retainedMb < 150)
    }
}
