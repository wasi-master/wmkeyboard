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
 * The faded text's view fills the window, so in one that wraps its content (a
 * glass theme, low memory mode, the full-height window switched off) it would
 * stretch it back to the whole screen. It must not.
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
    fun `it asks for no height of its own`() {
        assertEquals(0, heightFor(MeasureSpec.AT_MOST))
        assertEquals(0, heightFor(MeasureSpec.UNSPECIFIED))
        assertEquals("a window of set height is filled", HEIGHT, heightFor(MeasureSpec.EXACTLY))
    }

    @Test
    fun `a window that turns short and tall again is followed`() {
        assertEquals(HEIGHT, heightFor(MeasureSpec.EXACTLY))
        assertEquals(0, heightFor(MeasureSpec.AT_MOST))
        assertEquals(HEIGHT, heightFor(MeasureSpec.EXACTLY))
    }

    private companion object {
        const val WIDTH = 1080
        const val HEIGHT = 2300
    }
}
