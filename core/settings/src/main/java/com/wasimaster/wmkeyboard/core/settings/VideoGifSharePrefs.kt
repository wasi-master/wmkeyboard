package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey

/**
 * The DataStore key of Tools › GIFs › "Add to My GIFs" in other apps: whether
 * sharing a video from another app offers to make a GIF of it (#1652). Its own
 * object because SettingsRepository's class initialiser, which holds most
 * keys, is near its size limit; and not a field of KeyboardSettings, which is
 * near its own, since only the share entry reads it
 * ([SettingsRepository.videoGifShareEntry]).
 */
object VideoGifSharePrefs {
    /** On, as the entry was before it had a switch. */
    const val DEFAULT = true

    private val ON = booleanPreferencesKey("video_gif_share_entry")

    /** The switch as stored, or null when it never was. */
    internal fun on(p: Preferences): Boolean? = p[ON]

    internal fun setOn(p: MutablePreferences, value: Boolean) {
        p[ON] = value
    }
}
