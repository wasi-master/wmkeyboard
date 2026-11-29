package com.wasimaster.wmkeyboard.core.prediction

/**
 * A slower model's [words] for what follows [sentence], likeliest first. It
 * answers off the typing path, so by the time its answer is read the sentence
 * may have moved on: [after] gives the words only where they were meant.
 */
class LargeNextWords(private val sentence: List<String>, private val words: List<String>) {

    /** [words] when [current] is still the sentence they follow and [previousWord] its last word; none otherwise. */
    fun after(current: List<String>, previousWord: String): List<String> {
        val last = sentence.lastOrNull() ?: return emptyList()
        return if (current == sentence && WordKey.of(previousWord) == WordKey.of(last)) words else emptyList()
    }
}
