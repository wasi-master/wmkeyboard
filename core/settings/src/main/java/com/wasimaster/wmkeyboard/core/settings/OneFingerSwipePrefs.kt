package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey

/**
 * Bounds for [GestureSettings.oneFingerDistanceDp], in dp (#1666). The slider
 * shares them. The lowest is for someone who wants a flick of the thumb and
 * whose taps don't slide: it is less than a key wide, so a tap that slides
 * that far in time is a swipe even inside its key. From 40 up, a tap that lands
 * mid-key and slides sideways still types on phones up to 400 dp wide, and at
 * the default, so does one from any part of the key.
 */
val OneFingerDistanceRange = 24..96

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
