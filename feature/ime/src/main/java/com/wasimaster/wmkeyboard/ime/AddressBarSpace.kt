package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.regex.releasable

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

/**
 * Whether a picked or glided word's space waits for whatever comes next in
 * every field words are typed in (#1682), with "Wait for the next key before
 * a space" [on]: it goes in only when a letter, a digit or another word
 * follows, so a word that ends the text leaves no space behind it and a mark
 * typed next goes straight against the word. Text fields and address bars,
 * never a password box.
 */
internal fun spaceWaitsForNextKey(fieldKind: FieldKind, secureField: Boolean, on: Boolean): Boolean =
    on && !secureField && (fieldKind == FieldKind.TEXT || fieldKind == FieldKind.URI)

/** [spaceWaitsForNextKey] for the field and settings in [this]. */
internal fun KeyboardUiState.spaceWaitsHere(): Boolean =
    spaceWaitsForNextKey(fieldKind, secureField, settings.suggestionStrip.spaceWaitsForNextKey)

/** [pickSpaceWaitsInAddressBar] or [spaceWaitsForNextKey] for the field and settings in [this]. */
internal fun KeyboardUiState.pickSpaceWaitsHere(): Boolean =
    pickSpaceWaitsInAddressBar(fieldKind, secureField, settings.suggestionStrip.addressBarSpaceWaits) ||
        spaceWaitsHere()

/**
 * The address bar's text before the caret, [before], with the spaces between
 * its words taken out, for "Join words before a full stop in address bars"
 * (#679): "chrome web store" is "chromewebstore", so the full stop typed next
 * starts an address. Null unless the text is nothing but two or more words of
 * letters, digits and hyphens with single spaces between them (one space may
 * trail, the one a picked word left): a mark, a run of spaces or a single
 * word means it is something else, and is left as typed.
 */
internal fun addressWordsJoined(before: CharSequence): String? {
    val text = before.toString().removeSuffix(" ")
    if (!SPACED_ADDRESS_WORDS.matches(text)) return null
    return text.replace(" ", "")
}

// Compiled only when "Join words before a full stop in address bars" is on: a
// plain val would cost every typist about 66 KB, built with this file's class.
private val SPACED_ADDRESS_WORDS by releasable { Regex("[\\p{L}\\p{M}\\p{N}-]+(?: [\\p{L}\\p{M}\\p{N}-]+)+") }
