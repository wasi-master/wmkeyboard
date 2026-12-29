package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey

/**
 * The DataStore key of the backspace swipe that goes up and sideways together.
 * Its own object because SettingsRepository's class initialiser, which holds
 * most keys, is near its size limit.
 */
internal object DeleteSwipePrefs {
    private val ANY_WAY = booleanPreferencesKey("backspace_swipe_any_way")

    /** [TextEditingSettings.backspaceSwipeAnyWay] as stored, or null when it never was. */
    fun anyWay(p: Preferences): Boolean? = p[ANY_WAY]

    fun setAnyWay(p: MutablePreferences, value: Boolean) {
        p[ANY_WAY] = value
    }
}
