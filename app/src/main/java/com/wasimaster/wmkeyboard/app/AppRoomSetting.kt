package com.wasimaster.wmkeyboard.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.core.settings.AppRoomPercentRange
import com.wasimaster.wmkeyboard.core.settings.SettingsDefaults
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * Rows & bars › Room for the app (#1551): the share of the screen the app
 * keeps above the keyboard, which the emoji, symbol and arrow rows give way
 * to. Off below [AppRoomPercentRange], in steps of 5%.
 */
@Composable
internal fun AppRoomSetting(repository: SettingsRepository, settings: LiveSettings) {
    val scope = rememberCoroutineScope()
    val percentFormat = stringResource(R.string.typing_value_percent)
    val off = stringResource(CommonR.string.common_off)
    SliderSetting(
        R.string.rows_app_room_title,
        subtitle = stringResource(R.string.rows_app_room_subtitle),
        value = settings.watch { it.rows.appRoomPercent }.toFloat(),
        range = 0f..AppRoomPercentRange.last.toFloat(),
        display = { if (it.roundToInt() < AppRoomPercentRange.first) off else percentFormat.format(it.roundToInt()) },
        info = stringResource(R.string.rows_app_room_info),
        default = SettingsDefaults.rows.appRoomPercent.toFloat(),
        steps = AppRoomPercentRange.last / APP_ROOM_STEP - 1,
    ) { scope.launch { repository.setAppRoomPercent(it.roundToInt()) } }
}

/**
 * Under it: the rows give way only while the line being typed is behind the
 * keyboard. Greyed while the slider is off, which leaves nothing to wait for.
 */
@Composable
internal fun AppRoomWhenNeededSetting(repository: SettingsRepository, settings: LiveSettings) {
    val scope = rememberCoroutineScope()
    ToggleSetting(
        R.string.rows_app_room_needed_title,
        stringResource(R.string.rows_app_room_needed_subtitle),
        settings.watch { it.rows.appRoomWhenNeeded },
        info = stringResource(R.string.rows_app_room_needed_info),
        enabled = settings.watch { it.rows.appRoomPercent } >= AppRoomPercentRange.first,
        default = SettingsDefaults.rows.appRoomWhenNeeded,
    ) { on -> scope.launch { repository.setAppRoomWhenNeeded(on) } }
}

/** The slider's step, in percent. */
private const val APP_ROOM_STEP = 5
