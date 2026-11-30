package com.wasimaster.wmkeyboard.core.regex

/**
 * Tries several patterns at one place in [text] after another, for a plugin's
 * syntax colouring. All of them take their steps from [steps], so it bounds
 * the whole scan, and any call can throw [GuardedRegex.Runaway].
 *
 * Each place is tried as ICU does after `region(place, text.length)`. To `^`,
 * `\A`, `\G`, `\b` and a `$` after a CR, the text begins there, while a
 * lookbehind sees what comes before. The JVM's lookbehind stops there as well,
 * but Android's never did, and grammars such as `(?<=:\s)[|>]` rely on it.
 *
 * With 200 patterns and a long text, trying every pattern at every place would
 * be most of the work. So a pattern is only tried where its match could begin
 * with the character that is there.
 */
class GuardedScan(private val patterns: List<GuardedPattern>, private val text: String, private val steps: StepBudget) {

    private val input = LeafInput(text, steps)
    private val probes = arrayOfNulls<GuardedPattern.Probe>(patterns.size)

    /** For each ASCII character, then for all the others together, the patterns to try there. */
    private val candidates = arrayOfNulls<IntArray>(ASCII + 1)

    /** Where the match [matchAt] found ends. */
    var end = 0
        private set

    /** The number of the first pattern that matches at least a character at [place], or -1. */
    fun matchAt(place: Int): Int {
        input.origin = place
        input.lastEnd = place
        for (number in candidatesFor(text[place])) {
            val probe = probes[number] ?: patterns[number].probe(input).also { probes[number] = it }
            val found = probe.endFrom(place)
            if (found > place) {
                end = found
                return number
            }
        }
        return -1
    }

    private fun candidatesFor(c: Char): IntArray {
        val slot = minOf(c.code, ASCII)
        candidates[slot]?.let { return it }
        steps.spend(patterns.size)
        val first = c.takeIf { slot < ASCII }
        return patterns.indices.filter { patterns[it].canStartWith(first, steps) }.toIntArray().also { candidates[slot] = it }
    }

    private companion object {
        const val ASCII = 128
    }
}
