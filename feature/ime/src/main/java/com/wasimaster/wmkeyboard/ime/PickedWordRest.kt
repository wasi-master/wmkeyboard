package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.prediction.WordContext

/**
 * What stands right after the caret and may be the end of a picked word:
 * the `ly` of `regu⌶ly` when "regular" is picked (#679).
 *
 * [letters] are the letters up to the first character that is not one.
 * [text] is all the caret has to go past to be after the word, which is the
 * same letters and a possessive after them (`teach⌶ers's`). [next] is what
 * follows that, for the rules about spaces.
 */
internal class WordRest(val letters: String, val text: String, val next: CharSequence?)

/** The [WordRest] for a pick whose caret stays where it is, in front of the letters. */
internal val REST_LEFT_AHEAD = WordRest("", "", null)

/** How much text after the caret [wordRestAfter] is given. Longer than any ending it could find. */
internal const val WORD_REST_LOOKAHEAD = 24

/**
 * The [WordRest] at the start of [after], or null when no letters are there,
 * when they run on past what was read, or when a digit or an underscore comes
 * straight after them, which makes the whole run a name or a code.
 */
internal fun wordRestAfter(after: CharSequence?): WordRest? {
    if (after.isNullOrEmpty()) return null
    var end = 0
    while (end < after.length && WordContext.isWordChar(after[end])) end++
    if (end == 0 || end >= WORD_REST_LOOKAHEAD) return null
    val letters = after.substring(0, end)
    // An apostrophe with a letter behind it is inside the word. One without
    // is a closing quote.
    while (end + 1 < after.length && WordContext.isApostrophe(after[end]) && WordContext.isWordChar(after[end + 1])) {
        end++
        while (end < after.length && WordContext.isWordChar(after[end])) end++
    }
    val next = after.subSequence(end, minOf(end + 1, after.length))
    if (next.isNotEmpty() && (next[0].isDigit() || next[0] == '_')) return null
    return WordRest(letters, after.substring(0, end), next)
}
