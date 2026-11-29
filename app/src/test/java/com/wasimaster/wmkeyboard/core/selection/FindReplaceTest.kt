package com.wasimaster.wmkeyboard.core.selection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.regex.Pattern

class FindReplaceTest {

    private val text = "The cat sat on the concatenated mat. THE CAT."

    private fun ranges(result: FindResult): List<IntRange> = (result as FindResult.Matches).ranges

    @Test
    fun `plain find ignores case unless asked`() {
        assertEquals(3, ranges(FindReplace.find(text, "the", FindOptions())).size)
        assertEquals(1, ranges(FindReplace.find(text, "The", FindOptions(matchCase = true))).size)
        assertEquals(0, ranges(FindReplace.find(text, "", FindOptions())).size)
    }

    @Test
    fun `whole word is bounded by letters in any script`() {
        assertEquals(2, ranges(FindReplace.find(text, "cat", FindOptions(wholeWord = true))).size)
        assertEquals(3, ranges(FindReplace.find(text, "cat", FindOptions())).size)
        assertEquals(1, ranges(FindReplace.find("আমি আমিও", "আমি", FindOptions(wholeWord = true))).size)
    }

    @Test
    fun `regex mode, bad patterns and the time budget`() {
        assertEquals(listOf(0..2), ranges(FindReplace.find("123 abc", """\d+""", FindOptions(regex = true))))
        assertTrue(FindReplace.find(text, "(", FindOptions(regex = true)) is FindResult.BadPattern)
        // A clock that runs a millisecond each time it is read. The matcher
        // reads it itself, so this is the same limit a phone has.
        var ticks = 0L
        val clock = { ticks += 1_000_000; ticks }
        val slow = FindReplace.find("a ".repeat(40_000), "a+b", FindOptions(regex = true), budgetMs = 2, clock = clock)
        assertEquals(FindResult.TimedOut, slow)
        assertEquals(
            FindResult.TimedOut,
            FindReplace.find(text, "x{0,9000}", FindOptions(regex = true)),
        )
    }

    @Test(timeout = 10_000)
    fun `a pattern with a huge number of ways through it is searched for, not stopped`() {
        // With 28 letters, the first two held their thread for over ten seconds in ICU, Android's engine.
        val regex = FindOptions(regex = true)
        val line = "the quick brown fox jumps over it!"
        for ((query, long) in listOf("(a+)+b" to "a".repeat(5_000), """(\w|\w)*~""" to "a".repeat(400), """^(\w+\s?)*$""" to line)) {
            assertEquals(query, emptyList<IntRange>(), ranges(FindReplace.find(long, query, regex)))
        }
        assertEquals(listOf(0..300), ranges(FindReplace.find("a".repeat(300) + "b", "(a+)+b", regex)))
    }

    @Test(timeout = 10_000)
    fun `a runaway backreference is stopped when its time is up or it is not wanted`() {
        // Only the clock can bound a backreference.
        val regex = FindOptions(regex = true)
        val text = "a".repeat(40)
        val query = """(a+)+\1\1b"""
        assertEquals(FindResult.TimedOut, FindReplace.find(text, query, regex, budgetMs = 30))
        var asked = 0
        val dropped = FindReplace.find(text, query, regex, budgetMs = 60_000, isActive = { ++asked < 5 })
        assertEquals(FindResult.TimedOut, dropped)
        assertEquals(5, asked)
    }

    @Test
    fun `regex searches people write still work`() {
        val regex = FindOptions(regex = true)
        fun found(text: String, query: String, options: FindOptions = regex) =
            ranges(FindReplace.find(text, query, options)).map { text.substring(it) }
        assertEquals(listOf("the the"), found("so the the cat", """\b(\w+) \1\b"""))
        assertEquals(listOf("The the"), found("The the cat", """\b(\w+) \1\b"""))
        assertEquals(emptyList<String>(), found("The the cat", """\b(\w+) \1\b""", FindOptions(regex = true, matchCase = true)))
        assertEquals(listOf("say say"), found("say say", """(?<word>\w+) \k<word>"""))
        assertEquals(listOf("one two ", "three "), found("one two 3 three 4", """([a-z]+\s)+"""))
        assertEquals(listOf("a", "b"), found("a\nb", "^.$"))
        assertEquals(listOf("  ", " "), found("x  \ny \nz", """\h+$"""))
        assertEquals(listOf("x".repeat(400)), found("x".repeat(400) + "\nshort", "^.{300,}$"))
        assertEquals(listOf("price"), found("price: 5, price 6", """price(?=:)"""))
        assertEquals(listOf("5"), found("$5 and 6", """(?<=\$)\d"""))
        assertEquals(listOf("আমি"), found("আমি আমিও", """আমি""", FindOptions(regex = true, wholeWord = true)))
        assertEquals(listOf("ŁÓDŹ"), found("do ŁÓDŹ.", "łó(d)ź"))
        // Straight after the one before it, so not the last one.
        assertEquals(listOf("a", "a"), found("aaba", """\Ga"""))
        // Plain text is never read as a pattern.
        assertEquals(listOf("(a+)+"), found("x (a+)+ y", "(a+)+", FindOptions()))
    }

    @Test
    fun `the match count stops at the cap`() {
        val many = "a ".repeat(FindReplace.MAX_MATCHES + 10)
        val result = FindReplace.find(many, "a", FindOptions()) as FindResult.Matches
        assertEquals(FindReplace.MAX_MATCHES, result.ranges.size)
        assertTrue(result.truncated)
    }

