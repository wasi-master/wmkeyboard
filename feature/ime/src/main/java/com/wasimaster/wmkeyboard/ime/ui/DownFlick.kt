package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.wasimaster.wmkeyboard.core.layout.CornerHintSource
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.settings.LayoutBehaviorSettings

/**
 * What a short flick down off a key does. The corner hint (#178) and the
 * lowercase letter (#2025) are the same movement, so there is one answer, and
 * the grid's loops ask for it once instead of telling two flicks apart.
 */
internal enum class DownFlick { NONE, HINT, LOWERCASE }

/**
 * The flick down these settings ask for. The settings page greys the lowercase
 * switch while the hint has the swipe, so a backup with both on reads the same
 * way here: the hint.
 */
internal fun LayoutBehaviorSettings.downFlick(): DownFlick = when {
    hintFlick -> DownFlick.HINT
    lowercaseFlick -> DownFlick.LOWERCASE
    else -> DownFlick.NONE
}

/**
 * This key as a flick down for lowercase types it: the character it has with
 * Shift off, whatever Shift is doing. Null on a key Shift changes nothing on,
 * which has no lowercase to flick for, and on the keys that own a drag of
 * their own: the same keys [capitalFlickText] takes, so the two always pair up.
 *
 * The key's own character is given as its Shift character too, which is what
 * the service types while Shift or Caps Lock is on. It goes in as a tap of the
 * letter, so it joins the open word and uses up a Shift that was up for one
 * letter, and Caps Lock stays on.
 */
internal fun Key.lowercaseFlickKey(): Key? {
    if (capitalFlickText() == null) return null
    return copy(shiftLabel = output ?: label, shiftText = null, multitap = emptyList())
}

/**
 * The key a flick down beginning at [point] would type from under [flick],
 * with its cell, or null when nothing there takes one. Root space, like
 * [KeyRects.keyAt].
 */
internal fun KeyRects.downFlickTarget(point: Offset, flick: DownFlick, source: CornerHintSource): Pair<Key, Rect>? =
    when (flick) {
        DownFlick.NONE -> null
        DownFlick.HINT -> hintFlickTarget(point, source)
        DownFlick.LOWERCASE -> {
            val key = keyAt(point)?.takeIf { it.lowercaseFlickKey() != null }
            val cell = cellAt(point)
            if (key == null || cell == null) null else key to cell
        }
    }
