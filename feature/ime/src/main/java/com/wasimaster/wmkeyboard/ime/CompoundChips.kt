package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.prediction.CompoundParts

/**
 * What the strip chip for [word] shows when that is only the part of a
 * hyphenated word being typed (#413), or null when the chip shows it whole.
 * Only for the strip the parts were worked out for: the same word offered
 * later as a next word is the whole word.
 */
fun KeyboardUiState.partShown(word: String): String? =
    stripOffers.parts?.takeIf { it.words === suggestions }?.labels?.get(word)

/**
 * What a tap on [word]'s strip chip types: the chip's own case ([chipCase]),
 * and for a chip that shows one part, in that part alone. The parts in front
 * of it are as they were typed, and a shift pressed for `pause` has nothing to
 * say about the `auto-` before it.
 */
fun KeyboardUiState.pickedText(word: String, cased: String = word): String {
    val part = partShown(word) ?: return chipCase(word, cased)
    return word.dropLast(part.length) + chipCase(part)
}

/**
 * Whether a hyphen right after the caret ([after]) joins the word before it to
 * what follows, so that a pick there must not put a space in between (#413).
 */
internal fun hyphenFollows(after: CharSequence?): Boolean = !after.isNullOrEmpty() && after[0] == COMPOUND_HYPHEN

/** These offers with [parts] as what the strip shows a part at a time; the same object when that changes nothing. */
internal fun StripOffers.withParts(parts: CompoundParts?): StripOffers =
    if (this.parts === parts) this else copy(parts = parts)
