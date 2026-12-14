package com.wasimaster.wmkeyboard.app

import androidx.compose.runtime.Composable
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.settings.SettingsDefaults
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.settings.StickerSuggestDelayRange
import com.wasimaster.wmkeyboard.core.ui.stringResource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** The delay slider's step, in ms: finer than anybody can tell apart in a pause. */
private const val DELAY_STEP_MS = 100

/**
 * When the stickers offered while typing come up, and whether the row they
 * come up in keeps its height (#1626). Apart from the rows about the user's
 * own stickers because dynamic stickers and emoji mixes use both: [waits] is
 * whether anything is offered while typing, [tray] whether any of it opens as
 * the tray.
 */
internal fun SettingsGroupScope.stickerTimingRows(
    repository: SettingsRepository,
    settings: LiveSettings,
    scope: CoroutineScope,
    waits: Boolean,
    tray: Boolean,
) {
    item(visible = waits, level = SettingLevel.ADVANCED) { StickerDelayRow(repository, settings, scope) }
    item(visible = tray, level = SettingLevel.ADVANCED) {
        ToggleSetting(
            R.string.tooldetail_sticker_suggest_steady_title,
            stringResource(R.string.tooldetail_sticker_suggest_steady_subtitle),
            settings.watch { it.gif.stickerSuggestSteady },
            default = SettingsDefaults.gif.stickerSuggestSteady,
            info = stringResource(R.string.tooldetail_sticker_suggest_steady_info),
        ) { scope.launch { repository.setStickerSuggestSteady(it) } }
    }
}

@Composable
private fun StickerDelayRow(repository: SettingsRepository, settings: LiveSettings, scope: CoroutineScope) {
    // The readout is a plain lambda, so its strings are resolved here.
    val automatic = stringResource(R.string.tooldetail_sticker_suggest_delay_auto)
    val format = stringResource(R.string.tooldetail_sticker_suggest_delay_ms)
    SliderSetting(
        R.string.tooldetail_sticker_suggest_delay_title,
        subtitle = stringResource(R.string.tooldetail_sticker_suggest_delay_subtitle),
        value = settings.watch { it.gif.stickerSuggestDelayMs }.toFloat(),
        range = StickerSuggestDelayRange.first.toFloat()..StickerSuggestDelayRange.last.toFloat(),
        display = { value -> stepped(value).let { if (it == 0) automatic else format.format(it) } },
        info = stringResource(R.string.tooldetail_sticker_suggest_delay_info),
        default = SettingsDefaults.gif.stickerSuggestDelayMs.toFloat(),
    ) { value -> scope.launch { repository.setStickerSuggestDelay(stepped(value)) } }
}

private fun stepped(value: Float): Int = (value / DELAY_STEP_MS).roundToInt() * DELAY_STEP_MS
