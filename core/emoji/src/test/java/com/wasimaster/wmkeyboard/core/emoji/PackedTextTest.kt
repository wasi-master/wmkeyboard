package com.wasimaster.wmkeyboard.core.emoji

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.random.Random

class PackedTextTest {

    /** Few letters, so words share long beginnings, and one of every UTF-8 length. */
    private fun word(random: Random): String =
        buildString { repeat(random.nextInt(1, 9)) { append(listOf("a", "b", "é", "হ", "\uFFFD", "😀", "🇧")[random.nextInt(7)]) } }

    @Test fun wordsOfAnyScriptAreFoundWithTheirNumbers() {
        val random = Random(7)
        // Around the block size, where an off-by-one would lose a word.
        for (count in listOf(0, 1, 15, 16, 17, 32, 33, 500)) {
            val words = HashMap<String, IntArray>()
            while (words.size < count) {
                words[word(random)] = IntArray(random.nextInt(4)) { random.nextInt(100_000) }
            }
            val packed = PackedWords.of(words)
            assertEquals(count, packed.size)
            for ((word, numbers) in words) assertArrayEquals(word, numbers, packed.find(word))
            repeat(500) {
                val query = word(random)
                if (query !in words) assertNull(query, packed.find(query))
                val found = HashMap<String, List<Int>>()
                packed.forEachWithPrefix(query) { word, numbers -> found[word] = numbers.toList() }
                assertEquals(query, words.filterKeys { it.startsWith(query) }.mapValues { it.value.toList() }, found)
            }
        }
    }

    @Test fun aWordLongerThanTheReadersFirstRoomSurvives() {
        val long = "flag: " + "saint ".repeat(40)
        val packed = PackedWords.of(mapOf(long to intArrayOf(300), long + "x" to intArrayOf(1), "a" to IntArray(0)))
        assertArrayEquals(intArrayOf(300), packed.find(long))
        assertArrayEquals(intArrayOf(1), packed.find(long + "x"))
    }

    @Test fun sortedStringsAreFoundWhateverOrderTheyCameIn() {
        val strings = listOf("😀", "b", "\uFFFD", "", "ab", "a")
        val packed = PackedStrings.ofSorted(strings)
        for (string in strings) assertEquals(string, packed[packed.indexOf(string)])
        assertEquals(-1, packed.indexOf("c"))
        assertEquals(strings, PackedStrings.of(strings).toList())
    }
}
