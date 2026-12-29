package com.wasimaster.wmkeyboard.ime.ui

import com.wasimaster.wmkeyboard.core.layout.FlickDirection
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.layout.shiftTyped
import com.wasimaster.wmkeyboard.core.settings.LayoutBehaviorSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Issue #2025: a flick down that types the lowercase letter, and who has the swipe down. */
class DownFlickTest {

    /** What the service types for [Key.lowercaseFlickKey] with Shift off and with it on. */
    private fun Key.typed(): Pair<String, String?>? =
        lowercaseFlickKey()?.let { (it.output ?: it.label) to it.shiftTyped }

    @Test
    fun `a letter is typed in lowercase whatever Shift is doing`() {
        assertEquals("q" to "q", Key(label = "q").typed())
        assertEquals("é" to "é", Key(label = "é").typed())
        assertEquals("ñ" to "ñ", Key(label = "n~", output = "ñ").typed())
    }

    @Test
    fun `a key with a shifted character of its own types the plain one`() {
        assertEquals("1" to "1", Key(label = "1", shiftLabel = "!").typed())
        assertEquals("1" to "1", Key(label = "1", shiftLabel = "shout", shiftText = "!").typed())
    }

    @Test
    fun `it takes the keys the capital flick takes, and no others`() {
        val keys = listOf(
            Key(label = "q"),
            Key(label = "1", shiftLabel = "!"),
            Key(label = "1"),
            Key(label = "ক"),
            Key(label = "space", action = KeyAction.Space),
            Key(label = "⇧", action = KeyAction.Shift),
            Key(label = "か", flick = mapOf(FlickDirection.UP to "く")),
        )
        for (key in keys) {
            assertEquals(key.label, key.capitalFlickText() == null, key.lowercaseFlickKey() == null)
        }
        assertNull(Key(label = "1").lowercaseFlickKey())
    }

    @Test
    fun `the hint has the swipe down while both are on`() {
        assertEquals(DownFlick.NONE, LayoutBehaviorSettings().downFlick())
        assertEquals(DownFlick.LOWERCASE, LayoutBehaviorSettings(lowercaseFlick = true).downFlick())
        assertEquals(DownFlick.HINT, LayoutBehaviorSettings(hintFlick = true).downFlick())
        assertEquals(DownFlick.HINT, LayoutBehaviorSettings(hintFlick = true, lowercaseFlick = true).downFlick())
        assertEquals(DownFlick.NONE, LayoutBehaviorSettings(capitalFlick = true).downFlick())
    }
}
