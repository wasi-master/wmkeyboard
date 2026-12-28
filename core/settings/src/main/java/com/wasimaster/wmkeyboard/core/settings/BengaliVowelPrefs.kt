package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey

/**
 * The DataStore key of [SuggestionStripSettings.bengaliVowelNoGlide]. Its own
 * object because SettingsRepository's class initialiser, which holds most keys,
 * is near its size limit.
 */
internal object BengaliVowelPrefs {
    private val NO_GLIDE = booleanPreferencesKey("bengali_vowel_no_glide")

    /** [SuggestionStripSettings.bengaliVowelNoGlide] as stored, or null when it never was. */
    fun noGlide(p: Preferences): Boolean? = p[NO_GLIDE]

    fun setNoGlide(p: MutablePreferences, value: Boolean) {
        p[NO_GLIDE] = value
    }
}
