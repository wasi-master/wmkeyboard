package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.notes.NoteStore
import com.wasimaster.wmkeyboard.ime.vault.VaultController
import com.wasimaster.wmkeyboard.ime.vault.VaultTextEntry
import com.wasimaster.wmkeyboard.ime.vault.VaultTextField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The keyboard's own editors refuse what has no room, and never cut it (#1588). */
class CaptureLimitsTest {

    private val limit = NoteEdit.EDITOR_MAX_LENGTH

    @Test
    fun `an edit up to the limit goes in, one past it is refused whole`() {
        assertFalse(CaptureLimits.refuses(limit - 1, limit, limit))
        assertTrue(CaptureLimits.refuses(limit, limit + 1, limit))
        assertTrue(CaptureLimits.refuses(0, limit + 1, limit))
    }

    @Test
    fun `text already past the limit can get shorter or keep its length`() {
        assertFalse(CaptureLimits.refuses(limit * 2, limit * 2 - 1, limit))
        assertFalse(CaptureLimits.refuses(limit * 2, limit * 2, limit))
        assertTrue(CaptureLimits.refuses(limit * 2, limit * 2 + 1, limit))
        assertFalse(CaptureLimits.refuses(NoteStore.MAX_BODY_CHARS, NoteStore.MAX_BODY_CHARS - 1, NoteStore.MAX_BODY_CHARS))
    }

    @Test
    fun `the editors have a limit and the other boxes do not`() {
        val state = KeyboardUiState()
        assertEquals(limit, CaptureLimits.of(state, CaptureTarget.NOTE_BODY, 0))
        assertEquals(ClipEdit.MAX_LENGTH, CaptureLimits.of(state, CaptureTarget.CLIP_WRITE, 0))
        assertNull(CaptureLimits.of(state, CaptureTarget.NOTE_TITLE, 0))
        assertNull(CaptureLimits.of(state, CaptureTarget.CLIPBOARD_SEARCH, 0))
        assertNull(CaptureLimits.of(state, CaptureTarget.AI_CHAT, 0))
    }

    @Test
    fun `a clip's text stops at the shorter of the editor and Longest clip kept`() {
        val text = KeyboardUiState(clipEdit = ClipEdit(id = 1, original = "text"))
        assertEquals(ClipEdit.MAX_LENGTH, CaptureLimits.of(text, CaptureTarget.CLIP_EDIT, 0))
        assertEquals(1_000, CaptureLimits.of(text, CaptureTarget.CLIP_EDIT, 1_000))
        assertEquals(ClipEdit.MAX_LENGTH, CaptureLimits.of(text, CaptureTarget.CLIP_EDIT, 100_000))
        // A picture's caption is kept like a text, so it has a text's room.
        val caption = KeyboardUiState(clipEdit = ClipEdit(id = 1, original = "", caption = true))
        assertEquals(1_000, CaptureLimits.of(caption, CaptureTarget.CLIP_EDIT, 1_000))
        // Tags have the editor's limit only, and a name is cut by its own setter.
        val tags = KeyboardUiState(clipEdit = ClipEdit(id = 1, original = "", tags = true))
        assertEquals(ClipEdit.MAX_LENGTH, CaptureLimits.of(tags, CaptureTarget.CLIP_EDIT, 1_000))
        val name = KeyboardUiState(clipEdit = ClipEdit(id = 1, original = "", name = true))
        assertNull(CaptureLimits.of(name, CaptureTarget.CLIP_EDIT, 1_000))
    }

    @Test
    fun `Combine's result is kept whole, and its rule keeps its own limit`() {
        val draft = ClipCombineDraft(ids = listOf(1, 2), joiner = "", focused = ClipCombineField.RESULT)
        val long = "x".repeat(ClipEdit.MAX_LENGTH * 2)
        assertEquals(long, draft.withFocusedText(long).result)
        assertEquals(ClipEdit.MAX_LENGTH, CaptureLimits.of(KeyboardUiState(clipCombine = draft), CaptureTarget.CLIP_BASE, 0))
        val base = draft.copy(focused = ClipCombineField.BASE)
        assertEquals(ClipCombineDraft.MAX_LENGTH, base.withFocusedText(long).base.length)
        assertNull(CaptureLimits.of(KeyboardUiState(clipCombine = base), CaptureTarget.CLIP_BASE, 0))
    }

    @Test
    fun `a vault note and a capture have a limit, a new note's name does not`() {
        fun limitOf(field: VaultTextField) = CaptureLimits.of(
            KeyboardUiState(toolText = ToolTextEntries(vault = VaultTextEntry(field))),
            CaptureTarget.VAULT_TEXT,
            0,
        )
        assertEquals(VaultController.TEXT_MAX, limitOf(VaultTextField.BODY))
        assertEquals(VaultController.TEXT_MAX, limitOf(VaultTextField.CAPTURE))
        assertNull(limitOf(VaultTextField.NAME))
    }
}
