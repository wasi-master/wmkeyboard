package com.wasimaster.wmkeyboard.core.settings

/**
 * The buttons beside the suggestions while the user has picked none: the
 * shipped ones, less any tool in [off].
 *
 * A tool the user picked shows even when it is turned off, since picking it
 * is asking for it (#1300). Nobody picked these, so with Emoji turned off its
 * button must not show (#1671).
 */
internal fun unpickedStripShortcuts(shipped: List<ToolbarTool>, off: Collection<ToolbarTool>): List<ToolbarTool> =
    shipped.filterNot { it in off }
