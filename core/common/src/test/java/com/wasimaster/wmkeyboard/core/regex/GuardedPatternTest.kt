package com.wasimaster.wmkeyboard.core.regex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import java.util.regex.Pattern

/**
 * The step limit, and that a pattern still means what it does to
 * `java.util.regex`. Nothing here depends on how the JVM's matcher reads its
 * input, which is how the limit before this one passed its tests and did
 * nothing on a phone.
 */
class GuardedPatternTest {

    /** What [pattern] catches in [input], whole match first, or null. */
    private fun ours(pattern: String, input: String): List<String?>? =
        GuardedRegex.compile(pattern).match(input, StepBudget(BUDGET))?.let { match ->
            (0..match.groupCount).map(match::group)
        }

    /** The same, from `java.util.regex`. */
    private fun theirs(pattern: String, input: String): List<String?>? {
        val matcher = Pattern.compile(pattern, Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE).matcher(input)
        return if (matcher.matches()) (0..matcher.groupCount()).map { matcher.group(it) } else null
    }

    private fun stepsFor(pattern: String, input: String): Int {
        val steps = StepBudget(BUDGET)
        GuardedRegex.compile(pattern).match(input, steps)
        return BUDGET - steps.left
    }

    // ---- the limit ----

    @Test(timeout = 5_000)
    fun `the slow shapes stay within the pattern times the input`() {
        // The first three were still running after ten seconds in ICU, the
        // engine Android uses. The fourth took two.
        val slow = listOf(
            "^" + "a?".repeat(30) + "a{30}b$" to "a".repeat(30),
            "^(a|a)*b$" to "a".repeat(28),
            "^(a|aa)*b$" to "a".repeat(100),
            "^" + "\\w*".repeat(5) + "!$" to "a".repeat(100),
            "a*".repeat(99) + "b" to "a".repeat(100),
            "(a||)*".repeat(33) + "b" to "a".repeat(100),
            "(" + "|".repeat(190) + "a)*b" to "a".repeat(100),
        )
        for ((pattern, input) in slow) {
            assertNull(pattern, ours(pattern, input))
            assertTrue(pattern, stepsFor(pattern, input) < 60_000)
        }
        assertEquals(listOf("a".repeat(99) + "b", "a"), ours("^(a|a)*b$", "a".repeat(99) + "b"))
    }

    @Test(timeout = 5_000)
    fun `a match stops when its steps run out`() {
        val pattern = GuardedRegex.compile(".*(?!.*x)".repeat(10) + "z")
        val steps = StepBudget(10_000)
        assertThrows(GuardedRegex.Runaway::class.java) { pattern.match("a".repeat(100), steps) }
        assertTrue(steps.left < 0)
        assertNull(GuardedRegex.matchesWithin(pattern, "a".repeat(100), 10_000))
        assertEquals(true, GuardedRegex.matchesWithin(pattern, "z", 10_000))
    }

    @Test
    fun `asking java's engine about a piece uses up steps`() {
        // A sharp s can be two letters long, so only that engine can compare it.
        assertTrue(stepsFor("straße", "straße") >= Leaf.NATIVE_STEPS)
        assertTrue(stepsFor("strasse", "strasse") < Leaf.NATIVE_STEPS)
    }

    @Test
    fun `matches can share one budget`() {
        val pattern = GuardedRegex.compile("a+b")
        val steps = StepBudget(60)
        pattern.match("a".repeat(10), steps)
        val afterOne = steps.left
        assertTrue(afterOne in 1..59)
        assertThrows(GuardedRegex.Runaway::class.java) { repeat(10) { pattern.match("a".repeat(10), steps) } }
    }

    @Test
    fun `input past the limit never matches`() {
        assertNotNull(ours("a+", "a".repeat(GuardedPattern.MAX_INPUT)))
        assertNull(ours("a+", "a".repeat(GuardedPattern.MAX_INPUT + 1)))
        // So a count past it can be cut short without changing anything.
        assertNull(ours("a{999}", "a".repeat(GuardedPattern.MAX_INPUT)))
        assertNotNull(ours("a{1,999999}", "a".repeat(GuardedPattern.MAX_INPUT)))
    }

    // ---- what is refused ----

