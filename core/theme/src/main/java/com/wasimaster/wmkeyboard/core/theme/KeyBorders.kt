package com.wasimaster.wmkeyboard.core.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import kotlin.math.max
import kotlin.math.min

/** The least contrast a label on the bare board keeps, the threshold for large text. */
private const val BARE_LABEL_CONTRAST = 3f

private const val SOLID_BLACK = 0xFF000000L

/** How far a pressed key goes toward its label where the theme names no colour for it. */
private const val PRESSED_BLEND = 0.25f

/**
 * The theme with no key borders: every key at rest is its label on the board.
 * What the "Key borders" setting draws while it is off (#356).
 *
 * A theme that has no key shape of its own comes back as it is, single keys it
 * gave a face included, since that is already the look its author chose. Any
 * other theme loses the single keys' faces with the rest. A picture shown only
 * on the keys goes back to the board, or there would be no picture at all.
 *
 * The label colours stay as they are here. [bareLabels] has the ones to draw.
 */
fun ThemeSpec.withoutKeyFaces(): ThemeSpec {
    if (keyShape == KeyShapeKind.NONE) return this
    val board = if (pictureOnKeys) withPictureOnKeys(false) else this
    return board.copy(
        keyShape = KeyShapeKind.NONE,
        keyOverrides = board.keyOverrides.mapValues { (_, override) -> override.withoutFace(board) },
    )
}

/**
 * [withoutKeyFaces] with the label colours written into the theme too, for
 * what draws a [ThemeSpec] directly: the preview cards, and a theme file that
 * carries the settings with it.
 */
fun ThemeSpec.withBareKeys(): ThemeSpec {
    if (keyShape == KeyShapeKind.NONE) return this
    val bare = withoutKeyFaces()
    val labels = bare.bareLabels()
    val modifierInk = bare.modifierKeyText ?: bare.keyText
    if (labels.key == bare.keyText && labels.modifierKey == modifierInk && labels.hint == bare.hintText) return bare
    return bare.copy(
        keyText = labels.key,
        modifierKeyText = labels.modifierKey,
        // These two fall back to the label colours, and sit on fills of their own.
        chipText = bare.chipText ?: modifierInk,
        popupText = bare.popupText ?: bare.keyText,
        hintText = labels.hint,
        // So does a pressed key, whose face the old labels were picked to read on.
        pressedKeyBackground = bare.pressedKeyBackground ?: bare.derivedPressedKey(),
        pressedKeyText = bare.pressedKeyText ?: bare.keyText,
        pressedModifierKeyText = bare.pressedModifierKeyText ?: modifierInk,
        pressedEnterKeyText = bare.pressedEnterKeyText ?: modifierInk,
    )
}

/** The pressed face the keyboard works out for a theme that names none. */
private fun ThemeSpec.derivedPressedKey(): Long =
    lerp(Color(keyBackground.toInt()), Color(keyText.toInt()), PRESSED_BLEND).toArgb().toLong() and 0xFFFFFFFFL

/** Label colours for keys that sit on the bare board; see [bareLabels]. */
data class BareLabels(val key: Long, val modifierKey: Long, val hint: Long?)

/**
 * The colours the labels take once their keys have no face. The theme picked
 * them to read on the keys, and dark ink on cream keys over a black board
 * would vanish with the keys. Each keeps its own colour while that reads on
 * the board, then takes the colour of the text the theme puts on the board,
 * and black or white when neither does. A hint colour that does not read is
 * dropped, which leaves the faded label.
 *
 * Over a background picture the suggestions' colour goes first.
 */
fun ThemeSpec.bareLabels(): BareLabels {
    val grounds = boardGrounds()
    val onBoard = listOfNotNull(suggestionText, secondaryText)
    // Nothing here knows the picture's colours, but whoever made the theme did
    // when they picked a colour for the suggestions, which lie right on it.
    val onPicture = suggestionText.takeIf { backgroundImage != null && suggestionBarBackground == null }
    if (onPicture != null) return BareLabels(key = onPicture, modifierKey = onPicture, hint = null)
    fun legible(own: Long): Long = (listOf(own) + onBoard).firstOrNull { readsOn(it, grounds) }
        ?: listOf(0xFFFFFFFFL, SOLID_BLACK).maxBy { ink -> grounds.minOf { contrast(ink, it) } }
    return BareLabels(
        key = legible(keyText),
        modifierKey = legible(modifierKeyText ?: keyText),
        hint = hintText?.takeIf { readsOn(it, grounds) },
    )
}

/** What lies under a bare label: the gradient's colours, or the board's one. */
private fun ThemeSpec.boardGrounds(): List<Long> =
    boardGradient?.colors?.takeIf { it.isNotEmpty() } ?: listOf(boardBackground)

/** This single-key style with nothing left that draws a face for the key at rest. */
private fun KeyOverride.withoutFace(theme: ThemeSpec): KeyOverride {
    // Picked to read on the face that is going.
    val hadFace = background != null || gradient != null || texture != null
    val grounds = theme.boardGrounds()
    fun kept(ink: Long?): Long? = ink?.takeIf { !hadFace && readsOn(it, grounds) }
    return copy(
        background = null,
        pressedBackground = null,
        text = kept(text),
        pressedText = null,
        hint = kept(hint),
        border = null,
        texture = null,
        pressedTexture = null,
        shape = null,
        gradient = null,
        glow = null,
        glowSpill = null,
        glass = null,
    )
}

private fun readsOn(ink: Long, grounds: List<Long>): Boolean = grounds.all { contrast(ink, it) >= BARE_LABEL_CONTRAST }

/** WCAG contrast of [ink] on [ground], the ground taken as solid and the ink as it blends into it. */
private fun contrast(ink: Long, ground: Long): Float {
    val under = Color((ground or SOLID_BLACK).toInt())
    val a = Color(ink.toInt()).compositeOver(under).luminance() + 0.05f
    val b = under.luminance() + 0.05f
    return max(a, b) / min(a, b)
}
