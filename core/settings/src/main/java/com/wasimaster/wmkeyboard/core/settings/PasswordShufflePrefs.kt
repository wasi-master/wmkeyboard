package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey

/**
 * The DataStore key of [LayoutBehaviorSettings.passwordShuffle] (#1964). Its
 * own object because SettingsRepository's class initialiser, which holds most
 * keys, is near its size limit.
 */
internal object PasswordShufflePrefs {
    private val SHUFFLE = stringPreferencesKey("password_letter_shuffle")

    /** [LayoutBehaviorSettings.passwordShuffle] as stored, or null when it never was. */
    fun shuffle(p: Preferences): DigitShuffle? =
        p[SHUFFLE]?.let { name -> DigitShuffle.entries.firstOrNull { it.name == name } }

    fun setShuffle(p: MutablePreferences, value: DigitShuffle) {
        p[SHUFFLE] = value.name
    }
}
