package com.wasimaster.wmkeyboard.app

import androidx.compose.runtime.Composable
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.settings.SettingsDefaults
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.ui.stringResource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * "End Pinyin words at the pause", under the two-thumb word end: whether the
 * all-thumbs-up or last-thumb pause ends a word on the Pinyin layouts too,
 * where by default it leaves the reading open.
 */
@Composable
internal fun TwoThumbPinyinPauseRow(repository: SettingsRepository, settings: LiveSettings, scope: CoroutineScope) {
    ToggleSetting(
        R.string.typing_two_thumb_pinyin_pause_title,
        stringResource(R.string.typing_two_thumb_pinyin_pause_subtitle),
        settings.watch { it.gesture.twoThumbPausePinyin },
        info = stringResource(R.string.typing_two_thumb_pinyin_pause_info),
        default = SettingsDefaults.gesture.twoThumbPausePinyin,
    ) { scope.launch { repository.setGestureTwoThumbPausePinyin(it) } }
}
