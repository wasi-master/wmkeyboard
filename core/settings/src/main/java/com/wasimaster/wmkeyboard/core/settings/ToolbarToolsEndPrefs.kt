package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey

/**
 * The DataStore key of "Tools on the right" (#1654). Its own object because
 * SettingsRepository's class initialiser, which holds most keys, is near its
 * size limit.
 */
internal object ToolbarToolsEndPrefs {
    private val AT_END = booleanPreferencesKey("toolbar_tools_at_end")

    /** [ToolbarBehavior.toolsAtEnd] as stored, or null when it never was. */
    fun atEnd(p: Preferences): Boolean? = p[AT_END]

    fun setAtEnd(p: MutablePreferences, value: Boolean) {
        p[AT_END] = value
    }

    /** Back to the default, for the Toolbar page's reset. */
    fun clear(p: MutablePreferences) {
        p.remove(AT_END)
    }
}
