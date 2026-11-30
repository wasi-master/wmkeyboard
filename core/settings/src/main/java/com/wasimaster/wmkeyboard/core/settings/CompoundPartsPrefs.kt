package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey

/**
 * The DataStore key of the strip that shows one part of a hyphenated word. Its
 * own object because SettingsRepository's class initialiser, which holds most
 * keys, is near its size limit.
 */
internal object CompoundPartsPrefs {
    private val PARTS = booleanPreferencesKey("suggestion_compound_parts")

    /** [SuggestionSourceSettings.compoundParts] as stored, or null when it never was. */
    fun parts(p: Preferences): Boolean? = p[PARTS]

    fun setParts(p: MutablePreferences, value: Boolean) {
        p[PARTS] = value
    }
}
