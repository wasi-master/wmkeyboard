package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.mutablePreferencesOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class TwoThumbPinyinPausePrefsTest {

    @Test
    fun `nothing stored reads as unset and the default is off`() {
        assertNull(TwoThumbPinyinPausePrefs.ends(mutablePreferencesOf()))
        assertFalse(GestureSettings().twoThumbPausePinyin)
    }

    @Test
    fun `a stored value reads back`() {
        val prefs = mutablePreferencesOf()
        for (value in listOf(true, false)) {
            TwoThumbPinyinPausePrefs.setEnds(prefs, value)
            assertEquals(value, TwoThumbPinyinPausePrefs.ends(prefs))
        }
    }
}
