package com.wasimaster.wmkeyboard.ime.ui

import com.wasimaster.wmkeyboard.core.layout.ClipboardKeyAction
import com.wasimaster.wmkeyboard.core.layout.CornerHintSource
import com.wasimaster.wmkeyboard.core.layout.FlickDirection
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.layout.KeyAlternate
import com.wasimaster.wmkeyboard.core.layout.ShiftHintMode
import com.wasimaster.wmkeyboard.core.settings.TextEditAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Which keys a flick down types the hint of (issue #178): the ones whose hold
 * opens a popup with a character first, minus every key that already owns a
 * drag of its own.
 */
class HintFlickKeysTest {

    @Test
    fun `a letter with alternates takes the flick`() {
        assertTrue(Key(label = "q", longPress = listOf("1")).takesHintFlick())
    }

    @Test
    fun `the flick types the corner, the first alternate when Shift emptied it`() {
        // Issue #1591: ฎ is on Shift and first under the hold.
        val key = Key(label = "ฏ", shiftLabel = "ฎ", longPress = listOf("ฎ", "ฑ"))
        assertEquals("ฎ", key.hintFlickText(ShiftHintMode.KEEP, cased = false))
        assertEquals("ฑ", key.hintFlickText(ShiftHintMode.NEXT_OR_HIDE, cased = false))
        assertEquals("ฎ", key.hintFlickText(ShiftHintMode.HIDE, cased = false))
        // An authored hint is only drawn, never typed.
        assertEquals("ฎ", key.copy(hint = "x").hintFlickText(ShiftHintMode.KEEP, cased = false))
    }

    @Test
    fun `with corners from Shift the flick types the Shift character`() {
        val shift = CornerHintSource.SHIFT
        // Issue #1854: no popup at all, but a corner that says ฎ.
        val key = Key(label = "ด", shiftLabel = "ฎ")
        assertFalse(key.takesHintFlick())
        assertTrue(key.takesHintFlick(shift))
        assertEquals("ฎ", key.hintFlickText(ShiftHintMode.KEEP, cased = false, source = shift))
        // Shift draws one thing and types another: the flick types.
        val drawn = Key(label = "ة", shiftLabel = "‍ۃ", shiftText = "ۃ", longPress = listOf("ت"))
        assertEquals("ۃ", drawn.hintFlickText(ShiftHintMode.KEEP, cased = false, source = shift))
        assertEquals("ت", drawn.hintFlickText(ShiftHintMode.HIDE, cased = false, source = shift))
        assertFalse(Key(label = "q").takesHintFlick(shift))
    }

    @Test
    fun `a key with no alternates has no hint to type`() {
        assertFalse(Key(label = "q").takesHintFlick())
    }

    @Test
    fun `the spacebar keeps its own swipes even with hold keys`() {
        assertFalse(
            Key(label = "space", action = KeyAction.Space, longPress = listOf("🙂")).takesHintFlick(),
        )
    }

    @Test
    fun `backspace keeps its delete swipe`() {
        assertFalse(
            Key(label = "⌫", action = KeyAction.Delete, longPress = listOf("x")).takesHintFlick(),
        )
    }

    @Test
    fun `shift keeps the chord drag`() {
        assertFalse(
            Key(label = "⇧", action = KeyAction.Shift, longPress = listOf("⇪")).takesHintFlick(),
        )
    }

    @Test
    fun `a kana key keeps its four arms`() {
        assertFalse(
            Key(
                label = "あ",
                longPress = listOf("ぁ"),
                flick = mapOf(FlickDirection.DOWN to "お"),
            ).takesHintFlick(),
        )
    }

    @Test
    fun `a key with action arms owns its drag too`() {
        // Issue #410: every flick key owns its stroke, so glide, handwriting
        // and the hint flick all leave it alone.
        val arrows = Key(
            label = "e",
            longPress = listOf("3"),
            flickActions = mapOf(FlickDirection.LEFT to KeyAlternate(KeyAction.Edit(TextEditAction.LEFT))),
        )
        assertTrue(arrows.ownsDrag())
        assertFalse(arrows.takesHintFlick())
        assertTrue(Key(label = "o", flick = mapOf(FlickDirection.UP_LEFT to "q")).ownsDrag())
        assertFalse(Key(label = "o").ownsDrag())
    }

    @Test
    fun `a clipboard shortcut key has given its hold away`() {
        assertFalse(
            Key(
                label = "v",
                longPress = listOf("1"),
                clipboardAction = ClipboardKeyAction.PASTE,
            ).takesHintFlick(),
        )
    }
}
