package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey

/**
 * Stored keys of [KaomojiSettings] that came after the repository's own,
 * whose class initialiser is near the size the verifier allows.
 */
internal object KaomojiPrefs {
    private val COMPACT = booleanPreferencesKey("kaomoji_compact")

    /** [KaomojiSettings.compact] as stored, or null when it never was. */
    fun compact(p: Preferences): Boolean? = p[COMPACT]

    fun setCompact(p: MutablePreferences, value: Boolean) {
        p[COMPACT] = value
    }
}