    private fun fault(pattern: String) = GuardedRegex.check(pattern, 200)?.fault

    @Test
    fun `check says what is wrong`() {
        assertEquals(GuardedRegex.Fault.EMPTY, fault("  "))
        assertEquals(GuardedRegex.Fault.TOO_LONG, fault("a".repeat(201)))
        assertEquals(GuardedRegex.Fault.SYNTAX, fault("(a"))
        assertEquals(GuardedRegex.Fault.BACKREFERENCE, fault("(a)\\1"))
        assertEquals(GuardedRegex.Fault.BACKREFERENCE, fault("(?<x>a)\\k<x>"))
        assertEquals(GuardedRegex.Fault.TOO_COMPLEX, fault("x{0,250}".repeat(25)))
        // A fixed count of one piece is one instruction, whatever the count.
        assertNull(fault("x{250}".repeat(33)))
        assertNull(GuardedRegex.compileOrNull("(a+)+", 200))
        assertThrows(GuardedRegex.Refused::class.java) { GuardedRegex.compile("(a)\\1") }
    }

    @Test
    fun `only a quantifier inside a repeated group counts as nested`() {
        for (pattern in listOf("(a+)+", "(a+)*", "(a+){2,}", "((a+)?)+", "(?:(?:a+)?b?)*", "(a?)+", "(?:a+)+")) {
            assertEquals(pattern, GuardedRegex.Fault.NESTED_QUANTIFIER, fault(pattern))
        }
        // The `?` that opens a group, and characters that only look like one.
        val fine = listOf("(?:abc)+", "(?<x>abc)+", "(a+)?", "(abc)+", "(a\\+)+", "([+*])+", "[(a+)]+", "(\\Qa+\\E)+")
        for (pattern in fine) assertNull(pattern, fault(pattern))
    }

    // ---- what a pattern means ----

    @Test
    fun `patterns people write match as they do in java`() {
        val cases = listOf(
            "^ate (\\d+(?:\\.\\d+)?) g of peanuts$" to
                listOf("ate 125 g of peanuts", "Ate 125.5 g of peanuts", "ate 125. g of peanuts", "ate g of peanuts"),
            "^hello (.+)$" to listOf("hello John", "HELLO John Smith", "hello ", "well hello John"),
            "^hello (?<name>.+)$" to listOf("hello John"),
            "\\s+([.,?!:;])" to listOf(" ,", "  !", ","),
            "^/gh (\\S+)$" to listOf("/gh wasi-master", "/gh a b"),
            "^(.+) to (.+)$" to listOf("a to b to c", "to to to", "a to"),
            "^(.+?) to (.+)$" to listOf("a to b to c"),
            "(\\w+) (\\w+)?(!)?" to listOf("a ", "a b", "a !", "a b!"),
            "lo+l" to listOf("lol", "LOOOL", "lolly"),
            ".*ing" to listOf("ing", "Going", "goings"),
            "(ab|a)(bc)?c?" to listOf("abc", "ab", "a", "abbc"),
            "(a)|(b)|c" to listOf("a", "b", "c", "d"),
        )
        for ((pattern, inputs) in cases) {
            for (input in inputs) assertEquals("$pattern on $input", theirs(pattern, input), ours(pattern, input))
        }
    }

