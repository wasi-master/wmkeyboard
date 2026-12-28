package com.wasimaster.wmkeyboard.core.input.composer

import java.util.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** [CodeTableDictionary]'s packed rows against the same table kept as a plain list. */
class CodeTableDictionaryTest {

    private class Row(val code: String, val word: String, val freq: Int)

    /** A row a line, codes and words repeated often, some words of two units or two characters. */
    private val rows: List<Row> = Random(7).let { random ->
        List(3_000) {
            Row(
                code = List(1 + random.nextInt(4)) { "abcde"[random.nextInt(5)] }.joinToString(""),
                word = when (random.nextInt(4)) {
                    0 -> String(Character.toChars(0x20000 + random.nextInt(200)))
                    1 -> "中${'一' + random.nextInt(200)}"
                    else -> ('一' + random.nextInt(900)).toString()
                },
                freq = random.nextInt(50),
            )
        }
    }

    private val dict = CodeTableDictionary.parse(rows.asSequence().map { "${it.code}\t${it.word}\t${it.freq}" })
    private val sorted = rows.sortedBy { it.code }

    private fun ranked(hits: List<Row>, limit: Int, exact: (Row) -> Boolean = { false }): List<String> =
        hits.sortedWith(compareByDescending<Row> { exact(it) }.thenByDescending { it.freq }).map { it.word }.distinct().take(limit)

    @Test
    fun `every prefix offers the same words in the same order`() {
        val letters = ('a'..'f').map { it.toString() }
        for (prefix in letters + letters.flatMap { a -> letters.map { a + it } } + rows.map { it.code }.distinct()) {
            for (limit in listOf(0, 1, 24, 10_000)) {
                val wanted = ranked(sorted.filter { it.code.startsWith(prefix) }, limit) { it.code.length == prefix.length }
                assertEquals(prefix, wanted, dict.candidates(prefix, limit))
            }
        }
    }

    @Test
    fun `wildcards and first and last letters read the same rows`() {
        for (pattern in listOf(".", "..", "a.", ".b", "a.c", "..d.", "....", ".....")) {
            val shape = Regex(pattern.replace(".", "[a-e]") + ".*")
            val wanted = ranked(sorted.filter { shape.matches(it.code) }, 24) { it.code.length == pattern.length }
            assertEquals(pattern, wanted, dict.candidates(pattern))
        }
        for (first in 'a'..'f') for (last in 'a'..'f') {
            val wanted = ranked(sorted.filter { it.code.first() == first && it.code.last() == last }, 24)
            assertEquals("$first$last", wanted, dict.quickCandidates(first, last))
        }
    }

    @Test
    fun `a word is written with its first shortest code`() {
        for ((word, of) in sorted.groupBy { it.word }) assertEquals(word, of.minByOrNull { it.code.length }?.code, dict.codeOf(word))
        assertNull(dict.codeOf("A"))
        assertNull(CodeTableDictionary.EMPTY.codeOf("一"))
        assertTrue(CodeTableDictionary.EMPTY.isEmpty)
        assertTrue(CodeTableDictionary.EMPTY.candidates("a").isEmpty())
        assertTrue(CodeTableDictionary.EMPTY.quickCandidates('a', 'b').isEmpty())
    }
}
