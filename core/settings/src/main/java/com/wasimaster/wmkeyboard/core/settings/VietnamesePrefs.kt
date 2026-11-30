package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey

/**
 * Vietnamese's newer DataStore keys. Their own object because
 * SettingsRepository's class initialiser, which holds the rest, is near its
 * size limit.
 */
internal object VietnamesePrefs {
    private val OLD_TONE_STYLE = booleanPreferencesKey("vi_old_tone_style")

    /** [VietnameseSettings.oldToneStyle] as stored, or null when it never was. */
    fun oldToneStyle(p: Preferences): Boolean? = p[OLD_TONE_STYLE]

    fun setOldToneStyle(p: MutablePreferences, value: Boolean) {
        p[OLD_TONE_STYLE] = value
    }
}
