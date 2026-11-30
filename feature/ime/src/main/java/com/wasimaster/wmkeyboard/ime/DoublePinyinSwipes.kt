package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.gesture.GesturePoint
import com.wasimaster.wmkeyboard.core.gesture.GlideBeam
import com.wasimaster.wmkeyboard.core.gesture.GlideKeyMap
import com.wasimaster.wmkeyboard.core.gesture.GlideOverhang
import com.wasimaster.wmkeyboard.core.gesture.GlideWorkspace
import com.wasimaster.wmkeyboard.core.gesture.RomanizedIndex
import com.wasimaster.wmkeyboard.core.input.composer.CjkDictionaries
import com.wasimaster.wmkeyboard.core.input.composer.CompactPinyin
import com.wasimaster.wmkeyboard.core.input.composer.ConversionDictionary
import com.wasimaster.wmkeyboard.core.input.composer.DoublePinyin
import com.wasimaster.wmkeyboard.core.input.composer.DoublePinyinGlide
import com.wasimaster.wmkeyboard.core.input.composer.DoublePinyinScheme
import com.wasimaster.wmkeyboard.core.input.composer.PinyinSyllables
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.layout.KeyboardLayout
import com.wasimaster.wmkeyboard.core.layout.letterSet
import com.wasimaster.wmkeyboard.core.prediction.PackedTrie

/**
 * Reads swipes over a Double Pinyin board: the finger passes the two keys of
 * each syllable, and the stroke becomes the keys a tap on each would have
 * added to the reading. Built for one scheme and one set of keys ([Plan]), and
 * read with nothing else ([fits]).
 *
 * It asks [GlideBeam] itself, on the weights the engine decodes with, rather
 * than through the engine. What the engine does to a decoded word is for words:
 * a code that happens to spell a blocked or capitalised English word is neither.
 */
class DoublePinyinSwipes private constructor(
    private val plan: Plan,
    private val dictionary: ConversionDictionary,
    private val syllables: Set<String>,
    private val table: DoublePinyin.Table,
    /** The codes, for the engine's coverage question too. */
    val index: RomanizedIndex,
) {

    /**
     * What a swipe's keys mean: the [scheme], the [custom] one's text, and the
     * letters on each key of a board whose keys share them. [groups] is empty
     * where every letter has its own key.
     */
    data class Plan(val scheme: DoublePinyinScheme, val custom: String, val groups: List<String>) {

        /** The letter that names [letter]'s key, or null when no key has it. A key of its own comes first. */
        fun keyOf(letter: Char): Char? =
            if (groups.isEmpty()) letter else (groups.firstOrNull { it == letter.toString() } ?: groups.firstOrNull { letter in it })?.first()

        /** What tapping the keys named by [code] adds to the reading. */
        fun presses(code: String): String =
            code.map { key -> CompactPinyin.tap(key.toString(), groups.firstOrNull { it.first() == key }) }.joinToString("")
    }

    private val workspace = GlideWorkspace()

    /** Whether this still reads [plan], from the table, the syllables and the scheme now in use. */
    fun fits(plan: Plan): Boolean =
        this.plan == plan && dictionary === CjkDictionaries.pinyin && syllables === PinyinSyllables.valid &&
            table == DoublePinyin.tableFor(plan.scheme)

    /**
     * What [points] may add to the reading, the likeliest first, or nothing
     * when no word's keys explain it. [tuning] is the weights in force; see
     * [GlideBeam.decode] for the rest. One call at a time, off the main thread.
     */
    @Suppress("LongParameterList")
    fun readings(
        points: List<GesturePoint>,
        keys: GlideKeyMap,
        keyWidth: Float,
        tuning: GlideBeam.Tuning,
        openHead: Int = 0,
        openTail: Int = 0,
    ): List<String> = GlideBeam(weights(tuning)).decode(
        path = GlideOverhang.fold(points, keys, keyWidth),
        keys = keys,
        keyWidth = keyWidth,
        sources = index.walkSources(),
        ws = workspace,
        limit = GlideBeam.RESULT_K,
        openHead = openHead,
        openTail = openTail,
    ).map { plan.presses(it.word) }

    /**
     * [tuning] with the language's own joining replaced. Two listed words may
     * be drawn as one stroke where every letter has its own key, which reads
     * some of the phrases no list holds. On shared keys most of those still
     * came out wrong and listed words read worse, so only listed words are read.
     */
    private fun weights(tuning: GlideBeam.Tuning): GlideBeam.Tuning =
        if (plan.groups.any { it.length > 1 }) {
            tuning.copy(joinCost = Double.POSITIVE_INFINITY)
        } else {
            tuning.copy(joinCost = JOIN_COST, joinMinPart = KEYS_PER_SYLLABLE, joinPartPenalty = 0.0)
        }

    companion object {

        /**
         * Nats a join costs. Cheaper reads more unlisted phrases and more
         * listed words of three and four syllables wrong; at 4 and above few
         * phrases come first. `DoublePinyinGlideCorpusTest` measures it.
         */
        private const val JOIN_COST = 2.5

        /** Any listed word can be part of a join, one syllable included. */
        private const val KEYS_PER_SYLLABLE = 2

        private const val LETTERS = "abcdefghijklmnopqrstuvwxyz"

        /**
         * The letters on each letter key of [layout], as a [Plan] for a board
         * whose keys share them holds them.
         */
        fun groupsOf(layout: KeyboardLayout): List<String> = layout.rows.flatMap { row ->
            row.filter { it.action == KeyAction.Text }
                .map { key -> key.letterSet().lowercase().filter { it in 'a'..'z' } }
                .filter { it.isNotEmpty() }
        }.distinct()

        /** Walks every row of [dictionary], so off the main thread. */
        fun build(
            plan: Plan,
            dictionary: ConversionDictionary,
            syllables: Set<String>,
            table: DoublePinyin.Table,
        ): DoublePinyinSwipes {
            val codes = PackedTrie.of(DoublePinyinGlide.spellings(dictionary, syllables, table, plan::keyOf))
            return DoublePinyinSwipes(
                plan, dictionary, syllables, table,
                RomanizedIndex.deterministic(codes, PackedTrie.EMPTY, LETTERS) { it },
            )
        }
    }
}
