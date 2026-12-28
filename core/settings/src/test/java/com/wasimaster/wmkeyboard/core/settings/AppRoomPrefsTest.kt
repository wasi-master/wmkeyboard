package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The room the app keeps above the keyboard (#1551), as it is stored. */
class AppRoomPrefsTest {

    @Test
    fun `off until it is set`() {
        assertEquals(0, KeyboardSettings().rows.appRoomPercent)
        assertNull(AppRoomPrefs.percent(mutablePreferencesOf()))
    }

    @Test
    fun `a share in range comes back under its own key`() {
        for (value in AppRoomPercentRange) {
            val prefs = mutablePreferencesOf()
            AppRoomPrefs.setPercent(prefs, value)
            assertEquals(value, AppRoomPrefs.percent(prefs))
            assertEquals(value, prefs[intPreferencesKey("rows_app_room_percent")])
        }
    }

    @Test
    fun `the rows wait for the text only when asked to`() {
        assertEquals(false, KeyboardSettings().rows.appRoomWhenNeeded)
        val prefs = mutablePreferencesOf()
        assertNull(AppRoomPrefs.whenNeeded(prefs))
        AppRoomPrefs.setWhenNeeded(prefs, true)
        assertEquals(true, AppRoomPrefs.whenNeeded(prefs))
    }

    @Test
    fun `under the range is off and over it is the most`() {
        val prefs = mutablePreferencesOf()
        AppRoomPrefs.setPercent(prefs, AppRoomPercentRange.first - 1)
        assertEquals(0, AppRoomPrefs.percent(prefs))
        AppRoomPrefs.setPercent(prefs, AppRoomPercentRange.last + 10)
        assertEquals(AppRoomPercentRange.last, AppRoomPrefs.percent(prefs))
    }
}
