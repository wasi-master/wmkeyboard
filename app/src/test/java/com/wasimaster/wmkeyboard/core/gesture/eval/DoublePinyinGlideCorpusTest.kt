// Runs on the JVM only, and its report is what it prints.
@file:Suppress("ForbiddenMethodCall")

package com.wasimaster.wmkeyboard.core.gesture.eval

import com.wasimaster.wmkeyboard.core.gesture.GesturePoint
import com.wasimaster.wmkeyboard.core.gesture.GlideBeam
import com.wasimaster.wmkeyboard.core.gesture.GlideKeyMap
import com.wasimaster.wmkeyboard.core.gesture.KeyCenter
import com.wasimaster.wmkeyboard.core.input.composer.CjkDictionaries
import com.wasimaster.wmkeyboard.core.input.composer.CompactPinyin
import com.wasimaster.wmkeyboard.core.input.composer.ConversionDictionary
import com.wasimaster.wmkeyboard.core.input.composer.DoublePinyin
import com.wasimaster.wmkeyboard.core.input.composer.DoublePinyinScheme
import com.wasimaster.wmkeyboard.core.input.composer.PinyinSyllables
import com.wasimaster.wmkeyboard.core.layout.LayoutFile
import com.wasimaster.wmkeyboard.ime.DoublePinyinSwipes
import java.io.File
import kotlin.math.exp
import kotlin.random.Random
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

/**
 * How well Double Pinyin swipes are read ([DoublePinyinSwipes]), from the real
 * pinyin pack: Xiaohe and Microsoft, on QWERTY and on the 14-key board, for
 * words of one to four syllables and phrases the pack does not list.
 *
 * A stroke counts as read when the keys it adds are the ones that were drawn.
 * Only the first reading is ever added, so that is what has floors; the first
 * five are printed beside it. The strokes are the glide suite's synthetic
 * ones, on its grid of square keys, so the numbers compare boards and schemes
 * and are no promise about a real finger. A code of one key twice and nothing
 * else (`aa`) is only a loop, which the suite does not draw: those are counted
 * and left out, as are words the scheme types with a key no swipe can cross.
 *
 * The pack is a download and not in the repository, so this is skipped on a
 * machine without it.
 */
class DoublePinyinGlideCorpusTest {

    private val data = File(System.getProperty("user.home"), "Work/wmkeyboard-data/cjk")
    private val syllableFile = File("src/main/assets/dictionaries/pinyin_syllables.txt")

    private class Word(val syllables: List<String>, val frequency: Int)

    /** [floors] are for listed words of one to four syllables at TYPICAL noise, whichever the scheme. */
    private class Board(val name: String, val groups: List<String>, val grid: GlideGrid, val floors: List<Double>)

    /** `-Dglide.strokes=200` for a steadier reading: at 100, a share moves about four points by chance. */
    private val strokes = System.getProperty("glide.strokes")?.toIntOrNull() ?: 100

    private lateinit var words: List<Word>
    private lateinit var phrases: List<List<String>>

    private val boards by lazy {
        listOf(
            Board("QWERTY", emptyList(), GlideGrid.of(layout("zh_pinyin")), QWERTY_FLOORS),
            Board("14-key", CompactPinyin.GROUPS, sharedKeyGrid(), SHARED_KEY_FLOORS),
        )
    }

    @Before
    fun load() {
        val pack = File(data, "pinyin_v2.tsv")
        val clauses = File(data, "eval/pinyin_eval.tsv")
        assumeTrue("pinyin pack not on this machine", listOf(pack, clauses, syllableFile).all { it.isFile })
        PinyinSyllables.valid = PinyinSyllables.parse(syllableFile.readText().lineSequence())
        val dict = pack.bufferedReader().useLines(ConversionDictionary::parse)
        CjkDictionaries.pinyin = dict
        words = (0 until dict.size).mapNotNull { row ->
            val syllables = PinyinSyllables.segment(dict.reading(row)).map { it.syllable }
            if (syllables.size == dict.word(row).length && syllables.all { it in PinyinSyllables.valid }) {
                Word(syllables, dict.frequency(row))
            } else {
                null
            }
        }
        phrases = clauses.readLines()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .map { it.split('\t') }
            .map { row -> PinyinSyllables.segment(row[0]).map { it.syllable } to row[2] }
            .filter { (syllables, text) -> syllables.size == text.length }
            .map { it.first }
    }

