package com.wasimaster.wmkeyboard.core.tools

import androidx.annotation.StringRes
import com.wasimaster.wmkeyboard.core.tools.CalcEngine.Budget
import com.wasimaster.wmkeyboard.core.tools.CalcEngine.CalcException
import com.wasimaster.wmkeyboard.core.tools.CalcEngine.UserFunction
import com.wasimaster.wmkeyboard.core.tools.MathNotation.Names
import com.wasimaster.wmkeyboard.core.tools.MathNotation.Node
import com.wasimaster.wmkeyboard.tools.R
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.round
import kotlin.math.sqrt

/**
 * The calculator's equation page (#1574): lines worked out from the top, each
 * one able to use what the lines above it set.
 *
 * - `5 + 4` is a sum. Its answer is `r` and the line's number, so `r1 × 2`
 *   uses line 1's, and `ans` is the last one above.
 * - `a = 5` sets a value, and `f(x) = x^2 + 1` a function.
 * - Any other line with an `=` is an equation. With one name in it that has no
 *   value yet, it is solved for that name: exactly where both sides are
 *   linear or quadratic in it, by searching everywhere else. With none it
 *   says whether the two sides are equal.
 * - `[0, 360]` after an equation keeps the answers, and the search, between
 *   two values.
 *
 * Every sum is [CalcEngine]'s. All of it runs inside a [Budget], so no line,
 * however it is written, can take more than a moment; [answers] is still
 * meant to be called off the main thread.
 */
object MathSheet {

    /** A line as typed. [number] is its own for as long as it lasts, whatever lines come and go around it. */
    class Line(val number: Int, val text: String)

    /** What a line comes to. */
    sealed interface Answer

    data object Blank : Answer

    /** A number, and the name that later lines can use it by. */
    data class Value(val value: Double, val name: String) : Answer

    /** A function was set. */
    data class Defined(val name: String, val params: List<String>) : Answer

    /** [unknown]'s value. [exact] is the same without decimals, where it can be written that way. */
    data class Solution(val value: Double, val exact: String?)

    /** Where an equation's solutions were looked for. */
    sealed interface Looked

    /** It was solved by its formula, so there are no others. */
    data object Everywhere : Looked

    /** It was searched, or the line asked for this range ([asked]). [beyond] when it was then searched further out too. */
    data class Between(val from: Double, val to: Double, val asked: Boolean, val beyond: Boolean = false) : Looked

    /**
     * An equation's [solutions], the [total] there were, and where they were
     * looked for. No solutions and [Everywhere] means that there are none;
     * with [realOnly] it has some, but none is a real number. [twice] marks
     * the one solution of a quadratic with its two in the same place.
     */
    data class Solved(
        val unknown: String,
        val solutions: List<Solution>,
        val total: Int,
        val looked: Looked,
        val realOnly: Boolean = false,
        val twice: Boolean = false,
    ) : Answer

    /**
     * Any value solves it, or any between two where the sides only match over
     * a stretch. [more] when there are other solutions outside that one.
     */
    data class Always(
        val unknown: String,
        val from: Double?,
        val to: Double?,
        val more: Boolean = false,
    ) : Answer

    /** An equation with no unknown in it: whether its sides are equal, and what they are. */
    data class Compared(val equal: Boolean, val left: Double, val right: Double) : Answer

    /** Why there is no answer, as a string and the one argument it can take. */
    data class Failed(@StringRes val messageRes: Int, val detail: String = "") : Answer

    /** What the lines have set so far. */
    class Scope(
        val values: Map<String, Double> = emptyMap(),
        val functions: Map<String, UserFunction> = emptyMap(),
    ) {
        val names: Names get() = Names(values.keys, functions.keys, sheet = true)
    }

    /** Each line's answer, and the [Scope] after the last of them. */
    class Result(val answers: Map<Int, Answer>, val scope: Scope)

