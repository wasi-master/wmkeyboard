package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Reset in the resize tool, on the stored values. */
class ResizeResetTest {

    @Test
    fun `reset with nothing resized changes nothing`() {
        for (variant in ScreenVariant.entries) {
            val prefs = mutablePreferencesOf()
            SettingsRepository.clearResizeValues(prefs, variant)
            assertTrue(prefs.asMap().isEmpty())
        }
    }

    @Test
    fun `reset with the toolbar height never set still takes the rest`() {
        val keyHeight = intPreferencesKey("key_height")
        val prefs = mutablePreferencesOf(keyHeight to 60)
        SettingsRepository.clearResizeValues(prefs, ScreenVariant.PORTRAIT)
        assertNull(prefs[keyHeight])
    }

    @Test
    fun `reset leaves other settings alone`() {
        val other = intPreferencesKey("not_a_size")
        val toolbar = intPreferencesKey("toolbar_height")
        val prefs = mutablePreferencesOf(other to 1, toolbar to 50)
        SettingsRepository.clearResizeValues(prefs, ScreenVariant.PORTRAIT)
        assertEquals(1, prefs[other])
        assertNull(prefs[toolbar])
    }
}
