package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey

/**
 * The DataStore keys of "Space after a pick in address bars waits" (#679), of
 * its every-field sibling, "Wait for the next key before a space" (#1682), and
 * of "Join words before a full stop in address bars" (#679). Its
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

    private val NEXT_KEY = booleanPreferencesKey("space_waits_for_next_key")

    /** [SuggestionStripSettings.spaceWaitsForNextKey] as stored, or null when it never was. */
    fun waitsEverywhere(p: Preferences): Boolean? = p[NEXT_KEY]

    fun setWaitsEverywhere(p: MutablePreferences, value: Boolean) {
        p[NEXT_KEY] = value
    }

    private val DOT_JOINS = booleanPreferencesKey("address_bar_dot_joins_words")

    /** [SuggestionStripSettings.addressBarDotJoins] as stored, or null when it never was. */
    fun dotJoins(p: Preferences): Boolean? = p[DOT_JOINS]

    fun setDotJoins(p: MutablePreferences, value: Boolean) {
        p[DOT_JOINS] = value
    }
}
