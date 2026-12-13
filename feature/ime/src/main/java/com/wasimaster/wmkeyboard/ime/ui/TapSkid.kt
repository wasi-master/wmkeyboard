package com.wasimaster.wmkeyboard.ime.ui

/**
 * Whether a press that lifts at ([x], [y]) still types its key, whose cell is
 * [width] by [height] with its corner at the origin.
 *
 * Up to half a key outside the cell always does: fast taps drift. Further out
 * is the slide off a key that takes the press back. Not when the whole touch
 * lasted under [GLIDE_SLIP_MAX_MS], though, on a key that [types] text: nobody
 * takes a press back that fast, and a thumb skidding sideways on the glass
 * lost its letter after the key had already clicked (#1808), most often on
 * the narrow keys of eleven- and twelve-letter rows. Such a skid types its
 * letter from up to a whole key to either side, what the mid-word skid of
 * glide typing has had since #782.
 */
internal fun liftTypesKey(
    x: Float,
    y: Float,
    width: Float,
    height: Float,
    heldMs: Long,
    types: Boolean,
): Boolean {
    val outX = maxOf(-x, x - width, 0f)
    val outY = maxOf(-y, y - height, 0f)
    val reachX = if (types && heldMs < GLIDE_SLIP_MAX_MS) width else width * 0.5f
    return outX < reachX && outY < height * 0.5f
}
