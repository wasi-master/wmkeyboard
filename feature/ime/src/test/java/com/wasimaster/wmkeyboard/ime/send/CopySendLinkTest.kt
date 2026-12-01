package com.wasimaster.wmkeyboard.ime.send

import android.content.ClipboardManager
import android.content.Context
import com.wasimaster.wmkeyboard.ime.KeyboardClipboard
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** A Send link copied outside the keyboard's panel follows private copies. */
@RunWith(RobolectricTestRunner::class)
class CopySendLinkTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @After
    fun reset() {
        KeyboardClipboard.isPrivate = false
    }

    @Test
    fun `a link stays off the system clipboard while copies are private`() {
        KeyboardClipboard.isPrivate = true
        assertTrue(runBlocking { copySendLink(context, "https://send.example/1") })
        assertEquals("https://send.example/1", KeyboardClipboard.held)
        val system = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        assertNull(system.primaryClip)
    }
}
