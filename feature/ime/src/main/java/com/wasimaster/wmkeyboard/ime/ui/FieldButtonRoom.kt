package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelMetrics
import com.wasimaster.wmkeyboard.ime.ui.kit.panelFieldHeight

/*
 * The field button size ([KbTheme.fieldButtonDp], #1153) sizes the buttons in
 * a text box and never the box (#1655). Three kinds of box hold them:
 *
 * - One line ([SearchQueryText]): [panelFieldHeight] tall, whatever is in it.
 *   A button is never taller than the box ([lineButtonSide]).
 * - As tall as its text ([ClipEditText] without a set height, Translate's
 *   box), and the rows that have a button but draw no box round it. The
 *   button takes [FieldButtonRoom] of the height at any size ([fieldButtonRoom]),
 *   and a bigger one ([rowButtonSide]) reaches into the padding.
 * - As tall as the panel leaves it, like the notes editor. There is room, so
 *   the button is the size that was set.
 */

/** The height a button takes beside a line of text: its default size. */
internal val FieldButtonRoom = 32.dp

/** How far a button may reach into the padding above and below its room. No box has less. */
private val FieldButtonReach = 4.dp

/** A button set to [set] dp in a one-line text box, at the font size in use. */
@Composable
internal fun lineButtonSide(): Dp = minOf(LocalKbTheme.current.fieldButtonDp.dp, panelFieldHeight())

/** A button that has [fieldButtonRoom]: the size set, up to the header's buttons'. */
@Composable
internal fun rowButtonSide(): Dp = rowButtonSide(LocalKbTheme.current.fieldButtonDp.dp, Dp.Infinity)

/** [rowButtonSide] for a button set to [set], where the text is [most] tall at most. */
internal fun rowButtonSide(set: Dp, most: Dp): Dp =
    minOf(set, PanelMetrics.HeaderControl, minOf(FieldButtonRoom, most) + FieldButtonReach * 2)

/**
 * Takes [FieldButtonRoom] of the height and no more. A bigger button is drawn
 * over the padding above and below, as far one way as the other, and a smaller
 * one is at the top, beside the first line.
 */
internal fun Modifier.fieldButtonRoom(): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0, maxHeight = Constraints.Infinity))
    val room = FieldButtonRoom.roundToPx().coerceAtMost(constraints.maxHeight)
    layout(placeable.width, room) {
        placeable.place(0, ((room - placeable.height) / 2).coerceAtMost(0))
    }
}

/** How big the focus switch is in a text box's corner. */
@Composable
internal fun BoxWithConstraintsScope.cornerSwitchSide(): Dp {
    val set = LocalKbTheme.current.fieldButtonDp.dp
    return if (constraints.hasFixedHeight) set else rowButtonSide(set, maxHeight)
}

/** Where it goes: at the end of the first line. */
internal fun BoxWithConstraintsScope.cornerSwitch(): Modifier {
    val corner = Modifier.align(Alignment.TopEnd)
    return if (constraints.hasFixedHeight) corner else corner.fieldButtonRoom()
}