    @Test
    fun `every kind of piece is read`() {
        val cases = listOf(
            "a{2}b{1,2}c{0,}d{3}?" to listOf("aabddd", "aabbccddd", "aabcdd"),
            "a*+b|a++c|x?+y" to listOf("aab", "ac", "xy", "y", "a"),
            "(?>a|ab)c|(?>ab|a)d" to listOf("ac", "abc", "abd", "ad"),
            "a(?=b)\\w+|a(?!b).*" to listOf("ab", "ac", "a"),
            ".*(?<=x)y|.*(?<!x)z|(?<=^a?)b" to listOf("xy", "ay", "xz", "az", "b"),
            "[^\\]a]+|[]x]+|[a-c&&[^b]]+|[\\Q]-\\E]+" to listOf("bcd", "]x", "ac", "b", "]", "a]"),
            "\\Qa.b*\\E+|\\x41\\x{42}|\\u0043\\t|\\0104|\\cA" to listOf("a.b*", "a.b**", "AB", "C\t", "D", "\u0001"),
            "(?i:a)(?-i:b)(?-i)c(d(?i)e)f" to listOf("Abcdef", "abcdEf", "aBcdef", "abcdeF"),
            "(?x) a b # comment\n c\\ d [e] " to listOf("abc de", "abcde"),
            "a(?:b|)c|\\p{L}\\P{L}|\\.\\+" to listOf("abc", "ac", "x1", ".+"),
            "\\bword\\b|.*\\Bx" to listOf("word", "words", "yx", "x"),
            "\\A\\Ga\\z|b\\Z|c$" to listOf("a", "b", "c"),
            "\\d\\D\\s\\S\\w\\W\\h\\v" to listOf("1a a_! \n"),
            "\\R|\\X|a\\Rb" to listOf("\r\n", "\n", "é", "a\r\nb"),
            "(?s).|(?m)^a$" to listOf("\n", "a"),
        )
        for ((pattern, inputs) in cases) {
            for (input in inputs) assertEquals("$pattern on $input", theirs(pattern, input), ours(pattern, input))
        }
    }

    @Test
    fun `letters of any script match as they do in java`() {
        val cases = listOf(
            "^আমি (.+) খাই$" to listOf("আমি ভাত খাই", "আমি ভাত"),
            "привет (.+)" to listOf("ПРИВЕТ мир", "привет", "приват мир"),
            "é+À" to listOf("ÉéÀ", "éà", "eà"),
            "γεια σας|σ+" to listOf("ΓΕΙΑ ΣΑΣ", "γεια σας", "σς"),
            "kilo" to listOf("Kilo", "KILO"),
            "[k]+|😀+" to listOf("K", "😀😀", "😀"),
            "\\bআমি\\b.*" to listOf("আমি ভাত", "আমিও"),
            "日本(語|人)" to listOf("日本語", "日本"),
        )
        for ((pattern, inputs) in cases) {
            for (input in inputs) assertEquals("$pattern on $input", theirs(pattern, input), ours(pattern, input))
        }
    }

    @Test
    fun `an empty last turn of a loop still counts`() {
        // As in ICU and Java: the last turn takes up nothing, and is what the group holds.
        assertEquals(listOf("a", ""), ours("(a|)*", "a"))
        assertEquals(listOf("a", ""), ours("(|a)+", "a"))
        assertEquals(theirs("(a|)*", "aa"), ours("(a|)*", "aa"))
    }

    @Test
    fun `a negated lookahead leaves nothing caught`() {
        assertEquals(listOf("ab", null), ours("(?!(a)c)ab", "ab"))
        assertEquals(theirs("(?=(a))ab", "ab"), ours("(?=(a))ab", "ab"))
        assertEquals(theirs("(?:(a)|b)*", "ab"), ours("(?:(a)|b)*", "ab"))
    }

    // ---- searching ----

    private fun foundBy(pattern: String, text: String, ignoreCase: Boolean = false): List<List<Any?>> {
        val search = GuardedRegex.compileSearch(pattern, ignoreCase).search(text, StepBudget(BUDGET))
        return generateSequence { search.next() }
            .map { match -> listOf(match.start, match.end) + (1..match.groupCount).map(match::group) }
            .toList()
    }

    private fun foundByJava(pattern: String, text: String): List<List<Any?>> {
        val matcher = Pattern.compile(pattern, Pattern.MULTILINE).matcher(text)
        return generateSequence { matcher.takeIf { it.find() } }
            .map { listOf(it.start(), it.end()) + (1..it.groupCount()).map(it::group) }
            .toList()
    }

    @Test
    fun `a search finds what java's does`() {
        val text = "one two two\nTwo  3 33\n\n x1y22z aab\tabab"
        val patterns = listOf(
            "two", "\\w+", "\\d*", "(\\w+) \\1", "^.", ".$", "^$", "\\b", "\\s+", "(a|b)+", "(a*)*", "(?:a|b|ab)+?b",
            "(\\w)(\\d+)?", "\\Gone ", "\\G.", "(?<=\\d)\\w", "\\w(?!\\w)", "(?i)TWO", "(?s)o.+?T", "(ab)+$", "x|", "\\n+",
            "(?<d>\\d)\\k<d>", "(\\w)(\\w)\\2", "(a(b)?)+", ".{5,}", "[^\\n]{3}",
        )
        for (pattern in patterns) assertEquals(pattern, foundByJava(pattern, text), foundBy(pattern, text))
    }

