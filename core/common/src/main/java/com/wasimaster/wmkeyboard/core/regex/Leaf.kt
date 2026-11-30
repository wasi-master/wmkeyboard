package com.wasimaster.wmkeyboard.core.regex

import java.util.concurrent.ConcurrentHashMap
import java.util.regex.Matcher
import java.util.regex.Pattern

/** The inline flags of a pattern (`(?i)`), as bits. */
internal object PatternFlags {
    const val IGNORE_CASE = 1
    const val UNIX_LINES = 2
    const val MULTILINE = 4
    const val DOTALL = 8
    const val UNICODE_WORDS = 16
    const val COMMENTS = 32

    /** What [GuardedRegex.compile] starts every pattern with. */
    const val DEFAULT = IGNORE_CASE

    /** The bit for flag [letter], 0 for `u` (always on), or null when there is no such flag. */
    fun bitOf(letter: Char): Int? = when (letter) {
        'i' -> IGNORE_CASE
        'd' -> UNIX_LINES
        'm' -> MULTILINE
        's' -> DOTALL
        'w' -> UNICODE_WORDS
        'x' -> COMMENTS
        'u' -> 0
        else -> null
    }

    /** [source] compiled on its own, under the flags in force where it stood. */
    fun compile(source: String, flags: Int): Pattern {
        val on = buildString {
            if (flags and UNIX_LINES != 0) append('d')
            if (flags and MULTILINE != 0) append('m')
            if (flags and DOTALL != 0) append('s')
            if (flags and UNICODE_WORDS != 0) append('w')
            if (flags and COMMENTS != 0) append('x')
        }
        val off = if (flags and IGNORE_CASE != 0) "" else "-i"
        val prefix = if (on.isEmpty() && off.isEmpty()) "" else "(?$on$off)"
        return Pattern.compile(prefix + source, Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE)
    }
}

/**
 * A piece of a pattern with nothing to choose in it: at one place in the input
 * it either fits, at one length, or does not.
 *
 * `java.util.regex` is asked whether it fits, so a piece means what it always
 * has on the phone, Unicode and case rules included. That is safe: with no
 * repeat and no choice in the piece, there is nothing for it to backtrack
 * over. Each question still costs far more than one step of [GuardedPattern],
 * so it is charged [NATIVE_STEPS], and the common answers never get that far.
 */
internal sealed class Leaf {

    /** Whether the leaf can take up no characters at all. */
    open val zeroWidth: Boolean get() = false

    /** The most characters it can take up. */
    abstract val maxWidth: Int

    /** How many characters the leaf takes up at [at], or -1 when it does not fit there. */
    abstract fun match(input: LeafInput, at: Int): Int

    /**
     * Compiles what the leaf would ask, so a piece `java.util.regex` refuses
     * shows up before typing. One it can't refuse waits until it is needed,
     * which for most is never: a grammar can hold thousands of words.
     */
    open fun prepare() = Unit

    /**
     * Whether what the leaf takes up can begin with [c], or with any character
     * past ASCII when [c] is null. True when it is not worth working out.
     */
    open fun canStartWith(c: Char?, steps: StepBudget): Boolean = true

    /**
     * A run of literal characters. [source] is how the pattern spells them and
     * [known] what they are, or null when only `java.util.regex` can say
     * (`A`).
     */
    class Text(private val source: String, private val flags: Int, private val known: String?) : Leaf() {

        private val pattern by lazy(LazyThreadSafetyMode.PUBLICATION) { PatternFlags.compile(source, flags) }
        private val ignoreCase = flags and PatternFlags.IGNORE_CASE != 0

        // With case ignored, one character can stand for up to three ("ﬃ").
        override val maxWidth: Int get() = source.length * 3

        override fun prepare() {
            if (known == null) pattern
        }

        override fun canStartWith(c: Char?, steps: StepBudget): Boolean {
            val first = known?.firstOrNull() ?: return true
            if (!ignoreCase) return if (c == null) first.code >= ASCII else first == c
            // With case ignored, "s" also stands for "ſ" and "ss" for "ß", and the other way round.
            return c == null || first.code >= ASCII || first.lowercaseChar() == c.lowercaseChar()
        }

