package com.wasimaster.wmkeyboard.core.ui

import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import kotlin.math.roundToInt

/**
 * [rememberLiveSlider]: who hears about a drag, and when.
 *
 * The store is the expensive listener — a preference write recomposes the app's
 * theme, the screen and the keyboard sharing the process — so it is told once,
 * on release, while the thumb and anything playing a sound follow the finger.
 */
@RunWith(RobolectricTestRunner::class)
class LiveSliderTest {

    private val compose = createComposeRule()

    // As in WmSliderTest: the rule launches a ComponentActivity this library
    // module's test manifest does not declare.
    @get:Rule
    val rules: RuleChain = RuleChain
        .outerRule(
            object : ExternalResource() {
                override fun before() {
                    val app = RuntimeEnvironment.getApplication()
                    shadowOf(app.packageManager)
                        .addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
                }
            },
        )
        .around(compose)

    private var stored by mutableFloatStateOf(0f)
    private val commits = mutableListOf<Float>()
    private val previews = mutableListOf<Float>()
    private var slop = 0f

    @Test
    fun `a drag commits once, when the finger lifts`() {
        page()
        dragTo(0.75f, lift = false)
        assertEquals("the store heard nothing mid-drag", emptyList<Float>(), commits)
        compose.onNodeWithTag(SLIDER).performTouchInput { up() }
        compose.waitForIdle()
        assertEquals(1, commits.size)
        assertEquals(0.75f, commits.single(), TOLERANCE)
    }

    @Test
    fun `the thumb follows the finger while the store is still behind`() {
        page()
        dragTo(0.75f, lift = false)
        // Nothing has been written, so a screen reading the stored value would
        // still draw the thumb at zero.
        assertEquals(0f, stored, 0f)
        assertEquals(0.75f, sliderValue, TOLERANCE)
    }

    @Test
    fun `a tap commits where it lands`() {
        page()
        compose.onNodeWithTag(SLIDER).performTouchInput { click(Offset(width * 0.25f, centerY)) }
        compose.waitForIdle()
        assertEquals(1, commits.size)
        assertEquals(0.25f, commits.single(), TOLERANCE)
    }

    @Test
    fun `a preview hears every step of the drag`() {
        page(preview = { previews += it })
        dragTo(0.75f, lift = true)
        assertTrue("the preview heard the drag", previews.size > 1)
        assertEquals("and ended under the finger", 0.75f, previews.last(), TOLERANCE)
        assertEquals("while the store heard it once", 1, commits.size)
    }

    @Test
    fun `a live slider writes while the finger is down`() {
        page(live = true)
        dragTo(0.75f, lift = false)
        // The throttle is time-based, so the clock has to move for the first
        // write to land.
        compose.mainClock.advanceTimeBy(SLIDER_WRITE_WAIT_MS)
        compose.waitForIdle()
        assertTrue("the theme editor's slider still writes mid-drag", commits.isNotEmpty())
        compose.onNodeWithTag(SLIDER).performTouchInput { up() }
        compose.waitForIdle()
        assertEquals("and finishes on the value it was left at", 0.75f, commits.last(), TOLERANCE)
    }

    @Test
    fun `an edit from elsewhere moves the thumb, but never mid-drag`() {
        page()
        dragTo(0.75f, lift = false)
        // A reset on another screen, or this row's own restore button, while
        // the finger is still down.
        compose.runOnUiThread { stored = 0.1f }
        compose.waitForIdle()
        assertEquals("the drag is not fought", 0.75f, sliderValue, TOLERANCE)
        compose.onNodeWithTag(SLIDER).performTouchInput { up() }
        compose.waitForIdle()
        compose.runOnUiThread { stored = 0.1f }
        compose.waitForIdle()
        assertEquals("but an edit after it lands", 0.1f, sliderValue, TOLERANCE)
    }

    // ---- a store that is behind (#1631) ----

    /** A slider whose row reads whole numbers, as its store keeps them. */
    private fun slider(start: Float) = LiveSliderState(start).apply { readout = { "${it.roundToInt()} dp" } }

    private fun LiveSliderState.step(to: Float) {
        onDrag(to)
        write()
    }

    private fun LiveSliderState.letGo(at: Float) {
        onDrag(at)
        onRelease()
    }

