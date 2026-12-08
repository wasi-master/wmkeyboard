package com.wasimaster.wmkeyboard.ime.ui

/**
 * What each repeat of one held delete takes, a letter or a whole word, and how
 * long it waits before the next.
 *
 * [words] is whether the hold clears words at all. With it, the hold takes
 * letters for [lettersMs] and words from then on (#1643), so one key both
 * fixes a typo and clears a line. The time runs from the first repeat rather
 * than from the press: the wait before a key repeats is a setting of its own,
 * and counting it here would leave fewer letters the longer that wait is.
 *
 * [speedUp] is how many times faster the hold ends up going (#1756); 1 keeps
 * every wait at the interval it is given. It runs on the same clock.
 *
 * One for each hold: a new press starts again with letters, at the slow pace.
 */
internal class HeldDelete(private val words: Boolean, private val lettersMs: Int, private val speedUp: Int = 1) {

    private var firstRepeat: Long? = null

    /** Whether the repeat at [now] takes a word. Asked once for each repeat, the first included. */
    fun takesWord(now: Long): Boolean {
        val from = firstRepeat ?: now.also { firstRepeat = it }
        if (!words) return false
        return now - from >= lettersMs
    }

    /** The wait after the repeat at [now], whose interval is [intervalMs]: see [heldDeletePace]. */
    fun pace(now: Long, intervalMs: Int): Long = heldDeletePace(intervalMs, now - (firstRepeat ?: now), speedUp)
}

/**
 * The wait after a repeat [heldMs] into a held delete whose interval is
 * [intervalMs], with the hold set to end up [speedUp] times as fast (#1756).
 *
 * The speed climbs in a straight line from the interval as set to [speedUp]
 * times it over [DELETE_SPEED_UP_RAMP_MS], and stays there until the lift. A
 * steady climb rather than a jump, so the moment the hold picks up is never a
 * surprise, and a short hold to fix a typo is barely touched. Never quicker
 * than [DELETE_PACE_FLOOR_MS], a pace a field can still keep up with.
 */
internal fun heldDeletePace(intervalMs: Int, heldMs: Long, speedUp: Int): Long {
    if (speedUp <= 1 || heldMs <= 0) return intervalMs.toLong()
    val ramp = (heldMs.toFloat() / DELETE_SPEED_UP_RAMP_MS).coerceAtMost(1f)
    val factor = 1f + (speedUp - 1) * ramp
    return (intervalMs / factor).toLong().coerceAtLeast(minOf(intervalMs.toLong(), DELETE_PACE_FLOOR_MS))
}

/** How long a held delete takes to reach its full speed. */
internal const val DELETE_SPEED_UP_RAMP_MS = 2_000L

/** The shortest wait a sped-up delete gets between two repeats. */
internal const val DELETE_PACE_FLOOR_MS = 15L
