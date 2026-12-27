package com.wasimaster.wmkeyboard.ime.pointer

import android.content.Context
import android.view.View
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The mouse pointer in a window that has to grow for it first (low memory mode). */
@RunWith(RobolectricTestRunner::class)
class PointerControllerTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val decor = View(context).apply { layout(0, 0, 1080, 800) }
    private var boardTop = 0
    private var ahead = 0
    private var allowed = true
    private val pointer = PointerController(
        context = context,
        scope = CoroutineScope(Dispatchers.Unconfined),
        decor = { decor },
        boardTop = { boardTop },
        roomAhead = { ahead },
        allowed = { allowed },
    )

    @Test
    fun `it is offered while the window grows and placed once the band is there`() {
        ahead = 1500
        assertTrue(pointer.offered())
        pointer.begin()
        assertFalse("nowhere to put it yet", pointer.active)
        assertFalse(pointer.roomArrived())

        decor.layout(0, 0, 1080, 2300)
        boardTop = 1500
        assertTrue(pointer.roomArrived())
        pointer.begin()
        assertTrue(pointer.active)
        assertFalse("asked for once", pointer.roomArrived())
    }

    @Test
    fun `closing the trackpad ends the wait`() {
        ahead = 1500
        pointer.begin()
        pointer.end()
        boardTop = 1500
        assertFalse(pointer.roomArrived())
    }

    @Test
    fun `a window that stays as it is waits for nothing`() {
        assertFalse(pointer.offered())
        pointer.begin()
        assertFalse(pointer.active)
        boardTop = 1500
        assertFalse(pointer.roomArrived())
        assertTrue(pointer.offered())
        pointer.begin()
        assertTrue(pointer.active)
    }

    @Test
    fun `room ahead does not open it where the mouse may not run`() {
        ahead = 1500
        allowed = false
        assertFalse(pointer.offered())
    }
}