    @Test
    fun `a backreference follows case, and fails for a group that took no part`() {
        assertEquals(listOf(listOf<Any?>(0, 7, "The")), foundBy("(\\w+) \\1", "The the", ignoreCase = true))
        assertEquals(emptyList<List<Any?>>(), foundBy("(\\w+) \\1", "The the".substring(0, 5), ignoreCase = true))
        assertEquals(listOf(listOf<Any?>(0, 3, "É")), foundBy("(é) \\1", "É é", ignoreCase = true))
        assertEquals(emptyList<List<Any?>>(), foundBy("(?:(a)|b)\\1", "bb"))
        // Two small letters for one capital, so java's engine has to say.
        assertEquals(1, foundBy("^(σ+)-\\1$", "σς-ΣΣ", ignoreCase = true).size)
        // After one group, `\12` is `\1` and a 2.
        assertEquals(listOf(listOf<Any?>(0, 3, "a")), foundBy("(a)\\12", "aa2"))
    }

    @Test(timeout = 10_000)
    fun `a long search keeps to the pattern times the text`() {
        val text = "a".repeat(100_000)
        for (pattern in listOf("(a|a)*b", "(a+)+b", "(a*)*b", "a*a*a*b")) {
            val steps = StepBudget(5_000_000)
            assertNull(pattern, GuardedRegex.compileSearch(pattern, ignoreCase = false).search(text, steps).next())
        }
        // Forgetting what one match tried must not cost as much as the text is long.
        val many = StepBudget(5_000_000)
        val search = GuardedRegex.compileSearch("(a|b)c", ignoreCase = false).search("ac ".repeat(30_000), many)
        assertEquals(30_000, generateSequence { search.next() }.count())
    }

    @Test
    fun `a time budget asks the clock and whether it is still wanted`() {
        var now = 0L
        val late = TimeBudget(deadline = 10, clock = { now })
        late.spend(TimeBudget.SLICE)
        now = 11
        assertThrows(GuardedRegex.Runaway::class.java) { late.spend(1) }
        val dropped = TimeBudget(deadline = Long.MAX_VALUE, clock = { 0 }, isActive = { false })
        assertThrows(GuardedRegex.Runaway::class.java) { dropped.spend(1) }
        // Larger than one slice at a time.
        TimeBudget(deadline = 10, clock = { 0 }).spend(TimeBudget.SLICE * 3)
    }

    @Test
    fun `random patterns match what java's engine matches`() {
        val random = Random(1550)
        var compared = 0
        repeat(4_000) {
            val pattern = randomPattern(random, 3)
            if (GuardedRegex.check(pattern, 200) != null) return@repeat
            repeat(4) {
                val input = buildString { repeat(random.nextInt(7)) { append("abc"[random.nextInt(3)]) } }
                assertEquals("$pattern on $input", theirs(pattern, input) != null, ours(pattern, input) != null)
                compared++
            }
        }
        assertTrue("compared $compared", compared > 5_000)
    }

    private fun randomPattern(random: Random, depth: Int): String = buildString {
        repeat(1 + random.nextInt(3)) {
            when {
                depth == 0 || random.nextInt(10) < 5 -> append(PIECES[random.nextInt(PIECES.size)])
                random.nextBoolean() ->
                    append('(').append(randomPattern(random, depth - 1)).append('|').append(randomPattern(random, depth - 1)).append(')')
                else -> append("(?:").append(randomPattern(random, depth - 1)).append(')')
            }
            if (random.nextInt(10) < 4) append(QUANTIFIERS[random.nextInt(QUANTIFIERS.size)])
        }
    }

    private companion object {
        const val BUDGET = 100_000
        val PIECES = listOf("a", "b", "ab", ".", "[ab]", "[^a]", "\\w", "c")
        val QUANTIFIERS = listOf("*", "+", "?", "*?", "+?", "??", "{2}", "{1,2}", "{0,2}?", "{1,}")
    }
}
