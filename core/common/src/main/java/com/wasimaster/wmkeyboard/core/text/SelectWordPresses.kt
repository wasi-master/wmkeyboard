package com.wasimaster.wmkeyboard.core.text

/**
 * Select word pressed over one field, in an app or in one of the keyboard's
 * own boxes (#662, #679, #1296): the first press takes the word at the caret,
 * each press after it grows the selection ([SelectWordGrowth]), and one with
 * shift down gives the last growth back.
 *
 * Every offset is the field's. A text that is only part of the field starts
 * at `origin` in it.
 */
class SelectWordPresses {

    /** The selections the presses made, smallest first. Empty once a press lands on any other. */
    private val steps = ArrayList<IntRange>()

    /** Whether [start] until [end] is the selection the last press made, so the next one grows it. */
    fun made(start: Int, end: Int): Boolean {
        val last = steps.lastOrNull() ?: return false
        return start < end && last.first == start && last.last + 1 == end
    }

    /** The selection before the last one, or null when the first press's word is all there was. */
    fun back(): IntRange? {
        if (steps.size < 2) return null
        steps.removeAt(steps.lastIndex)
        return steps.last()
    }

    /**
     * The last selection grown by one press, or null when there is nothing
     * left to take. [breaks] is what ends a word, as in [first].
     */
    fun grow(text: CharSequence, breaks: WordBreaks?, origin: Int = 0): IntRange? {
        val last = steps.lastOrNull() ?: return null
        return SelectWordGrowth.next(text, last.first - origin, last.last + 1 - origin, breaks)?.let { add(it, origin) }
    }

    /**
     * A first press with the caret at [at] in [text]: the word it touches by
     * [breaks], or by letters and their marks, digits, `'` and `_` when that is
     * null. With no
     * word there, only marks, it is what sits between the spaces around it, so
     * "example@⌶" selects "example@" (#679). Null between two spaces.
     */
    fun first(text: CharSequence, at: Int, breaks: WordBreaks?, origin: Int = 0): IntRange? {
        steps.clear()
        if (at !in 0..text.length) return null
        val word = if (breaks == null) plainWord(text, at) else WordDelete.wordAround(text, at, breaks)
        return (word ?: SelectWordGrowth.tokenAt(text, at))?.let { add(it, origin) }
    }

    private fun add(range: IntRange, origin: Int): IntRange {
        val inField = origin + range.first until origin + range.last + 1
        steps += inField
        return inField
    }

    private fun plainWord(text: CharSequence, at: Int): IntRange? {
        fun isWord(c: Char) = SelectWordGrowth.spellsWords(c) || c == '\'' || c == '_'
        var start = at
        var end = at
        while (start > 0 && isWord(text[start - 1])) start--
        while (end < text.length && isWord(text[end])) end++
        return if (start == end) null else start until end
    }
}
