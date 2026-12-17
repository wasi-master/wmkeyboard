package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import com.wasimaster.wmkeyboard.core.settings.AnimationSettings
import com.wasimaster.wmkeyboard.core.settings.BoardMotion
import com.wasimaster.wmkeyboard.core.settings.KeyPopupMotion
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.LoadLevel
import com.wasimaster.wmkeyboard.core.settings.LayerMotions
import com.wasimaster.wmkeyboard.core.settings.OpeningMotions
import com.wasimaster.wmkeyboard.core.settings.SuggestionMotion
import com.wasimaster.wmkeyboard.core.settings.underLoad
import com.wasimaster.wmkeyboard.core.settings.underPowerSaving
import com.wasimaster.wmkeyboard.core.theme.KeyPressMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** The optional animations (#1860): where things are along the way, and what turns them off. */
class AnimationPosesTest {

    private val board = Rect(0f, 100f, 1000f, 500f)
    private val keys = List(40) { i ->
        val left = (i % 10) * 100f
        val top = 100f + (i / 10) * 100f
        Rect(left, top, left + 100f, top + 100f)
    }

    private fun KeyPose.atRest() = alpha == 1f && scaleX == 1f && scaleY == 1f && shiftX == 0f && shiftY == 0f &&
        turnX == 0f && turnY == 0f

    @Test
    fun `every key is at rest when its motion is over`() {
        val pose = KeyPose()
        for (style in BoardMotion.entries) {
            for (key in keys) {
                pose.set(style, 1f, key, board)
                assertTrue("$style leaves $key out of place", pose.atRest())
            }
        }
    }

    @Test
    fun `no key jumps as its motion ends`() {
        val pose = KeyPose()
        for (style in BoardMotion.entries) {
            for (key in keys) {
                pose.set(style, 0.999f, key, board)
                assertTrue("$style jumps by ${pose.shiftX}, ${pose.shiftY}", maxOf(pose.shiftX, -pose.shiftX) < 5f)
                assertTrue("$style jumps by ${pose.shiftX}, ${pose.shiftY}", maxOf(pose.shiftY, -pose.shiftY) < 5f)
                assertEquals("$style", 1f, pose.alpha, 0.02f)
                assertEquals("$style", 1f, pose.scaleX, 0.02f)
            }
        }
    }

    @Test
    fun `nothing on the way is out of the numbers a layer takes`() {
        val pose = KeyPose()
        for (style in BoardMotion.entries) {
            for (step in 0..50) {
                for (key in keys) {
                    pose.set(style, step / 50f, key, board)
                    assertTrue("$style", pose.alpha in 0f..1f && pose.scaleX >= 0f && pose.shiftX.isFinite())
                    assertTrue("$style", pose.shiftY.isFinite() && pose.turnX.isFinite() && pose.turnY.isFinite())
                }
            }
        }
    }

    /** Before the grid is laid out a key has no place to move from, and must not flash at its own. */
    @Test
    fun `a key with no place yet is out of sight, unless its motion starts with it there`() {
        val pose = KeyPose()
        pose.set(BoardMotion.SPRING, 0f, Rect.Zero, Rect.Zero)
        assertEquals(0f, pose.alpha, 0f)
        pose.set(BoardMotion.WAVE, 0f, Rect.Zero, Rect.Zero)
        assertTrue(pose.atRest())
    }

    @Test
    fun `off is first in both lists, and every motion is offered by one of them`() {
        assertEquals(BoardMotion.OFF, OpeningMotions.first())
        assertEquals(BoardMotion.OFF, LayerMotions.first())
        assertEquals(BoardMotion.entries.toSet(), (OpeningMotions + LayerMotions).toSet())
    }

    @Test
    fun `nothing is picked to begin with`() {
        val animations = KeyboardSettings().accessibility.animations
        assertEquals(SuggestionMotion.OFF, animations.suggestions)
        assertEquals(BoardMotion.OFF, animations.opening)
        assertEquals(BoardMotion.OFF, animations.layers)
        assertEquals(KeyPopupMotion.OFF, animations.keyPopup)
        assertNull(animations.keyPress)
    }

    /** #1885, #1894: picked by hand, they play through reduce motion and the load trim; power saving stills them. */
    @Test
    fun `what is picked plays through reduce motion, and power saving stills it`() {
        val picked = AnimationSettings(
            suggestions = SuggestionMotion.BOUNCE,
            opening = BoardMotion.SPRING,
            keyPress = KeyPressMotion.POP,
        )
        val settings = KeyboardSettings()
        val on = settings.copy(accessibility = settings.accessibility.copy(animations = picked))
        assertEquals(picked, KbMotion.of(on).animations)
        val reduced = KbMotion.of(on.copy(reduceMotion = true))
        assertEquals(picked, reduced.animations)
        // The panels were never asked for, and still follow it.
        assertFalse(reduced.panels)
        assertEquals(picked, KbMotion.of(on.underLoad(LoadLevel.HEAVY)).animations)
        val saving = on.copy(powerSaving = on.powerSaving.copy(dropAnimations = true)).underPowerSaving()
        assertEquals(AnimationSettings(panels = picked.panels), KbMotion.of(saving).animations)
        val keeping = on.copy(powerSaving = on.powerSaving.copy(dropAnimations = false)).underPowerSaving()
        assertEquals(picked, KbMotion.of(keeping).animations)
    }

    @Test
    fun `a key press of one's own goes over the theme's and keeps its light`() {
        val bloom = KbTouchBloom(Color.Red, light = 0.6f, radiusDp = 80f, dip = 0.2f, wobble = 0.1f)
        assertSame(bloom, withOwnKeyPress(bloom, AnimationSettings()))
        assertNull(withOwnKeyPress(null, AnimationSettings()))
        val own = AnimationSettings(keyPress = KeyPressMotion.POP, keyPressStrength = 0.8f)
        assertEquals(bloom.copy(motion = KeyPressMotion.POP, dip = 0.8f), withOwnKeyPress(bloom, own))
        assertEquals(0f, withOwnKeyPress(null, own)!!.light, 0f)
    }
}
