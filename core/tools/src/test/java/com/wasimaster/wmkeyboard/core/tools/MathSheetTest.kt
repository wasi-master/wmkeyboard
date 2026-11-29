package com.wasimaster.wmkeyboard.core.tools

import com.wasimaster.wmkeyboard.core.tools.MathSheet.Between
import com.wasimaster.wmkeyboard.core.tools.MathSheet.Solved
import com.wasimaster.wmkeyboard.core.tools.MathSheet.Value
import com.wasimaster.wmkeyboard.tools.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** The calculator's equation page (#1574): its lines, its solver, and what it keeps. */
class MathSheetTest {

    private fun sheet(vararg lines: String, degrees: Boolean = true) =
        MathSheet.answers(lines.mapIndexed { i, text -> MathSheet.Line(i + 1, text) }, degrees)

    /** The last line's answer. */
    private fun last(vararg lines: String, degrees: Boolean = true) = sheet(*lines, degrees = degrees).answers.getValue(lines.size)

    private fun solved(vararg lines: String, degrees: Boolean = true): Solved {
        val answer = last(*lines, degrees = degrees)
        assertTrue("${lines.toList()}: $answer", answer is Solved)
        return answer as Solved
    }

    private fun roots(vararg lines: String, degrees: Boolean = true) = solved(*lines, degrees = degrees).solutions.map { it.value }

    private fun error(vararg lines: String): Int {
        val answer = last(*lines)
        assertTrue("${lines.toList()}: $answer", answer is MathSheet.Failed)
        return (answer as MathSheet.Failed).messageRes
    }

    private fun assertRoots(expected: List<Double>, actual: List<Double>, within: Double = 1e-9) {
        assertEquals("$actual", expected.size, actual.size)
        expected.zip(actual).forEach { (e, a) -> assertEquals(e, a, within) }
    }

    @Test
    fun laterLinesUseEarlierOnes() {
        assertEquals(Value(351.0, "r3"), last("5+4", "20×18", "r2−r1"))
        assertEquals(Value(27.0, "r2"), last("9", "ans×3"))
        assertEquals(Value(50.0, "r3"), last("a = 5", "b = a^2", "a b/2.5"))
        assertEquals(Value(3.0, "a"), last("a = 2", "a = a + 1"))
        // Only the lines above count.
        assertEquals(R.string.core_tools_math_sheet_error_no_value, error("r2 + 1"))
        assertSame(MathSheet.Blank, last("  "))
    }

    @Test
    fun namesCanHaveDigitsAndBeTheLettersOfCounting() {
        assertEquals(Value(10.0, "r2"), last("c = 5", "2c"))
        assertEquals(Value(10.0, "r1"), last("5c2"))
        assertEquals(Value(7.0, "r3"), last("x1 = 3", "v_0 = 4", "x1 + v_0"))
        assertRoots(listOf(5.0), roots("2p = 10"))
        assertEquals(R.string.core_tools_math_sheet_error_reserved, error("pi = 3"))
        assertEquals(R.string.core_tools_math_sheet_error_reserved, error("r4 = 3"))
        // E is free, being a capital; e stays Euler's number.
        assertEquals(Value(5 * Math.E, "r2"), last("E = 5", "E e"))
    }

    @Test
    fun functionsTakeOneValueOrMoreAndUseEachOther() {
        assertEquals(MathSheet.Defined("f", listOf("x")), last("f(x) = x^2 + 1"))
        assertEquals(Value(10.0, "r2"), last("f(x) = x^2 + 1", "f(3)"))
        assertEquals(Value(26.0, "r3"), last("f(x) = x^2 + 1", "g(x, y) = f(x) + x y", "g(3, 16/3)"))
        // A parameter hides a value of the same name, and only inside.
        assertEquals(Value(11.0, "r4"), last("x = 7", "f(x) = 2x", "y = f(2)", "x + y"))
        assertEquals(R.string.core_tools_calc_error_too_few_values, error("g(x, y) = x + y", "g(1)"))
        assertEquals(R.string.core_tools_calc_error_too_many_values, error("f(x) = x", "f(1, 2)"))
        assertEquals(R.string.core_tools_calc_error_call_brackets, error("f(x) = x", "f 2"))
        assertEquals(R.string.core_tools_math_sheet_error_own_function, error("f(x) = f(x − 1)"))
        assertEquals(R.string.core_tools_math_sheet_error_no_value, error("f(x) = a x"))
        assertEquals(R.string.core_tools_math_sheet_error_same_name, error("f(x, x) = x"))
    }

