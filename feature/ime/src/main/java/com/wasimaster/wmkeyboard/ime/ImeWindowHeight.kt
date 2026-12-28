package com.wasimaster.wmkeyboard.ime

/**
 * Whether the keyboard's window spans the screen, or is only as tall as the
 * keyboard.
 *
 * [fullHeight] is the full-height window as the settings in force have it.
 * [shortForMemory] says that low memory mode alone turned it off, which is the
 * one case where the window grows for as long as something draws above the
 * board: the privacy shade ([shadeUp]) or the Trackpad's mouse pointer
 * ([pointerPanel]). A user who turned it off keeps the short window
 * throughout, since some phones cannot do with a tall one (#1297).
 *
 * A glass theme ([blurring]) keeps the window short: the system blurs the app
 * under all of it. It stands before the pointer, whose app would be blurred
 * just when it is pointed at, and after the shade, which covers the app.
 */
internal fun imeWindowSpansScreen(
    fullHeight: Boolean,
    shortForMemory: Boolean,
    blurring: Boolean,
    shadeUp: Boolean,
    pointerPanel: Boolean,
): Boolean = when {
    !fullHeight && !shortForMemory -> false
    shadeUp -> true
    blurring -> false
    pointerPanel -> true
    else -> fullHeight
}

/**
 * An inset [top] reported [by] pixels off, so that the system hands the insets
 * out again (#1801). Up, for a keyboard that seems that much taller. A window
 * with no band above the board has its top at 0, which can only move down.
 */
internal fun nudgedInsetTop(top: Int, by: Int): Int = if (top >= by) top - by else top + by
