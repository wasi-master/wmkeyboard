package com.wasimaster.wmkeyboard.ime.lock

import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.ime.PanelMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which tools can be locked, and how long a passed check keeps them open (#1811). */
class ToolLockTest {
    private var now = 1_000L
    private val gate = ToolLockGate { now }

    private fun request(
        tool: ToolbarTool = ToolbarTool.CLIPBOARD,
        route: ToolLockRoute = ToolLockRoute.PANEL,
        from: String? = CHAT,
    ) = ToolLockRequest(tool, route, run = tool, from = from)

    private fun keyboardUpWithLock() {
        gate.setLocked(setOf(ToolbarTool.CLIPBOARD, ToolbarTool.NOTES))
        gate.shown(CHAT, SELF)
    }

    @Test
    fun `other ways into a tool share its lock`() {
        assertEquals(ToolbarTool.CLIPBOARD, LockableTools.lockOf(ToolbarTool.RECENT_COPIES))
        assertEquals(ToolbarTool.CLIPBOARD, LockableTools.lockOf(ToolbarTool.CLIPBOARD_SEARCH))
        assertEquals(ToolbarTool.NOTES, LockableTools.lockOf(ToolbarTool.QUICK_NOTE))
        assertEquals(ToolbarTool.NOTES, LockableTools.lockOf(PanelMode.NOTES_VAULT))
        assertEquals(ToolbarTool.WEB_SEARCH, LockableTools.lockOf(PanelMode.IMAGE_SEARCH))
        assertFalse(ToolbarTool.IMAGE_SEARCH in LockableTools.all)
    }

    @Test
    fun `nothing that types can be locked`() {
        for (panel in listOf(PanelMode.NONE, PanelMode.EMOJI, PanelMode.NUMPAD, PanelMode.VOICE, PanelMode.TOOLBOX)) {
            assertNull(panel.name, LockableTools.lockOf(panel))
        }
        assertNull(LockableTools.lockOf(ToolbarTool.PASTE))
    }

    @Test
    fun `ids come back as their tools and others are passed over`() {
        val ids = setOf(LockableTools.idOf(ToolbarTool.NOTES), "screen_backup", "tool_FROM_A_NEWER_BUILD")
        assertEquals(setOf(ToolbarTool.NOTES), LockableTools.fromIds(ids))
        assertTrue(ids.count(LockableTools::isToolId) == 2)
    }

    @Test
    fun `a locked tool is shut until the check is passed`() {
        keyboardUpWithLock()
        assertTrue(gate.shut(ToolbarTool.CLIPBOARD))
        assertFalse(gate.shut(ToolbarTool.CALCULATOR))
        assertFalse(gate.shut(null))
        gate.ask(request())
        assertEquals(request(), gate.passed())
        assertFalse(gate.shut(ToolbarTool.CLIPBOARD))
        assertFalse("one check opens them all", gate.shut(ToolbarTool.NOTES))
        assertEquals(emptySet<ToolbarTool>(), gate.closed.value)
    }

    @Test
    fun `the grant outlives the hide the check causes and ends at the next`() {
        keyboardUpWithLock()
        gate.ask(request())
        gate.hidden()
        gate.passed()
        assertEquals(request(), gate.shown(CHAT, SELF))
        assertNull("opened once", gate.shown(CHAT, SELF))
        assertFalse(gate.shut(ToolbarTool.CLIPBOARD))
        gate.hidden()
        assertTrue(gate.shut(ToolbarTool.CLIPBOARD))
        assertEquals(setOf(ToolbarTool.CLIPBOARD, ToolbarTool.NOTES), gate.closed.value)
    }

    @Test
    fun `the check's own password box is not the return`() {
        keyboardUpWithLock()
        gate.ask(request())
        gate.hidden()
        gate.shown(SELF, SELF)
        gate.passed()
        assertNull(gate.shown(SELF, SELF))
        gate.hidden()
        assertEquals(request(), gate.shown(CHAT, SELF))
    }

    @Test
    fun `a keyboard that never comes back leaves nothing open`() {
        keyboardUpWithLock()
        gate.ask(request())
        gate.hidden()
        gate.passed()
        now += ToolLockGate.RETURN_MS + 1
        assertTrue(gate.shut(ToolbarTool.CLIPBOARD))
        assertNull(gate.shown(CHAT, SELF))
        assertTrue(gate.shut(ToolbarTool.CLIPBOARD))
    }

    @Test
    fun `a box opened with the keyboard down does not leave the keyboard unlocked`() {
        gate.setLocked(setOf(ToolbarTool.CLIPBOARD))
        gate.ask(request(route = ToolLockRoute.BOX))
        gate.passed()
        assertFalse(gate.shut(ToolbarTool.CLIPBOARD))
        now += ToolLockGate.RETURN_MS + 1
        assertNull(gate.shown(CHAT, SELF))
        assertTrue(gate.shut(ToolbarTool.CLIPBOARD))
    }

    @Test
    fun `the tool screen has a pass of its own`() {
        keyboardUpWithLock()
        gate.ask(request(route = ToolLockRoute.SCREEN))
        gate.passed()
        assertFalse(gate.shutOnScreen(ToolbarTool.CLIPBOARD))
        assertTrue("the keyboard stays locked", gate.shut(ToolbarTool.CLIPBOARD))
        assertTrue(gate.shutOnScreen(ToolbarTool.NOTES))
        gate.screenLeft(ToolbarTool.CLIPBOARD)
        assertFalse("a rotation", gate.shutOnScreen(ToolbarTool.CLIPBOARD))
        now += ToolLockGate.SCREEN_BACK_MS + 1
        assertTrue(gate.shutOnScreen(ToolbarTool.CLIPBOARD))
    }

    @Test
    fun `a check turned down is not asked again by itself`() {
        keyboardUpWithLock()
        assertFalse(gate.justCancelled())
        gate.ask(request())
        gate.cancelled()
        assertTrue(gate.justCancelled())
        assertNull(gate.passed())
        assertTrue(gate.shut(ToolbarTool.CLIPBOARD))
        now += ToolLockGate.CANCEL_QUIET_MS + 1
        assertFalse(gate.justCancelled())
    }

    @Test
    fun `locking the phone ends everything`() {
        keyboardUpWithLock()
        gate.ask(request())
        gate.passed()
        gate.phoneLocked()
        assertTrue(gate.shut(ToolbarTool.CLIPBOARD))
        assertNull(gate.shown(CHAT, SELF))
    }

    private companion object {
        const val CHAT = "com.example.chat"
        const val SELF = "com.wasimaster.wmkeyboard"
    }
}
