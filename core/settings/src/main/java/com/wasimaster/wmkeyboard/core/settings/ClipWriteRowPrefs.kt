package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey

/**
 * The DataStore key of Write a clip's own row. Its own object because
 * SettingsRepository's class initialiser, which holds most keys, is near its
 * size limit.
 */
internal object ClipWriteRowPrefs {
    private val OWN_ROW = booleanPreferencesKey("clip_write_own_row")

    /** [RowSettings.clipWriteOwnRow] as stored, or null when it never was. */
    fun ownRow(p: Preferences): Boolean? = p[OWN_ROW]

    fun setOwnRow(p: MutablePreferences, value: Boolean) {
        p[OWN_ROW] = value
    }
}
