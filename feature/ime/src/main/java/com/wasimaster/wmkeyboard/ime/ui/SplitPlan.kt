package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.layout.KeyboardLayout
import com.wasimaster.wmkeyboard.core.layout.sidePadFor
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.SplitCut
import com.wasimaster.wmkeyboard.core.settings.SplitHalfDpRange
import com.wasimaster.wmkeyboard.core.settings.SplitHalfUnit
import com.wasimaster.wmkeyboard.core.settings.SplitHalfWidthRange
import com.wasimaster.wmkeyboard.core.settings.SplitHalvesSettings
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * How a split board cuts its rows and how wide it draws the halves: what the
 * split settings come to, apart from any one row. Null in the renderer is a
 * board in one piece.
 *
 * All of the arithmetic is here and none of the drawing, so it can be tested
 * without a screen. [cutRow] answers for one row; the renderer resolves the
 * keys it hands back and lays them out by weight.
 */
@Immutable
internal data class SplitPlan(
    /** The centre gap, in percent of the width the row is measured against. */
    val gapPercent: Int,
    /** Whether a spacebar that meets the cut is divided too (#399). */
    val splitSpacebar: Boolean = true,
    /** Which half the keys in the middle of a long row go to. */
    val cut: SplitCut = SplitCut.MIDDLE,
    /** What each half is drawn at, as a share of what the gap leaves it (#1607). */
    val halves: SplitHalfScales = SplitHalfScales.Full,
    /** The halves at set widths, in place of [gapPercent] and [halves]. */
    val fixed: FixedHalves? = null,
) {
    /** The gap on a row or board [gridWeight] wide, as a layout weight. */
    fun gapWeight(gridWeight: Float): Float =
        if (fixed == null) gridWeight * gapPercent / 100f else gridWeight * fixed.gap / (1f - fixed.gap)

    /** What [row] weighs once cut: its keys, its centring and the gap, whatever the halves are drawn at. */
    fun rowWeight(row: List<Key>, gridWeight: Float): Float {
        // At set widths the halves and the gap add up to the board. A row of
        // one key has no halves, so it weighs what it always did.
        if (fixed != null && row.size >= 2) return gridWeight
        val whole = row.weight() + sidePadFor(row, gridWeight).coerceAtLeast(0f) * 2f
        return if (fixed == null) whole + gapWeight(gridWeight) else whole
    }

    /**
     * What a key is drawn at, as a share of its width on a board [gridWeight]
     * wide in one piece, the two halves taken together: for whatever measures
     * a touch in key widths.
     */
    fun keyScale(gridWeight: Float): Float =
        if (fixed == null) {
            (halves.left + halves.right) / 2f / (1f + gapPercent / 100f)
        } else {
            (fixed.left / fixed.leftUnits + fixed.right / fixed.rightUnits) / 2f * gridWeight
        }

    /**
     * [row] cut in two, on a board [gridWeight] wide. A row that [fills] has no
     * pitch to share with the rest of the board, as the number row has not: at
     * [fixed] widths its keys take the whole of their half.
     */
    fun cutRow(row: List<Key>, gridWeight: Float, fills: Boolean = false): SplitRow =
        if (fixed == null) {
            cutByShare(row, gridWeight)
        } else {
            cutToWidth(fixed, row, gridWeight, fills || row.overflows(gridWeight))
        }

    /**
     * The halves at [FixedHalves]' widths. The weights still add up to
     * [gridWeight], so a half's share of them is its share of the board, and
     * the gap is whatever the two leave.
     */
    private fun cutToWidth(fixed: FixedHalves, row: List<Key>, gridWeight: Float, fills: Boolean): SplitRow {
        val (left, right) = splitKeys(row, cut)
        // A row of one key has no halves to size.
        if (right.isEmpty()) return SplitRow(left)
        val pad = sidePadFor(row, gridWeight).coerceAtLeast(0f)
        val bridge = if (splitSpacebar) -1 else spaceAtCut(left, right)
        if (bridge >= 0) {
            val leftUnits = pad + row.subList(0, bridge).weight()
            val rightUnits = pad + row.subList(bridge + 1, row.size).weight()
            val leftScale = gridWeight * fixed.left / maxOf(fixed.leftUnits, leftUnits)
            val rightScale = gridWeight * fixed.right / maxOf(fixed.rightUnits, rightUnits)
            // The spacebar is everything the two halves' other keys leave.
            val space = gridWeight - leftUnits * leftScale - rightUnits * rightScale
            return SplitRow(
                left = row.mapIndexed { i, key -> if (i == bridge) key.copy(width = space) else key },
                leftScale = leftScale,
                rightScale = rightScale,
                bridge = bridge,
            )
        }
        val leftKeys = left.withSpaceTo(fixed.leftUnits - pad, left.lastIndex, fills)
        val rightKeys = right.withSpaceTo(fixed.rightUnits - pad, 0, fills)
        val leftUnits = pad + leftKeys.weight()
        val rightUnits = pad + rightKeys.weight()
        val leftScale = gridWeight * fixed.left / if (fills) leftUnits else maxOf(fixed.leftUnits, leftUnits)
        val rightScale = gridWeight * fixed.right / if (fills) rightUnits else maxOf(fixed.rightUnits, rightUnits)
        return SplitRow(
            left = leftKeys,
            right = rightKeys,
            gapWeight = gridWeight - leftUnits * leftScale - rightUnits * rightScale,
            leftScale = leftScale,
            rightScale = rightScale,
        )
    }

    /** The halves at shares of the board, which the split gap leaves them. */
    private fun cutByShare(row: List<Key>, gridWeight: Float): SplitRow {
        val gapWeight = gapWeight(gridWeight)
        // Issue #399: a spacebar kept whole is drawn as one unsplit row whose
        // spacebar has swallowed the gap, so every other key of it still lands
        // exactly where the split row would have put it.
        val bridged = if (splitSpacebar) null else bridgeSpaceAcrossGap(row, gapWeight, cut)
        val bridge = if (bridged == null) -1 else bridged.indices.firstOrNull { bridged[it] !== row[it] } ?: -1
        val (left, right) = if (bridged != null) bridged to emptyList() else splitKeys(row, cut)
        // Each half at its own width (#1607): what it gives up goes to the gap, or
        // to the spacebar across it. A row of one key has no halves to size.
        val sized = halves.takeIf { bridge >= 0 || right.isNotEmpty() } ?: SplitHalfScales.Full
        val freed = sized.freed(
            left = if (bridge >= 0) row.subList(0, bridge) else left,
            right = if (bridge >= 0) row.subList(bridge + 1, row.size) else right,
            sidePad = sidePadFor(row, gridWeight).coerceAtLeast(0f),
        )
        return SplitRow(
            left = if (bridge >= 0 && freed > 0f) {
                left.mapIndexed { i, key -> if (i == bridge) key.copy(width = key.width + freed) else key }
            } else {
                left
            },
            right = right,
            gapWeight = if (bridged != null) 0f else gapWeight + freed,
            leftScale = sized.left,
            rightScale = sized.right,
            bridge = bridge,
        )
    }
}

