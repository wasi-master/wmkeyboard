package com.wasimaster.wmkeyboard.ime.ui

import com.wasimaster.wmkeyboard.core.settings.ToolbarBehavior

/**
 * Whether the pinned tools stand at the toolbar's far end (#1654): "Tools on
 * the right" with Tool layout at Fixed size. Spread out fills the width and
 * Scroll runs past it, so neither has a free end to pack against.
 */
internal fun packedToolsAtEnd(behavior: ToolbarBehavior): Boolean =
    behavior.toolsAtEnd && !behavior.greedy && !behavior.scrollable

/**
 * Which screen edge the packed toolbar's tools hug: true for the right.
 *
 * The toolbox button and the way back stand at the bar's start, the left
 * unless the bar runs right to left ([barRtl]). The tools hug them there, or
 * the other edge when [atEnd], in their usual order either way. So Right is
 * the far end from the toolbox button, and in a bar mirrored for a
 * right-to-left script that is the left.
 *
 * The direction the tools' own row reads in can differ from the bar's (the
 * toolbar's mirroring and the strip's word side are separate switches). It
 * changes their order, never the edge they hug, which follows the toolbox
 * button.
 */
internal fun packedToolsHugRight(barRtl: Boolean, atEnd: Boolean): Boolean = barRtl != atEnd
