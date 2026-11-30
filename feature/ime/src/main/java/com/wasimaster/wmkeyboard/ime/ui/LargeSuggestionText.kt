package com.wasimaster.wmkeyboard.ime.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.core.settings.PlainSuggestionTextScale
import kotlin.math.roundToInt

// Suggestion text above 160% (#1480). Up to there every row draws its text at
// the size asked for, centred by the font's own line, and nothing in this file
// runs. Past it a line is only drawn as large as its place is tall enough for,
// which is judged by what the letters cover and not by the font's line height:
// a Han font's line is half as tall again as its characters, so going by it
// would draw 200% smaller than 160% is drawn on the bar as it ships.

/** How far text reaches above and below its baseline, for each unit of its size. */
internal data class InkReach(val above: Float, val below: Float) {
    val height: Float get() = above + below

    fun union(other: InkReach): InkReach = InkReach(maxOf(above, other.above), maxOf(below, other.below))
}

/**
 * The size, in px, for text asked to be [wanted] px in a place [room] px tall.
 *
 * [words] is the text itself and [row] that with ordinary letters added. Going
 * by [row] keeps one size from word to word, whether or not this one has a tall
 * letter. Up to [plain], the size at 160%, it goes by [words] alone, so text
 * past 160% is only drawn smaller than that where it would be cut off at it.
 */
internal fun fittedTextPx(wanted: Float, plain: Float, room: Float, words: InkReach, row: InkReach): Float {
    val steady = if (row.height > 0f) room / row.height else wanted
    val tightest = if (words.height > 0f) room / words.height else steady
    return minOf(wanted, maxOf(steady, minOf(plain, tightest)))
}

/**
 * How far down a place [room] px tall the baseline of text [size] px large
 * goes: ordinary letters in the middle, moved only as far as [words] needs to
 * stay inside.
 */
internal fun fittedBaselinePx(size: Float, room: Float, words: InkReach, row: InkReach): Float {
    val centred = (room + (row.above - row.below) * size) / 2f
    val highest = words.above * size
    return centred.coerceIn(highest, maxOf(highest, room - words.below * size))
}

/**
 * How much of its size a word past 160% keeps where it is too wide, before
 * anything else is done to fit it: down to [plainShare], the part of its size
 * that 160% is, so a word is never cut short that had room at 160%. A little
 * under the width, since the space between letters does not shrink with them.
 */
internal fun easeLargeText(measuredWidthPx: Float, availableWidthPx: Float, plainShare: Float): Float =
    if (plainShare >= 1f || availableWidthPx <= 0f || measuredWidthPx <= availableWidthPx) {
        1f
    } else {
        (availableWidthPx * EasedWidthShare / measuredWidthPx).coerceIn(plainShare, 1f)
    }

/** A line of text past 160%: its size, and where in its place it goes. See [rememberLargeTextLine]. */
internal class LargeTextLine(
    val size: TextUnit,
    /** What part of [size] the size at 160% is, at most all of it; see [easeLargeText]. */
    val plainShare: Float,
    /** The height of the line's place, which its node takes. */
    val height: Int,
    private val sizePx: Float,
    private val room: Float,
    private val edge: Float,
    private val words: InkReach,
    private val row: InkReach,
) {
    /** The baseline of the line drawn at [scale] of [size], from the top of its place. */
    fun baseline(scale: Float): Int = (edge + fittedBaselinePx(sizePx * scale, room, words, row)).roundToInt()
}

/** The two lines of a strip of words: the best word's, and the others' at the theme's size for them (#504). */
internal class LargeStripLines(val best: LargeTextLine, val others: LargeTextLine)

/**
 * How to draw text at [textScale] in a place [room] tall, or null up to 160%,
 * where it is drawn as it always was.
 *
 * [size] is the text's size at 100%, and [style] names its font. [words] is
 * everything drawn on the line and on the lines beside it, so that they all
 * come out one size. [below] is kept clear under the text, for a key badge.
 * [maxScale] holds text back that shares its row with other things.
 */