/**
 * The halves of a docked board at set widths ([SplitHalfUnit.DP]).
 *
 * One key width serves every row of a half, so its columns line up: the
 * half's width over [leftUnits] or [rightUnits], the grid units its widest
 * row takes. A shorter row stops short of the gap, and a spacebar at the cut
 * reaches it. The halves need not have as many units each, which is where the
 * odd key of a nine- or eleven-letter row goes.
 */
@Immutable
internal data class FixedHalves(
    /** The left half's share of the board's width. */
    val left: Float,
    val right: Float,
    val leftUnits: Float,
    val rightUnits: Float,
) {
    /** The gap's share of the board's width. */
    val gap: Float get() = 1f - left - right

    companion object {
        /** The least of the board the gap keeps where both halves do not fit; they then narrow together. */
        private const val MinGap = 0.05f

        /**
         * [settings]' widths on a board [boardDp] wide, for a grid of [rows]
         * laid out [gridWeight] wide and cut by [SplitHalvesSettings.cut].
         */
        fun of(settings: SplitHalvesSettings, boardDp: Float, rows: List<List<Key>>, gridWeight: Float): FixedHalves? {
            if (boardDp <= 0f) return null
            var leftUnits = 0f
            var rightUnits = 0f
            for (row in rows) {
                if (row.overflows(gridWeight)) continue
                val (left, right) = splitKeys(row, settings.cut)
                if (right.isEmpty()) continue
                val pad = sidePadFor(row, gridWeight).coerceAtLeast(0f)
                leftUnits = maxOf(leftUnits, pad + left.leastWeight(left.lastIndex))
                rightUnits = maxOf(rightUnits, pad + right.leastWeight(0))
            }
            if (leftUnits <= 0f || rightUnits <= 0f) return null
            val left = settings.leftWidthDp.coerceIn(SplitHalfDpRange) / boardDp
            val right = settings.rightWidthDp.coerceIn(SplitHalfDpRange) / boardDp
            val fit = minOf(1f, (1f - MinGap) / (left + right))
            return FixedHalves(left * fit, right * fit, leftUnits, rightUnits)
        }
    }
}

/** The narrowest a spacebar at the cut is drawn, in grid units: a letter key. */
private const val MinSpaceUnits = 1f