    @Test
    fun `next wraps and previous walks back`() {
        assertEquals(4..6, FindReplace.next(text, "cat", FindOptions(wholeWord = true), from = 0))
        assertEquals(41..43, FindReplace.next(text, "cat", FindOptions(wholeWord = true), from = 5))
        assertEquals(4..6, FindReplace.next(text, "cat", FindOptions(wholeWord = true), from = 42))
        assertNull(FindReplace.next(text, "cat", FindOptions(wholeWord = true), from = 42, wrap = false))
        assertEquals(41..43, FindReplace.previous(text, "cat", FindOptions(wholeWord = true), from = 4))
        assertEquals(4..6, FindReplace.previous(text, "cat", FindOptions(wholeWord = true), from = 41))
        assertNull(FindReplace.next(text, "dog", FindOptions(), from = 0))
    }

    @Test
    fun `replace one and replace all, literal and with groups`() {
        val edit = FindReplace.replaceOne("a cat", 2..4, "\$dog", "cat", FindOptions())
        assertEquals(TextEdit(2, 5, "\$dog"), edit)
        val edits = FindReplace.replaceAll("x1 y22", listOf(1..1, 4..5), "<$1>", """(\d+)""", FindOptions(regex = true))
        assertEquals(listOf(TextEdit(4, 6, "<22>"), TextEdit(1, 2, "<1>")), edits)
        assertEquals("x<1> y<22>", FindReplace.apply("x1 y22", edits!!))
    }

    @Test
    fun `groups are filled in as java's own replace does`() {
        val cases = listOf(
            Triple("""(\w+)@(\w+)""", "mail me@home now", listOf("$2 at $1", "<$0>", "\\$1", "$1$1", "$10", "\\\\$2", "plain")),
            Triple("(?<first>[a-z]+) (?<last>[a-z]+)", "ann lee", listOf("\${last}, \${first}", "$2 $1")),
            Triple("(a)|(b)", "ab", listOf("[$1$2]")),
            Triple("(?=(c))(cat)(?<=(t))", "a cat", listOf("$1-$2-$3")),
            Triple("(😀+)(é*)", "x 😀😀é y", listOf("$2$1", "($0)")),
            Triple("""(\w)(\w)*""", "abc\ndef", listOf("$2$1")),
            Triple("""(.+)\n(.+)""", "a\nb", listOf("$2 $1")),
        )
        for ((query, text, replacements) in cases) {
            for (replacement in replacements) {
                val options = FindOptions(regex = true)
                val found = ranges(FindReplace.find(text, query, options))
                val edits = FindReplace.replaceAll(text, found, replacement, query, options)
                val java = Pattern
                    .compile(query, Pattern.MULTILINE or Pattern.CASE_INSENSITIVE)
                    .matcher(text).replaceAll(replacement)
                assertEquals("$query -> $replacement", java, FindReplace.apply(text, edits!!))
            }
        }
    }

    @Test
    fun `a replacement naming a group the pattern lacks is used as typed`() {
        val options = FindOptions(regex = true)
        assertEquals("$3", FindReplace.replaceOne("a cat", 2..4, "$3", "(c)at", options)?.text)
        assertEquals("\${nope}", FindReplace.replaceOne("a cat", 2..4, "\${nope}", "(c)at", options)?.text)
    }

    @Test(timeout = 10_000)
    fun `a replacement whose groups take too long changes nothing`() {
        var ticks = 0L
        val clock = { ticks += 1_000_000_000; ticks }
        val options = FindOptions(regex = true)
        val range = listOf(0..0)
        assertNull(FindReplace.replaceAll("a", range, "<$1>", "(a)", options, clock = clock))
        assertNull(FindReplace.replaceOne("a", 0..0, "<$1>", "(a)", options, clock = clock))
        // With no group to fill in there is nothing to work out.
        assertNotNull(FindReplace.replaceAll("a", range, "b", "(a)", options, clock = clock))
        assertNotNull(FindReplace.replaceAll("a", range, "$1", "a", FindOptions(), clock = clock))
    }

    @Test
    fun `preserve case follows the replaced word`() {
        assertEquals("DOG", FindReplace.matchCase("CAT", "dog"))
        assertEquals("Dog", FindReplace.matchCase("Cat", "dog"))
        assertEquals("dog", FindReplace.matchCase("cat", "Dog"))
        assertEquals("dOg", FindReplace.matchCase("iPhone", "dOg"))
        assertEquals("Dog", FindReplace.matchCase("A", "dog"))
    }

    @Test
    fun `replace all with preserve case keeps each match's case`() {
        val text = "cat Cat CAT"
        val options = FindOptions(preserveCase = true)
        val found = FindReplace.find(text, "cat", options) as FindResult.Matches
        val edits = FindReplace.replaceAll(text, found.ranges, "dog", "cat", options)
        assertEquals("dog Dog DOG", FindReplace.apply(text, edits!!))
    }

    @Test
    fun `a regex replacement reads backslash n and t`() {
        val options = FindOptions(regex = true)
        val edit = FindReplace.replaceOne("a, b", 1..2, """\n\t""", ", ", options)
        assertEquals("\n\t", edit?.text)
        // A plain replacement is never read for escapes.
        assertEquals("""\n""", FindReplace.replaceOne("a, b", 1..2, """\n""", ", ", FindOptions())?.text)
    }
}
