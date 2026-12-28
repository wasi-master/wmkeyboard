package com.wasimaster.wmkeyboard.ime

/** Whether the caret is on the first or the last line the app drew. Pure, so it is tested on the JVM. */
internal object CaretEdgeLine {

    /** What the app said about the text from [from] to [to]: the offsets where a drawn line [starts], past the first. */
    internal class Drawn(val from: Int, val to: Int, val starts: List<Int>)

    /**
     * True when no drawn line starts between [caret] and the end of the text
     * that way, [rest] characters on, or back when [up]. The caller has seen
     * that no line break is there. Null when [drawn] does not reach that far,
     * as with text scrolled out of view.
     */
    fun onEdge(drawn: Drawn?, caret: Int, rest: Int, up: Boolean): Boolean? {
        if (drawn == null || caret < drawn.from || caret > drawn.to) return null
        return if (up) {
            // A caret at the start of a wrapped line is drawn on that line.
            if (drawn.starts.any { it in 1..caret }) false else if (drawn.from > caret - rest) null else true
        } else {
            if (drawn.starts.any { it > caret && it < caret + rest }) false else if (drawn.to < caret + rest) null else true
        }
    }
}
