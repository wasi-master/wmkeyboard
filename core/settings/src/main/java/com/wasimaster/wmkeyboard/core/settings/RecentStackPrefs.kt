package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey

/**
 * The stacked strip's DataStore key (#1858). An object of its own because
 * SettingsRepository's class initialiser, which holds the rest, is near its
 * size limit.
 */
internal object RecentStackPrefs {
    private val PLAIN_FIRST = booleanPreferencesKey("recent_stack_plain_first")

    /** [RowSettings.recentStackPlainFirst] as stored, or null when it never was. */
    fun plainFirst(p: Preferences): Boolean? = p[PLAIN_FIRST]

    fun setPlainFirst(p: MutablePreferences, value: Boolean) {
        p[PLAIN_FIRST] = value
    }
}
