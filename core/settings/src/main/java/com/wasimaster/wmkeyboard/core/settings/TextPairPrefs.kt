package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey

/**
 * The DataStore keys of the switches under Close brackets for me (#1994). Their
 * own object because SettingsRepository's class initialiser, which holds most
 * keys, is near its size limit.
 */
internal object TextPairPrefs {
    private val BEFORE_TEXT = booleanPreferencesKey("auto_close_before_text")
    private val DELETES_PAIR = booleanPreferencesKey("backspace_deletes_empty_pair")

    /** [TextEditingSettings.autoCloseBeforeText] as stored, or null when it never was. */
    fun beforeText(p: Preferences): Boolean? = p[BEFORE_TEXT]

    fun setBeforeText(p: MutablePreferences, value: Boolean) {
        p[BEFORE_TEXT] = value
    }

    /** [TextEditingSettings.backspaceDeletesEmptyPair] as stored, or null when it never was. */
    fun deletesPair(p: Preferences): Boolean? = p[DELETES_PAIR]

    fun setDeletesPair(p: MutablePreferences, value: Boolean) {
        p[DELETES_PAIR] = value
    }
}
