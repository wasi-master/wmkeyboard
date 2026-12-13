package com.wasimaster.wmkeyboard.core.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which copied texts are LaTeX formulas (#1841), and above all which are not. */
class LatexSniffTest {

    @Test
    fun `a bare formula is one`() {
        val formulas = listOf(
            """x = \frac{-b \pm \sqrt{b^2 - 4ac}}{2a}""",
            """\int_0^1 x^2 dx""",
            """\sum_{n=1}^{\infty} \frac{1}{n^2} = \frac{\pi^2}{6}""",
            """E = \gamma mc^2""",
            """a^2+b^2+c^2 \geq ab+bc+ca""",
            """\vec{F} = m\vec{a}""",
            """\lim_{x \to 0} \frac{\sin x}{x} = 1""",
            """speed = \frac{distance}{time}""",
            """f(x) = \begin{cases} 1 & \text{if it rains} \\ 0 & \text{otherwise} \end{cases}""",
        )
        for (f in formulas) assertEquals(f, LatexSniff.whole(f))
    }

    @Test
    fun `delimiters come off`() {
        assertEquals("""\frac{a}{b}""", LatexSniff.whole("""$$\frac{a}{b}$$"""))
        assertEquals("""\frac{a}{b}""", LatexSniff.whole("\\[\n\\frac{a}{b}\n\\]"))
        assertEquals("x^2", LatexSniff.whole("\\(x^2\\)"))
        assertEquals("x^2", LatexSniff.whole("\$x^2\$"))
    }

    @Test
    fun `everything else is not`() {
        val others = listOf(
            "Let \\alpha be the angle",
            "Use \\frac{a}{b} for a fraction",
            "C:\\beta\\pi_files",
            "src\\alpha\\beta_2",
            """^\d+\s*[a-z_]+$""",
            """\bfoo\b = \w+""",
            "line one\\nline two = 3",
            """\documentclass{article}""",
            """\begin{itemize} \item a \end{itemize}""",
            "x^2 + y^2 = z^2",
            "\$5 and \$10",
            "\$HOME\$",
            "\\(x^2\\) or \\(y^2\\)",
            """\alpha""",
            """\frac{a}{b""",
        )
        for (o in others) assertNull(o, LatexSniff.whole(o))
    }

    @Test
    fun `text with a formula in it is drawn as Markdown`() {
        assertTrue(CodeSniff.of("The area is \$\\pi r^2\$, as always.") == CodeSniff.Markdown)
        assertTrue(CodeSniff.of("So we get\n\\[\nx = \\frac{a}{b}\n\\]\nand that is it.") == CodeSniff.Markdown)
        assertFalse(LatexSniff.holdsFormula("costs \$5 or \$x\$ each"))
        // A plot's label is Python, not prose.
        val plot = "import matplotlib.pyplot as plt\nplt.plot(x, y)\nplt.title(r\"\$\\alpha\$\")\nplt.show()"
        assertTrue(CodeSniff.of(plot) != CodeSniff.Markdown)
    }

    @Test
    fun `the clipboard sees a formula before it sees code`() {
        val latex = """x = \frac{-b \pm \sqrt{b^2 - 4ac}}{2a}"""
        assertEquals(CodeSniff.Formula(latex), CodeSniff.of(latex))
    }
}
