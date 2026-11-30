package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey

/**
 * The glide picker's newer DataStore keys. Their own object because
 * SettingsRepository's class initialiser, which holds the rest, is near its
 * size limit.
 */
internal object GlidePickerPrefs {
    private val CARRY_ON = booleanPreferencesKey("gesture_picker_carry_on")

    /** [GestureSettings.pickerCarryOn] as stored, or null when it never was. */
    fun carryOn(p: Preferences): Boolean? = p[CARRY_ON]

    fun setCarryOn(p: MutablePreferences, value: Boolean) {
        p[CARRY_ON] = value
    }
}
