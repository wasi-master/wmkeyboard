package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.runtime.Immutable
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.layout.sidePadFor
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.SplitCut
import com.wasimaster.wmkeyboard.core.settings.SplitHalfWidthRange
import com.wasimaster.wmkeyboard.core.settings.SplitHalvesSettings
import kotlin.math.abs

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
) {
    /** The gap on a row or board [gridWeight] wide, as a layout weight. */
    fun gapWeight(gridWeight: Float): Float = gridWeight * gapPercent / 100f

    /**
     * What a key is drawn at, as a share of its width on the same board in one
     * piece, the two halves taken together: for whatever measures a touch in
     * key widths.
     */
    val keyScale: Float get() = (halves.left + halves.right) / 2f / (1f + gapPercent / 100f)

    /** [row] cut in two, on a board [gridWeight] wide. */
    fun cutRow(row: List<Key>, gridWeight: Float): SplitRow {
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

/** What these settings, resolved for the screen, split the board into; null while it is whole. */
internal fun KeyboardSettings.splitPlan(): SplitPlan? =
    if (!splitKeyboard) {
        null
    } else {
        SplitPlan(
            gapPercent = splitGapPercent,
            splitSpacebar = layoutBehavior.splitSpacebar,
            cut = layoutBehavior.splitHalves.cut,
            halves = splitHalfScales(layoutBehavior.splitHalves),
        )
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
    if (left.isEmpty() || right.isEmpty()) return null
    val index = when {
        // Straddling or ending the left half: either way it is the key at the
        // left half's last index in the original row.
        left.last().action == KeyAction.Space -> left.lastIndex
        right.first().action == KeyAction.Space -> left.size
        else -> return null
    }
    return keys.mapIndexed { i, key ->
        if (i == index) key.copy(width = key.width + gapWeight) else key
    }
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
