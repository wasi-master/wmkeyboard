package com.wasimaster.wmkeyboard.ime

import android.app.Dialog
import android.content.Context
import android.view.View
import android.view.View.MeasureSpec
import android.view.ViewGroup
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The faded text's view fills the window, so in one that wraps its content it
 * would stretch it back to the whole screen. In low memory mode it must not.
 */
@RunWith(RobolectricTestRunner::class)
class AiGhostMeasureTest {

    private lateinit var overlay: AiGhostOverlay
    private lateinit var ghost: View

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val window = checkNotNull(Dialog(context).window)
        overlay = AiGhostOverlay(context) {}
        assertTrue(overlay.attach(window))
        val content = window.decorView.findViewById<ViewGroup>(android.R.id.content)
        ghost = content.getChildAt(content.childCount - 1)
    }

    private fun heightFor(mode: Int): Int {
        ghost.measure(
            MeasureSpec.makeMeasureSpec(WIDTH, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(HEIGHT, mode),
        )
        assertEquals(WIDTH, ghost.measuredWidth)
        return ghost.measuredHeight
    }

    @Test
    fun `in low memory mode it asks for no height of its own`() {
        overlay.yieldsHeight = true
        assertEquals(0, heightFor(MeasureSpec.AT_MOST))
        assertEquals("a window of set height is filled", HEIGHT, heightFor(MeasureSpec.EXACTLY))
    }

    @Test
    fun `switching the mode is seen under the same measure`() {
        assertEquals(HEIGHT, heightFor(MeasureSpec.AT_MOST))
        overlay.yieldsHeight = true
        assertEquals(0, heightFor(MeasureSpec.AT_MOST))
        overlay.yieldsHeight = false
        assertEquals(HEIGHT, heightFor(MeasureSpec.AT_MOST))
    }

    private companion object {
        const val WIDTH = 1080
        const val HEIGHT = 2300
    }
}
