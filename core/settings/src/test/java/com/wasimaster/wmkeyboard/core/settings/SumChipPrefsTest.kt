package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/** Two chips for a sum (#1651), as it is stored. */
class SumChipPrefsTest {

    @Test
    fun `a sum has one chip until two are asked for`() {
        assertFalse(SmartChipSettings().twoForSums)
        assertNull(SumChipPrefs.two(mutablePreferencesOf()))
    }

    @Test
    fun `what is picked comes back under its own key`() {
        for (value in listOf(true, false)) {
            val prefs = mutablePreferencesOf()
            SumChipPrefs.setTwo(prefs, value)
            assertEquals(value, SumChipPrefs.two(prefs))
            assertEquals(value, prefs[booleanPreferencesKey("smart_chip_two_for_sums")])
        }
    }
}
