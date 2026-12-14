package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.mutablePreferencesOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class TwoThumbWordsOnlyPrefsTest {

    @Test
    fun `nothing stored reads as unset and the default is off`() {
        assertNull(TwoThumbWordsOnlyPrefs.only(mutablePreferencesOf()))
        assertFalse(GestureSettings().twoThumbWordsOnly)
    }

    @Test
    fun `a stored value reads back`() {
        val prefs = mutablePreferencesOf()
        for (value in listOf(true, false)) {
            TwoThumbWordsOnlyPrefs.setOnly(prefs, value)
            assertEquals(value, TwoThumbWordsOnlyPrefs.only(prefs))
        }
    }
}