    @Test
    fun linearEquationsAreExact() {
        val third = solved("3x + 1 = 2")
        assertEquals("1/3", third.solutions.single().exact)
        assertEquals(1, third.total)
        assertSame(MathSheet.Everywhere, third.looked)
        assertNull(solved("2x + 3 = 11").solutions.single().exact)
        assertEquals("−3/4", solved("4(x + 1) = 1").solutions.single().exact)
        // Very large and small coefficients lose nothing.
        assertRoots(listOf(5 / 6.67e-11), roots("6.67e-11 x = 5"), 1.0)
        // A formula, for whichever value is missing.
        assertRoots(listOf(5.0), roots("F = 10", "m = 2", "F = m a"))
        // The one solution can be used further down.
        assertEquals(Value(8.0, "r2"), last("2x = 8", "r1 × 2"))
    }

    @Test
    fun quadraticEquationsAreExact() {
        assertEquals(listOf("(1 − √5)/2", "(1 + √5)/2"), solved("x^2 = x + 1").solutions.map { it.exact })
        assertEquals(listOf("−√2", "√2"), solved("x^2 = 2").solutions.map { it.exact })
        assertEquals(listOf("−1/2", null), solved("2x^2 = 5x + 3").solutions.map { it.exact })
        assertRoots(listOf(-2.0, 3.0), roots("(x − 3)(x + 2) = 0"))
        assertRoots(listOf(-3.0, 1.0), roots("0.1x^2 + 0.2x = 0.3"))
        // Through a function, and with other values in it.
        assertRoots(listOf(-2.0, 2.0), roots("f(x) = x^2 + 1", "f(x) = 5"))
        assertRoots(listOf(0.0, 4.0), roots("a = 1", "b = 4", "a t^2 = b t"))
        // The smaller root of one large b is not rounded away.
        assertRoots(listOf(1e-8, 1e8), roots("x^2 − 100000000.00000001x + 1 = 0"), 1e-15)
    }

    @Test
    fun exactRootsAreTheRootsToTheEngine() {
        val random = java.util.Random(3)
        repeat(500) {
            val (a, b, c) = List(3) { random.nextInt(21) - 10 }
            if (a == 0) return@repeat
            for (root in solved("($a)x^2 + ($b)x + ($c) = 0").solutions) {
                root.exact?.let { assertEquals("$a $b $c $it", root.value, CalcEngine.evaluate(it), 1e-9) }
                assertEquals(0.0, a * root.value * root.value + b * root.value + c, 1e-9)
            }
        }
    }

    @Test
    fun itSaysHowManySolutionsThereAre() {
        // None at all, by algebra.
        val none = solved("2x + 1 = 2x + 5")
        assertEquals(0, none.total)
        assertSame(MathSheet.Everywhere, none.looked)
        val complex = solved("x^2 = −1")
        assertTrue(complex.realOnly && complex.total == 0)
        assertTrue(solved("x^2 + 1 = 2x").twice)
        assertEquals(MathSheet.Always("x", null, null), last("2x = x + x"))
        assertEquals(MathSheet.Always("x", null, null), last("0.1x + 0.2x = 0.3x"))
        assertTrue((last("2 + 2 = 4") as MathSheet.Compared).equal)
        assertTrue((last("0.1 + 0.2 = 0.3") as MathSheet.Compared).equal)
        assertEquals(MathSheet.Compared(false, 5.0, 6.0), last("5 = 6"))
    }

    @Test
    fun otherEquationsAreSearched() {
        assertRoots(listOf(0.7390851332151607), roots("x = cos(x)", degrees = false))
        assertRoots(listOf(-2.0, 0.0, 2.0), roots("x^3 = 4x"))
        assertRoots(listOf(Math.log(5.0)), roots("exp(x) = 5"))
        // Only touching zero, twice in one step, at a domain's edge, at a corner.
        assertRoots(listOf(1.0), roots("(x − 1)^2 exp(x) = 0"))
        assertRoots(listOf(0.1, 0.2), roots("(x − 0.1)(x − 0.2)exp(x) = 0"))
        assertRoots(listOf(1.0), roots("√(x − 1) = 0"))
        assertRoots(listOf(0.1), roots("abs(x − 0.1) = 0"))
        assertRoots(listOf(-3.0, 3.0), roots("abs(x) = 3"))
        // Far out, where the steps do not reach.
        val far = solved("x^3 = 10^15")
        assertRoots(listOf(1e5), far.solutions.map { it.value }, 1e-3)
        assertTrue((far.looked as Between).beyond)
    }

