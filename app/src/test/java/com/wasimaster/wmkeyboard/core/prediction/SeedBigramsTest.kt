package com.wasimaster.wmkeyboard.core.prediction

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The packed pairs against the lists a map of the file would hold. */
class SeedBigramsTest {

    private fun lists(text: String): Map<String, List<Pair<String, Int>>> =
        text.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
            .map { it.split(Regex("\\s+")) }
            .filter { it.size >= 2 }
            .groupBy(
                { row -> row[0].lowercase().let { if (it == SeedBigrams.SENTENCE_START_TOKEN) WordContext.SENTENCE_START else it } },
                { it[1] to (it.getOrNull(2)?.toIntOrNull() ?: 1) },
            )
            .mapValues { (_, list) -> list.sortedByDescending { it.second } }

    private fun assertSame(text: String) {
        val lists = lists(text)
        val seeds = SeedBigrams.load(text.byteInputStream())
        val nexts = lists.values.flatten().map { it.first }.toSet() + lists.keys + ""
        for (previous in lists.keys + nexts + "th" + "thee" + "\uFFFF") {
            val list = lists[previous].orEmpty()
            assertEquals(previous, list.map { it.first }, seeds.nextWords(previous))
            for (next in nexts) {
                val pair = list.firstOrNull { it.first == next }
                assertEquals("$previous $next", pair != null, seeds.follows(previous, next))
                assertEquals("$previous $next", pair?.second ?: 0, seeds.count(previous, next))
            }
        }
    }

    @Test
    fun everyBundledPairReadsAsTheFileHasIt() {
        val file = listOf(
            File("src/main/assets/dictionaries/en_bigrams.txt"),
            File("app/src/main/assets/dictionaries/en_bigrams.txt"),
        ).first { it.exists() }
        assertSame(file.readText())
    }

    @Test
    fun oddLinesReadAsTheyDid() {
        assertSame("# a comment\n\nTo\tthe  92\nto be 90\nto a 90\nalone\n<s> I 98\nto the 40\nmüsli ist x\nto go\n")
    }

    @Test
    fun theEmptyPairsKnowNothing() {
        assertTrue(SeedBigrams.EMPTY.nextWords("to").isEmpty())
        assertFalse(SeedBigrams.EMPTY.follows("", ""))
        assertEquals(0, SeedBigrams.EMPTY.count("to", "the"))
    }
}
