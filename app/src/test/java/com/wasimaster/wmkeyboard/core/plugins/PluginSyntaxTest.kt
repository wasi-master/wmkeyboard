package com.wasimaster.wmkeyboard.core.plugins

import com.wasimaster.wmkeyboard.core.regex.StepBudget
import com.wasimaster.wmkeyboard.core.regex.TimeBudget
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plugin grammars: rules before comments, strings, numbers and word lists; the limit on all of it. */
class PluginSyntaxTest {

    private fun compile(text: String) = PluginSyntax.compile(Json.parseToJsonElement(text) as JsonObject)

    private fun spans(code: String, grammar: PluginSyntax.Grammar) =
        PluginSyntax.tokens(code, grammar).map { code.substring(it.start, it.end) to it.kind }

    private val toml = compile(
        """{"rules": [{"match": "^\\[[^\\]\\n]*\\]", "kind": "heading", "flags": "m"},
                       {"match": "^[A-Za-z0-9_.-]+(?=\\s*=)", "kind": "attribute", "flags": "m"}],
            "lineComment": "#", "strings": ["\"\"\"", "\"", "'"], "constants": ["true", "false"]}""",
    )

    @Test
    fun `rules, comments, strings, numbers and constants`() {
        val code = "[server]\nport = 8080 # main\nname = \"a # b\"\non = true\n"
        assertEquals(
            listOf(
                "[server]" to PluginSyntax.Kind.HEADING,
                "port" to PluginSyntax.Kind.ATTRIBUTE,
                "8080" to PluginSyntax.Kind.NUMBER,
                "# main" to PluginSyntax.Kind.COMMENT,
                "name" to PluginSyntax.Kind.ATTRIBUTE,
                "\"a # b\"" to PluginSyntax.Kind.STRING,
                "on" to PluginSyntax.Kind.ATTRIBUTE,
                "true" to PluginSyntax.Kind.CONSTANT,
            ),
            spans(code, toml),
        )
    }

    @Test
    fun `triple quotes run across lines and a single quote stops at the line's end`() {
        val code = "a = \"\"\"x\ny\"\"\"\nb = 'open\nc = 1"
        val strings = spans(code, toml).filter { it.second == PluginSyntax.Kind.STRING }.map { it.first }
        assertEquals(listOf("\"\"\"x\ny\"\"\"", "'open"), strings)
    }

    @Test
    fun `keywords, block comments, calls and case`() {
        val g = compile("""{"keywords": ["SELECT", "FROM"], "blockComment": ["/*", "*/"], "calls": true, "caseInsensitive": true}""")
        val code = "select count(*) /* all */ From t"
        assertEquals(
            listOf("select" to PluginSyntax.Kind.KEYWORD, "count" to PluginSyntax.Kind.FUNCTION, "/* all */" to PluginSyntax.Kind.COMMENT, "From" to PluginSyntax.Kind.KEYWORD),
            spans(code, g),
        )
    }

    @Test
    fun `a broken grammar names its problem`() {
        assertNotNull(PluginSyntax.problem(Json.parseToJsonElement("""{"rules": [{"match": "(", "kind": "keyword"}]}""") as JsonObject))
        assertNotNull(PluginSyntax.problem(Json.parseToJsonElement("""{"rules": [{"match": "a"}]}""") as JsonObject))
        assertNull(PluginSyntax.problem(Json.parseToJsonElement("""{"keywords": ["a"]}""") as JsonObject))
    }

    /** [count] rules, each of them [match] with its own number for `#`. */
    private fun rules(count: Int, match: String) =
        compile((0 until count).joinToString(",", """{"rules": [""", """], "keywords": ["z"]}""") { """{"match": "${match.replace("#", "$it")}", "kind": "type"}""" })

    @Test
    fun `colouring stops when its steps run out and leaves the rest plain`() {
        val words = compile("""{"keywords": ["z"]}""")
        val tokens = PluginSyntax.tokens("z ".repeat(10_000), words, StepBudget(1_000))
        assertTrue("${tokens.size} coloured", tokens.size in 1 until 10_000)
    }

