package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.notes.NoteStore
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.SmartChipSettings
import com.wasimaster.wmkeyboard.core.tools.NoteLines
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/**
 * A note the app locks, archives or deletes stops being offered by the
 * lines-from-notes chip (#1099).
 *
 * The app changes notes through a [NoteStore] of its own. The keyboard saw
 * the file's new time, read the lines again from its own old notes, and kept
 * them as the new file's, so the note's lines stayed on offer. Only what that
 * code had too is used here, so this test can be run against it, and fails.
 */
@RunWith(RobolectricTestRunner::class)
class NoteLineStaleNotesTest {

    private val service = GlideKeyboard(RecordingEditor()).also(::plantPersonalStores)
    private val file = File(service.filesDir, NoteStore.FILE_PATH)
    private val state = seedState(
        service,
        glideReadyState(
            settings = KeyboardSettings(learnFromTyping = false, smartChips = SmartChipSettings(noteLines = true)),
        ),
    )

    private fun lines(): NoteLines? {
        val read = WMKeyboardService::class.java.getDeclaredMethod("noteLinesFor", KeyboardUiState::class.java)
        read.isAccessible = true
        return read.invoke(service, state) as NoteLines?
    }

    private fun offers(start: String): Boolean = lines()?.match(start, truncated = false) != null

    private fun changedInTheApp(change: NoteStore.(Long) -> Unit) {
        val app = NoteStore(file)
        val note = app.add("The secret line is here\nAnd the one after it")
        app.add("An open line is here\nAnd its own next one")
        app.save()
        // The keyboard's notes, read from the file as it is now.
        WMKeyboardService::class.java.getDeclaredField("noteStore").let { field ->
            field.isAccessible = true
            field.set(service, NoteStore(file))
        }
        settle { offers("the secret line") }
        assertTrue("the note is offered while it may be", offers("the secret line"))

        app.change(note.id)
        app.save()
        // As if a little later: a write inside one tick of the file's time is not a change it can see.
        assertTrue(file.setLastModified(file.lastModified() + 2_000))

        assertFalse("offered before the file was read again", offers("the secret line"))
        settle { offers("an open line") && !offers("the secret line") }
        assertTrue("the other note is still offered", offers("an open line"))
        assertFalse("offered after the file was read again", offers("the secret line"))
    }

    @Test
    fun `a note locked in the app`() = changedInTheApp { setLocked(it, true) }

    @Test
    fun `a note archived in the app`() = changedInTheApp { setArchived(it, true) }

    @Test
    fun `a note put in the trash in the app`() = changedInTheApp { trash(it) }

    @Test
    fun `a note deleted in the app`() = changedInTheApp { deleteForever(it) }
}
