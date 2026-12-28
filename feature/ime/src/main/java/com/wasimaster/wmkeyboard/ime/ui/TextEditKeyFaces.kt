package com.wasimaster.wmkeyboard.ime.ui

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.Backspace
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.KeyboardArrowLeft
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.KeyboardArrowRight
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.LastPage
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.ShortText
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.Subject
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.ContentCopy
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.ContentCut
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.ContentPaste
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.KeyboardAlt
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.FirstPage
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.KeyboardArrowDown
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.KeyboardArrowUp
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.KeyboardDoubleArrowDown
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.KeyboardDoubleArrowLeft
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.KeyboardDoubleArrowRight
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.KeyboardDoubleArrowUp
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.SelectAll
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.SwapHoriz
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.DeleteSweep
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.EditNote
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.VerticalAlignBottom
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.VerticalAlignTop
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.core.settings.TextEditAction
import com.wasimaster.wmkeyboard.ime.R

/**
 * What a text-editing key ([com.wasimaster.wmkeyboard.core.layout.KeyAction.Edit])
 * wears: its icon, the word for the ones an icon does not explain, and the
 * spoken name TalkBack reads.
 *
 * These used to be the faces of the text-editing panel's own buttons. The panel
 * is a panel layout now (issue #63) and its keys are ordinary keys drawn by the
 * key grid, so the faces moved here for `KeyContent`, the alternates popup and
 * the layout editor's preview to share.
 */

/** The glyph each operation draws, or null for the ones that read better as a word. */
fun textEditIcon(op: TextEditAction): ImageVector? = when (op) {
    TextEditAction.LEFT -> Icons.AutoMirrored.Outlined.KeyboardArrowLeft
    TextEditAction.RIGHT -> Icons.AutoMirrored.Outlined.KeyboardArrowRight
    TextEditAction.UP -> Icons.Outlined.KeyboardArrowUp
    TextEditAction.DOWN -> Icons.Outlined.KeyboardArrowDown
    TextEditAction.WORD_LEFT -> Icons.Outlined.KeyboardDoubleArrowLeft
    TextEditAction.WORD_RIGHT -> Icons.Outlined.KeyboardDoubleArrowRight
    TextEditAction.PAGE_UP -> Icons.Outlined.KeyboardDoubleArrowUp
    TextEditAction.PAGE_DOWN -> Icons.Outlined.KeyboardDoubleArrowDown
    TextEditAction.HOME -> Icons.Outlined.FirstPage
    TextEditAction.END -> Icons.AutoMirrored.Outlined.LastPage
    TextEditAction.SELECT_ALL -> Icons.Outlined.SelectAll
    TextEditAction.SELECT_WORD -> Icons.AutoMirrored.Outlined.ShortText
    TextEditAction.SELECT_LINE -> Icons.AutoMirrored.Outlined.Subject
    TextEditAction.COPY -> Icons.Outlined.ContentCopy
    TextEditAction.PASTE -> Icons.Outlined.ContentPaste
    TextEditAction.BACKSPACE -> Icons.AutoMirrored.Outlined.Backspace
    // The typing grid's own ⌦ glyph, so the two forward delete keys wear the
    // same face wherever an author puts them (issue #226).
    TextEditAction.FORWARD_DELETE -> KeyboardIcons.ForwardDelete
    TextEditAction.DOC_START -> Icons.Outlined.VerticalAlignTop
    TextEditAction.DOC_END -> Icons.Outlined.VerticalAlignBottom
    TextEditAction.CUT -> Icons.Outlined.ContentCut
    TextEditAction.SWAP_SELECTION_END -> Icons.Outlined.SwapHoriz
    TextEditAction.RETYPE_WORD -> Icons.Outlined.EditNote
    // A tie, joining what is on either side of it. Left without an icon the
    // board drew the spoken name, cut off at the key's edge (issue #863).
    TextEditAction.NO_SPACE -> KeyboardIcons.NoSpace
    TextEditAction.NO_SPACE_NEXT -> KeyboardIcons.NoSpaceNext
    // Read as words: a backspace glyph would pass for the plain delete key.
    TextEditAction.DELETE_WORD, TextEditAction.DELETE_WORD_FORWARD -> null
    TextEditAction.DELETE_LINE, TextEditAction.DELETE_LINE_FORWARD, TextEditAction.DELETE_WHOLE_LINE -> null
    TextEditAction.DELETE_TO_START, TextEditAction.DELETE_TO_END -> null
    TextEditAction.CLEAR_FIELD -> Icons.Outlined.DeleteSweep
    TextEditAction.TYPE_CLIPBOARD -> Icons.Outlined.KeyboardAlt
    // Read as words: no icon says "one case up".
    TextEditAction.CASE_UP, TextEditAction.CASE_DOWN -> null
    // Select is a toggle rather than a move: it reads as a word, and being lit
    // is what says it is on.
    TextEditAction.SELECT -> null
}

