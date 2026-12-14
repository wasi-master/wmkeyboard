package com.wasimaster.wmkeyboard.app

import androidx.compose.runtime.Composable
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.settings.SettingsDefaults
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.ui.stringResource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * "Space before a glided word" (Telegram 14937), under Space after a glided
 * word: off, a glided word goes straight against whatever is in front of the
 * caret, such as the inside of a `**` pair a snippet left the caret in. Kept
 * out of the glide screen's body, which is past its length budget.
 */
@Composable
internal fun GlideLeadingSpaceRow(repository: SettingsRepository, settings: LiveSettings, scope: CoroutineScope) {
    ToggleSetting(
        R.string.typing_space_before_glide_title,
        stringResource(R.string.typing_space_before_glide_subtitle),
        settings.watch { it.gesture.autoSpaceBeforeGlide },
        info = stringResource(R.string.typing_space_before_glide_info),
        default = SettingsDefaults.gesture.autoSpaceBeforeGlide,
    ) { scope.launch { repository.setGestureAutoSpaceBefore(it) } }
}
