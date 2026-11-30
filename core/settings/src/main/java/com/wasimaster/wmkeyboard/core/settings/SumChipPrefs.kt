package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey

/**
 * The DataStore key of two chips for a sum (#1651). Its own object because
 * SettingsRepository's class initialiser, which holds most keys, is near its
 * size limit.
 */
internal object SumChipPrefs {
    private val TWO = booleanPreferencesKey("smart_chip_two_for_sums")

    /** [SmartChipSettings.twoForSums] as stored, or null when it never was. */
    fun two(p: Preferences): Boolean? = p[TWO]

    fun setTwo(p: MutablePreferences, value: Boolean) {
        p[TWO] = value
    }
}
