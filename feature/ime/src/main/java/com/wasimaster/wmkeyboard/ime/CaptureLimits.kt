package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.clipboard.effectiveMaxTextChars
import com.wasimaster.wmkeyboard.ime.vault.VaultController
import com.wasimaster.wmkeyboard.ime.vault.VaultTextField

/**
 * How much text the keyboard's own editors take, and what happens at the end
 * of the room (#1588): an edit that does not fit is refused whole, with a
 * message, where the box used to drop the end of its text and save that.
 *
 * Only the boxes that hold somebody's writing. A name, a label or a search is
 * cut to its length by its own setter, where the cut is in plain sight.
 */
object CaptureLimits {

    /**
     * Whether an edit taking a text from [before] characters to [after] is
     * refused in a box with room for [limit]. Text already past the limit
     * (a long clip opened to edit) can still get shorter, or change at the
     * same length: only an edit that makes it longer has no room.
     */
    fun refuses(before: Int, after: Int, limit: Int): Boolean = after > limit && after > before

    /**
     * The room in the box [target] names, or null for a box that is not one
     * of the editors. [maxClipChars] is the clipboard history's own
     * Longest clip kept, 0 for none: a clip's text is saved back into the
     * history, which would cut what went past it.
     */
    internal fun of(state: KeyboardUiState, target: CaptureTarget, maxClipChars: Int): Int? = when (target) {
        CaptureTarget.NOTE_BODY -> NoteEdit.EDITOR_MAX_LENGTH
        CaptureTarget.CLIP_WRITE -> ClipEdit.MAX_LENGTH
        // The clip's text, its caption and its tags; its name is cut by its own setter.
        CaptureTarget.CLIP_EDIT -> when {
            state.clipEdit?.name == true -> null
            state.clipEdit?.text == true || state.clipEdit?.caption == true -> clipRoom(maxClipChars)
            else -> ClipEdit.MAX_LENGTH
        }
        // The prefix and the template share this target, and have their own limit.
        CaptureTarget.CLIP_BASE ->
            if (state.clipCombine?.focused == ClipCombineField.RESULT) clipRoom(maxClipChars) else null
        CaptureTarget.VAULT_TEXT ->
            if (state.vaultText?.field == VaultTextField.NAME) null else VaultController.TEXT_MAX
        else -> null
    }

    private fun clipRoom(maxClipChars: Int): Int = minOf(ClipEdit.MAX_LENGTH, effectiveMaxTextChars(maxClipChars))
}
