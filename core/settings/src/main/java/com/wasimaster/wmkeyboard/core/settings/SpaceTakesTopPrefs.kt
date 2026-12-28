package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey

/**
 * The DataStore key of Even over words it knows, under Space takes the top
 * suggestion. Its own object because SettingsRepository's class initialiser,
 * which holds most keys, is near its size limit.
 */
internal object SpaceTakesTopPrefs {
    private val KNOWN = booleanPreferencesKey("autocorrect_space_takes_top_known")

    /** [AutocorrectSettings.spaceTakesTopKnown] as stored, or null when it never was. */
    fun known(p: Preferences): Boolean? = p[KNOWN]

    fun setKnown(p: MutablePreferences, value: Boolean) {
        p[KNOWN] = value
    }
}
