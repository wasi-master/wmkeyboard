package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey

/**
 * The DataStore key of Offer snippets in number fields (#1404). Its own object
 * because SettingsRepository's class initialiser, which holds most keys, is
 * near its size limit.
 */
internal object KeypadSnippetPrefs {
    private val OFFERED = booleanPreferencesKey("snippets_in_number_fields")

    /** [SuggestionStripSettings.snippetsInNumberFields] as stored, or null when it never was. */
    fun offered(p: Preferences): Boolean? = p[OFFERED]

    fun setOffered(p: MutablePreferences, value: Boolean) {
        p[OFFERED] = value
    }
}
