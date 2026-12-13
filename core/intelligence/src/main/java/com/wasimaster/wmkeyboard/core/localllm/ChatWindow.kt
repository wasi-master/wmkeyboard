package com.wasimaster.wmkeyboard.core.localllm

/**
 * Which of a chat's oldest turns stay out of the prompt once it has outgrown
 * the model's window.
 *
 * llama.cpp reads only what a prompt adds to the one before it, as long as
 * both begin the same. Leaving out just enough to fit breaks that on every
 * message from then on: each one leaves out another exchange, so nothing after
 * the system prompt matches and the whole window is read again, which is the
 * slowest part of an answer on a phone (#1799). So once something has to go,
 * half of what the conversation may take goes at once, and the messages after
 * that only add to the prompt until the window fills again.
 */
internal object ChatWindow {

    /**
     * The count of turns to leave out, never fewer than [already]. [turns] are
     * the tokens of each turn so far, oldest first; [fixed] those of the
     * system prompt and the new message.
     */
    fun dropped(turns: List<Int>, already: Int, fixed: Int, window: Int): Int {
        var from = already.coerceIn(0, turns.size)
        var kept = turns.drop(from).sum()
        val free = window - fixed - answerRoom(window)
        if (kept <= free) return from
        // By whole exchanges: a transcript that opens on an answer reads as nonsense.
        while (from < turns.size && kept > free / 2) {
            val next = (from + 2).coerceAtMost(turns.size)
            kept -= turns.subList(from, next).sum()
            from = next
        }
        return from
    }

    /** Tokens kept free for the answer: an eighth of the window, at most 512. */
    fun answerRoom(window: Int): Int = (window / 8).coerceAtMost(512)
}
