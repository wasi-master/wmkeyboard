package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey

/**
 * The DataStore key of how many copies of a character pop text sends up. Its
 * own object because SettingsRepository's class initialiser, which holds most
 * keys, is near its size limit.
 */
internal object PopTextPrefs {
    private val COPIES = intPreferencesKey("key_popup_pop_text_copies")

    /** [KeyPopupSettings.popTextCopies] as stored, or null when it never was. */
    fun copies(p: Preferences): Int? = p[COPIES]?.coerceIn(PopTextCopiesRange)

    fun setCopies(p: MutablePreferences, value: Int) {
        p[COPIES] = value.coerceIn(PopTextCopiesRange)
    }
}
