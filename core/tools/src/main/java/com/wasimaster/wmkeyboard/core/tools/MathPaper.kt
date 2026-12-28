package com.wasimaster.wmkeyboard.core.tools

import androidx.annotation.StringRes
import com.wasimaster.wmkeyboard.core.settings.NumberGrouping
import com.wasimaster.wmkeyboard.core.tools.LatexMath.Atom
import com.wasimaster.wmkeyboard.core.tools.LatexMath.Fenced
import com.wasimaster.wmkeyboard.core.tools.LatexMath.Frac
import com.wasimaster.wmkeyboard.core.tools.LatexMath.Kind
import com.wasimaster.wmkeyboard.core.tools.LatexMath.Marked
import com.wasimaster.wmkeyboard.core.tools.LatexMath.Scripts
import com.wasimaster.wmkeyboard.core.tools.LatexMath.Space
import com.wasimaster.wmkeyboard.core.tools.MathNotation.Node
import com.wasimaster.wmkeyboard.tools.R
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.round
import kotlin.math.sqrt

/**
 * The calculator's paper display (#1574): an expression [typeset] as the maths
 * the AI chat's formulas are drawn with, [spoken] for TalkBack, and an answer
 * put [exact]ly where it is a fraction, a root or a multiple of π.
 */
object MathPaper {

    /** Shown where a value has to go and none has been typed: under a bar, in a power. */
    private const val EMPTY_BOX = "□"

    /**
     * [text] as a formula. Each piece is [Marked] with the caret positions at
     * its edges. A position is the end of one piece at most, and where it is
     * an end the caret belongs there: after `x^2` it stands in the power,
     * where the next digit will go. Where it is only a start, it can be that
     * of two, a place still empty and what comes after it, and the caret
     * belongs at the first.
     *
     * Brackets a drawing makes needless (around all of a fraction's top or
     * bottom, a power, what is under a root) are left out, except while the
     * [caret] is inside them, where what they hold is being changed. -1 for a
     * formula that is only read.
     *
     * With a [grouping], long numbers are drawn with separators (#1536), which
     * are no part of [text] and take no place of the caret's.
     */
    fun typeset(
        text: String,
        caret: Int = -1,
        names: MathNotation.Names = MathNotation.Names(),
        grouping: NumberGrouping? = null,
    ): LatexMath.Node = typeset(text, MathNotation.parse(text, names), caret, grouping)

    /** [typeset], for a caller that has parsed [text] into [node] already. */
    fun typeset(text: String, node: Node, caret: Int = -1, grouping: NumberGrouping? = null): LatexMath.Node {
        val setter = Setter(text, caret, if (grouping == null) emptySet() else NumberGroups.breaksIn(text, grouping).toSet())
        val body = setter.set(node)
        // Spaces typed after the rest move the caret along.
        val spaces = setter.spaces(text.trimEnd(' ').length, text.length)
        return if (spaces.isEmpty()) body else LatexMath.Row(listOf(body) + spaces)
    }

    private class Setter(private val text: String, private val caret: Int, private val breaks: Set<Int>) {

        fun set(node: Node): LatexMath.Node = when (node) {
            is MathNotation.Missing -> Marked(Space(0f), node.at, NONE)
            is MathNotation.Num -> number(node)
            is MathNotation.Name -> name(node)
            is MathNotation.Symbol -> symbol(node)
            is MathNotation.Group -> Marked(
                Fenced("(", set(node.body), if (node.closed) ")" else ""),
                node.start,
                if (node.closed) node.end else NONE,
            )
            is MathNotation.Signed -> LatexMath.Row(listOf(operator(if (node.minus) "−" else "+", node.start), set(node.body)))
            is MathNotation.Sum -> LatexMath.Row(
                buildList {
                    add(set(node.first))
                    for (term in node.rest) {
                        add(operator(if (term.minus) "−" else "+", term.at))
                        add(set(term.node))
                    }
                },
            )
            is MathNotation.Product -> product(node)
            is MathNotation.Quotient -> {
                val (over, overEnd) = bare(node.over)
                val (under, underEnd) = bare(node.under)
                outside(Frac(Marked(over, NONE, overEnd), under), underEnd)
            }
            is MathNotation.Modulo -> LatexMath.Row(
                listOf(set(node.left), Marked(Atom("mod", Kind.BIN), node.opStart, node.opEnd), set(node.right)),
            )
            is MathNotation.Choose -> {
                // ⁿPᵣ and ⁿCᵣ, the whole of what is arranged or chosen from up front.
                val (n, nEnd) = bare(node.n)
                val (r, rEnd) = bare(node.r)
                val letter = Marked(Atom(if (node.combinations) "C" else "P"), node.at, NONE)
                LatexMath.Row(
                    listOf(
                        Scripts(LatexMath.Row(emptyList()), Marked(n, NONE, nEnd), null),
                        outside(Scripts(letter, null, r), rEnd),
                    ),
                )
            }
            is MathNotation.Power -> {
                val (exponent, end) = bare(node.exponent)
                outside(Scripts(base(node.base), exponent, null), end)
            }
            is MathNotation.Postfix -> LatexMath.Row(
                listOf(base(node.body), Marked(Atom(node.mark.toString()), node.end - 1, node.end)),
            )
            is MathNotation.Root -> {
                val (body, end) = bare(node.body)
                Marked(LatexMath.Root(body), node.start, end)
            }
            is MathNotation.Call -> call(node)
            is MathNotation.Row -> LatexMath.Row(node.items.map(::set))
        }

