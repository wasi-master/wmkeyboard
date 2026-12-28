package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey

/**
 * The DataStore key of More date words (#413). Its own object because
 * SettingsRepository's class initialiser, which holds most keys, is near its
 * size limit.
 */
internal object DateWordPrefs {
    private val MORE = booleanPreferencesKey("smart_chip_date_words")

    /** [SmartChipSettings.dateWords] as stored, or null when it never was. */
    fun more(p: Preferences): Boolean? = p[MORE]

    fun setMore(p: MutablePreferences, value: Boolean) {
        p[MORE] = value
    }
}
