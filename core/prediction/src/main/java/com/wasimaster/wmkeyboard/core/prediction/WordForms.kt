package com.wasimaster.wmkeyboard.core.prediction

/**
 * Whether one word is another with a small ending on it: the plural, the
 * possessive, the verb's other forms (#1587).
 *
 * Read off the spelling alone. In English only its own endings count, since
 * a letter or two more is as often a different word (`car`, `card`).
 * Elsewhere, where the keyboard has no table of endings, up to two letters
 * behind the whole word are taken for one.
 *
 * Public so its tests in `:app` can reach it.
 */
object WordForms {

    private val ENDINGS = setOf("s", "es", "ed", "er", "ers", "ing", "ings", "ly")

    /** What is left of an ending whose `e` the word already has: `used`, `maker`. */
    private val AFTER_E = setOf("d", "r", "rs")

    /** What the `y` of `dictionary` or `happy` turns into. */
    private val Y_ENDINGS = setOf("ies", "ied", "ier", "iest", "ily")

    /** The endings that double the letter in front: `stopped`, `running`. */
    private val DOUBLING = setOf("ed", "er", "ing")

    /** The longest ending counted outside English. */
    private const val MAX_OTHER_ENDING = 2

    /**
     * How far the stem [of] shares with its forms reaches: the whole word,
     * or all but a last letter an ending may change.
     */
    fun stem(of: String): String {
        val last = of.lastOrNull() ?: return of
        return if (of.length > 2 && (last == 'y' || last == 'e')) of.dropLast(1) else of
    }

    /** Whether [form] is [word] with an ending; both in lower case. */
    fun isFormOf(form: String, word: String, english: Boolean): Boolean {
        if (form == word || word.length < 2) return false
        if (form.startsWith(word)) {
            val rest = form.substring(word.length)
            if (rest[0] == '\'' || rest[0] == '’') return rest.length <= 2
            if (!english) return rest.length <= MAX_OTHER_ENDING && rest.all { it.isLetter() }
            return rest in ENDINGS || (word.last() == 'e' && rest in AFTER_E) || (rest[0] == word.last() && rest.substring(1) in DOUBLING)
        }
        if (!english) return false
        val stem = stem(word)
        if (stem.length == word.length || !form.startsWith(stem)) return false
        val rest = form.substring(stem.length)
        return if (word.last() == 'y') rest in Y_ENDINGS else rest == "ing" || rest == "ings"
    }
}
