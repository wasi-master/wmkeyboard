package com.wasimaster.wmkeyboard.core.tools

import kotlin.coroutines.cancellation.CancellationException

/**
 * Many short texts translated in few requests, each translation still matched
 * to its own text (#1592).
 *
 * Some services take a list and answer with one. For the rest the texts go as
 * one, a line for each line of each text, and the answer's lines are handed
 * back out by the same count: every service and engine here keeps line breaks.
 * One that did not, and answered with another number of lines, is asked again
 * with half the texts at a time ([matched]), up to a fixed number of extra
 * requests; a text still not matched then has no translation, which is better
 * than another text's.
 */
object TranslateBatches {

    /** The most one request carries. Less than any client's own cut, [TranslateClient.MAX_CHARS]. */
    const val MAX_CHARS = 2_000

    /** The same in bytes: some services take the text in the address, three characters for each byte. */
    const val MAX_BYTES = 4_000

    /** The most texts in one request; DeepL takes 50 in a list. */
    const val MAX_TEXTS = 40

    /** Extra requests one piece of work may make for answers that did not match. */
    class Spare(var left: Int = 6)

    /** [texts] as they are sent in one request, and how many lines each of them takes. */
    class Joined(val text: String, val lines: List<Int>)

    /** [texts] cut into requests, in order: the places of each request's texts. */
    fun batches(texts: List<String>): List<List<Int>> {
        val out = ArrayList<List<Int>>()
        var batch = ArrayList<Int>()
        var chars = 0
        var bytes = 0
        texts.forEachIndexed { index, text ->
            val size = text.encodeToByteArray().size
            val full = batch.size >= MAX_TEXTS || chars + text.length > MAX_CHARS || bytes + size > MAX_BYTES
            if (batch.isNotEmpty() && full) {
                out += batch
                batch = ArrayList()
                chars = 0
                bytes = 0
            }
            batch.add(index)
            // The line break that follows each counts too.
            chars += text.length + 1
            bytes += size + 1
        }
        if (batch.isNotEmpty()) out += batch
        return out
    }

    fun join(texts: List<String>): Joined {
        val lines = texts.map(::linesOf)
        return Joined(lines.joinToString("\n") { it.joinToString("\n") }, lines.map { it.size })
    }

    /**
     * [answer] cut back into the translations of the texts [joined] was made
     * from, or null when its lines do not add up to theirs.
     */
    fun split(joined: Joined, answer: String): List<String>? {
        val wanted = joined.lines.sum()
        val whole = answer.trim().lines().map { it.trim() }
        // A model may put blank lines between the lines it was given.
        val lines = if (whole.size == wanted) whole else whole.filter { it.isNotEmpty() }
        if (lines.size != wanted) return null
        var next = 0
        return joined.lines.map { count -> lines.subList(next, next + count).joinToString("\n").also { next += count } }
    }

    /**
     * Each of [texts]' translations, asked for through [ask], which takes and
     * gives back one text. Null for one that could not be matched, or came
     * back empty. Throws what the first request throws; a later one that
     * fails only leaves its texts without.
     */
    fun matched(texts: List<String>, spare: Spare = Spare(), ask: (String) -> String): List<String?> {
        if (texts.isEmpty()) return emptyList()
        return halves(texts, spare, ask, first = true)
    }

    private fun halves(texts: List<String>, spare: Spare, ask: (String) -> String, first: Boolean): List<String?> {
        val joined = join(texts)
        if (!first && spare.left-- <= 0) return none(texts)
        val answer = try {
            ask(joined.text)
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            if (first) throw e
            return none(texts)
        }
        val found = split(joined, answer)
        return when {
            found != null -> found.map { it.ifBlank { null } }
            texts.size == 1 -> listOf(answer.trim().ifEmpty { null })
            else -> texts.chunked((texts.size + 1) / 2).flatMap { halves(it, spare, ask, first = false) }
        }
    }

    private fun none(texts: List<String>): List<String?> = texts.map { null }

    private fun linesOf(text: String): List<String> =
        text.lines().map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { listOf("") }
}
