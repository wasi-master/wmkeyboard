package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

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
 * What a one-finger swipe left takes out at each step while the finger is
 * still moving, with a swipe right putting it back (#1822). [OFF] leaves both
 * directions to their actions, which run once, at the lift.
 */
enum class OneFingerDelete { OFF, LETTERS, WORDS }

/**
 * The DataStore keys of the one-finger swipe distance and of the swipe that
 * deletes as it goes. Their own object because SettingsRepository's class
 * initialiser, which holds most keys, is near its size limit.
 */
internal object OneFingerSwipePrefs {
    private val DISTANCE = intPreferencesKey("gesture_one_finger_distance_dp")
    private val DELETE = stringPreferencesKey("gesture_one_finger_delete")
    private val ON_SYMBOLS = booleanPreferencesKey("gesture_one_finger_on_symbols")

    /** [GestureSettings.oneFingerDistanceDp] as stored, or null when it never was. */
    fun distanceDp(p: Preferences): Int? = p[DISTANCE]?.coerceIn(OneFingerDistanceRange)

    fun setDistanceDp(p: MutablePreferences, value: Int) {
        p[DISTANCE] = value.coerceIn(OneFingerDistanceRange)
    }

    /** [GestureSettings.oneFingerDelete] as stored, or null when it never was. */
    fun delete(p: Preferences): OneFingerDelete? =
        p[DELETE]?.let { name -> OneFingerDelete.entries.firstOrNull { it.name == name } }

    fun setDelete(p: MutablePreferences, value: OneFingerDelete) {
        p[DELETE] = value.name
    }

    /** [GestureSettings.oneFingerOnSymbols] as stored, or null when it never was. */
    fun onSymbols(p: Preferences): Boolean? = p[ON_SYMBOLS]

    fun setOnSymbols(p: MutablePreferences, value: Boolean) {
        p[ON_SYMBOLS] = value
    }
}