        /** [node], with a box to fill where there is nothing yet. */
        private fun slot(node: Node): LatexMath.Node =
            if (node is MathNotation.Missing) Marked(Atom(EMPTY_BOX), node.at, NONE) else set(node)

        /**
         * [node] without its outer brackets where the drawing stands in for
         * them, and the index after the closing one that the drawing has to
         * mark instead ([NONE] where the brackets stay, or there were none).
         */
        private fun bare(node: Node): Pair<LatexMath.Node, Int> =
            if (node is MathNotation.Group && node.closed && caret !in node.start + 1 until node.end) {
                Marked(slot(node.body), node.start, NONE) to node.end
            } else {
                slot(node) to NONE
            }

        private fun outside(node: LatexMath.Node, end: Int): LatexMath.Node =
            if (end == NONE) node else Marked(node, NONE, end)

        /** What a power or a `!` is put on, in brackets of its own where it would read as part of the drawing inside. */
        private fun base(node: Node): LatexMath.Node {
            val set = slot(node)
            val needsBrackets = node is MathNotation.Root ||
                node is MathNotation.Num && node.text.any { it == 'e' || it == 'E' } ||
                node is MathNotation.Call && node.open >= 0 && node.name in DRAWN_CALLS
            return if (needsBrackets) Fenced("(", set, ")") else set
        }

        private fun product(node: MathNotation.Product) = LatexMath.Row(
            buildList {
                add(set(node.first))
                var before = node.first
                for (factor in node.rest) {
                    if (factor.at >= 0) {
                        add(operator(if (text.getOrNull(factor.at) == '·') "·" else "×", factor.at))
                    } else {
                        val typed = spaces(before.end, factor.node.start)
                        addAll(typed)
                        if (typed.isEmpty() && factor.node !is MathNotation.Group) add(Space(THIN))
                    }
                    add(set(factor.node))
                    before = factor.node
                }
            },
        )

        private fun call(node: MathNotation.Call): LatexMath.Node {
            val end = if (node.closed) node.end else NONE
            if (node.open >= 0) {
                val arg = node.args.first()
                val shut = node.closed
                when (node.name) {
                    "sqrt" -> return Marked(LatexMath.Root(slot(arg)), node.start, end)
                    "cbrt" -> return Marked(LatexMath.Root(slot(arg), Atom("3")), node.start, end)
                    "exp" -> return outside(Scripts(Marked(Atom("e"), node.start, NONE), slot(arg), null), end)
                    "abs" -> return Marked(Fenced("|", slot(arg), if (shut) "|" else ""), node.start, end)
                    "floor" -> return Marked(Fenced("⌊", slot(arg), if (shut) "⌋" else ""), node.start, end)
                    "ceil" -> return Marked(Fenced("⌈", slot(arg), if (shut) "⌉" else ""), node.start, end)
                }
            }
            val label = label(node)
            if (node.open < 0) {
                val arg = node.args.first()
                val gap = spaces(node.nameEnd, arg.start).ifEmpty { listOf(Space(THIN)) }
                return LatexMath.Row(listOf(label) + gap + set(arg))
            }
            val inside = LatexMath.Row(
                buildList {
                    node.args.forEachIndexed { i, arg ->
                        if (i > 0) add(Marked(Atom(",", Kind.PUNCT), node.commas[i - 1], node.commas[i - 1] + 1))
                        add(set(arg))
                    }
                },
            )
            return LatexMath.Row(listOf(label, Marked(Fenced("(", inside, if (node.closed) ")" else ""), node.open, end)))
        }

