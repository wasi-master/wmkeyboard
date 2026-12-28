package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey

/**
 * The DataStore key of [AppUiSettings.hiddenSettings]. Its own object because
 * SettingsRepository's class initialiser, which holds most keys, is near its
 * size limit.
 */
internal object HiddenSettingsPrefs {
    private val ROWS = stringPreferencesKey("settings_hidden")

    /** The list as stored, one entry a line, or null when it never was. */
    fun rows(p: Preferences): List<String>? = p[ROWS]?.split('\n')?.filter { it.isNotEmpty() }

    /** Entries must not hold a line break. */
    fun setRows(p: MutablePreferences, value: List<String>) {
        p[ROWS] = value.joinToString("\n")
    }
}