        override fun match(input: LeafInput, at: Int): Int {
            val text = known ?: return input.lengthAt(pattern, this, at, maxWidth)
            if (!ignoreCase) return if (input.text.startsWith(text, at)) text.length else -1
            for (i in text.indices) {
                if (at + i >= input.text.length) return -1
                val mine = text[i]
                val theirs = input.text[at + i]
                // The two are the same length only while neither can fold to
                // something longer, so the first that might goes to the engine.
                if (!foldsSimply(mine) || !foldsSimply(theirs)) return input.lengthAt(pattern, this, at, maxWidth)
                if (mine != theirs && mine.lowercaseChar() != theirs.lowercaseChar()) return -1
            }
            return text.length
        }
    }

    /** One character out of many: `\w`, `[aeiou]`, `.`. What it answers is remembered. */
    class One private constructor(private val source: String, private val flags: Int) : Leaf() {

        private val pattern by lazy(LazyThreadSafetyMode.PUBLICATION) { PatternFlags.compile(source, flags) }
        private val dot = source == "."
        private val dotAll = dot && flags and PatternFlags.DOTALL != 0
        private val ascii = ByteArray(ASCII)
        private val others = ConcurrentHashMap<Int, Boolean>()

        override val maxWidth: Int get() = 2

        override fun prepare() {
            pattern
        }

        override fun match(input: LeafInput, at: Int): Int {
            if (at >= input.text.length) return -1
            val c = input.text.codePointAt(at)
            // With `s` on, ICU's full stop takes a CR and LF together.
            if (dotAll && c == '\r'.code) return input.lengthAt(pattern, this, at, 2)
            return if (holds(input.steps, c)) Character.charCount(c) else -1
        }

        override fun canStartWith(c: Char?, steps: StepBudget): Boolean =
            c == null || (dotAll && c == '\r') || holds(steps, c.code)

        private fun holds(steps: StepBudget, c: Int): Boolean {
            // A full stop takes anything but a line break, none of which is in these ranges.
            if (dot && (c in 0x20..0x7F || c >= 0x2030)) return true
            if (c < ASCII) {
                val seen = ascii[c].toInt()
                if (seen != 0) return seen == YES
            } else {
                others[c]?.let { return it }
            }
            steps.spend(NATIVE_STEPS)
            val fits = pattern.matcher(String(Character.toChars(c))).matches()
            if (c < ASCII) {
                ascii[c] = (if (fits) YES else NO).toByte()
            } else {
                if (others.size >= MAX_REMEMBERED) others.clear()
                others[c] = fits
            }
            return fits
        }

        companion object {
            private const val YES = 1
            private const val NO = 2
            private const val MAX_REMEMBERED = 512

            /** `\w` is in half of all patterns, so equal leaves are one, with one memory. */
            private val shared = ConcurrentHashMap<String, One>()
            private const val MAX_SHARED = 256

            fun of(source: String, flags: Int): One {
                val key = "$flags/$source"
                shared[key]?.let { return it }
                if (shared.size >= MAX_SHARED) shared.clear()
                return One(source, flags).also { shared[key] = it }
            }
        }
    }

    /** A place rather than a character: `^`, `$`, `\b` and the like. */
    class Edge(private val source: String, private val flags: Int) : Leaf() {

        private val pattern by lazy(LazyThreadSafetyMode.PUBLICATION) { PatternFlags.compile(source, flags) }

        override val zeroWidth: Boolean get() = true
        override val maxWidth: Int get() = 0

        override fun match(input: LeafInput, at: Int): Int {
            val fits = when (source) {
                "\\A" -> at == input.origin
                // Where the match before this one ended, or the start.
                "\\G" -> at == input.lastEnd
                "\\z" -> at == input.text.length
                "^" -> startsLine(input, at)
                "$", "\\Z" -> endsLine(input, at)
                else -> isBoundary(input, at)
            }
            return if (fits) 0 else -1
        }

        private fun startsLine(input: LeafInput, at: Int): Boolean {
            if (at == input.origin) return true
            if (flags and PatternFlags.MULTILINE == 0) return false
            // Only a lookbehind gets here, from further on. With `d` on, ICU calls all of that the start.
            if (at < input.origin && flags and PatternFlags.UNIX_LINES != 0) return true
            if (at == 0 || isWithinLine(input.text[at - 1])) return false
            if (input.text[at - 1] == '\n' && at < input.text.length) return true
            return input.holdsNear(pattern, this, at - 1, at, at + 1)
        }

