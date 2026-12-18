package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/** The space after a pick in an address bar waiting for what comes next (#679), as it is stored. */
class AddressBarSpacePrefsTest {

    @Test
    fun `off until it is set`() {
        assertFalse(KeyboardSettings().suggestionStrip.addressBarSpaceWaits)
        assertNull(AddressBarSpacePrefs.waits(mutablePreferencesOf()))
    }

    @Test
    fun `either value comes back under its own key`() {
        for (value in listOf(true, false)) {
            val prefs = mutablePreferencesOf()
            AddressBarSpacePrefs.setWaits(prefs, value)
            assertEquals(value, AddressBarSpacePrefs.waits(prefs))
            assertEquals(value, prefs[booleanPreferencesKey("address_bar_space_waits")])
        }
    }

    @Test
    fun `waiting in every field is off until set and has its own key`() {
        assertFalse(KeyboardSettings().suggestionStrip.spaceWaitsForNextKey)
        assertNull(AddressBarSpacePrefs.waitsEverywhere(mutablePreferencesOf()))
        val prefs = mutablePreferencesOf()
        AddressBarSpacePrefs.setWaitsEverywhere(prefs, true)
        assertEquals(true, prefs[booleanPreferencesKey("space_waits_for_next_key")])
        assertNull(AddressBarSpacePrefs.waits(prefs))
    }

    @Test
    fun `the full stop join is off until set, and keeps what was set`() {
        assertFalse(KeyboardSettings().suggestionStrip.addressBarDotJoins)
        assertNull(AddressBarSpacePrefs.dotJoins(mutablePreferencesOf()))
        val prefs = mutablePreferencesOf()
        for (value in listOf(true, false)) {
            AddressBarSpacePrefs.setDotJoins(prefs, value)
            assertEquals(value, AddressBarSpacePrefs.dotJoins(prefs))
        }
    }
}
