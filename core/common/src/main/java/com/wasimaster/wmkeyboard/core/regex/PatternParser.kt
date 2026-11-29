package com.wasimaster.wmkeyboard.core.regex

/** What a pattern is made of, once [PatternParser] has read it. */
internal sealed interface Node {

    /** One [Leaf]: text, a character class, or a position such as `\b`. */
    class Single(val leaf: Leaf) : Node

    /** Each of [items] in turn. */
    class Sequence(val items: List<Node>) : Node

    /** The first of [branches] that leads to a match. */
    class Choice(val branches: List<Node>) : Node

    /** Capturing group number [index]. */
    class Group(val index: Int, val body: Node) : Node

    /** [body] from [min] to [max] times, as many as it can unless [lazy]. */
    class Repeat(val body: Node, val min: Int, val max: Int, val lazy: Boolean) : Node

    /** `(?>…)` and the possessive repeats: once [body] fits, it never gives any of it back. */
    class Atomic(val body: Node) : Node

    /** A lookahead or a lookbehind, and the negated forms of both. */
    class Look(val body: Node, val behind: Boolean, val negated: Boolean) : Node

    /** `\1` or `\k<name>`: what group [index] caught, again. */
    class Back(val index: Int, val ignoreCase: Boolean) : Node
}

/** The pattern is not one [PatternParser] reads, although `java.util.regex` took it. */
internal class UnreadablePattern : RuntimeException() {
    override fun fillInStackTrace(): Throwable = this
}

/**
 * Reads a regular expression into [Node]s, so that [GuardedPattern] can run it.
 *
 * It follows ICU's own grammar (`regexcst.txt` and `RegexCompile::nextChar`),
 * because ICU is what `java.util.regex` is on Android. It only has to find
 * where each piece starts and ends. What a piece means, such as which letters
 * `\w` or `[[:alpha:]--[aeiou]]` holds, stays with `java.util.regex` (see
 * [Leaf]). The source must already have compiled there: this reads correct
 * patterns and does not explain broken ones.
 */
internal class PatternParser(private val source: String, private var flags: Int = PatternFlags.DEFAULT) {

    /** How many capturing groups the pattern has. Complete once [parse] returns. */
    var groupCount = 0
        private set

    /** True once a `\1` or a `\k<name>` has been read. */
    var hasBackreference = false
        private set

    /** The named groups' numbers, by name. Complete once [parse] returns. */
    val names = HashMap<String, Int>()

    // The scanner. [pos] is the next unread character; the rest is the current
    // token and what decides how the next one is read.
    private var pos = 0
    private var quoting = false
    private var escaped = false
    private var hashComments = true
    private var ch = END
    private var quoted = false
    private var inQuotes = false
    private var from = 0
    private var to = 0

    fun parse(): Node {
        advance()
        val node = alternatives(0)
        if (ch != END) throw UnreadablePattern()
        return node
    }

    // ---- grammar ----

    private fun alternatives(depth: Int): Node {
        if (depth > MAX_DEPTH) throw UnreadablePattern()
        val branches = arrayListOf(sequence(depth))
        while (at('|')) {
            advance()
            branches += sequence(depth)
        }
        return branches.singleOrNull() ?: Node.Choice(branches)
    }

    private fun sequence(depth: Int): Node {
        val items = ArrayList<Node>()
        // Characters in a row are one piece of text, as they are to ICU: with
        // case ignored, "ss" matches "ß", which no single "s" does. A quantifier
        // takes the last character out of the run and applies to that alone.
        val run = ArrayList<Piece>()
        fun flush() {
            if (run.isNotEmpty()) items += text(run)
            run.clear()
        }
        while (true) {
            skipComments()
            if (ch == END || at('|') || at(')')) break
            val piece = literal()
            if (piece != null) {
                skipComments()
                if (atQuantifier()) {
                    flush()
                    items += quantified(text(listOf(piece)))
                } else {
                    run += piece
                }
                continue
            }
            flush()
            // Null is `(?i)` and the like: it changes [flags] and matches nothing.
            val atom = atom(depth) ?: continue
            skipComments()
            items += if (atQuantifier()) quantified(atom) else atom
        }
        flush()
        return items.singleOrNull() ?: Node.Sequence(items)
    }

    /** One literal character: how the pattern spells it, and which it is when that is plain to see. */
    private class Piece(val source: String, val value: Int?)

    private fun text(pieces: List<Piece>): Node {
        val known = if (pieces.all { it.value != null }) {
            buildString { for (piece in pieces) appendCodePoint(piece.value ?: 0) }
        } else {
            null
        }
        return Node.Single(Leaf.Text(pieces.joinToString("") { it.source }, flags, known))
    }

