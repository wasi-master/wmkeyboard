package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey

/**
 * The DataStore key of "Space after a pick in address bars waits" (#679). Its
 * own object because SettingsRepository's class initialiser, which holds most
 * keys, is near its size limit.
 */
internal object AddressBarSpacePrefs {
    private val WAITS = booleanPreferencesKey("address_bar_space_waits")

    /** [SuggestionStripSettings.addressBarSpaceWaits] as stored, or null when it never was. */
    fun waits(p: Preferences): Boolean? = p[WAITS]

    fun setWaits(p: MutablePreferences, value: Boolean) {
        p[WAITS] = value
    }
}
