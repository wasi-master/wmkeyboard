package com.wasimaster.wmkeyboard.ime

/**
 * What the letter-deleting swipe ([com.wasimaster.wmkeyboard.ime.ui.LetterDeleteSwipe])
 * has taken out, newest last, for a swipe back to the right to put in again
 * (#1822).
 *
 * Every cut remembers the end of the text it left in front of the caret, and
 * goes back only where that is still what stands there. Anywhere else, the
 * text has changed or the caret has moved, and putting a piece back would put
 * it in the wrong place; everything held is dropped then. Putting one cut back
 * makes the text the one before it left, so a run goes back piece by piece.
 */
internal class LetterCuts {
    private class Cut(val owner: String?, val text: String, val left: String)

    private val cuts = ArrayDeque<Cut>()

    val isEmpty: Boolean get() = cuts.isEmpty()

    /**
     * [text] was taken out, leaving [before] in front of the caret. [owner] is
     * the box of the keyboard's own it came from, null for the app's field.
     */
    fun push(owner: String?, text: String, before: String) {
        if (text.isEmpty()) return
        cuts.addLast(Cut(owner, text, before.takeLast(TAIL)))
        if (cuts.size > MAX_CUTS) cuts.removeFirst()
    }

    /** The newest cut, to go in at the caret with [before] in front of it, or null when none fits there. */
    fun take(owner: String?, before: String): String? {
        val cut = cuts.lastOrNull() ?: return null
        if (cut.owner != owner || cut.left != before.takeLast(TAIL)) {
            cuts.clear()
            return null
        }
        cuts.removeLast()
        return cut.text
    }

    fun clear() = cuts.clear()

    private companion object {
        /** How much of the text before the caret is compared. */
        const val TAIL = 64

        const val MAX_CUTS = 2_000
    }
}
