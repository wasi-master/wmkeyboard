package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.core.tools.MathNotation
import com.wasimaster.wmkeyboard.core.tools.MathPaper
import com.wasimaster.wmkeyboard.ime.CaptureSelectionAction
import com.wasimaster.wmkeyboard.ime.CaretText
import com.wasimaster.wmkeyboard.ime.R
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** One place the caret can stand in a formula, [em] the size of the text there. [y] is its baseline. */
internal class PaperStop(val x: Float, val y: Float, val em: Float)

/**
 * A formula laid out, with the caret's place for each index of its source:
 * [stops] has one for every index, and [own] says which of them the drawing
 * gave a place of their own (the rest share the one before).
 */
internal class PaperLayout(val box: MathBox, length: Int) {
    val stops: Array<PaperStop>
    val own: BooleanArray

    init {
        val starts = arrayOfNulls<PaperStop>(length + 1)
        val ends = arrayOfNulls<PaperStop>(length + 1)
        collect(box, 0f, 0f, starts, ends)
        // Where a piece ends and another starts, the caret is at the end of
        // the first: that is where the next key types. See MathPaper.typeset.
        val found = Array(length + 1) { ends[it] ?: starts[it] }
        own = BooleanArray(length + 1) { found[it] != null }
        var last = found.firstOrNull { it != null } ?: PaperStop(0f, 0f, 0f)
        stops = Array(length + 1) { i ->
            found[i]?.let { last = it }
            last
        }
    }

    private fun collect(box: MathBox, x: Float, y: Float, starts: Array<PaperStop?>, ends: Array<PaperStop?>) {
        box.mark?.let { mark ->
            if (mark.start in starts.indices && starts[mark.start] == null) starts[mark.start] = PaperStop(x, y, mark.em)
            if (mark.end in ends.indices) ends[mark.end] = PaperStop(x + box.width, y, mark.em)
        }
        for (part in box.parts) collect(part.box, x + part.dx, y + part.dy, starts, ends)
    }

    /** The index nearest ([x], [y]), both from the formula's left end and baseline. */
    fun indexAt(x: Float, y: Float): Int {
        var best = 0
        var bestCost = Float.MAX_VALUE
        for (i in stops.indices) {
            if (!own[i]) continue
            val stop = stops[i]
            val above = stop.y - stop.em * CARET_UP - y
            val below = y - (stop.y + stop.em * CARET_DOWN)
            // A finger over the top of a fraction means the top, even when the
            // bottom has a place closer to it sideways.
            val cost = abs(stop.x - x) + maxOf(0f, above, below) * 3f
            if (cost < bestCost) {
                bestCost = cost
                best = i
            }
        }
        return best
    }
}

/** How far the caret reaches over and under the baseline, in ems. */
private const val CARET_UP = 0.85f
private const val CARET_DOWN = 0.25f

/** A formula taller than its space shrinks this far before it scrolls instead. */
private const val SMALLEST = 0.6f

private val NoNames = MathNotation.Names()

/** [text] laid out on paper, the caret in it at [caret] (-1 for none); null where it cannot be. */
@Composable
private fun rememberPaper(text: String, caret: Int, names: MathNotation.Names, scope: MathScope): PaperLayout? =
    remember(text, caret, names, scope) {
        scope.typesetter.layoutNode(MathPaper.typeset(text, caret, names))
            ?.takeIf { it.width >= 0f }
            ?.let { PaperLayout(it, text.length) }
    }

/** [text] read out the way it is drawn. */
@Composable
internal fun spokenMath(text: String, names: MathNotation.Names = NoNames): String {
    val context = LocalContext.current
    return remember(text, names, context) {
        MathPaper.spoken(MathNotation.parse(text, names)) { id, args -> context.getString(id, *args.toTypedArray()) }
    }
}

