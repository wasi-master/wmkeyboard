package com.wasimaster.wmkeyboard.core.script

/**
 * The marks that join the parts of one word or of a pair: the hyphen of
 * "well-known", the slash of "and/or", the underscore of a file name. With
 * every word capitalized, each part can open with a capital too (#1621), for
 * typed words and dictated ones alike.
 */
object WordParts {

    /** The marks that open a part unless the user lists their own. */
    const val MARKS = "-‐‑–—_/\\&+"

    /**
     * Whether [text] read up to [end] stops right after one of [marks], so
     * that a letter there opens a part.
     *
     * One of the built-in [MARKS] needs a letter or digit in front of it: the
     * mark of a list ("- milk"), a flag ("--all") or a scheme ("https://")
     * has none, and opens nothing. A mark the user added of their own (#1621),
     * such as `|` or `•`, opens a part wherever it stands, and a digit they
     * added opens the letters after it, so `4k` becomes `4K`.
     */
    fun opensPart(text: CharSequence, end: Int = text.length, marks: String = MARKS): Boolean {
        if (end < 1 || end > text.length) return false
        val mark = text[end - 1]
        if (mark !in marks) return false
        if (mark.isDigit() || mark !in MARKS) return true
        return end >= 2 && text[end - 2].isLetterOrDigit()
    }
}
