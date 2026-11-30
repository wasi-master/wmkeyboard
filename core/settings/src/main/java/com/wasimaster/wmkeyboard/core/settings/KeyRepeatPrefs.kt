package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey

/**
 * The key repeat's newer DataStore keys. Their own object because
 * SettingsRepository's class initialiser, which holds the rest, is near its
 * size limit.
 */
internal object KeyRepeatPrefs {
    private val LETTERS_FIRST = intPreferencesKey("key_repeat_letters_first")

    /** [KeyRepeatSettings.lettersFirstMs] as stored, or null when it never was. */
    fun lettersFirst(p: Preferences): Int? = p[LETTERS_FIRST]

    fun setLettersFirst(p: MutablePreferences, value: Int) {
        p[LETTERS_FIRST] = value.coerceIn(0, 5000)
    }
}
