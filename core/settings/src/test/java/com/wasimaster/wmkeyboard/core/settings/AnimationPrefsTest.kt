package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.wasimaster.wmkeyboard.core.theme.KeyPressMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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

    /** #1404: each grid has a Random, and the key press one is no motion a theme could name. */
    @Test
    fun `random comes back everywhere, and a pick after it replaces it`() {
        val random = AnimationSettings(
            suggestions = SuggestionMotion.RANDOM,
            opening = BoardMotion.RANDOM,
            keyPressRandom = true,
            keyPopup = KeyPopupMotion.RANDOM,
            layers = BoardMotion.RANDOM,
            panels = PanelMotionStyle.RANDOM,
        )
        val prefs = mutablePreferencesOf()
        AnimationPrefs.update(prefs) { random }
        assertEquals(random, AnimationPrefs.read(prefs, defaults))
        assertFalse(random.stilled().keyPressRandom)
        AnimationPrefs.update(prefs) { it.copy(keyPress = KeyPressMotion.POP, keyPressRandom = false) }
        assertEquals(random.copy(keyPress = KeyPressMotion.POP, keyPressRandom = false), AnimationPrefs.read(prefs, defaults))
        AnimationPrefs.update(prefs) { it.copy(keyPress = null) }
        assertEquals(random.copy(keyPressRandom = false), AnimationPrefs.read(prefs, defaults))
    }

    @Test
    fun `random plays all of what is offered beside it, never one twice in a row`() {
        for (pool in listOf(RandomOpeningMotions, RandomLayerMotions)) {
            assertFalse(BoardMotion.OFF in pool || BoardMotion.RANDOM in pool)
            val picks = RandomMotion(pool, kotlin.random.Random(1)).let { random -> List(500) { random.next() } }
            assertEquals(pool.toSet(), picks.toSet())
            picks.zipWithNext { a, b -> assertNotEquals(a, b) }
        }
        assertEquals(SuggestionMotion.entries.size - 2, RandomSuggestionMotions.size)
        assertEquals(KeyPopupMotion.entries.size - 2, RandomKeyPopupMotions.size)
        assertEquals(PanelMotionStyle.entries.size - 1, RandomPanelMotions.size)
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
