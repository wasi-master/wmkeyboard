package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey

/**
 * The DataStore key of [TextEditingSettings.copyCutWholeField]. Its own object
 * because SettingsRepository's class initialiser, which holds most keys, is
 * near its size limit.
 */
internal object CopyCutWholePrefs {
    private val WHOLE = booleanPreferencesKey("copy_cut_whole_field")

    /** [TextEditingSettings.copyCutWholeField] as stored, or null when it never was. */
    fun read(p: Preferences): Boolean? = p[WHOLE]

    fun set(p: MutablePreferences, value: Boolean) {
        p[WHOLE] = value
    }
}
