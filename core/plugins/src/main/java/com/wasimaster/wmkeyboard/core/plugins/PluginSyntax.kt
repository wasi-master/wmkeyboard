package com.wasimaster.wmkeyboard.core.plugins

import com.wasimaster.wmkeyboard.core.regex.GuardedPattern
import com.wasimaster.wmkeyboard.core.regex.GuardedRegex
import com.wasimaster.wmkeyboard.core.regex.GuardedScan
import com.wasimaster.wmkeyboard.core.regex.StepBudget
import com.wasimaster.wmkeyboard.core.regex.TimeBudget
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import java.util.concurrent.ConcurrentHashMap
import java.util.regex.Pattern
import java.util.regex.PatternSyntaxException

/**
 * Syntax colouring from a plugin's grammar ([PluginSyntaxSpec]): a few lists
 * and regular expressions the keyboard runs itself, so colouring a file never
 * runs a plugin's Python.
 *
 * ```json
 * {"rules": [{"match": "^\\[[^\\]]+\\]", "kind": "heading", "flags": "m"}],
 *  "keywords": ["true", "false"], "types": [], "constants": [],
 *  "lineComment": ["#", ";"], "blockComment": ["<!--", "-->"],
 *  "strings": ["\"", "'", "\"\"\""], "escape": "\\", "numbers": true,
 *  "calls": false, "caseInsensitive": false}
 * ```
 *
 * At each position the [Grammar.rules] are tried first, in order, then the
 * block and line comments, the strings, a number and a word, which is a
 * keyword, type or constant when one of the lists holds it (or a function
 * name before `(` with `calls`). Nothing else is coloured.
 *
 * Every regex is compiled once per grammar, with Android's ICU engine on a
 * phone, and a plugin with one in its manifest that does not compile is
 * refused at install. They run on [GuardedScan], which counts its own steps:
 * nothing can stop ICU in the middle of a match. Colouring ends after
 * [budgetFor] the text and leaves the rest plain, however many rules there are
 * and whatever they say. That can be a second or more, so it belongs off the
 * main thread.
 */
object PluginSyntax {

    /** What a span is, which the host maps onto its palette. */
    enum class Kind {
        COMMENT, STRING, NUMBER, KEYWORD, TYPE, FUNCTION, OPERATOR, TAG, ATTRIBUTE, HEADING, LINK, EMPHASIS, CONSTANT, PUNCTUATION;

        companion object {
            fun of(name: String?): Kind? = entries.firstOrNull { it.name.equals(name?.trim(), ignoreCase = true) }
        }
    }

    data class Token(val start: Int, val end: Int, val kind: Kind)

    const val MAX_RULES = 200
    const val MAX_WORDS = 2000
    private const val MAX_PATTERN = 512
    private const val MAX_MARKER = 8
    private const val MILLIS_PER_CHUNK = 250L
    private const val CHUNK = 64 * 1024
    private const val NANOS_PER_MILLI = 1_000_000L
    private const val MAX_CACHED = 64

    class Rule(val pattern: GuardedPattern, val kind: Kind)

    /** A compiled grammar. */
    class Grammar(
        val rules: List<Rule>,
        val keywords: Set<String>,
        val types: Set<String>,
        val constants: Set<String>,
        val lineComments: List<String>,
        val blockComments: List<Pair<String, String>>,
        val strings: List<String>,
        val escape: Char?,
        val numbers: Boolean,
        val calls: Boolean,
        val caseInsensitive: Boolean,
    )

    private val cache = ConcurrentHashMap<String, Grammar>()

    /**
     * Why [grammar] would not compile, or null when it would. A rule that
     * compiles but is too big to run is no problem: see [compile].
     */
    fun problem(grammar: JsonObject): String? = try {
        read(grammar) { match, ignoreCase, multiline, dotAll ->
            var flags = 0
            if (ignoreCase) flags = flags or Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE
            if (multiline) flags = flags or Pattern.MULTILINE
            if (dotAll) flags = flags or Pattern.DOTALL
            Pattern.compile(match, flags)
            null
        }
        null
    } catch (bad: IllegalArgumentException) {
        bad.message ?: "bad grammar"
    }

