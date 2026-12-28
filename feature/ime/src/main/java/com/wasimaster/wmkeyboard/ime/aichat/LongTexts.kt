package com.wasimaster.wmkeyboard.ime.aichat

import com.wasimaster.wmkeyboard.core.aichat.AiChatConversation
import com.wasimaster.wmkeyboard.core.aichat.AiChatMessage
import java.text.Normalizer
import kotlin.math.ln

/**
 * Fits a long text into a model that can't read all of it, by handing over the
 * passages that have to do with the question (#1880).
 *
 * A model on the phone reads about 4,096 tokens, its own instructions
 * included, and a long Wikipedia article is ten times that: the run failed
 * with "too long", or on LiteRT-LM with an error that blamed the memory. So the
 * text is cut into passages, each is scored against the question by the words
 * they share (BM25, no model of its own to load), and the best ones go in, in
 * the order the text has them, with its opening always among them.
 *
 * Pure functions, so the tests need no phone.
 */
internal object LongTexts {

    /**
     * What one message sends: [text] in place of the message as it was
     * written, and [leftOut], the earlier messages (by index) whose long texts
     * stay out of the transcript this time. [cut] says anything went at all.
     */
    class Sent(val text: String, val leftOut: Set<Int>, val cut: Boolean)

    /** The text of a passage's stand-in: something was left out here. */
    private const val GAP = "[…]"

    /** Told to the model above the passages, in English like every frame in [AskAiContext]. */
    private const val NOTE = "(Parts of a longer text, picked for the question. $GAP marks what was left out.)\n"

    /** What stands in the transcript for an earlier message's text. */
    private const val EARLIER = "(A long text. The parts of it that matter now are in the newest message.)"

    private const val PASSAGE_CHARS = 600
    private const val HEADING_CHARS = 80

    /** The share of the room the text's opening may take, which says what it is about. */
    private const val HEAD_SHARE = 4

    /**
     * What the newest message of [conversation] sends to a model with [room]
     * tokens left for it. [user] is that message as it would go otherwise, any
     * pages read for it included.
     *
     * A question about a text attached earlier gets that text's passages for
     * the question asked now, when the text was too long to be there whole.
     */
    fun fit(conversation: AiChatConversation?, user: String, room: Int): Sent {
        val messages = conversation?.messages.orEmpty()
        val newest = messages.indexOfLast { it.role == AiChatMessage.ROLE_USER && !it.failed }
        if (newest < 0) return Sent(user, emptySet(), cut = false)
        val earlier = (0 until newest).filter { index ->
            val message = messages[index]
            message.role == AiChatMessage.ROLE_USER && !message.failed &&
                textsOf(message).isNotEmpty() && tokens(message.promptText()) > room
        }.toSet()
        val asked = messages[newest]
        val own = textsOf(asked)
        val message = when {
            own.isNotEmpty() -> shrink(user, asked.content, own, room)
            earlier.isNotEmpty() -> {
                val source = messages[earlier.max()]
                val text = textsOf(source).joinToString("\n\n")
                // "And when did he die?" may share no word with the text.
                // The question before it says what is being talked about.
                val question = asked.content.takeIf { matches(text, it) } ?: "${source.content}\n${asked.content}"
                user + "\n\n<text>\n" + pick(text, question, room - tokens(user)) + "\n</text>"
            }
            else -> user
        }
        return Sent(message, earlier, cut = message != user)
    }

    /** [message] as the transcript has it when its long texts are left out. */
    fun withoutTexts(message: AiChatMessage): AiChatMessage = message.copy(
        attachment = if (message.attachment.isBlank()) "" else EARLIER,
        files = message.files.map { if (it.isText && it.text.isNotBlank()) it.copy(text = EARLIER) else it },
    )

    private fun textsOf(message: AiChatMessage): List<String> =
        (listOf(message.attachment) + message.files.filter { it.isText }.map { it.text }).filter { it.isNotBlank() }

