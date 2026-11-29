package com.wasimaster.wmkeyboard.core.selection

import com.wasimaster.wmkeyboard.core.regex.GuardedMatch
import com.wasimaster.wmkeyboard.core.regex.GuardedPattern
import com.wasimaster.wmkeyboard.core.regex.GuardedRegex
import com.wasimaster.wmkeyboard.core.regex.TimeBudget
import java.util.regex.Pattern

/** How a find reads its query. */
data class FindOptions(
    val matchCase: Boolean = false,
    val wholeWord: Boolean = false,
    val regex: Boolean = false,
    /** A replacement takes the case of the text it replaces: `Cat`→`Dog`, `CAT`→`DOG`. */
    val preserveCase: Boolean = false,
)

/** One splice: the text between [start] and [end] becomes [text]. */
data class TextEdit(val start: Int, val end: Int, val text: String)

sealed interface FindResult {
    /** Every match in document order; [truncated] when the count stopped at [FindReplace.MAX_MATCHES]. */
    data class Matches(val ranges: List<IntRange>, val truncated: Boolean) : FindResult

    /** The query is not a valid pattern. [reason] is the engine's own message. */
    data class BadPattern(val reason: String) : FindResult

    /** The pattern ran past its time budget on this text, or is too big to run at all. */
    data object TimedOut : FindResult
}

/**
 * The matcher behind the Find chip and the Find & replace panel: pure, so the
 * edge cases live in a unit test and the service only chooses what to select.
 *
 * A plain query is quoted and matched without regard to case; a whole word is
 * bounded by letters, digits and the underscore in any script, which is what
 * lets a Bengali word be a whole word where `\b` would not. Quoted text gives
 * Java's regex nothing to backtrack over, so it runs there.
 *
 * Regex mode runs on [GuardedPattern], under a time budget. Java's regex has
 * no timeout, and on Android it matches in native code that nothing can stop,
 * so a pattern that goes exponential would hold its thread for good. This one
 * takes its own steps, so it stops when its time is up, or when the search is
 * no longer wanted.
 */
object FindReplace {

    const val MAX_MATCHES = 500

    /**
     * For a search, which runs off the main thread. On an M2 Mac, everyday
     * patterns took up to 50 ms over 400,000 characters, so this leaves room
     * for a slow phone.
     */
    const val DEFAULT_BUDGET_MS = 1_000L

    /** For filling in a replacement, which the main thread waits for. */
    const val REPLACE_BUDGET_MS = 200L

    private const val NANOS_PER_MS = 1_000_000L

    private fun bounded(source: String, options: FindOptions): String =
        if (options.wholeWord) "(?<![\\p{L}\\p{N}_])(?:$source)(?![\\p{L}\\p{N}_])" else source

    /** [query] as plain text, whatever [options] say about regular expressions. */
    private fun compilePlain(query: String, options: FindOptions): Pattern {
        val case = if (options.matchCase) 0 else Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE
        return Pattern.compile(bounded(Pattern.quote(query), options), Pattern.MULTILINE or case)
    }

    /** [query] as a regular expression. Throws [GuardedRegex.Refused] when it is not one. */
    private fun compileRegex(query: String, options: FindOptions): GuardedPattern =
        GuardedRegex.compileSearch(bounded(query, options), ignoreCase = !options.matchCase)

    /**
     * Every match of [query] in [text]. In regex mode it gives up after
     * [budgetMs] by [clock], or as soon as [isActive] turns false.
     */
    fun find(
        text: String,
        query: String,
        options: FindOptions,
        budgetMs: Long = DEFAULT_BUDGET_MS,
        clock: () -> Long = System::nanoTime,
        isActive: () -> Boolean = { true },
    ): FindResult {
        if (query.isEmpty()) return FindResult.Matches(emptyList(), truncated = false)
        if (!options.regex) {
            val matcher = compilePlain(query, options).matcher(text)
            return collect { if (matcher.find()) matcher.start() until matcher.end() else null }
        }
        return try {
            val search = compileRegex(query, options)
                .search(text, TimeBudget(clock() + budgetMs * NANOS_PER_MS, clock, isActive))
            collect { search.next()?.let { it.start until it.end } }
        } catch (refused: GuardedRegex.Refused) {
            when (refused.error.fault) {
                GuardedRegex.Fault.TOO_COMPLEX -> FindResult.TimedOut
                else -> FindResult.BadPattern(refused.error.description.orEmpty())
            }
        } catch (ignored: GuardedRegex.Runaway) {
            // The budget itself is the result.
            FindResult.TimedOut
        }
    }

