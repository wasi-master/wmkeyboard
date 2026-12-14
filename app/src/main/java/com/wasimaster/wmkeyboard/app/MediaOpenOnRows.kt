package com.wasimaster.wmkeyboard.app

import androidx.compose.runtime.Composable
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.settings.MediaOpenOn
import com.wasimaster.wmkeyboard.core.settings.SettingsDefaults
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.ui.DisabledReason
import com.wasimaster.wmkeyboard.core.ui.stringResource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * What the GIF and sticker panels open on (#1660, #1661), and whether the last
 * search comes before it (#906). The two pages share both rows.
 */
internal fun SettingsGroupScope.mediaOpenOnRows(
    repository: SettingsRepository,
    settings: LiveSettings,
    scope: CoroutineScope,
) {
    item(level = SettingLevel.ADVANCED) {
        ChoiceSetting(
            title = R.string.tooldetail_media_open_on_title,
            subtitle = stringResource(R.string.tooldetail_media_open_on_subtitle),
            info = stringResource(R.string.tooldetail_media_open_on_info),
            options = listOf(
                MediaOpenOn.TRENDING to stringResource(R.string.tooldetail_media_open_on_trending),
                MediaOpenOn.RECENT_GIFS to stringResource(R.string.tooldetail_media_open_on_recent),
                MediaOpenOn.NOTHING to stringResource(R.string.tooldetail_media_open_on_nothing),
            ),
            selected = settings.watch { it.gif.openOn },
            default = SettingsDefaults.gif.openOn,
            detail = { choice -> ChoiceDetail(stringResource(openOnDescRes(choice))) },
        ) { scope.launch { repository.setMediaOpenOn(it) } }
    }
    item(level = SettingLevel.ADVANCED) { RememberSearchRow(repository, settings, scope) }
}

/** Greyed out while the panels always open on the recent GIFs; what was picked here stays stored. */
@Composable
private fun RememberSearchRow(repository: SettingsRepository, settings: LiveSettings, scope: CoroutineScope) {
    val used = settings.watch { it.gif.openOn != MediaOpenOn.RECENT_GIFS }
    val unused = stringResource(R.string.tooldetail_media_remember_search_unused)
    ToggleSetting(
        R.string.tooldetail_media_remember_search_title,
        if (used) stringResource(R.string.tooldetail_media_remember_search_subtitle) else unused,
        settings.watch { it.gif.rememberSearch },
        info = stringResource(R.string.tooldetail_media_remember_search_info),
        enabled = used,
        disabledReason = DisabledReason(unused),
        default = SettingsDefaults.gif.rememberSearch,
    ) { scope.launch { repository.setMediaRememberSearch(it) } }
}

private fun openOnDescRes(choice: MediaOpenOn): Int = when (choice) {
    MediaOpenOn.TRENDING -> R.string.tooldetail_media_open_on_trending_desc
    MediaOpenOn.RECENT_GIFS -> R.string.tooldetail_media_open_on_recent_desc
    MediaOpenOn.NOTHING -> R.string.tooldetail_media_open_on_nothing_desc
}
