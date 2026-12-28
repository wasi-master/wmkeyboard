package com.wasimaster.wmkeyboard.app

import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.settings.AiSuggestDisplay
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.SettingsDefaults
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.ui.DisabledReason
import com.wasimaster.wmkeyboard.core.ui.stringResource
import kotlinx.coroutines.launch

/**
 * Low memory mode's own group on the power saving page. Not one of power
 * saving's drops: it applies whether or not saving is on, and no bundle or
 * trigger touches it.
 */
@Composable
internal fun LowMemoryGroup(repository: SettingsRepository, settings: LiveSettings) {
    val scope = rememberCoroutineScope()
    SettingsGroup(stringResource(R.string.tooldetail_power_memory_group)) {
        item {
            ToggleSetting(
                R.string.tooldetail_power_low_memory_title,
                stringResource(R.string.tooldetail_power_low_memory_subtitle),
                settings.watch { it.powerSaving.lowMemory },
                info = stringResource(R.string.tooldetail_power_low_memory_info),
                default = SettingsDefaults.powerSaving.lowMemory,
            ) { scope.launch { repository.setPowerSavingLowMemory(it) } }
        }
    }
}

/** Power saving's Loaded models, which has nothing left to shorten while the mode is on. */
@Composable
internal fun LoadedModelsDrop(repository: SettingsRepository, settings: LiveSettings) {
    val scope = rememberCoroutineScope()
    val lowMemory = settings.watch { it.powerSaving.lowMemory }
    ToggleSetting(
        R.string.tooldetail_power_drop_warm_models_title,
        lowMemorySubtitle(lowMemory, R.string.tooldetail_power_drop_warm_models_subtitle),
        settings.watch { it.powerSaving.dropWarmModels },
        info = stringResource(R.string.tooldetail_power_drop_warm_models_info),
        enabled = !lowMemory,
        disabledReason = lowMemoryReason(),
        default = SettingsDefaults.powerSaving.dropWarmModels,
    ) { scope.launch { repository.setPowerSavingDropWarmModels(it) } }
}

/**
 * Whether the mode is on and keeps the setting titled [titleRes] from having
 * any effect, for the settings assistant: it reads the stored values, which
 * the mode leaves alone. The same rows as say so on their screens.
 */
internal fun lowMemoryOverrides(
    @StringRes titleRes: Int,
    settings: KeyboardSettings,
    sdkInt: Int = Build.VERSION.SDK_INT,
): Boolean = settings.powerSaving.lowMemory && when (titleRes) {
    R.string.typing_neural_context_title,
    R.string.typing_lm_strength_title,
    R.string.typing_large_next_words_title,
    R.string.voice_model_keep_title,
    R.string.tooldetail_power_drop_warm_models_title,
    -> true
    R.string.layout_full_height_window_title,
    R.string.keypress_popup_window_band_title,
    -> sdkInt >= Build.VERSION_CODES.S
    R.string.toolai_strip_suggest_display_title ->
        sdkInt >= Build.VERSION_CODES.S && settings.ai.stripSuggestDisplay != AiSuggestDisplay.STRIP
    else -> false
}

/** What a greyed-out row that the mode overrides says when held, with the way to the mode's switch. */
@Composable
internal fun lowMemoryReason(): DisabledReason = rememberDisabledReason(
    stringResource(R.string.tooldetail_power_low_memory_row_reason),
    R.string.tooldetail_power_low_memory_title,
)

/** The subtitle of a row the mode overrides: [usual], or that the row is not used while [overridden]. */
@Composable
internal fun lowMemorySubtitle(overridden: Boolean, @StringRes usual: Int): String =
    stringResource(if (overridden) R.string.tooldetail_power_low_memory_row_off else usual)

/**
 * Whether the mode holds the keyboard's window to the keyboard's height, with
 * no band above it for the key bubbles, as `underLowMemory` decides it.
 */
@Composable
internal fun lowMemoryShortWindow(settings: LiveSettings): Boolean =
    settings.watch { it.powerSaving.lowMemory } && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/**
 * Whether the mode sends AI suggestions meant for the text field to the strip:
 * the faded text is drawn in the part of the window above the keys, which a
 * short window does not have.
 */
@Composable
internal fun lowMemoryDropsFadedText(settings: LiveSettings): Boolean =
    lowMemoryShortWindow(settings) && settings.watch { it.ai.stripSuggestDisplay != AiSuggestDisplay.STRIP }
