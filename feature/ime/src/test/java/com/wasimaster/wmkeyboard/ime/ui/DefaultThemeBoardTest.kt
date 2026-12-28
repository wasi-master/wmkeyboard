package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Default theme's dark board, whose colour comes out of the wallpaper palette (#2012). */
class DefaultThemeBoardTest {

    /** A green wallpaper as Android 17 hands it over: the lowest container is black. */
    private val blackLowest = darkColorScheme(
        primary = Color(0xFFA5D1B2),
        onSurface = Color(0xFFDDE4DD),
        surfaceContainerLowest = Color.Black,
        surfaceContainerLow = Color(0xFF0F1511),
    )

    private fun theme(lowest: Color = Color.Black, amoled: Boolean = false) = defaultKbTheme(
        blackLowest.copy(surfaceContainerLowest = lowest),
        dark = true,
        amoled = amoled,
        settings = KeyboardSettings(),
    )

    @Test
    fun `a palette whose lowest container is black still colours the board`() {
        val kb = theme()
        assertEquals(Color(0xFF0F1511), kb.board)
        assertTrue("keys carry the wallpaper's green", kb.key.green - kb.key.red > 0.02f)
    }

    @Test
    fun `AMOLED stays pure black`() {
        assertEquals(Color.Black, theme(amoled = true).board)
    }

    @Test
    fun `a palette with a colour in its lowest container keeps the board it had`() {
        val kb = theme(lowest = Color(0xFF0A0F0B))
        assertNotEquals(Color(0xFF0F1511), kb.board)
        assertTrue(kb.board.green < Color(0xFF0A0F0B).green)
    }
}
