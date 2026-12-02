package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.core.theme.PopupHighlight
import com.wasimaster.wmkeyboard.core.theme.ThemeSpec
import com.wasimaster.wmkeyboard.core.theme.popupHighlightShape

/**
 * The active theme's [PopupHighlight], provided by [KeyboardThemeProvider]
 * beside [LocalKbTheme] rather than carried in [KbTheme], which has no room
 * for another field. Only the popups that light an entry read it.
 */
val LocalPopupHighlight = staticCompositionLocalOf { PopupHighlight.CIRCLE }

/** The highlight shape of [spec], the theme on screen; the round fill for none. */
internal fun popupHighlightOf(spec: ThemeSpec?): PopupHighlight =
    spec?.popupHighlightShape ?: PopupHighlight.CIRCLE

/** Corner radius of [PopupHighlight.SQUARE]. */
private val SquareHighlightCorner = 4.dp

/** Line width of [PopupHighlight.BORDER]. */
private val BorderHighlightWidth = 2.dp

/**
 * Draws the long-press highlight of [kind] over [at], in this scope's
 * coordinates: [CIRCLE][PopupHighlight.CIRCLE] fills [shape], the popup's own,
 * [SQUARE][PopupHighlight.SQUARE] fills a rectangle with small rounded corners,
 * and [BORDER][PopupHighlight.BORDER] strokes [shape] just inside [at], so an
 * outline clipped to the entry keeps its full width.
 */
fun DrawScope.drawPopupHighlight(kind: PopupHighlight, shape: Shape, at: Rect, color: Color) {
    if (at.width <= 0f || at.height <= 0f) return
    when (kind) {
        PopupHighlight.CIRCLE -> {
            val outline = shape.createOutline(at.size, layoutDirection, this)
            translate(at.left, at.top) { drawOutline(outline, color) }
        }
        PopupHighlight.SQUARE -> drawRoundRect(
            color = color,
            topLeft = at.topLeft,
            size = at.size,
            cornerRadius = CornerRadius(SquareHighlightCorner.toPx()),
        )
        PopupHighlight.BORDER -> {
            val width = BorderHighlightWidth.toPx()
            val inner = at.deflate(width / 2f)
            if (inner.width <= 0f || inner.height <= 0f) return
            val outline = shape.createOutline(inner.size, layoutDirection, this)
            translate(inner.left, inner.top) { drawOutline(outline, color, style = Stroke(width)) }
        }
    }
}

/**
 * The highlight of [kind] behind the whole of what this modifies: the theme
 * editor's still drawing of the alternates, where one entry is lit and
 * nothing slides.
 */
fun Modifier.popupHighlightBehind(kind: PopupHighlight, shape: Shape, color: Color): Modifier =
    drawBehind { drawPopupHighlight(kind, shape, size.toRect(), color) }

/**
 * The colour of the text on the lit entry: the theme's Selected text on a
 * fill, and the popup text when the highlight is only a border, since the
 * entry then keeps the popup's own background.
 */
@Composable
@ReadOnlyComposable
internal fun KbTheme.popupLitText(): Color =
    if (LocalPopupHighlight.current == PopupHighlight.BORDER) popupText else popupSelectedText
