package com.wasimaster.wmkeyboard.core.gesture

import com.wasimaster.wmkeyboard.core.prediction.ChildBuffer
import com.wasimaster.wmkeyboard.core.prediction.MappedTrie
import com.wasimaster.wmkeyboard.core.prediction.SpellingMap
import com.wasimaster.wmkeyboard.core.prediction.TrieWalker
import com.wasimaster.wmkeyboard.core.transliteration.BengaliPhoneticIndex
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Bangla's shipped spellings, swiped from a mapped file: the same trie as the one in memory, and never an old one. */
class BengaliGlideFileTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val file get() = File(folder.root, "bn_spellings.wmdict")

    private fun asset(name: String) = File("src/main/assets/dictionaries/$name").inputStream()

    private val spellings = asset("en_bn.tsv").use { en ->
        asset("bn_rom.tsv").use { rom -> SpellingMap.load(en, rom, loanwordStreams = 1) }
    }

    private val bundled = File("dictionaries-src/bn.txt").readLines().filterNot { it.startsWith("#") }.mapNotNull { line ->
        val at = line.lastIndexOf(' ')
        line.substring(at + 1).toIntOrNull()?.let { line.substring(0, at) to it }
    }

    private val index = BengaliPhoneticIndex(BengaliPhoneticIndex.withBundledRanking(bundled) { bundled })

    private fun romanized(file: File?, frequencyOf: (String) -> Int = index::frequencyOf) =
        RomanizedIndex.of(spellings, index, file = file, nativeFrequency = frequencyOf)

    /** The shipped spellings' trie, which comes before the downloaded list's. */
    private fun walker(romanized: RomanizedIndex): TrieWalker = romanized.walkSources().first().walker

    private fun assertSameNodes(expected: TrieWalker, actual: TrieWalker) {
        val todo = ArrayDeque(listOf(expected.root))
        val a = ChildBuffer()
        val b = ChildBuffer()
        while (todo.isNotEmpty()) {
            val node = todo.removeFirst()
            assertEquals(expected.isWord(node), actual.isWord(node))
            assertEquals(expected.frequency(node), actual.frequency(node))
            assertEquals(expected.maxSubtree(node), actual.maxSubtree(node))
            val count = expected.childrenInto(node, a)
            assertEquals(count, actual.childrenInto(node, b))
            for (i in 0 until count) {
                assertEquals(a.labels[i], b.labels[i])
                assertEquals(a.nodes[i], b.nodes[i])
                todo += a.nodes[i]
            }
        }
    }

    @Test
    fun `the file answers as the trie in memory did`() {
        val heap = romanized(null)
        val saved = romanized(file)
        val written = file.lastModified()
        val kept = romanized(file)
        assertEquals(written, file.lastModified())
        for (mapped in listOf(saved, kept)) {
            assertTrue(walker(mapped) is MappedTrie)
            assertSameNodes(walker(heap), walker(mapped))
            assertEquals(heap.alphabet, mapped.alphabet)
            for (spelling in spellings.spellings) {
                for (typed in listOf(spelling, spelling.dropLast(1), spelling + "x")) {
                    assertEquals(typed, heap.spells(typed), mapped.spells(typed))
                    assertEquals(typed, heap.spellingEvidence(typed), mapped.spellingEvidence(typed))
                }
                assertEquals(spelling, heap.readingsOf(spelling), mapped.readingsOf(spelling))
            }
        }
    }

    @Test
    fun `another word list's frequencies are never read from it`() {
        romanized(file)
        // As after a list is downloaded, imported or deleted: one word's count moves.
        val word = spellings.lookup("amar").first()
        val moved = { form: String -> if (form == word) index.frequencyOf(form) + 1000 else index.frequencyOf(form) }
        assertSameNodes(walker(romanized(null, moved)), walker(romanized(file, moved)))
        assertSameNodes(walker(romanized(null)), walker(romanized(file)))
    }

    @Test
    fun `a damaged file is made again and an unwritable one done without`() {
        romanized(file)
        file.writeBytes(file.readBytes().let { it.copyOf(it.size / 2) })
        assertSameNodes(walker(romanized(null)), walker(romanized(file)))
        val nowhere = File(folder.root, "gone/bn_spellings.wmdict")
        assertSameNodes(walker(romanized(null)), walker(romanized(nowhere)))
        assertFalse(nowhere.exists())
        // No spelling map: nothing to swipe, and no file for it.
        val none = File(folder.root, "none.wmdict")
        assertTrue(RomanizedIndex.of(SpellingMap.EMPTY, index, file = none, nativeFrequency = index::frequencyOf).isEmpty)
        assertFalse(none.exists())
    }
}
