package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey

/**
 * The DataStore keys of the key sound's own volume on headphones (#1975).
 * Their own object because SettingsRepository's class initialiser, which holds
 * most keys, is near its size limit.
 */
internal object HeadphoneVolumePrefs {
    private val ON = booleanPreferencesKey("key_sound_headphone_volume_on")
    private val VOLUME = floatPreferencesKey("key_sound_headphone_volume")

    /** [KeySoundSettings.headphoneVolumeOn] as stored, or null when it never was. */
    fun on(p: Preferences): Boolean? = p[ON]

    fun setOn(p: MutablePreferences, value: Boolean) {
        p[ON] = value
    }

    /** [KeySoundSettings.headphoneVolume] as stored, or null when it never was. */
    fun volume(p: Preferences): Float? = p[VOLUME]?.coerceIn(0.01f, 2f)

    fun setVolume(p: MutablePreferences, value: Float) {
        p[VOLUME] = value.coerceIn(0.01f, 2f)
    }
}
