package com.wasimaster.wmkeyboard.core.prediction

import com.wasimaster.wmkeyboard.core.engine.NativeEngine
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * `NativeEngine.releasePages`, called while the keyboard is hidden: a word
 * list and an n-gram pack answer the same after it, on both sides of the
 * bridge ([MappedTrie] maps its file in Kotlin and in Rust), and a list built
 * in memory, whose bytes no file backs, is not touched.
 */
class ReleasePagesTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val entries: List<Pair<String, Int>> by lazy {
        val source = listOf(File("dictionaries-src/en.txt"), File("app/dictionaries-src/en.txt")).first { it.exists() }
        source.inputStream().use { DictionaryLoader.loadEntries(it) }
    }

    private val packed: PackedTrie by lazy { PackedTrie.of(entries) }

    private fun mapped(): MappedTrie {
        val file = tmp.newFile("en.wmdict")
        file.outputStream().use { PackedTrieCodec.write(packed, it) }
        return MappedTrie.open(file) ?: error("MappedTrie rejected the codec's output")
    }

    /** Every node's children and frequency, read by Kotlin through the walker. */
    private fun walk(trie: TrieWalker): Long {
        var hash = 17L
        val buffer = ChildBuffer()
        val stack = ArrayDeque(listOf(0))
        while (stack.isNotEmpty()) {
            val node = stack.removeLast()
            hash = hash * 31 + trie.frequency(node) * 7L + trie.maxSubtree(node)
            val count = trie.childrenInto(node, buffer)
            for (i in 0 until count) {
                hash = hash * 31 + buffer.labels[i].code
                stack.addLast(buffer.nodes[i])
            }
        }
        return hash
    }

    private fun completions(source: WordSource): List<List<Suggestion>> =
        listOf("a", "th", "con", "wor", "q", "zz").map { source.complete(it, 25) }

    @Test
    fun aWordListReadsTheSameAfterItsPagesAreReleased() {
        val trie = mapped()
        val walked = walk(trie)
        val listed = trie.entries()
        val completed = completions(trie)
        val inMemory = completions(packed)
        repeat(2) {
            NativeEngine.releasePages()
            assertEquals(walked, walk(trie))
            assertEquals(listed, trie.entries())
            assertEquals(completed, completions(trie))
            assertEquals(inMemory, completions(packed))
        }
    }

    @Test
    fun anNgramPackReadsTheSameAfterItsPagesAreReleased() {
        val words = entries.take(400).map { it.first }
        val builder = NgramPackBuilder()
        for (i in 0 until words.size - 2) {
            builder.addBigram(words[i], words[i + 1], 10 + i)
            builder.addBigram(words[i], words[i + 2], 5 + i)
            builder.addTrigram(words[i], words[i + 1], words[i + 2], 3 + i)
        }
        val file = tmp.newFile("en.wmng")
        file.outputStream().use { NgramPackCodec.write(builder.build(), it) }
        val pack = MappedNgramPack.open(file) ?: error("MappedNgramPack rejected the codec's output")
        fun read() = (0 until words.size - 1).map { i ->
            Triple(pack.nextWords(words[i], 5), pack.nextWordsAfter(words[i], words[i + 1], 5), pack.bigramCount(words[i], words[i + 1]))
        }
        val before = read()
        assertTrue(before.any { it.second.isNotEmpty() })
        NativeEngine.releasePages()
        assertEquals(before, read())
    }

    @Test
    fun aListIsReadWhileAnotherThreadReleases() {
        val trie = mapped()
        val walked = walk(trie)
        val done = AtomicBoolean()
        val releaser = thread { while (!done.get()) NativeEngine.releasePages() }
        try {
            repeat(10) { assertEquals(walked, walk(trie)) }
        } finally {
            done.set(true)
            releaser.join()
        }
    }
}
