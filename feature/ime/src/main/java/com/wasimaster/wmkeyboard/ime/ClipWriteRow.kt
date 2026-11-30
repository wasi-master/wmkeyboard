package com.wasimaster.wmkeyboard.ime

/**
 * Whether the clip being written (#1339) is in a row of its own (#1635), with
 * the strip left to the suggestions for it, rather than in the strip's place.
 *
 * As for the selection actions, that is only with no tool open: a row over an
 * open panel moves the whole keyboard (#414). The box holds the keys wherever
 * it is, so under a panel it stands in the strip's place, where it is with the
 * setting off, and is never off screen. A snippet's questions come first, as
 * they do there.
 */
val KeyboardUiState.clipWriteInOwnRow: Boolean
    get() = toolText.clipWrite != null && toolText.snippetAsk == null &&
        settings.rows.clipWriteOwnRow && panel == PanelMode.NONE

/**
 * The words over the keys. None while a clip has its own row (#1635): they
 * are the app's, and a pick of one would be typed there and learned.
 */
val KeyboardUiState.octopusHere: OctopusBoard
    get() = if (clipWriteInOwnRow) emptyMap() else octopus
