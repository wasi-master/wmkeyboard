package com.wasimaster.wmkeyboard.ime

/**
 * Panels that hold nothing the user made: what they show is read back from
 * the disk or the phone when they open again. A panel that is not here counts
 * as unfinished work, so a new one is safe before anybody thinks about it.
 */
private val PanelsWithNothingToLose = setOf(
    PanelMode.NONE, PanelMode.EMOJI, PanelMode.SYMBOLS, PanelMode.CUSTOM_LAYOUTS, PanelMode.NUMPAD,
    PanelMode.TEXT_EDIT, PanelMode.TRACKPAD, PanelMode.TOOLBOX, PanelMode.CLIPBOARD, PanelMode.SNIPPETS,
    PanelMode.GIF, PanelMode.STICKER, PanelMode.MODES, PanelMode.THEMES, PanelMode.SOUND_HAPTICS,
    PanelMode.COMPASS, PanelMode.LEVEL, PanelMode.MOON_PHASE, PanelMode.WEATHER, PanelMode.MEDIA_CONTROL,
)

/**
 * What the user typed or picked in the keyboard's own tools and that lives
 * only in this state, in words for the log. Ending the process would lose it,
 * so low memory mode's restart waits while there is any. Most of it outlives
 * its panel on purpose: a chat draft is there when the panel opens again.
 */
internal fun KeyboardUiState.unfinishedWork(): List<String> = buildList {
    if (panel !in PanelsWithNothingToLose) add("the $panel panel")
    if (toolText != ToolTextEntries()) add("a tool's text box")
    if (aiChat.hasDraft) add("an AI chat draft")
    if (aiReply.entries.isNotEmpty() || aiReply.typed.isNotBlank() || aiReply.candidates.isNotEmpty()) add("an AI reply")
    if (clipEdit != null || clipCombine != null) add("a clip being edited")
    if (clipboardUndo != null) add("deleted clips that can come back")
    if (notes.editing != null || notes.undo != null) add("a note")
    if (textRepeat.text.isNotEmpty() || textRepeat.run != null) add("a text to repeat")
    if (handwriting.strokes.isNotEmpty()) add("handwriting")
    if (kde.line.isNotEmpty()) add("a line for a computer")
    if (launcherView.nameDraft != null || launcherView.note != null) add("a note on an app")
    if (learnFromText != null) add("words to learn")
    // Written as the keyboard hides, and let go of once they are stored.
    if (symbolPicks.isNotEmpty()) add("symbols not stored yet")
}

/** Something waits to be sent with the next message, or a chat is being renamed. */
private val AiChatUi.hasDraft: Boolean
    get() = draft.isNotEmpty() || attachment != null || images.isNotEmpty() || files.isNotEmpty() || renameDraft.isNotEmpty()
