package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey

/**
 * The DataStore key of "Only known words". Its own object because
 * SettingsRepository's class initialiser, which holds most keys, is near its
 * size limit.
 */
internal object TwoThumbWordsOnlyPrefs {
    private val ONLY = booleanPreferencesKey("gesture_two_thumb_words_only")

    /** [GestureSettings.twoThumbWordsOnly] as stored, or null when it never was. */
    fun only(p: Preferences): Boolean? = p[ONLY]

    fun setOnly(p: MutablePreferences, value: Boolean) {
        p[ONLY] = value
    }
}
