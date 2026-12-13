package com.wasimaster.wmkeyboard.core.script

/**
 * The marks that join the parts of one word or of a pair: the hyphen of
 * "well-known", the slash of "and/or", the underscore of a file name. With
 * every word capitalized, each part can open with a capital too (#1621), for
 * typed words and dictated ones alike.
 */
object WordParts {

    private const val JOINERS = "-\u2010\u2011\u2013\u2014_/\\&+"

    /**
     * Whether [text] read up to [end] stops right after a joining mark with a
     * letter or digit in front of it, so that a letter there opens a part. The
     * mark of a list ("- milk"), a flag ("--all") or a scheme ("https://") has
     * none, and opens nothing.
     */
    fun opensPart(text: CharSequence, end: Int = text.length): Boolean =
        end >= 2 && text[end - 1] in JOINERS && text[end - 2].isLetterOrDigit()
}
