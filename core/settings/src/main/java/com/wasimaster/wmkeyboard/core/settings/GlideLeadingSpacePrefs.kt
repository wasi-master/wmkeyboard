package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey

/**
 * The DataStore key of "Space before a glided word" (Telegram 14937). Its own
 * object because SettingsRepository's class initialiser, which holds most
 * keys, is near its size limit.
 */
internal object GlideLeadingSpacePrefs {
    private val BEFORE = booleanPreferencesKey("gesture_auto_space_before")

    /** [GestureSettings.autoSpaceBeforeGlide] as stored, or null when it never was. */
    fun before(p: Preferences): Boolean? = p[BEFORE]

    fun setBefore(p: MutablePreferences, value: Boolean) {
        p[BEFORE] = value
    }
}
