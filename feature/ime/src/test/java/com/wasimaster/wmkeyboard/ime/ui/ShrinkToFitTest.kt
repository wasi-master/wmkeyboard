package com.wasimaster.wmkeyboard.ime.ui

import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode

/** A key's label is drawn as big as its key has room for, up to its own size. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShrinkToFitTest {

    private val compose = createComposeRule()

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

    private var keyWidth by mutableIntStateOf(0)
    private var keyHeight by mutableIntStateOf(0)
    private var compositions = 0
    private lateinit var drawn: Rect
    private lateinit var text: TextLayoutResult

    /** A key [width] by [height] pixels. Read in the layout pass, so a new size measures the label and composes nothing. */
    private fun show(width: Int, height: Int = 400) {
        resize(width, height)
        compose.setContent {
            compositions++
            Box(
                modifier = Modifier.layout { measurable, _ ->
                    val key = measurable.measure(Constraints.fixed(keyWidth, keyHeight))
                    layout(key.width, key.height) { key.place(0, 0) }
                },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "MMMM",
                    modifier = Modifier.shrinkToFit().onGloballyPositioned { drawn = it.boundsInRoot() },
                    fontSize = 40.sp,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { text = it },
                )
            }
        }
        compose.waitForIdle()
    }

    private fun resize(width: Int, height: Int = 400) {
        keyWidth = width
        keyHeight = height
        compose.waitForIdle()
    }

    private val cut: Boolean get() = text.isLineEllipsized(0)

    @Test
    fun `a label with room is drawn at its own size`() {
        show(300)
        assertEquals(text.size.width.toFloat(), drawn.width, 0.5f)
        assertEquals(150f, drawn.center.x, 1f)
    }

    @Test
    fun `a label too wide for its key is drawn as wide as the key, and whole`() {
        show(300)
        val own = drawn
        val room = (own.width * 0.7f).toInt()
        resize(room)
        assertEquals(room.toFloat(), drawn.width, 1f)
        assertEquals(own.height * 0.7f, drawn.height, 1.5f)
        assertFalse(cut)
    }

    @Test
    fun `a label too tall for its key is drawn as tall as the key`() {
        show(300)
        val own = drawn
        val room = (own.height * 0.7f).toInt()
        resize(300, room)
        assertEquals(room.toFloat(), drawn.height, 1f)
        assertEquals(150f, drawn.center.x, 1f)
    }

    @Test
    fun `a label no key could show whole stops at half size and is cut`() {
        show(300)
        val own = drawn
        val room = (own.width * 0.3f).toInt()
        resize(room)
        assertEquals(own.height / 2f, drawn.height, 1f)
        assertTrue(drawn.width <= room + 1f)
        assertTrue(cut)
    }

    /** The key may be measured any number of times before the next composition (#1973), and may grow back (#979). */
    @Test
    fun `the label follows its key without a composition`() {
        show(300)
        val own = drawn
        val before = compositions
        for (share in listOf(0.6f, 0.8f, 0.4f, 0.9f)) resize((own.width * share).toInt())
        assertEquals(own.width * 0.9f, drawn.width, 1.5f)
        resize(300)
        assertEquals(own, drawn)
        assertEquals(before, compositions)
    }
}
