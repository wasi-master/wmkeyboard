package com.wasimaster.wmkeyboard.ime.ui

import com.wasimaster.wmkeyboard.core.layout.SwipeDirection
import com.wasimaster.wmkeyboard.core.layout.oneFingerActionOf
import com.wasimaster.wmkeyboard.core.settings.GestureSettings
import com.wasimaster.wmkeyboard.core.settings.LayoutBehaviorSettings
import com.wasimaster.wmkeyboard.core.settings.OneFingerDelete
import com.wasimaster.wmkeyboard.ime.HALF_KEY_FLICK_DISTANCE_DP
import com.wasimaster.wmkeyboard.ime.flickMinTravelPx

/**
 * How far one finger has to go before it is a one-finger swipe in [direction],
 * in px (#1666). Pure, so what wins where is tested on the JVM.
 *
 * [distancePx] is the setting and [usualPx] its default, and both hold
 * wherever nothing shorter lives in that direction. Where something does, the
 * swipe needs at least the usual distance, so a shorter setting cannot take
 * the shorter gesture's strokes:
 *
 *  - up and down, while a flick is on that way: the capital up, the hint or
 *    the lowercase letter down. A stroke that lifts short of the swipe is the
 *    flick and one that gets there is the swipe. [flickExtraPx] is how much
 *    further than its default Flick distance makes that flick go, and the
 *    swipe moves out by as much, so there is always the same room for the
 *    flick. Null while the flick is off;
 *  - left and right on a row with more pages ([rowPages]), where a shorter
 *    swipe turns the page.
 *
 * A direction with no action ([bound] false) is never a swipe. Its strokes are
 * left to the flicks and the key.
 */
internal fun oneFingerClaimPx(
    direction: SwipeDirection,
    distancePx: Float,
    usualPx: Float,
    bound: Boolean,
    flickExtraPx: Float?,
    rowPages: Boolean,
): Float = when {
    !bound -> Float.POSITIVE_INFINITY
    direction == SwipeDirection.UP || direction == SwipeDirection.DOWN ->
        if (flickExtraPx == null) distancePx else maxOf(distancePx, usualPx + flickExtraPx)
    rowPages -> maxOf(distancePx, usualPx)
    else -> distancePx
}

/**
 * [oneFingerClaimPx] for a finger that landed on a key [keyHeightPx] tall, on
 * a screen where a dp is [dpPx] px. [flickFloorPx] is the least travel of a
 * flick off it. Left and right are always swipes while they delete and put
 * back as they go ([GestureSettings.oneFingerDelete]), whatever they are bound to.
 */
internal fun oneFingerClaims(
    gesture: GestureSettings,
    behavior: LayoutBehaviorSettings,
    dpPx: Float,
    keyHeightPx: Float,
    flickFloorPx: Float,
    rowPages: Boolean,
): (SwipeDirection) -> Float {
    val usualFlickPx = flickMinTravelPx(keyHeightPx, HALF_KEY_FLICK_DISTANCE_DP.toInt(), flickFloorPx)
    val flickPx = flickMinTravelPx(keyHeightPx, behavior.flickDistanceDp, flickFloorPx)
    val extraPx = (flickPx - usualFlickPx).coerceAtLeast(0f)
    return { direction ->
        val flickOn = when (direction) {
            SwipeDirection.UP -> behavior.capitalFlick
            SwipeDirection.DOWN -> behavior.downFlick() != DownFlick.NONE
            SwipeDirection.LEFT, SwipeDirection.RIGHT -> false
        }
        oneFingerClaimPx(
            direction = direction,
            distancePx = gesture.oneFingerDistanceDp * dpPx,
            usualPx = OneFingerSwipeClaimDp * dpPx,
            bound = (gesture.oneFingerDelete != OneFingerDelete.OFF && direction.isSideways()) ||
                gesture.oneFingerBindings.oneFingerActionOf(direction) != null,
            flickExtraPx = extraPx.takeIf { flickOn },
            rowPages = rowPages,
        )
    }
}