    /** Every range [next] gives until it gives none, without the empty ones. */
    private inline fun collect(next: () -> IntRange?): FindResult {
        val found = ArrayList<IntRange>()
        while (true) {
            val range = next() ?: return FindResult.Matches(found, truncated = false)
            if (!range.isEmpty()) found += range
            if (found.size >= MAX_MATCHES) return FindResult.Matches(found, truncated = true)
        }
    }

    /**
     * The first match at or after [from], wrapping to the start of [text] when
     * [wrap] and nothing follows. Null for no match at all, or when the only
     * match is the one that begins at [from]. [query] is always plain text
     * here: this is the Find chip's, which has no time limit.
     */
    fun next(text: String, query: String, options: FindOptions, from: Int, wrap: Boolean = true): IntRange? {
        if (query.isEmpty()) return null
        val matcher = compilePlain(query, options).matcher(text)
        val start = from.coerceIn(0, text.length)
        if (matcher.find(start) && matcher.end() > matcher.start()) return matcher.start() until matcher.end()
        if (!wrap) return null
        matcher.reset()
        if (matcher.find() && matcher.end() > matcher.start()) return matcher.start() until matcher.end()
        return null
    }

    /**
     * The match before [from], wrapping to the last one when [wrap] and none
     * precedes it. [query] is always plain text, as in [next].
     */
    fun previous(text: String, query: String, options: FindOptions, from: Int, wrap: Boolean = true): IntRange? {
        if (query.isEmpty()) return null
        val matcher = compilePlain(query, options).matcher(text)
        var before: IntRange? = null
        var last: IntRange? = null
        while (matcher.find()) {
            if (matcher.end() <= matcher.start()) continue
            val range = matcher.start() until matcher.end()
            if (range.first < from) before = range
            last = range
        }
        return before ?: if (wrap) last else null
    }

    /**
     * Replaces the one [range] with [replacement]. In regex mode `$1` names a
     * group, as Java's own replace does; a replacement naming a group the
     * pattern lacks is used as typed rather than failing. Null when working
     * out the groups takes longer than [budgetMs] by [clock].
     */
    fun replaceOne(
        text: String,
        range: IntRange,
        replacement: String,
        query: String,
        options: FindOptions,
        budgetMs: Long = REPLACE_BUDGET_MS,
        clock: () -> Long = System::nanoTime,
    ): TextEdit? = replaceAll(text, listOf(range), replacement, query, options, budgetMs, clock)?.single()

    /**
     * Every one of [ranges] replaced from the original text, as back-to-front
     * edits so each splice leaves the offsets before it untouched. Nothing a
     * replacement produces is matched again. Null, rather than some of them,
     * when working out the groups takes longer than [budgetMs] by [clock].
     */
    fun replaceAll(
        text: String,
        ranges: List<IntRange>,
        replacement: String,
        query: String,
        options: FindOptions,
        budgetMs: Long = REPLACE_BUDGET_MS,
        clock: () -> Long = System::nanoTime,
    ): List<TextEdit>? {
        val pattern = groupsFor(replacement, query, options)
        return try {
            val search = pattern?.search(text, TimeBudget(clock() + budgetMs * NANOS_PER_MS, clock))
            ranges.sortedByDescending { it.first }.map { range ->
                val expanded = expandGroups(pattern, search, range, replacement)
                val cased = if (options.preserveCase) matchCase(text.substring(range.first, range.last + 1), expanded) else expanded
                TextEdit(range.first, range.last + 1, cased)
            }
        } catch (ignored: GuardedRegex.Runaway) {
            // No replacement at all is safer than one with `$1` left in it.
            null
        }
    }

    /** The pattern whose groups [replacement] may name, or null when there is nothing in it to fill in. */
    private fun groupsFor(replacement: String, query: String, options: FindOptions): GuardedPattern? {
        if (!options.regex || replacement.none { it == '$' || it == '\\' }) return null
        return try {
            compileRegex(query, options)
        } catch (ignored: GuardedRegex.Refused) {
            // Nothing was found with it either, so there is nothing to replace.
            null
        }
    }

