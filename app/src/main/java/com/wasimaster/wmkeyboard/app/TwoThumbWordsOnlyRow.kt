package com.wasimaster.wmkeyboard.app

import androidx.compose.runtime.Composable
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.settings.SettingsDefaults
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.ui.stringResource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * "Only known words", under the two-thumb word end: whether a word that ends
 * before its taps and swipes spell one goes in as the word they lead to
 * rather than as the letters so far.
 */
@Composable
internal fun TwoThumbWordsOnlyRow(repository: SettingsRepository, settings: LiveSettings, scope: CoroutineScope) {
    ToggleSetting(
        R.string.typing_two_thumb_words_only_title,
        stringResource(R.string.typing_two_thumb_words_only_subtitle),
        settings.watch { it.gesture.twoThumbWordsOnly },
        info = stringResource(R.string.typing_two_thumb_words_only_info),
        default = SettingsDefaults.gesture.twoThumbWordsOnly,
    ) { scope.launch { repository.setGestureTwoThumbWordsOnly(it) } }
}