@Composable
internal fun rememberLargeTextLine(
    textScale: Float,
    size: TextUnit,
    style: TextStyle,
    room: Dp,
    below: Dp = 0.dp,
    maxScale: Float = Float.MAX_VALUE,
    words: () -> List<String>,
): LargeTextLine? {
    if (textScale <= PlainSuggestionTextScale || !size.isSp || room <= 0.dp || room == Dp.Infinity) return null
    val shown = words()
    val density = LocalDensity.current
    val resolver = LocalFontFamilyResolver.current
    // The heaviest weight the rows use, which reaches furthest. State, so a
    // font still loading is measured again when it lands.
    val resolved = remember(resolver, style.fontFamily) { resolver.resolve(style.fontFamily, FontWeight.SemiBold) }
    val typeface = resolved.value as? Typeface
    val scale = textScale.coerceAtMost(maxScale)
    return remember(shown, typeface, size, scale, room, below, density) {
        val own = inkReach(shown.joinToString(" "), typeface)
        val row = own.union(inkReach(OrdinaryLetters, typeface))
        with(density) {
            val edge = LargeTextEdge.toPx()
            val space = (room - below - LargeTextEdge * 2).coerceAtLeast(1.dp).toPx()
            val plain = (size * PlainSuggestionTextScale).toPx()
            // Sizes are worked out in px: a large font size setting grows
            // large text less than small, so half the sp is not half the px.
            val px = fittedTextPx((size * scale).toPx(), plain, space, own, row)
            LargeTextLine(
                size = px.toSp(),
                plainShare = (plain / px).coerceAtMost(1f),
                height = room.roundToPx(),
                sizePx = px,
                room = space,
                edge = edge,
                words = own,
                row = row,
            )
        }
    }
}

/** [rememberLargeTextLine] for a strip of words, whose others are [othersScale] the size of the best. */
@Composable
internal fun rememberLargeStripLines(
    textScale: Float,
    size: TextUnit,
    othersScale: Float,
    style: TextStyle,
    room: Dp,
    below: Dp,
    words: () -> List<String>,
): LargeStripLines? {
    val best = rememberLargeTextLine(textScale, size, style, room, below, words = words) ?: return null
    val others = if (othersScale == 1f) {
        best
    } else {
        rememberLargeTextLine(textScale, size * othersScale, style, room, below, words = words) ?: best
    }
    return LargeStripLines(best, others)
}

/** What [text] covers in [typeface], and in the fonts that stand in for what it lacks. */
private fun inkReach(text: String, typeface: Typeface?): InkReach {
    if (text.isBlank()) return InkReach(0f, 0f)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.typeface = typeface
    paint.textSize = InkMeasurePx
    val bounds = android.graphics.Rect()
    paint.getTextBounds(text, 0, text.length, bounds)
    return InkReach(above = -bounds.top / InkMeasurePx, below = bounds.bottom / InkMeasurePx)
}

/** The style for text on [line]: without the line height it inherits, which would cut tall text off. */
internal fun TextStyle.onLargeLine(line: LargeTextLine?): TextStyle =
    if (line == null) this else copy(lineHeight = TextUnit.Unspecified)

/**
 * Puts one line of text, drawn at [scale] of the line's size, where [line]
 * says, in a node as tall as the line's place. Nothing for a null [line].
 */
internal fun Modifier.onLargeLine(line: LargeTextLine?, scale: Float = 1f): Modifier =
    if (line == null) {
        this
    } else {
        layout { measurable, constraints ->
            // As tall as the font asks for: held to the place, a line of text
            // clips itself to it, where its letters may well fit.
            val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
            val first = placeable[FirstBaseline]
            val y = if (first == AlignmentLine.Unspecified) {
                (line.height - placeable.height) / 2
            } else {
                line.baseline(scale) - first
            }
            layout(placeable.width, line.height) { placeable.place(0, y) }
        }
    }

/**
 * A word on [line] in a place [width] wide, at as much of the line's size as
 * the width allows ([easeLargeText]) and cut short only past that.
 */
@Composable
internal fun LargeLineWord(
    text: String,
    line: LargeTextLine,
    width: Dp,
    color: Color,
    fontWeight: FontWeight,
    modifier: Modifier = Modifier,
) {
    val style = LocalTextStyle.current.onLargeLine(line)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val scale = remember(text, line, width, fontWeight, style, density) {
        val measured = measurer.measure(
            text = text,
            style = style.merge(TextStyle(fontSize = line.size, fontWeight = fontWeight)),
            maxLines = 1,
            softWrap = false,
        ).size.width
        easeLargeText(measured.toFloat(), with(density) { width.toPx() }, line.plainShare)
    }
    Text(
        text = text,
        modifier = modifier.onLargeLine(line, scale),
        color = color,
        fontSize = line.size * scale,
        fontWeight = fontWeight,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        style = style,
    )
}

/**
 * Letters with what most words have: the tallest without an accent, a tail
 * below the line, and a Han character. Words that reach further, with accents
 * or in another script, count for themselves.
 */
private const val OrdinaryLetters = "Hlgj国"

/** What [InkReach] is measured at: large enough that whole px are exact enough. */
private const val InkMeasurePx = 200f

/** Kept clear above and below large text, which also takes up the rounding. */
private val LargeTextEdge = 1.dp

/** See [easeLargeText]. */
private const val EasedWidthShare = 0.97f
