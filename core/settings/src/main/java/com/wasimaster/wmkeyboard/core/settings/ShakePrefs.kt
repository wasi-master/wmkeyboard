package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey

/**
 * How easily a movement of the phone counts as a shake (#2024). The numbers
 * behind each step are the detector's, in `ShakeReading`. A bump is no shake at
 * any of them: every step wants the phone to go there and back.
 */
enum class ShakeSensitivity { LOW, MEDIUM, HIGH }

/**
 * The DataStore key of the shake's sensitivity. Its own object because
 * SettingsRepository's class initialiser, which holds most keys, is near its
 * size limit.
 */
internal object ShakePrefs {
    private val SENSITIVITY = stringPreferencesKey("gesture_shake_sensitivity")

    /** [GestureSettings.shakeSensitivity] as stored, or null when it never was. */
    fun sensitivity(p: Preferences): ShakeSensitivity? =
        p[SENSITIVITY]?.let { name -> ShakeSensitivity.entries.firstOrNull { it.name == name } }

    fun setSensitivity(p: MutablePreferences, value: ShakeSensitivity) {
        p[SENSITIVITY] = value.name
    }
}
