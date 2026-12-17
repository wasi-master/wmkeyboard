package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey

/**
 * The DataStore key of "Space before a paste" (#1682). Its own object because
 * SettingsRepository's class initialiser, which holds most keys, is near its
 * size limit.
 */
internal object PasteSpacePrefs {
    private val SPACE = booleanPreferencesKey("clipboard_space_before_paste")

    /** [ClipboardSettings.spaceBeforePaste] as stored, or null when it never was. */
    fun spaceBeforePaste(p: Preferences): Boolean? = p[SPACE]

    fun setSpaceBeforePaste(p: MutablePreferences, value: Boolean) {
        p[SPACE] = value
    }
}
