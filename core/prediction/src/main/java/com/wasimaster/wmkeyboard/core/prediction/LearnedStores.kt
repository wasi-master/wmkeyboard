package com.wasimaster.wmkeyboard.core.prediction

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Says that a file of learned things was written, to the settings pages that
 * list them (#1359). The keyboard and the app share a process but each keeps
 * its own copy of these stores, so a page left open went on listing a word
 * the keyboard had forgotten, and an edit made there wrote the word back.
 *
 * Counts only, never a word. A count moves when a save really wrote, not when
 * a word is learned: the keyboard learns in memory and saves now and then, so
 * a page that re-reads on each count reads the file at most once per write.
 *
 * This is not the settings' lexicon version, which tells the keyboard to drop
 * its copies and read the files again, unsaved words and all.
 */
object LearnedStores {

    private val wordWrites = MutableStateFlow(0)
    private val correctionWrites = MutableStateFlow(0)

    /** Moves when the learned words ([UserLexicon]) or their ranks ([WordRanks]) are written. */
    val words: StateFlow<Int> = wordWrites.asStateFlow()

    /** Moves when the taught fixes ([CorrectionMemory]) or the undone ones ([CorrectionStats]) are written. */
    val corrections: StateFlow<Int> = correctionWrites.asStateFlow()

    /** Whether a page is following [words], so a change made by hand is worth writing at once. */
    val wordsFollowed: Boolean get() = wordWrites.subscriptionCount.value > 0

    /** [wordsFollowed] for [corrections]. */
    val correctionsFollowed: Boolean get() = correctionWrites.subscriptionCount.value > 0

    internal fun wordsWritten() = wordWrites.update { it + 1 }

    internal fun correctionsWritten() = correctionWrites.update { it + 1 }
}