/**
 * A calculator expression being typed, drawn the way it is written on paper
 * (#1574): the paper display's [SearchQueryText]. The caret stands in the
 * drawing, up in a power or down under a bar, and is as tall as the text
 * there. A tap puts it at the nearest place, a press and hold selects the
 * number or name under the finger, or offers Paste.
 *
 * [height] is fixed, so a fraction never pushes the keys down as it is typed
 * (#546): a formula taller than that shrinks to fit, and past [SMALLEST] it
 * scrolls.
 */
@Composable
internal fun PaperExpression(
    text: String,
    active: Boolean,
    placeholder: String,
    textColor: Color,
    fontSize: TextUnit,
    height: Dp,
    modifier: Modifier = Modifier,
    alignEnd: Boolean = true,
    names: MathNotation.Names = NoNames,
) {
    val handle = LocalCaptureCaret.current
    val toApp = active && handle.toApp
    val caret = if (active && !toApp) handle.at.coerceIn(0, text.length) else -1
    val scope = rememberMathScope(fontSize)
    val paper = rememberPaper(text, caret, names, scope)
    val spoken = if (text.isEmpty()) placeholder else spokenMath(text, names)
    val back = stringResource(R.string.ime_math_caret_back_desc)
    val forward = stringResource(R.string.ime_math_caret_forward_desc)
    val owner = remember { SelectionAnchor() }
    val overlay = LocalSelectionOverlay.current
    var caretBar by remember(text, active) { mutableStateOf(false) }
    val latest by rememberUpdatedState(handle)
    Box(
        modifier = modifier
            .height(height)
            .onGloballyPositioned {
                owner.coordinates = it
                overlay?.moved(owner)
            }
            .then(if (toApp) Modifier.alpha(FieldToAppAlpha) else Modifier)
            .pointerInput(active, text) {
                if (!active) return@pointerInput
                // Beside the formula: the caret goes to its end.
                detectTapGestures(
                    onLongPress = { caretBar = true },
                    onTap = {
                        caretBar = false
                        if (latest.toApp) latest.onFocusSwitch?.invoke() else latest.onCaretTap(text.length)
                    },
                )
            }
            .semantics(mergeDescendants = true) {
                contentDescription = spoken
                if (caret >= 0 && text.isNotEmpty()) {
                    customActions = listOf(
                        CustomAccessibilityAction(back) { latest.onCaretTap((caret - 1).coerceAtLeast(0)); true },
                        CustomAccessibilityAction(forward) { latest.onCaretTap((caret + 1).coerceAtMost(text.length)); true },
                    )
                }
            },
        contentAlignment = if (alignEnd) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        PaperSelectionBar(owner, text, handle, shown = caret >= 0, caretBar = caretBar) { caretBar = false }
        when {
            text.isEmpty() && caret < 0 -> Text(placeholder, color = textColor, fontSize = fontSize, maxLines = 1)
            // Never in practice; the expression itself is better than nothing.
            paper == null -> Text(text, color = textColor, fontSize = fontSize, maxLines = 1)
            else -> PaperCanvas(
                paper, text, caret, handle, textColor, scope.em, height,
                onHold = { caretBar = !it },
                onTap = { caretBar = false },
            )
        }
    }
}

