package com.wasimaster.wmkeyboard.core.theme

/**
 * The shape of the highlight under the entry a finger is on in a key's
 * long-press popup (Telegram 11089). Every shape slides from entry to entry
 * on the same spring and is drawn in the theme's Selected highlight colour;
 * only the outline differs.
 *
 * Travels as a name in [FrostSpec.popupHighlight], read through
 * [popupHighlightShape] and written through [withPopupHighlight].
 */
enum class PopupHighlight {
    /**
     * A fill in the popup's own shape, round on the default popup: the look
     * every theme had before the field existed, and what a theme without it
     * still gets.
     */
    CIRCLE,

    /** A fill with small rounded corners, whatever shape the popup has. */
    SQUARE,

    /**
     * An outline in the popup's own shape. The entry keeps the popup's
     * background, so its text stays in the popup text colour rather than the
     * Selected text one, which is picked to read on a fill.
     */
    BORDER,
    ;

    companion object {
        /** The shape [name] means; [CIRCLE] for null and for a name from a later build. */
        fun of(name: String?): PopupHighlight =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: CIRCLE
    }
}

/** The theme's long-press highlight shape; [PopupHighlight.CIRCLE] unless it names another. */
val ThemeSpec.popupHighlightShape: PopupHighlight
    get() = PopupHighlight.of(frost?.popupHighlight)

/**
 * The theme with [shape] as its long-press highlight. The default is stored as
 * no value, and a switched-off [FrostSpec] that carried nothing else goes with
 * it, so picking Circle again leaves the theme as it was before.
 */
fun ThemeSpec.withPopupHighlight(shape: PopupHighlight): ThemeSpec {
    val name = shape.name.takeUnless { shape == PopupHighlight.CIRCLE }
    val current = frost
    if (current == null && name == null) return this
    val updated = (current ?: FrostSpec(enabled = false)).copy(popupHighlight = name)
    return copy(frost = updated.takeUnless { it == FrostSpec(enabled = false) })
}
