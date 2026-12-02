package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey

/**
 * The DataStore key of "Look for them in the background", under Phones over
 * KDE Connect on the sync screen (#308). Its own object because
 * SettingsRepository's class initialiser, which holds most keys, is near its
 * size limit; read through [SettingsRepository.phoneSyncBackground] rather
 * than a field of [KeyboardSettings] for the same reason.
 *
 * A `sync_` key, so like the rest of sync's switches it stays on this device:
 * never synced ([com.wasimaster.wmkeyboard.core.settings.sync.SyncKeys]),
 * and never in a backup ([SettingsBackup.TRANSIENT_KEYS]).
 */
internal object PhoneSyncPrefs {
    const val BACKGROUND_KEY = "sync_phones_background"

    private val BACKGROUND = booleanPreferencesKey(BACKGROUND_KEY)

    /** Off unless switched on. */
    fun background(p: Preferences): Boolean = p[BACKGROUND] ?: false

    fun setBackground(p: MutablePreferences, value: Boolean) {
        p[BACKGROUND] = value
    }
}
