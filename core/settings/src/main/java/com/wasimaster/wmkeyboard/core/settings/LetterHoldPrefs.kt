package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey

/**
 * The DataStore key of the press and hold popups without symbols. Its own
 * object because SettingsRepository's class initialiser, which holds most keys,
 * is near its size limit.
 */
internal object LetterHoldPrefs {
    private val NO_SYMBOLS = booleanPreferencesKey("no_letter_symbols")

    /** [LayoutBehaviorSettings.noLetterSymbols] as stored, or null when it never was. */
    fun noSymbols(p: Preferences): Boolean? = p[NO_SYMBOLS]

    fun setNoSymbols(p: MutablePreferences, value: Boolean) {
        p[NO_SYMBOLS] = value
    }
}
