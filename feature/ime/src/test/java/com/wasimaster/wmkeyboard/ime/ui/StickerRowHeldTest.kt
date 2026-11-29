package com.wasimaster.wmkeyboard.ime.ui

import com.wasimaster.wmkeyboard.core.settings.DynamicStickerSettings
import com.wasimaster.wmkeyboard.core.settings.GifSettings
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.StickerSuggestStyle
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import com.wasimaster.wmkeyboard.ime.StickerOffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** When the sticker row keeps its height while empty, and who recomposes for an offer (#1626). Robolectric for ClipDescription. */
@RunWith(RobolectricTestRunner::class)
class StickerRowHeldTest {

    private val noDynamic = DynamicStickerSettings(enabled = false)

    private fun state(
        steady: Boolean = true,
        suggest: Boolean = true,
        style: StickerSuggestStyle = StickerSuggestStyle.TRAY,
        dynamic: DynamicStickerSettings = noDynamic,
        mimeTypes: List<String> = listOf("image/png"),
        secure: Boolean = false,
    ) = KeyboardUiState(
        settings = KeyboardSettings(
            gif = GifSettings(
                stickerSuggest = suggest,
                stickerSuggestStyle = style,
                stickerSuggestSteady = steady,
                dynamic = dynamic,
            ),
        ),
        fieldContentMimeTypes = mimeTypes,
        secureField = secure,
    )

    @Test
    fun `the height is kept only when asked for`() {
        assertTrue(stickerRowHeld(state()))
        assertFalse(stickerRowHeld(state(steady = false)))
    }

    @Test
    fun `not in a field no sticker can go to`() {
        assertFalse(stickerRowHeld(state(mimeTypes = emptyList())))
        assertFalse(stickerRowHeld(state(secure = true)))
    }

    @Test
    fun `not while nothing opens as the tray`() {
        assertFalse(stickerRowHeld(state(suggest = false)))
        assertFalse(stickerRowHeld(state(style = StickerSuggestStyle.STRIP)))
    }

    @Test
    fun `dynamic stickers in the tray keep it on their own`() {
        val inTray = DynamicStickerSettings(enabled = true, inTray = true, style = StickerSuggestStyle.TRAY)
        assertTrue(stickerRowHeld(state(suggest = false, dynamic = inTray)))
        assertFalse(stickerRowHeld(state(suggest = false, dynamic = inTray.copy(inTray = false))))
    }

    @Test
    fun `an offer is left out of what the whole keyboard reads`() {
        val idle = state()
        assertSame(idle, idle.withoutTypingFields())
        val offering = idle.copy(stickerOffer = StickerOffer(trigger = "awe", stickers = emptyList()))
        assertNull(offering.withoutTypingFields().stickerOffer)
        assertEquals(idle, offering.withoutTypingFields())
    }
}
