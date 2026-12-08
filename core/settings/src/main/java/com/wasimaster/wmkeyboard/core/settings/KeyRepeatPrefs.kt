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

    private val DELETE_SPEED_UP = intPreferencesKey("key_repeat_delete_speed_up")

    /** [KeyRepeatSettings.deleteSpeedUp] as stored, or null when it never was. */
    fun deleteSpeedUp(p: Preferences): Int? = p[DELETE_SPEED_UP]?.coerceIn(DeleteSpeedUpRange)

    fun setDeleteSpeedUp(p: MutablePreferences, value: Int) {
        p[DELETE_SPEED_UP] = value.coerceIn(DeleteSpeedUpRange)
    }
}

/**
 * [KeyRepeatSettings.deleteSpeedUp]'s choices: 1 is a steady pace, 5 a held
 * delete that ends up five times as fast.
 */
val DeleteSpeedUpRange: IntRange = 1..5
