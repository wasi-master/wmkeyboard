package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey

/**
 * The DataStore key of Back closing the keyboard first. Its own object because
 * SettingsRepository's class initialiser, which holds most keys, is near its
 * size limit.
 */
internal object BackKeyPrefs {
    private val HIDES_FIRST = booleanPreferencesKey("back_hides_keyboard_first")

    /** [LayoutBehaviorSettings.backHidesFirst] as stored, or null when it never was. */
    fun hidesFirst(p: Preferences): Boolean? = p[HIDES_FIRST]

    fun setHidesFirst(p: MutablePreferences, value: Boolean) {
        p[HIDES_FIRST] = value
    }
}
