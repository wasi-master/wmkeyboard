package com.wasimaster.wmkeyboard.core.transliteration

import java.io.File
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The packed table the phonetic indexes keep their words in (#716): a file the
 * data repo writes has to answer exactly as the same table built in memory,
 * and the tier filter and the imported-list merge have to answer as one table
 * built over the words they stand for. Over the Hindi fold, which is pure
 * Kotlin.
 */
class PhoneticTableTest {

    private val words = listOf(
        "करना" to 900, "कम" to 800, "काम" to 700, "नहीं" to 5000, "है" to 9000,
        "हैं" to 4000, "में" to 8000, "मैं" to 3000, "मित्र" to 400, "और" to 9000,
        "हिंदी" to 500, "हिन्दी" to 400, "पता" to 900, "पत्ता" to 100,
    )
    private val inputs = listOf("karna", "kam", "kaam", "nahi", "hai", "mein", "mitra", "aur", "hindi", "pata", "patta", "k")

    private fun answers(index: PhoneticIndex): List<Any> =
        inputs.map { index.lookup(it) to index.matchStrength(it) } +
            words.map { index.frequencyOf(it.first) } + index.maxFrequency

    @Test fun aWrittenTableAnswersAsTheOneBuiltInMemory() {
        val file = File.createTempFile("phonetic", ".wmpi")
        try {
            file.outputStream().use { PhoneticTables.write("hi", words, it, sourceTag = "hi", sourceWords = words.size) }
            val mapped = PackedPhoneticTable.open(file)!!
            assertEquals("hi", mapped.sourceTag)
            assertEquals(words.size, mapped.sourceWords)
            assertTrue(PhoneticTables.fits("hi", mapped))
            assertEquals(answers(HindiPhoneticIndex(words)), answers(PhoneticTables.index("hi", mapped)))
        } finally {
            file.delete()
        }
    }

    @Test fun aCutShortFileReadsAsAbsent() {
        val file = File.createTempFile("phonetic", ".wmpi")
        try {
            file.outputStream().use { PhoneticTables.write("hi", words, it, sourceTag = "hi", sourceWords = words.size) }
            file.writeBytes(file.readBytes().copyOf(file.length().toInt() - 8))
            assertNull(PackedPhoneticTable.open(file))
        } finally {
            file.delete()
        }
    }

    @Test fun aSmallerTierFilteredOutOfTheWholeListAnswersAsItsOwnTable() {
        val tier = words.filter { it.second >= 800 }
        val kept = tier.map { it.first }.toSet()
        val filtered = PhoneticTable.filter(PhoneticTables.build("hi", words)) { it in kept }
        assertEquals(answers(HindiPhoneticIndex(tier)), answers(PhoneticTables.index("hi", filtered)))
    }

    @Test fun importedWordsOnTopAnswerAsOneTableOverBoth() {
        val imported = listOf("कम" to 9500, "किताब" to 300, "करना" to 50)
        val combined = PhoneticTable.combine(listOf(PhoneticTables.build("hi", words), PhoneticTables.build("hi", imported)))
        assertEquals(answers(HindiPhoneticIndex(words + imported)), answers(PhoneticTables.index("hi", combined)))
    }

    private val bangla = listOf(
        "আমি" to 9000, "আম" to 1500, "আমার" to 7000, "আমরা" to 5000, "আছি" to 6900, "আসি" to 2300,
        "তাকে" to 4850, "থাকে" to 1750, "কথা" to 286, "কথাও" to 993, "ভালো" to 6500, "ভাল" to 1900,
    )

    /** Bangla's index also walks the table's words: Khipro's completions and desktop Avro's search. */
    private fun banglaAnswers(index: PhoneticIndex): List<Any> {
        val words = index.sortedWords!!
        return listOf("ami", "amar", "asi", "thake", "kotha", "kothao", "valo").map { index.lookup(it) to index.matchStrength(it) } +
            listOf("আ", "আম", "ক", "ভ").map { index.completions(it, 3) } +
            (0 until words.size).map { words.word(it) to words.rank(it) } +
            bangla.map { index.frequencyOf(it.first) } + index.maxFrequency
    }

    @Test fun banglaWrittenFilteredAndCombinedAnswerAsOneTable() {
        val file = File.createTempFile("phonetic", ".wmpi")
        try {
            file.outputStream().use { PhoneticTables.write("bn", bangla, it, sourceTag = "bn", sourceWords = bangla.size) }
            val mapped = PackedPhoneticTable.open(file)!!
            assertTrue(PhoneticTables.fits("bn", mapped))
            assertEquals(banglaAnswers(BengaliPhoneticIndex(bangla)), banglaAnswers(PhoneticTables.index("bn", mapped)))
            val tier = bangla.filter { it.second >= 2000 }
            val kept = tier.map { it.first }.toSet()
            assertEquals(
                banglaAnswers(BengaliPhoneticIndex(tier)),
                banglaAnswers(BengaliPhoneticIndex(PhoneticTable.filter(mapped) { it in kept })),
            )
            // An imported word already listed is one word, at its higher frequency.
            val imported = listOf("আমি" to 100, "আমড়া" to 400, "কথাও" to 5000)
            val merged = (bangla + imported).groupBy { it.first }.map { (word, rows) -> word to rows.maxOf { it.second } }
            val combined = BengaliPhoneticIndex(PhoneticTable.combine(listOf(mapped, PhoneticTables.build("bn", imported))))
            assertEquals(banglaAnswers(BengaliPhoneticIndex(merged)).drop(7), banglaAnswers(combined).drop(7))
        } finally {
            file.delete()
        }
    }

    /** A list folded on the phone, written to a file by its own [PackedPhoneticTable.write] and mapped back. */
    private fun mapped(languageId: String, entries: List<Pair<String, Int>>, use: (PackedPhoneticTable) -> Unit) {
        val file = File.createTempFile("phonetic", ".wmpi")
        try {
            val table = PhoneticTables.build(languageId, entries, "1:2:3", entries.size)
            file.outputStream().use(table::write)
            use(PackedPhoneticTable.open(file)!!)
        } finally {
            file.delete()
        }
    }

    private fun assertSameTable(heap: PhoneticTable, mapped: PhoneticTable, keys: List<String>, entries: List<Pair<String, Int>>) {
        fun rows(table: PhoneticTable) = keys.map { key -> table.rows(key).map { listOf(it.word, it.frequency, it.detail, it.flags) } }
        assertEquals(rows(heap), rows(mapped))
        assertEquals(entries.map { heap.frequencyOf(it.first) }, entries.map { mapped.frequencyOf(it.first) })
        assertEquals(heap.maxFrequency to heap.minFrequency, mapped.maxFrequency to mapped.minFrequency)
        val prefixes = entries.flatMap { (word, _) -> (1..3).map { word.take(it) } }.distinct()
        assertEquals(prefixes.map { heap.words.startingWith(it, 3) }, prefixes.map { mapped.words.startingWith(it, 3) })
    }

    @Test fun greekKeptInAFileAnswersAsTheIndexInMemory() {
        val greek = listOf("καλημέρα" to 900, "καλή" to 700, "καλοί" to 700, "κάλλος" to 40, "θέλω" to 500, "ξέρω" to 500, "και" to 9000)
        val typed = listOf("kalimera", "kalhmera", "kali", "thelo", "8elw", "xero", "kserw", "ke", "kai", "zzz")
        mapped("el", greek) { table ->
            assertTrue(PhoneticTables.fits("el", table))
            assertEquals("1:2:3", table.sourceTag)
            assertEquals(greek.size, table.sourceWords)
            val inMemory = GreekPhoneticIndex(greek)
            val kept = PhoneticTables.index("el", table)
            assertEquals(typed.map { inMemory.lookup(it) }, typed.map { kept.lookup(it) })
            assertEquals(listOf("καλή", "καλοί"), kept.lookup("kali"))
            assertSameTable(GreekPhoneticIndex.table(greek), table, listOf("kalimera", "kali", "kalos", "8elo", "3ero", "ke", ""), greek)
        }
    }

    @Test fun aMinorLanguageKeptInAFileAnswersAsTheTableInMemory() {
        val pashto = listOf("ښار" to 800, "شار" to 900, "پښتو" to 1200, "زه" to 3000, "کور" to 700, "ګور" to 700)
        val typed = listOf("shar", "xar", "shaar", "pashto", "pashtu", "paxto", "za", "kor", "gor", "zzz")
        mapped("ps", pashto) { table ->
            assertTrue(PhoneticTables.fits("ps", table))
            val inMemory = PhoneticTables.build("ps", pashto)
            fun found(from: PhoneticTable): List<Pair<List<String>, Int>> {
                val index = PhoneticTables.index("ps", from)
                return typed.map { index.lookup(it) to index.matchStrength(it) }
            }
            assertEquals(found(inMemory), found(table))
            assertEquals(listOf("شار", "ښار"), found(table)[0].first)
            assertSameTable(inMemory, table, emptyList(), pashto)
        }
    }

    /** Words in a few letters, so that prefixes are shared by many, most of them at one of a few counts. */
    private fun crowded(count: Int, seed: Int): List<Pair<String, Int>> {
        val random = Random(seed)
        val seen = LinkedHashMap<String, Int>()
        while (seen.size < count) {
            val word = String(CharArray(random.nextInt(1, 8)) { "कखगमर"[random.nextInt(5)] })
            seen.putIfAbsent(word, random.nextInt(1, 12) * 100)
        }
        return seen.toList()
    }

    /** The completions as [words]' own list has them, by walking it: what they are read off everywhere else. */
    private fun assertCompletions(table: PhoneticTable) {
        val words = table.words
        assertSame(words, table.words)
        val letters = "कखगमर".map { it.toString() }
        val two = letters.flatMap { a -> letters.map { a + it } }
        val prefixes = letters + two + two.flatMap { a -> letters.map { a + it } } + listOf("", "प", "कप", "\uFFFF")
        val asked = prefixes.flatMap { prefix -> listOf(0, 1, 3, 24).map { prefix to it } }
        // Asked first: after the list has been worked out it could be answering from that.
        val answered = asked.map { (prefix, limit) -> words.startingWith(prefix, limit) }
        assertEquals(asked.map { (prefix, limit) -> PhoneticIndex.completionsIn(words, prefix, limit) }, answered)
        val listed = (0 until words.size).map { words.word(it) to words.rank(it) }
        val sorted = asked.map { (prefix, limit) ->
            listed.filter { prefix.isNotEmpty() && it.first.startsWith(prefix) }
                .sortedWith(compareBy({ it.second }, { it.first })).take(limit).map { it.first }
        }
        assertEquals(sorted, answered)
    }

    @Test fun completionsOfAFilteredOrCombinedTableAreThoseOfItsWordList() {
        val all = crowded(4000, seed = 1)
        val table = PhoneticTables.build("hi", all)
        val own = PhoneticTables.build("hi", crowded(600, seed = 2))
        val filters = listOf<(String) -> Boolean>(
            { true },
            { it.hashCode() % 3 != 0 },
            // Leaves some prefixes a word or two, and some none.
            { it.length > 5 && !it.startsWith("कख") && it.hashCode() % 11 == 0 },
            { false },
        )
        assertCompletions(table)
        for (keep in filters) {
            assertCompletions(PhoneticTable.filter(table, keep))
            assertCompletions(PhoneticTable.combine(listOf(PhoneticTable.filter(table, keep), own)))
            assertCompletions(PhoneticTable.filter(PhoneticTable.combine(listOf(table, own)), keep))
        }
        assertCompletions(PhoneticTable.combine(listOf(own, table)))
    }

    @Test fun completionsAskAboutAFewWordsAndNotTheList() {
        var asked = 0
        val filtered = PhoneticTable.filter(PhoneticTables.build("hi", crowded(4000, seed = 3))) {
            asked++
            true
        }
        val index = PhoneticTables.index("hi", filtered)
        assertEquals(24, index.completions("क", 24).size)
        assertTrue("$asked", asked in 24..200)
        // Read whole, the list is worked out once and stays the same object.
        asked = 0
        assertEquals(4000, index.sortedWords!!.size)
        assertSame(index.sortedWords, filtered.words)
        assertEquals(4000, asked)
    }

    @Test fun anEmptyTableIsEmpty() {
        assertTrue(PhoneticTables.index("hi", PhoneticTables.build("hi", emptyList())).isEmpty)
        assertTrue(PhoneticTable.combine(emptyList()).isEmpty)
    }
}
