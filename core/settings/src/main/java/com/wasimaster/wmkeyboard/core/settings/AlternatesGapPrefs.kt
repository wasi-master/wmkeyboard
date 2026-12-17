package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey

/** Bounds for [KeyPopupSettings.alternatesGapDp], in dp (#1897). The slider shares them. */
val AlternatesGapRange = 0..48

/**
 * The DataStore key of how far the long-press popup sits above its key. Its
 * own object because SettingsRepository's class initialiser, which holds most
 * keys, is near its size limit.
 */
internal object AlternatesGapPrefs {
    private val GAP = intPreferencesKey("key_popup_alternates_gap_dp")

    /** [KeyPopupSettings.alternatesGapDp] as stored, or null when it never was. */
    fun gapDp(p: Preferences): Int? = p[GAP]?.coerceIn(AlternatesGapRange)

    fun setGapDp(p: MutablePreferences, value: Int) {
        p[GAP] = value.coerceIn(AlternatesGapRange)
    }
}
