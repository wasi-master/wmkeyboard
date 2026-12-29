package com.wasimaster.wmkeyboard.core.layout

/**
 * This key without the symbols on its press and hold, for "No symbols on press
 * and hold": `@` goes from the a, and `á` and `à` stay.
 *
 * Only a key that types letters is changed, so the comma, the full stop and
 * the symbols pages keep what they hold. A digit is not a symbol here: Top row
 * press and hold decides about those. Combining marks and the joiners stay
 * too, since a script that holds them on its letters spells with them.
 */
fun Key.withoutHoldSymbols(): Key {
    if (action != KeyAction.Text || longPress.none(::isHoldSymbol)) return this
    val typed = output ?: label
    if (typed.isEmpty() || !typed.codePoints().allMatch(Character::isLetter)) return this
    return copy(longPress = longPress.filterNot(::isHoldSymbol))
}

/** Whether a popup entry is nothing but punctuation and symbols. */
internal fun isHoldSymbol(entry: String): Boolean =
    entry.isNotEmpty() && entry.codePoints().allMatch { Character.getType(it).toByte() in SymbolTypes }

private val SymbolTypes: Set<Byte> = setOf(
    Character.CONNECTOR_PUNCTUATION,
    Character.DASH_PUNCTUATION,
    Character.START_PUNCTUATION,
    Character.END_PUNCTUATION,
    Character.INITIAL_QUOTE_PUNCTUATION,
    Character.FINAL_QUOTE_PUNCTUATION,
    Character.OTHER_PUNCTUATION,
    Character.MATH_SYMBOL,
    Character.CURRENCY_SYMBOL,
    Character.MODIFIER_SYMBOL,
    Character.OTHER_SYMBOL,
)