        private fun endsLine(input: LeafInput, at: Int): Boolean {
            val text = input.text
            if (at == text.length) return true
            val everyLine = source == "$" && flags and PatternFlags.MULTILINE != 0
            // Otherwise only the line break that ends the text counts, which is two characters at most.
            if (isWithinLine(text[at]) || (!everyLine && at < text.length - 2)) return false
            val before = if (at > input.origin) at - 1 else at
            if (everyLine && text[at] == '\n' && text[before] != '\r') return true
            return input.holdsNear(pattern, this, before, at, at + 2)
        }

        private fun isBoundary(input: LeafInput, at: Int): Boolean {
            // `w` goes by whole words, which take the text around them to find, wherever it is tried from.
            if (flags and PatternFlags.UNICODE_WORDS != 0) return input.holdsAt(pattern, at)
            val text = input.text
            val before = if (at > input.origin) text[at - 1] else null
            val after = text.getOrNull(at)
            // Every engine agrees about ASCII.
            if ((before == null || before.code < ASCII) && (after == null || after.code < ASCII)) {
                return (isWord(before) != isWord(after)) == (source == "\\b")
            }
            if (input.origin == 0) return input.holdsAt(pattern, at)
            // It depends on the nearest character before it that is no accent,
            // and the whole text can only answer when that is in view.
            var from = at
            while (from > input.origin) {
                input.steps.spend(1)
                val c = text.codePointBefore(from)
                from -= Character.charCount(c)
                if (from >= input.origin && isBase(c)) return input.holdsAt(pattern, at)
            }
            from = minOf(at, input.origin)
            return input.holdsNear(pattern, this, from, at, at + 2)
        }

        private fun isWord(c: Char?): Boolean = c != null && (c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c == '_')

        /** Whether [c] is certain not to be an accent or a character that only changes how others look. */
        private fun isBase(c: Int): Boolean = c < ASCII || when (Character.getType(c).toByte()) {
            Character.UPPERCASE_LETTER, Character.LOWERCASE_LETTER, Character.OTHER_LETTER, Character.DECIMAL_DIGIT_NUMBER -> true
            else -> false
        }

        /** Whether [c] is in no engine's line break. */
        private fun isWithinLine(c: Char): Boolean = c !in '\n'..'\r' && c != '\u0085' && c != '\u2028' && c != '\u2029'
    }

    /** `\X` and `\R`: several characters taken as one, and never given back. */
    class Cluster(private val source: String, private val flags: Int) : Leaf() {

        private val pattern by lazy(LazyThreadSafetyMode.PUBLICATION) { PatternFlags.compile(source, flags) }

        override val maxWidth: Int get() = Int.MAX_VALUE

        override fun match(input: LeafInput, at: Int): Int = when {
            at >= input.text.length -> -1
            source == "\\R" -> lineBreak(input.text, at)
            else -> input.clusterAt(pattern, at)
        }

        private fun lineBreak(text: String, at: Int): Int = when (text[at]) {
            '\r' -> if (text.getOrNull(at + 1) == '\n') 2 else 1
            in '\n'..'\u000C', '\u0085', '\u2028', '\u2029' -> 1
            else -> -1
        }
    }

    companion object {
        private const val ASCII = 128

        /**
         * What one question to `java.util.regex` is charged. On a phone each is
         * several JNI calls, so it must not count the same as a step that only
         * reads an array.
         */
        const val NATIVE_STEPS = 25

        /**
         * True when [c], with case ignored, equals its own lower or upper case
         * and nothing else that passes this test. So two such characters can be
         * compared here, with no sharp s or ligature to think about.
         *
         * ASCII, the accented letters of Europe and Vietnam, unaccented Greek
         * without sigma (which has two small letters), Cyrillic, and from
         * Hebrew on the letters that have no case: Arabic, the Indic scripts,
         * Thai, Chinese, Japanese and Korean. The Kelvin sign, which equals
         * "k", is not here, so it goes to `java.util.regex`.
         */
        fun foldsSimply(c: Char): Boolean {
            val code = c.code
            if (code < ASCII || code in 0x400..0x481 || code in 0x48A..0x52F) return true
            if (code in 0xC0..0xFE) return code != 0xD7 && code != 0xDF && code != 0xF7
            if (code in 0x100..0x17E) return code != 0x130 && code != 0x131 && code != 0x149 && code != 0x178
            if (code in 0x1EA0..0x1EF9 || code == 0x1A0 || code == 0x1A1 || code == 0x1AF || code == 0x1B0) return true
            if (code in 0x391..0x3A1 || code in 0x3A4..0x3A9) return true
            if (code in 0x3B1..0x3C1 || code in 0x3C4..0x3C9) return true
            if (code < 0x590) return false
            return when (Character.getType(c).toByte()) {
                Character.OTHER_LETTER,
                Character.NON_SPACING_MARK,
                Character.COMBINING_SPACING_MARK,
                Character.DECIMAL_DIGIT_NUMBER,
                -> true
                else -> false
            }
        }
    }
}

