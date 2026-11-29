package com.wasimaster.wmkeyboard.core.tools

/**
 * A calculator expression as a tree, for drawing it the way it is written on
 * paper (#1574): fractions stacked, powers raised, roots under a bar.
 *
 * [parse] reads exactly the grammar [CalcEngine] evaluates (the same
 * precedence, the same implicit multiplication, the same two meanings of `%`),
 * so what is drawn is what is worked out: `1/2x` draws as ½ followed by x,
 * because that is the sum the engine does. [CalcEngine] still does the sums;
 * nothing here works anything out.
 *
 * Unlike the engine it never fails, since what it reads is usually half typed.
 * A value that is not there yet is a [Missing], a bracket that is not closed
 * closes at the end, and a character that fits nowhere is a [Symbol]. Every
 * node knows the characters it was read from ([Node.start] up to [Node.end]),
 * which is what lets a caret stand in the drawing ([typeset]).
 *
 * No Android and no Compose here, so it runs on the JVM under test.
 */
object MathNotation {

    /**
     * The names that stand for something besides the engine's own functions
     * and constants. With [sheet] on, an unknown word is a name in its own
     * right (`x2`, `mass`), as it is on the equation page; off, it is the
     * unknown function [CalcEngine] will say it is.
     */
    class Names(
        val variables: Set<String> = emptySet(),
        val functions: Set<String> = emptySet(),
        val sheet: Boolean = false,
    ) {
        fun knows(name: String): Boolean = name in variables || name in functions
    }

    private val NO_NAMES = Names()

    sealed interface Node {
        val start: Int
        val end: Int
    }

    /** Where a value belongs and none has been typed. */
    data class Missing(val at: Int) : Node {
        override val start get() = at
        override val end get() = at
    }

    /** A number as typed, `1.5e-3` included. */
    data class Num(override val start: Int, override val end: Int, val text: String) : Node

    /** π, e, or a variable. */
    data class Name(override val start: Int, override val end: Int, val name: String) : Node

    /** One symbol that belongs to no expression: an `=`, a comma, a stray bracket. */
    data class Symbol(override val start: Int, override val end: Int, val text: String) : Node

    /** Brackets around [body]. Not [closed] when the closing one has not been typed. */
    data class Group(override val start: Int, override val end: Int, val body: Node, val closed: Boolean) : Node

    /** A sign in front of a value. */
    data class Signed(override val start: Int, val minus: Boolean, val body: Node) : Node {
        override val end get() = body.end
    }

    /** One step of a [Sum]: the `+` or `−` at [at], and what follows it. */
    data class Term(val at: Int, val minus: Boolean, val node: Node)

    data class Sum(val first: Node, val rest: List<Term>) : Node {
        override val start get() = first.start
        override val end get() = rest.last().node.end
    }

    /** One step of a [Product]: the sign at [at], or side by side with no sign ([at] is -1). */
    data class Factor(val at: Int, val node: Node)

    data class Product(val first: Node, val rest: List<Factor>) : Node {
        override val start get() = first.start
        override val end get() = rest.last().node.end
    }

    data class Quotient(val over: Node, val at: Int, val under: Node) : Node {
        override val start get() = over.start
        override val end get() = under.end
    }

    /** `a mod b`, or `a % b`: the operator is [opStart] up to [opEnd]. */
    data class Modulo(val left: Node, val opStart: Int, val opEnd: Int, val right: Node) : Node {
        override val start get() = left.start
        override val end get() = right.end
    }

    /** nPr, or nCr when [combinations]; the letter is at [at]. */
    data class Choose(val n: Node, val at: Int, val combinations: Boolean, val r: Node) : Node {
        override val start get() = n.start
        override val end get() = r.end
    }

    data class Power(val base: Node, val at: Int, val exponent: Node) : Node {
        override val start get() = base.start
        override val end get() = exponent.end
    }

    /** A value with a postfix [mark]: `!` or `%`, its last character. */
    data class Postfix(val body: Node, val mark: Char, override val end: Int) : Node {
        override val start get() = body.start
    }

    /** `√` and the value after it. */
    data class Root(override val start: Int, val body: Node) : Node {
        override val end get() = body.end
    }

    /**
     * A function and its values. [open] is the index of its bracket, or -1
     * where it has none (`sin 30`). [commas] separate the [args] of a
     * user's own function.
     */
    data class Call(
        override val start: Int,
        override val end: Int,
        val name: String,
        val nameEnd: Int,
        val open: Int,
        val args: List<Node>,
        val commas: List<Int>,
        val closed: Boolean,
    ) : Node

    /** What will not make one expression: the two sides of an equation, or stray symbols. */
    data class Row(val items: List<Node>) : Node {
        override val start get() = items.first().start
        override val end get() = items.last().end
    }

