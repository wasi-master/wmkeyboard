package com.wasimaster.wmkeyboard.core.tools

/**
 * Numbers [CalcEngine] cannot read, because something stands between their
 * digits: "1,000", "1,5", "1 000", "1'000". A sum is looked for at every place
 * it could start, so one that held such a number used to be answered from the
 * middle of it: "1,000+5" as "000+5". A comma can be a thousands separator or
 * a decimal mark, so none of these is guessed at, and [cutBefore] turns down
 * the sums that would come after one.
 */
internal object SplitNumbers {

    private const val OPERATORS = "+-*/^%×÷−·"

    /** What else may be part of a sum, or of a unit in one. */
    private const val SUM_MARKS = ".√²³°!"

    /** What else the arguments of a call hold, spreadsheet ranges included. */
    private const val CALL_MARKS = ".,;:\$√_"

    /**
     * Whether the sum at [start] of [text] is only what comes after the split
     * in such a number, as "000+5" is in "1,000+5", or carries on from one
     * through operators, as "2+3" does in "1,000*2+3". A sum of its own after
     * one, as in "1,000+5 3+4", is neither.
     */
    fun cutBefore(text: String, start: Int): Boolean {
        if (splits(text, start - 1)) return true
        // A minus the sum starts with may take it from what is before it: "1,000 - 5+2".
        var i = start
        if (text[start] != '-' && text[start] != '−') {
            i--
            while (i >= 0 && isSpace(text[i])) i--
            if (i < 0 || text[i] !in OPERATORS) return false
        }
        var depth = 0
        while (i >= 0) {
            val c = text[i]
            when {
                splits(text, i) -> return true
                c == ')' -> depth++
                // The bracket this sum is in. What is inside it is worked out by itself.
                c == '(' -> if (--depth < 0) return false
                isSpace(c) -> if (!joins(text, i)) return false
                !c.isLetterOrDigit() && c !in OPERATORS && c !in SUM_MARKS -> return false
            }
            i--
        }
        return false
    }

    /** Whether the character at [at] of [text] splits a number, or could as a comma. */
    private fun splits(text: String, at: Int): Boolean {
        if (text.getOrNull(at - 1)?.isDigit() != true) return false
        val next = text.getOrNull(at + 1) ?: return false
        return when (val mark = text[at]) {
            // "3, 5+2" and "3,x" are lists.
            ',' -> !next.isWhitespace() && (!next.isLetter() || next == 'π') && !separatesArguments(text, at)
            // The Arabic decimal and thousands marks, which nothing else uses.
            '\u066B', '\u066C' -> next.isDigit()
            // Apostrophes, an underscore, the Arabic and full-width commas and
            // narrow spaces are all used for other things too.
            '\'', '’', '_', '\u060C', '\uFF0C', '\u2009', '\u202F' -> betweenGroups(text, at)
            // So is an ordinary space, and "60 500+5" can be a sum after an
            // answer. "60 000+5" cannot, nor can what follows its "000".
            ' ', '\u00A0' -> betweenGroups(text, at) &&
                (next == '0' || text.getOrNull(at - 4) == mark && splits(text, at - 4))
            else -> false
        }
    }

    /** Whether [at] has one to three digits before it and exactly three after it, as between the groups of a long number. */
    private fun betweenGroups(text: String, at: Int): Boolean {
        var first = at
        while (first > 0 && text[first - 1].isDigit()) first--
        var end = at + 1
        while (end < text.length && text[end].isDigit()) end++
        return at - first in 1..3 && end - at - 1 == 3
    }

    /**
     * Whether the space at [at] is inside one sum: beside an operator, or
     * between a number and its unit. Between two numbers it ends the first sum.
     */
    private fun joins(text: String, at: Int): Boolean {
        var left = at - 1
        while (left >= 0 && isSpace(text[left])) left--
        var right = at + 1
        while (right < text.length && isSpace(text[right])) right++
        if (left < 0 || right >= text.length) return false
        if (text[left] in OPERATORS || text[right] in OPERATORS) return true
        val word = text.substring(right).takeWhile { it.isLetter() }
        return text[left].isDigit() && word.isNotEmpty() && SmartSuggest.unitNamed(word) != null
    }

    /** Whether the comma at [comma] of [text] is between the arguments of a call that is still open: "max(3,5+2". */
    private fun separatesArguments(text: String, comma: Int): Boolean {
        var depth = 0
        var i = comma - 1
        while (i >= 0) {
            val c = text[i]
            when {
                c == ')' -> depth++
                c == '(' && depth > 0 -> depth--
                c == '(' -> return text.substring(0, i)
                    .takeLastWhile { it.isLetterOrDigit() || it == '_' || it == '.' }
                    .any { it.isLetter() }
                // A space between two words is a sentence, not a call.
                isSpace(c) -> if (text.getOrNull(i - 1)?.let { it in OPERATORS || it in ",;(" } != true &&
                    text.getOrNull(i + 1)?.let { it in OPERATORS } != true
                ) {
                    return false
                }
                !c.isLetterOrDigit() && c !in OPERATORS && c !in CALL_MARKS -> return false
            }
            i--
        }
        return false
    }

    private fun isSpace(c: Char): Boolean = c == ' ' || c == '\u00A0'
}
