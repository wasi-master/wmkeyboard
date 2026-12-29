package com.wasimaster.wmkeyboard.app

import android.content.res.Configuration
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import com.wasimaster.wmkeyboard.core.layout.KeyboardLayout
import com.wasimaster.wmkeyboard.core.layout.LetterRowPads
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.ScreenVariant
import com.wasimaster.wmkeyboard.core.settings.SidePadScaleRange
import com.wasimaster.wmkeyboard.core.settings.activeThemeSpec
import com.wasimaster.wmkeyboard.core.settings.applyLayoutTheme
import com.wasimaster.wmkeyboard.core.settings.applyThemeOverrides
import kotlin.math.roundToInt

/**
 * The side padding a layout is typed on with, for the editor's grid to draw
 * (#1943): [board] narrows every row, [letters] moves only the rows of
 * characters in. One of the two is always [LetterRowPads.None].
 */
internal data class EditorSidePads(val board: LetterRowPads, val letters: LetterRowPads)

/** [editorSidePads] for the theme and the screen the editor is on. */
@Composable
internal fun watchEditorSidePads(settings: LiveSettings, layout: KeyboardLayout, panel: Boolean): EditorSidePads {
    val dark = isSystemInDarkTheme()
    val configuration = LocalConfiguration.current
    val variant = ScreenVariant.of(
        landscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE,
        unfolded = configuration.smallestScreenWidthDp >= ScreenVariant.UNFOLDED_MIN_DP,
    )
    return settings.watch { it.editorSidePads(layout, panel, dark, variant) }
}

/**
 * The pads as the keyboard settles them: a size set for this screen shape, then
 * the layout's own, then its theme's, then the Layout & size sliders.
 *
 * With Side padding on letters only, a [panel] keeps the whole width, and a
 * honeycomb is narrowed whole, since its rows fit together at one width only.
 */
internal fun KeyboardSettings.editorSidePads(
    layout: KeyboardLayout,
    panel: Boolean,
    dark: Boolean,
    variant: ScreenVariant,
): EditorSidePads {
    val dressed = applyLayoutTheme(layout.themeId)
    val theme = dressed.activeThemeSpec(dark)
    val behavior = dressed.applyThemeOverrides(theme).layoutBehavior
    val screen = sizingOverrides[variant]
    val own = layout.appearance
    val pads = LetterRowPads(
        left = (screen?.sidePadLeftScale ?: own?.sidePadLeftScale ?: behavior.sidePadLeftScale)
            .coerceIn(SidePadScaleRange),
        right = (screen?.sidePadRightScale ?: own?.sidePadRightScale ?: behavior.sidePadRightScale)
            .coerceIn(SidePadScaleRange),
    )
    val honeycomb = layout.hex || theme?.honeycomb == true
    return when {
        !behavior.sidePadLettersOnly || (honeycomb && !panel) -> EditorSidePads(pads, LetterRowPads.None)
        panel -> EditorSidePads(LetterRowPads.None, LetterRowPads.None)
        else -> EditorSidePads(LetterRowPads.None, pads)
    }
}

/** Moves the content in from both edges by [pads], shares of the width it is given. */
internal fun Modifier.sidePads(pads: LetterRowPads): Modifier = if (pads == LetterRowPads.None) {
    this
} else {
    layout { measurable, constraints ->
        val width = constraints.maxWidth
        val left = (width * pads.left).roundToInt()
        val inner = (width - left - (width * pads.right).roundToInt()).coerceAtLeast(0)
        val placeable = measurable.measure(constraints.copy(minWidth = inner, maxWidth = inner))
        layout(width, placeable.height) { placeable.place(left, 0) }
    }
}
