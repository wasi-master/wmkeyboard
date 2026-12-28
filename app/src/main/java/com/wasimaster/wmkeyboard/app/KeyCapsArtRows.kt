package com.wasimaster.wmkeyboard.app

import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.core.util.AppToast as Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.core.theme.PictureKeysPreset
import com.wasimaster.wmkeyboard.core.theme.ThemeSpec
import com.wasimaster.wmkeyboard.core.theme.withPictureKeyToggled
import com.wasimaster.wmkeyboard.core.theme.withKeyPicture
import com.wasimaster.wmkeyboard.core.theme.withPictureKeys
import com.wasimaster.wmkeyboard.core.theme.withPicturesSwapped
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * The rows of the theme editor's Key caps art that go with Picture on the
 * keys (#1675): which keys show the picture, and a picture of their own.
 * Here rather than in ThemeScreens, whose editor composable is near the size
 * ART runs well: it calls each row in one line.
 */

/**
 * Which keys show the picture while it is on the keys: the choice so far,
 * and a sheet to pick them by tapping the keyboard itself. [update] is the
 * editor's write, one undo step per change.
 */
@Composable
internal fun PictureKeysRow(
    settings: LiveSettings,
    theme: ThemeSpec,
    update: ((ThemeSpec) -> ThemeSpec) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    WmRow(
        title = stringResource(R.string.theme_picture_keys_title),
        subtitle = stringResource(pictureKeysLabel(PictureKeysPreset.of(theme.frost?.pictureKeys))),
        icon = SettingsRowIcons[R.string.theme_picture_keys_title],
        highlightKey = R.string.theme_picture_keys_title,
        onClick = { open = true },
    )
    if (open) PictureKeysSheet(settings, theme, update) { open = false }
}

/** What the row says the keys are: a preset's name, or the keys picked one by one. */
@StringRes
private fun pictureKeysLabel(preset: PictureKeysPreset?): Int = when (preset) {
    PictureKeysPreset.ALL -> R.string.theme_picture_keys_all
    PictureKeysPreset.LETTERS -> R.string.theme_picture_keys_letters
    PictureKeysPreset.NONE -> R.string.theme_picture_keys_none
    null -> R.string.theme_picture_keys_picked
}

/**
 * The keyboard in the theme, where a tap on a key puts the picture on it or
 * takes it off, with the presets over it. The theme editor's own picking
 * (#265) works the same way, through a [PreviewPicker]; this one writes the
 * picked keys instead of opening a key's style. Each tap reads the theme as
 * stored when it lands, so quick taps never undo one another.
 */
@Composable
private fun PictureKeysSheet(
    settings: LiveSettings,
    theme: ThemeSpec,
    update: ((ThemeSpec) -> ThemeSpec) -> Unit,
    onDismiss: () -> Unit,
) {
    val sandbox = remember { mutableStateOf(ThemePreviewSandbox()) }
    val write by rememberUpdatedState(update)
    val picker = remember {
        PreviewPicker(
            onKey = { pick ->
                write { t -> t.withPictureKeys(withPictureKeyToggled(t.frost?.pictureKeys, pick.ids, pick.surface)) }
            },
            onToolbar = {},
            onStrip = {},
        )
    }
    val preset = PictureKeysPreset.of(theme.frost?.pictureKeys)
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(modifier = Modifier.padding(vertical = 16.dp)) {
                Text(
                    stringResource(R.string.theme_picture_keys_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
                Text(
                    stringResource(R.string.theme_picture_keys_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp),
                )
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (choice in PictureKeysPreset.entries) {
                        FilterChip(
                            selected = choice == preset,
                            onClick = { write { t -> t.withPictureKeys(choice.keys) } },
                            label = { Text(stringResource(pictureKeysLabel(choice))) },
                        )
                    }
                }
                ThemeKeyboardPreview(
                    settings = settings.watch { it },
                    theme = theme,
                    sandbox = sandbox,
                    miniature = true,
                    picker = picker,
                    keepKeyBorders = true,
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_done)) }
                }
            }
        }
    }
}

/**
 * A picture of the keys' own while the picture is on them (#1675): the keys
 * show it and the board keeps the theme picture. Unset, the keys show the
 * theme picture, as they always did. A file it replaces is left for the
 * theme-images sweep rather than deleted here, so that undo can still bring
 * it back.
 */
@Composable
internal fun KeyPictureRow(theme: ThemeSpec, update: ((ThemeSpec) -> ThemeSpec) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val write by rememberUpdatedState(update)
    val themeId = theme.id
    val path = theme.frost?.keyPicture
    val picker = rememberLauncherForActivityResult(PickPicture()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val stored = withContext(Dispatchers.IO) {
                importScaledThemeImage(
                    context = context,
                    uri = uri,
                    maxPx = KEY_PICTURE_IMPORT_PX,
                    fileName = "${themeId}_keypic_${System.currentTimeMillis()}.img",
                )
            }
            if (stored == null) {
                Toast.makeText(context, R.string.theme_key_picture_failed, Toast.LENGTH_LONG).show()
            } else {
                write { t -> t.withKeyPicture(stored) }
            }
        }
    }
    fun choose() = picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    var asking by rememberSaveable { mutableStateOf(false) }
    WmRow(
        title = stringResource(R.string.theme_key_picture_title),
        subtitle = stringResource(if (path == null) R.string.theme_key_picture_none else R.string.theme_key_picture_set),
        leading = { ImageThumb(path) },
        // Board and keys trade pictures in one press (#1912).
        trailing = {
            if (path != null && theme.backgroundImage != null) {
                TextButton(onClick = { write { t -> t.withPicturesSwapped() } }) {
                    Text(stringResource(R.string.theme_key_picture_swap))
                }
            }
        },
        highlightKey = R.string.theme_key_picture_title,
        onClick = { if (path == null) choose() else asking = true },
    )
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(R.string.theme_key_picture_title)) },
            confirmButton = {
                TextButton(onClick = {
                    asking = false
                    choose()
                }) { Text(stringResource(R.string.theme_key_picture_change)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    asking = false
                    write { t -> t.withKeyPicture(null) }
                }) { Text(stringResource(CommonR.string.common_remove)) }
            },
        )
    }
}

/**
 * Longest edge the keys' own picture is stored at. Its pieces are cut across
 * the whole board, so it is kept near a board's size, not a key texture's.
 */
private const val KEY_PICTURE_IMPORT_PX = 1600
