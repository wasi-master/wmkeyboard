package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey

/**
 * The values [RowSettings.appRoomPercent] can take when it is on (#1551): the
 * share of the screen the app keeps above the keyboard. 0 is off.
 */
val AppRoomPercentRange = 30..60

/**
 * The DataStore keys of [RowSettings.appRoomPercent] and
 * [RowSettings.appRoomWhenNeeded]. Their own object because
 * SettingsRepository's class initialiser, which holds most keys, is near its
 * size limit.
 */
internal object AppRoomPrefs {
    private val PERCENT = intPreferencesKey("rows_app_room_percent")
    private val WHEN_NEEDED = booleanPreferencesKey("rows_app_room_when_needed")

    /** The share as stored, or null when it never was. */
    fun percent(p: Preferences): Int? = p[PERCENT]

    /** Anything under [AppRoomPercentRange] is stored as 0, off. */
    fun setPercent(p: MutablePreferences, value: Int) {
        p[PERCENT] = if (value < AppRoomPercentRange.first) 0 else value.coerceAtMost(AppRoomPercentRange.last)
    }

    /** The switch as stored, or null when it never was. */
    fun whenNeeded(p: Preferences): Boolean? = p[WHEN_NEEDED]

    fun setWhenNeeded(p: MutablePreferences, value: Boolean) {
        p[WHEN_NEEDED] = value
    }
}
