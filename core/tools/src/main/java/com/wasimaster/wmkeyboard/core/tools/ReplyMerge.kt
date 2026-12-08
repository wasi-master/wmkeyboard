package com.wasimaster.wmkeyboard.core.tools

/**
 * Folds a fresh read of the chat on screen into the messages the AI reply
 * panel already holds from earlier reads, in the order they were said.
 *
 * The screen shows a window onto the conversation. Read it, scroll up, read
 * again, and the second read is older messages that end where the first one
 * began; a message arriving meanwhile is the other way round. The two reads
 * share a run of messages, and that run says where the new ones go: what the
 * fresh read has before the run goes in front, what it has after goes at the
 * end. Coreply merges its reads the same way; this is our own code.
 *
 * Messages are compared by their text alone. Plain values in and out.
 */
object ReplyMerge {

    /**
     * A run of matching messages this long ties two reads together. One
     * message is enough when it is long enough not to be an "ok" or a "haha"
     * that turns up all over a chat.
     */
    const val MIN_RUN = 2
    const val LONE_MATCH_CHARS = 24

    /**
     * Where the messages of [fresh] go around [held]: the indices into
     * [fresh] to put in front of [held], and those to put after it, each in
     * [fresh]'s order. A message [held] already has is never added again.
     * With no run in common every new message goes at the end, as a message
     * added by hand does.
     */
    data class Placement(val before: List<Int>, val after: List<Int>)

    fun place(held: List<String>, fresh: List<String>): Placement {
        val known = held.toHashSet()
        val run = longestRun(held, fresh)
        if (run == null) {
            return Placement(emptyList(), fresh.indices.filter { fresh[it] !in known }.distinctBy { fresh[it] })
        }
        val seen = HashSet<String>()
        val before = (0 until run.freshStart).filter { fresh[it] !in known && seen.add(fresh[it]) }
        val after = (run.freshStart + run.length until fresh.size).filter { fresh[it] !in known && seen.add(fresh[it]) }
        return Placement(before, after)
    }

    private class Run(val freshStart: Int, val length: Int)

    /** The longest stretch [held] and [fresh] share, if it is long enough to trust. */
    private fun longestRun(held: List<String>, fresh: List<String>): Run? {
        var best: Run? = null
        for (h in held.indices) {
            for (f in fresh.indices) {
                var n = 0
                while (h + n < held.size && f + n < fresh.size && held[h + n] == fresh[f + n]) n++
                if (n > 0 && (best == null || n > best.length)) best = Run(f, n)
            }
        }
        val run = best ?: return null
        val trusted = run.length >= MIN_RUN || fresh[run.freshStart].length >= LONE_MATCH_CHARS
        return run.takeIf { trusted }
    }
}