private fun List<Key>.weight(): Float = sumOf { it.width.toDouble() }.toFloat()

/**
 * Whether this row has more keys than the grid has room for, as a bottom letter
 * row with æ and å between Shift and Backspace has. It is squeezed onto the
 * board in one piece too, so it has no pitch to share, and must not set one:
 * every other row would end short of the gap for it.
 */
private fun List<Key>.overflows(gridWeight: Float): Boolean = weight() > gridWeight + 0.01f

/** This half's width with the spacebar at [cutIndex], if it is one, at its narrowest: it takes what room there is. */
private fun List<Key>.leastWeight(cutIndex: Int): Float {
    val atCut = this[cutIndex]
    return if (atCut.action == KeyAction.Space) weight() - atCut.width + MinSpaceUnits else weight()
}

/** This half with the spacebar at [cutIndex], if it is one, made to bring it to [units]. Not on a row that [fills]. */
private fun List<Key>.withSpaceTo(units: Float, cutIndex: Int, fills: Boolean): List<Key> {
    val atCut = this[cutIndex]
    if (fills || atCut.action != KeyAction.Space) return this
    val width = (units - (weight() - atCut.width)).coerceAtLeast(MinSpaceUnits)
    return mapIndexed { i, key -> if (i == cutIndex) key.copy(width = width) else key }
}

/**
 * One row as [SplitPlan.cutRow] leaves it, or a whole row, which is all [left].
 * The fields are [KeyRowVisual]'s, before the keys are resolved.
 */
internal data class SplitRow(
    val left: List<Key>,
    val right: List<Key> = emptyList(),
    val gapWeight: Float = 0f,
    val leftScale: Float = 1f,
    val rightScale: Float = 1f,
    /** Where in [left] the spacebar that bridges the gap sits, or -1. */
    val bridge: Int = -1,
)

/**
 * What these settings, resolved for the screen, split a board into; null while
 * it is whole. The board is [boardDp] wide and draws [rows], [gridWeight] wide.
 */
internal fun KeyboardSettings.splitPlan(boardDp: Float, rows: List<List<Key>>, gridWeight: Float): SplitPlan? {
    if (!splitKeyboard) return null
    val halves = layoutBehavior.splitHalves
    return SplitPlan(
        gapPercent = splitGapPercent,
        splitSpacebar = layoutBehavior.splitSpacebar,
        cut = halves.cut,
        halves = splitHalfScales(halves),
        // A floating panel is a few hundred dp wide itself: two set widths
        // would only close its gap.
        fixed = if (halves.unit == SplitHalfUnit.DP && !floatingKeyboard) FixedHalves.of(halves, boardDp, rows, gridWeight) else null,
    )
}

/**
 * The [SplitPlan] of the board [layout] is drawn on, or null while it is whole.
 *
 * [measuredPx] is the width the key rows were last laid out at. Before there
 * is one the screen's width stands in, which is what it will be on a docked
 * board as wide as the screen, so that one is not resolved twice.
 */
@Composable
internal fun rememberSplitPlan(
    state: KeyboardUiState,
    layout: KeyboardLayout,
    gridWeight: Float,
    measuredPx: Float,
): SplitPlan? {
    val settings = state.settings
    if (!settings.splitKeyboard) return null
    val boardDp = if (measuredPx > 0f) {
        with(LocalDensity.current) { measuredPx.toDp().value }.roundToInt()
    } else {
        LocalConfiguration.current.screenWidthDp - (KeyRowsPadHorizontal * 2).value.roundToInt()
    }
    // A tablet's layers are all drawn on the letters' grid, so ?123 must not
    // resize the keys here either.
    val rows = if (state.layouts.gridWidth != null) state.layouts.letters.rows else layout.rows
    return remember(settings, rows, gridWeight, boardDp) { settings.splitPlan(boardDp.toFloat(), rows, gridWeight) }
}

/**
 * Cuts a row for split mode. A spacebar spanning the midpoint is divided
 * into a half per side (the left half loses its label so the language name
 * is not shown twice); otherwise the cut lands on the key boundary nearest
 * the midpoint, with ties going right so QWERTY splits asdfg | hjkl, or, with
 * [SplitCut.HANDS], where the hands part on a row long enough to have a place
 * for that ([handsCut]).
 */
