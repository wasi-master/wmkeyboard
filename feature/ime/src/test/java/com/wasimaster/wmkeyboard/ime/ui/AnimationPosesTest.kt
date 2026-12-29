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
import com.wasimaster.wmkeyboard.core.settings.RandomSuggestionMotions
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
        turnX == 0f && turnY == 0f && turnZ == 0f

    /** A dp, in the units of [board]: a phone of 3x density. */
    private val dp = 3f

    /** Every motion, played as the keyboard opens and as it changes layer. Random is only ever one of the others. */
    private val plays = (BoardMotion.entries - BoardMotion.RANDOM).flatMap { style -> listOf(style to true, style to false) }

    @Test
    fun `every key is at rest when its motion is over`() {
        val pose = KeyPose()
        for ((style, opening) in plays) {
            val end = boardMotionMs(style, opening).toFloat()
            for (key in keys) {
                pose.set(style, end, opening, key, board, dp)
                assertTrue("$style ($opening) leaves $key out of place", pose.atRest())
            }
        }
    }

    @Test
    fun `no key jumps as its motion ends`() {
        val pose = KeyPose()
        for ((style, opening) in plays) {
            val late = boardMotionMs(style, opening) * 0.999f
            for (key in keys) {
                pose.set(style, late, opening, key, board, dp)
                val what = "$style ($opening) jumps by ${pose.shiftX}, ${pose.shiftY}"
                assertTrue(what, maxOf(pose.shiftX, -pose.shiftX) < 5f)
                assertTrue(what, maxOf(pose.shiftY, -pose.shiftY) < 5f)
                assertEquals("$style ($opening)", 1f, pose.alpha, 0.02f)
                assertEquals("$style ($opening)", 1f, pose.scaleX, 0.02f)
                assertEquals("$style ($opening)", 1f, pose.scaleY, 0.02f)
            }
        }
    }

    @Test
    fun `nothing on the way is out of the numbers a layer takes`() {
        val pose = KeyPose()
        for ((style, opening) in plays) {
            val end = boardMotionMs(style, opening).toFloat()
            for (step in 0..50) {
                for (key in keys) {
                    pose.set(style, end * step / 50f, opening, key, board, dp)
                    assertTrue("$style", pose.alpha in 0f..1f && pose.scaleX >= 0f && pose.scaleY >= 0f)
                    assertTrue("$style", pose.shiftX.isFinite() && pose.shiftY.isFinite())
                    assertTrue("$style", pose.turnX.isFinite() && pose.turnY.isFinite() && pose.turnZ.isFinite())
                }
            }
        }
    }

    /** Every motion brings the keys in from somewhere: none of them is at its place as it starts. */
    @Test
    fun `no key starts at rest`() {
        val pose = KeyPose()
        for ((style, opening) in plays) {
            if (style == BoardMotion.OFF) continue
            for (key in keys) {
                pose.set(style, 0f, opening, key, board, dp)
                assertFalse("$style ($opening) starts $key at its place", pose.atRest())
            }
        }
    }

    /** Before the grid is laid out a key has no place to move from, and must not flash at its own. */
    @Test
    fun `a key with no place yet is out of sight`() {
        val pose = KeyPose()
        for ((style, opening) in plays) {
            if (style == BoardMotion.OFF) continue
            pose.set(style, 0f, opening, Rect.Zero, Rect.Zero, dp)
            assertEquals("$style", 0f, pose.alpha, 0f)
        }
    }

    /** #1860: the overshoot curves pass their mark and come back, which is what keeps them from looking mechanical. */
    @Test
    fun `the curves are at their ends at 0 and 1, and the overshoot passes its mark`() {
        assertEquals(0f, overshootOut(0f, 2f), 0f)
        assertEquals(1f, overshootOut(1f, 2f), 0f)
        assertTrue((1..99).any { overshootOut(it / 100f, 2f) > 1.05f })
        assertEquals(0f, springAt(0f, 0.8f, 500f), 0f)
        assertEquals(1f, springAt(2000f, 0.8f, 500f), 0.001f)
        assertEquals(1f, quintOut(1f), 0f)
    }

    /** #1860: one word's wait does not grow without end along a long strip. */
    @Test
    fun `the words wait a moment each, the first four`() {
        assertEquals(0, wordWaitMs(0))
        assertTrue(wordWaitMs(1) > 0)
        assertEquals(wordWaitMs(3), wordWaitMs(9))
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
        assertFalse(animations.keyPressRandom)
    }

    /** #1404: the words that change together come in the same way, and the next change in another. */
    @Test
    fun `random words of one change move alike`() {
        val first = RandomWords.next(10_000)
        assertTrue(first in RandomSuggestionMotions)
        assertEquals(first, RandomWords.next(10_000))
        assertEquals(first, RandomWords.next(10_000 + RandomWords.SAME_CHANGE_MS - 1))
        assertFalse(first == RandomWords.next(10_000 + RandomWords.SAME_CHANGE_MS))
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
        val random = AnimationSettings(keyPressRandom = true, keyPressStrength = 0.8f)
        assertEquals(bloom.copy(dip = 0.8f, random = true), withOwnKeyPress(bloom, random))
        assertTrue(withOwnKeyPress(null, random)!!.random)
    }

    @Test
    fun `a closing panel is almost gone before the keys show behind it`() {
        assertEquals(1f, panelOut(0f), 0f)
        assertEquals(0f, keysIn(0f), 0f)
        assertEquals(0f, panelOut(1f), 0f)
        assertEquals(1f, keysIn(1f), 0f)
        // Never both at half strength: the panel's names sat between the letters.
        for (step in 0..100) assertTrue(minOf(panelOut(step / 100f), keysIn(step / 100f)) < 0.25f)
    }
}
