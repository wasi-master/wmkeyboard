package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.wasimaster.wmkeyboard.core.clipboard.CopyTidy

/**
 * The DataStore key of [ClipboardSettings.copyTidy]. Its own object because
 * SettingsRepository's class initialiser, which holds most keys, is near its
 * size limit.
 */
internal object CopyTidyPrefs {
    private val TIDY = stringPreferencesKey("clipboard_copy_tidy")

    /** [ClipboardSettings.copyTidy] as stored, or null when it never was. */
    fun read(p: Preferences): Set<CopyTidy>? = p[TIDY]?.let { CopyTidy.decode(it) }

    fun set(p: MutablePreferences, tidy: CopyTidy, on: Boolean) {
        val current = read(p) ?: SettingsDefaults.clipboard.copyTidy
        p[TIDY] = CopyTidy.encode(if (on) current + tidy else current - tidy)
    }
}