    /** [text] with back-to-front [edits] applied. */
    fun apply(text: String, edits: List<TextEdit>): String {
        var out = text
        for (edit in edits.sortedByDescending { it.start }) {
            out = out.substring(0, edit.start) + edit.text + out.substring(edit.end)
        }
        return out
    }

    private fun expandGroups(
        pattern: GuardedPattern?,
        search: GuardedPattern.Search?,
        range: IntRange,
        replacement: String,
    ): String {
        val match = search?.startingAt(range.first)
        if (pattern == null || match == null || match.end != range.last + 1) return replacement
        return try {
            fillIn(match, pattern.groupNames, escapes(replacement))
        } catch (ignored: IllegalArgumentException) {
            // A group reference the pattern lacks: the replacement is used as typed.
            replacement
        } catch (ignored: IndexOutOfBoundsException) {
            replacement
        }
    }

    /**
     * [replacement] with [match]'s groups in it, by Java's own rules for `$1`,
     * `${name}` and `\`.
     *
     * Only a `Matcher` can apply those rules, and the user's pattern never
     * runs on one. So this makes one that has caught the same groups: a
     * pattern that only counts characters, over the whole match with each
     * group's text after it. It has one way to match, so it cannot run away.
     */
    private fun fillIn(match: GuardedMatch, names: Map<String, Int>, replacement: String): String {
        val whole = match.group(0).orEmpty()
        val text = StringBuilder(whole)
        val source = StringBuilder()
        val nameOf = names.entries.associate { (name, index) -> index to name }
        for (index in 1..match.groupCount) {
            val open = nameOf[index]?.let { "(?<$it>" } ?: "("
            val caught = match.group(index)
            if (caught == null) {
                source.append("(?:").append(open).append("[\\s\\S])){0}")
            } else {
                source.append("(?=").append(anyOf(text)).append(open).append(anyOf(caught)).append("))")
                text.append(caught)
            }
        }
        source.append(anyOf(whole))
        val matcher = Pattern.compile(source.toString()).matcher(text)
        if (!matcher.lookingAt()) return replacement
        val filled = StringBuffer()
        matcher.appendReplacement(filled, replacement)
        return filled.toString()
    }

    /** A pattern for as many characters as [text] has, whatever they are. */
    private fun anyOf(text: CharSequence): String = "[\\s\\S]{" + Character.codePointCount(text, 0, text.length) + "}"

    /**
     * `\n` and `\t` in a regex replacement as the line break and the tab they
     * mean in every editor, since a keyboard has no other way to type a line
     * break into a one-line box. Java's own replace would read them as a
     * quoted `n` and `t`. Every other escape is left for the engine.
     */
    fun escapes(replacement: String): String {
        if ('\\' !in replacement) return replacement
        val out = StringBuilder(replacement.length)
        var i = 0
        while (i < replacement.length) {
            val c = replacement[i]
            val next = replacement.getOrNull(i + 1)
            when {
                c == '\\' && next == 'n' -> { out.append('\n'); i += 2 }
                c == '\\' && next == 't' -> { out.append('\t'); i += 2 }
                c == '\\' && next != null -> { out.append(c).append(next); i += 2 }
                else -> { out.append(c); i++ }
            }
        }
        return out.toString()
    }

    /**
     * [replacement] in the case [original] was written in: all capitals, a
     * capital first letter, or all small. Mixed case like `iPhone` says
     * nothing a replacement could follow, so it is used as typed.
     */
    fun matchCase(original: String, replacement: String): String {
        val letters = original.filter { it.isLetter() }
        if (letters.isEmpty() || replacement.isEmpty()) return replacement
        val first = letters.first()
        val rest = letters.drop(1)
        return when {
            letters.length > 1 && letters.all { it.isUpperCase() } -> replacement.uppercase()
            first.isUpperCase() && rest.none { it.isUpperCase() } ->
                replacement.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
            letters.none { it.isUpperCase() } && letters.any { it.isLowerCase() } -> replacement.lowercase()
            else -> replacement
        }
    }
}