    @Test
    fun `a drag's earlier steps landing after the release don't move the thumb`() {
        val slider = slider(240f)
        for (step in listOf(236f, 168f, 120f)) slider.step(step)
        slider.letGo(75.3f)
        for (late in listOf(236f, 120f)) {
            slider.adopt(late)
            assertEquals(75.3f, slider.value, 0f)
        }
        slider.adopt(75f)
        assertEquals("the store's own rounding of it lands", 75f, slider.value, 0f)
        slider.adopt(168f)
        assertEquals("an undo then moves it, even to one of those steps", 168f, slider.value, 0f)
    }

    @Test
    fun `steps the store showed during the drag aren't waited for`() {
        val slider = slider(240f)
        slider.step(120f)
        slider.adopt(120f)
        slider.letGo(120f)
        slider.adopt(240f)
        assertEquals(240f, slider.value, 0f)
    }

    @Test
    fun `an edit from elsewhere moves the thumb while the store is behind`() {
        val slider = slider(240f)
        slider.step(120f)
        slider.letGo(75f)
        slider.adopt(30f)
        assertEquals(30f, slider.value, 0f)
    }

    @Test
    fun `a drag back to where it began stays there`() {
        val slider = slider(240f)
        slider.step(100f)
        slider.letGo(240f)
        slider.adopt(100f)
        assertEquals(240f, slider.value, 0f)
        slider.adopt(240f)
        assertEquals(240f, slider.value, 0f)
    }

    @Test
    fun `settling shows a value that was passed over, but not mid-drag`() {
        val slider = slider(240f)
        slider.step(120f)
        slider.letGo(75f)
        slider.settle()
        assertEquals("nothing was passed over", 75f, slider.value, 0f)

        slider.step(150f)
        slider.letGo(90f)
        slider.adopt(150f)
        slider.onDrag(60f)
        slider.settle()
        assertEquals(60f, slider.value, 0f)

        slider.letGo(60f)
        slider.adopt(90f)
        assertEquals(60f, slider.value, 0f)
        slider.settle()
        assertEquals(90f, slider.value, 0f)
    }

    @Test
    fun `a live slider waits for its last value, and not for ever`() {
        page(live = true, store = {})
        dragTo(0.5f, lift = false)
        compose.mainClock.advanceTimeBy(SLIDER_WRITE_WAIT_MS)
        compose.waitForIdle()
        val early = commits.last()
        compose.onNodeWithTag(SLIDER).performTouchInput {
            moveTo(Offset(width * 0.75f, centerY))
            up()
        }
        compose.waitForIdle()
        compose.runOnUiThread { stored = early }
        compose.waitForIdle()
        assertEquals(0.75f, sliderValue, TOLERANCE)
        compose.mainClock.advanceTimeBy(SLIDER_SETTLE_MS + SLIDER_WRITE_WAIT_MS)
        compose.waitForIdle()
        assertEquals(early, sliderValue, 0f)
    }

    private var sliderValue = 0f

    private fun page(
        live: Boolean = false,
        preview: ((Float) -> Unit)? = null,
        store: (Float) -> Unit = { stored = it },
    ) {
        compose.setContent {
            slop = LocalViewConfiguration.current.touchSlop
            val slider = rememberLiveSlider(
                value = stored,
                onChange = { commits += it; store(it) },
                live = live,
                preview = preview,
            )
            sliderValue = slider.value
            Box(Modifier.fillMaxWidth().testTag(SLIDER)) {
                WmSlider(
                    value = slider.value,
                    onValueChange = slider::onDrag,
                    onValueChangeFinished = slider::onRelease,
                )
            }
        }
    }

    /** Drags from the left quarter to [fraction] of the track, sideways enough to be the slider's. */
    private fun dragTo(fraction: Float, lift: Boolean) {
        compose.onNodeWithTag(SLIDER).performTouchInput {
            down(Offset(width * 0.25f, centerY))
            moveBy(Offset(slop * 2f, 0f))
            repeat(3) { step ->
                val from = width * 0.25f
                val to = width * fraction
                moveTo(Offset(from + (to - from) * (step + 1) / 3f, centerY))
            }
            if (lift) up()
        }
        compose.waitForIdle()
    }
}

private const val SLIDER = "live-slider"

/** Past [rememberLiveSlider]'s own 40 ms throttle. */
private const val SLIDER_WRITE_WAIT_MS = 100L

/** Thumb widths shift the answer by under a hundredth on the test's slider. */
private const val TOLERANCE = 0.01f
