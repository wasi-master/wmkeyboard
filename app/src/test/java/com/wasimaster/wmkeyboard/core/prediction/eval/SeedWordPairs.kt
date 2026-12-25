package com.wasimaster.wmkeyboard.core.prediction.eval

import com.wasimaster.wmkeyboard.core.prediction.SeedBigrams
import java.io.File

/**
 * Every `previous → follower` pair between two real words in the bundled seed
 * list, in file order and both sides lowercased.
 *
 * One reading for the evaluation tests, which used to have a copy of this loop
 * each, and here rather than on [SeedBigrams] itself: nothing the app runs asks
 * for it, and the list was a second copy of every pair in the keyboard's heap.
 * The sentence openers are left out on purpose: their `previous` is the
 * sentinel rather than a word, so nothing that measures what a context term is
 * worth has a context to measure.
 */
object SeedWordPairs {

    /** From the bundled asset, wherever the tests are run from. */
    fun bundled(): List<Pair<String, String>> = listOf(
        File("src/main/assets/dictionaries/en_bigrams.txt"),
        File("app/src/main/assets/dictionaries/en_bigrams.txt"),
    ).firstOrNull { it.exists() }?.let(::load) ?: error("en_bigrams.txt not found")

    private fun load(file: File): List<Pair<String, String>> = file.useLines { lines ->
        lines.map { it.trim() }
            .filterNot { it.isEmpty() || it.startsWith("#") }
            .map { it.split(Regex("\\s+")) }
            .filter { it.size >= 2 }
            .map { it[0].lowercase() to it[1].lowercase() }
            .filterNot { (previous, _) -> previous == SeedBigrams.SENTENCE_START_TOKEN }
            .toList()
    }
}
