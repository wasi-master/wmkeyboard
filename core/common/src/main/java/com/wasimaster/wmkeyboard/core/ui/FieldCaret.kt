package com.wasimaster.wmkeyboard.core.ui

import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/*
 * The caret in the keyboard's own text fields, the same in all of them (#1633).
 *
 * The keys are rerouted to these fields, and none is a field Android knows, so
 * nothing draws a caret in them but the keyboard. It is a plain bar in the
 * colour of the text, which is always readable on the field, and as tall as
 * that text. The height comes from the font size and the baseline, never from
 * the line: a Material line is 24 sp whatever the text in it, so a caret as
 * tall as the line towers over small text, and one put at the line's top sits
 * above it.
 */

/** How wide the caret is. */
val FieldCaretWidth: Dp = 1.5.dp

/** How far the caret reaches over and under the baseline, in ems of the text it is in. */
const val FieldCaretUp: Float = 0.9f
const val FieldCaretDown: Float = 0.25f

/** How long the caret is lit, and then out. */
private const val BLINK_MS = 500L

/** Compose's size for text that names none, in sp. */
private const val DEFAULT_FONT_SP = 14f

/**
 * Whether the caret is lit. Read it only while drawing, so a blink redraws the
 * caret and recomposes nothing.
 *
 * It is lit again at every change of [restartKey]: give it the text and where
 * the caret is, so the caret is solid while typing and when a tap moves it.
 * Reduce motion keeps it lit, as it still has to mark where typing lands.
 * [shown] false stops the clock for a field with no caret.
 */
@Composable
fun rememberCaretBlink(restartKey: Any?, reduceMotion: Boolean, shown: Boolean = true): State<Boolean> {
    val lit = remember { mutableStateOf(true) }
    LaunchedEffect(restartKey, reduceMotion, shown) {
        lit.value = true
        if (reduceMotion || !shown) return@LaunchedEffect
        while (true) {
            delay(BLINK_MS)
            // On a frame, so the blink waits while the window is hidden: a
            // delay alone goes on waking the phone for a caret nobody sees.
            withFrameNanos { lit.value = !lit.value }
        }
    }
    return lit
}

/**
 * Draws the caret at [offset] over the text this is on, or none where [offset]
 * is negative. It goes outside any padding on the text's right, which keeps the
 * text where the layout has it and gives a caret at its end room to stand.
 *
 * [layout] is the text's latest layout. One of any other text than [text] is
 * of a frame before, and asking that for an offset past its end throws (#252),
 * so it draws nothing.
 */
fun Modifier.fieldCaret(
    offset: Int,
    text: String,
    color: Color,
    lit: State<Boolean>,
    layout: () -> TextLayoutResult?,
): Modifier = drawWithContent {
    drawContent()
    if (offset < 0 || !lit.value) return@drawWithContent
    val result = layout()?.takeIf { it.layoutInput.text.text == text } ?: return@drawWithContent
    drawFieldCaret(result, offset, color)
}

/** The caret at [offset] of [layout], which is drawn at this scope's top left. */
fun DrawScope.drawFieldCaret(layout: TextLayoutResult, offset: Int, color: Color) {
    val input = layout.layoutInput
    val at = offset.coerceIn(0, input.text.length)
    // Beside a picture set in the text, the caret is as tall as the picture.
    val picture = layout.placeholderRects.getOrNull(input.placeholders.indexOfFirst { at in it.start..it.end })
    val top: Float
    val bottom: Float
    if (picture != null) {
        top = picture.top
        bottom = picture.bottom
    } else {
        val base = input.style.fontSize.takeIf { it.isSp }?.value ?: DEFAULT_FONT_SP
        val em = with(input.density) { caretFontSize(input.text, base, at).sp.toPx() }
        val line = layout.getLineForOffset(at).coerceAtMost(layout.lineCount - 1)
        val baseline = layout.getLineBaseline(line)
        top = baseline - em * FieldCaretUp
        bottom = baseline + em * FieldCaretDown
    }
    val width = FieldCaretWidth.roundToPx().coerceAtLeast(1).toFloat()
    val left = layout.getCursorRect(at).left.roundToInt().toFloat().coerceIn(0f, (size.width - width).coerceAtLeast(0f))
    val from = top.roundToInt().toFloat()
    drawRect(color, Offset(left, from), Size(width, bottom.roundToInt() - from))
}

/**
 * The font size, in sp, of the text a caret at [offset] stands by: the larger
 * of the two characters around it on its line, so it fits a heading from
 * either end. [base] is the size of text with none of its own, and of an empty
 * line. A character with no size, such as the hidden `#` of a note's heading,
 * is not one to fit.
 */
internal fun caretFontSize(text: AnnotatedString, base: Float, offset: Int): Float {
    val spans = text.spanStyles
    if (spans.isEmpty()) return base
    val chars = text.text
    fun sizeAt(index: Int): Float {
        if (index !in chars.indices || chars[index] == '\n') return 0f
        var size = base
        for (span in spans) {
            if (index < span.start || index >= span.end) continue
            val font = span.item.fontSize
            if (font.isSp) size = font.value else if (font.isEm) size *= font.value
        }
        return size
    }
    return maxOf(sizeAt(offset - 1), sizeAt(offset)).takeIf { it > 0f } ?: base
}

/**
 * The caret of an empty field, on its own in front of the hint and where the
 * first character will be. It is an empty text in the field's [fontSize], so it
 * has the line and the baseline that character will have, and the caret does
 * not move when it is typed.
 */
@Composable
fun EmptyFieldCaret(color: Color, fontSize: TextUnit, reduceMotion: Boolean, modifier: Modifier = Modifier) {
    val lit = rememberCaretBlink(Unit, reduceMotion)
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        text = "",
        fontSize = fontSize,
        maxLines = 1,
        onTextLayout = { layout = it },
        modifier = modifier
            // The field says what it is; this is only a drawing.
            .clearAndSetSemantics {}
            .fieldCaret(0, "", color, lit) { layout }
            .width(FieldCaretWidth),
    )
}

/**
 * Where a field scrolled to [now] has to scroll to show a caret at [at] with
 * [margin] on each side of it, moving as little as that takes. All in pixels.
 */
fun scrollToShowCaret(at: Float, margin: Float, now: Int, viewport: Int, max: Int): Int {
    if (viewport <= 0) return now
    val want = when {
        at - margin < now -> at - margin
        at + margin > now + viewport -> at + margin - viewport
        else -> return now
    }
    return want.roundToInt().coerceIn(0, max)
}
