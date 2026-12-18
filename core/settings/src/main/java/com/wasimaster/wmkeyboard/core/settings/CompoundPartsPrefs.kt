package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey

/**
 * The DataStore keys of the strip's word pieces: one part of a hyphenated
 * word, and a piece of a web address (#413). Their own object because
 * SettingsRepository's class initialiser, which holds most keys, is near its
 * size limit.
 */
internal object CompoundPartsPrefs {
    private val PARTS = booleanPreferencesKey("suggestion_compound_parts")

    /** [SuggestionSourceSettings.compoundParts] as stored, or null when it never was. */
    fun parts(p: Preferences): Boolean? = p[PARTS]

    fun setParts(p: MutablePreferences, value: Boolean) {
        p[PARTS] = value
    }

    private val IN_ADDRESSES = booleanPreferencesKey("suggestion_in_addresses")

    /** [SuggestionSourceSettings.inAddresses] as stored, or null when it never was. */
    fun inAddresses(p: Preferences): Boolean? = p[IN_ADDRESSES]

    fun setInAddresses(p: MutablePreferences, value: Boolean) {
        p[IN_ADDRESSES] = value
    }
}
