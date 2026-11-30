package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey

/**
 * The DataStore key of the correction shown on the spacebar. Its own object
 * because SettingsRepository's class initialiser, which holds most keys, is
 * near its size limit.
 */
internal object SpacebarPreviewPrefs {
    private val CORRECTION = booleanPreferencesKey("autocorrect_spacebar_preview")

    /** [AutocorrectSettings.spacebarPreview] as stored, or null when it never was. */
    fun correction(p: Preferences): Boolean? = p[CORRECTION]

    fun setCorrection(p: MutablePreferences, value: Boolean) {
        p[CORRECTION] = value
    }
}
