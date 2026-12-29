package com.wasimaster.wmkeyboard.ime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** What low memory mode's restart finds unfinished in the keyboard's state, and so waits for. */
class UnfinishedWorkTest {

    private val idle = KeyboardUiState()

    @Test
    fun `a keyboard nothing was left in has nothing unfinished`() {
        assertEquals(emptyList<String>(), idle.unfinishedWork())
        assertEquals(emptyList<String>(), idle.copy(panel = PanelMode.EMOJI).unfinishedWork())
    }

    @Test
    fun `everything typed or picked in a tool counts, its panel closed or not`() {
        val chat = idle.aiChat
        listOf(
            "chat draft" to idle.copy(aiChat = chat.copy(draft = "dear")),
            "chat picture" to idle.copy(aiChat = chat.copy(images = listOf("a.jpg"))),
            "chat attachment" to idle.copy(aiChat = chat.copy(attachment = AiChatAttachment("quoted", fromSelection = true))),
            "chat name" to idle.copy(aiChat = chat.copy(renameDraft = "Trip")),
            "reply" to idle.copy(aiReply = idle.aiReply.copy(typed = "their message")),
            "clip being written" to idle.copy(toolText = idle.toolText.copy(clipWrite = "")),
            "clip being edited" to idle.copy(clipEdit = ClipEdit(id = 1, original = "a")),
            "deleted clip" to idle.copy(clipNotices = ClipNotices(undo = ClipUndo(emptyList()))),
            "text to repeat" to idle.copy(textRepeat = idle.textRepeat.copy(text = "ha")),
            "line for a computer" to idle.copy(kde = idle.kde.copy(line = "ls")),
            "folder name" to idle.copy(launcherView = LauncherUi(nameDraft = "Work")),
            "symbols" to idle.copy(symbolPicks = listOf("→")),
        ).forEach { (name, state) -> assertTrue(name, state.unfinishedWork().isNotEmpty()) }
    }

    @Test
    fun `a panel that may hold something of the user's counts while it is open`() {
        listOf(
            PanelMode.TRANSLATE, PanelMode.AI, PanelMode.CALCULATOR, PanelMode.NOTES, PanelMode.PASSWORD_GEN,
            PanelMode.PLUGINS, PanelMode.HANDWRITING, PanelMode.DOC_SCAN,
        ).forEach { assertTrue("$it", idle.copy(panel = it).unfinishedWork().isNotEmpty()) }
    }
}
