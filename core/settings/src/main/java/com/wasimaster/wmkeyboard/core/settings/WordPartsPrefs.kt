package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey

/**
 * The DataStore key of the marks after which "Capitalize the parts of a word"
 * turns Shift on (#1621). Its own object because SettingsRepository's class
 * initialiser, which holds most keys, is near its size limit.
 */
internal object WordPartsPrefs {
    private val MARKS = stringPreferencesKey("auto_capitalize_part_marks")

    /** [AutoTextSettings.capitalizeAfterMarks] as stored, or null when it never was or was cleared. */
    fun marks(p: Preferences): String? = p[MARKS]?.filterNot { it.isWhitespace() }?.takeIf { it.isNotEmpty() }

    fun setMarks(p: MutablePreferences, value: String) {
        p[MARKS] = value.filterNot { it.isWhitespace() }
    }
}
