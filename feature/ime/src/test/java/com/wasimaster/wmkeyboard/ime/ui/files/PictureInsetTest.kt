package com.wasimaster.wmkeyboard.ime.ui.files

import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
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

/** [pictureInsetBy]: a picked cell's picture keeps the size it is loaded at, and still fills the smaller tile. */
@RunWith(RobolectricTestRunner::class)
class PictureInsetTest {

    private val compose = createComposeRule()

    // The rule launches a ComponentActivity, which this library module's test
    // manifest does not declare, so it is registered before the launch.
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

    private var picked by mutableStateOf(true)
    private var tile = IntSize.Zero
    private var picture = IntSize.Zero
    private var drawn = Rect.Zero

    @Test
    fun `the picture is laid out at one size, picked or not, and covers the tile`() {
        compose.setContent {
            val inset = if (picked) 6.dp else 0.dp
            Box(Modifier.size(90.dp, 78.dp).padding(inset).onSizeChanged { tile = it }) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .pictureInsetBy(inset)
                        .onSizeChanged { picture = it }
                        .onGloballyPositioned {
                            drawn = it.findRootCoordinates().localBoundingBoxOf(it, clipBounds = false)
                        },
                )
            }
        }
        val edge = with(compose.density) { 6.dp.roundToPx() }
        val full = with(compose.density) { IntSize(90.dp.roundToPx(), 78.dp.roundToPx()) }

        compose.runOnIdle {
            assertEquals(IntSize(full.width - edge * 2, full.height - edge * 2), tile)
            assertEquals(full, picture)
            assertTrue("$drawn", drawn.left <= edge + SLACK && drawn.right >= edge + tile.width - SLACK)
            assertTrue("$drawn", drawn.top <= edge + SLACK && drawn.bottom >= edge + tile.height - SLACK)
            assertTrue("scaled down: $drawn", drawn.width < full.width && drawn.height < full.height)
        }

        compose.runOnIdle { picked = false }
        compose.runOnIdle {
            assertEquals(full, tile)
            assertEquals(full, picture)
            assertEquals(Rect(0f, 0f, full.width.toFloat(), full.height.toFloat()), drawn)
        }
    }

    private companion object {
        const val SLACK = 0.01f
    }
}
