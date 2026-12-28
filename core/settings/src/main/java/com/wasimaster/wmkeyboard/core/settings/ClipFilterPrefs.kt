package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey

/**
 * The DataStore key of [ClipboardSettings.filterOrder]. Its own object because
 * SettingsRepository's class initialiser, which holds most keys, is near its
 * size limit.
 */
internal object ClipFilterPrefs {
    private val ORDER = stringPreferencesKey("clipboard_filter_order")

    /** [ClipboardSettings.filterOrder] as stored, a name a line, or null when it never was. */
    fun order(p: Preferences): String? = p[ORDER]

    fun setOrder(p: MutablePreferences, value: List<String>) {
        p[ORDER] = value.joinToString("\n")
    }
}
