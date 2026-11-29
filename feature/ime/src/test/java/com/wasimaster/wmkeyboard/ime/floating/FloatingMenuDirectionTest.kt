package com.wasimaster.wmkeyboard.ime.floating

import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.LayoutDirection
import com.wasimaster.wmkeyboard.core.settings.FloatingAction
import com.wasimaster.wmkeyboard.core.settings.FloatingMenuAnimation
import com.wasimaster.wmkeyboard.ime.R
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

/**
 * The quick menu draws its slots where a sliding finger looks for them
 * ([floatingSlotAt]), in a right-to-left language too, and the close disc on
 * the button rather than across the screen from it.
 */
@RunWith(RobolectricTestRunner::class)
class FloatingMenuDirectionTest {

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

    private fun checkPlaces(direction: LayoutDirection) {
        // A button on the right edge, its slots to the left of it.
        val button = Offset(280f, 260f)
        val slots = listOf(Offset(190f, 180f), Offset(160f, 260f))
        val names = listOf("First slot's rather long name", "Second")
        val menu = FloatingMenuState().apply {
            animation = FloatingMenuAnimation.NONE
            labels = false
            anchor = button
            centers = slots
            items = names.mapIndexed { i, name ->
                FloatingMenuSlot(
                    key = "slot:$i",
                    action = FloatingAction.Keyboard,
                    icon = floatingActionIcon(FloatingAction.Keyboard),
                    label = name,
                )
            }
            hovered = 0
            open = true
        }
        compose.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                FloatingMenuContent(state = menu, onPick = {}, onClose = {}, onBack = {}, onClosed = {})
            }
        }
        compose.waitForIdle()

        // Unmerged throughout: the scrim behind the slots is clickable, so
        // merged it would answer for every name on it with its own bounds.
        names.forEachIndexed { i, name ->
            val drawn = compose.onNodeWithContentDescription(name, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            assertCentredOn(slots[i], drawn)
            assertEquals(i, floatingSlotAt(drawn.center, menu.centers, reach = 10f))
        }
        val close = RuntimeEnvironment.getApplication().getString(R.string.ime_floating_close_menu)
        assertCentredOn(
            button,
            compose.onNodeWithContentDescription(close, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot,
        )

        // The name of the slot under the finger stays on screen (#1614).
        val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val label = compose.onNodeWithText(names[0], useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue("label $label in $root", label.left >= root.left && label.right <= root.right)
        assertTrue("label $label by the button at $button", label.right > button.x - 60f)
    }

    private fun assertCentredOn(expected: Offset, drawn: Rect) {
        assertEquals("x of $drawn", expected.x, drawn.center.x, 2f)
        assertEquals("y of $drawn", expected.y, drawn.center.y, 2f)
    }

    @Test
    fun `slots and close disc are where a finger finds them, left to right`() = checkPlaces(LayoutDirection.Ltr)

    @Test
    fun `slots and close disc are where a finger finds them, right to left`() = checkPlaces(LayoutDirection.Rtl)
}
