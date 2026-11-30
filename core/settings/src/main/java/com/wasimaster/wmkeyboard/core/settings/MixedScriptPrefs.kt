package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey

/**
 * The DataStore key of the space between CJK and Latin letters. Its own
 * object because SettingsRepository's class initialiser, which holds most
 * keys, is near its size limit.
 */
internal object MixedScriptPrefs {
    private val SPACE = booleanPreferencesKey("space_mixed_scripts")

    /** [AutoTextSettings.spaceMixedScripts] as stored, or null when it never was. */
    fun space(p: Preferences): Boolean? = p[SPACE]

    fun setSpace(p: MutablePreferences, value: Boolean) {
        p[SPACE] = value
    }
}
