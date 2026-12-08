package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringSetPreferencesKey

/**
 * The DataStore key of [AutoTextSettings.continueListsSkipApps]. Its own
 * object because SettingsRepository's class initialiser, which holds most
 * keys, is near its size limit.
 */
internal object ContinueListsPrefs {
    private val SKIP_APPS = stringSetPreferencesKey("continue_lists_skip_apps")

    /** [AutoTextSettings.continueListsSkipApps] as stored, or null when it never was. */
    fun skipApps(p: Preferences): Set<String>? = p[SKIP_APPS]

    fun setSkipped(p: MutablePreferences, pkg: String, skipped: Boolean) {
        val current = p[SKIP_APPS] ?: ContinueListsDefaultSkips
        p[SKIP_APPS] = if (skipped) current + pkg else current - pkg
    }
}

/**
 * The apps [AutoTextSettings.continueLists] leaves alone out of the box:
 * Google Keep carries a list on by itself, so the keyboard's marker made a
 * second one on every line (#1738).
 */
val ContinueListsDefaultSkips: Set<String> = setOf("com.google.android.keep")
