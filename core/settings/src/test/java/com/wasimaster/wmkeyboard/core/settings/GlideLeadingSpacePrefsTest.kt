package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** "Space before a glided word" (Telegram 14937), as it is stored. */
class GlideLeadingSpacePrefsTest {

    @Test
    fun `on until it is set`() {
        assertTrue(KeyboardSettings().gesture.autoSpaceBeforeGlide)
        assertNull(GlideLeadingSpacePrefs.before(mutablePreferencesOf()))
    }

    @Test
    fun `either value comes back under its own key`() {
        for (value in listOf(true, false)) {
            val prefs = mutablePreferencesOf()
            GlideLeadingSpacePrefs.setBefore(prefs, value)
            assertEquals(value, GlideLeadingSpacePrefs.before(prefs))
            assertEquals(value, prefs[booleanPreferencesKey("gesture_auto_space_before")])
            assertNull(prefs[booleanPreferencesKey("gesture_auto_space")])
        }
    }
}