    fun parse(text: String, names: Names = NO_NAMES): Node = Reader(text, names).all()

    /** Each node inside [node], itself included, left to right. */
    fun walk(node: Node, visit: (Node) -> Unit) {
        visit(node)
        when (node) {
            is Missing, is Num, is Name, is Symbol -> Unit
            is Group -> walk(node.body, visit)
            is Signed -> walk(node.body, visit)
            is Sum -> {
                walk(node.first, visit)
                node.rest.forEach { walk(it.node, visit) }
            }
            is Product -> {
                walk(node.first, visit)
                node.rest.forEach { walk(it.node, visit) }
            }
            is Quotient -> {
                walk(node.over, visit)
                walk(node.under, visit)
            }
            is Modulo -> {
                walk(node.left, visit)
                walk(node.right, visit)
            }
            is Choose -> {
                walk(node.n, visit)
                walk(node.r, visit)
            }
            is Power -> {
                walk(node.base, visit)
                walk(node.exponent, visit)
            }
            is Postfix -> walk(node.body, visit)
            is Root -> walk(node.body, visit)
            is Call -> node.args.forEach { walk(it, visit) }
            is Row -> node.items.forEach { walk(it, visit) }
        }
    }

    /** How deep brackets and signs nest before the rest is left as plain symbols. */
    private const val MAX_DEPTH = 40

    private const val CHOOSE_LETTERS = "pPcC"

    private class Reader(private val text: String, private val names: Names) {
        private var pos = 0
        private var depth = 0

        private fun peek(): Char? = text.getOrNull(pos)

        private fun skipSpaces() {
            while (pos < text.length && text[pos] == ' ') pos++
        }

        fun all(): Node {
            val items = ArrayList<Node>()
            while (true) {
                skipSpaces()
                if (pos >= text.length) break
                val from = pos
                if (startsExpression(text[pos])) items += expression()
                // Whatever the expression could not take is kept as it was typed.
                if (pos == from) {
                    pos += Character.charCount(text.codePointAt(pos))
                    items += Symbol(from, pos, text.substring(from, pos))
                }
            }
            return when (items.size) {
                0 -> Missing(0)
                1 -> items[0]
                else -> Row(items)
            }
        }

        private fun startsExpression(c: Char): Boolean =
            c.isDigit() || c.isLetter() || c in ".(√+-−*×·/÷^!%"

        private fun expression(): Node {
            val first = term()
            val rest = ArrayList<Term>()
            while (true) {
                skipSpaces()
                val c = peek()
                if (c != '+' && c != '-' && c != '−') break
                val at = pos++
                rest += Term(at, c != '+', term())
            }
            return if (rest.isEmpty()) first else Sum(first, rest)
        }

        /**
         * The engine works a term out from left to right. A division is drawn
         * as a fraction over what came since the last `×`, which comes to the
         * same: `2×3÷4` is 2 times three quarters. After `mod`, `P` or `C`
         * it is the whole of the term so far, which is what those work on.
         */
        private fun term(): Node {
            val factors = ArrayList<Pair<Int, Node>>()
            factors += NO_SIGN to unary()
            while (true) {
                skipSpaces()
                val c = peek() ?: break
                when {
                    c == '*' || c == '×' || c == '·' -> {
                        val at = pos++
                        factors += at to unary()
                    }
                    c == '/' || c == '÷' -> {
                        val at = pos++
                        val under = unary()
                        val from = factors.indexOfLast { it.first >= 0 }.coerceAtLeast(0)
                        val run = factors.subList(from, factors.size)
                        val sign = run.first().first
                        val over = product(run)
                        run.clear()
                        factors += sign to Quotient(over, at, under)
                    }
                    c == '%' || text.startsWith("mod", pos) -> {
                        val at = pos
                        pos += if (c == '%') 1 else 3
                        val opEnd = pos
                        val whole = Modulo(product(factors), at, opEnd, unary())
                        factors.clear()
                        factors += NO_SIGN to whole
                    }
                    isChoose(c) -> {
                        val at = pos++
                        val whole = Choose(product(factors), at, c == 'c' || c == 'C', unary())
                        factors.clear()
                        factors += NO_SIGN to whole
                    }
                    c == '(' || c == '√' || c.isLetter() -> {
                        val from = pos
                        val next = unary()
                        // Nested past [MAX_DEPTH], and nothing was read.
                        if (pos == from) break
                        factors += SIDE_BY_SIDE to next
                    }
                    else -> break
                }
            }
            return product(factors)
        }

        private fun product(factors: List<Pair<Int, Node>>): Node =
            if (factors.size == 1) {
                factors[0].second
            } else {
                Product(factors[0].second, factors.drop(1).map { Factor(it.first, it.second) })
            }

