package com.wasimaster.wmkeyboard.core.theme

import kotlinx.serialization.Serializable

/**
 * How a key looks while a finger holds it, beyond the Pressed key colour
 * (#1855): a shape of its own, and a highlight left showing round that shape.
 * Null fields keep the key's own shape and draw no highlight.
 *
 * Travels in [FrostSpec.pressedKey], read through [pressedKeyLook] and written
 * through [withPressedKey].
 */
@Serializable
data class PressedKeySpec(
    /** The held key's shape, as a [KeyShapeKind] name; read through [shapeKind]. */
    val shape: String? = null,
    /**
     * The colour of the highlight, alpha honoured. It fills the key's resting
     * shape, and the held shape is drawn smaller inside it.
     */
    val highlight: Long? = null,
    /** How much of the highlight shows round the held shape; see [PRESSED_HIGHLIGHT_WIDTH_RANGE]. */
    val highlightWidthDp: Float = DEFAULT_PRESSED_HIGHLIGHT_WIDTH_DP,
) {
    /**
     * The held shape, or null for the key's own. A name from a later build is
     * the key's own too, and so is [KeyShapeKind.NONE]: a press always shows.
     */
    val shapeKind: KeyShapeKind?
        get() = keyShapeKindOrNull(shape)
}

/** What a highlight shows round the held shape until the slider moves, in dp. */
const val DEFAULT_PRESSED_HIGHLIGHT_WIDTH_DP = 3f

/** The highlight's width, in dp: past the top of this a narrow key has no room for its letter. */
val PRESSED_HIGHLIGHT_WIDTH_RANGE = 1f..6f

/** The theme's look for a held key, or null when a press only changes the colour. */
val ThemeSpec.pressedKeyLook: PressedKeySpec?
    get() = frost?.pressedKey?.takeIf { it.shapeKind != null || it.highlight != null }

/**
 * The theme with its held-key look changed by [change]. A look with neither a
 * shape nor a highlight is stored as no value, and a switched-off [FrostSpec]
 * that carried nothing else goes with it, so clearing both rows leaves the
 * theme as it was before.
 */
fun ThemeSpec.withPressedKey(change: (PressedKeySpec) -> PressedKeySpec): ThemeSpec {
    val current = frost
    val look = change(current?.pressedKey ?: PressedKeySpec()).takeIf { it.shape != null || it.highlight != null }
    if (current == null && look == null) return this
    val updated = (current ?: FrostSpec(enabled = false)).copy(pressedKey = look)
    return copy(frost = updated.takeUnless { it == FrostSpec(enabled = false) })
}
