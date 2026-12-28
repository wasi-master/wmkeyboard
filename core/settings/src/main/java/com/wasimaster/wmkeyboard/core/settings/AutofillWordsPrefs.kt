package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey

/**
 * The DataStore key of Words beside its suggestions, under Password manager
 * suggestions. Its own object because SettingsRepository's class initialiser,
 * which holds most keys, is near its size limit.
 */
internal object AutofillWordsPrefs {
    private val BESIDE = booleanPreferencesKey("inline_autofill_beside_words")

    /** [SuggestionSourceSettings.autofillBesideWords] as stored, or null when it never was. */
    fun beside(p: Preferences): Boolean? = p[BESIDE]

    fun setBeside(p: MutablePreferences, value: Boolean) {
        p[BESIDE] = value
    }
}