/** The formula with its selection and caret, scrolled to keep the caret in view. */
@Composable
private fun PaperCanvas(
    paper: PaperLayout,
    text: String,
    caret: Int,
    handle: CaptureCaretHandle,
    color: Color,
    em: Float,
    height: Dp,
    onHold: (selected: Boolean) -> Unit,
    onTap: () -> Unit,
) {
    val density = LocalDensity.current
    val accent = LocalKbTheme.current.accent.copy(alpha = 0.3f)
    val haptic = LocalHapticFeedback.current
    val latest by rememberUpdatedState(handle)
    // Room for the caret at either end, and for a line's height when empty.
    val pad = em * 0.25f
    val up = maxOf(paper.box.ascent, em * CARET_UP) + pad / 2
    val down = maxOf(paper.box.descent, em * CARET_DOWN) + pad / 2
    val fit = min(1f, with(density) { height.toPx() } / (up + down)).coerceAtLeast(SMALLEST)
    val width = (paper.box.width + pad * 2) * fit
    val tall = (up + down) * fit
    val sideways = rememberScrollState()
    val downwards = rememberScrollState()
    val lit = rememberCaretBlink(text to caret)
    val stop = if (caret >= 0) paper.stops[caret] else null
    if (stop != null) {
        val x = (pad + stop.x) * fit
        val y = (up + stop.y) * fit
        LaunchedEffect(x, y, sideways.maxValue, downwards.maxValue, sideways.viewportSize, downwards.viewportSize) {
            sideways.scrollTo(shownAt(x, em, sideways.value, sideways.viewportSize, sideways.maxValue))
            downwards.scrollTo(shownAt(y, em * fit, downwards.value, downwards.viewportSize, downwards.maxValue))
        }
    }
    Box(Modifier.horizontalScroll(sideways).verticalScroll(downwards)) {
        Canvas(
            Modifier
                .size(with(density) { width.toDp() }, with(density) { tall.toDp() })
                .then(
                    if (caret < 0) {
                        Modifier
                    } else {
                        Modifier.pointerInput(paper, fit) {
                            fun indexAt(at: Offset) = paper.indexAt(at.x / fit - pad, at.y / fit - up)
                            detectTapGestures(
                                onLongPress = { at ->
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    val index = indexAt(at)
                                    val word = CaretText.wordSpanAt(text, index)
                                    if (word != null) {
                                        latest.onSelect(word.first, word.last + 1)
                                    } else {
                                        latest.onCaretTap(index)
                                    }
                                    onHold(word != null)
                                },
                                onTap = { at ->
                                    onTap()
                                    latest.onCaretTap(indexAt(at))
                                },
                            )
                        }
                    },
                ),
        ) {
            scale(fit, fit, pivot = Offset.Zero) {
                if (caret >= 0 && handle.hasSelection) {
                    // A piece at a time: a selection can take in half a fraction.
                    for (i in handle.selectionStart until handle.selectionEnd.coerceAtMost(text.length)) {
                        if (!paper.own[i + 1]) continue
                        val from = paper.stops[i]
                        val to = paper.stops[i + 1]
                        if (from.y != to.y || to.x <= from.x) continue
                        drawRect(
                            accent,
                            Offset(pad + from.x, up + to.y - to.em * CARET_UP),
                            Size(to.x - from.x, to.em * (CARET_UP + CARET_DOWN)),
                        )
                    }
                }
                paper.box.draw(this, pad, up, color)
                if (stop != null && !handle.hasSelection && lit.value) {
                    val size = if (stop.em > 0f) stop.em else em
                    drawRect(
                        color,
                        Offset(pad + stop.x - 0.75.dp.toPx(), up + stop.y - size * CARET_UP),
                        Size(1.5.dp.toPx(), size * (CARET_UP + CARET_DOWN)),
                    )
                }
            }
        }
    }
}

/** Where to scroll to have [at] on screen with [margin] either side, moving as little as it takes. */
private fun shownAt(at: Float, margin: Float, now: Int, viewport: Int, max: Int): Int {
    if (viewport <= 0) return now
    val want = when {
        at - margin < now -> at - margin
        at + margin > now + viewport -> at + margin - viewport
        else -> return now
    }
    return want.roundToInt().coerceIn(0, max)
}

/** The caret's blink, solid again after every change of [restartKey] and under reduce motion. */
@Composable
private fun rememberCaretBlink(restartKey: Any?): State<Boolean> {
    val reduceMotion = LocalKbTheme.current.reduceMotion
    val lit = remember { mutableStateOf(true) }
    LaunchedEffect(restartKey, reduceMotion) {
        lit.value = true
        if (reduceMotion) return@LaunchedEffect
        while (true) {
            delay(500)
            lit.value = !lit.value
        }
    }
    return lit
}

