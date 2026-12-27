package com.wasimaster.wmkeyboard.ime.ui

import kotlin.math.abs

/*
 * How the compass and the level follow their sensor: each frame the drawn
 * value goes a part of the way to the last reading. A sensor is never quite
 * still, so a gap too small to see is left as it is. The value then does not
 * change, and a phone lying on a table asks for no redraw.
 */

/** The largest gap the compass leaves, in degrees. */
internal const val HEADING_REST_DEG = 0.1f

/**
 * The largest gap the level leaves on an axis, in m/s². It is 0.03 of a
 * degree, under the tenth the panel prints.
 */
internal const val GRAVITY_REST = 0.005f

/** [shown] moved the short way round to [target] by the part [pull], both 0 until 360 degrees. */
internal fun chaseHeading(shown: Float, target: Float, pull: Float): Float {
    val gap = ((target - shown + 540f) % 360f) - 180f
    if (abs(gap) < HEADING_REST_DEG) return shown
    return (shown + gap * pull + 360f) % 360f
}

/** [shown] moved to [target] by the part [pull], on one axis of the level. */
internal fun chaseGravity(shown: Float, target: Float, pull: Float): Float {
    val gap = target - shown
    return if (abs(gap) < GRAVITY_REST) shown else shown + gap * pull
}
