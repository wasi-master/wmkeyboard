package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey

/**
 * The DataStore key of the swipe down for a lowercase letter (#2025). Its own
 * object because SettingsRepository's class initialiser, which holds most
 * keys, is near its size limit.
 */
internal object LowercaseFlickPrefs {
    private val ON = booleanPreferencesKey("lowercase_flick")

    /** [LayoutBehaviorSettings.lowercaseFlick] as stored, or null when it never was. */
    fun on(p: Preferences): Boolean? = p[ON]

    fun setOn(p: MutablePreferences, value: Boolean) {
        p[ON] = value
    }
}
