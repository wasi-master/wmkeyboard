package com.wasimaster.wmkeyboard.core.regex

import java.util.regex.Pattern
import java.util.regex.PatternSyntaxException

/**
 * The guards every user-written regular expression that runs while typing
 * goes through: pattern snippets
 * ([com.wasimaster.wmkeyboard.core.snippets.SnippetMatcher]) and the
 * suggestion blacklist's pattern entries. Both can come from a file, a backup
 * or an add-on, so a hostile pattern is in scope, and snippet patterns run on
 * the main thread. Find and replace and the grammars plugins colour code with
 * run their regular expressions on the same matcher ([compileSearch]), with
 * fewer rules about what they may hold.
 *
 * What protects typing is the matcher. [compile] returns a [GuardedPattern],
 * which counts every step it takes and stops when its [StepBudget] runs out,
 * on a phone the same as in a test. `java.util.regex` never runs a whole
 * pattern: it has no time limit, and on Android it matches in native code that
 * nothing can interrupt. It only checks that the pattern compiles and answers
 * for single pieces of it ([Leaf]).
 *
 * [check] says in the editor why a pattern cannot be used. It refuses
 * backreferences, which only the budget could bound, and a
 * repeated group with a repeat inside, which it could. That second rule is
 * kept so that the same patterns are accepted as before.
 */
object GuardedRegex {

    /** Why a pattern cannot be used. */
    enum class Fault {
        /** There is no pattern to compile. */
        EMPTY,

        /** The source is longer than the caller's limit. */
        TOO_LONG,

        /** `java.util.regex` refused it. */
        SYNTAX,

        /** It uses `\1`-style backreferences. */
        BACKREFERENCE,

        /** It repeats a group that has a quantifier inside, e.g. `(a+)+`. */
        NESTED_QUANTIFIER,

        /** It compiles, but large repeat counts or deep nesting make it too big to run. */
        TOO_COMPLEX,
    }

    /**
     * A pattern the app will not run. [description] is the raw text
     * `java.util.regex` produced for a [Fault.SYNTAX], such as "Unclosed group
     * near index 6"; diagnostic data, deliberately not translated.
     */
    data class Error(val fault: Fault, val description: String? = null)

    /** Checks [pattern] (trimmed) against every guard, compiling it to be sure. */
    fun check(pattern: String, maxLength: Int): Error? =
        try {
            build(pattern.trim(), maxLength)
            null
        } catch (e: Refused) {
            e.error
        }

    /** [pattern] (trimmed) ready to run, or null when [check] has something against it. */
    fun compileOrNull(pattern: String, maxLength: Int): GuardedPattern? =
        try {
            build(pattern.trim(), maxLength)
        } catch (_: Refused) {
            null
        }

    /**
     * Compiles [source] the way every guarded pattern is: case-insensitive,
     * Unicode case.
     *
     * @throws Refused when [check] has something against it.
     */
    fun compile(source: String): GuardedPattern = build(source, Int.MAX_VALUE)

    /**
     * Compiles [source] to look for in a text of any length
     * ([GuardedPattern.search]), with `^` and `$` at each line. The user wrote
     * it for this one search and can see it stop, so nothing it may hold is
     * refused: backreferences and nested repeats are for the budget to bound.
     *
     * A rule of a plugin's grammar ([GuardedScan]) is compiled this way too,
     * with only the flags it asks for. There, running out of steps costs
     * colour and nothing else.
     *
     * @throws Refused when it is empty, a [Fault.SYNTAX] or [Fault.TOO_COMPLEX].
     */
    fun compileSearch(
        source: String,
        ignoreCase: Boolean,
        multiline: Boolean = true,
        dotAll: Boolean = false,
    ): GuardedPattern {
        if (source.isEmpty()) throw Refused(Error(Fault.EMPTY))
        var javaFlags = 0
        var flags = 0
        if (ignoreCase) {
            javaFlags = javaFlags or Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE
            flags = flags or PatternFlags.IGNORE_CASE
        }
        if (multiline) {
            javaFlags = javaFlags or Pattern.MULTILINE
            flags = flags or PatternFlags.MULTILINE
        }
        if (dotAll) {
            javaFlags = javaFlags or Pattern.DOTALL
            flags = flags or PatternFlags.DOTALL
        }
        return read(source, javaFlags, flags) { node, parser ->
            GuardedPattern.of(node, parser, Int.MAX_VALUE)
        }
    }

    /**
     * Whether [pattern] matches the whole of [input], or null when it was
     * stopped for taking more than [budget] steps.
     */
    fun matchesWithin(pattern: GuardedPattern, input: String, budget: Int): Boolean? =
        try {
            pattern.match(input, StepBudget(budget)) != null
        } catch (_: Runaway) {
            null
        }

    /** The one way to a pattern that runs while typing, so that none skips a guard. */
    private fun build(source: String, maxLength: Int): GuardedPattern {
        if (source.isEmpty()) throw Refused(Error(Fault.EMPTY))
        if (source.length > maxLength) throw Refused(Error(Fault.TOO_LONG))
        return read(source, Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE, PatternFlags.DEFAULT) { node, parser ->
            if (parser.hasBackreference) throw Refused(Error(Fault.BACKREFERENCE))
            if (hasNestedRepeat(node)) throw Refused(Error(Fault.NESTED_QUANTIFIER))
            GuardedPattern.of(node, parser, GuardedPattern.MAX_INPUT)
        }
    }

    /**
     * Has `java.util.regex` compile [source] under [javaFlags] to be sure of
     * its syntax, then reads it under [flags], which are the same ones.
     */
    private inline fun read(
        source: String,
        javaFlags: Int,
        flags: Int,
        finish: (Node, PatternParser) -> GuardedPattern,
    ): GuardedPattern =
        try {
            Pattern.compile(source, javaFlags)
            val parser = PatternParser(source, flags)
            finish(parser.parse(), parser)
        } catch (e: PatternSyntaxException) {
            throw Refused(Error(Fault.SYNTAX, e.description))
        } catch (_: UnreadablePattern) {
            throw Refused(Error(Fault.TOO_COMPLEX))
        }

    /**
     * True when [node] can run a piece more than once that has a quantifier
     * inside, the `(a+)+` shape. An optional group may hold a repeat, as in
     * `\d+(?:\.\d+)?`; a repeated one may not hold even a `?`.
     */
    private fun hasNestedRepeat(node: Node, repeated: Boolean = false): Boolean = when (node) {
        is Node.Single -> false
        is Node.Sequence -> node.items.any { hasNestedRepeat(it, repeated) }
        is Node.Choice -> node.branches.any { hasNestedRepeat(it, repeated) }
        is Node.Group -> hasNestedRepeat(node.body, repeated)
        is Node.Repeat -> repeated || hasNestedRepeat(node.body, node.max > 1)
        is Node.Atomic -> hasNestedRepeat(node.body, repeated)
        is Node.Look -> hasNestedRepeat(node.body, repeated)
        is Node.Back -> false
    }

    /** Thrown by [compile] for a pattern that [check] refuses, which [error] explains. */
    class Refused internal constructor(val error: Error) : IllegalArgumentException(error.fault.name)

    /** Thrown out of a match that ran out of steps. Carries no stack: this is the typing path. */
    class Runaway : RuntimeException() {
        override fun fillInStackTrace(): Throwable = this
    }
}