    @After
    fun tearDown() {
        PinyinSyllables.valid = emptySet()
        CjkDictionaries.pinyin = ConversionDictionary.EMPTY
    }

    @Test
    fun `Double Pinyin strokes are read as the keys they were drawn over`() {
        val failures = ArrayList<String>()
        for (scheme in listOf(DoublePinyinScheme.XIAOHE, DoublePinyinScheme.MICROSOFT)) {
            for (board in boards) failures += measure(scheme, board)
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    /** Prints [board]'s numbers under [scheme], and returns the cells below their floor. */
    private fun measure(scheme: DoublePinyinScheme, board: Board): List<String> {
        val table = DoublePinyin.tableFor(scheme)!!
        val plan = DoublePinyinSwipes.Plan(scheme, "", board.groups)
        val swipes = DoublePinyinSwipes.build(plan, CjkDictionaries.pinyin, PinyinSyllables.valid, table)
        val usual = DoublePinyin.keysOf(table, PinyinSyllables.valid)
        val keys = GlideKeyMap.of(keyCenters(board), KEY_WIDTH)
        fun code(syllables: List<String>): String? {
            val out = StringBuilder()
            for (syllable in syllables) {
                for (c in usual[syllable] ?: return null) {
                    out.append((if (c in 'a'..'z') plan.keyOf(c) else null) ?: return null)
                }
            }
            return out.toString()
        }

        val failures = ArrayList<String>()
        val millis = ArrayList<Double>()
        fun run(label: String, floor: Double, cases: List<Pair<String, List<GesturePoint>>>, skipped: Int) {
            var first = 0
            var five = 0
            for ((drawn, path) in cases) {
                val at = System.nanoTime()
                val read = swipes.readings(path, keys, KEY_WIDTH, GlideBeam.Tuning())
                millis += (System.nanoTime() - at) / NANOS_PER_MILLI
                val wanted = plan.presses(drawn)
                if (read.firstOrNull() == wanted) first++
                if (wanted in read.take(SHOWN)) five++
            }
            val share = 100.0 * first / cases.size.coerceAtLeast(1)
            println(
                "%-9s %-6s %-20s top-1 %5.1f%%  top-5 %5.1f%%  (%d strokes, %d not drawable)".format(
                    scheme, board.name, label, share, 100.0 * five / cases.size.coerceAtLeast(1), cases.size, skipped,
                ),
            )
            if (cases.isNotEmpty() && share < floor) failures += "$scheme ${board.name} $label: $share < $floor"
        }

        for (noise in listOf(SwipeCorpus.Noise.LIGHT, SwipeCorpus.Noise.TYPICAL, SwipeCorpus.Noise.SLOPPY)) {
            for (count in 1..MAX_SYLLABLES) {
                val corpus = SwipeCorpus(seed = SEED + count, keyWidth = KEY_WIDTH, grid = board.grid)
                val sampled = sample(words.filter { it.syllables.size == count }, SEED + count)
                var skipped = 0
                val cases = ArrayList<Pair<String, List<GesturePoint>>>()
                for (word in sampled) {
                    if (cases.size >= strokes) break
                    val drawn = code(word.syllables)
                    val path = drawn?.let { corpus.swipe(it, noise.profile) }
                    if (path == null) skipped++ else cases += drawn to path
                }
                val floor = if (noise == SwipeCorpus.Noise.TYPICAL) board.floors[count - 1] else 0.0
                run("$noise $count syllables", floor, cases, skipped)
            }
        }
        // What the pack does not list: the openings of real sentences. They
        // have no floors, and a board with shared keys never reads them.
        for (count in if (board.groups.isEmpty()) 2..MAX_SYLLABLES else IntRange.EMPTY) {
            val corpus = SwipeCorpus(seed = SEED * 2 + count, keyWidth = KEY_WIDTH, grid = board.grid)
            var skipped = 0
            val cases = ArrayList<Pair<String, List<GesturePoint>>>()
            for (phrase in phrases) {
                if (cases.size >= strokes) break
                if (phrase.size < count) continue
                val drawn = code(phrase.take(count))
                if (drawn != null && swipes.index.spells(drawn)) continue
                val path = drawn?.let { corpus.swipe(it, SwipeCorpus.Noise.TYPICAL.profile) }
                if (path == null) skipped++ else cases += drawn to path
            }
            run("TYPICAL unlisted $count", 0.0, cases, skipped)
        }
        millis.sort()
        println(
            "%-9s %-6s decode ms: median %.1f, 95%% %.1f, worst %.1f".format(
                scheme, board.name, millis[millis.size / 2], millis[millis.size * 95 / 100], millis.last(),
            ),
        )
        return failures
    }

    /** Words drawn by how often they are written, the pack's frequencies being on a log scale. */
    private fun sample(pool: List<Word>, seed: Long): Sequence<Word> {
        val upTo = DoubleArray(pool.size)
        var total = 0.0
        for (i in pool.indices) {
            total += exp(pool[i].frequency / LOG_SCALE)
            upTo[i] = total
        }
        val random = Random(seed)
        return generateSequence {
            val at = java.util.Arrays.binarySearch(upTo, random.nextDouble() * total)
            pool[minOf(if (at < 0) -at - 1 else at, pool.size - 1)]
        }.take(strokes * MAX_DRAWS)
    }

    private fun layout(name: String) =
        LayoutFile.decode(File("src/main/assets/layouts/$name.wmlayout.json").readText())!!.layout

    /** The grid places a key by its one-letter label, so the 14-key board's keys are labelled with their first letter. */
    private fun sharedKeyGrid(): GlideGrid {
        val spec = layout("zh_pinyin_14key")
        val layers = spec.layers.mapValues { (_, layer) ->
            layer.copy(
                rows = layer.rows.map { row ->
                    row.map { key ->
                        val letters = key.label.lowercase()
                        if (letters !in CompactPinyin.GROUPS) {
                            key
                        } else {
                            key.copy(label = letters.take(1), output = null, letters = null, longPress = emptyList())
                        }
                    }
                },
            )
        }
        return GlideGrid.of(spec.copy(layers = layers))
    }

    /** Every letter at its key's centre, as the keyboard hands them to a glide. */
    private fun keyCenters(board: Board): List<KeyCenter> {
        val placed = board.grid.keyCenters(KEY_WIDTH).filter { it.codePoint in 'a'.code..'z'.code }
        if (board.groups.isEmpty()) return placed
        return placed.flatMap { key ->
            board.groups.first { it[0].code == key.codePoint }.map { KeyCenter(it.code, key.x, key.y) }
        }
    }

    private companion object {
        const val KEY_WIDTH = 100f
        const val SEED = 7L
        const val SHOWN = 5

        // Six points under the lowest either scheme measured, at 100 strokes
        // and at 200 (2026-11-30). Lowest on QWERTY: 84, 85.5, 86 and 92.
        val QWERTY_FLOORS = listOf(78.0, 79.5, 80.0, 86.0)

        // Lowest on the 14-key board: 90, 70, 78 and 84. Two syllables are
        // its weak spot: four keys, and often another word's four beside them.
        val SHARED_KEY_FLOORS = listOf(84.0, 64.0, 72.0, 78.0)
        const val MAX_SYLLABLES = 4

        /** Draws a cell may spend on words that cannot be drawn. */
        const val MAX_DRAWS = 4

        /** The pack's frequency is 100 for each nat. */
        const val LOG_SCALE = 100.0

        const val NANOS_PER_MILLI = 1_000_000.0
    }
}