    /**
     * [lines] from the top. [onCheck] is called every so often while one is
     * worked out, and can stop all of it by throwing (a coroutine's
     * `ensureActive`): nothing here catches what it throws.
     */
    fun answers(lines: List<Line>, degrees: Boolean, onCheck: () -> Unit = {}): Result {
        val values = LinkedHashMap<String, Double>()
        val functions = LinkedHashMap<String, UserFunction>()
        val answers = HashMap<Int, Answer>()
        var work = SHEET_WORK
        for (line in lines.take(MAX_LINES)) {
            onCheck()
            val allowed = minOf(LINE_WORK, work)
            val budget = Budget(allowed, onCheck)
            val answer = try {
                Worker(degrees, values, functions, budget).line(line)
            } catch (e: CalcException) {
                Failed(e.messageRes, e.detail)
            }
            work -= allowed - budget.remaining
            answers[line.number] = answer
            val number = when (answer) {
                is Value -> answer.value
                is Solved -> answer.solutions.singleOrNull()?.value?.takeIf { answer.total == 1 }
                else -> null
            }
            if (number != null) {
                values[resultName(line.number)] = number
                values[LAST_ANSWER] = number
            }
        }
        return Result(answers, Scope(values, functions))
    }

    /** The name a line's answer has: `r3` for line 3. */
    fun resultName(number: Int): String = "r$number"

    /**
     * Each side of an equation ([text]) as a function of `x`, for the graph:
     * [unknown] becomes x, and a name that already is x becomes its value.
     */
    fun graphSides(text: String, unknown: String, scope: Scope): List<String> {
        val (equation, _) = splitRange(text)
        return equation.split('=').take(2).map { side ->
            val names = Names(scope.values.keys + unknown, scope.functions.keys, sheet = true)
            val found = ArrayList<MathNotation.Name>()
            MathNotation.walk(MathNotation.parse(side, names)) { if (it is MathNotation.Name) found += it }
            val out = StringBuilder(side)
            for (name in found.sortedByDescending { it.start }) {
                val value = scope.values[name.name]
                if (name.name == unknown) {
                    out.replace(name.start, name.end, "x")
                } else if (name.name == "x" && value != null) {
                    out.replace(name.start, name.end, "($value)")
                }
            }
            out.toString().trim()
        }
    }

    /** Whether [answer] is to something the graph can draw: a function of one value, or the two sides of an equation. */
    fun canGraph(answer: Answer): Boolean =
        answer is Defined && answer.params.size == 1 || answer is Solved || answer is Always

    // -------------------------------------------------------------------- text

    /** `x = (1 + √5)/2 ≈ 1.61803399`. */
    fun solutionText(unknown: String, solution: Solution, precision: Int): String =
        "$unknown = ${MathPaper.withDecimals(solution.exact, solution.value, precision)}"

    /** [answer] on its own, to put into a text: `9`, or `x = -2, x = 2`. Null where it has no number. */
    fun answerText(answer: Answer, precision: Int): String? = when (answer) {
        is Value -> CalcEngine.format(answer.value, precision)
        is Solved -> answer.solutions
            .joinToString(", ") { "${answer.unknown} = ${CalcEngine.format(it.value, precision)}" }
            .ifEmpty { null }
        else -> null
    }

    /** A line and its answer together: `5+4 = 9`, `x^2 = 4: x = -2, x = 2`. */
    fun lineText(text: String, answer: Answer?, precision: Int): String {
        val line = text.trim()
        val found = answer?.let { answerText(it, precision) } ?: return line
        return when {
            answer is Solved -> "$line: $found"
            // a = 5 says it all.
            line.substringAfter('=', "").trim() == found -> line
            else -> "$line = $found"
        }
    }

    // ------------------------------------------------------------------- names

    private const val LAST_ANSWER = "ans"
    private val RESULT_NAME = Regex("r[0-9]+")

    /** Whether [text] is one name, in the shape the engine reads: letters, then any digits and underscores. */
    private fun isName(text: String): Boolean {
        if (text.isEmpty() || !text[0].isLetter() || text[0] == 'π') return false
        return CalcEngine.nameEnd(text, 0) { true } == text.length
    }

    /** Names that already mean something else. */
    private fun isReserved(name: String): Boolean =
        name == "e" || name.lowercase() == "pi" || name.startsWith("mod") || name == LAST_ANSWER ||
            name.lowercase() in CalcEngine.FUNCTION_NAMES || RESULT_NAME.matches(name)

    /** The parameters of `f(x, y)`, with the f in front: null for anything else. */
    private fun heading(text: String): List<String>? {
        val open = text.indexOf('(')
        if (open <= 0 || !text.endsWith(')')) return null
        val parts = listOf(text.substring(0, open)) + text.substring(open + 1, text.length - 1).split(',')
        return parts.map { it.trim() }.takeIf { all -> all.all(::isName) }
    }

