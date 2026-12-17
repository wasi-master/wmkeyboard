package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.floatPreferencesKey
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
            suggestionsSpeed = 1.5f,
            openingSpeed = 0.75f,
            keyPopupSpeed = 2f,
            layersSpeed = 0.5f,
            panelsSpeed = 1.25f,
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
        AnimationPrefs.update(prefs) { it.copy(openingSpeed = 2f) }
        assertEquals(setOf("animation_opening_speed"), prefs.asMap().keys.map { it.name }.toSet())
    }

    /** #1860: 0.6.9 had one speed for all of them; each of the new ones starts from it, and moves on its own. */
    @Test
    fun `the one speed of before is where each speed starts`() {
        val prefs = mutablePreferencesOf(floatPreferencesKey("animation_speed") to 1.5f)
        val read = AnimationPrefs.read(prefs, defaults)
        assertEquals(
            listOf(1.5f, 1.5f, 1.5f, 1.5f, 1.5f),
            listOf(read.suggestionsSpeed, read.openingSpeed, read.keyPopupSpeed, read.layersSpeed, read.panelsSpeed),
        )
        AnimationPrefs.update(prefs) { it.copy(layersSpeed = 0.5f) }
        val after = AnimationPrefs.read(prefs, defaults)
        assertEquals(0.5f, after.layersSpeed, 0f)
        assertEquals(1.5f, after.openingSpeed, 0f)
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