/** The word on a key whose operation has no icon. */
@Composable
internal fun textEditLabel(op: TextEditAction): String = when (op) {
    TextEditAction.SELECT -> stringResource(R.string.ime_textedit_select_label)
    TextEditAction.SELECT_ALL -> stringResource(CommonR.string.common_select_all)
    TextEditAction.COPY -> stringResource(CommonR.string.common_copy)
    TextEditAction.PASTE -> stringResource(CommonR.string.common_paste)
    TextEditAction.CUT -> stringResource(CommonR.string.common_cut)
    else -> stringResource(textEditDescription(op))
}

/** The spoken name of each operation. */
@StringRes
internal fun textEditDescription(op: TextEditAction): Int = when (op) {
    TextEditAction.LEFT -> R.string.ime_textedit_left_desc
    TextEditAction.RIGHT -> R.string.ime_textedit_right_desc
    TextEditAction.UP -> R.string.ime_textedit_up_desc
    TextEditAction.DOWN -> R.string.ime_textedit_down_desc
    TextEditAction.WORD_LEFT -> R.string.ime_textedit_word_left_desc
    TextEditAction.WORD_RIGHT -> R.string.ime_textedit_word_right_desc
    TextEditAction.PAGE_UP -> R.string.ime_textedit_page_up_desc
    TextEditAction.PAGE_DOWN -> R.string.ime_textedit_page_down_desc
    TextEditAction.HOME -> R.string.ime_textedit_home_desc
    TextEditAction.END -> R.string.ime_textedit_end_desc
    TextEditAction.SELECT -> R.string.ime_textedit_select_desc
    TextEditAction.SELECT_ALL -> CommonR.string.common_select_all
    TextEditAction.SELECT_WORD -> R.string.ime_textedit_select_word_desc
    TextEditAction.SELECT_LINE -> R.string.ime_textedit_select_line_desc
    TextEditAction.COPY -> CommonR.string.common_copy
    TextEditAction.PASTE -> CommonR.string.common_paste
    TextEditAction.BACKSPACE -> CommonR.string.common_delete
    TextEditAction.FORWARD_DELETE -> R.string.ime_key_forward_delete
    TextEditAction.DOC_START -> R.string.ime_textedit_doc_start_desc
    TextEditAction.DOC_END -> R.string.ime_textedit_doc_end_desc
    TextEditAction.CUT -> CommonR.string.common_cut
    TextEditAction.SWAP_SELECTION_END -> R.string.ime_textedit_swap_selection_end_desc
    TextEditAction.RETYPE_WORD -> R.string.ime_textedit_retype_word_desc
    TextEditAction.NO_SPACE -> R.string.ime_textedit_no_space_desc
    TextEditAction.NO_SPACE_NEXT -> R.string.ime_textedit_no_space_next_desc
    TextEditAction.DELETE_WORD -> R.string.ime_textedit_delete_word_desc
    TextEditAction.DELETE_WORD_FORWARD -> R.string.ime_textedit_delete_word_forward_desc
    TextEditAction.DELETE_LINE -> R.string.ime_textedit_delete_line_desc
    TextEditAction.DELETE_LINE_FORWARD -> R.string.ime_textedit_delete_line_forward_desc
    TextEditAction.DELETE_WHOLE_LINE -> R.string.ime_textedit_delete_whole_line_desc
    TextEditAction.CLEAR_FIELD -> R.string.ime_tool_clear_field
    TextEditAction.DELETE_TO_START -> R.string.ime_textedit_delete_to_start_desc
    TextEditAction.DELETE_TO_END -> R.string.ime_textedit_delete_to_end_desc
    TextEditAction.TYPE_CLIPBOARD -> R.string.ime_textedit_type_clipboard_desc
    TextEditAction.CASE_UP -> R.string.ime_textedit_case_up_desc
    TextEditAction.CASE_DOWN -> R.string.ime_textedit_case_down_desc
}
