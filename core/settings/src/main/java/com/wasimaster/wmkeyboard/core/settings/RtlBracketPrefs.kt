package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey

/**
 * The DataStore key of [LayoutBehaviorSettings.rtlBracketsAsWritten] (#1889).
 * Its own object because SettingsRepository's class initialiser, which holds
 * most keys, is near its size limit.
 */
internal object RtlBracketPrefs {
    private val AS_WRITTEN = booleanPreferencesKey("layout_rtl_brackets_as_written")

    /** As stored, or null when it never was. */
    fun asWritten(p: Preferences): Boolean? = p[AS_WRITTEN]

    fun setAsWritten(p: MutablePreferences, value: Boolean) {
        p[AS_WRITTEN] = value
    }
}
