package com.wasimaster.wmkeyboard.app

import androidx.compose.runtime.Composable
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.settings.SettingsDefaults
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.ui.stringResource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * "Tools on the right" (#1654), under Tool layout: Fixed size packs the
 * pinned tools against the toolbar's far end instead of beside the toolbox
 * button. Greyed out under Spread out and Scroll, which leave no free end to
 * pack against, with the way to Tool layout on a long press.
 */
@Composable
internal fun ToolbarToolsEndRow(repository: SettingsRepository, settings: LiveSettings, scope: CoroutineScope) {
    val fixedSize = settings.watch { !it.toolbarBehavior.greedy && !it.toolbarBehavior.scrollable }
    val reason = stringResource(R.string.appearance_toolbar_tools_right_needs_fixed)
    ToggleSetting(
        R.string.appearance_toolbar_tools_right_title,
        if (fixedSize) stringResource(R.string.appearance_toolbar_tools_right_subtitle) else reason,
        settings.watch { it.toolbarBehavior.toolsAtEnd },
        info = stringResource(R.string.appearance_toolbar_tools_right_info),
        enabled = fixedSize,
        disabledReason = rememberDisabledReason(reason, R.string.appearance_toolbar_fit_title),
        default = SettingsDefaults.toolbarBehavior.toolsAtEnd,
    ) { scope.launch { repository.setToolbarToolsAtEnd(it) } }
}
