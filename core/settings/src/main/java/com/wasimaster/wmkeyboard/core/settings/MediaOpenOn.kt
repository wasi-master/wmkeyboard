package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey

/**
 * What the GIF and sticker panels show before anything is searched for
 * (#1660, #1661). [GifSettings.rememberSearch] comes before [TRENDING] and
 * [NOTHING] when there is a search to go back to.
 */
enum class MediaOpenOn {
    /** What the provider says is popular now, asked for as the panel opens. */
    TRENDING,

    /**
     * The GIFs sent last, whatever [GifSettings.rememberSearch] says, so that
     * opening the panel sends no search. Stickers have no such list, and are
     * as with [NOTHING].
     */
    RECENT_GIFS,

    /** An empty grid that says to search. */
    NOTHING,
}

/**
 * The DataStore key behind [GifSettings.openOn]. Its own object for
 * [OfflineGifPrefs]' reason: SettingsRepository's class initialiser is near
 * its size limit.
 */
internal object MediaOpenOnPrefs {
    private val OPEN_ON = stringPreferencesKey("media_open_on")

    /** [GifSettings.openOn] as stored, or null when it never was or is not a choice of this version. */
    fun openOn(p: Preferences): MediaOpenOn? =
        p[OPEN_ON]?.let { name -> MediaOpenOn.entries.firstOrNull { it.name == name } }

    fun setOpenOn(p: MutablePreferences, value: MediaOpenOn) {
        p[OPEN_ON] = value.name
    }
}
