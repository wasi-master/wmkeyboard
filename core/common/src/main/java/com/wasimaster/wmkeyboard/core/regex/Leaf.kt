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

    /** Compiles what the leaf would ask, so a piece `java.util.regex` refuses shows up before typing. */
    abstract fun prepare()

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
            pattern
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
            return if (holds(input, c)) Character.charCount(c) else -1
        }

        private fun holds(input: LeafInput, c: Int): Boolean {
            // A full stop takes anything but a line break, none of which is in these ranges.
            if (dot && (c in 0x20..0x7F || c >= 0x2030)) return true
            if (c < ASCII) {
                val seen = ascii[c].toInt()
                if (seen != 0) return seen == YES
            } else {
                others[c]?.let { return it }
            }
            input.steps.spend(NATIVE_STEPS)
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

        override fun prepare() {
            pattern
        }

        override fun match(input: LeafInput, at: Int): Int {
            val text = input.text
            val fits = when {
                source == "\\A" -> at == 0
                // Where the match before this one ended, or the start.
                source == "\\G" -> at == input.lastEnd
                source == "\\z" -> at == text.length
                source == "^" && flags and PatternFlags.MULTILINE == 0 -> at == 0
                source == "^" && (at == 0 || isPrintableAscii(text[at - 1])) -> at == 0
                (source == "$" || source == "\\Z") && at == text.length -> true
                (source == "$" || source == "\\Z") && isPrintableAscii(text[at]) -> false
                isPlainBoundary(text, at) -> (wordAt(text, at - 1) != wordAt(text, at)) == (source == "\\b")
                else -> input.holdsAt(pattern, this, at)
            }
            return if (fits) 0 else -1
        }

        /** Whether this is `\b` or `\B` between ASCII characters, which every engine agrees on. */
        private fun isPlainBoundary(text: String, at: Int): Boolean =
            (source == "\\b" || source == "\\B") && flags and PatternFlags.UNICODE_WORDS == 0 &&
                (at == 0 || text[at - 1].code < ASCII) && (at == text.length || text[at].code < ASCII)

        private fun wordAt(text: String, at: Int): Boolean {
            val c = text.getOrNull(at) ?: return false
            return c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c == '_'
        }

        private fun isPrintableAscii(c: Char): Boolean = c in ' '..'~'
    }

    /** `\X` and `\R`: several characters taken as one, and never given back. */
    class Cluster(private val source: String, private val flags: Int) : Leaf() {

        private val pattern by lazy(LazyThreadSafetyMode.PUBLICATION) { PatternFlags.compile(source, flags) }

        override val maxWidth: Int get() = Int.MAX_VALUE

        override fun prepare() {
            pattern
        }

        override fun match(input: LeafInput, at: Int): Int = when {
            at >= input.text.length -> -1
            source == "\\R" -> lineBreak(input.text, at)
            else -> input.clusterAt(pattern, this, at)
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
    private val edges = HashMap<Leaf, BooleanArray>()
    private val clusters = HashMap<Leaf, BooleanArray>()

    /** Where the last match of a search ended, or 0 before the first. */
    var lastEnd = 0

    /**
     * How many characters [pattern], which is [leaf]'s, takes up right at
     * [at], or -1. It can take up [width] at most, and only those are handed
     * over: Android copies all the text it is given on every call.
     */
    fun lengthAt(pattern: Pattern, leaf: Leaf, at: Int, width: Int): Int {
        steps.spend(Leaf.NATIVE_STEPS)
        val piece = text.substring(at, minOf(at + width, text.length))
        val matcher = matchers.getOrPut(leaf) { pattern.matcher(piece) }
        matcher.reset(piece)
        return if (matcher.lookingAt()) matcher.end() else -1
    }

    /** How many characters there are from [at] to the end of the grapheme cluster it is in. */
    fun clusterAt(pattern: Pattern, leaf: Leaf, at: Int): Int {
        val ends = clusters.getOrPut(leaf) {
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

    /** Whether the empty [pattern], which is [leaf]'s, holds at [at]. One pass finds every place it does. */
    fun holdsAt(pattern: Pattern, leaf: Leaf, at: Int): Boolean {
        val places = edges.getOrPut(leaf) {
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
}
