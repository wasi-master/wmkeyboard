package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey

/**
 * The DataStore key of [RateSourceSettings.ownRates]. Its own object because
 * SettingsRepository's class initialiser, which holds most keys, is near its
 * size limit.
 */
internal object OwnRatePrefs {
    private val TEXT = stringPreferencesKey("currency_own_rates")

    /** [RateSourceSettings.ownRates] as stored, or null when it never was. */
    fun text(p: Preferences): String? = p[TEXT]

    fun setText(p: MutablePreferences, value: String) {
        if (value.isBlank()) p.remove(TEXT) else p[TEXT] = value.take(MAX_CHARS)
    }

    private const val MAX_CHARS = 1000
}
