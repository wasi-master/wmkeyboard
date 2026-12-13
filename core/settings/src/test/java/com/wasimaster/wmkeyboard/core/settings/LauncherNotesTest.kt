package com.wasimaster.wmkeyboard.core.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The app launcher's notes on apps (#1836): set, take off, and the stored form. */
class LauncherNotesTest {

    private val mail = "com.mail"
    private val workMail = "com.mail@10"

    @Test
    fun aNoteIsOneTrimmedLine() {
        val notes = emptyMap<String, String>().withLauncherNote(mail, "  old account,\nkeep \t")
        assertEquals(mapOf(mail to "old account, keep"), notes)
    }

    @Test
    fun aLongNoteIsCut() {
        val notes = emptyMap<String, String>().withLauncherNote(mail, "x".repeat(LAUNCHER_NOTE_MAX + 50))
        assertEquals(LAUNCHER_NOTE_MAX, notes.getValue(mail).length)
    }

    @Test
    fun aBlankNoteTakesItOffAndLeavesTheWorkTwin() {
        val notes = mapOf(mail to "home", workMail to "work")
        assertEquals(mapOf(workMail to "work"), notes.withLauncherNote(mail, "  "))
    }

    @Test
    fun theStoredFormComesBack() {
        val notes = mapOf(mail to "says \"hi\" = \t\\", workMail to "résumé 日本")
            .mapValues { cleanLauncherNote(it.value) }
        assertEquals(notes, decodeLauncherNotes(encodeLauncherNotes(notes)))
        assertNull(encodeLauncherNotes(emptyMap()))
    }

    @Test
    fun whatIsNoNoteIsDropped() {
        assertEquals(emptyMap<String, String>(), decodeLauncherNotes(null))
        assertEquals(emptyMap<String, String>(), decodeLauncherNotes("not json"))
        assertEquals(mapOf(mail to "kept"), decodeLauncherNotes("""{"com.mail":"kept","a":" ","b":[1],"":"x","c":null}"""))
    }
}
