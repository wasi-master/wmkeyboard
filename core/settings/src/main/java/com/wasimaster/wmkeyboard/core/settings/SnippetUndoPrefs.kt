package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey

/**
 * The DataStore key of [SuggestionStripSettings.backspaceUndoesSnippet]. Its
 * own object because SettingsRepository's class initialiser, which holds most
 * keys, is near its size limit.
 */
internal object SnippetUndoPrefs {
    private val ON_BACKSPACE = booleanPreferencesKey("backspace_undoes_snippet")

    /** The switch as stored, or null when it never was. */
    fun onBackspace(p: Preferences): Boolean? = p[ON_BACKSPACE]

    fun setOnBackspace(p: MutablePreferences, value: Boolean) {
        p[ON_BACKSPACE] = value
    }
}
