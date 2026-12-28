package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

/**
 * The DataStore keys of what is in a split keyboard's gap, where its rows are
 * cut, and the halves' set widths. Their own object because
 * SettingsRepository's class initialiser, which holds most keys, is near its
 * size limit.
 */
internal object SplitPrefs {
    /** The switch the gap was before [SplitGap.OVER_APP]; see [SplitGap.of]. */
    private val GAP_SEE_THROUGH = booleanPreferencesKey("split_gap_see_through")
    private val GAP_OVER_APP = booleanPreferencesKey("split_gap_over_app")
    private val CUT = stringPreferencesKey("split_cut")
    private val HALF_UNIT = stringPreferencesKey("split_half_unit")
    private val LEFT_DP = intPreferencesKey("split_left_dp")
    private val RIGHT_DP = intPreferencesKey("split_right_dp")

    /** [LayoutBehaviorSettings.splitGap] as stored, or null when it never was. */
    fun gap(p: Preferences): SplitGap? = SplitGap.of(p[GAP_SEE_THROUGH], p[GAP_OVER_APP])

    fun setGap(p: MutablePreferences, value: SplitGap) {
        p[GAP_SEE_THROUGH] = value != SplitGap.SOLID
        p[GAP_OVER_APP] = value == SplitGap.OVER_APP
    }

    /** [SplitHalvesSettings.cut] as stored, or null when it never was. */
    fun cut(p: Preferences): SplitCut? = p[CUT]?.let { name -> SplitCut.entries.firstOrNull { it.name == name } }

    fun setCut(p: MutablePreferences, value: SplitCut) {
        p[CUT] = value.name
    }

    /** [SplitHalvesSettings.unit] as stored, or null when it never was. */
    fun halfUnit(p: Preferences): SplitHalfUnit? =
        p[HALF_UNIT]?.let { name -> SplitHalfUnit.entries.firstOrNull { it.name == name } }

    fun setHalfUnit(p: MutablePreferences, value: SplitHalfUnit) {
        p[HALF_UNIT] = value.name
    }

    /** [SplitHalvesSettings.leftWidthDp] as stored, or null when it never was. */
    fun leftDp(p: Preferences): Int? = p[LEFT_DP]?.coerceIn(SplitHalfDpRange)

    fun setLeftDp(p: MutablePreferences, value: Int) {
        p[LEFT_DP] = value.coerceIn(SplitHalfDpRange)
    }

    /** [SplitHalvesSettings.rightWidthDp] as stored, or null when it never was. */
    fun rightDp(p: Preferences): Int? = p[RIGHT_DP]?.coerceIn(SplitHalfDpRange)

    fun setRightDp(p: MutablePreferences, value: Int) {
        p[RIGHT_DP] = value.coerceIn(SplitHalfDpRange)
    }
}