    /** Takes the current token as a literal character, or returns null and leaves it alone. */
    private fun literal(): Piece? {
        if (quoted) {
            val piece = if (inQuotes) Piece(spelledOut(ch), ch) else Piece(source.substring(from, to), null)
            advance()
            return piece
        }
        if (at('\\')) {
            val next = peek()
            if (next == 'N'.code) {
                val start = from
                advance()
                val end = skipName()
                return Piece(source.substring(start, end), null)
            }
            if (next < 0) throw UnreadablePattern()
            if (next < ASCII && next.toChar() in CLASS_ESCAPES) return null
            val start = from
            advance()
            // `\.` is a full stop. A letter after the backslash is left to ICU.
            val piece = Piece(source.substring(start, to), ch.takeIf { it < ASCII && !it.toChar().isLetterOrDigit() })
            advance()
            return piece
        }
        if (at('[') || at('(') || at('.') || at('^') || at('$')) return null
        if (atQuantifier()) throw UnreadablePattern()
        val piece = Piece(source.substring(from, to), ch)
        advance()
        return piece
    }

    private fun atom(depth: Int): Node? = when {
        at('(') -> group(depth)
        at('[') -> {
            val start = from
            skipSet(depth)
            single(Leaf.One.of(source.substring(start, to), flags))
        }
        at('.') -> single(Leaf.One.of(".", flags))
        at('^') || at('$') -> single(Leaf.Edge(ch.toChar().toString(), flags))
        else -> escape()
    }

    private fun single(leaf: Leaf): Node {
        advance()
        return Node.Single(leaf)
    }

    /** `\d`, `\p{L}`, `\b` and the rest of [CLASS_ESCAPES]. */
    private fun escape(): Node {
        val start = from
        advance()
        return when (val letter = ch.toChar()) {
            'A', 'B', 'G', 'Z', 'b', 'z' -> single(Leaf.Edge("\\$letter", flags))
            'R', 'X' -> single(Leaf.Cluster("\\$letter", flags))
            'P', 'p' -> {
                val end = skipName()
                Node.Single(Leaf.One.of(source.substring(start, end), flags))
            }
            'k' -> namedBackreference()
            in '1'..'9' -> numberedBackreference()
            else -> single(Leaf.One.of("\\$letter", flags))
        }
    }

    /**
     * `\1` and up. Like ICU, it takes another digit only while the number so
     * far is below how many groups have opened, so after one group `\12` is
     * `\1` and a 2.
     */
    private fun numberedBackreference(): Node {
        var index = ch - '0'.code
        while (index < groupCount) {
            val digit = peek() - '0'.code
            if (digit !in 0..9) break
            index = index * 10 + digit
            read()
        }
        advance()
        return backreference(index)
    }

    private fun namedBackreference(): Node {
        advance()
        advance()
        val name = name()
        advance()
        return backreference(names[name] ?: throw UnreadablePattern())
    }

    private fun backreference(index: Int): Node {
        hasBackreference = true
        return Node.Back(index, flags and PatternFlags.IGNORE_CASE != 0)
    }

    /** The name up to the `>`, which is left as the current token. */
    private fun name(): String = buildString {
        while (!at('>')) {
            if (ch == END) throw UnreadablePattern()
            appendCodePoint(ch)
            advance()
        }
    }

    private fun group(depth: Int): Node? {
        advance()
        if (!at('?')) return capture(depth)
        // What follows `(?` is never the start of a `#` comment, even with `x` on.
        hashComments = false
        advance()
        when (if (quoted) 0.toChar() else ch.toChar()) {
            ':' -> return body(depth, flags)
            '>' -> return Node.Atomic(body(depth, flags))
            '=' -> return Node.Look(body(depth, flags), behind = false, negated = false)
            '!' -> return Node.Look(body(depth, flags), behind = false, negated = true)
            '<' -> Unit
            else -> return flagGroup(depth)
        }
        advance()
        if (at('=')) return Node.Look(body(depth, flags), behind = true, negated = false)
        if (at('!')) return Node.Look(body(depth, flags), behind = true, negated = true)
        names[name()] = groupCount + 1
        advance()
        return capture(depth)
    }

    /** A capturing group's inside, numbered by where it opens. */
    private fun capture(depth: Int): Node {
        groupCount++
        return Node.Group(groupCount, inside(depth, flags))
    }

    /** Steps over the character that names the group's kind, then reads its inside with [within] set. */
    private fun body(depth: Int, within: Int): Node {
        val outer = flags
        flags = within
        advance()
        return inside(depth, outer)
    }

