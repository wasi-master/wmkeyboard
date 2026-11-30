package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.wasimaster.wmkeyboard.core.tools.NoteLineExtra

/**
 * The DataStore key of what else the note-line chip does (#1099). Its own
 * object because SettingsRepository's class initialiser, which holds most
 * keys, is near its size limit.
 */
internal object NoteLinePrefs {
    private val EXTRAS = stringPreferencesKey("smart_chip_note_line_extras")

    /** [SmartChipSettings.noteLineExtras] as stored, or null when it never was. A name this version doesn't know is left out. */
    fun extras(p: Preferences): Set<NoteLineExtra>? = p[EXTRAS]?.let { stored ->
        stored.split(',').mapNotNullTo(LinkedHashSet()) { name -> NoteLineExtra.entries.firstOrNull { it.name == name } }
    }

    fun setExtras(p: MutablePreferences, value: Set<NoteLineExtra>) {
        p[EXTRAS] = NoteLineExtra.entries.filter { it in value }.joinToString(",") { it.name }
    }
}
