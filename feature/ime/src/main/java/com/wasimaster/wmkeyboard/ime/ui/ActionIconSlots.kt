package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.runtime.Composable
import com.wasimaster.wmkeyboard.core.icons.IconSlots
import com.wasimaster.wmkeyboard.core.selection.SelectionMacro
import com.wasimaster.wmkeyboard.core.settings.TextEditAction
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool

/**
 * The toolbar tool that does what [macro] does, or null where no tool does.
 *
 * A selection action has no icon slot of its own: Copy on the selection row and
 * Copy on the toolbar are the same thing to anyone who gave Copy an icon, so the
 * row wears the tool's (issue #1945). Only where the two do the same job; an
 * action that opens something else keeps its own glyph.
 */
internal fun selectionMacroTool(macro: SelectionMacro): ToolbarTool? = when (macro) {
    SelectionMacro.UNDO -> ToolbarTool.UNDO
    SelectionMacro.SELECT_ALL -> ToolbarTool.SELECT_ALL
    SelectionMacro.COPY -> ToolbarTool.COPY
    SelectionMacro.CUT -> ToolbarTool.CUT
    SelectionMacro.PASTE -> ToolbarTool.PASTE
    SelectionMacro.SAVE_NOTE -> ToolbarTool.NOTES
    SelectionMacro.REPEAT -> ToolbarTool.TEXT_REPEAT
    SelectionMacro.SNIPPET -> ToolbarTool.SNIPPETS
    SelectionMacro.REPLACE -> ToolbarTool.FIND_REPLACE
    SelectionMacro.SEARCH -> ToolbarTool.WEB_SEARCH
    SelectionMacro.TRANSLATE -> ToolbarTool.TRANSLATE
    SelectionMacro.GRAMMAR_FIX -> ToolbarTool.GRAMMAR
    SelectionMacro.AI -> ToolbarTool.AI
    SelectionMacro.QR -> ToolbarTool.QR_GEN
    SelectionMacro.CALENDAR -> ToolbarTool.CALENDAR
    else -> null
}

/** The toolbar tool that does what the text-editing key [op] does; see [selectionMacroTool]. */
internal fun textEditTool(op: TextEditAction): ToolbarTool? = when (op) {
    TextEditAction.LEFT -> ToolbarTool.CURSOR_LEFT
    TextEditAction.RIGHT -> ToolbarTool.CURSOR_RIGHT
    TextEditAction.UP -> ToolbarTool.CURSOR_UP
    TextEditAction.DOWN -> ToolbarTool.CURSOR_DOWN
    TextEditAction.WORD_LEFT -> ToolbarTool.CURSOR_WORD_LEFT
    TextEditAction.WORD_RIGHT -> ToolbarTool.CURSOR_WORD_RIGHT
    TextEditAction.HOME -> ToolbarTool.CURSOR_HOME
    TextEditAction.END -> ToolbarTool.CURSOR_END
    TextEditAction.PAGE_UP -> ToolbarTool.PAGE_UP
    TextEditAction.PAGE_DOWN -> ToolbarTool.PAGE_DOWN
    TextEditAction.SELECT_WORD -> ToolbarTool.SELECT_WORD
    TextEditAction.SELECT_LINE -> ToolbarTool.SELECT_LINE
    TextEditAction.SELECT_ALL -> ToolbarTool.SELECT_ALL
    TextEditAction.COPY -> ToolbarTool.COPY
    TextEditAction.CUT -> ToolbarTool.CUT
    TextEditAction.PASTE -> ToolbarTool.PASTE
    TextEditAction.CLEAR_FIELD -> ToolbarTool.CLEAR_FIELD
    TextEditAction.TYPE_CLIPBOARD -> ToolbarTool.TYPE_CLIPBOARD
    else -> null
}

/** The slot of [tool] when the user or their icon pack replaced its icon; null while it wears the shipped one. */
@Composable
internal fun replacedSlotOf(tool: ToolbarTool?): String? {
    val slot = tool?.let(IconSlots::forTool) ?: return null
    return slot.takeIf { LocalIconSet.current.resolve(it) != null }
}