        /** A function's name: `sin⁻¹` for asin, `log₂` for lg. */
        private fun label(node: MathNotation.Call): LatexMath.Node = when {
            // The name ends after the ⁻¹, so its last letter marks no end of its own.
            node.name.startsWith("a") && node.name.drop(1) in HAS_INVERSE -> Marked(
                Scripts(
                    LatexMath.Row(letters(node.start + 1, node.nameEnd - 1, false) + Atom(text[node.nameEnd - 1].toString())),
                    LatexMath.Row(listOf(Atom("−"), Atom("1"))),
                    null,
                ),
                node.start,
                node.nameEnd,
            )
            node.name == "lg" -> Marked(Scripts(Atom("log"), null, Atom("2")), node.start, node.nameEnd)
            else -> one(letters(node.start, node.nameEnd, italic = node.nameEnd - node.start == 1))
        }

        private fun name(node: MathNotation.Name): LatexMath.Node {
            if (node.name == "pi" || node.name == "π") return Marked(Atom("π"), node.start, node.end)
            if (node.name == "e") return Marked(Atom("e"), node.start, node.end)
            // The digits after a name are written under it: x₂, v₀.
            var split = node.start
            while (split < node.end && text[split].isLetter()) split++
            val stem = one(letters(node.start, split, italic = split - node.start == 1))
            if (split == node.end) return stem
            val under = if (text[split] == '_' && split + 1 < node.end) split + 1 else split
            return Scripts(stem, null, one(letters(under, node.end, italic = false)))
        }

        private fun number(node: MathNotation.Num): LatexMath.Node {
            val e = node.text.indexOfFirst { it == 'e' || it == 'E' }
            if (e < 0) return one(letters(node.start, node.end, italic = false))
            val at = node.start + e
            return LatexMath.Row(
                letters(node.start, at, italic = false) +
                    Marked(Atom("×", Kind.BIN), at, NONE) +
                    Scripts(
                        LatexMath.Row(listOf(Atom("1"), Atom("0"))),
                        LatexMath.Row(letters(at + 1, node.end, italic = false)),
                        null,
                    ),
            )
        }

        private fun symbol(node: MathNotation.Symbol): LatexMath.Node {
            val kind = when (node.text) {
                "=", "<", ">", "≤", "≥", "≈", "≠" -> Kind.REL
                ",", ";" -> Kind.PUNCT
                "[" -> Kind.OPEN
                "]", ")" -> Kind.CLOSE
                else -> Kind.ORD
            }
            return Marked(Atom(node.text, kind), node.start, node.end)
        }

        private fun operator(sign: String, at: Int) = Marked(Atom(sign, Kind.BIN), at, at + 1)

        /** [from] up to [to] a character at a time, so the caret can stand between any two. */
        private fun letters(from: Int, to: Int, italic: Boolean): List<LatexMath.Node> = buildList {
            var i = from
            while (i < to) {
                if (i > from && i in breaks) add(Atom(","))
                val next = (i + Character.charCount(text.codePointAt(i))).coerceAtMost(to)
                val shown = text.substring(i, next)
                // A power of ten's plus sign goes unsaid.
                val atom = if (shown == "+") Space(0f) else Atom(if (shown == "-") "−" else shown, italic = italic)
                add(Marked(atom, i, next))
                i = next
            }
        }

        /** The spaces typed between [from] and [to], which the caret can stand between too. */
        fun spaces(from: Int, to: Int): List<LatexMath.Node> =
            (from.coerceAtLeast(0) until to).filter { text.getOrNull(it) == ' ' }.map { Marked(Space(TYPED_SPACE), it, it + 1) }

        private fun one(nodes: List<LatexMath.Node>): LatexMath.Node = nodes.singleOrNull() ?: LatexMath.Row(nodes)
    }

    /** No caret position at this edge; see [Marked]. */
    private const val NONE = -1
    private const val THIN = 0.12f
    private const val TYPED_SPACE = 0.25f
    private val DRAWN_CALLS = setOf("sqrt", "cbrt", "exp")
    private val HAS_INVERSE = setOf("sin", "cos", "tan", "sinh", "cosh", "tanh")

    // ------------------------------------------------------------------ speech

