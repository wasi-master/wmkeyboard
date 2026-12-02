package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey

/**
 * The DataStore key of "End Pinyin words at the pause". Its own object
 * because SettingsRepository's class initialiser, which holds most keys, is
 * near its size limit.
 */
internal object TwoThumbPinyinPausePrefs {
    private val ENDS = booleanPreferencesKey("gesture_two_thumb_pause_pinyin")

    /** [GestureSettings.twoThumbPausePinyin] as stored, or null when it never was. */
    fun ends(p: Preferences): Boolean? = p[ENDS]

    fun setEnds(p: MutablePreferences, value: Boolean) {
        p[ENDS] = value
    }
}