/**
 * The input of one match or one search as [Leaf] asks about it, with what has
 * already been asked.
 */
internal class LeafInput(val text: String, val steps: StepBudget) {

    private val matchers = HashMap<Leaf, Matcher>()
    private val nearMatchers = HashMap<Leaf, Matcher>()

    // By the pattern's source, flags included, as patterns that share a text can share these.
    private val edges = HashMap<String, BooleanArray>()
    private val clusters = HashMap<String, BooleanArray>()
    private var reserved = 0

    /**
     * Where the text begins as far as [Leaf.Edge] can tell. A lookbehind does
     * see past it, as ICU's does.
     */
    var origin = 0

    /** Where the last match of a search ended, or 0 before the first. */
    var lastEnd = 0

    /**
     * Takes [words] of the memory there is for dead ends, or gives it back when
     * negative. False when there is not enough. Every pattern that shares this
     * text, and every lookaround and atomic group in it, comes out of the same.
     */
    fun reserve(words: Int): Boolean {
        if (reserved + words > MAX_RESERVED) return false
        reserved += words
        return true
    }

    /**
     * How many characters [pattern], which is [leaf]'s, takes up right at
     * [at], or -1. It can take up [width] at most, and only those are handed
     * over: Android copies all the text it is given on every call.
     */
    fun lengthAt(pattern: Pattern, leaf: Leaf, at: Int, width: Int): Int {
        steps.spend(Leaf.NATIVE_STEPS)
        val piece = text.substring(at, minOf(at + width, text.length))
        if (matchers.size >= MAX_MATCHERS) matchers.clear()
        val matcher = matchers.getOrPut(leaf) { pattern.matcher(piece) }
        matcher.reset(piece)
        return if (matcher.lookingAt()) matcher.end() else -1
    }

    /** How many characters there are from [at] to the end of the grapheme cluster it is in. */
    fun clusterAt(pattern: Pattern, at: Int): Int {
        val ends = clusters.getOrPut(pattern.pattern()) {
            val found = BooleanArray(text.length + 1)
            val matcher = pattern.matcher(text)
            do {
                steps.spend(Leaf.NATIVE_STEPS)
                val more = matcher.find()
                if (more) found[matcher.end()] = true
            } while (more)
            found
        }
        var end = at + 1
        while (end < text.length && !ends[end]) end++
        steps.spend(end - at)
        return end - at
    }

    /**
     * Whether the empty [pattern], which is [leaf]'s, holds at [at]. It can
     * only depend on the text between [from] and [to], so only that is handed
     * over.
     */
    fun holdsNear(pattern: Pattern, leaf: Leaf, from: Int, at: Int, to: Int): Boolean {
        steps.spend(Leaf.NATIVE_STEPS)
        val piece = text.substring(from, minOf(to, text.length))
        if (nearMatchers.size >= MAX_MATCHERS) nearMatchers.clear()
        val matcher = nearMatchers.getOrPut(leaf) { pattern.matcher(piece).useAnchoringBounds(false).useTransparentBounds(true) }
        matcher.reset(piece).region(at - from, piece.length)
        return matcher.lookingAt()
    }

    /** Whether the empty [pattern] holds at [at]. One pass finds every place it does. */
    fun holdsAt(pattern: Pattern, at: Int): Boolean {
        val places = edges.getOrPut(pattern.pattern()) {
            val found = BooleanArray(text.length + 1)
            val matcher = pattern.matcher(text)
            do {
                steps.spend(Leaf.NATIVE_STEPS)
                val more = matcher.find()
                if (more) found[matcher.start()] = true
            } while (more)
            found
        }
        return places[at]
    }

    private companion object {
        /** Matchers to keep, each with memory of its own in native code. A big grammar could use thousands. */
        const val MAX_MATCHERS = 256

        /** Words of dead ends for one text: 16 MB. */
        const val MAX_RESERVED = 1 shl 21
    }
}
