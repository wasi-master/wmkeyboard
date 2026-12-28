package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringSetPreferencesKey

/**
 * The DataStore key of [LayoutBehaviorSettings.otherDigitsOnSymbols]. Its own
 * object because SettingsRepository's class initialiser, which holds most
 * keys, is near its size limit.
 */
internal object SymbolDigitPrefs {
    private val OTHER_DIGITS = stringSetPreferencesKey("other_digits_on_symbols")

    /** [LayoutBehaviorSettings.otherDigitsOnSymbols] as stored, or null when it never was. */
    fun otherDigits(p: Preferences): Set<String>? = p[OTHER_DIGITS]

    fun setOtherDigits(p: MutablePreferences, langId: String, on: Boolean) {
        val now = p[OTHER_DIGITS].orEmpty()
        p[OTHER_DIGITS] = if (on) now + langId else now - langId
    }
}