    /**
     * [node] in words, for TalkBack: "the square root of 2, end of root".
     * [say] puts a string resource and its arguments into the reader's
     * language. Where a part could run on into what follows, its end is said.
     */
    fun spoken(node: Node, say: (Int, List<String>) -> String): String {
        fun read(n: Node): String = spoken(n, say)
        fun join(parts: List<String>) = parts.filter { it.isNotEmpty() }.joinToString(" ")
        fun words(@StringRes id: Int, vararg args: String) = say(id, args.toList())

        // Brackets a drawing leaves out are not read out either: the words
        // around them say where the part ends.
        fun inner(n: Node): Node = if (n is MathNotation.Group && n.closed) n.body else n
        fun short(n: Node): Boolean = n is MathNotation.Num || n is MathNotation.Name || n is MathNotation.Missing

        return when (node) {
            is MathNotation.Missing -> words(R.string.core_tools_math_say_blank)
            is MathNotation.Num -> {
                val e = node.text.indexOfFirst { it == 'e' || it == 'E' }
                if (e < 0) {
                    node.text
                } else {
                    words(R.string.core_tools_math_say_power_of_ten, node.text.substring(0, e), node.text.substring(e + 1).removePrefix("+"))
                }
            }
            is MathNotation.Name -> if (node.name == "pi") "π" else node.name
            is MathNotation.Symbol -> when (node.text) {
                "=" -> words(R.string.core_tools_math_say_equals)
                "≈" -> words(R.string.core_tools_math_say_about)
                else -> node.text
            }
            is MathNotation.Group ->
                words(if (node.closed) R.string.core_tools_math_say_brackets else R.string.core_tools_math_say_open_bracket, read(node.body))
            is MathNotation.Signed -> if (node.minus) words(R.string.core_tools_math_say_negative, read(node.body)) else read(node.body)
            is MathNotation.Sum -> join(
                listOf(read(node.first)) + node.rest.flatMap {
                    listOf(words(if (it.minus) R.string.core_tools_math_say_minus else R.string.core_tools_math_say_plus), read(it.node))
                },
            )
            is MathNotation.Product -> join(
                listOf(read(node.first)) + node.rest.flatMap {
                    listOf(if (it.at >= 0) words(R.string.core_tools_math_say_times) else "", read(it.node))
                },
            )
            is MathNotation.Quotient -> {
                val over = inner(node.over)
                val under = inner(node.under)
                words(
                    if (short(over) && short(under)) R.string.core_tools_math_say_over else R.string.core_tools_math_say_fraction,
                    read(over),
                    read(under),
                )
            }
            is MathNotation.Modulo -> words(R.string.core_tools_math_say_mod, read(node.left), read(node.right))
            is MathNotation.Choose -> words(
                if (node.combinations) R.string.core_tools_math_say_combinations else R.string.core_tools_math_say_permutations,
                read(inner(node.n)),
                read(inner(node.r)),
            )
            is MathNotation.Power -> {
                val exponent = inner(node.exponent)
                val number = (exponent as? MathNotation.Num)?.text
                when {
                    number == "2" -> words(R.string.core_tools_math_say_squared, read(node.base))
                    number == "3" -> words(R.string.core_tools_math_say_cubed, read(node.base))
                    short(exponent) -> words(R.string.core_tools_math_say_power, read(node.base), read(exponent))
                    else -> words(R.string.core_tools_math_say_long_power, read(node.base), read(exponent))
                }
            }
            is MathNotation.Postfix -> words(
                if (node.mark == '!') R.string.core_tools_math_say_factorial else R.string.core_tools_math_say_percent,
                read(node.body),
            )
            is MathNotation.Root -> words(R.string.core_tools_math_say_root, read(inner(node.body)))
            is MathNotation.Call -> {
                val args = node.args.joinToString(", ", transform = ::read)
                when (node.name) {
                    "sqrt" -> words(R.string.core_tools_math_say_root, args)
                    "cbrt" -> words(R.string.core_tools_math_say_cube_root, args)
                    "abs" -> words(R.string.core_tools_math_say_absolute, args)
                    "exp" -> words(R.string.core_tools_math_say_long_power, "e", args)
                    else -> words(R.string.core_tools_math_say_function, node.name, args)
                }
            }
            is MathNotation.Row -> join(node.items.map(::read))
        }
    }

    // ------------------------------------------------------------------- exact

