package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.wasimaster.wmkeyboard.core.layout.WebCommaKey

/**
 * The DataStore key of [BottomRowSettings.webComma]. Its own object because
 * SettingsRepository's class initialiser, which holds most keys, is near its
 * size limit.
 */
internal object WebCommaPrefs {
    private val KEY = stringPreferencesKey("web_comma_key")

    /** The choice as stored, or null when it never was. */
    fun key(p: Preferences): WebCommaKey? = p[KEY]?.let(WebCommaKey::parse)

    fun setKey(p: MutablePreferences, value: WebCommaKey) {
        p[KEY] = value.name
    }
}
