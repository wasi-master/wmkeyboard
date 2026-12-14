package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.wasimaster.wmkeyboard.core.theme.KeyPressMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimationPrefsTest {

    private val defaults = AnimationSettings()

    @Test
    fun `nothing stored is the defaults`() {
        assertEquals(defaults, AnimationPrefs.read(mutablePreferencesOf(), defaults))
    }

    @Test
    fun `what is picked comes back`() {
        val picked = AnimationSettings(
            suggestions = SuggestionMotion.BOUNCE,
            opening = BoardMotion.SPRING,
            keyPress = KeyPressMotion.SQUISH,
            keyPressStrength = 0.8f,
            keyPopup = KeyPopupMotion.ZOOM,
            layers = BoardMotion.WAVE,
            panels = PanelMotionStyle.FLIP,
            speed = 1.5f,
        )
        val prefs = mutablePreferencesOf()
        AnimationPrefs.update(prefs) { picked }
        assertEquals(picked, AnimationPrefs.read(prefs, defaults))
        AnimationPrefs.update(prefs) { it.copy(keyPress = null) }
        assertEquals(picked.copy(keyPress = null), AnimationPrefs.read(prefs, defaults))
    }

    @Test
    fun `only what changed is written`() {
        val prefs = mutablePreferencesOf()
        AnimationPrefs.update(prefs) { it.copy(speed = 2f) }
        assertEquals(setOf("animation_speed"), prefs.asMap().keys.map { it.name }.toSet())
    }

    @Test
    fun `a name this build does not know, or does not offer there, is the default`() {
        val prefs = mutablePreferencesOf(
            stringPreferencesKey("animation_suggestions") to "SOMERSAULT",
            // A layer motion, not one the keyboard can open with.
            stringPreferencesKey("animation_opening") to BoardMotion.FLIP.name,
        )
        assertEquals(defaults, AnimationPrefs.read(prefs, defaults))
        assertTrue(BoardMotion.FLIP in LayerMotions && BoardMotion.FLIP !in OpeningMotions)
    }
}
