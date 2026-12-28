package com.wasimaster.wmkeyboard.ime

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * While copies are private, text the keyboard copies must not reach the system
 * clipboard, where other apps can read it. [KeyboardClipboard] sees to that,
 * and [ClipboardWriteGate] on its own does not. Files, Kaomoji, Music, the
 * shared board and Send's notification each called the gate directly and
 * shipped that way. This reads the sources, so the next one fails here.
 */
class PrivateCopyPathsTest {

    private val root = File("../feature/ime/src/main/java/com/wasimaster/wmkeyboard")

    private fun writes(file: File): Int = Regex("ClipboardWriteGate\\.writeText\\(").findAll(file.readText()).count()

    @Test
    fun `a tool copies text through KeyboardClipboard`() {
        assertTrue("sources not found at ${root.absolutePath}", root.isDirectory)
        val offenders = root.walkTopDown()
            .filter { it.extension == "kt" && it.name !in setOf("KeyboardClipboard.kt", "WMKeyboardService.kt") }
            .filter { writes(it) > 0 }
            .map { it.name }
            .toList()
        assertEquals("copy with KeyboardClipboard.copy instead", emptyList<String>(), offenders)
    }

    /**
     * The service's own text writes, each of which has a reason:
     * 1. a clip tapped in the box with no field, when copies aren't private
     * 2. a system copy put back as the rules changed it
     * 3. text arriving from a computer, which the docs say goes there
     * 4. the link a system copy had, put back by Undo
     * 5. a pasted clip moved to the top, when copies aren't private
     * 6. Paste next, when copies aren't private
     * 7. the clip just edited, when it is the one on the clipboard and copies
     *    aren't private (#612)
     *
     * Before changing the number, check that a new write can't put a private
     * copy there.
     */
    @Test
    fun `the service writes text straight to the system clipboard in seven places`() {
        val service = File(root, "ime/WMKeyboardService.kt")
        assertTrue("source not found at ${service.absolutePath}", service.isFile)
        assertEquals(7, writes(service))
    }
}