/**
 * Cut, copy and paste for a [PaperExpression], at its left end. The overlay's
 * handles follow a line of text, which a formula is not, so it is asked for
 * the bar alone, as at a bare caret.
 */
@Composable
private fun PaperSelectionBar(
    owner: SelectionAnchor,
    text: String,
    handle: CaptureCaretHandle,
    shown: Boolean,
    caretBar: Boolean,
    onDismiss: () -> Unit,
) {
    val selecting = shown && handle.hasSelection && handle.selectionEnd <= text.length
    val cut = stringResource(CommonR.string.common_cut)
    val copy = stringResource(CommonR.string.common_copy)
    val paste = stringResource(CommonR.string.common_paste)
    val all = stringResource(CommonR.string.common_select_all)
    val onAction = handle.onSelectionAction
    val whole = handle.selectionEnd - handle.selectionStart == text.length
    val dismiss by rememberUpdatedState(onDismiss)
    val actions = remember(onAction, selecting, whole, cut, copy, paste, all) {
        fun action(label: String, what: CaptureSelectionAction) = SelectionBarAction(label) {
            dismiss()
            onAction(what)
        }
        buildList {
            if (selecting) {
                add(action(cut, CaptureSelectionAction.CUT))
                add(action(copy, CaptureSelectionAction.COPY))
            }
            add(action(paste, CaptureSelectionAction.PASTE))
            if (!whole) add(action(all, CaptureSelectionAction.SELECT_ALL))
        }
    }
    PublishSelection(
        owner = owner,
        shown = selecting || shown && caretBar,
        start = 0,
        end = 0,
        coordinates = { owner.coordinates },
        layout = { null },
        actions = actions,
        dismissOnOutsideTap = !selecting,
        onChange = { _, _, _ -> },
        onDismiss = { dismiss() },
    )
}

/**
 * [text] drawn on paper to be read, not edited: an answer, or a line of the
 * equation page. Shrinks to fit [maxHeight], and scrolls sideways when it is
 * wider than its place.
 */
@Composable
internal fun PaperText(
    text: String,
    color: Color,
    fontSize: TextUnit,
    maxHeight: Dp,
    modifier: Modifier = Modifier,
    alignEnd: Boolean = false,
    names: MathNotation.Names = NoNames,
) {
    val scope = rememberMathScope(fontSize)
    val paper = rememberPaper(text, -1, names, scope)
    val spoken = spokenMath(text, names)
    Box(
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = spoken },
        contentAlignment = if (alignEnd) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        if (paper == null) {
            Text(text, color = color, fontSize = fontSize, maxLines = 1)
            return@Box
        }
        val density = LocalDensity.current
        val em = scope.em
        val up = maxOf(paper.box.ascent, em * 0.75f) + em * 0.1f
        val down = maxOf(paper.box.descent, em * 0.2f) + em * 0.1f
        val fit = min(1f, with(density) { maxHeight.toPx() } / (up + down))
        Box(Modifier.horizontalScroll(rememberScrollState())) {
            Canvas(
                Modifier.size(
                    with(density) { (paper.box.width * fit).toDp() },
                    with(density) { ((up + down) * fit).toDp() },
                ),
            ) {
                scale(fit, fit, pivot = Offset.Zero) { paper.box.draw(this, 0f, up, color) }
            }
        }
    }
}

/**
 * The answer under a paper expression: `= 3/4 = 0.75` with the fraction
 * stacked, or `≈` where the decimals stop short of it.
 */
@Composable
internal fun PaperResult(
    text: String,
    ok: Boolean,
    color: Color,
    fontSize: TextUnit,
    height: Dp,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxWidth().height(height), contentAlignment = Alignment.CenterEnd) {
        if (ok) {
            PaperText(text, color, fontSize, height, alignEnd = true)
        } else {
            Text(text, color = color, fontSize = fontSize, maxLines = 1)
        }
    }
}