    /** [text] without the `[from, to]` at its end, and what was in that, or null. */
    private fun splitRange(text: String): Pair<String, String?> {
        val trimmed = text.trim()
        val open = trimmed.lastIndexOf('[')
        if (open < 0) return trimmed to null
        return trimmed.substring(0, open).trim() to trimmed.substring(open + 1).removeSuffix("]")
    }

    // ------------------------------------------------------------------ a line

    /** Works out one line, adding what it sets to [values] and [functions]. */
    private class Worker(
        private val degrees: Boolean,
        private val values: MutableMap<String, Double>,
        private val functions: MutableMap<String, UserFunction>,
        private val budget: Budget,
    ) {
        private val names = Names(values.keys, functions.keys, sheet = true)

        fun line(line: Line): Answer {
            if (line.text.isBlank()) return Blank
            if (line.text.length > MAX_LENGTH) return Failed(R.string.core_tools_calc_error_too_complex)
            val (text, rangeText) = splitRange(line.text)
            val sides = text.split('=').map { it.trim() }
            val range = rangeText?.let { range(it) ?: return Failed(R.string.core_tools_math_sheet_error_range) }
            if (sides.size == 1) {
                if (range != null) return Failed(R.string.core_tools_math_sheet_error_range_alone)
                return unknowns(text).firstOrNull()?.let { Failed(R.string.core_tools_math_sheet_error_no_value, it) }
                    ?: Value(evaluate(text), resultName(line.number))
            }
            if (sides.size > 2) return Failed(R.string.core_tools_math_sheet_error_two_equals)
            val (left, right) = sides
            if (left.isEmpty() || right.isEmpty()) return Failed(R.string.core_tools_calc_error_incomplete)
            if (range == null) {
                define(left, right)?.let { return it }
                assign(left, right)?.let { return it }
            }
            return equation(left, right, range)
        }

        private fun range(text: String): Pair<Double, Double>? {
            val ends = text.split(',', ';')
            if (ends.size != 2) return null
            val from = evaluate(ends[0])
            val to = evaluate(ends[1])
            return (minOf(from, to) to maxOf(from, to)).takeIf { from != to }
        }

        private fun evaluate(text: String): Double = CalcEngine.evaluate(text, degrees, values, functions, budget)

        /** The names in [text] that have no value yet, in the order they come. */
        private fun unknowns(text: String, known: Names = names): Set<String> {
            val found = LinkedHashSet<String>()
            MathNotation.walk(MathNotation.parse(text, known)) { node ->
                if (node is MathNotation.Name && node.name !in known.variables && !CalcEngine.isBuiltIn(node.name)) {
                    found += node.name
                }
            }
            return found
        }

        /**
         * `f(x) = …`, or null where [left] is no such heading. Once there is an
         * f, the same shape is an equation about it: `f(x) = 5` asks for x.
         */
        private fun define(left: String, right: String): Answer? {
            val all = heading(left) ?: return null
            val name = all[0]
            val params = all.drop(1)
            if (name in functions || name in values) return null
            (all.firstOrNull(::isReserved))?.let {
                // sin(x) = … is an equation about the sine.
                return if (it == name && CalcEngine.isBuiltIn(name)) null else Failed(R.string.core_tools_math_sheet_error_reserved, it)
            }
            if (params.distinct().size != params.size) return Failed(R.string.core_tools_math_sheet_error_same_name)
            val inside = Names(values.keys + params, functions.keys, sheet = true)
            val missing = unknowns(right, inside)
            if (name in missing) return Failed(R.string.core_tools_math_sheet_error_own_function, name)
            missing.firstOrNull()?.let { return Failed(R.string.core_tools_math_sheet_error_no_value, it) }
            // Any values will do to see that it reads. Having none there is no fault.
            CalcEngine.valueAt(right, degrees, values + params.associateWith { TRIAL }, functions, budget)
            functions[name] = UserFunction(params, right)
            return Defined(name, params)
        }

        /**
         * `a = …`, or null where this is an equation: something else on the
         * left, or a name on the right with no value yet (`x = cos(x)`).
         */
        private fun assign(left: String, right: String): Answer? {
            if (!isName(left) || unknowns(right).isNotEmpty()) return null
            if (isReserved(left) || left in functions) return Failed(R.string.core_tools_math_sheet_error_reserved, left)
            val value = evaluate(right)
            values[left] = value
            return Value(value, left)
        }

        private fun equation(left: String, right: String, range: Pair<Double, Double>?): Answer {
            val unknowns = unknowns(left) + unknowns(right)
            // A line's answer, with no such line: not something to solve for.
            unknowns.firstOrNull(::isReserved)?.let { return Failed(R.string.core_tools_math_sheet_error_no_value, it) }
            if (unknowns.size > 1) {
                return Failed(R.string.core_tools_math_sheet_error_two_unknowns, unknowns.joinToString(", "))
            }
            val unknown = unknowns.firstOrNull()
            if (unknown == null) {
                if (range != null) return Failed(R.string.core_tools_math_sheet_error_range_alone)
                val a = evaluate(left)
                val b = evaluate(right)
                return Compared(abs(a - b) <= max(abs(a), abs(b)) * EQUAL, a, b)
            }
            val vars = HashMap(values)
            fun side(text: String, at: Double): Double {
                vars[unknown] = at
                return CalcEngine.valueAt(text, degrees, vars, functions, budget)
            }
            // Whether both sides read at all, with the reason if one does not.
            side(left, TRIAL)
            side(right, TRIAL)
            polynomial(left, right, unknown)?.let { return solveExactly(it, unknown, range) }
            return search(unknown, range) { side(left, it) - side(right, it) }
        }

        // -------------------------------------------------------------- exact

        /**
         * left − right as c + b·x + a·x², or null where it is anything else.
         * A coefficient that is only what rounding left behind (0.1 + 0.2 −
         * 0.3) counts as zero.
         */
        private fun polynomial(left: String, right: String, unknown: String): DoubleArray? {
            val inside = Names(values.keys + unknown, functions.keys, sheet = true)
            val bound = mapOf(unknown to doubleArrayOf(0.0, 1.0, 0.0))
            val a = polynomial(MathNotation.parse(left, inside), left, bound, 0) ?: return null
            val b = polynomial(MathNotation.parse(right, inside), right, bound, 0) ?: return null
            return DoubleArray(DEGREES) {
                val difference = a[it] - b[it]
                if (abs(difference) <= (abs(a[it]) + abs(b[it])) * ROUNDING) 0.0 else difference
            }.takeIf { all -> all.all { it.isFinite() } }
        }

        private fun constant(value: Double) = doubleArrayOf(value, 0.0, 0.0)

        /**
         * [node], read from [text], as a polynomial of degree 2 at most, where
         * [bound] gives the names that are not just numbers. Parts without one
         * of those are worked out by the engine, whatever is in them.
         */
        private fun polynomial(node: Node, text: String, bound: Map<String, DoubleArray>, depth: Int): DoubleArray? {
            if (depth > MAX_CALLS) return null
            fun read(n: Node) = polynomial(n, text, bound, depth)
            var varies = false
            MathNotation.walk(node) { if (it is MathNotation.Name && it.name in bound) varies = true }
            if (!varies) {
                val value = CalcEngine.valueAt(text.substring(node.start, node.end), degrees, values, functions, budget)
                return if (value.isFinite()) constant(value) else null
            }
            return when (node) {
                is MathNotation.Name -> bound[node.name]
                is MathNotation.Group -> read(node.body)
                is MathNotation.Signed -> read(node.body)?.let { p -> if (node.minus) scaled(p, -1.0) else p }
                is MathNotation.Sum -> {
                    // A share of what is before it, not a number to add: x + 10%.
                    if (node.rest.any { (it.node as? MathNotation.Postfix)?.mark == '%' }) return null
                    var sum = read(node.first) ?: return null
                    for (term in node.rest) {
                        val next = read(term.node) ?: return null
                        val sign = if (term.minus) -1 else 1
                        sum = DoubleArray(DEGREES) { sum[it] + sign * next[it] }
                    }
                    sum
                }
                is MathNotation.Product -> node.rest.fold(read(node.first)) { product, factor ->
                    product?.let { p -> read(factor.node)?.let { times(p, it) } }
                }
                is MathNotation.Quotient -> {
                    val under = read(node.under)?.takeIf { it[1] == 0.0 && it[2] == 0.0 && it[0] != 0.0 } ?: return null
                    read(node.over)?.let { over -> DoubleArray(DEGREES) { over[it] / under[0] } }
                }
                is MathNotation.Power -> {
                    val base = read(node.base) ?: return null
                    val power = read(node.exponent)?.takeIf { it[1] == 0.0 && it[2] == 0.0 } ?: return null
                    when (power[0]) {
                        1.0 -> base
                        2.0 -> times(base, base)
                        else -> null
                    }
                }
                is MathNotation.Postfix -> if (node.mark == '%') read(node.body)?.let { scaled(it, 0.01) } else null
                is MathNotation.Call -> {
                    val function = functions[node.name]?.takeIf { it.params.size == node.args.size } ?: return null
                    val inner = HashMap<String, DoubleArray>()
                    for ((i, param) in function.params.withIndex()) inner[param] = read(node.args[i]) ?: return null
                    val inside = Names(values.keys + inner.keys, functions.keys, sheet = true)
                    polynomial(MathNotation.parse(function.body, inside), function.body, inner, depth + 1)
                }
                else -> null
            }
        }

        private fun scaled(p: DoubleArray, by: Double) = DoubleArray(DEGREES) { p[it] * by }

        private fun times(p: DoubleArray, q: DoubleArray): DoubleArray? {
            if (p[2] * q[1] != 0.0 || p[1] * q[2] != 0.0 || p[2] * q[2] != 0.0) return null
            return doubleArrayOf(p[0] * q[0], p[0] * q[1] + p[1] * q[0], p[0] * q[2] + p[1] * q[1] + p[2] * q[0])
        }

        private fun solveExactly(p: DoubleArray, unknown: String, range: Pair<Double, Double>?): Answer {
            val (c, b, a) = p.toList()
            val all: List<Solution>
            var twice = false
            var realOnly = false
            if (a == 0.0 && b == 0.0) {
                if (c == 0.0) return Always(unknown, range?.first, range?.second)
                all = emptyList()
            } else if (a == 0.0) {
                all = listOf(Solution(-c / b + 0.0, exactLinear(b, c)))
            } else {
                val inside = b * b - 4 * a * c
                val none = (b * b + abs(4 * a * c)) * ROUNDING
                if (abs(inside) <= none) {
                    twice = true
                    all = listOf(Solution(-b / (2 * a) + 0.0, exactLinear(2 * a, b)))
                } else if (inside < 0) {
                    realOnly = true
                    all = emptyList()
                } else {
                    // The usual formula takes two close numbers apart when b is
                    // large; this one adds them, and finds the other root from it.
                    val q = -(b + (if (b < 0) -1 else 1) * sqrt(inside)) / 2
                    val roots = listOf(q / a + 0.0, c / q + 0.0).sorted()
                    val exact = exactQuadratic(a, b, c)
                    all = roots.mapIndexed { i, root -> Solution(root, exact?.get(i)) }
                }
            }
            if (range == null) return Solved(unknown, all, all.size, Everywhere, realOnly, twice)
            val inside = all.filter { it.value in range.first..range.second }
            return Solved(unknown, inside, inside.size, Between(range.first, range.second, asked = true), twice = twice && inside.isNotEmpty())
        }

        // ------------------------------------------------------------- search

        private fun search(unknown: String, range: Pair<Double, Double>?, g: (Double) -> Double): Answer {
            val from = range?.first ?: -WIDTH
            val to = range?.second ?: WIDTH
            val found = MathRoots.find(from, to, SAMPLES, g)
            found.stretches.minByOrNull { if (it.from <= 0 && it.to >= 0) 0.0 else minOf(abs(it.from), abs(it.to)) }?.let {
                val more = found.stretches.size > 1 || found.roots.isNotEmpty()
                return Always(unknown, it.from, it.to, more)
            }
            val shown = found.roots.sortedBy { abs(it) }.take(MAX_SOLUTIONS).sorted()
            if (shown.isNotEmpty() || range != null) {
                return Solved(unknown, shown.map { Solution(it, null) }, found.roots.size, Between(from, to, asked = range != null))
            }
            // Nothing near zero: the formulas' own search, from 10^-40 to 10^40 each way.
            val far = MathFormulas.findRoot(0.0, g)?.takeIf { root ->
                // A function that fades away or levels off is zero everywhere
                // past some point; that is no solution.
                (g(root) != 0.0 || g(root * 2) != 0.0 || g(root * 4) != 0.0) && !MathRoots.atHole(root, g)
            }
            return Solved(
                unknown,
                listOfNotNull(far?.let { Solution(it, null) }),
                if (far == null) 0 else 1,
                Between(from, to, asked = false, beyond = far == null || abs(far) > WIDTH),
            )
        }
    }