    /**
     * [message] with each of [texts] in it cut to the passages that go with
     * [question], so that the whole comes to about [room] tokens. Unchanged
     * when it fits. The texts share the room by their length.
     */
    fun shrink(message: String, question: String, texts: List<String>, room: Int): String {
        val whole = tokens(message)
        if (whole <= room) return message
        val long = texts.sumOf(::tokens).coerceAtLeast(1)
        val free = (room - (whole - long)).coerceAtLeast(0)
        var out = message
        for (text in texts) {
            val share = (free.toLong() * tokens(text) / long).toInt()
            val at = out.indexOf(text)
            if (at >= 0) out = out.replaceRange(at, at + text.length, pick(text, question, share))
        }
        return out
    }

    /**
     * The passages of [text] that go with [question], in the text's order, up
     * to [room] as [cost] counts it. The whole text when it fits. A question
     * that shares no word with it ("sum this up") gets its opening and
     * passages from all through it.
     */
    fun pick(text: String, question: String, room: Int, cost: (String) -> Int = ::tokens): String {
        if (cost(text) <= room) return text
        val passages = passages(text)
        val costs = passages.map { cost(it) + 1 }
        var left = room - cost(NOTE)
        val taken = sortedSetOf<Int>()
        fun take(index: Int): Boolean {
            // A gap mark may follow each one.
            val price = costs[index] + cost(GAP) + 1
            if (index in taken || price > left) return false
            taken += index
            left -= price
            return true
        }
        val head = room / HEAD_SHARE
        var opening = 0
        for (index in passages.indices) {
            opening += costs[index]
            if (opening > head || !take(index)) break
        }
        val scores = scores(passages, question)
        passages.indices.filter { scores[it] > 0 }.sortedByDescending { scores[it] }.forEach { take(it) }
        spread(passages.size).forEach { take(it) }
        if (taken.isEmpty()) return text.take(fitting(text, room, cost))
        return buildString {
            append(NOTE)
            var last = -1
            for (index in taken) {
                if (index != last + 1) append(GAP).append('\n')
                append(passages[index]).append('\n')
                last = index
            }
            if (last != passages.lastIndex) append(GAP)
        }.trimEnd()
    }

    /** Whether [text] shares a word with [question]. */
    fun matches(text: String, question: String): Boolean {
        val asked = terms(question).toSet()
        return asked.isNotEmpty() && terms(text).any { it in asked }
    }

    /**
     * About how many tokens [text] is to a model. A Latin letter is a quarter
     * of one or so, an accented or a Cyrillic one half, and a script written
     * without an alphabet's few letters takes one or more a character. Counted
     * a little high: too short is an answer, too long is an error.
     */
    fun tokens(text: String): Int {
        var tenths = 0L
        for (c in text) {
            tenths += when {
                c.code < 0x80 -> if (c.isLetterOrDigit() || c == ' ') 3 else 6
                c.code < 0x0700 -> 6
                c in '\u3000'..'\u9FFF' || c in '\uAC00'..'\uD7AF' -> 10
                else -> 14
            }
        }
        return ((tenths + 9) / 10).toInt()
    }

    /**
     * The window a model has: the Context size setting, or [fallback] for a
     * file that chooses itself, and never past what its name says it was built
     * for (`…_ekv1280.litertlm`).
     */
    fun window(fileName: String, contextTokens: Int, fallback: Int): Int {
        val asked = if (contextTokens > 0) contextTokens else fallback
        val built = BUILT_FOR.find(fileName)?.groupValues?.get(1)?.toIntOrNull() ?: return asked
        return minOf(asked, built)
    }

    /** How much of [window] is left for a message beside [system]'s instructions and the answer. */
    fun room(window: Int, system: String): Int =
        (window - (window / 4).coerceAtMost(ANSWER_TOKENS) - tokens(system)).coerceAtLeast(window / 6)

