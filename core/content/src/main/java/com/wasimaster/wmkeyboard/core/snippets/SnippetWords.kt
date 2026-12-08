package com.wasimaster.wmkeyboard.core.snippets

/**
 * Text-expansion triggers inside a phrase written all at once (#1731).
 *
 * A typed trigger expands on the space or mark that ends it. A dictated
 * phrase has no such key: it lands whole, so its words are looked up here
 * instead, each on its own, the way a glided word is. A word is a run of the
 * characters a trigger is made of ([SnippetMatcher.isTriggerWordChar]), with
 * the apostrophes at either end of it taken for quote marks, so `'yah'` is
 * looked up as `yah` and keeps its quotes.
 */
object SnippetWords {

    /**
     * [text] with every word [expand] answers for written as its answer, and
     * the rest, spaces and marks included, left exactly as it was. An answer
     * is never looked up again.
     */
    fun expandEach(text: String, expand: (String) -> String?): String {
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            if (!SnippetMatcher.isTriggerWordChar(text[i])) {
                out.append(text[i])
                i++
                continue
            }
            var end = i
            while (end < text.length && SnippetMatcher.isTriggerWordChar(text[end])) end++
            var start = i
            var stop = end
            while (start < stop && text[start] == '\'') start++
            while (stop > start && text[stop - 1] == '\'') stop--
            out.append(text, i, start)
            if (start < stop) {
                val word = text.substring(start, stop)
                out.append(expand(word) ?: word)
            }
            out.append(text, stop, end)
            i = end
        }
        return out.toString()
    }
}
