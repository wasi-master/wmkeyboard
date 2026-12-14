package com.wasimaster.wmkeyboard.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.settings.SettingsDefaults
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.ui.stringResource
import kotlinx.coroutines.launch

/**
 * Also in incognito (#1099), under More line options while Read clips too is
 * picked: the note-line chip reads clips in incognito too. Its own composable
 * so the smart chips list grows by one call.
 */
@Composable
internal fun NoteLineClipsIncognitoSetting(repository: SettingsRepository, settings: LiveSettings) {
    val scope = rememberCoroutineScope()
    ToggleSetting(
        R.string.typing_smart_note_line_clips_incognito_title,
        stringResource(R.string.typing_smart_note_line_clips_incognito_subtitle),
        settings.watch { it.smartChips.noteLineClipsInIncognito },
        info = stringResource(R.string.typing_smart_note_line_clips_incognito_info),
        default = SettingsDefaults.smartChips.noteLineClipsInIncognito,
    ) { scope.launch { repository.setSmartChipNoteLineClipsInIncognito(it) } }
}
