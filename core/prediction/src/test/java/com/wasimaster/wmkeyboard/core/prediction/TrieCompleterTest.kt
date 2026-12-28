package com.wasimaster.wmkeyboard.core.prediction

import java.io.File
import java.util.PriorityQueue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The commonest words of a trie, against the walk that spelled every branch it opened. */
class TrieCompleterTest {

    private class Branch(val node: Int, val text: String, val priority: Int)

    /** The walk as it was: the same pushes, each carrying its whole prefix. */
    private fun spelledOut(walker: TrieWalker, prefix: String, limit: Int): List<Suggestion> {
        var node = walker.root
        for (ch in prefix) {
            node = walker.child(node, ch)
            if (node < 0) return emptyList()
        }
        val results = ArrayList<Suggestion>()
        val heap = PriorityQueue<Branch>(compareByDescending { it.priority })
        val children = ChildBuffer()
        heap.add(Branch(node, prefix, walker.maxSubtree(node)))
        while (heap.isNotEmpty() && results.size < limit) {
            val f = heap.poll() ?: break
            if (f.node < 0) {
                results.add(Suggestion(f.text, f.priority))
                continue
            }
            if (walker.isWord(f.node)) heap.add(Branch(-1, f.text, walker.frequency(f.node)))
            val count = walker.childrenInto(f.node, children)
            for (i in 0 until count) {
                heap.add(Branch(children.nodes[i], f.text + children.labels[i], walker.maxSubtree(children.nodes[i])))
            }
        }
        return results
    }

    private fun check(trie: PackedTrie, prefixes: List<String>, limits: List<Int>) {
        for (limit in limits) {
            assertEquals("top $limit", spelledOut(trie, "", limit), TrieCompleter.top(trie, limit))
            for (prefix in prefixes) {
                assertEquals("$prefix $limit", spelledOut(trie, prefix, limit), TrieCompleter.complete(trie, prefix, limit))
            }
        }
    }

    @Test fun tiesAndLettersOutsideTheBmpKeepTheirPlace() {
        // All alike, so only the order of the pushes decides; and Gothic and
        // Adlam letters, whose two halves must not change places.
        val words = listOf("a", "ab", "abc", "abd", "b", "ba", "c", "\uD800\uDF30\uD800\uDF31", "\uD800\uDF30", "\uD83A\uDD00a\uD83A\uDD01")
        val trie = PackedTrie.of(words.map { it to 7 })
        check(trie, listOf("a", "ab", "\uD800", "\uD800\uDF30", "\uD83A\uDD00", "x"), (1..12).toList())
        assertEquals(words.toSet(), TrieCompleter.top(trie, 100).mapTo(HashSet()) { it.word })
        val best = TrieCompleter.bestPerNextCodePoint(trie, "")
        assertEquals(setOf('a'.code, 'b'.code, 'c'.code, 0x10330, 0x1E900), best.keys)
        assertEquals("\uD83A\uDD00a\uD83A\uDD01", best.getValue(0x1E900).word)
    }

    @Test fun theBundledListsReadTheSame() {
        for (name in listOf("en.txt", "bn.txt")) {
            val entries = File("../../app/dictionaries-src/$name").readLines().filterNot { it.startsWith("#") }.mapNotNull { line ->
                val at = line.lastIndexOf(' ')
                line.substring(at + 1).toIntOrNull()?.let { line.substring(0, at) to it }
            }
            assertTrue(name, entries.size > 10_000)
            val letters = entries.mapTo(sortedSetOf()) { it.first.take(1) }
            check(PackedTrie.of(entries), letters.toList(), listOf(1, 5, 1500))
        }
    }
}
