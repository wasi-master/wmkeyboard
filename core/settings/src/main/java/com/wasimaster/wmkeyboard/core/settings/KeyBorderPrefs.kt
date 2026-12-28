package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey

/**
 * The DataStore key of [AccessibilitySettings.keyBorders]. Its own object
 * because SettingsRepository's class initialiser, which holds most keys, is
 * near its size limit.
 */
internal object KeyBorderPrefs {
    private val KEY_BORDERS = booleanPreferencesKey("key_borders")

    /** [AccessibilitySettings.keyBorders] as stored, or null when it never was. */
    fun keyBorders(p: Preferences): Boolean? = p[KEY_BORDERS]

    fun setKeyBorders(p: MutablePreferences, value: Boolean) {
        p[KEY_BORDERS] = value
    }
}
