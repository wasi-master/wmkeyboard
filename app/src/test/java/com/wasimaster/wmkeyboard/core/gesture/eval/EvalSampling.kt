package com.wasimaster.wmkeyboard.core.gesture.eval

import com.wasimaster.wmkeyboard.core.prediction.DictionaryLoader
import java.io.File
import kotlin.math.ln

/**
 * The word list an eval draws its cases from (#837).
 *
 * The suites that sample words by frequency (DuetBeamEvalTest, the base half
 * of GlideRerankOracleTest, RerankHarmTest's neighbour filter,
 * GlideShiftDetourEvalTest) drew them from
 * the dictionary under test, so a dictionary change changed the cases too and
 * a before/after comparison measured two different exams. Set
 * [ENV] to a word list file and every case is drawn from that file instead,
 * while the decoder still reads the dictionary under test:
 *
 *     git show 13dae189e^:app/dictionaries-src/en.txt > /tmp/en-before.txt
 *     WM_EVAL_SAMPLE_DICT=/tmp/en-before.txt WM_DUET_EVAL=1 ./gradlew :app:testIntlDebugUnitTest \
 *         --tests '*DuetBeamEvalTest' --tests '*GlideRerankOracleTest' --tests '*RerankHarmTest'
 *
 * Run once with the old file in place and once with the new, both with
 * [ENV] naming the old one, and the two runs read the same cases.
 *
 * An eval held to a floor can't rely on someone setting that, so
 * GlideShiftDetourEvalTest draws through [SwipeCorpus.steady], where a list
 * edit changes only the cases whose word it changed ([SteadyDraw]).
 */
internal object EvalSampling {

    const val ENV = "WM_EVAL_SAMPLE_DICT"

    /** [underTest], or the list [ENV] names when it is set. [env] is the environment, for the tests. */
    fun entries(
        underTest: List<Pair<String, Int>>,
        env: (String) -> String? = System::getenv,
    ): List<Pair<String, Int>> {
        val path = env(ENV)?.takeIf { it.isNotBlank() } ?: return underTest
        return File(path).inputStream().use { DictionaryLoader.loadEntries(it) }
    }

    /**
     * Frequency-weighted draws that a word list edit leaves alone.
     *
     * Reading one random stream against the list's running total, as
     * [SwipeCorpus.generate] does, moves every draw when the total moves, so
     * taking out words with 0.3 % of the weight redraws the whole exam. Here
     * each word answers each draw on its own, with an exponential time whose
     * rate is its frequency, and the shortest time wins. A word still wins in
     * proportion to its frequency. A removed word changes only the draws it
     * won, and a new word only the draws it wins.
     */
    class SteadyDraw(entries: List<Pair<String, Int>>) {
        private val words = entries.map { it.first }
        private val hashes = LongArray(words.size) { hash(words[it]) }
        private val rates = DoubleArray(words.size) { entries[it].second.coerceAtLeast(1).toDouble() }

        init {
            require(words.isNotEmpty()) { "no words to draw from" }
        }

        /** The word draw [draw] comes out as. The list's order never matters. */
        fun word(draw: Long): String {
            var best = -1
            var bestTime = Double.POSITIVE_INFINITY
            for (i in words.indices) {
                // 53 bits into (0, 1], so the logarithm is always finite.
                val u = ((mix(draw xor hashes[i]) ushr 11) + 1) * UNIT
                val time = -ln(u) / rates[i]
                if (time < bestTime || (time == bestTime && words[i] < words[best])) {
                    bestTime = time
                    best = i
                }
            }
            return words[best]
        }

        /** 64-bit FNV-1a: `String.hashCode`'s 32 bits collide within one list. */
        private fun hash(word: String): Long {
            var h = FNV_OFFSET
            for (c in word) h = (h xor c.code.toLong()) * FNV_PRIME
            return h
        }
    }

    /** SplitMix64's step: neighbouring values in, unrelated seeds out. */
    fun mix(value: Long): Long {
        var z = value + GOLDEN
        z = (z xor (z ushr 30)) * MIX_1
        z = (z xor (z ushr 27)) * MIX_2
        return z xor (z ushr 31)
    }

    /** 2^-53. */
    private const val UNIT = 1.0 / (1L shl 53)
    private const val FNV_OFFSET = -0x340d631b7bdddcdbL
    private const val FNV_PRIME = 0x100000001b3L
    private const val GOLDEN = -0x61c8864680b583ebL
    private const val MIX_1 = -0x40a7b892e31b1a47L
    private const val MIX_2 = -0x6b2fb644ecceee15L
}
