package com.wasimaster.wmkeyboard.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.theme.KeyShapeKind
import com.wasimaster.wmkeyboard.core.ui.stringResource

/**
 * The theme editor's Shape while pressed row (#1855): the shape a key takes
 * under a finger, picked from the same grid as Key shape, or the key's own.
 * [selected] null is the key's own, [keyShape]. Its own file so the editor's
 * body only gains the call.
 */
@Composable
internal fun PressedKeyShapeRow(
    selected: KeyShapeKind?,
    keyShape: KeyShapeKind,
    radiusDp: Int,
    onChange: (KeyShapeKind?) -> Unit,
) {
    var pickerOpen by rememberSaveable { mutableStateOf(false) }
    WmRow(
        title = stringResource(R.string.theme_pressed_key_shape_title),
        icon = SettingsRowIcons[R.string.theme_pressed_key_shape_title],
        subtitle = if (selected == null) {
            stringResource(R.string.theme_pressed_key_shape_same)
        } else {
            keyShapeName(selected)
        },
        trailing = {
            KeyShapeSwatch(
                kind = selected ?: keyShape,
                radiusDp = radiusDp,
                color = MaterialTheme.colorScheme.primary,
            )
        },
        onClick = { pickerOpen = true },
    )
    if (pickerOpen) {
        KeyShapePickerDialog(
            selected = selected,
            radiusDp = radiusDp,
            onPick = { kind ->
                onChange(kind)
                pickerOpen = false
            },
            onDismiss = { pickerOpen = false },
            title = R.string.theme_pressed_key_shape_title,
            onAuto = {
                onChange(null)
                pickerOpen = false
            },
            autoLabel = R.string.theme_pressed_key_shape_same,
        )
    }
}