    /**
     * [value] written without decimals, where it is a fraction, a multiple of
     * π or a multiple of a square root, to every digit a double has: `1/3`,
     * `2π/3`, `√3/2`. Null for a whole number, which needs no help, and for
     * anything else. The text is the calculator's own spelling, so it can be
     * [typeset] and worked out again.
     */
    fun exact(value: Double): String? {
        if (!value.isFinite() || value == 0.0 || value == floor(value)) return null
        val size = abs(value)
        if (size < 1e-4 || size > 1e6) return null
        val sign = if (value < 0) "−" else ""
        fraction(size, MAX_BOTTOM)?.let { (top, bottom) -> return "$sign$top/$bottom" }
        fraction(size / Math.PI, MAX_PI_BOTTOM)?.let { (top, bottom) -> return sign + scaled(top, "π", bottom) }
        // √(p/q) is √(pq)/q, with the squares taken out of the root.
        fraction(size * size, MAX_ROOT_BOTTOM)?.let { (top, bottom) ->
            if (top > MAX_ROOT_TOP) return null
            val (outside, inside) = splitRoot(top * bottom)
            if (inside == 1L) return null
            val common = gcd(outside, bottom)
            return sign + scaled(outside / common, "√$inside", bottom / common)
        }
        return null
    }

    /**
     * The answer line under [expression]: `= 3/4 = 0.75`, with `≈` where
     * [precision] decimals stop short of the [exact] one. Decimals typed in
     * are answered in decimals, and so is a sum that is its own exact answer.
     */
    fun answer(expression: String, value: Double, precision: Int): String {
        val exact = if (expression.any { it == '.' || it == '%' }) null else exact(value)
        val repeats = exact == expression.replace('÷', '/').replace(" ", "")
        return "= ${withDecimals(exact.takeUnless { repeats }, value, precision)}"
    }

    /** [exact] and [value]'s decimals, `1/3 ≈ 0.33333333`, or the decimals alone. */
    internal fun withDecimals(exact: String?, value: Double, precision: Int): String {
        val decimal = CalcEngine.format(value, precision).replace("e+", "e")
        if (exact == null) return decimal
        val same = decimal.toDoubleOrNull()?.let { abs(it - value) <= abs(value) * SAME } == true
        return "$exact ${if (same) "=" else "≈"} $decimal"
    }

    /** [times] lots of [unit], over [under]: `π`, `2π`, `π/6`. */
    internal fun scaled(times: Long, unit: String, under: Long): String {
        val top = if (times == 1L) unit else "$times$unit"
        return if (under == 1L) top else "$top/$under"
    }

    /**
     * [value] as a fraction in its lowest terms with [maxBottom] at most under
     * the bar, or null where there is none as close as rounding allows. By
     * continued fractions, so the first one close enough is the simplest.
     */
    internal fun fraction(value: Double, maxBottom: Long): Pair<Long, Long>? {
        if (!value.isFinite() || abs(value) > 1e9) return null
        val tolerance = abs(value) * CLOSE
        var beforeTop = 1L
        var beforeBottom = 0L
        var top = floor(value).toLong()
        var bottom = 1L
        var rest = value
        repeat(MAX_STEPS) {
            if (abs(value - top.toDouble() / bottom) <= tolerance) return top to bottom
            val left = rest - floor(rest)
            if (left < 1e-12) return null
            rest = 1 / left
            val step = floor(rest).toLong()
            val nextTop = step * top + beforeTop
            val nextBottom = step * bottom + beforeBottom
            if (nextBottom > maxBottom || nextBottom <= 0) return null
            beforeTop = top
            beforeBottom = bottom
            top = nextTop
            bottom = nextBottom
        }
        return null
    }

    /** [n] as a²·b, with the square as big as it goes: `12` is 2²·3. */
    internal fun splitRoot(n: Long): Pair<Long, Long> {
        val whole = round(sqrt(n.toDouble())).toLong()
        if (whole * whole == n) return whole to 1L
        var outside = 1L
        var inside = n
        var d = 2L
        while (d * d <= inside && d <= MAX_SQUARE) {
            while (inside % (d * d) == 0L) {
                inside /= d * d
                outside *= d
            }
            d++
        }
        return outside to inside
    }

    internal fun gcd(a: Long, b: Long): Long {
        var x = abs(a)
        var y = abs(b)
        while (y != 0L) {
            val r = x % y
            x = y
            y = r
        }
        return x
    }

    /** A few units in a double's last place, for the rounding a short sum leaves behind. */
    private const val CLOSE = 4e-15
    private const val SAME = 1e-14
    private const val MAX_STEPS = 24
    private const val MAX_BOTTOM = 1000L
    private const val MAX_PI_BOTTOM = 360L
    private const val MAX_ROOT_BOTTOM = 144L
    private const val MAX_ROOT_TOP = 100_000L
    private const val MAX_SQUARE = 100_000L
}