internal fun splitKeys(keys: List<Key>, rule: SplitCut = SplitCut.MIDDLE): Pair<List<Key>, List<Key>> {
    // A custom layout can hand us an empty or one-key row: the cut search below
    // starts at index 1, and subList would throw on an empty one — a deleted row
    // would take the whole keyboard down in split mode.
    if (keys.size < 2) return keys to emptyList()
    val boundaries = FloatArray(keys.size + 1)
    for (i in keys.indices) boundaries[i + 1] = boundaries[i] + keys[i].width
    val mid = boundaries[keys.size] / 2f
    for (i in keys.indices) {
        if (keys[i].action == KeyAction.Space &&
            boundaries[i] < mid - 0.01f && boundaries[i + 1] > mid + 0.01f
        ) {
            val left = keys.subList(0, i) + keys[i].copy(label = "", width = mid - boundaries[i])
            val right = listOf(keys[i].copy(width = boundaries[i + 1] - mid)) +
                keys.subList(i + 1, keys.size)
            return left to right
        }
    }
    var cut = 1
    for (b in 2 until keys.size) {
        if (abs(boundaries[b] - mid) <= abs(boundaries[cut] - mid) + 0.001f) cut = b
    }
    if (rule == SplitCut.HANDS) handsCut(keys)?.let { cut = it }
    return keys.subList(0, cut) to keys.subList(cut, keys.size)
}

/** The letters of a row the left hand types on a full keyboard. */
private const val LeftHandLetters = 5

/** A row of fewer letters than this has no column that is clearly the left hand's last. */
private const val HandsRowLetters = 9

/**
 * The index the right hand's keys start at: past the row's fifth letter, not
 * counting a Tab or a backtick a tablet board has before it. Null for a row
 * without enough letters to say, which z to m is, and a row of symbols. The
 * digits count as letters: 5 and 6 part where t and y do.
 */
private fun handsCut(keys: List<Key>): Int? {
    val letters = keys.indices.filter { keys[it].typesLetter() }
    return if (letters.size < HandsRowLetters) null else letters[LeftHandLetters - 1] + 1
}

/** Whether this key types a letter or a digit; a vowel sign or a tone mark of a script that has them is one. */
private fun Key.typesLetter(): Boolean =
    action == KeyAction.Text && (output ?: label).codePoints().anyMatch { code ->
        Character.isLetterOrDigit(code) || when (Character.getType(code).toByte()) {
            Character.NON_SPACING_MARK, Character.COMBINING_SPACING_MARK -> true
            else -> false
        }
    }

/**
 * The row [splitKeys] would cut, joined back up across a spacebar that meets the
 * cut (issue #399): that spacebar is widened by [gapWeight] to fill the centre
 * gap, and nothing else moves. Null when no spacebar touches the cut, so the row
 * splits as usual — a row without one has nothing to bridge the gap with.
 *
 * "Meets the cut" covers a spacebar straddling the midpoint, which [splitKeys]
 * would divide, and one that merely ends or starts a half, which it would leave
 * whole at the gap's edge.
 */
internal fun bridgeSpaceAcrossGap(
    keys: List<Key>,
    gapWeight: Float,
    rule: SplitCut = SplitCut.MIDDLE,
): List<Key>? {
    val (left, right) = splitKeys(keys, rule)
    val index = spaceAtCut(left, right)
    if (index < 0) return null
    return keys.mapIndexed { i, key ->
        if (i == index) key.copy(width = key.width + gapWeight) else key
    }
}

/** Where in the row the spacebar that meets the cut between [left] and [right] is, or -1. */
private fun spaceAtCut(left: List<Key>, right: List<Key>): Int = when {
    left.isEmpty() || right.isEmpty() -> -1
    // Straddling or ending the left half: either way it is the key at the
    // left half's last index in the original row.
    left.last().action == KeyAction.Space -> left.lastIndex
    right.first().action == KeyAction.Space -> left.size
    else -> -1
}

/**
 * What each half of a split row is drawn at, as a share of its own width
 * (#1607), both 1 for the halves as the split gap leaves them.
 */
internal data class SplitHalfScales(val left: Float, val right: Float) {
    /**
     * The row weight the two halves give up: the keys of each with the
     * [sidePad] on its outer side, which shrinks along with them so the half's
     * columns stay lined up from row to row. A half with no keys of its own
     * gives up nothing: the pad beside it belongs to whatever key is there.
     */
    fun freed(left: List<Key>, right: List<Key>, sidePad: Float): Float {
        fun given(keys: List<Key>, scale: Float): Float =
            if (keys.isEmpty()) 0f else (keys.sumOf { it.width.toDouble() }.toFloat() + sidePad) * (1f - scale)
        return given(left, this.left) + given(right, this.right)
    }

    companion object {
        val Full = SplitHalfScales(1f, 1f)
    }
}

internal fun splitHalfScales(settings: SplitHalvesSettings): SplitHalfScales = SplitHalfScales(
    settings.leftWidthPercent.coerceIn(SplitHalfWidthRange) / 100f,
    settings.rightWidthPercent.coerceIn(SplitHalfWidthRange) / 100f,
)
