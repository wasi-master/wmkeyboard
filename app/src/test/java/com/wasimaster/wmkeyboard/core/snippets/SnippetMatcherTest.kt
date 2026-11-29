package com.wasimaster.wmkeyboard.core.snippets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SnippetMatcherTest {

    private fun index(vararg snippets: Snippet) = SnippetIndex.of(snippets.toList())

    private fun snip(
        pattern: String,
        text: String,
        words: Int = 0,
        id: Long = 1,
    ) = Snippet(id = id, label = "s$id", text = text, triggerPattern = pattern, triggerWords = words)

    // ---- literal head extraction ----

    @Test
    fun `head is the literal run a pattern always starts with`() {
        assertEquals("hello", SnippetMatcher.headOf("^hello (.+)$"))
        assertEquals("hello", SnippetMatcher.headOf("^hello$"))
        assertEquals("hi", SnippetMatcher.headOf("^hi (.+)$"))
    }

    @Test
    fun `head does not need an anchor`() {
        // matchPattern uses matches(), so the span is anchored either way.
        assertEquals("hello", SnippetMatcher.headOf("hello (.+)"))
    }

    @Test
    fun `head skips a leading inline flag group`() {
        assertEquals("hello", SnippetMatcher.headOf("(?i)^hello "))
        assertEquals("hello", SnippetMatcher.headOf("(?im)^hello "))
    }

    @Test
    fun `a quantified last character is not part of the head`() {
        assertEquals("hell", SnippetMatcher.headOf("^hello?"))
        assertEquals("hell", SnippetMatcher.headOf("^hello{2}"))
    }

    @Test
    fun `an escaped literal decodes into the head`() {
        assertEquals("$", SnippetMatcher.headOf("^\\$(\\d+)"))
    }

    @Test
    fun `patterns with no literal start have no head`() {
        assertNull(SnippetMatcher.headOf("^(?:hello|hi) "))
        assertNull(SnippetMatcher.headOf("^\\d+"))
        assertNull(SnippetMatcher.headOf("^(.+)$"))
        assertNull(SnippetMatcher.headOf(".*foo"))
    }

    @Test
    fun `a case-sensitive pattern is not gated`() {
        // The head index is lowercased, so it cannot answer for this one.
        assertNull(SnippetMatcher.headOf("(?-i)^Hello "))
    }

    // ---- matching ----

    @Test
    fun `a pattern expands the words behind the cursor`() {
        val hit = index(snip("^hello (.+)$", "Hello, \$1! Nice to meet you."))
            .matchPattern("hello John", atFieldStart = true)
        assertNotNull(hit)
        assertEquals("Hello, John! Nice to meet you.", hit!!.text)
        assertEquals(10, hit.consumedChars)
        assertEquals("hello John", hit.consumedText)
    }

    @Test
    fun `matching ignores case`() {
        val hit = index(snip("^hello (.+)$", "Hi \$1"))
            .matchPattern("HELLO john", atFieldStart = true)
        assertEquals("Hi john", hit?.text)
    }

    @Test
    fun `the span is measured against itself not the whole window`() {
        val hit = index(snip("^hello (.+)$", "Hi \$1"))
            .matchPattern("say hello John", atFieldStart = true)
        assertEquals(10, hit?.consumedChars)
        assertEquals("hello John", hit?.consumedText)
    }

    @Test
    fun `a pattern cannot reach further back than its word budget`() {
        val two = index(snip("^hello (.+)$", "Hi \$1", words = 2))
        assertNull(two.matchPattern("hello John Smith", atFieldStart = true))
        val three = index(snip("^hello (.+)$", "Hi \$1", words = 3))
        assertEquals("Hi John Smith", three.matchPattern("hello John Smith", atFieldStart = true)?.text)
    }

    @Test
    fun `an unset word budget falls back to the default`() {
        val hit = index(snip("^hello (.+)$", "Hi \$1", words = 0))
            .matchPattern("hello John Smith", atFieldStart = true)
        // DEFAULT_WORDS is 3, which is exactly this span.
        assertEquals("Hi John Smith", hit?.text)
    }

    @Test
    fun `the shortest span wins`() {
        val hit = index(
            snip("^(.+)$", "ALL:\$1", id = 1),
            snip("^hi (.+)$", "HI:\$1", id = 2),
        ).matchPattern("hi there", atFieldStart = true)
        // Nearest-first: "there" alone is tried before "hi there", and the
        // catch-all matches it. The destructive operation errs toward less.
        assertEquals("ALL:there", hit?.text)
        assertEquals(5, hit?.consumedChars)
    }

    @Test
    fun `a span may start at the spaces in front of a word`() {
        // The regression behind this: a "space before punctuation" fixer can
        // only ever match a span that begins with the space it removes, and
        // word-only starts never handed it one.
        val hit = index(snip("\\s+([.,?!:;])", "\$1")).matchPattern("hi .", atFieldStart = true)
        assertNotNull(hit)
        assertEquals(".", hit?.text)
        assertEquals(2, hit?.consumedChars)
        assertEquals(" .", hit?.consumedText)
    }

    @Test
    fun `a word is tried before the spaces in front of it`() {
        val hit = index(snip("(.*)\\.", "[\$1]")).matchPattern("hi .", atFieldStart = true)
        assertEquals("[]", hit?.text)
        assertEquals(1, hit?.consumedChars)
    }

    @Test
    fun `the spaces in front of a word share its word budget`() {
        val one = index(snip("\\s+b x", "!", words = 1))
        assertNull(one.matchPattern("a b x", atFieldStart = true))
        val two = index(snip("\\s+b x", "!", words = 2))
        assertEquals(4, two.matchPattern("a b x", atFieldStart = true)?.consumedChars)
    }

    @Test
    fun `spaces at the start of a cut window never anchor a match`() {
        val idx = index(snip("\\s+x", "!"))
        assertNull(idx.matchPattern(" x", atFieldStart = false))
        assertEquals("!", idx.matchPattern(" x", atFieldStart = true)?.text)
    }

    @Test
    fun `a pattern never reaches across a line`() {
        assertNull(
            index(snip("^hello (.+)$", "Hi \$1"))
                .matchPattern("hello\nJohn", atFieldStart = true),
        )
    }

    @Test
    fun `a truncated window never anchors a match at its first character`() {
        val single = index(snip("^hello (.+)$", "Hi \$1"))
        // The window may have cut "hello" out of "othello"; matching the tail
        // would delete text whose start the user cannot see.
        assertNull(single.matchPattern("hello John", atFieldStart = false))
        assertNotNull(single.matchPattern(" hello John", atFieldStart = false))
    }

    @Test
    fun `a window cut at the cap is not a field start whatever the caller says`() {
        // The cut can land mid-word, so the first character of what is left
        // begins nothing, even when the caller believed it read from the start.
        val single = index(snip("^hello (.+)$", "Hi \$1"))
        // The cut falls inside one long word, so nothing is left to anchor on.
        assertNull(
            single.matchPattern(
                "z".repeat(SnippetMatcher.MAX_WINDOW) + "hello John",
                atFieldStart = true,
            ),
        )
        // The same cut, with a space in front of the match: the span starts at
        // a real word boundary rather than at the window's edge, so it stands.
        assertNotNull(
            single.matchPattern(
                "z ".repeat(SnippetMatcher.MAX_WINDOW / 2) + "hello John",
                atFieldStart = true,
            ),
        )
    }

    @Test
    fun `a line break is a real start even mid-field`() {
        assertNotNull(
            index(snip("^hello (.+)$", "Hi \$1"))
                .matchPattern("chatter\nhello John", atFieldStart = false),
        )
    }

    @Test
    fun `a plain trigger keeps a snippet off the pattern side`() {
        val both = Snippet(
            id = 1,
            label = "s",
            text = "x",
            trigger = "omw",
            triggerPattern = "^hello (.+)$",
        )
        val index = index(both)
        assertEquals(1L, index.matchTrigger("OMW")?.id)
        assertNull(index.matchPattern("hello John", atFieldStart = true))
    }

    @Test
    fun `no match answers null`() {
        assertNull(
            index(snip("^hello (.+)$", "Hi \$1"))
                .matchPattern("goodbye John", atFieldStart = true),
        )
    }

    // ---- capture-group substitution ----

    @Test
    fun `a captured group is not expanded as a template variable`() {
        // The security assertion. Under a naive "substitute, then expand"
        // order, text the user typed into the field would paste the clipboard
        // into an outgoing message.
        val hit = index(snip("^note (.+)$", "Note: \$1"))
            .matchPattern(
                "note remember {clip}",
                atFieldStart = true,
                context = SnippetStore.Companion.Context(clipboard = "SECRET"),
            )
        assertEquals("Note: remember {clip}", hit?.text)
        assertTrue(hit!!.text.contains("{clip}"))
        assertTrue(!hit.text.contains("SECRET"))
    }

    @Test
    fun `template variables outside a group still expand`() {
        val hit = index(snip("^note (.+)$", "Note: \$1 [{clip}]"))
            .matchPattern(
                "note buy milk",
                atFieldStart = true,
                context = SnippetStore.Companion.Context(clipboard = "PASTED"),
            )
        assertEquals("Note: buy milk [PASTED]", hit?.text)
    }

    @Test
    fun `a captured group is not substituted again`() {
        val hit = index(snip("^calc (.+) (.+)$", "\$1 then \$2"))
            .matchPattern("calc \$2 tail", atFieldStart = true)
        assertEquals("\$2 then tail", hit?.text)
    }

    @Test
    fun `a captured group cannot move the cursor`() {
        val hit = index(snip("^mark (.+)$", "[\$1]{cursor}!"))
            .matchPattern("mark a${SnippetStore.CURSOR_MARKER}b", atFieldStart = true)
        assertEquals("[ab]!", hit?.text)
        // The template's own marker sits after the closing bracket.
        assertEquals(4, hit?.cursorOffset)
    }

    @Test
    fun `dollar escapes and out of range references`() {
        assertEquals("\$", expand("^x$", "\$\$", "x"))
        assertEquals("\$5", expand("^up (.+)$", "\$\$\$1", "up 5"))
        assertEquals("\$x", expand("^x$", "\$x", "x"))
        assertEquals("up 5", expand("^up (.+)$", "\$0", "up 5"))
        // Two groups exist, so $7 stands for nothing at all.
        assertEquals("|", expand("^a (.+) (.+)$", "\$7|\$7", "a b c"))
    }

    @Test
    fun `group transforms`() {
        assertEquals("JOHN", expand("^up (.+)$", "\${1:upper}", "up john"))
        assertEquals("john", expand("^up (.+)$", "\${1:lower}", "up JOHN"))
        assertEquals("John Smith", expand("^up (.+)$", "\${1:title}", "up jOHN sMITH"))
        assertEquals("john", expand("^up (.+)$", "\${1:trim}", "up   john  "))
        // An unknown transform leaves the group alone rather than failing.
        assertEquals("john", expand("^up (.+)$", "\${1:sideways}", "up john"))
    }

    private fun expand(pattern: String, text: String, window: String): String? =
        index(snip(pattern, text)).matchPattern(window, atFieldStart = true)?.text

    // ---- sums (#1550) ----

    @Test
    fun `a sum works a capture out and rounds to the places asked for`() {
        val pattern = "^ate (\\d+(?:\\.\\d+)?) g of peanuts$"
        val text = "{= 0.2365 * \$1 : 2} g Protein"
        val peanuts = snip(pattern, text, words = 5)
        fun ate(window: String) = index(peanuts).matchPattern(window, atFieldStart = true)?.text
        assertEquals("23.65 g Protein", ate("ate 100 g of peanuts"))
        assertEquals("29.56 g Protein", ate("ate 125 g of peanuts"))
        assertEquals("35.48 g Protein", ate("ate 150 g of peanuts"))
        // Places are kept, not trimmed.
        assertEquals("47.30 g Protein", ate("ate 200 g of peanuts"))
        assertEquals("2.96 g Protein", ate("ate 12.5 g of peanuts"))
    }

    @Test
    fun `a sum without places uses the calculator's short form`() {
        assertEquals("7.5", expand("^half (\\d+)$", "{= \$1 / 2}", "half 15"))
        assertEquals("16", expand("^sum (\\d+) (\\d+)$", "{=(\$1 + \$2) * 2}", "sum 3 5"))
        assertEquals("0", expand("^neg (\\d+)$", "{= -\$1 / 1000 : 0}", "neg 1"))
    }

    @Test
    fun `a capture that is not a number leaves the sum as written`() {
        assertEquals(
            "{= 2 * abc}",
            expand("^dbl (\\S+)$", "{= 2 * \$1}", "dbl abc"),
        )
        // A comma is read as a decimal mark.
        assertEquals("25", expand("^dbl (\\S+)$", "{= 2 * \$1}", "dbl 12,5"))
    }

    @Test
    fun `a sum that cannot be worked out stays as written`() {
        assertEquals("{= 1 / 0}", SnippetStore.expand("{= 1 / 0}"))
        assertEquals("{= 2 * : x}", SnippetStore.expand("{= 2 * : x}"))
    }

    @Test
    fun `a sum needs no capture`() {
        assertEquals("Total: 12.00", SnippetStore.expand("Total: {= 3 * 4 : 2}"))
    }

    @Test
    fun `a dictated phrase matches a pattern whole, past the word cap and its full stop`() {
        val peanuts = snip("^ate (\\d+(?:\\.\\d+)?) g of peanuts$", "{= 0.2365 * \$1 : 2} g Protein")
        val index = index(peanuts)
        // Three words by default: a typed window could not reach this far back.
        assertNull(index.matchPattern("ate 125 g of peanuts", atFieldStart = true))
        val hit = index.matchUtterance("Ate 125 g of peanuts.")!!
        assertEquals("29.56 g Protein", hit.text)
        assertEquals("Ate 125 g of peanuts.".length, hit.consumedChars)
        assertEquals("Ate 125 g of peanuts.", hit.consumedText)
        assertNull(index.matchUtterance("I ate 125 g of peanuts"))
    }

    @Test
    fun `a panel tap leaves a blank where a sum needed a capture`() {
        val blank = SnippetMatcher.blankTemplate("{= 0.2365 * \$1 : 2} g")
        assertEquals(" g", blank.text)
        assertEquals(0, blank.blankCaret)
    }

    // ---- panel insertion ----

    @Test
    fun `a panel tap blanks every reference and marks the first`() {
        val blank = SnippetMatcher.blankTemplate("Hello, \$1! I am \$2.")
        assertEquals("Hello, ! I am .", blank.text)
        assertEquals(7, blank.blankCaret)
    }

    @Test
    fun `a cursor marker outranks the first blank on a panel tap`() {
        val blank = SnippetMatcher.blankTemplate("[\$1]{cursor}")
        assertEquals("[]", blank.text)
        assertEquals(2, blank.blankCaret)
    }

    // ---- refusing and stopping runaway patterns ----

    @Test
    fun `validate refuses what no snippet needs and what nothing can bound`() {
        assertEquals(SnippetMatcher.Fault.EMPTY, SnippetMatcher.validate("  ")?.fault)
        assertEquals(
            SnippetMatcher.Fault.TOO_LONG,
            SnippetMatcher.validate("a".repeat(SnippetMatcher.MAX_PATTERN_LENGTH + 1))?.fault,
        )
        assertEquals(SnippetMatcher.Fault.SYNTAX, SnippetMatcher.validate("^hello (.+$")?.fault)
        assertEquals(SnippetMatcher.Fault.BACKREFERENCE, SnippetMatcher.validate("^(.+) \\1$")?.fault)
        assertEquals(
            SnippetMatcher.Fault.NESTED_QUANTIFIER,
            SnippetMatcher.validate("^(a+)+$")?.fault,
        )
        assertNull(SnippetMatcher.validate("^hello (.+)$"))
        // A quantified group whose body quantifies nothing is ordinary, and the
        // `?` that opens a non-capturing one is not a quantifier.
        assertNull(SnippetMatcher.validate("^(abc)+$"))
        assertNull(SnippetMatcher.validate("^(?:abc)+$"))
        assertEquals(SnippetMatcher.Fault.TOO_COMPLEX, SnippetMatcher.validate("x{0,250}".repeat(25))?.fault)
    }

    @Test
    fun `an optional group may hold a repeat, and a repeated one still may not`() {
        // The decimals of a number, as the sums in the docs write them (#1550).
        assertNull(SnippetMatcher.validate("^ate (\\d+(?:\\.\\d+)?) g of peanuts$"))
        assertNull(SnippetMatcher.validate("^tip (\\d+(?:\\.\\d+)?)$"))
        assertNull(SnippetMatcher.validate("^(a+)?$"))
        val refused = listOf("(a+)+", "(a+)*", "(a+){2,}", "((a+)?)+", "(?:(?:a+)?b?)*", "(a?)+", "(?:a+)+")
        for (pattern in refused) {
            assertEquals(pattern, SnippetMatcher.Fault.NESTED_QUANTIFIER, SnippetMatcher.validate("^$pattern$")?.fault)
        }
    }

    @Test
    fun `a pattern that will not compile is left out of the index`() {
        assertNull(
            index(snip("^hello (.+$", "Hi \$1"))
                .matchPattern("hello John", atFieldStart = true),
        )
    }

    @Test(timeout = 5_000)
    fun `a pattern with a huge number of ways through it still runs`() {
        // Each of these took more than ten seconds in ICU, Android's engine.
        val slow = listOf(
            "^" + "a?".repeat(30) + "a{30}b$" to "a".repeat(30),
            "^(a|a)*b$" to "a".repeat(SnippetMatcher.MAX_WINDOW),
            "^" + "\\w*".repeat(6) + "!$" to "a".repeat(SnippetMatcher.MAX_WINDOW),
        )
        for ((source, window) in slow) {
            assertNull(source, SnippetMatcher.validate(source))
            val index = index(Snippet(id = 7, label = "s", text = "x", triggerPattern = source))
            assertNull(source, index.matchPattern(window, atFieldStart = true))
            assertTrue(source, index.stopped().isEmpty())
        }
        // And it finds the match that the slow search is for.
        assertEquals("x", index(snip("^(a|a)*b$", "x")).matchPattern("a".repeat(99) + "b", atFieldStart = true)?.text)
    }

    /** Starts every lookahead afresh at every place: one of the few things that still costs a lot. */
    private val runaway = "^" + ".*(?!.*x)".repeat(10) + "z$"

    @Test(timeout = 5_000)
    fun `a pattern that takes too many steps is stopped for good`() {
        assertNull(SnippetMatcher.validate(runaway))
        val index = index(Snippet(id = 7, label = "s", text = "x", triggerPattern = runaway))
        val window = "a".repeat(SnippetMatcher.MAX_WINDOW)
        assertNull(index.matchPattern(window, atFieldStart = true))
        assertEquals(setOf(7L), index.stopped())
        // Stopped means stopped: the second call does not run it again.
        assertNull(index.matchPattern(window, atFieldStart = true))
    }

    @Test(timeout = 5_000)
    fun `one search only does so much for all the patterns together`() {
        val many = (1..10L).map { Snippet(id = it, label = "s$it", text = "x", triggerPattern = runaway) }
        val index = SnippetIndex.of(many)
        assertNull(index.matchPattern("a".repeat(SnippetMatcher.MAX_WINDOW), atFieldStart = true))
        // Two whole budgets fit in a search, so it ended before the other eight ran.
        assertEquals(setOf(1L, 2L), index.stopped())
    }

    @Test
    fun `the sum in the docs still matches`() {
        // #1550, the pattern as the snippets page writes it.
        val ate = index(snip("^ate (\\d+(?:\\.\\d+)?) g of peanuts$", "[\$1]", words = 5))
        assertEquals("[125.5]", ate.matchPattern("ate 125.5 g of peanuts", atFieldStart = true)?.text)
        assertEquals("[125]", ate.matchPattern("Ate 125 g of peanuts", atFieldStart = true)?.text)
        assertNull(ate.matchPattern("ate 125. g of peanuts", atFieldStart = true))
    }

    @Test
    fun `the window is cut to its cap`() {
        // A pattern that needs 200 characters never matches, because it never
        // sees more than MAX_WINDOW of them.
        assertNull(
            index(snip("^x{200}$", "seen"))
                .matchPattern("x".repeat(400), atFieldStart = true),
        )
        assertEquals(
            "seen",
            index(snip("^x{80}$", "seen"))
                .matchPattern("x".repeat(80), atFieldStart = true)?.text,
        )
    }

    @Test(timeout = 5_000)
    fun `many ungated patterns stay within the attempt budget`() {
        val many = (1..100L).map {
            Snippet(id = it, label = "s$it", text = "x", triggerPattern = "^(zzz$it)$")
        }
        assertNull(SnippetIndex.of(many).matchPattern("hello there", atFieldStart = true))
    }

    @Test
    fun `an index with no patterns answers without looking`() {
        val plain = index(Snippet(id = 1, label = "s", text = "On my way!", trigger = "omw"))
        assertTrue(!plain.hasPatterns)
        assertNull(plain.matchPattern("hello John", atFieldStart = true))
    }

    // ---- asking versus expanding ----

    @Test
    fun `neither kind of pattern answers for the other`() {
        // The two are asked for at different moments — one at the commit that
        // rewrites text, one on every keystroke to fill a chip — so a leak
        // either way is a pattern firing when nobody asked it to.
        val asks = index(snip("^hello (.+)$", "Hello, \$1!").copy(confirm = true))
        assertNull(asks.matchPattern("hello John", atFieldStart = true))
        assertEquals(
            "Hello, John!",
            asks.matchPattern("hello John", atFieldStart = true, confirm = true)?.text,
        )

        val expands = index(snip("^hello (.+)$", "Hello, \$1!"))
        assertNull(expands.matchPattern("hello John", atFieldStart = true, confirm = true))
        assertNotNull(expands.matchPattern("hello John", atFieldStart = true))
    }

    @Test
    fun `an asking pattern does not stop one that expands from firing`() {
        // Both halves of a mixed list have to stay reachable: the search skips
        // the wrong kind rather than stopping at it.
        val mixed = index(
            snip("^hello (.+)$", "asked", id = 1).copy(confirm = true),
            snip("^hi (.+)$", "expanded", id = 2),
        )
        assertEquals("expanded", mixed.matchPattern("hi John", atFieldStart = true)?.text)
        assertEquals(
            "asked",
            mixed.matchPattern("hello John", atFieldStart = true, confirm = true)?.text,
        )
        assertTrue(mixed.hasConfirmPatterns && mixed.hasAutoPatterns)
    }

    @Test
    fun `a half-typed word still matches, so the chip arrives before the space`() {
        // The whole point of the offer: it is derived from the text as it
        // stands, not from a word that has been finished.
        val asks = index(snip("^hello (.+)$", "Hello, \$1!").copy(confirm = true))
        assertEquals(
            "Hello, Jo!",
            asks.matchPattern("hello Jo", atFieldStart = true, confirm = true)?.text,
        )
    }

    // ---- name groups (#1291) ----

    @Test
    fun `name groups are numbered as the pattern counts them`() {
        assertTrue(SnippetMatcher.nameGroupsOf("^hello (.+)$").isEmpty())
        assertEquals(listOf(1), SnippetMatcher.nameGroupsOf("^hello (?<name>.+)$").toList())
        assertEquals(listOf(2), SnippetMatcher.nameGroupsOf("^(hi|hey) (?<name2>.+)$").toList())
        // Lookbehinds, non-capturing groups and escaped brackets open no group.
        assertEquals(
            listOf(2),
            SnippetMatcher.nameGroupsOf("^(?:meet) (?<=t )(\\d+) \\((?<name>[a-z(]+)$").toList(),
        )
        // Another named group is a group like any other.
        assertEquals(listOf(2), SnippetMatcher.nameGroupsOf("^(?<when>\\d+) (?<name>.+)$").toList())
    }

    @Test
    fun `a name group only takes what reads as a name`() {
        val names = setOf("john", "priya")
        val isName: (String) -> Boolean = { it.first().isUpperCase() || it.lowercase() in names }
        val greet = index(snip("^hello (?<name>.+)$", "Hello, \$1! Nice to meet you."))
        assertNull(greet.matchPattern("hello am", atFieldStart = true, isName = isName))
        assertEquals(
            "Hello, john! Nice to meet you.",
            greet.matchPattern("hello john", atFieldStart = true, isName = isName)?.text,
        )
        assertEquals(
            "Hello, Am! Nice to meet you.",
            greet.matchPattern("hello Am", atFieldStart = true, isName = isName)?.text,
        )
        // Every word of a longer capture has to be one.
        assertNull(greet.matchPattern("hello john there", atFieldStart = true, isName = isName))
        assertNotNull(greet.matchPattern("hello Priya Rao", atFieldStart = true, isName = isName))
    }

    @Test
    fun `with nothing to ask, a name group takes any word`() {
        val greet = index(snip("^hello (?<name>.+)$", "Hi \$1"))
        assertEquals("Hi am", greet.matchPattern("hello am", atFieldStart = true)?.text)
    }

    @Test
    fun `an ordinary group is never asked`() {
        val greet = index(snip("^hello (.+)$", "Hi \$1"))
        assertEquals("Hi am", greet.matchPattern("hello am", atFieldStart = true, isName = { false })?.text)
    }
}
