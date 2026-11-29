package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelHeaderSizes
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelMetrics

/** How much of a cut chip shows, and how much doesn't, at least: its 10 dp of padding and some of its name. */
internal val AiChipCut = 16.dp

/** Between the header's chips, which sit as close as its buttons below [PanelMetrics.RoomyHeader]. */
internal val PanelHeaderSizes.aiChipGap: Dp
    get() = if (this == PanelHeaderSizes.Full) PanelMetrics.ChipGap else gap

/** The chat's title, at least as wide as its two buttons, with their gaps. */
internal val PanelHeaderSizes.aiChatControls: Dp
    get() = PanelMetrics.HeaderControlSmall * 3 + crowdedGap * 2

/**
 * Two chips side by side that may get less room than they need (#1634). Then
 * one is whole and the other is cut off, with at least [cut] of it showing and
 * at least [cut] not. That is more than a chip's padding, so the cut goes
 * through its name, and the row never looks complete when it isn't. In px.
 */
internal data class AiChips(
    /** Both, whole, and the gap between them. */
    val full: Int,
    /** The least that shows the chip that has to be whole, and [edge]. */
    val least: Int,
    /** What is beside the whole chip at least: the gap and [cut]. */
    val edge: Int,
    val cut: Int,
    /** Names are cut short however little room there is, rather than only by up to a quarter. */
    val alwaysShrinks: Boolean,
) {
    private val shrunk = if (alwaysShrinks) 0 else (least - edge) * 3 / 4 + edge

    /** How much of [room] to take. */
    fun view(room: Int): Int = when {
        full <= room -> full
        least <= room -> minOf(room, full - cut)
        shrunk <= room -> room
        // Neither chip whole: as much as still leaves [cut] off the smaller.
        else -> minOf(room, full - least)
    }.coerceAtLeast(0)

    /** The widest a chip may be in a [view] of them. */
    fun chipMax(view: Int): Int =
        if (view >= least || view < shrunk) Constraints.Infinity else (view - edge).coerceAtLeast(minOf(view, edge))
}

/**
 * Shares [room], what the AI header has left beside settings, between its
 * [first] part (the mode switch, or the tool's name) and what comes next:
 * the [result]'s chips, or else the chat's controls, [others] wide at least.
 * [first] gives way first, down to its own least. Past that a result gives
 * way, down to [floor]; the chat's controls don't. Returns both widths.
 */
internal fun aiHeaderSplit(room: Int, first: AiChips, result: AiChips?, others: Int, floor: Int): Pair<Int, Int> {
    val wanted = result?.least ?: others
    val kept = if (result == null) others else minOf(floor, wanted)
    val firstRoom = maxOf(room - wanted, minOf(first.least, room - kept)).coerceIn(0, first.full)
    if (result == null) {
        val firstView = first.view(firstRoom)
        return firstView to (room - firstView).coerceAtLeast(0)
    }
    // Neither always takes all it is offered, so each is offered what the other left.
    val firstView = first.view(room - result.view(room - firstRoom))
    return firstView to result.view(room - firstView)
}

/** How far to scroll to chip [index] of two, the second starting at [second]: to all of it, or else to its start. */
internal fun aiChipScroll(index: Int, second: Int, max: Int): Int = if (index == 0) 0 else minOf(second, max)
