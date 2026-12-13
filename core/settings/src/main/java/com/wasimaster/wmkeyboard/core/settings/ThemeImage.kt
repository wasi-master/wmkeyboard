package com.wasimaster.wmkeyboard.core.settings

import com.wasimaster.wmkeyboard.core.theme.BeforeImage
import com.wasimaster.wmkeyboard.core.theme.FrostSpec
import com.wasimaster.wmkeyboard.core.theme.PhotoAttribution
import com.wasimaster.wmkeyboard.core.theme.ThemeSpec
import com.wasimaster.wmkeyboard.core.theme.pictureOnKeys
import com.wasimaster.wmkeyboard.core.theme.withKeyPicture
import com.wasimaster.wmkeyboard.core.theme.withPictureOnKeys

/*
 * Putting a background image on a theme and taking it off again. One place
 * for each, because the theme editor and the photo screens both do both, and
 * they had drifted: removing the image from the dialog left the picture on
 * the keys switched on, over keys with nothing to show (#1631).
 */

private const val OPAQUE = 0xFF

private fun Long.alpha(): Int = ((this ushr 24) and 0xFFL).toInt()

private fun Long.withAlpha(alpha: Int): Long =
    (this and 0x00FFFFFFL) or (alpha.coerceIn(0, OPAQUE).toLong() shl 24)

/**
 * The theme with the picture at [path] behind its keys, and [credit] for it.
 *
 * The board goes see-through, so the picture shows at full strength, and keys
 * that are opaque are lowered to [keyOpacity]: they cover most of a keyboard,
 * so a photo behind them is barely seen and choosing one feels like it did
 * nothing. What they were is kept in [FrostSpec.beforeImage] for
 * [withoutBackgroundImage]; picking a second image over the first keeps what
 * was there before the first.
 *
 * With the picture on the keys, only the picture changes. The board is the
 * colour of the gaps there, with no picture under it, so see-through gaps
 * showed the app behind the keyboard. Keys with a picture of their own are
 * different: there the board is what shows this one, so a solid board is
 * cleared for it as usual, or the new picture sat unseen under it (#1817).
 */
fun ThemeSpec.withBackgroundImage(path: String, credit: PhotoAttribution?, keyOpacity: Float): ThemeSpec {
    if (pictureOnKeys) {
        val swapped = withOnlyImage(path, credit)
        return if (frost?.keyPicture != null) swapped.withBoardClearedForPhoto() else swapped
    }
    val replaces = backgroundImage != null
    val kept = frost?.beforeImage?.takeIf { replaces }
    val key = keyBackground.softenedForPhoto(keyOpacity)
    val modifierKey = modifierKeyBackground.softenedForPhoto(keyOpacity)
    val before = BeforeImage(
        // An image put there by a build that kept nothing has already cleared
        // the board; opaque is what removing it has always given back.
        boardAlpha = kept?.boardAlpha ?: if (replaces) OPAQUE else boardBackground.alpha(),
        keyAlpha = key.alpha().takeIf { key != keyBackground } ?: kept?.keyAlpha,
        modifierKeyAlpha = modifierKey.alpha().takeIf { modifierKey != modifierKeyBackground } ?: kept?.modifierKeyAlpha,
    )
    return copy(
        backgroundImage = path,
        backgroundPhoto = credit,
        boardBackground = boardBackground.withAlpha(0),
        keyBackground = key,
        modifierKeyBackground = modifierKey,
        frost = (frost ?: FrostSpec(enabled = false)).copy(beforeImage = before),
    )
}

/**
 * The picture and its credit, and nothing else. It is not in
 * [withBackgroundImage] because a copy passes every field of [ThemeSpec], and
 * with two of them that method needed 332 registers, more than ART's fast
 * interpreter has room for.
 */
private fun ThemeSpec.withOnlyImage(path: String, credit: PhotoAttribution?): ThemeSpec =
    copy(backgroundImage = path, backgroundPhoto = credit)

/** A solid board made see-through; one that is already a tint stays. On its own for the same reason as [withOnlyImage]. */
private fun ThemeSpec.withBoardClearedForPhoto(): ThemeSpec =
    copy(boardBackground = boardBackground.softenedForPhoto(0f))

/**
 * [withBackgroundImage] for a picture that has just been picked, all in one
 * change, so that it undoes as one. [animated] says whether it plays, which
 * takes its blur off, as the two exclude each other. Null leaves both alone.
 *
 * With [onKeys] the picture goes on the keys as well (#1396). That comes last,
 * so the keys take the blur it ends up with. A theme that has its picture
 * there already keeps its glass, which putting it there again would reset.
 * A picture the keys had of their own gives way to it: it stayed on them, and
 * the one just picked was nowhere to be seen (#1817).
 */
fun ThemeSpec.withPickedImage(
    path: String,
    credit: PhotoAttribution?,
    keyOpacity: Float,
    animated: Boolean? = null,
    onKeys: Boolean = false,
): ThemeSpec {
    val picked = withBackgroundImage(path, credit, keyOpacity)
    val played = if (animated == null) picked else picked.withImagePlaying(animated)
    if (!onKeys) return played
    val freed = if (played.frost?.keyPicture != null) played.withKeyPicture(null) else played
    return if (freed.pictureOnKeys) freed else freed.withPictureOnKeys(true)
}

/** On its own for the same reason as [withOnlyImage]. */
private fun ThemeSpec.withImagePlaying(animated: Boolean): ThemeSpec =
    copy(backgroundAnimated = animated, backgroundImageBlur = if (animated) 0f else backgroundImageBlur)

/**
 * The theme without its background image, or without its [landscape] one, and
 * without the credit for it.
 *
 * Losing the portrait image also takes the picture off the keys, which would
 * stay see-through with nothing to show through them, and puts the opacities
 * that picking it changed back where they still are as it left them. A
 * see-through board with nothing kept for it goes opaque, so a theme never
 * ends up with no board.
 */
fun ThemeSpec.withoutBackgroundImage(landscape: Boolean): ThemeSpec {
    val removed = if (landscape) {
        copy(backgroundImageLandscape = null, backgroundPhotoLandscape = null)
    } else {
        copy(backgroundImage = null, backgroundPhoto = null)
    }
    val cut = removed.frost?.cutout == true
    // The landscape image changed nothing when it was picked.
    if (removed.backgroundImage != null || (landscape && !cut)) return removed
    val uncut = if (cut) removed.withPictureOnKeys(false) else removed
    val before = uncut.frost?.beforeImage
    fun Long.hardened(softenedTo: Int?): Long =
        if (softenedTo != null && alpha() == softenedTo) withAlpha(OPAQUE) else this
    return uncut.copy(
        boardBackground = with(uncut.boardBackground) {
            if (alpha() == 0) withAlpha(before?.boardAlpha ?: OPAQUE) else this
        },
        keyBackground = uncut.keyBackground.hardened(before?.keyAlpha),
        modifierKeyBackground = uncut.modifierKeyBackground.hardened(before?.modifierKeyAlpha),
        // Back to no glass at all where it was only there to keep the opacities.
        frost = uncut.frost?.copy(beforeImage = null)?.takeUnless { it == FrostSpec(enabled = false) },
    )
}