    /** The compiled grammar of [ref], built once per plugin version. Null when it is broken. */
    fun grammar(ref: PluginSyntaxRef): Grammar? {
        cache[ref.key]?.let { return it }
        val json = ref.syntax.grammar as? JsonObject ?: return null
        val compiled = runCatching { compile(json) }.getOrNull() ?: return null
        if (cache.size >= MAX_CACHED) cache.clear()
        cache[ref.key] = compiled
        return compiled
    }

    /**
     * Compiles [json]. Throws [IllegalArgumentException] naming what is wrong:
     * an unknown kind, a regex that does not compile, a list past its cap.
     *
     * A rule too big for the matcher is left out and the rest still colour.
     * Android's own engine takes it, so a plugin that is already installed may
     * have one.
     */
    fun compile(json: JsonObject): Grammar = read(json) { match, ignoreCase, multiline, dotAll ->
        try {
            GuardedRegex.compileSearch(match, ignoreCase, multiline, dotAll)
        } catch (refused: GuardedRegex.Refused) {
            if (refused.error.fault != GuardedRegex.Fault.TOO_COMPLEX) {
                throw PatternSyntaxException(refused.error.description.orEmpty(), match, -1)
            }
            null
        }
    }

    /** Reads [json], with each rule's regex given to [compileRule] along with whether `i`, `m` and `s` are on. */
    private fun read(json: JsonObject, compileRule: (String, Boolean, Boolean, Boolean) -> GuardedPattern?): Grammar {
        val insensitive = (json["caseInsensitive"] as? JsonPrimitive)?.booleanOrNull ?: false
        val rules = (json["rules"] as? JsonArray).orEmpty()
        require(rules.size <= MAX_RULES) { "a grammar has at most $MAX_RULES rules" }
        val compiled = rules.mapIndexedNotNull { i, element ->
            val rule = element as? JsonObject ?: throw IllegalArgumentException("rule ${i + 1} is not an object")
            val match = rule.string("match") ?: throw IllegalArgumentException("rule ${i + 1} has no match")
            require(match.isNotEmpty() && match.length <= MAX_PATTERN) { "rule ${i + 1}: a match is 1 to $MAX_PATTERN characters" }
            val kind = Kind.of(rule.string("kind")) ?: throw IllegalArgumentException("rule ${i + 1}: no kind '${rule.string("kind")}'")
            val written = rule.string("flags").orEmpty()
            val pattern = try {
                compileRule(match, 'i' in written || insensitive, 'm' in written, 's' in written)
            } catch (bad: PatternSyntaxException) {
                throw IllegalArgumentException("rule ${i + 1}: ${bad.description}")
            }
            pattern?.let { Rule(it, kind) }
        }
        fun words(key: String): Set<String> {
            val list = (json[key] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            require(list.size <= MAX_WORDS) { "$key has at most $MAX_WORDS words" }
            return list.map { if (insensitive) it.lowercase() else it }.toHashSet()
        }
        fun markers(key: String): List<String> = when (val v = json[key]) {
            is JsonPrimitive -> listOfNotNull(v.contentOrNull)
            is JsonArray -> v.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            else -> emptyList()
        }.filter { it.isNotEmpty() }.onEach { require(it.length <= MAX_MARKER) { "$key markers are at most $MAX_MARKER characters" } }
        val blocks = when (val v = json["blockComment"]) {
            is JsonArray -> if (v.all { it is JsonPrimitive }) {
                listOfNotNull(pair(v))
            } else {
                v.mapNotNull { (it as? JsonArray)?.let(::pair) }
            }
            else -> emptyList()
        }
        return Grammar(
            rules = compiled,
            keywords = words("keywords"),
            types = words("types"),
            constants = words("constants"),
            lineComments = markers("lineComment"),
            blockComments = blocks,
            strings = markers("strings").sortedByDescending { it.length },
            escape = (json["escape"] as? JsonPrimitive)?.contentOrNull?.firstOrNull() ?: '\\',
            numbers = (json["numbers"] as? JsonPrimitive)?.booleanOrNull ?: true,
            calls = (json["calls"] as? JsonPrimitive)?.booleanOrNull ?: false,
            caseInsensitive = insensitive,
        )
    }

    private fun pair(a: JsonArray): Pair<String, String>? {
        val open = (a.getOrNull(0) as? JsonPrimitive)?.contentOrNull ?: return null
        val close = (a.getOrNull(1) as? JsonPrimitive)?.contentOrNull ?: return null
        require(open.isNotEmpty() && close.isNotEmpty() && open.length <= MAX_MARKER && close.length <= MAX_MARKER) { "blockComment markers are 1 to $MAX_MARKER characters" }
        return open to close
    }

    /**
     * The coloured spans of [text], in order, never overlapping. When
     * [budgetFor] the text is up, or soon after [isActive] turns false, it
     * stops with the spans it has. Never call it on the main thread.
     */
    fun tokens(text: String, grammar: Grammar, isActive: () -> Boolean = { true }): List<Token> =
        tokens(text, grammar, TimeBudget(System.nanoTime() + budgetFor(text.length) * NANOS_PER_MILLI, isActive = isActive))

    /** The same, until [steps] run out. */
    fun tokens(text: String, grammar: Grammar, steps: StepBudget): List<Token> {
        val out = ArrayList<Token>()
        try {
            colour(text, grammar, steps, out)
        } catch (_: GuardedRegex.Runaway) {
            // The rest stays plain.
        }
        return out
    }

    private fun colour(text: String, grammar: Grammar, steps: StepBudget, out: MutableList<Token>) {
        val n = text.length
        val scan = GuardedScan(grammar.rules.map { it.pattern }, text, steps)
        val markers = grammar.blockComments.size + grammar.lineComments.size + grammar.strings.size
        var i = 0
        while (i < n) {
            steps.spend(1 + markers)
            val rule = scan.matchAt(i)
            if (rule >= 0) {
                out += Token(i, scan.end, grammar.rules[rule].kind)
                i = scan.end
                continue
            }
            val block = grammar.blockComments.firstOrNull { text.startsWith(it.first, i) }
            if (block != null) {
                val close = text.indexOf(block.second, i + block.first.length)
                val end = if (close < 0) n else close + block.second.length
                out += Token(i, end, Kind.COMMENT)
                i = end
                continue
            }
            if (grammar.lineComments.any { text.startsWith(it, i) }) {
                val end = text.indexOf('\n', i).let { if (it < 0) n else it }
                out += Token(i, end, Kind.COMMENT)
                i = end
                continue
            }
            val quote = grammar.strings.firstOrNull { text.startsWith(it, i) }
            if (quote != null) {
                val end = stringEnd(text, i, quote, grammar.escape)
                out += Token(i, end, Kind.STRING)
                i = end
                continue
            }
            val c = text[i]
            val prevWord = i > 0 && isWordChar(text[i - 1])
            if (grammar.numbers && c.isDigit() && !prevWord) {
                var j = i + 1
                while (j < n && (text[j].isLetterOrDigit() || text[j] == '.' || text[j] == '_')) j++
                out += Token(i, j, Kind.NUMBER)
                i = j
                continue
            }
            if (isWordStart(c) && !prevWord) {
                var j = i + 1
                while (j < n && isWordChar(text[j])) j++
                val word = text.substring(i, j).let { if (grammar.caseInsensitive) it.lowercase() else it }
                val kind = when {
                    word in grammar.keywords -> Kind.KEYWORD
                    word in grammar.types -> Kind.TYPE
                    word in grammar.constants -> Kind.CONSTANT
                    grammar.calls && j < n && text[j] == '(' -> Kind.FUNCTION
                    else -> null
                }
                if (kind != null) out += Token(i, j, kind)
                i = j
                continue
            }
            i++
        }
    }

    /** [MILLIS_PER_CHUNK] for each 64 KB, at least once. */
    fun budgetFor(length: Int): Long = MILLIS_PER_CHUNK * ((length / CHUNK) + 1)

    private fun stringEnd(text: String, start: Int, quote: String, escape: Char?): Int {
        var j = start + quote.length
        val multiline = quote.length > 1
        while (j < text.length) {
            val c = text[j]
            if (escape != null && c == escape && quote.length == 1) {
                j += 2
                continue
            }
            if (text.startsWith(quote, j)) return j + quote.length
            if (c == '\n' && !multiline) return j
            j++
        }
        return text.length
    }

    private fun isWordStart(c: Char) = c.isLetter() || c == '_' || c == '$' || c == '@'
    private fun isWordChar(c: Char) = c.isLetterOrDigit() || c == '_' || c == '$'

    private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
}
