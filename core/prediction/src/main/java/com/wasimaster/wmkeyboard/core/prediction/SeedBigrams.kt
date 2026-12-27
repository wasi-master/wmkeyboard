package com.wasimaster.wmkeyboard.core.prediction

import com.wasimaster.wmkeyboard.core.engine.NativeHandles
import java.io.InputStream

/**
 * Bundled next-word pairs so prediction works from the first keystroke.
 * The user's own bigrams ([UserLexicon]) always rank ahead of these; the
 * seed list only fills the strip until enough personal history exists.
 *
 * Format: one `previous next frequency` triple per line, `#` comments and
 * malformed lines skipped. `previous` may be [SENTENCE_START_TOKEN], which
 * stands for the sentence-start sentinel: those pairs are the first word of a
 * message, and they are what fills the strip before the user has typed enough
 * for their own openers to be known (#119).
 *
 * Held packed: a map of lists of pairs was 84 KB of objects for a 10 KB file.
 */
class SeedBigrams private constructor(
    /** The previous words, sorted, then every word's followers, best first, all run together. */
    private val text: String,
    /** Where each of those words starts in [text], and where the last one ends. */
    private val starts: IntArray,
    /** Where each previous word's followers start in [counts], and where the last one's end. */
    private val runs: IntArray,
    private val counts: IntArray,
) {

    private val previousWords: Int get() = runs.size - 1

    /** Continuations of [previous], best first. */
    fun nextWords(previous: String): List<String> {
        val at = indexOf(previous)
        return if (at < 0) emptyList() else List(runs[at + 1] - runs[at]) { word(previousWords + runs[at] + it) }
    }

    /** Whether the bundled pairs know [next] as a follower of [previous].
     * Lists are short (a handful of seeds per word), so the scan is cheap. */
    fun follows(previous: String, next: String): Boolean = pairOf(previous, next) >= 0

    /** The bundled count of the pair, 0 when unknown. The list carried these
     * all along; the context reranker is what finally reads them. */
    fun count(previous: String, next: String): Int {
        val pair = pairOf(previous, next)
        return if (pair < 0) 0 else counts[pair]
    }

    /**
     * The pairs' handle for the tap decoder, which reads them on every key.
     * Made on first use, and closed once this is unreachable.
     */
    internal val nativeHandle: Long by lazy {
        val first = ArrayList<String>(counts.size)
        for (at in 0 until previousWords) {
            val previous = word(at)
            repeat(runs[at + 1] - runs[at]) { first.add(previous) }
        }
        val second = Array(counts.size) { word(previousWords + it) }
        PredictionNative.seedsOpen(first.toTypedArray(), second, counts).also {
            NativeHandles.track(this, it, PredictionNative::seedsClose)
        }
    }

    private fun word(index: Int): String = text.substring(starts[index], starts[index + 1])

    /** Where in [counts] the first [next] after [previous] is, or -1. */
    private fun pairOf(previous: String, next: String): Int {
        val at = indexOf(previous)
        if (at < 0) return -1
        for (pair in runs[at] until runs[at + 1]) {
            val start = starts[previousWords + pair]
            if (starts[previousWords + pair + 1] - start == next.length && text.startsWith(next, start)) return pair
        }
        return -1
    }

    /** The place of [previous] among the previous words, or -1. */
    private fun indexOf(previous: String): Int {
        var low = 0
        var high = previousWords - 1
        while (low <= high) {
            val middle = (low + high) ushr 1
            val order = compare(middle, previous)
            if (order == 0) return middle
            if (order < 0) low = middle + 1 else high = middle - 1
        }
        return -1
    }

    /** [String.compareTo] of the word at [index] and [other], without making the word. */
    private fun compare(index: Int, other: String): Int {
        val start = starts[index]
        val length = starts[index + 1] - start
        for (i in 0 until minOf(length, other.length)) {
            val order = text[start + i].compareTo(other[i])
            if (order != 0) return order
        }
        return length - other.length
    }

    companion object {
        val EMPTY = pack(emptyMap())

        private val WHITESPACE = Regex("\\s+")

        /**
         * How the file spells [WordContext.SENTENCE_START].
         *
         * The sentinel itself is U+0001, and writing a bare control character
         * into a text asset is asking for an editor or a diff tool to eat it —
         * the sentinel is built rather than typed in `WordContext` for exactly
         * that reason. `<s>` is the usual language-model spelling of the same
         * idea and survives any tool; it can never collide with a word,
         * because `<` and `>` are not word characters.
         */
        const val SENTENCE_START_TOKEN = "<s>"

        fun load(stream: InputStream): SeedBigrams {
            val pairs = HashMap<String, ArrayList<Pair<String, Int>>>()
            stream.bufferedReader().useLines { lines ->
                for (line in lines) {
                    val trimmed = line.trim()
                    if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
                    val parts = trimmed.split(WHITESPACE)
                    if (parts.size < 2) continue
                    val frequency = parts.getOrNull(2)?.toIntOrNull() ?: 1
                    val token = parts[0].lowercase()
                    val previous =
                        if (token == SENTENCE_START_TOKEN) WordContext.SENTENCE_START else token
                    pairs.getOrPut(previous) { ArrayList() }
                        .add(parts[1] to frequency)
                }
            }
            return pack(pairs)
        }

        private fun pack(pairs: Map<String, List<Pair<String, Int>>>): SeedBigrams {
            val previousWords = pairs.keys.sorted()
            // A stable sort: pairs with the same count stay in the file's order.
            val followers = previousWords.map { previous -> pairs.getValue(previous).sortedByDescending { it.second } }
            val words = previousWords + followers.flatMap { list -> list.map { it.first } }
            return SeedBigrams(
                text = words.joinToString(""),
                starts = words.runningFold(0) { end, word -> end + word.length }.toIntArray(),
                runs = followers.runningFold(0) { end, list -> end + list.size }.toIntArray(),
                counts = followers.flatMap { list -> list.map { it.second } }.toIntArray(),
            )
        }
    }
}
