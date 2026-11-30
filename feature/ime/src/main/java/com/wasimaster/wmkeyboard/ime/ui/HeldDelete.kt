package com.wasimaster.wmkeyboard.ime.ui

/**
 * What each repeat of one held delete takes, a letter or a whole word.
 *
 * [words] is whether the hold clears words at all. With it, the hold takes
 * letters for [lettersMs] and words from then on (#1643), so one key both
 * fixes a typo and clears a line. The time runs from the first repeat rather
 * than from the press: the wait before a key repeats is a setting of its own,
 * and counting it here would leave fewer letters the longer that wait is.
 *
 * One for each hold: a new press starts again with letters.
 */
internal class HeldDelete(private val words: Boolean, private val lettersMs: Int) {

    private var firstRepeat: Long? = null

    /** Whether the repeat at [now] takes a word. Asked once for each repeat, the first included. */
    fun takesWord(now: Long): Boolean {
        if (!words) return false
        val from = firstRepeat ?: now.also { firstRepeat = it }
        return now - from >= lettersMs
    }
}
