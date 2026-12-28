package com.wasimaster.wmkeyboard.core.settings

import android.os.Build

/**
 * The settings as they apply in low memory mode ([PowerSavingSettings.lowMemory]).
 *
 * A view like [underPowerSaving]: applied on the way out of the repository and
 * never written back, so turning the mode off brings back what the user had.
 * Each part goes through the switch it already has, so everything that reads
 * that switch agrees without knowing about the mode.
 *
 * - The context model is not opened, nor the large next-word model.
 * - The keyboard's window is as tall as the keyboard, on Android 12 and later
 *   ([sdkInt]), and holds no empty band above the board, so a top-row bubble
 *   stays inside the keyboard. The flashing that made it span the screen was
 *   seen on Android 10 (#1123), so older versions keep the user's own choice.
 *
 * Loaded models are not here: [unloadsModelsEarly] answers for those.
 */
fun KeyboardSettings.underLowMemory(sdkInt: Int): KeyboardSettings {
    if (!powerSaving.lowMemory) return this
    val short = sdkInt >= Build.VERSION_CODES.S
    return copy(
        suggestionStrip = suggestionStrip.copy(neuralContext = false, largeNextWords = false),
        layoutBehavior = if (short) layoutBehavior.copy(fullHeightWindow = false) else layoutBehavior,
        popup = if (short) popup.withoutBand() else popup,
    )
}

/** Its own function, so that its registers do not add to the large frame of the copy above. */
private fun KeyPopupSettings.withoutBand(): KeyPopupSettings = copy(windowBand = false)
