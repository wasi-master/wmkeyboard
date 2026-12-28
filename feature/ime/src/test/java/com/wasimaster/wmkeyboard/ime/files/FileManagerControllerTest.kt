package com.wasimaster.wmkeyboard.ime.files

import com.wasimaster.wmkeyboard.ime.PanelMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.shadows.ShadowEnvironment
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.lang.reflect.Proxy

/**
 * What an idle keyboard lets go of in the Files tool: the folders gone
 * through, never the one that is open, which would come back blank and at its top.
 */
@RunWith(RobolectricTestRunner::class)
class FileManagerControllerTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var controller: FileManagerController
    private lateinit var first: File
    private lateinit var second: File

    private val host = Proxy.newProxyInstance(
        javaClass.classLoader,
        arrayOf(FileManagerController.Host::class.java),
    ) { _, method, _ ->
        when (method.name) {
            "prefs" -> FilePrefs()
            "twoPanes", "secureField", "hasField" -> false
            else -> null
        }
    } as FileManagerController.Host

    private val pane get() = controller.state.value.panes[0]
    private val names get() = pane.entries.map { it.name }

    @Before
    fun twoFoldersRead() {
        // The access check looks at the first shared volume, and Robolectric starts with none.
        ShadowEnvironment.addExternalDir("shared")
        first = temp.newFolder("first").apply { resolve("a.txt").writeText("a") }
        second = temp.newFolder("second").apply { resolve("b.txt").writeText("bb") }
        controller = FileManagerController(RuntimeEnvironment.getApplication(), scope, host)
        controller.startBrowse(locked = false)
        setOpen()
        grantAccess()
        read(first, "a.txt")
        read(second, "b.txt")
    }

    @After
    fun tearDown() = scope.cancel()

    @Test
    fun `the open folder is still there when the keyboard comes back`() {
        controller.trimMemory()
        controller.onKeyboardShown()
        // At once, before anything is read.
        assertEquals(listOf("b.txt"), names)
        assertEquals(false, pane.loading)
    }

    @Test
    fun `a folder left behind is read again`() {
        controller.trimMemory()
        controller.callbacks.onAction(FileAction.OpenFolder(first.path))
        assertEquals(emptyList<String>(), names)
        assertTrue(pane.loading)
    }

    @Test
    fun `closed, the tool keeps no folder`() {
        controller.onPanelClose()
        controller.trimMemory()
        comeBack(onScreen = false)
        assertEquals(FileView.Folder(second.path), pane.view)
        assertEquals(emptyList<String>(), names)
        assertTrue(pane.loading)
    }

    @Test
    fun `held for a trip to another app, the folder is still there`() {
        controller.holdForMove(byScreen = true)
        controller.onPanelClose()
        controller.trimMemory()
        comeBack(onScreen = true)
        assertEquals(listOf("b.txt"), names)
        assertEquals(false, pane.loading)
    }

    @Test
    fun `the picked files' sizes add up from folder to folder`() {
        controller.callbacks.onAction(FileAction.Hold(pane.entries.single()))
        assertEquals(2L, controller.state.value.selectionBytes)
        read(first, "a.txt")
        assertEquals(2L, controller.state.value.selectionBytes)
        controller.callbacks.onAction(FileAction.Tap(pane.entries.single()))
        assertEquals(3L, controller.state.value.selectionBytes)
        controller.callbacks.onAction(FileAction.Tap(pane.entries.single()))
        assertEquals(2L, controller.state.value.selectionBytes)
        // The file listed here and not picked is not kept.
        assertEquals(setOf(second.resolve("b.txt").path), sizesKept())
    }

    @Test
    fun `a file picked before a move keeps its size through a pick made meanwhile`() {
        controller.callbacks.onAction(FileAction.Hold(pane.entries.single()))
        controller.holdForMove(byScreen = true)
        controller.onPanelClose()
        // Another tool asks for a file, and one is picked for it in the other folder.
        controller.start(FilePickRequest.SendFiles, PanelMode.SEND_FILES)
        setOpen()
        read(first, "a.txt")
        controller.callbacks.onAction(FileAction.Hold(pane.entries.single()))
        assertEquals(1L, controller.state.value.selectionBytes)
        controller.onPanelClose()
        comeBack(onScreen = true)
        assertEquals(2L, controller.state.value.selectionBytes)
        grantAccess()
        read(first, "a.txt")
        controller.callbacks.onAction(FileAction.Tap(pane.entries.single()))
        assertEquals(3L, controller.state.value.selectionBytes)
    }

    private fun sizesKept(): Set<Any?> = FileManagerController::class.java.getDeclaredField("knownSizes")
        .apply { isAccessible = true }
        .let { (it.get(controller) as Map<*, *>).keys.toSet() }

    private fun comeBack(onScreen: Boolean) {
        controller.startBrowse(locked = false, onScreen = onScreen)
        setOpen()
        controller.onKeyboardShown()
    }

    /** As if All files access had been given; [FileManagerController.onKeyboardShown] looks again and finds it is not. */
    @Suppress("UNCHECKED_CAST")
    private fun grantAccess() =
        (controller.state as MutableStateFlow<FileManagerUi>).update { it.copy(access = true) }

    /** What onPanelOpen marks, without its look for add-ons, which may go to the network. */
    private fun setOpen() = FileManagerController::class.java.getDeclaredField("open")
        .apply { isAccessible = true }
        .setBoolean(controller, true)

    private fun read(folder: File, file: String) {
        controller.callbacks.onAction(FileAction.OpenFolder(folder.path))
        val deadline = System.nanoTime() + WAIT_NS
        while ((pane.loading || names != listOf(file)) && System.nanoTime() < deadline) {
            ShadowLooper.idleMainLooper()
            Thread.sleep(POLL_MS)
        }
        assertEquals(listOf(file), names)
    }

    private companion object {
        const val WAIT_NS = 10_000_000_000L
        const val POLL_MS = 10L
    }
}
