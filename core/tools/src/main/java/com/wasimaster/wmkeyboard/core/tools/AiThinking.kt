package com.wasimaster.wmkeyboard.core.tools

/**
 * Splits reasoning-model output around `<think>…</think>` passages (Qwen 3
 * and friends emit these before the actual answer). Works on streaming
 * partials: an opened-but-unclosed block means the model is still reasoning.
 */
object AiThinking {

    private const val OPEN = "<think>"
    private const val CLOSE = "</think>"

    data class Split(
        /** Response text with the think block removed. */
        val output: String,
        /** True while a think block is open with no `</think>` yet. */
        val thinking: Boolean,
    )

    /**
     * [implicitThink] is for models (Qwen 3 style) whose chat template puts
     * the opening `<think>` inside the prompt — their raw output is bare
     * reasoning terminated by `</think>`, with no opener ever emitted. For
     * those, everything before the close tag is reasoning.
     */
    fun split(raw: String, implicitThink: Boolean = false): Split =
        parts(raw, implicitThink).let { Split(it.output, it.thinking) }

    /**
     * One round of a run that calls tools, with the opener put back that its
     * chat template wrote into the prompt: [round] as `<think>…</think>` when
     * it closes a passage it never opened. Joined after an earlier round it
     * is then still told apart from the answer; without it, every round
     * after the first showed its reasoning, `</think>` and all (#1667).
     *
     * [open] says the round is known to start inside a passage, so that one
     * still being written, with no tag yet to go by, counts as reasoning.
     */
    fun opened(round: String, open: Boolean = false): String {
        val firstOpen = round.indexOf(OPEN)
        val firstClose = round.indexOf(CLOSE)
        val bare = if (firstClose >= 0) firstOpen < 0 || firstClose < firstOpen else open && firstOpen < 0
        return if (bare) OPEN + round else round
    }

    /** Whether [round] closes a passage it never opened: its model's template opens one for it. */
    fun startsOpen(round: String): Boolean {
        val close = round.indexOf(CLOSE)
        return close >= 0 && round.indexOf(OPEN).let { it < 0 || close < it }
    }

    /**
     * The reasoning alone, tags removed: what sits inside `<think>…</think>`,
     * or everything before the close under [implicitThink]. Empty when there
     * is none. With "show reasoning" on, a streaming bubble draws this dimmed
     * and the answer after it as markdown, so tables and maths take shape
     * while they stream instead of showing as raw text until the end.
     */
    fun reasoning(raw: String, implicitThink: Boolean = false): String {
        val open = raw.indexOf(OPEN)
        val close = raw.indexOf(CLOSE, if (open >= 0) open else 0)
        return when {
            open >= 0 && close >= 0 -> raw.substring(open + OPEN.length, close)
            open >= 0 -> raw.substring(open + OPEN.length)
            close >= 0 -> raw.substring(0, close)
            implicitThink -> raw
            else -> ""
        }.trim()
    }

    /**
     * Every reasoning passage and the answer around them, apart (#882).
     *
     * [reasoning] reads the first passage only, which is all a single
     * answer has. A chat answer built over several tool rounds is
     * each round's text joined, and each round may reason before it writes,
     * so this walks them all: [Parts.reasoning] is every passage, oldest
     * first, and [Parts.output] the text with none of them left in it.
     */
    data class Parts(
        val reasoning: String,
        val output: String,
        /** A passage is open with no close yet: the model is reasoning now. */
        val thinking: Boolean,
    )

    fun parts(raw: String, implicitThink: Boolean = false): Parts {
        val passages = ArrayList<String>()
        val output = StringBuilder()
        var at = 0
        var thinking = false
        val firstOpen = raw.indexOf(OPEN)
        val firstClose = raw.indexOf(CLOSE)
        when {
            // A close with no opener before it: the template put the opener
            // in the prompt, so all before it was reasoning.
            firstClose >= 0 && (firstOpen < 0 || firstClose < firstOpen) -> {
                passages += raw.substring(0, firstClose)
                at = firstClose + CLOSE.length
            }
            firstOpen < 0 && implicitThink -> return Parts(raw.trim(), "", thinking = true)
        }
        while (at < raw.length) {
            val open = raw.indexOf(OPEN, at)
            if (open < 0) {
                output.append(raw, at, raw.length)
                break
            }
            output.append(raw, at, open)
            val close = raw.indexOf(CLOSE, open + OPEN.length)
            if (close < 0) {
                passages += raw.substring(open + OPEN.length)
                thinking = true
                break
            }
            passages += raw.substring(open + OPEN.length, close)
            at = close + CLOSE.length
        }
        return Parts(
            reasoning = passages.map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n\n"),
            output = output.toString(),
            thinking = thinking,
        )
    }

    /**
     * Final-result cleanup: the answer without reasoning, trimmed. A finished
     * response with no think markers at all is returned whole even under
     * [implicitThink] — the model simply didn't reason this time.
     */
    fun stripped(raw: String): String = split(raw, implicitThink = false).output.trim()
}
