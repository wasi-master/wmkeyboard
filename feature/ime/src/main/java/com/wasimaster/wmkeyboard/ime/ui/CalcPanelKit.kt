package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.zIndex
import com.wasimaster.wmkeyboard.core.settings.NumberGrouping
import com.wasimaster.wmkeyboard.core.tools.NumberGroups
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import kotlin.math.roundToInt

// What the calculator's and the converters' panels share (#1536): long numbers
// drawn with separators, and keys that can be put in another order.

/**
 * How long numbers are grouped here, or null for not at all. Provided by the
 * calculator and the converters; everything else draws its text as it is.
 */
internal val LocalDigitGroups = staticCompositionLocalOf<NumberGrouping?> { null }

/** [content] with numbers grouped, where the calculator's setting asks, in the style the number chips use. */
@Composable
internal fun WithDigitGroups(state: KeyboardUiState, content: @Composable () -> Unit) {
    val style = if (state.settings.toolbox.calc.groupDigits) {
        NumberGroups.styleFor(state.settings.smartChips.numberGrouping, state.language.localeTag)
    } else {
        null
    }
    CompositionLocalProvider(LocalDigitGroups provides style, content = content)
}

/** A result as it is shown: [text] with its long numbers grouped. What is inserted stays plain. */
@Composable
internal fun groupedNumbers(text: String): String = NumberGroups.groupIn(text, LocalDigitGroups.current)

/**
 * A field's text with room left for a separator at each of [breaks]. The
 * separators are drawn there and are no part of the text, so the caret, a
 * selection and a tap count the same characters as ever.
 */
internal class SpacedText(val text: AnnotatedString, val breaks: List<Int>)

@Composable
internal fun rememberSpacedText(text: String): SpacedText {
    val style = LocalDigitGroups.current
    return remember(text, style) {
        val breaks = if (style == null) emptyList() else NumberGroups.breaksIn(text, style)
        val spaced = if (breaks.isEmpty()) {
            AnnotatedString(text)
        } else {
            buildAnnotatedString {
                append(text)
                for (at in breaks) addStyle(SpanStyle(letterSpacing = SeparatorRoom), at - 1, at)
            }
        }
        SpacedText(spaced, breaks)
    }
}

/** The room a separator takes, after the digit before it. */
private val SeparatorRoom = 0.26.em

/** Draws [spaced]'s separators in the room its text leaves for them. */
@Composable
internal fun Modifier.digitSeparators(
    spaced: SpacedText,
    color: Color,
    fontSize: TextUnit,
    layout: () -> TextLayoutResult?,
): Modifier {
    if (spaced.breaks.isEmpty()) return this
    val measurer = rememberTextMeasurer()
    val style = LocalTextStyle.current.copy(color = color, fontSize = fontSize)
    val comma = remember(measurer, style) { measurer.measure(",", style) }
    return drawWithContent {
        drawContent()
        val result = layout()?.takeIf { it.layoutInput.text == spaced.text } ?: return@drawWithContent
        val room = SeparatorRoom.value * fontSize.toPx()
        for (at in spaced.breaks) {
            val x = result.getHorizontalPosition(at, usePrimaryDirection = true) - (room + comma.size.width) / 2f
            drawText(comma, topLeft = Offset(x, result.firstBaseline - comma.firstBaseline))
        }
    }
}

// ---- keys in an order of the user's own ----

/** The settings' names for the rows and keypads that can be put in another order. */
internal object CalcRows {
    /** The calculator's keypad, as places in the shipped one. */
    const val KEYPAD = "keypad"

    /** The calculator's functions over it. */
    const val FUNCTIONS = "functions"

    /** The scientific keypad, as places in the shipped one. */
    const val SCIENTIFIC = "scientific"

    /** The unit converter's categories. */
    const val CATEGORIES = "categories"

    /** The currency converter's first currencies. */
    const val CURRENCIES = "currencies"

    /** One category's units. */
    fun units(category: String) = "units:$category"
}

/** The places in the shipped keypad [order] holds, or null where it is not an order of all [size] keys. */
private fun places(order: List<String>?, size: Int): List<Int>? =
    order?.mapNotNull(String::toIntOrNull)?.takeIf { it.size == size && it.toSet() == (0 until size).toSet() }

/**
 * A keypad's rows with its keys moved to where the user put them. Kept as
 * places and not as labels: the digits change with the phone layout and the
 * functions with 2nd, and a key keeps its place through both.
 */
internal fun <T> List<List<T>>.arranged(order: List<String>?): List<List<T>> {
    val keys = flatten()
    val at = places(order, keys.size) ?: return this
    var next = 0
    return map { row -> row.map { keys[at[next++]] } }
}

/** [order] of [size] keys after the ones now at [a] and [b] change places. */
internal fun swappedPlaces(order: List<String>?, size: Int, a: Int, b: Int): List<String> {
    val now = (places(order, size) ?: (0 until size).toList()).toMutableList()
    if (a in now.indices && b in now.indices) {
        val kept = now[a]
        now[a] = now[b]
        now[b] = kept
    }
    return now.map(Int::toString)
}

/**
 * A keypad's key while the keys are being arranged: it follows the finger, and
 * where it is let go it changes places with the key there. Pressing it types
 * nothing.
 */
@Composable
internal fun ArrangeKey(
    row: Int,
    column: Int,
    rowSizes: List<Int>,
    onLift: (Boolean) -> Unit,
    onSwap: (Int, Int) -> Unit,
    modifier: Modifier = Modifier,
    key: @Composable (Modifier) -> Unit,
) {
    val kb = LocalKbTheme.current
    var drag by remember { mutableStateOf(Offset.Zero) }
    val latestSwap by rememberUpdatedState(onSwap)
    val latestLift by rememberUpdatedState(onLift)
    val toRight = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    Box(
        modifier
            .zIndex(if (drag == Offset.Zero) 0f else 1f)
            .graphicsLayer {
                translationX = drag.x
                translationY = drag.y
            },
    ) {
        key(Modifier.fillMaxSize())
        Box(
            Modifier
                .matchParentSize()
                .padding(2.dp)
                .border(1.dp, kb.accent.copy(alpha = 0.6f), kb.keyShape())
                .pointerInput(row, column, rowSizes, toRight) {
                    detectDragGestures(
                        onDragStart = { latestLift(true) },
                        onDragCancel = {
                            drag = Offset.Zero
                            latestLift(false)
                        },
                        onDragEnd = {
                            val toRow = (row + (drag.y / size.height.coerceAtLeast(1)).roundToInt()).coerceIn(rowSizes.indices)
                            val toColumn = (column + toRight * (drag.x / size.width.coerceAtLeast(1)).roundToInt())
                                .coerceIn(0, rowSizes[toRow] - 1)
                            drag = Offset.Zero
                            latestLift(false)
                            val from = rowSizes.take(row).sum() + column
                            val to = rowSizes.take(toRow).sum() + toColumn
                            if (from != to) latestSwap(from, to)
                        },
                    ) { change, amount ->
                        change.consume()
                        drag += amount
                    }
                },
        )
    }
}