    /** [text]'s paragraphs, a heading kept with what it heads and a long one split at sentence ends. */
    internal fun passages(text: String): List<String> {
        val out = ArrayList<String>()
        val heading = StringBuilder()
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            if (line.length <= HEADING_CHARS && line.last() !in SENTENCE_ENDS) {
                // Lines this short in a row are a list, not one heading after another.
                if (heading.length + line.length > PASSAGE_CHARS) {
                    out += heading.toString().trimEnd()
                    heading.clear()
                }
                heading.append(line).append('\n')
                continue
            }
            var rest = line
            while (rest.length > PASSAGE_CHARS) {
                val end = splitAt(rest)
                out += heading.toString() + rest.substring(0, end).trim()
                heading.clear()
                rest = rest.substring(end).trim()
            }
            if (rest.isNotEmpty()) out += heading.toString() + rest
            heading.clear()
        }
        if (heading.isNotBlank()) out += heading.toString().trimEnd()
        return out
    }

    /** Where a paragraph past [PASSAGE_CHARS] is split: after a sentence, else at a space, else where it must. */
    private fun splitAt(text: String): Int {
        for (i in PASSAGE_CHARS - 1 downTo PASSAGE_CHARS / 3) {
            val c = text[i]
            // A full stop inside 3.14 or example.com ends nothing.
            if (c in SENTENCE_ENDS && (c.code >= 0x80 || i + 1 >= text.length || text[i + 1].isWhitespace())) return i + 1
        }
        val space = text.lastIndexOf(' ', PASSAGE_CHARS - 1)
        if (space > PASSAGE_CHARS / 3) return space
        return if (text[PASSAGE_CHARS - 1].isHighSurrogate()) PASSAGE_CHARS - 1 else PASSAGE_CHARS
    }

    /** BM25 of each passage for [question]; all zero when they share no word. */
    private fun scores(passages: List<String>, question: String): DoubleArray {
        val asked = terms(question).toSet()
        val out = DoubleArray(passages.size)
        if (asked.isEmpty()) return out
        val counted = passages.map { passage -> terms(passage) }
        val average = counted.sumOf { it.size }.toDouble().coerceAtLeast(1.0) / counted.size
        for (term in asked) {
            val counts = counted.map { words -> words.count { it == term } }
            val holding = counts.count { it > 0 }
            if (holding == 0) continue
            val rarity = ln(1 + (passages.size - holding + 0.5) / (holding + 0.5))
            for (i in out.indices) {
                val n = counts[i]
                if (n > 0) out[i] += rarity * n * (K1 + 1) / (n + K1 * (1 - B + B * counted[i].size / average))
            }
        }
        return out
    }

    /**
     * [text]'s words for matching: lowercase, accents off, and only the start
     * of a long one, so `artículos` meets `artículo` and `founded` meets
     * `founder` with no stemmer per language. A script that puts no spaces
     * between words is matched by pairs of characters.
     */
    internal fun terms(text: String): List<String> {
        val folded = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
        val out = ArrayList<String>()
        val word = StringBuilder()
        fun flush() {
            if (word.length > 1) out += word.take(STEM_CHARS).toString()
            word.clear()
        }
        var before = ' '
        for (c in folded) {
            if (unspaced(c)) {
                flush()
                if (unspaced(before)) out += "$before$c"
            } else if (c.isLetterOrDigit()) {
                word.append(c)
            } else if (c.category != CharCategory.NON_SPACING_MARK || c.code >= 0x0370) {
                // A vowel sign in Bengali or Hindi is part of its word.
                if (c.category == CharCategory.NON_SPACING_MARK || c.category == CharCategory.COMBINING_SPACING_MARK) {
                    word.append(c)
                } else {
                    flush()
                }
            }
            before = c
        }
        flush()
        return out
    }

    private fun unspaced(c: Char): Boolean =
        c in '\u3040'..'\u30FF' || c in '\u3400'..'\u9FFF' || c in '\u0E00'..'\u0E7F'

    /** Every index below [size], spread out: the ends and the middle first, then between them. */
    private fun spread(size: Int): List<Int> {
        val out = LinkedHashSet<Int>()
        var step = size
        while (step > 1) {
            step = (step + 1) / 2
            for (i in 0 until size step step) out += i
        }
        return out.toList()
    }

    private fun fitting(text: String, room: Int, cost: (String) -> Int): Int {
        var end = text.length
        while (end > 0 && cost(text.substring(0, end)) > room) end = end * 3 / 4
        if (end > 0 && end < text.length && text[end - 1].isHighSurrogate()) end--
        return end
    }

    private val BUILT_FOR = Regex("ekv(\\d+)")
    private const val SENTENCE_ENDS = ".!?。！？।؟"
    private const val STEM_CHARS = 6
    private const val ANSWER_TOKENS = 1_024
    private const val K1 = 1.2
    private const val B = 0.75
}