    @Test
    fun whatIsNotASolutionIsLeftOut() {
        for (text in listOf("exp(x) = 0", "1/x = 0", "1/x^3 = 0", "floor(x) = 2.5", "(x^2 − 4)/(x − 2) = 4", "(x^2 − 0.01)/(x − 0.1) = 0.2", "√x = −1", "x^4 = −1")) {
            assertEquals(text, 0, solved(text).total)
        }
        // A pole changes sign too.
        assertRoots(listOf(45.0), roots("tan(x) = 1 [0, 180]"))
    }

    @Test
    fun manySolutionsAreCountedAndTheNearestShown() {
        val many = solved("sin(x) = 0.5")
        assertEquals(11, many.total)
        assertEquals(8, many.solutions.size)
        assertEquals(Between(-1000.0, 1000.0, asked = false), many.looked)
        assertRoots(listOf(30.0, 150.0), many.solutions.map { it.value }.filter { it in 0.0..180.0 })
    }

    @Test
    fun aRangeKeepsTheAnswersInIt() {
        assertRoots(listOf(30.0, 150.0), roots("sin(x) = 0.5 [0, 360]"))
        assertRoots(listOf(90.0), roots("sin(x) = 1 [360, 0]"))
        assertRoots(listOf(2.0), roots("x^2 = 4 [0, 10]"))
        assertEquals(Between(5.0, 10.0, asked = true), solved("x^2 = 4 [5, 2×5]").looked)
        assertEquals(0, solved("x^2 = 4 [5, 10]").total)
        // With a range it is an equation, even where it could set a value.
        assertEquals(1, solved("x = 3 [0, 5]").total)
        assertEquals(R.string.core_tools_math_sheet_error_range, error("x^2 = 4 [5]"))
        assertEquals(R.string.core_tools_math_sheet_error_range_alone, error("5 + 4 [0, 1]"))
    }

    @Test
    fun aStretchWhereBothSidesMatchIsSaid() {
        val answer = last("abs(x) = x") as MathSheet.Always
        assertEquals(0.0, answer.from!!, 1e-9)
        assertEquals(1000.0, answer.to!!, 0.0)
        assertFalse(answer.more)
        assertEquals(MathSheet.Always("x", 2.0, 3.0), last("floor(x) = 2"))
        assertTrue((last("(abs(x) − x)(x + 5) = 0") as MathSheet.Always).more)
    }

    @Test
    fun badLinesSayWhyAndLeaveTheRestAlone() {
        assertEquals(R.string.core_tools_math_sheet_error_two_unknowns, error("x + y = 5"))
        assertEquals(R.string.core_tools_math_sheet_error_two_equals, error("x = 5 = y"))
        assertEquals(R.string.core_tools_math_sheet_error_no_value, error("x + 1"))
        assertEquals(R.string.core_tools_calc_error_incomplete, error("a ="))
        assertEquals(R.string.core_tools_calc_error_missing_bracket, error("2(x + 1 = 4"))
        assertEquals(Value(4.0, "r3"), last("a = 2", "a = (", "a × 2"))
    }

    @Test(timeout = 20_000)
    fun noLineCanHang() {
        // Each function uses the one above twice: 2^40 values to read.
        val doubling = arrayOf("f0(x) = x + 1") + Array(40) { "f${it + 1}(x) = f$it(x) + f$it(x + 1)" }
        assertTrue(last(*doubling, "f40(1)") is MathSheet.Failed)
        assertTrue(sheet(*doubling, "f40(1)").answers.values.count { it is MathSheet.Failed } > 10)
        // Just short of too complex, and then solved for.
        val many = doubling.take(14).toTypedArray()
        assertTrue(last(*many, "f12(x) exp(x) = 5") is MathSheet.Failed)
        assertTrue(last("(".repeat(300)) is MathSheet.Failed)
        assertTrue(last("-".repeat(300) + "1") is MathSheet.Failed)
        assertTrue(last("√".repeat(300) + "x = 1") is MathSheet.Failed)
        assertTrue(last("1".repeat(500)) is MathSheet.Failed)
        last("sin(1000x) cos(999x) exp(sin(x)) = 0.123")
        // The random lines of somebody resting a hand on the keypad.
        val pieces = listOf("x", "y", "f(", "(", ")", "=", "^", "2", "9999", "!", "/", "×", "+", "√", "sin(", "exp(", ",", "[", "]", "P", "ans", "r1", ".")
        val random = java.util.Random(5)
        repeat(40) {
            val lines = Array(5) { buildString { repeat(1 + random.nextInt(8)) { append(pieces[random.nextInt(pieces.size)]) } } }
            sheet(*lines)
        }
    }

