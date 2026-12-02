package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.clipboard.ClipItem
import com.wasimaster.wmkeyboard.core.clipboard.ClipKind
import com.wasimaster.wmkeyboard.core.notes.Note
import com.wasimaster.wmkeyboard.core.tools.NoteLineExtra
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which notes and clips the lines-from-notes chip may read (#1099). */
class NoteLineTextsTest {

    private val now = 1_000_000L
    private val kept = 100L

    private fun clip(id: Long, text: String = "Line one $id\nLine two $id", timestamp: Long = now) =
        ClipItem(id = id, text = text, timestamp = timestamp)

    private fun usable(clip: ClipItem, expiry: Long = kept) = NoteLineTexts.usable(clip, expiry, now)

    @Test
    fun `a locked, archived or trashed note is never read`() {
        val notes = listOf(
            Note(id = 1, body = "Open one\nIts next line"),
            Note(id = 2, body = "Locked", locked = true),
            Note(id = 3, body = "Archived", archived = true),
            Note(id = 4, body = "Trashed", deletedAt = now),
            Note(id = 5, body = "Named", title = "Title"),
        )
        val texts = NoteLineTexts.ofNotes(notes)
        assertEquals(listOf(1L, 5L), texts.map { it.id })
        assertEquals("Open one\nIts next line", texts[0].body)
        assertEquals("Title", texts[1].name)
        assertTrue(texts.none { it.clip })
    }

    @Test
    fun `a sensitive clip is never read, however it is kept`() {
        assertTrue(usable(clip(1)))
        val secret = clip(1).copy(sensitive = true)
        assertFalse(usable(secret))
        assertFalse(usable(secret.copy(pinned = true)))
        assertFalse(usable(secret.copy(shelf = "work")))
        assertFalse(usable(secret, expiry = 0))
    }

    @Test
    fun `a clip past its time is not read, unless it is kept`() {
        assertTrue(usable(clip(1, timestamp = now - kept)))
        val old = clip(1, timestamp = now - kept - 1)
        assertFalse(usable(old))
        assertTrue(usable(old, expiry = 0))
        assertTrue(usable(old.copy(pinned = true)))
        assertTrue(usable(old.copy(shelf = "work")))
    }

    @Test
    fun `only clips of text are read`() {
        val textual = setOf(ClipKind.TEXT, ClipKind.HTML, ClipKind.LINK)
        for (kind in ClipKind.entries) assertEquals("$kind", kind in textual, usable(clip(1).copy(kind = kind)))
    }

    @Test
    fun `clips need the choice, a field that is not private and an open clipboard`() {
        val on = setOf(NoteLineExtra.CLIPS)
        assertTrue(NoteLineTexts.mayReadClips(on, privateField = false) { true })
        assertFalse(NoteLineTexts.mayReadClips(on, privateField = false) { false })
        // Not even asked when the answer is no already.
        fun asked(): Boolean = throw AssertionError("asked whether the clipboard is open")
        assertFalse(NoteLineTexts.mayReadClips(on, privateField = true) { asked() })
        val rest = NoteLineExtra.entries.toSet() - NoteLineExtra.CLIPS
        assertFalse(NoteLineTexts.mayReadClips(rest, privateField = false) { asked() })
        assertFalse(NoteLineTexts.mayReadClips(emptySet(), privateField = false) { asked() })
    }

    @Test
    fun `an incognito field is private for the clips unless they are asked for there too`() {
        assertTrue(NoteLineTexts.privateForClips(secureField = false, incognito = true, alsoInIncognito = false))
        assertFalse(NoteLineTexts.privateForClips(secureField = false, incognito = true, alsoInIncognito = true))
        assertFalse(NoteLineTexts.privateForClips(secureField = false, incognito = false, alsoInIncognito = false))
        // A password field never, whatever was asked for.
        for (incognito in listOf(true, false)) {
            assertTrue(NoteLineTexts.privateForClips(secureField = true, incognito = incognito, alsoInIncognito = true))
        }
    }

    @Test
    fun `kept clips come first and then the newest`() {
        val clips = listOf(
            clip(1, timestamp = 10),
            clip(2, timestamp = 30),
            clip(3, timestamp = 5).copy(pinned = true),
            clip(4, timestamp = 7).copy(shelf = "work"),
            clip(5, timestamp = 20),
        )
        val texts = NoteLineTexts.ofClips(clips, marks = "")
        assertEquals(listOf(4L, 3L, 2L, 5L, 1L), texts.map { it.id })
        assertTrue(texts.all { it.clip })
    }

    @Test
    fun `a clip needs a line break or a mark`() {
        val clips = listOf(clip(1, text = "one; two"), clip(2, text = "just one"))
        fun read(marks: String) = NoteLineTexts.ofClips(clips, marks).map { it.id }
        assertEquals(emptyList<Long>(), read(""))
        assertEquals(listOf(1L), read(";"))
        // A space typed between the marks is not one.
        assertEquals(listOf(1L), read(". ;"))
        assertEquals(emptyList<Long>(), read(" "))
    }

    @Test
    fun `no more than so many clips are read`() {
        val clips = (1L..NoteLineTexts.MAX_CLIPS + 5L).map { clip(it, timestamp = it) }
        val texts = NoteLineTexts.ofClips(clips, marks = "")
        assertEquals(NoteLineTexts.MAX_CLIPS, texts.size)
        assertEquals(NoteLineTexts.MAX_CLIPS + 5L, texts.first().id)
        assertEquals(6L, texts.last().id)
    }

    @Test
    fun `a clip too long for what is left is skipped whole`() {
        fun long(chars: Int) = "a\n" + "b".repeat(chars - 2)
        val most = NoteLineTexts.MAX_CLIP_CHARS
        val clips = listOf(
            clip(1, text = long(most - 100), timestamp = 4),
            clip(2, text = long(101), timestamp = 3),
            clip(3, text = long(100), timestamp = 2),
            clip(4, timestamp = 1),
        )
        val texts = NoteLineTexts.ofClips(clips, marks = "")
        assertEquals(listOf(1L, 3L), texts.map { it.id })
        assertEquals(most, texts.sumOf { it.body.length })
    }

    @Test
    fun `a clip goes by its name, or the start of its first line`() {
        fun name(clip: ClipItem) = NoteLineTexts.ofClips(listOf(clip), marks = "").single().name
        assertEquals("Address", name(clip(1).copy(name = "Address")))
        assertEquals("Line one 1", name(clip(1)))
        assertEquals("First", name(clip(1, text = "\n  First\nSecond")))
        assertEquals("x".repeat(80), name(clip(1, text = "x".repeat(500) + "\nSecond")))
    }

    @Test
    fun `the clips kept are the ones that may be read`() {
        val all = listOf(clip(1), clip(2).copy(sensitive = true), clip(3, timestamp = now - kept - 1), clip(4))
        assertEquals(listOf(1L, 4L), NoteLineTexts.Clips(all, kept, now).readable.map { it.id })
    }

    @Test
    fun `the stamp changes with any clip that may be read`() {
        fun stamp(vararg clips: ClipItem) = NoteLineTexts.Clips(clips.toList(), kept, now).stamp
        val one = clip(1)
        val base = stamp(one, clip(2))
        assertEquals(base, stamp(clip(1), clip(2)))
        val changed = mapOf(
            "deleted" to stamp(one),
            "added" to stamp(one, clip(2), clip(3)),
            "edited" to stamp(one.copy(text = "Line one 1\nLine two!1", editedAt = now), clip(2)),
            "sensitive" to stamp(one.copy(sensitive = true), clip(2)),
            "expired" to stamp(clip(1, timestamp = now - kept - 1), clip(2)),
            "pinned" to stamp(one.copy(pinned = true), clip(2)),
            "named" to stamp(one.copy(name = "Address"), clip(2)),
            "copied again" to stamp(clip(1, timestamp = now - 1), clip(2)),
        )
        for ((what, stamp) in changed) assertNotEquals(what, base, stamp)
    }

    @Test
    fun `what was worked out holds for the same list until a clip expires`() {
        val all = listOf(clip(1, timestamp = now - 40), clip(2), clip(3).copy(pinned = true))
        val clips = NoteLineTexts.Clips(all, kept, now)
        assertTrue(clips.isFor(all, kept, now))
        assertTrue(clips.isFor(all, kept, now + 60))
        assertFalse("the first clip has expired", clips.isFor(all, kept, now + 61))
        assertFalse("another expiry", clips.isFor(all, kept + 1, now))
        assertFalse("another list", clips.isFor(all.toMutableList(), kept, now))
        val forever = NoteLineTexts.Clips(all, 0, now)
        assertTrue(forever.isFor(all, 0, Long.MAX_VALUE))
    }
}
