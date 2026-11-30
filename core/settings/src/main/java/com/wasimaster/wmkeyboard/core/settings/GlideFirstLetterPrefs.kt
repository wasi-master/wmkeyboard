package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey

/**
 * The DataStore key of holding a word's first key to pick its letter. Its own
 * object because SettingsRepository's class initialiser, which holds most
 * keys, is near its size limit.
 */
internal object GlideFirstLetterPrefs {
    private val HOLD = booleanPreferencesKey("gesture_hold_first_letter")

    /** [GestureSettings.holdFirstLetter] as stored, or null when it never was. */
    fun hold(p: Preferences): Boolean? = p[HOLD]

    fun setHold(p: MutablePreferences, value: Boolean) {
        p[HOLD] = value
    }
}
