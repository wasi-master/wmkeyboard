package com.wasimaster.wmkeyboard.app

import androidx.compose.runtime.Composable
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.theme.PopupHighlight
import com.wasimaster.wmkeyboard.core.ui.stringResource

/**
 * The theme editor's Highlight shape row (Telegram 11089): circle, square or
 * border for the entry a finger is on in the long-press popup. Its own file so
 * the editor's body only gains the call.
 */
@Composable
internal fun PopupHighlightShapeRow(selected: PopupHighlight, onChange: (PopupHighlight) -> Unit) {
    ChoiceSetting(
        title = R.string.theme_popup_highlight_shape_title,
        info = stringResource(R.string.theme_popup_highlight_shape_info),
        options = listOf(
            PopupHighlight.CIRCLE to stringResource(R.string.theme_popup_highlight_shape_circle),
            PopupHighlight.SQUARE to stringResource(R.string.theme_popup_highlight_shape_square),
            PopupHighlight.BORDER to stringResource(R.string.theme_popup_highlight_shape_border),
        ),
        selected = selected,
        default = PopupHighlight.CIRCLE,
        onChange = onChange,
    )
}