    @Test
    fun theWorkCanBeStopped() {
        var checks = 0
        try {
            MathSheet.answers(listOf(MathSheet.Line(1, "x^5 = x + 1")), true) { if (++checks > 3) throw InterruptedException() }
            fail("went on to the end")
        } catch (_: InterruptedException) {
            assertEquals(4, checks)
        }
    }

    @Test
    fun theGraphGetsBothSidesInX() {
        val scope = sheet("x = 7", "a = 2", "f(u) = u^2").scope
        assertEquals(listOf("a x^2", "(7.0) + 1"), MathSheet.graphSides("a t^2 = x + 1 [0, 5]", "t", scope))
        assertEquals(listOf("f(x)", "5"), MathSheet.graphSides("f(x) = 5", "x", MathSheet.Scope(emptyMap(), scope.functions)))
    }

    @Test
    fun linesAreWrittenOutWithTheirAnswers() {
        fun text(vararg lines: String) = MathSheet.lineText(lines.last(), last(*lines), 4)
        assertEquals("5+4 = 9", text("5+4"))
        assertEquals("a = 5", text("a = 5"))
        assertEquals("a = 10/4 = 2.5", text("a = 10/4"))
        assertEquals("x^2 = 4: x = -2, x = 2", text("x^2 = 4"))
        assertEquals("f(x) = x^2", text("f(x) = x^2"))
        assertEquals("x + y = 1", text("x + y = 1"))
        val golden = solved("x^2 = x + 1")
        assertEquals("x = (1 + √5)/2 ≈ 1.618", MathSheet.solutionText("x", golden.solutions[1], 4))
        assertEquals("x = 1/2 = 0.5", MathSheet.solutionText("x", solved("2x = 1").solutions[0], 4))
    }

    @Test
    fun thePageKeepsItsLineNumbers() {
        val first = MathSheetDoc().withText(1, "5+4").below(1)
        assertEquals(2, first.line)
        val second = first.doc.withText(2, "r1×2").below(1)
        assertEquals(3, second.line)
        assertEquals(listOf(1, 3, 2), second.doc.lines.map { it.number })
        // Enter above an empty line goes to it.
        assertEquals(3, second.doc.below(1).line)
        val without = second.doc.without(3)
        assertEquals(listOf(1, 2), without.doc.lines.map { it.number })
        // Its number is not given out again.
        assertEquals(4, without.doc.below(2).line)
        assertEquals(1, MathSheetDoc().withText(1, "9").without(1).line)
        assertEquals("", MathSheetDoc().withText(1, "9").without(1).doc.text(1))
        assertEquals(2, second.doc.moved(3, 1))
        assertEquals(2, second.doc.moved(2, 5))
    }

    @Test
    fun formulasAreSavedByNameAndPutBack() {
        val doc = MathSheetDoc().saved(" Area ", "A = π r^2").saved("Speed", "v = d/t").saved("Area", "A = w h").saved("", "x")
        assertEquals(listOf("Area", "Speed"), doc.formulas.map { it.name })
        assertEquals("A = w h", doc.formulas[0].text)
        val put = doc.put(1, doc.formulas[1].text)
        assertEquals(1, put.line)
        assertEquals("v = d/t", put.doc.text(1))
        assertEquals(2, put.doc.put(1, "x").line)
        assertEquals(listOf("Speed"), doc.withoutFormula("Area").formulas.map { it.name })
    }

    @Test
    fun aKeyOfItsOwnDoesNotRunIntoTheNameBefore() {
        assertEquals("·sin(", MathSheetDoc.apart("2x", "sin("))
        assertEquals("·y", MathSheetDoc.apart("a + x1", "y"))
        assertEquals("x", MathSheetDoc.apart("2", "x"))
        assertEquals("x", MathSheetDoc.apart("sin(", "x"))
        assertEquals("+", MathSheetDoc.apart("x", "+"))
        assertEquals("x", MathSheetDoc.apart("", "x"))
    }

    @Test
    fun thePageSurvivesBeingStored() {
        val doc = MathSheetDoc().withText(1, "a = 5").below(1).doc.saved("F", "F = m a")
        assertEquals(doc, MathSheetDoc.decode(doc.encoded()))
        assertEquals(MathSheetDoc(), MathSheetDoc.decode(null))
        assertEquals(MathSheetDoc(), MathSheetDoc.decode("not json"))
        assertEquals(MathSheetDoc(), MathSheetDoc.decode("""{"lines":[]}"""))
        val mended = MathSheetDoc.decode("""{"lines":[{"number":4,"text":"1"},{"number":4,"text":"2"}],"next":2}""")
        assertEquals(listOf("1"), mended.lines.map { it.text })
        assertEquals(5, mended.next)
    }
}
