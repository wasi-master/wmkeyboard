package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

/**
 * The DataStore keys of [CalcPanelSettings] and of
 * [ToolboxSettings.returnToToolbox]. Their own object because
 * SettingsRepository's class initialiser, which holds most keys, is near its
 * size limit.
 */
internal object CalcPanelPrefs {
    private val GROUP_DIGITS = booleanPreferencesKey("calc_group_digits")
    private val OPEN_ON = stringPreferencesKey("calc_open_on")
    private val ORDER = stringPreferencesKey("calc_order")
    private val RETURN_TO_TOOLBOX = booleanPreferencesKey("toolbox_return")

    /** [CalcPanelSettings.groupDigits] as stored, or null when it never was. */
    fun groupDigits(p: Preferences): Boolean? = p[GROUP_DIGITS]

    fun setGroupDigits(p: MutablePreferences, value: Boolean) {
        p[GROUP_DIGITS] = value
    }

    /** [CalcPanelSettings.openOn] as stored, or null when it never was. */
    fun openOn(p: Preferences): CalcPage? =
        p[OPEN_ON]?.let { name -> CalcPage.entries.firstOrNull { it.name == name } }

    fun setOpenOn(p: MutablePreferences, value: CalcPage) {
        p[OPEN_ON] = value.name
    }

    /** [CalcPanelSettings.order] as it was written, or null when nothing was moved. */
    fun order(p: Preferences): String? = p[ORDER]

    /** Null puts every row back in the shipped order. */
    fun setOrder(p: MutablePreferences, value: String?) {
        if (value == null) p.remove(ORDER) else p[ORDER] = value
    }

    /** [ToolboxSettings.returnToToolbox] as stored, or null when it never was. */
    fun returnToToolbox(p: Preferences): Boolean? = p[RETURN_TO_TOOLBOX]

    fun setReturnToToolbox(p: MutablePreferences, value: Boolean) {
        p[RETURN_TO_TOOLBOX] = value
    }
}
