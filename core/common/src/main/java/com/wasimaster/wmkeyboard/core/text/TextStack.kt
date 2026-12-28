package com.wasimaster.wmkeyboard.core.text

/**
 * The texts an editor's undo or redo goes back to, newest on top.
 *
 * Only the top one is kept whole. Each one under it is what differs from the
 * one above, so a hundred steps of a long note cost about one copy of it, not
 * a hundred. [T] goes with a text and is kept as it is, its caret for one.
 */
class TextStack<T> {

    /** A text under another: [instead] of what the one above has between its first [head] characters and its last [tail]. */
    private class Under<T>(val head: Int, val instead: String, val tail: Int, val extra: T)

    private val under = ArrayDeque<Under<T>>()
    private var top: Pair<String, T>? = null

    val size: Int get() = if (top == null) 0 else under.size + 1

    fun isEmpty(): Boolean = top == null

    fun isNotEmpty(): Boolean = top != null

    fun push(text: String, extra: T) {
        top?.let { (old, oldExtra) ->
            val most = minOf(old.length, text.length)
            var head = 0
            while (head < most && old[head] == text[head]) head++
            var tail = 0
            while (tail < most - head && old[old.length - 1 - tail] == text[text.length - 1 - tail]) tail++
            under.addLast(Under(head, old.substring(head, old.length - tail), tail, oldExtra))
        }
        top = text to extra
    }

    /** Takes the newest text off, or null when there is none. */
    fun pop(): Pair<String, T>? {
        val out = top ?: return null
        top = under.removeLastOrNull()?.let { below(out.first, it) }
        return out
    }

    fun dropOldest() {
        if (under.removeFirstOrNull() == null) top = null
    }

    fun clear() {
        under.clear()
        top = null
    }

    /** Every text from the top down, each put together only when it is asked for. */
    fun newestFirst(): Sequence<Pair<String, T>> = sequence {
        var now = top ?: return@sequence
        yield(now)
        for (next in under.asReversed()) {
            now = below(now.first, next)
            yield(now)
        }
    }

    private fun below(above: String, next: Under<T>): Pair<String, T> =
        (above.substring(0, next.head) + next.instead + above.substring(above.length - next.tail)) to next.extra
}
