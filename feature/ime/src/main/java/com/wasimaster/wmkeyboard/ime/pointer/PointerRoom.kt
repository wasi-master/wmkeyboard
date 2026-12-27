package com.wasimaster.wmkeyboard.ime.pointer

/**
 * The room the mouse pointer has above the board, in a window that may still
 * have to grow for it.
 *
 * [band] is what is there now, in window pixels. [ahead] is what there will be
 * once a window kept as tall as the keyboard has grown (low memory mode), or 0
 * when no growing is to come, and then [band] alone decides.
 */
internal class PointerRoom(
    private val minPx: Float,
    private val band: () -> Int,
    private val ahead: () -> Int,
) {
    /** Whether there is, or is about to be, room worth pointing in. */
    fun enough(): Boolean = band() >= minPx || ahead() >= minPx

    /**
     * Whether the window has grown. Half of what is to come is enough: the
     * board may change height with it, and the short window has no more than
     * the key preview's band above the board.
     */
    fun here(): Boolean = band() * 2 >= ahead()
}
