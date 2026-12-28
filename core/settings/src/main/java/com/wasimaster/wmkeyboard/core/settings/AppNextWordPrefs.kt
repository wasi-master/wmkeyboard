package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey

/**
 * The DataStore key of Next words for each app (#1961). Its own object because
 * SettingsRepository's class initialiser, which holds most keys, is near its
 * size limit.
 */
internal object AppNextWordPrefs {
    private val KEPT = booleanPreferencesKey("next_words_by_app")

    /** [SuggestionStripSettings.nextWordsByApp] as stored, or null when it never was. */
    fun kept(p: Preferences): Boolean? = p[KEPT]

    fun setKept(p: MutablePreferences, value: Boolean) {
        p[KEPT] = value
    }
}
