package com.wasimaster.wmkeyboard.app

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.wasimaster.wmkeyboard.core.settings.DeviceForm
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.theme.ThemeSpec
import com.wasimaster.wmkeyboard.core.util.StartedActivities
import com.wasimaster.wmkeyboard.ime.ui.keyboardPanelOpen
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The layout and theme cards' pictures leave memory once the settings app has
 * been left, and a card drawn after that starts over as on a first visit.
 */
@RunWith(RobolectricTestRunner::class)
class PreviewCacheReleaseTest {

    private val settings = KeyboardSettings()
    private val inputs = PreviewInputs(settings, DeviceForm.PHONE, television = false, environment = "e", widthPx = 100)

    @After
    fun reset() {
        keyboardPanelOpen = { false }
        LayoutPreviewCache.release()
        StartedActivities.releaseIfNoneStarted()
    }

    private fun picture(): ImageBitmap = Bitmap.createBitmap(4, 2, Bitmap.Config.ARGB_8888).asImageBitmap()

    @Test
    fun `leaving the settings app drops a layout card's picture and its key together`() {
        val shown = picture()
        LayoutPreviewCache.noteKey("en_qwerty", inputs, "k")
        LayoutPreviewCache.put("en_qwerty", "k", shown)
        assertSame(shown, LayoutPreviewCache.get("k"))
        assertEquals("k", LayoutPreviewCache.knownKey("en_qwerty", inputs))

        StartedActivities.releaseIfNoneStarted()

        assertNull(LayoutPreviewCache.get("k"))
        assertNull(LayoutPreviewCache.stale("en_qwerty"))
        assertNull(LayoutPreviewCache.knownKey("en_qwerty", inputs))
        // The skeleton's shape is worth keeping, and costs nothing.
        assertEquals(2f, LayoutPreviewCache.lastAspect)
    }

    @Test
    fun `a layout card is kept again on the next visit, and let go of again after it`() {
        val before = SettingsDigest.of(settings)
        repeat(2) {
            LayoutPreviewCache.noteKey("en_qwerty", inputs, "k")
            LayoutPreviewCache.putProvisional("en_qwerty", "k", picture())
            assertNotNull(LayoutPreviewCache.stale("en_qwerty"))
            LayoutPreviewCache.put("en_qwerty", "k", picture())
            assertNotNull(LayoutPreviewCache.stale("en_qwerty"))
            StartedActivities.releaseIfNoneStarted()
            assertNull(LayoutPreviewCache.stale("en_qwerty"))
        }
        // The key a saved picture is found by comes out the same.
        assertEquals(before, SettingsDigest.of(settings))
    }

    @Test
    fun `theme cards stay while the keyboard has a panel open`() {
        val theme = ThemeSpec(id = "t", name = "t")
        val shown = picture()
        ThemePreviewCache.put(theme, null, landscape = false, key = "t", picture = shown)

        keyboardPanelOpen = { true }
        StartedActivities.releaseIfNoneStarted()
        assertSame(shown, ThemePreviewCache.get("t"))

        keyboardPanelOpen = { false }
        StartedActivities.releaseIfNoneStarted()
        assertNull(ThemePreviewCache.get("t"))
    }
}
