package com.wasimaster.wmkeyboard.core.media.gallery

import com.wasimaster.wmkeyboard.core.text.Nfc

/**
 * The gallery's search by name (#1638), for albums and for file names alike:
 * every word of [query] has to be somewhere in the name, in any order and in
 * either case, as in the file manager's search.
 *
 * Names are compared here and not by SQLite, whose LIKE ignores case for
 * ASCII letters only and compares the rest as they are stored: "москва" would
 * miss "Москва.jpg", and a name whose accents or nuktas are stored as marks of
 * their own would miss the same name typed as single letters. [likePatterns]
 * lets SQLite leave out what cannot match first.
 */
class NameMatch(query: String) {

    private val words: List<String> =
        fold(query).map { if (it.isWhitespace()) ' ' else it }.joinToString("").split(' ').filter { it.isNotEmpty() }

    /** Nothing to look for. */
    val isEmpty: Boolean get() = words.isEmpty()

    fun matches(name: String): Boolean {
        val folded = fold(name)
        return words.all { it in folded }
    }

    /**
     * Patterns for `LIKE ? ESCAPE '\'` that every name [matches] accepts
     * passes, one for each word that says anything SQLite can be trusted
     * with. Letters it would compare differently stand as a `%`, so a pattern
     * may let through more than [matches] does, never less.
     */
    val likePatterns: List<String> get() = words.mapNotNull(::likePattern)

    /**
     * [selection], a WHERE and its arguments, narrowed to the rows whose
     * [column] passes [likePatterns]. The patterns go in as arguments, after
     * the ones already there.
     */
    fun narrowed(selection: Pair<String, Array<String>>, column: String): Pair<String, Array<String>> {
        val (where, args) = selection
        val patterns = likePatterns
        val named = patterns.map { "($column LIKE ? ESCAPE '$LIKE_ESCAPE')" }
        return (listOf(where) + named).joinToString(" AND ") to args + patterns
    }

    private fun likePattern(word: String): String? {
        val out = StringBuilder("%")
        var open = true
        for (c in word) {
            if (c.code >= ASCII_END || c in ALSO_FOLDED_TO) {
                if (!open) out.append('%')
                open = true
            } else {
                if (c == '%' || c == '_' || c == LIKE_ESCAPE) out.append(LIKE_ESCAPE)
                out.append(c)
                open = false
            }
        }
        if (!open) out.append('%')
        return out.toString().takeIf { it.length > 1 }
    }

    companion object {
        /** What makes a `%`, a `_` or itself in a LIKE pattern stand for itself. */
        const val LIKE_ESCAPE = '\\'

        private const val ASCII_END = 0x80

        /**
         * The ASCII characters [fold] also makes out of others: i from İ and
         * ı, k from the kelvin sign, s from ſ, and the two marks Unicode has a
         * second copy of.
         */
        const val ALSO_FOLDED_TO = "iks;`"

        /**
         * [text] as it is compared: composed (NFC), so one letter is one
         * letter however it was stored, and lower case after upper, one
         * character at a time, so İ, I, ı and i are one letter in every
         * language, and so are Σ, σ and ς.
         */
        fun fold(text: String): String {
            val composed = Nfc.normalize(text)
            val out = StringBuilder(composed.length)
            var i = 0
            while (i < composed.length) {
                val c = composed.codePointAt(i)
                out.appendCodePoint(Character.toLowerCase(Character.toUpperCase(c)))
                i += Character.charCount(c)
            }
            return out.toString()
        }
    }
}
