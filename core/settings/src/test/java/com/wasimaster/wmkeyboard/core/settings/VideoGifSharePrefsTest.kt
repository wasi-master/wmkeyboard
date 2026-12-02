package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.mutablePreferencesOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The switch for "Add to My GIFs" in other apps' share sheets. */
class VideoGifSharePrefsTest {

    @Test
    fun `never set reads as nothing, and the default is on`() {
        assertNull(VideoGifSharePrefs.on(mutablePreferencesOf()))
        assertTrue(VideoGifSharePrefs.DEFAULT)
    }

    @Test
    fun `what is set is read back`() {
        val prefs = mutablePreferencesOf()
        for (value in listOf(false, true)) {
            VideoGifSharePrefs.setOn(prefs, value)
            assertEquals(value, VideoGifSharePrefs.on(prefs))
        }
    }
}
