package com.wasimaster.wmkeyboard.ime

/**
 * Whether a word picked in a field of [fieldKind] holds its space back for
 * whatever comes next (#679), with "Space after a pick in address bars waits"
 * [on]. Only in a browser's address bar, which is a search box and an address
 * box at once: a space typed straight after `chrome` is right for a search and
 * wrong for `chrome.google.com`, and only the next key says which it is. A
 * letter, a digit or another pick types the space first (the service's
 * deferred word space); a full stop or any other mark, a space, Enter or the
 * caret moving drops it. Never in a password box.
 */
internal fun pickSpaceWaitsInAddressBar(fieldKind: FieldKind, secureField: Boolean, on: Boolean): Boolean =
    on && fieldKind == FieldKind.URI && !secureField

/** [pickSpaceWaitsInAddressBar] for the field and settings in [this]. */
internal fun KeyboardUiState.pickSpaceWaitsHere(): Boolean =
    pickSpaceWaitsInAddressBar(fieldKind, secureField, settings.suggestionStrip.addressBarSpaceWaits)
