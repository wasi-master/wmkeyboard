package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey

/**
 * The DataStore key of [AutoTextSettings.capsLockAfterSend]. Its own object
 * because SettingsRepository's class initialiser, which holds most keys, is
 * near its size limit.
 */
internal object CapsLockPrefs {
    private val AFTER_SEND = booleanPreferencesKey("caps_lock_after_send")

    /** [AutoTextSettings.capsLockAfterSend] as stored, or null when it never was. */
    fun afterSend(p: Preferences): Boolean? = p[AFTER_SEND]

    fun setAfterSend(p: MutablePreferences, value: Boolean) {
        p[AFTER_SEND] = value
    }
}
