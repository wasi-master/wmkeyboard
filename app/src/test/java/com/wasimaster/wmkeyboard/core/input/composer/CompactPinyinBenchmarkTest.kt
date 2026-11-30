package com.wasimaster.wmkeyboard.core.input.composer

import java.io.File
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

/**
 * How often the 14-key board converts real sentences right, with every press
 * standing for both of its key's letters: [PinyinBenchmarkTest]'s clauses, the
 * same two scores.
 *
 * Measured on 2026-11-30 over all 3,000 clauses, word pairs v1. Clauses exact
 * and characters right, beside the same clauses with every letter known:
 *  - full pinyin: 41.6% and 75.7% (QWERTY 54.2% and 83.7%);
 *  - Xiaohe: 33.3% and 69.1%, Microsoft: 34.2% and 70.0% (QWERTY 52.9% and
 *    83.0% for either).
 *
 * The pack's common words are the first candidate 87%, 96% and 99.7% of the
 * time at two, three and four characters, and by their initials alone among
 * the first twelve 60%, 86% and 97% of the time. A single character is there
 * 85% of the time, 93% on QWERTY.
 *
 * Host-only data, so this is skipped wherever the data repo is not checked
 * out beside the app. `-Dpinyin.limit=N` scores the first N clauses.
 */
class CompactPinyinBenchmarkTest {

    private val data = File(System.getProperty("user.home"), "Work/wmkeyboard-data/cjk")
    private val assets = File("src/main/assets/dictionaries")

    private class Row(val pinyin: String, val hanzi: String)

    private lateinit var rows: List<Row>

    @Before
    fun load() {
        val eval = File(data, "eval/pinyin_eval.tsv")
        val pack = File(data, "pinyin_v2.tsv")
        val pairs = File(data, "pinyin_ngrams.tsv")
        val syllables = File(assets, "pinyin_syllables.txt")
        assumeTrue("eval set not on this machine", listOf(eval, pack, pairs, syllables).all { it.isFile })
        PinyinSyllables.valid = PinyinSyllables.parse(syllables.readText().lineSequence())
        Jianpin.index = Jianpin.build(PinyinSyllables.valid)
        CjkDictionaries.pinyin = pack.bufferedReader().useLines(ConversionDictionary::parse)
        CjkDictionaries.pinyinNgrams = pairs.bufferedReader().useLines(CjkNgrams::parse)
        HanLevels.table = HanLevels.parse(File(assets, "han_levels.txt").readText().lineSequence())
        CjkLearning.store = null
        CjkContext.before = ""
        CjkConfig.jianpin = true
        CjkConfig.fuzzyPinyin = false
        CjkConfig.doublePinyin = DoublePinyinScheme.OFF
        CjkConfig.traditionalOutput = false
        rows = eval.readLines()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .map { it.split('\t') }
            .filter { it.size >= 3 }
            .map { Row(it[0], it[2]) }
            .take(System.getProperty("pinyin.limit")?.toIntOrNull() ?: Int.MAX_VALUE)
    }

    @After
    fun reset() {
        CjkDictionaries.pinyin = ConversionDictionary.EMPTY
        CjkDictionaries.pinyinNgrams = CjkNgrams.EMPTY
        HanLevels.table = HanLevels.EMPTY
        PinyinSyllables.valid = emptySet()
        Jianpin.index = Jianpin.EMPTY
        CjkConfig.doublePinyin = DoublePinyinScheme.OFF
    }

    /** What pressing space until nothing is left commits for [buffer]. */
    private fun flush(buffer: String): String {
        val out = StringBuilder()
        var rest = buffer
        while (rest.isNotEmpty()) {
            out.append(CompactPinyinComposer.candidates(rest).firstOrNull() ?: break)
            rest = rest.substring(CompactPinyinComposer.consumedForIndex(rest, 0).coerceIn(1, rest.length))
        }
        return out.toString()
    }

    private fun editDistance(a: String, b: String): Int {
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1)
            cur[0] = i
            for (j in 1..b.length) {
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            }
            prev = cur
        }
        return prev[b.length]
    }

    /** Clauses exact and characters right, over the rows [keys] can type. */
    private fun score(name: String, keys: (Row) -> String?): Pair<Double, Double> {
        var count = 0
        var exact = 0
        var chars = 0.0
        for (row in rows) {
            val buffer = CompactPinyin.taps(keys(row) ?: continue)
            count++
            if (CompactPinyinComposer.candidates(buffer).firstOrNull() == row.hanzi) exact++
            chars += (1.0 - editDistance(flush(buffer), row.hanzi).toDouble() / row.hanzi.length).coerceAtLeast(0.0)
        }
        assertTrue("$name typed nothing", count > 0)
        val scores = exact.toDouble() / count to chars / count
        println("14-key %s: clauses %.3f  characters %.3f  (n=%d)".format(name, scores.first, scores.second, count))
        return scores
    }

    /** [row]'s clause in [table]'s keys, or null when a syllable has none or the split is not one to a character. */
    private fun schemeKeys(row: Row, table: DoublePinyin.Table): String? {
        val syllables = PinyinSyllables.segment(row.pinyin).map { it.syllable }
        val keys = DoublePinyin.keysOf(table, PinyinSyllables.valid)
        if (syllables.size != row.hanzi.length || syllables.any { it !in keys }) return null
        return syllables.joinToString("") { keys.getValue(it) }
    }

    @Test
    fun `held-out sentences convert from undecided letters`() {
        val (clauses, characters) = score("full pinyin") { it.pinyin }
        for (scheme in listOf(DoublePinyinScheme.XIAOHE, DoublePinyinScheme.MICROSOFT)) {
            CjkConfig.doublePinyin = scheme
            val table = checkNotNull(DoublePinyin.tableFor(scheme))
            val (exact, right) = score(scheme.name) { schemeKeys(it, table) }
            assertTrue("$scheme: clauses $exact", exact > 0.30)
            assertTrue("$scheme: characters $right", right > 0.66)
        }
        assertTrue("full pinyin: clauses $clauses", clauses > 0.38)
        assertTrue("full pinyin: characters $characters", characters > 0.72)
    }
}
