package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey

/**
 * The DataStore key of [EmojiSettings.barPanelButton]. Its own object because
 * SettingsRepository's class initialiser, which holds most keys, is near its
 * size limit.
 */
internal object EmojiRowPrefs {
    private val PANEL_BUTTON = booleanPreferencesKey("emoji_bar_panel_button")

    /** [EmojiSettings.barPanelButton] as stored, or null when it never was. */
    fun panelButton(p: Preferences): Boolean? = p[PANEL_BUTTON]

    fun setPanelButton(p: MutablePreferences, value: Boolean) {
        p[PANEL_BUTTON] = value
    }
}
