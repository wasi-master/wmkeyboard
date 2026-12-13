package com.wasimaster.wmkeyboard.ime.browser

import com.wasimaster.wmkeyboard.ime.CaretText

/** One step of an edit, as a page's field is told it. */
sealed interface PageFieldStep {
    data class Select(val start: Int, val end: Int) : PageFieldStep

    /** Text in place of the selection, or at the caret. */
    data class Type(val text: String) : PageFieldStep

    /** The Backspace key, which a page can hear: one character before the caret. */
    data object Backspace : PageFieldStep

    /** [count] UTF-16 units before the caret. */
    data class Delete(val count: Int) : PageFieldStep
}

/**
 * A field inside a page is typed into through a copy of its text the
 * keyboard holds, like every box of the keyboard's own. This works out what
 * changed between two states of that copy, in the few steps the page's own
 * input connection takes, so that its scripts see typing and not a field
 * written over.
 */
object PageFieldEdit {

    fun steps(before: CaretText, after: CaretText): List<PageFieldStep> {
        val steps = ArrayList<PageFieldStep>(MAX_STEPS)
        // Where the page's caret stands once the steps so far are done.
        var anchor = before.anchorAt
        var caret = before.at
        if (before.text != after.text) {
            val from = before.text
            val to = after.text
            // No further than the caret, so "aa|a" with an "a" typed is an "a"
            // at the caret and not one at the end.
            var start = commonStart(from, to, minOf(before.selectionStart, after.selectionStart))
            start = wholeCharacter(from, to, start)
            val ends = commonEnd(from, to, start)
            val cut = from.length - ends
            val typed = to.substring(start, to.length - ends)
            when {
                typed.isEmpty() && cut - start == 1 && !before.hasSelection && before.at == cut -> steps += PageFieldStep.Backspace
                typed.isEmpty() && before.hasSelection && before.selectionStart == start && before.selectionEnd == cut ->
                    steps += PageFieldStep.Backspace
                typed.isEmpty() -> {
                    if (anchor != cut || caret != cut) steps += PageFieldStep.Select(cut, cut)
                    steps += PageFieldStep.Delete(cut - start)
                }
                else -> {
                    if (minOf(anchor, caret) != start || maxOf(anchor, caret) != cut) steps += PageFieldStep.Select(start, cut)
                    steps += PageFieldStep.Type(typed)
                }
            }
            anchor = start + typed.length
            caret = anchor
        }
        if (anchor != after.anchorAt || caret != after.at) steps += PageFieldStep.Select(after.anchorAt, after.at)
        return steps
    }

    private fun commonStart(a: String, b: String, limit: Int): Int {
        val most = minOf(a.length, b.length, limit)
        var i = 0
        while (i < most && a[i] == b[i]) i++
        return i
    }

    private fun commonEnd(a: String, b: String, start: Int): Int {
        val most = minOf(a.length, b.length) - start
        var i = 0
        while (i < most && a[a.length - 1 - i] == b[b.length - 1 - i]) i++
        // Not in the middle of a character written as two units.
        if (i > 0 && Character.isLowSurrogate(a[a.length - i])) i--
        return i
    }

    private fun wholeCharacter(a: String, b: String, start: Int): Int {
        if (start == 0 || !Character.isHighSurrogate(a[start - 1])) return start
        val split = (start < a.length && Character.isLowSurrogate(a[start])) || (start < b.length && Character.isLowSurrogate(b[start]))
        return if (split) start - 1 else start
    }

    private const val MAX_STEPS = 4
}
