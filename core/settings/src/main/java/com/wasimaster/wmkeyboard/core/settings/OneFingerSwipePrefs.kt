package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey

/**
 * Bounds for [GestureSettings.oneFingerDistanceDp], in dp (#1666). The slider
 * shares them. The lowest is a key and a quarter on a phone 320 dp wide, the
 * furthest glide typing lets a slip go in a burst of taps, and the same travel
 * a swipe across a row with pages needs. Below it a tap that slides while
 * typing would run the action.
 */
val OneFingerDistanceRange = 40..96

/**
 * The DataStore key of the one-finger swipe distance. Its own object because
 * SettingsRepository's class initialiser, which holds most keys, is near its
 * size limit.
 */
internal object OneFingerSwipePrefs {
    private val DISTANCE = intPreferencesKey("gesture_one_finger_distance_dp")

    /** [GestureSettings.oneFingerDistanceDp] as stored, or null when it never was. */
    fun distanceDp(p: Preferences): Int? = p[DISTANCE]?.coerceIn(OneFingerDistanceRange)

    fun setDistanceDp(p: MutablePreferences, value: Int) {
        p[DISTANCE] = value.coerceIn(OneFingerDistanceRange)
    }
}