    /** Reads up to the closing bracket and past it, with the flags back to [outer] by then. */
    private fun inside(depth: Int, outer: Int): Node {
        val node = alternatives(depth + 1)
        if (!at(')')) throw UnreadablePattern()
        flags = outer
        advance()
        return node
    }

    /** `(?i)`, which returns null and holds to the end of the group around it, or `(?i:…)`. */
    private fun flagGroup(depth: Int): Node? {
        var changed = flags
        var on = true
        while (true) {
            when {
                at(')') -> {
                    flags = changed
                    advance()
                    return null
                }
                at(':') -> return body(depth, changed)
                at('-') -> on = false
                quoted || ch == END -> throw UnreadablePattern()
                else -> {
                    val bit = PatternFlags.bitOf(ch.toChar()) ?: throw UnreadablePattern()
                    changed = if (on) changed or bit else changed and bit.inv()
                }
            }
            advance()
        }
    }

    private fun atQuantifier(): Boolean = at('*') || at('+') || at('?') || at('{')

    private fun quantified(body: Node): Node {
        var min = 0
        var max = UNLIMITED
        when {
            at('+') -> min = 1
            at('?') -> max = 1
            at('{') -> {
                advance()
                min = number() ?: throw UnreadablePattern()
                max = min
                if (at(',')) {
                    advance()
                    max = number() ?: UNLIMITED
                }
                if (!at('}')) throw UnreadablePattern()
            }
        }
        advance()
        val lazy = at('?')
        val possessive = at('+')
        if (lazy || possessive) advance()
        val repeat = Node.Repeat(body, min, max, lazy)
        return if (possessive) Node.Atomic(repeat) else repeat
    }

    /** The number at the current token, held at [MAX_COUNT], or null when there is none. */
    private fun number(): Int? {
        var value: Int? = null
        while (!quoted && ch in '0'.code..'9'.code) {
            value = minOf((value ?: 0) * 10 + (ch - '0'.code), MAX_COUNT)
            advance()
        }
        return value
    }

    /** Steps over any `(?#…)`. One may stand between a piece and its quantifier. */
    private fun skipComments() {
        while (at('(')) {
            val back = mark()
            advance()
            if (!at('?')) return reset(back)
            hashComments = false
            advance()
            if (!at('#')) return reset(back)
            while (!at(')')) {
                if (ch == END) throw UnreadablePattern()
                advance()
            }
            advance()
        }
    }

    /** From a set's `[` to its closing `]`, through any sets inside it. */
    private fun skipSet(depth: Int) {
        if (depth > MAX_DEPTH) throw UnreadablePattern()
        advance()
        if (at('^')) advance() else if (at(':') && skipPosixName()) return
        // A `]` that comes first is one of the set's characters.
        if (at(']')) advance()
        while (!at(']')) {
            when {
                ch == END -> throw UnreadablePattern()
                at('[') -> {
                    skipSet(depth + 1)
                    advance()
                }
                at('\\') -> {
                    advance()
                    if (ch == 'p'.code || ch == 'P'.code || ch == 'N'.code) skipName() else advance()
                }
                else -> advance()
            }
        }
    }

    /** From the first colon of `[:alpha:]` to its `]`. False, and nowhere, when it is not one. */
    private fun skipPosixName(): Boolean {
        val back = mark()
        advance()
        if (ch == '^'.code) advance()
        while (true) {
            advance()
            if (quoted || ch == END) break
            if (ch == ':'.code) {
                advance()
                if (ch == ']'.code) return true
                break
            }
        }
        reset(back)
        return false
    }

    /**
     * From the letter of `\p{…}`, `\P{…}` or `\N{…}` past the braces, returning
     * where the braces end. The JVM also takes one letter alone, as in `\pL`.
     */
    private fun skipName(): Int {
        advance()
        if (ch == '{'.code) {
            while (ch != '}'.code) {
                if (ch == END) throw UnreadablePattern()
                advance()
            }
        }
        val end = to
        advance()
        return end
    }

    // ---- scanner ----

    /** True when the current token is [c] as syntax, not `\x28` or text between `\Q` and `\E`. */
    private fun at(c: Char): Boolean = !quoted && ch == c.code

    private fun peek(): Int = if (pos < source.length) source.codePointAt(pos) else END

    private fun read(): Int {
        val c = peek()
        if (c >= 0) pos += Character.charCount(c)
        return c
    }

    /** Reads the next token: ICU's `RegexCompile::nextChar`. */
    private fun advance() {
        while (true) {
            from = pos
            ch = read()
            quoted = false
            inQuotes = false
            if (quoting) {
                if (ch == END || (ch == '\\'.code && peek() == 'E'.code)) {
                    quoting = false
                    read()
                    continue
                }
                quoted = true
                inQuotes = true
            } else if (escaped) {
                // The character right after a backslash is always taken as it is.
                escaped = false
            } else {
                if (flags and PatternFlags.COMMENTS != 0) skipBlanks()
                if (ch == '\\'.code && readEscape()) continue
            }
            hashComments = true
            to = pos
            return
        }
    }

