package com.wasimaster.wmkeyboard.core.voice

/**
 * Intelligent spacing rules for voice dictation.
 * Determines when leading or trailing spaces are needed based on the
 * character context immediately preceding and following the insertion point / selection.
 */
object VoiceSpacing {

    /**
     * Whether a phrase that lands behind [beforeChar] needs a space in front
     * of it: it does behind a word or a mark, not behind a space, an opening
     * bracket or quote, or at the start of the field.
     *
     * What follows the caret does not matter. A space or a line break there
     * used to count as the separation, but it stands behind the phrase, not in
     * front of it: a note that keeps a line break after the caret had every
     * phrase after the first glued to the one before ("hello thereand then").
     */
    fun needsLeadingSpace(beforeChar: Char?): Boolean =
        beforeChar != null && !beforeChar.isWhitespace() && beforeChar !in OPENERS && !spaceless(beforeChar.code)

    /**
     * Trailing space is needed if text after cursor is a letter or digit (e.g. start of word)
     * AND text before cursor is whitespace (or start of line).
     */
    fun needsTrailingSpace(beforeChar: Char?, afterChar: Char?): Boolean =
        afterChar != null && afterChar.isLetterOrDigit() && !spaceless(afterChar.code) &&
            (beforeChar == null || beforeChar.isWhitespace())

    /**
     * Formats dictated [text] by prepending a leading space and/or appending a trailing space
     * according to [needsLeading] and [needsTrailing]. A phrase that opens
     * with a closing mark (a spoken comma or full stop) gets no space in front
     * of it, and nor does one in a script written without spaces.
     */
    fun format(text: String, needsLeading: Boolean, needsTrailing: Boolean): String {
        if (text.isEmpty()) return text
        var result = text
        val first = text.codePointAt(0)
        if (needsLeading && !Character.isWhitespace(first) && !spaceless(first) && !closes(first)) {
            result = " $result"
        }
        if (needsTrailing && text.last().isLetterOrDigit() && !spaceless(text.last().code)) {
            result = "$result "
        }
        return result
    }

    /** A mark that belongs to the word in front of it: closing punctuation in any script, and the plain quotes. */
    private fun closes(codePoint: Int): Boolean = when (Character.getType(codePoint).toByte()) {
        Character.OTHER_PUNCTUATION -> codePoint !in OPENING_MARKS
        Character.END_PUNCTUATION, Character.FINAL_QUOTE_PUNCTUATION, Character.DASH_PUNCTUATION,
        Character.CONNECTOR_PUNCTUATION,
        -> true
        else -> false
    }

    /** Chinese, Japanese, Thai and their like: phrases follow each other with nothing between them. */
    private fun spaceless(codePoint: Int): Boolean = Character.UnicodeScript.of(codePoint) in SPACELESS

    private val SPACELESS = setOf(
        Character.UnicodeScript.HAN, Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA,
        Character.UnicodeScript.BOPOMOFO, Character.UnicodeScript.THAI, Character.UnicodeScript.LAO,
        Character.UnicodeScript.KHMER, Character.UnicodeScript.MYANMAR, Character.UnicodeScript.TIBETAN,
    )

    /** What a word follows directly. The plain quotes are left out: they may close as well as open. */
    private const val OPENERS = "([{“‘«„‚¿¡@#/\\。、，！？「『（"

    /** Marks of the general class that open a word rather than close one. */
    private val OPENING_MARKS = setOf('¿'.code, '¡'.code, '@'.code, '#'.code, '&'.code, '"'.code)
}