        /**
         * Whether the letter here picks or arranges (`5C2`). As in the engine,
         * not when it starts a longer name or is a variable's own name. On the
         * equation page a value has to follow too: `2c = 10` is about a c.
         */
        private fun isChoose(c: Char): Boolean {
            if (c !in CHOOSE_LETTERS || text.getOrNull(pos + 1)?.isLetter() == true) return false
            if (names.knows(text.substring(pos, CalcEngine.nameEnd(text, pos, names::knows)))) return false
            if (!names.sheet) return true
            var next = pos + 1
            while (text.getOrNull(next) == ' ') next++
            return text.getOrNull(next)?.let { it.isDigit() || it == '(' } == true
        }

        private fun unary(): Node {
            if (depth >= MAX_DEPTH) return Missing(pos)
            depth++
            val before = pos
            skipSpaces()
            val c = peek()
            val node = if (c == '-' || c == '−' || c == '+') {
                val at = pos++
                Signed(at, c != '+', unary())
            } else {
                power(before)
            }
            depth--
            return node
        }

        private fun power(before: Int): Node {
            var base = atom(before)
            skipSpaces()
            while (peek() == '!') {
                pos++
                base = Postfix(base, '!', pos)
                skipSpaces()
            }
            if (peek() == '^') {
                val at = pos++
                base = Power(base, at, unary())
            }
            return percent(base)
        }

        /** See [CalcEngine]'s takePercent: a `%` with a value after it is the modulo of [term]. */
        private fun percent(value: Node): Node {
            skipSpaces()
            if (peek() != '%') return value
            var probe = pos + 1
            while (text.getOrNull(probe) == ' ') probe++
            val next = text.getOrNull(probe)
            if (next != null && (next.isDigit() || next == '.' || next == '(' || next == '√' || next.isLetter())) return value
            pos++
            return Postfix(value, '%', pos)
        }

        private fun atom(before: Int): Node {
            val c = peek() ?: return Missing(before)
            return when {
                c == '(' -> {
                    val at = pos++
                    val body = expression()
                    val closed = close(')')
                    Group(at, if (closed) pos else body.end.coerceAtLeast(at + 1), body, closed)
                }
                c == '√' -> {
                    val at = pos++
                    Root(at, unary())
                }
                c.isDigit() || c == '.' -> number()
                c.isLetter() -> word()
                else -> Missing(before)
            }
        }

        private fun close(bracket: Char): Boolean {
            skipSpaces()
            if (peek() != bracket) return false
            pos++
            return true
        }

        private fun number(): Node {
            val from = pos
            while (pos < text.length && (text[pos].isDigit() || text[pos] == '.')) pos++
            if (peek() == 'e' || peek() == 'E') {
                var probe = pos + 1
                if (text.getOrNull(probe) == '+' || text.getOrNull(probe) == '-') probe++
                if (text.getOrNull(probe)?.isDigit() == true) {
                    pos = probe
                    while (pos < text.length && text[pos].isDigit()) pos++
                }
            }
            return Num(from, pos, text.substring(from, pos))
        }

        private fun word(): Node {
            val from = pos
            if (text[pos] == 'π') {
                pos++
                return Name(from, pos, "π")
            }
            pos = CalcEngine.nameEnd(text, from, names::knows)
            // A word of the user's own keeps its digits: x2, r1.
            if (names.sheet && !CalcEngine.isBuiltIn(text.substring(from, pos))) {
                while (peek()?.let { it.isLetterOrDigit() || it == '_' } == true) pos++
            }
            val name = text.substring(from, pos)
            if (name in names.functions) return call(from, name)
            if (name in names.variables) return Name(from, pos, name)
            val lower = name.lowercase()
            return when {
                lower == "pi" || lower == "e" -> Name(from, pos, lower)
                lower in CalcEngine.FUNCTION_NAMES -> call(from, lower)
                !names.sheet && peek() == '(' -> call(from, name)
                else -> Name(from, pos, name)
            }
        }

        private fun call(from: Int, name: String): Node {
            val nameEnd = pos
            skipSpaces()
            if (peek() != '(') {
                pos = nameEnd
                val arg = unary()
                return Call(from, arg.end.coerceAtLeast(nameEnd), name, nameEnd, -1, listOf(arg), emptyList(), false)
            }
            val open = pos++
            val args = arrayListOf(expression())
            val commas = ArrayList<Int>()
            while (name in names.functions) {
                skipSpaces()
                if (peek() != ',') break
                commas += pos++
                args += expression()
            }
            val closed = close(')')
            return Call(
                from,
                if (closed) pos else args.last().end.coerceAtLeast(open + 1),
                name, nameEnd, open, args, commas, closed,
            )
        }
    }

    /** In place of a sign's index: the first factor, and one set beside the last with no sign. */
    private const val NO_SIGN = -2
    private const val SIDE_BY_SIDE = -1
}
