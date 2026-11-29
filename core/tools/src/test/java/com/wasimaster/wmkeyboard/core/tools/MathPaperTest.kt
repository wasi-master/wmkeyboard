package com.wasimaster.wmkeyboard.core.tools

import com.wasimaster.wmkeyboard.core.tools.MathNotation.Call
import com.wasimaster.wmkeyboard.core.tools.MathNotation.Choose
import com.wasimaster.wmkeyboard.core.tools.MathNotation.Group
import com.wasimaster.wmkeyboard.core.tools.MathNotation.Missing
import com.wasimaster.wmkeyboard.core.tools.MathNotation.Modulo
import com.wasimaster.wmkeyboard.core.tools.MathNotation.Name
import com.wasimaster.wmkeyboard.core.tools.MathNotation.Node
import com.wasimaster.wmkeyboard.core.tools.MathNotation.Num
import com.wasimaster.wmkeyboard.core.tools.MathNotation.Postfix
import com.wasimaster.wmkeyboard.core.tools.MathNotation.Power
import com.wasimaster.wmkeyboard.core.tools.MathNotation.Product
import com.wasimaster.wmkeyboard.core.tools.MathNotation.Quotient
import com.wasimaster.wmkeyboard.core.tools.MathNotation.Root
import com.wasimaster.wmkeyboard.core.tools.MathNotation.Sum
import com.wasimaster.wmkeyboard.tools.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The calculator's paper display (#1574): an expression read into a tree that
 * groups it the way the engine works it out, set with a caret position at
 * every place one is needed, read aloud, and its answer put exactly.
 */
class MathPaperTest {

