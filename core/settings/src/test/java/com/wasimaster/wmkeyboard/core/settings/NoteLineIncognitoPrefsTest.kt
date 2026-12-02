package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/** Clips for the note-line chip in incognito too (#1099), as it is stored. */
class NoteLineIncognitoPrefsTest {

    @Test
    fun `no clips are read in incognito until that is asked for`() {
        assertFalse(SmartChipSettings().noteLineClipsInIncognito)
        assertNull(NoteLineIncognitoPrefs.clips(mutablePreferencesOf()))
    }

    @Test
    fun `what is picked comes back under its own key`() {
        for (value in listOf(true, false)) {
            val prefs = mutablePreferencesOf()
            NoteLineIncognitoPrefs.setClips(prefs, value)
            assertEquals(value, NoteLineIncognitoPrefs.clips(prefs))
            assertEquals(value, prefs[booleanPreferencesKey("smart_chip_note_line_clips_incognito")])
        }
    }
}