    @Test
    fun `colouring stops at its deadline`() {
        // Each look at the clock is a nanosecond after the last, so how fast this runs doesn't matter.
        var now = 0L
        val words = compile("""{"keywords": ["z"]}""")
        val tokens = PluginSyntax.tokens("z ".repeat(10_000), words, TimeBudget(deadline = 3, clock = { now++ }))
        assertTrue("${tokens.size} coloured", tokens.size in 1 until 10_000)
        assertEquals(5L, now)
    }

    @Test
    fun `colouring that nobody is waiting for stops`() {
        val words = compile("""{"keywords": ["z"]}""")
        assertEquals(emptyList<PluginSyntax.Token>(), PluginSyntax.tokens("z ".repeat(10_000), words) { false })
    }

    @Test
    fun `a slow expression is stopped inside its match`() {
        for (match in listOf("(a+)+\\\\1\\\\1b", "(?=(a|aa)+\\\\1b)a", "(?:(?=(?>a+b)|a)a)+b")) {
            val steps = StepBudget(50_000)
            val tokens = PluginSyntax.tokens("z " + "a".repeat(5_000) + " z", rules(1, match), steps)
            assertTrue("$match had ${steps.left} steps left", steps.left < 0)
            assertEquals(match, 1, tokens.size)
        }
    }

    @Test
    fun `the limit is on all the rules together`() {
        val text = "some words here ".repeat(20)
        val one = StepBudget(50_000)
        PluginSyntax.tokens(text, rules(1, "[a-z]+=#"), one)
        assertTrue("${one.left} left", one.left > 25_000)
        val all = StepBudget(50_000)
        PluginSyntax.tokens(text, rules(PluginSyntax.MAX_RULES, "[a-z]+=#"), all)
        assertTrue("${all.left} left", all.left < 0)
    }

    @Test
    fun `a rule is only tried where its match could begin`() {
        val steps = StepBudget(50_000)
        val tokens = PluginSyntax.tokens("some words here ".repeat(200), rules(PluginSyntax.MAX_RULES, "@x+#|[0-9]+y#"), steps)
        assertTrue("${steps.left} left", steps.left > 0)
        assertEquals(0, tokens.size)
    }

    @Test
    fun `a rule looks behind where it stands`() {
        // Android's engine has always seen what comes before, where Java's stops.
        val yaml = compile("""{"rules": [{"match": "(?<=:\\s)[|>]", "kind": "operator"}]}""")
        assertEquals(listOf("|" to PluginSyntax.Kind.OPERATOR), spans("| a: | b", yaml))
    }

    @Test
    fun `to the rest of a rule the text begins where it is tried`() {
        val grammar = compile("""{"rules": [{"match": "^b", "kind": "tag"}, {"match": "\\bc", "kind": "type"}]}""")
        assertEquals(listOf("b" to PluginSyntax.Kind.TAG, "c" to PluginSyntax.Kind.TYPE), spans("(bc", grammar))
    }

    @Test
    fun `a rule that matches nothing leaves it to the next`() {
        val grammar = compile("""{"rules": [{"match": "x*", "kind": "tag"}, {"match": "[xy]", "kind": "type"}]}""")
        assertEquals(listOf("xx" to PluginSyntax.Kind.TAG, "y" to PluginSyntax.Kind.TYPE), spans("xxy", grammar))
    }

    @Test
    fun `flags are the rule's own`() {
        val grammar = compile(
            """{"rules": [
                {"match": "a.b", "kind": "tag", "flags": "s"},
                {"match": "c.d", "kind": "type"},
                {"match": "e$", "kind": "link", "flags": "m"},
                {"match": "f$", "kind": "string"},
                {"match": "g", "kind": "number", "flags": "i"}
            ], "numbers": false}""",
        )
        assertEquals(
            listOf("a\nb", "e", "G").zip(listOf(PluginSyntax.Kind.TAG, PluginSyntax.Kind.LINK, PluginSyntax.Kind.NUMBER)),
            spans("a\nb c\nd e\n f\n G", grammar),
        )
    }

    @Test
    fun `a rule too big to run is left out and the rest colour`() {
        val text = """{"rules": [
            {"match": "(?:[a-z]{1,64}\\.){1,100}", "kind": "link"},
            {"match": "[a-z]+", "kind": "type"}
        ]}"""
        assertNull(PluginSyntax.problem(Json.parseToJsonElement(text) as JsonObject))
        assertEquals(listOf("ab" to PluginSyntax.Kind.TYPE), spans("ab.", compile(text)))
    }
}