    /** A tree in brackets, the fully explicit form of what was parsed. */
    private fun shape(node: Node): String = when (node) {
        is Missing -> "_"
        is Num -> node.text
        is Name -> node.name
        is MathNotation.Symbol -> "'${node.text}'"
        is Group -> "(${shape(node.body)}${if (node.closed) ")" else ""}"
        is MathNotation.Signed -> (if (node.minus) "neg " else "pos ") + shape(node.body)
        is Sum -> "[" + shape(node.first) + node.rest.joinToString("") { (if (it.minus) " - " else " + ") + shape(it.node) } + "]"
        is Product -> "[" + shape(node.first) + node.rest.joinToString("") { (if (it.at >= 0) " × " else " ") + shape(it.node) } + "]"
        is Quotient -> "{${shape(node.over)} / ${shape(node.under)}}"
        is Modulo -> "[${shape(node.left)} mod ${shape(node.right)}]"
        is Choose -> "[${shape(node.n)} ${if (node.combinations) "C" else "P"} ${shape(node.r)}]"
        is Power -> "{${shape(node.base)} ^ ${shape(node.exponent)}}"
        is Postfix -> shape(node.body) + node.mark
        is Root -> "√<${shape(node.body)}>"
        is Call -> "${node.name}<${node.args.joinToString { shape(it) }}${if (node.closed || node.open < 0) ">" else ""}"
        is MathNotation.Row -> node.items.joinToString(" ; ") { shape(it) }
    }

    private fun parsed(text: String, names: MathNotation.Names = MathNotation.Names()) = shape(MathNotation.parse(text, names))

    @Test
    fun groupsTheWayTheEngineWorksItOut() {
        assertEquals("[1 + {2 / 3}]", parsed("1+2/3"))
        // Left to right: a half times x, not one over 2x.
        assertEquals("[{1 / 2} x]", parsed("1/2x"))
        assertEquals("{[2 x] / 3}", parsed("2x÷3"))
        assertEquals("[2 × {3 / 4}]", parsed("2×3÷4"))
        assertEquals("{{1 / 2} / 3}", parsed("1/2/3"))
        assertEquals("{2 ^ {3 ^ 2}}", parsed("2^3^2"))
        assertEquals("neg {2 ^ 2}", parsed("-2^2"))
        assertEquals("{2 ^ neg 1}", parsed("2^-1"))
        assertEquals("√<{9 ^ 2}>", parsed("√9^2"))
        assertEquals("{sqrt<9> ^ 2}", parsed("sqrt(9)^2"))
        assertEquals("sin<{x ^ 2}>", parsed("sin x^2"))
        assertEquals("{5! ^ 2}", parsed("5!^2"))
        assertEquals("[2 π]", parsed("2π"))
        assertEquals("pi", parsed("pi"))
    }

    @Test
    fun modAndCountingTakeTheWholeTermBeforeThem() {
        assertEquals("{[[2 × 5] mod 3] / 2}", parsed("2×5 mod 3÷2"))
        assertEquals("[[2 × 5] C 2]", parsed("2×5C2"))
        assertEquals("[5 P 3]", parsed("5p3"))
        // Not a count: the start of a longer name.
        assertEquals("[2 cos<30>]", parsed("2cos(30)"))
        assertEquals("[10 mod 3]", parsed("10%3"))
        assertEquals("[100 + 20%]", parsed("100+20%"))
    }

    @Test
    fun aHalfTypedExpressionStillReads() {
        assertEquals("_", parsed(""))
        assertEquals("[5 + _]", parsed("5+"))
        assertEquals("{1 / _}", parsed("1/"))
        assertEquals("{2 ^ _}", parsed("2^"))
        assertEquals("√<_>", parsed("√"))
        assertEquals("sin<_", parsed("sin("))
        assertEquals("([2 + 3]", parsed("(2+3"))
        assertEquals("5 ; ')'", parsed("5)"))
        assertEquals("[_ × 5]", parsed("×5"))
        assertEquals("'#' ; 1", parsed("#1"))
        assertEquals("x ; '=' ; 5", parsed("x=5"))
    }

    @Test
    fun anyTextAtAllIsReadWithoutFailing() {
        val pieces = listOf(
            "1", "2.5", "e", "1e", "1e-3", "+", "−", "-", "×", "/", "^", "(", ")", "√", "sin", "sin(", "abs(", "!",
            "%", "mod", "P", "c", "π", "x", " ", "=", ",", "[", "#", ".", "pi", "exp(", "cbrt(", "asin(", "é", "😀",
        )
        val random = java.util.Random(7)
        repeat(4000) {
            val text = buildString { repeat(1 + random.nextInt(12)) { append(pieces[random.nextInt(pieces.size)]) } }
            for (names in listOf(MathNotation.Names(), MathNotation.Names(setOf("x"), setOf("f"), sheet = true))) {
                val node = MathNotation.parse(text, names)
                MathNotation.walk(node) { assertTrue("$text: $it", it.start in 0..text.length && it.end in it.start..text.length) }
                for (caret in listOf(-1, 0, text.length / 2, text.length)) marks(MathPaper.typeset(text, caret, names), text)
                assertNotNull(MathPaper.spoken(node) { id, _ -> "$id" })
            }
        }
        // Brackets and signs past any sensible depth neither overflow nor hang.
        for (deep in listOf("(", "-", "√", "2^", "sin(")) MathPaper.typeset(deep.repeat(400))
    }

    /** Where the caret can stand: the index to whether it is the end of a piece (true) or the start of one. */
    private fun marks(node: LatexMath.Node, text: String = ""): Map<Int, Boolean> {
        val starts = HashSet<Int>()
        val ends = HashSet<Int>()
        fun visit(n: LatexMath.Node) {
            when (n) {
                is LatexMath.Marked -> {
                    if (n.start >= 0) starts.add(n.start)
                    if (n.end >= 0) assertTrue("end ${n.end} twice: $text", ends.add(n.end))
                    visit(n.body)
                }
                is LatexMath.Row -> n.items.forEach(::visit)
                is LatexMath.Frac -> { visit(n.num); visit(n.den) }
                is LatexMath.Root -> { visit(n.body); n.index?.let(::visit) }
                is LatexMath.Scripts -> { visit(n.base); n.sup?.let(::visit); n.sub?.let(::visit) }
                is LatexMath.Fenced -> visit(n.body)
                is LatexMath.Atom, is LatexMath.Space -> Unit
                else -> error("not drawn by the calculator: $n")
            }
        }
        visit(node)
        return (starts + ends).associateWith { it in ends }
    }

    @Test
    fun theCaretCanStandAtEveryPlaceThatTypesSomethingElse() {
        for (text in listOf("12+3", "1/2", "x^2", "(1+2)/(3+4)", "√(2+1)", "2^(1+2)", "sqrt(2)", "abs(3)", "5C2", "exp(2)", "1.5e-3")) {
            for (caret in 0..text.length) {
                val marks = marks(MathPaper.typeset(text, caret))
                assertTrue("$text|$caret: ${marks.keys.sorted()}", 0 in marks && text.length in marks)
            }
        }
        // Each side of a hidden operator: the top of the fraction, and the bottom.
        assertEquals(setOf(0, 1, 2, 3), marks(MathPaper.typeset("1/2")).keys)
        // After a digit in a power, the next one goes up there too.
        assertEquals(true, marks(MathPaper.typeset("x^2+1"))[3])
    }

    @Test
    fun needlessBracketsGoUnlessTheCaretIsInThem() {
        val text = "(1+2)/3"
        fun fenced(caret: Int): Boolean {
            var found = false
            fun visit(n: LatexMath.Node) {
                when (n) {
                    is LatexMath.Fenced -> found = true
                    is LatexMath.Marked -> visit(n.body)
                    is LatexMath.Row -> n.items.forEach(::visit)
                    is LatexMath.Frac -> { visit(n.num); visit(n.den) }
                    else -> Unit
                }
            }
            visit(MathPaper.typeset(text, caret))
            return found
        }
        assertFalse(fenced(-1))
        assertFalse(fenced(text.length))
        assertTrue(fenced(2))
    }

    @Test
    fun theEngineAndTheTreeAgreeOnNames() {
        for (name in CalcEngine.FUNCTION_NAMES) {
            // Throws for a name the engine does not have.
            CalcEngine.valueAt("$name(1)", false, emptyMap())
            assertEquals("$name<1>", parsed("$name(1)"))
        }
        val names = MathNotation.Names(setOf("x2", "c"), setOf("f"), sheet = true)
        assertEquals("[2 x2]", parsed("2x2", names))
        assertEquals("f<3, x2>", parsed("f(3,x2)", names))
        // A variable called c is not "choose".
        assertEquals("[2 c]", parsed("2c", names))
        // Nor is one with no value yet, unless something to choose follows.
        assertEquals("[2 p] ; '=' ; 10", parsed("2p=10", names))
        assertEquals("[5 P 2]", parsed("5p2", names))
    }

    private val words = mapOf(
        R.string.core_tools_math_say_blank to "blank",
        R.string.core_tools_math_say_plus to "plus",
        R.string.core_tools_math_say_over to "%s over %s",
        R.string.core_tools_math_say_fraction to "fraction, %s, over, %s, end of fraction",
        R.string.core_tools_math_say_squared to "%s squared",
        R.string.core_tools_math_say_power to "%s to the power of %s",
        R.string.core_tools_math_say_root to "square root of %s, end of root",
        R.string.core_tools_math_say_equals to "equals",
    )

    private fun spoken(text: String) =
        MathPaper.spoken(MathNotation.parse(text)) { id, args -> words.getValue(id).format(*args.toTypedArray()) }

    @Test
    fun readsAloudAsMaths() {
        assertEquals("e to the power of π", spoken("e^pi"))
        assertEquals("i squared", spoken("i^2"))
        assertEquals("3 over 4", spoken("3/4"))
        assertEquals("fraction, 1 plus 2, over, 3, end of fraction", spoken("(1+2)/3"))
        assertEquals("square root of 2, end of root plus 1", spoken("√(2)+1"))
        assertEquals("2 over blank", spoken("2/"))
    }

    @Test
    fun answersAreExactWhereTheyCanBe() {
        assertEquals("1/3", MathPaper.exact(1.0 / 3))
        assertEquals("−3/4", MathPaper.exact(-0.75))
        assertEquals("√2", MathPaper.exact(Math.sqrt(2.0)))
        assertEquals("√3/2", MathPaper.exact(CalcEngine.evaluate("cos(30)")))
        assertEquals("1/2", MathPaper.exact(CalcEngine.evaluate("sin(30)")))
        assertEquals("2√3", MathPaper.exact(Math.sqrt(12.0)))
        assertEquals("π/6", MathPaper.exact(Math.PI / 6))
        assertEquals("2π/3", MathPaper.exact(2 * Math.PI / 3))
        assertNull(MathPaper.exact(4.0))
        assertNull(MathPaper.exact(Math.E))
        assertNull(MathPaper.exact(Math.log(2.0)))
        assertNull(MathPaper.exact(0.123456789))
        val random = java.util.Random(11)
        repeat(20_000) { assertNull(MathPaper.exact(random.nextDouble() * 10)) }
    }

    @Test
    fun anExactAnswerIsTheSameNumberToTheEngine() {
        for (value in listOf(1.0 / 7, -22.0 / 9, Math.sqrt(8.0) / 3, Math.PI * 5 / 12, -Math.sqrt(0.6))) {
            val exact = MathPaper.exact(value)
            assertNotNull("$value", exact)
            assertEquals(value, CalcEngine.evaluate(exact!!), Math.abs(value) * 1e-14)
        }
    }

    @Test
    fun theAnswerLineSaysWhetherTheDecimalsAreExact() {
        assertEquals("= 3/4 = 0.75", MathPaper.answer("1/2+1/4", 0.75, 8))
        assertEquals("= 1/3 ≈ 0.33333333", MathPaper.answer("2/6", 1.0 / 3, 8))
        // Decimals in, decimals out; and no repeating what was typed.
        assertEquals("= 0.75", MathPaper.answer("0.5+0.25", 0.75, 8))
        assertEquals("= 0.75", MathPaper.answer("3÷4", 0.75, 8))
        assertEquals("= 1.2e20", MathPaper.answer("12×10^19", 1.2e20, 8))
    }
}
