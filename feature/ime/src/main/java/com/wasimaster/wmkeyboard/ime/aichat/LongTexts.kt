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
     * stay out of the transcript this time. Messages before [from] stay out of
     * it whole. [cut] says anything went at all.
     */
    class Sent(val text: String, val leftOut: Set<Int>, val cut: Boolean, val from: Int = 0)

    /** The text of a passage's stand-in: something was left out here. */
    private const val GAP = "[…]"

    /** Told to the model above the passages, in English like every frame in [AskAiContext]. */
    private const val NOTE = "(Parts of a longer text, picked for the question. $GAP marks what was left out.)\n"

    /** What stands in the transcript for an earlier message's text, whether or not any of it was picked. */
    private const val EARLIER = "(A long text, left out here. If parts of it go with the newest message, they are there.)"

    private const val PASSAGE_CHARS = 600
    private const val HEADING_CHARS = 80

    /** The share of the room the text's opening may take, which says what it is about. */
    private const val HEAD_SHARE = 4

    /** A text past this share of the room is a long one, which can be left out and picked from. */
    private const val LONG_SHARE = 4

    /** Of the texts attached earlier, how many are looked through for one question: the newest. */
    private const val EARLIER_TEXTS = 3

    /** Below this many tokens a text's passages say nothing, and it is left out. */
    private const val LEAST_PASSAGES = 80

    /** What a turn costs besides its words. */
    private const val TURN_TOKENS = 8

    /**
     * What the newest message of [conversation] sends to a model with [room]
     * tokens for it and for the conversation before it. [user] is that message
     * as it would go otherwise, any pages read for it included. [full] gives
     * the whole of a text that a message keeps only a part of.
     *
     * While everything fits, everything goes. Once it does not, the long texts
     * attached earlier leave the transcript and their passages for the question
     * asked now go with it, beside whatever text it brings of its own. What was
     * said before may take half the room, the newest of it.
     */
    fun fit(conversation: AiChatConversation?, user: String, room: Int, full: (String) -> String = { it }): Sent {
        val messages = conversation?.messages.orEmpty()
        val newest = messages.indexOfLast { it.role == AiChatMessage.ROLE_USER && !it.failed }
        if (newest < 0) return Sent(user, emptySet(), cut = false)
        val before = (0 until newest).filter { !messages[it].failed }
        val asked = messages[newest]
        val context = askedBefore(messages, newest)
        val said = before.sumOf { tokens(messages[it].promptText()) + TURN_TOKENS }
        if (said + tokens(user) <= room) {
            val more = more(conversation, full, room - said - tokens(user), ::tokens)
            return Sent(user + more, emptySet(), cut = more.isNotEmpty())
        }
        val long = room / LONG_SHARE
        val leftOut = before.filter { index ->
            messages[index].role == AiChatMessage.ROLE_USER && textsOf(messages[index]).sumOf(::tokens) > long
        }.toSet()
        val own = textsOf(asked)
        if (leftOut.isEmpty() && own.sumOf(::tokens) <= long) return Sent(user, emptySet(), cut = false)

        // The newest turns that fit half the room, from a question on: a
        // transcript that opens on an answer reads as nonsense.
        var spent = 0
        var from = newest
        for (index in before.asReversed()) {
            val turn = messages[index].let { if (index in leftOut) withoutTexts(it) else it }
            val price = tokens(turn.promptText()) + TURN_TOKENS
            if (spent + price > room / 2) break
            spent += price
            from = index
        }
        while (from < newest && messages[from].role != AiChatMessage.ROLE_USER) {
            if (!messages[from].failed) spent -= tokens(messages[from].promptText()) + TURN_TOKENS
            from++
        }
        if (from == (before.firstOrNull() ?: newest)) from = 0

        val left = room - spent
        val sources = leftOut.sortedDescending().flatMap { textsOf(messages[it]) }.take(EARLIER_TEXTS)
        val message = if (own.isEmpty() || sources.isEmpty()) {
            shrink(user, asked.content, own, left, full)
        } else {
            shrink(user, asked.content, own, maxOf(left / 2, left - sources.sumOf(::tokens)), full)
        }
        val out = StringBuilder(message)
        var free = left - tokens(message)
        // The shortest first, so that what one does not need goes to the next.
        sources.sortedBy { it.length }.forEachIndexed { at, stored ->
            val share = free / (sources.size - at) - TURN_TOKENS
            if (share < LEAST_PASSAGES) return@forEachIndexed
            val passages = pick(full(stored), asked.content, share, context = context)
            out.append(framed(passages))
            free -= tokens(passages) + TURN_TOKENS
        }
        val text = out.toString()
        return Sent(text, leftOut, cut = text != user || from > 0, from = from)
    }

    /**
     * What to add to the newest message when an earlier one keeps only the
     * part of its text that went with its own question: the passages of the
     * whole text that this question is about and the kept part does not have,
     * up to [room] as [cost] counts it. Empty when there are none.
     */
    fun more(conversation: AiChatConversation?, full: (String) -> String, room: Int, cost: (String) -> Int): String {
        val messages = conversation?.messages.orEmpty()
        val newest = messages.indexOfLast { it.role == AiChatMessage.ROLE_USER && !it.failed }
        if (newest <= 0) return ""
        val context = askedBefore(messages, newest)
        var left = room - TURN_TOKENS
        val out = StringBuilder()
        for (index in (0 until newest).reversed()) {
            if (messages[index].failed) continue
            for (stored in textsOf(messages[index])) {
                val whole = full(stored)
                if (whole == stored) continue
                val passages = passages(whole)
                val scores = scores(passages, messages[newest].content, context)
                val taken = sortedSetOf<Int>()
                left -= cost(NOTE)
                passages.indices.filter { scores[it] > 0 && passages[it] !in stored }
                    .sortedByDescending { scores[it] }
                    .forEach {
                        val price = cost(passages[it]) + cost(GAP) + 2
                        if (price <= left) {
                            taken += it
                            left -= price
                        }
                    }
                if (taken.isNotEmpty()) out.append(framed(laidOut(passages, taken)))
            }
        }
        return out.toString()
    }

    private fun framed(passages: String): String = "\n\n<text>\n$passages\n</text>"

    /** The questions asked just before the one at [newest], which say what "he" and "it" are in it. */
    private fun askedBefore(messages: List<AiChatMessage>, newest: Int): String =
        messages.take(newest).filter { it.role == AiChatMessage.ROLE_USER && !it.failed }
            .takeLast(2).joinToString("\n") { it.content }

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
    fun shrink(
        message: String,
        question: String,
        texts: List<String>,
        room: Int,
        full: (String) -> String = { it },
    ): String {
        val whole = tokens(message)
        if (whole <= room || texts.isEmpty()) return message
        val long = texts.sumOf(::tokens).coerceAtLeast(1)
        val free = (room - (whole - long)).coerceAtLeast(0)
        var out = message
        for (text in texts) {
            val share = (free.toLong() * tokens(text) / long).toInt()
            val at = out.indexOf(text)
            if (at >= 0) out = out.replaceRange(at, at + text.length, pick(full(text), question, share))
        }
        return out
    }

    /**
     * The passages of [text] that go with [question], in the text's order, up
     * to [room] as [cost] counts it. The whole text when it fits. The opening
     * always goes, cut short if need be. A question with no word of its own in
     * the text ("sum this up") gets passages from all through it. The words of
     * [context], asked before, count for less than the question's.
     */
    fun pick(
        text: String,
        question: String,
        room: Int,
        cost: (String) -> Int = ::tokens,
        context: String = "",
    ): String {
        if (cost(text) <= room) return text
        val gap = cost(GAP) + 2
        val head = room / HEAD_SHARE
        val passages = passages(text.removePrefix(NOTE)).toMutableList()
        if (passages.isNotEmpty() && cost(passages[0]) + gap > head) {
            val first = passages[0]
            val end = opening(first, head - gap, cost)
            if (end in 1 until first.length) {
                passages[0] = first.substring(0, end).trimEnd()
                passages.add(1, first.substring(end).trimStart())
            }
        }
        val costs = passages.map { cost(it) + gap }
        var left = room - cost(NOTE)
        val taken = sortedSetOf<Int>()
        fun take(index: Int): Boolean {
            if (index in taken || costs[index] > left) return false
            taken += index
            left -= costs[index]
            return true
        }
        var opening = 0
        for (index in passages.indices) {
            opening += costs[index]
            if (opening > head || !take(index)) break
        }
        val scores = scores(passages, question, context)
        passages.indices.filter { scores[it] > 0 }.sortedByDescending { scores[it] }.forEach { take(it) }
        spread(passages.size).forEach { take(it) }
        if (taken.isEmpty()) return text.take(fitting(text, room, cost))
        return laidOut(passages, taken)
    }

    /** The [taken] passages in the text's order, with a mark wherever something is missing. */
    private fun laidOut(passages: List<String>, taken: Collection<Int>): String = buildString {
        append(NOTE)
        var last = -1
        for (index in taken) {
            // A text that was picked from before has marks of its own.
            if (index != last + 1 && !passages[index].startsWith(GAP)) append(GAP).append('\n')
            append(passages[index]).append('\n')
            last = index
        }
        if (last != passages.lastIndex) append(GAP)
    }.trimEnd()

    /** How much of [passage] fits [room], to the end of a word where it has words. */
    private fun opening(passage: String, room: Int, cost: (String) -> Int): Int {
        val end = fitting(passage, room, cost)
        if (end == passage.length) return end
        val space = passage.lastIndexOf(' ', end)
        return if (space > end / 2) space else end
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

    /**
     * BM25 of each passage for [question], and at a lower weight for
     * [context]; all zero when they share no word. A word found all through
     * the text ("the", or its own subject) says nothing about where to look,
     * so it does not count.
     */
    private fun scores(passages: List<String>, question: String, context: String = ""): DoubleArray {
        val weights = LinkedHashMap<String, Double>()
        for (term in terms(question)) if (weights.size < ASKED_TERMS) weights[term] = 1.0
        for (term in terms(context)) if (weights.size < ASKED_TERMS) weights.putIfAbsent(term, CONTEXT_WEIGHT)
        val out = DoubleArray(passages.size)
        if (weights.isEmpty() || passages.isEmpty()) return out
        val lengths = IntArray(passages.size)
        val holding = HashMap<String, Int>()
        val counted = passages.mapIndexed { i, passage ->
            val counts = HashMap<String, Int>()
            for (word in terms(passage)) {
                lengths[i]++
                if (word in weights) counts[word] = (counts[word] ?: 0) + 1
            }
            for (word in counts.keys) holding[word] = (holding[word] ?: 0) + 1
            counts
        }
        val average = lengths.sum().toDouble().coerceAtLeast(1.0) / passages.size
        val common = if (passages.size < FEW_PASSAGES) passages.size else passages.size / COMMON_SHARE
        for (i in out.indices) {
            for ((word, n) in counted[i]) {
                val held = holding.getValue(word)
                if (held > common) continue
                val rarity = ln(1 + (passages.size - held + 0.5) / (held + 0.5))
                out[i] += weights.getValue(word) * rarity * n * (K1 + 1) / (n + K1 * (1 - B + B * lengths[i] / average))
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
                if (c != TATWEEL) word.append(c)
            } else if (c.category == CharCategory.NON_SPACING_MARK || c.category == CharCategory.COMBINING_SPACING_MARK) {
                // A vowel sign in Bengali or Hindi is part of its word.
                if (!accent(c)) word.append(c)
            } else {
                flush()
            }
            before = c
        }
        flush()
        return out
    }

    private fun unspaced(c: Char): Boolean =
        c in '\u3040'..'\u30FF' || c in '\u3400'..'\u9FFF' ||
            // Thai and Lao, Burmese, Khmer.
            (c in '\u0E00'..'\u0EFF' || c in '\u1000'..'\u109F' || c in '\u1780'..'\u17FF') && c !in SENTENCE_ENDS

    /** A mark people write or leave out: Latin, Greek and Cyrillic accents, Hebrew points, Arabic vowels and hamzas. */
    private fun accent(mark: Char): Boolean =
        mark.code < 0x0370 || mark in '\u0591'..'\u05C7' || mark in '\u064B'..'\u065F' || mark == '\u0670'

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
    private const val SENTENCE_ENDS = ".!?。！？।؟။។៕"
    private const val STEM_CHARS = 6

    /** The Arabic stretching character, which is no letter of the word. */
    private const val TATWEEL = '\u0640'

    /** The most words of a question that are looked for: a pasted page is a question too. */
    private const val ASKED_TERMS = 400

    /** What a word of the questions before counts for, beside 1 for one of this question. */
    private const val CONTEXT_WEIGHT = 0.4

    /** A word in more than one passage in this many is found all through the text. */
    private const val COMMON_SHARE = 4

    /** Fewer passages than this are too few to say which word is common. */
    private const val FEW_PASSAGES = 8
    private const val ANSWER_TOKENS = 1_024
    private const val K1 = 1.2
    private const val B = 0.75
}
