package com.wasimaster.wmkeyboard.app

import androidx.compose.runtime.Composable
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.settings.ToolbarBehavior
import com.wasimaster.wmkeyboard.core.settings.ToolbarPlacement
import com.wasimaster.wmkeyboard.core.ui.DisabledReason
import com.wasimaster.wmkeyboard.core.ui.stringResource

/** Why "Suggestion strip always visible" makes no difference; see [stripAtRestBlock]. */
internal enum class StripAtRestBlock {
    /** The strip never gives way to the tools here, so it is always visible already. */
    ALREADY_VISIBLE,

    /** "Suggestion strip" is off, so there is no strip to keep up. */
    STRIP_OFF,
}

/**
 * Why "Suggestion strip always visible" makes no difference with [toolbar]
 * (#413), or null where it does.
 *
 * It decides what rests in a row the tools and the words share, so it does
 * nothing once the tools have a row of their own, nor under On a swipe, which
 * always rests on the strip. The exception is "Hide the strip until there are
 * words": there it lets the first words offered for an empty field bring the
 * folded strip back. With the toolbar off none of these placements is on its
 * settings screen, so there is nothing to send anyone to.
 */
internal fun stripAtRestBlock(toolbar: ToolbarBehavior): StripAtRestBlock? {
    if (!toolbar.enabled) return null
    return when (toolbar.placement) {
        ToolbarPlacement.STRIP -> null
        ToolbarPlacement.ON_DEMAND_ROW, ToolbarPlacement.ON_SWIPE -> StripAtRestBlock.ALREADY_VISIBLE
        ToolbarPlacement.ALWAYS_ROW -> when {
            !toolbar.showStrip -> StripAtRestBlock.STRIP_OFF
            toolbar.stripOnlyWithWords -> null
            else -> StripAtRestBlock.ALREADY_VISIBLE
        }
    }
}

/** [block] as the greyed-out row says it, with the way to the setting behind it. */
@Composable
internal fun stripAtRestReason(block: StripAtRestBlock?): DisabledReason? = when (block) {
    null -> null
    StripAtRestBlock.ALREADY_VISIBLE -> rememberDisabledReason(
        stringResource(R.string.typing_suggestions_first_already),
        R.string.appearance_toolbar_placement_title,
    )
    StripAtRestBlock.STRIP_OFF -> rememberDisabledReason(
        stringResource(R.string.typing_suggestions_first_strip_off),
        R.string.appearance_toolbar_show_strip_title,
    )
}
