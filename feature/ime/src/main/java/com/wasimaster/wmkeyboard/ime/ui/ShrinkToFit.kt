package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import kotlin.math.ceil
import kotlin.math.roundToInt

/** The smallest share of its size a key's label is drawn at. A label too wide even there is the text's to cut. */
private const val MinLabelScale = 0.5f

/**
 * Draws a one-line key label smaller where it is too big for its key.
 *
 * The size is settled in the measure pass that asks for it, so a label is
 * right in the frame it appears in, swells and settles over none (#1743), and
 * follows its key both ways (#979). It must not go through the composition:
 * that took a second frame, with the label hidden until then, and a key
 * measured at two widths before that frame could leave its letter hidden until
 * it was pressed (#1973).
 */
internal fun Modifier.shrinkToFit(): Modifier = layout { measurable, constraints ->
    val widthShare = shareOf(constraints.maxWidth, measurable.maxIntrinsicWidth(Constraints.Infinity))
    val label = measurable.measure(Constraints(maxWidth = unscaled(constraints.maxWidth, widthShare)))
    val scale = minOf(widthShare, shareOf(constraints.maxHeight, label.height))
    layout(
        constraints.constrainWidth((label.width * scale).roundToInt()),
        constraints.constrainHeight((label.height * scale).roundToInt()),
    ) {
        if (scale == 1f) {
            label.place(0, 0)
        } else {
            label.placeWithLayer(0, 0) {
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0f)
            }
        }
    }
}

/** What [wanted] has to be drawn at to go in [room]. */
private fun shareOf(room: Int, wanted: Int): Float =
    if (wanted <= room) 1f else (room / wanted.toFloat()).coerceAtLeast(MinLabelScale)

/** The room a label drawn at [scale] has, in its own pixels. */
private fun unscaled(room: Int, scale: Float): Int =
    if (room == Constraints.Infinity) room else ceil(room / scale).toInt()
