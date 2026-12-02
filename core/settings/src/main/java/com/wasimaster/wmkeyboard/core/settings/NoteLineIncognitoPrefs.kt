package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey

/**
 * The DataStore key of reading clips for the note-line chip in incognito too
 * (#1099). Its own object because SettingsRepository's class initialiser,
 * which holds most keys, is near its size limit.
 */
internal object NoteLineIncognitoPrefs {
    private val CLIPS = booleanPreferencesKey("smart_chip_note_line_clips_incognito")

    /** [SmartChipSettings.noteLineClipsInIncognito] as stored, or null when it never was. */
    fun clips(p: Preferences): Boolean? = p[CLIPS]

    fun setClips(p: MutablePreferences, value: Boolean) {
        p[CLIPS] = value
    }
}