    /** With `x` on, whitespace and `#` comments in front of a token are nothing. */
    private fun skipBlanks() {
        while (true) {
            if (ch == '#'.code && hashComments) {
                do ch = read() while (ch != END && ch != 0x0A && ch != 0x0D && ch != 0x85 && ch != 0x2028)
            }
            if (!isPatternBlank(ch)) return
            from = pos
            ch = read()
        }
    }

    /**
     * Reads what follows a backslash when it spells one character, or starts
     * quoting at `\Q` and returns true. Any other escape is left for the
     * grammar, which finds its letter in the next token.
     */
    private fun readEscape(): Boolean {
        val next = peek()
        when {
            next == 'Q'.code -> {
                read()
                quoting = true
                return true
            }
            next == '0'.code -> {
                read()
                readOctal()
                quoted = true
            }
            next >= 0 && next < ASCII && next.toChar() in SPELLED -> {
                read()
                when (next.toChar()) {
                    'u' -> readUtf16()
                    'U' -> readHex(8)
                    'x' -> if (peek() == '{'.code) readBraces() else readHex(2)
                    'c' -> read()
                }
                quoted = true
            }
            else -> escaped = true
        }
        return false
    }

    /** `\0` takes three octal digits, or two when three would go past `\0377`. */
    private fun readOctal() {
        var value = 0
        repeat(3) {
            val digit = peek() - '0'.code
            if (digit !in 0..7 || value * 8 + digit > 0xFF) return
            value = value * 8 + digit
            read()
        }
    }

    /** `\u` and four digits, joined to the half of a surrogate pair that follows a first half. */
    private fun readUtf16() {
        val first = readHex(4)
        if (first !in 0xD800..0xDBFF) return
        val back = pos
        if (read() == '\\'.code && read() == 'u'.code && readHex(4) in 0xDC00..0xDFFF) return
        pos = back
        if (peek() in 0xDC00..0xDFFF) read()
    }

    private fun readHex(most: Int): Int {
        var value = 0
        var count = 0
        while (count < most) {
            val digit = Character.digit(peek(), 16)
            if (digit < 0) break
            value = value * 16 + digit
            read()
            count++
        }
        return value
    }

    private fun readBraces() {
        do {
            val c = read()
        } while (c != END && c != '}'.code)
    }

    /** Where the scanner stood, to come back to. */
    private class Mark(
        val pos: Int,
        val quoting: Boolean,
        val escaped: Boolean,
        val hashComments: Boolean,
        val ch: Int,
        val quoted: Boolean,
        val inQuotes: Boolean,
        val from: Int,
        val to: Int,
    )

    private fun mark() = Mark(pos, quoting, escaped, hashComments, ch, quoted, inQuotes, from, to)

    private fun reset(mark: Mark) {
        pos = mark.pos
        quoting = mark.quoting
        escaped = mark.escaped
        hashComments = mark.hashComments
        ch = mark.ch
        quoted = mark.quoted
        inQuotes = mark.inQuotes
        from = mark.from
        to = mark.to
    }

    companion object {
        /** A repeat with no upper limit. */
        const val UNLIMITED = Int.MAX_VALUE

        /** Longer than any text, and small enough that no sum of a few overflows. */
        private const val MAX_COUNT = 10_000_000

        private const val END = -1
        private const val ASCII = 128

        /** Nested groups or sets. Far more than a 200-character pattern can hold of anything useful. */
        private const val MAX_DEPTH = 100

        /** After a backslash: not a character but a class, a position, a property or a reference. */
        private const val CLASS_ESCAPES = "ABDGHPRSVWXZbdhkpsvwz123456789"

        /** After a backslash: a character spelled out (ICU's `gUnescapeChars`). */
        private const val SPELLED = "acefnrtuUx"

        /** [c] from between `\Q` and `\E`, spelled to mean itself outside them. */
        private fun spelledOut(c: Int): String {
            val char = String(Character.toChars(c))
            return if (Character.isLetterOrDigit(c)) char else "\\" + char
        }

        /** Unicode's `Pattern_White_Space`, the whitespace ICU skips. */
        private fun isPatternBlank(c: Int): Boolean =
            c in 0x09..0x0D || c == 0x20 || c == 0x85 || c == 0x200E || c == 0x200F || c == 0x2028 || c == 0x2029
    }
}
