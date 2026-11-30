package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.wasimaster.wmkeyboard.core.tools.NoteLineExtra
import com.wasimaster.wmkeyboard.core.tools.NoteLineJoin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** More line options for the lines-from-notes chip (#1099), as they are stored. */
class NoteLinePrefsTest {

    private val key = stringPreferencesKey("smart_chip_note_line_extras")

    @Test
    fun `the chip and all it can do more are off until asked for`() {
        val chips = SmartChipSettings()
        assertFalse(chips.noteLines)
        assertEquals("", chips.noteLineMarks)
        assertEquals(NoteLineJoin.OWN_LINE, chips.noteLineJoin)
        assertTrue(chips.noteLineExtras.isEmpty())
        assertNull(NoteLinePrefs.extras(mutablePreferencesOf()))
    }

    @Test
    fun `what is picked comes back`() {
        for (picked in listOf(NoteLineExtra.entries.toSet(), setOf(NoteLineExtra.SHORT_START), emptySet<NoteLineExtra>())) {
            val prefs = mutablePreferencesOf()
            NoteLinePrefs.setExtras(prefs, picked)
            assertEquals(picked, NoteLinePrefs.extras(prefs))
        }
    }

    @Test
    fun `they are stored in one order, whatever order they were picked in`() {
        val prefs = mutablePreferencesOf()
        NoteLinePrefs.setExtras(prefs, linkedSetOf(NoteLineExtra.SHORT_START, NoteLineExtra.CLIPS))
        assertEquals("CLIPS,SHORT_START", prefs[key])
    }

    @Test
    fun `a name from a newer version is left out`() {
        assertEquals(setOf(NoteLineExtra.ONE_WORD), NoteLinePrefs.extras(mutablePreferencesOf(key to "LATER,ONE_WORD")))
        assertEquals(emptySet<NoteLineExtra>(), NoteLinePrefs.extras(mutablePreferencesOf(key to "LATER")))
    }
}
