package com.wasimaster.wmkeyboard.ime

/**
 * How slow, slanted and long a [keyFlick] may be (#1664).
 *
 * [GLIDE]'s limits tell a flick from a glided word, so they hold wherever a
 * glide could start. [withoutGlide] is for a board where none can. There a
 * stroke off a key is a flick, a tap that slipped or a press and hold, and
 * what tells those apart is the shortest travel ([flickMinTravelPx]) and the
 * hold's own clock. [HINT_FLICK_MAX_DETOUR] stays either way.
 *
 * @param maxMs the longest a flick may last, from touch to lift
 * @param coneDegrees how far off straight up or down it may lean
 * @param maxTravelHeights the furthest it may go, in key heights
 */
internal data class FlickLimits(
    val maxMs: Long,
    val coneDegrees: Float,
    val maxTravelHeights: Float,
) {
    companion object {
        /** Where the same movement could be a glided word. */
        val GLIDE = FlickLimits(HINT_FLICK_MAX_MS, HINT_FLICK_CONE_DEGREES, HINT_FLICK_MAX_TRAVEL_HEIGHTS)

        /**
         * Where nothing glides. [holdMs] is how long the key's hold waits
         * before it opens the popup or types the key. A flick has to be over
         * [FLICK_HOLD_CLEARANCE_MS] before that, or one touch could do both.
         * It is never less than [GLIDE]'s clock, and never more than
         * [LOOSE_FLICK_MAX_MS], so sliding slowly off a key still cancels it
         * however long the hold is.
         */
        fun withoutGlide(holdMs: Long) = FlickLimits(
            maxMs = (holdMs - FLICK_HOLD_CLEARANCE_MS).coerceIn(HINT_FLICK_MAX_MS, LOOSE_FLICK_MAX_MS),
            coneDegrees = LOOSE_FLICK_CONE_DEGREES,
            maxTravelHeights = Float.POSITIVE_INFINITY,
        )
    }
}

/**
 * The shortest stroke that counts as a [keyFlick] off a key [keyHeightPx]
 * tall, with Flick distance at [flickDistanceDp] (#1664).
 *
 * The setting scales [HINT_FLICK_MIN_TRAVEL_HEIGHTS] rather than replacing
 * it: at its default the answer is half the key, as it was before the two
 * were joined, and at twice the default it is the whole key. [floorPx] is the
 * caller's own least travel, which the setting cannot go under.
 */
internal fun flickMinTravelPx(keyHeightPx: Float, flickDistanceDp: Int, floorPx: Float): Float =
    maxOf(keyHeightPx * HINT_FLICK_MIN_TRAVEL_HEIGHTS * (flickDistanceDp / HALF_KEY_FLICK_DISTANCE_DP), floorPx)

/** The Flick distance at which a flick needs half a key's height: the setting's default. */
internal const val HALF_KEY_FLICK_DISTANCE_DP = 22f

/**
 * The cone with no glide to tell a flick from: the quarter turn each way that
 * a key with four flick arms gives its up and down arms. It stays clear of a
 * one-finger swipe left or right, which starts 55° off vertical.
 */
internal const val LOOSE_FLICK_CONE_DEGREES = 45f

/** The longest a flick may last however long the key's hold is, in ms. */
internal const val LOOSE_FLICK_MAX_MS = 500L

/**
 * How long before the hold a flick has to be over, in ms. The hold's timer
 * and the lift reach the main thread separately, and this covers the gap.
 */
internal const val FLICK_HOLD_CLEARANCE_MS = 20L
