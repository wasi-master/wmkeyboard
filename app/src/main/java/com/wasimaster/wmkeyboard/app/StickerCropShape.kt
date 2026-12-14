package com.wasimaster.wmkeyboard.app

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.media.gallery.edit.CropAspect
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.ime.R as ImeR

/**
 * The shapes the sticker editor's crop frame can be held to (#1657), named as
 * the gallery's photo editor names them. Not all of that editor's: a sticker
 * is sent square or in its own shape, not as a 16:9 photo.
 */
@Composable
internal fun CropShapeChoice(shape: CropAspect, modifier: Modifier = Modifier, onPick: (CropAspect) -> Unit) {
    ChoiceControl(
        options = listOf(
            CropAspect.FREE to stringResource(ImeR.string.ime_gallery_aspect_free),
            CropAspect.ORIGINAL to stringResource(ImeR.string.ime_gallery_aspect_original),
            CropAspect.SQUARE to stringResource(ImeR.string.ime_gallery_aspect_square),
        ),
        selected = shape,
        modifier = modifier,
        label = stringResource(R.string.import_sticker_editor_shape_label),
        onChange = onPick,
    )
}