    // ------------------------------------------------------------- exact roots

    /**
     * [values] as whole numbers in the same proportions, in their lowest
     * terms and with the last one positive. Null unless they are fractions
     * that a person would write.
     */
    private fun wholes(vararg values: Double): LongArray? {
        var under = 1L
        val parts = values.map { value ->
            val (top, bottom) = MathPaper.fraction(abs(value), MAX_BOTTOM) ?: return null
            under = under / MathPaper.gcd(under, bottom) * bottom
            if (under > MAX_BOTTOM) return null
            (if (value < 0) -top else top) to bottom
        }
        val whole = parts.map { (top, bottom) -> top * (under / bottom) }
        if (whole.any { abs(it) > MAX_WHOLE }) return null
        val common = whole.fold(0L, MathPaper::gcd)
        if (common == 0L) return null
        val sign = if (whole.last() < 0) -1 else 1
        return LongArray(whole.size) { whole[it] / common * sign }
    }

    private fun signed(value: Long): String = if (value < 0) "−${-value}" else "$value"

    /** −c/b as a fraction, or null for a whole number or where the coefficients are no fractions. */
    internal fun exactLinear(b: Double, c: Double): String? {
        val (top, bottom) = wholes(c, b) ?: return null
        return if (bottom == 1L || top == 0L) null else "${signed(-top)}/$bottom"
    }

