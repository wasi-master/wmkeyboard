package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey

/**
 * The DataStore key behind saving favourites among the offline GIFs. Its own
 * object because SettingsRepository's class initialiser, which holds the rest,
 * is near its size limit.
 */
internal object OfflineGifPrefs {
    private val FAVOURITES = booleanPreferencesKey("gif_favourites_to_offline_gifs")

    /** [GifSettings.favouritesToOfflineGifs] as stored, or null when it never was. */
    fun favourites(p: Preferences): Boolean? = p[FAVOURITES]

    fun setFavourites(p: MutablePreferences, value: Boolean) {
        p[FAVOURITES] = value
    }
}
