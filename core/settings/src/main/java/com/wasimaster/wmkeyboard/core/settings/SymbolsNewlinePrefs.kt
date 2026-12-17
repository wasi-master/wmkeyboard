package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey

/**
 * The DataStore key of a line break taking ?123 back to the letters (#1888).
 * Its own object because SettingsRepository's class initialiser, which holds
 * most keys, is near its size limit.
 */
internal object SymbolsNewlinePrefs {
    private val RETURN_ON_NEWLINE = booleanPreferencesKey("symbols_return_on_newline")

    /** [LayoutBehaviorSettings.symbolsReturnOnNewline] as stored, or null when it never was. */
    fun returnOnNewline(p: Preferences): Boolean? = p[RETURN_ON_NEWLINE]

    fun setReturnOnNewline(p: MutablePreferences, value: Boolean) {
        p[RETURN_ON_NEWLINE] = value
    }
}