    /**
     * Both roots of ax² + bx + c, smaller first, in fractions and square
     * roots: `(1 − √5)/2`. A whole root is null, and so is the pair where the
     * coefficients are no fractions.
     */
    internal fun exactQuadratic(a: Double, b: Double, c: Double): List<String?>? {
        val (wc, wb, wa) = wholes(c, b, a) ?: return null
        val inside = wb * wb - 4 * wa * wc
        if (inside <= 0) return null
        val (outside, root) = MathPaper.splitRoot(inside)
        if (root == 1L) {
            return listOf(-wb - outside, -wb + outside).map { top ->
                val common = MathPaper.gcd(top, 2 * wa)
                val under = 2 * wa / common
                if (under == 1L) null else "${signed(top / common)}/$under"
            }
        }
        val common = MathPaper.gcd(MathPaper.gcd(wb, outside), 2 * wa)
        val rational = -wb / common
        val under = 2 * wa / common
        val surd = MathPaper.scaled(outside / common, "√$root", 1)
        return listOf("−", "+").map { sign ->
            val top = when {
                rational != 0L -> "${signed(rational)} $sign $surd"
                sign == "−" -> "−$surd"
                else -> surd
            }
            when {
                under == 1L -> top
                rational != 0L -> "($top)/$under"
                else -> "$top/$under"
            }
        }
    }

    // ------------------------------------------------------------------ limits

    /** Lines past this are not worked out. */
    const val MAX_LINES = 60

    /** A longer line is not worked out. */
    const val MAX_LENGTH = 400

    /**
     * The values one line may read: a solve looks at the equation thousands
     * of times, and each time reads every value in it.
     */
    private const val LINE_WORK = 3_000_000

    /** The same for all the lines together. */
    private const val SHEET_WORK = 12_000_000

    /** Solutions listed for one equation, the ones nearest zero. */
    private const val MAX_SOLUTIONS = 8

    /** An equation with no range of its own is searched this far each way, at [SAMPLES] even steps. */
    private const val WIDTH = 1000.0
    private const val SAMPLES = 8000

    /** A value with no special meaning, to try an expression with. */
    private const val TRIAL = 0.7320508

    /** The coefficients up to x². */
    private const val DEGREES = 3
    private const val MAX_CALLS = 8
    private const val EQUAL = 1e-12
    private const val ROUNDING = 1e-14
    private const val MAX_BOTTOM = 100_000L
    private const val MAX_WHOLE = 1_000_000_000L
}
