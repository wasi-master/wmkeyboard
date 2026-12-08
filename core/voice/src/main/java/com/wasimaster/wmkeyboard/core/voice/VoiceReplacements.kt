package com.wasimaster.wmkeyboard.core.voice

import java.util.Locale

/**
 * The user's own word replacements for dictation (#1731): `yah` becomes `ye`,
 * `vahaan` becomes `wahan`, whatever engine heard them. A model writes a
 * language with no settled spelling, Hinglish above all, its own way, and
 * the user writes it theirs.
 *
 * Kept as one setting, a line per pair with a tab between the words heard
 * and the words written ([format], [parse]). A match is whole words, in any
 * case, and a pair may be several words long; the longest pair that fits
 * wins, and the text a pair wrote is never matched again. The case of what
 * was heard carries over: `Yah` becomes `Ye`, `YAH` becomes `YE`, and a
 * lower-case match takes the replacement exactly as the user wrote it.
 */
object VoiceReplacements {

    /** One pair: [from] as the engine writes it, [to] as the user wants it. */
    data class Rule(val from: String, val to: String)

    /** The most pairs kept; past this many the list is the user's whole spelling, not a few fixes. */
    const val MAX_RULES = 500

    private const val SEPARATOR = '\t'

    /** The pairs in [stored], blank and malformed lines skipped, a repeated [Rule.from] keeping its last. */
    fun parse(stored: String): List<Rule> {
        if (stored.isBlank()) return emptyList()
        val byKey = LinkedHashMap<String, Rule>()
        for (line in stored.lineSequence()) {
            val cut = line.indexOf(SEPARATOR)
            if (cut <= 0) continue
            val from = normalized(line.substring(0, cut))
            val to = line.substring(cut + 1).trim()
            if (from.isEmpty()) continue
            byKey.remove(keyOf(from))
            byKey[keyOf(from)] = Rule(from, to)
        }
        return byKey.values.take(MAX_RULES)
    }

    /** [rules] as the setting keeps them. Tabs and line breaks inside a word become spaces. */
    fun format(rules: List<Rule>): String = rules
        .map { Rule(normalized(it.from), it.to.replace(LINE_BREAKS, " ").trim()) }
        .filter { it.from.isNotEmpty() }
        .joinToString("\n") { "${it.from}$SEPARATOR${it.to}" }

    /** [text] with the pairs in [stored] put in. Returns [text] itself when nothing matched. */
    fun apply(text: String, stored: String): String {
        if (text.isEmpty() || stored.isBlank()) return text
        val compiled = compiledFor(stored) ?: return text
        val (pattern, byKey) = compiled
        var changed = false
        var dropped = false
        val out = pattern.replace(text) { match ->
            val rule = byKey[keyOf(match.value)] ?: return@replace match.value
            changed = true
            if (rule.to.isEmpty()) dropped = true
            cased(match.value, rule.to)
        }
        // A word replaced by nothing leaves no gap of two spaces behind.
        return when {
            !changed -> text
            dropped -> out.replace(DOUBLE_SPACES, " ").trim()
            else -> out
        }
    }

    /** [to] in the case [heard] was written in. */
    internal fun cased(heard: String, to: String): String {
        val letters = heard.filter(Char::isLetter)
        if (letters.isEmpty() || to.isEmpty()) return to
        return when {
            // One capital letter alone ("I") says nothing about the rest.
            letters.length > 1 && letters.none(Char::isLowerCase) && letters.any(Char::isUpperCase) ->
                to.uppercase(Locale.ROOT)
            letters.first().isUpperCase() -> to.replaceFirstChar { it.titlecase(Locale.ROOT) }
            else -> to
        }
    }

    /** The last list compiled, and what it compiled to; dictation asks with the same list every phrase. */
    @Volatile private var cache: Pair<String, Pair<Regex, Map<String, Rule>>?>? = null

    private fun compiledFor(stored: String): Pair<Regex, Map<String, Rule>>? {
        cache?.let { (key, value) -> if (key == stored) return value }
        val rules = parse(stored)
        val value = if (rules.isEmpty()) {
            null
        } else {
            // Longest first, so "vah to" is tried before "vah".
            val alternatives = rules.sortedByDescending { it.from.length }.joinToString("|") { rule ->
                rule.from.split(' ').joinToString("\\s+") { Regex.escape(it) }
            }
            val pattern = Regex("$WORD_START(?:$alternatives)$WORD_END", RegexOption.IGNORE_CASE)
            pattern to rules.associateBy { keyOf(it.from) }
        }
        cache = stored to value
        return value
    }

    private fun normalized(words: String): String = words.trim().replace(SPACES, " ")

    private fun keyOf(words: String): String = normalized(words).lowercase(Locale.ROOT)

    /** No letter, mark or digit right before or after: a pair matches whole words only. */
    private const val WORD_START = "(?<![\\p{L}\\p{M}\\p{N}])"
    private const val WORD_END = "(?![\\p{L}\\p{M}\\p{N}])"

    private val SPACES = Regex("\\s+")
    private val DOUBLE_SPACES = Regex(" {2,}")
    private val LINE_BREAKS = Regex("[\\t\\r\\n]+")
}
