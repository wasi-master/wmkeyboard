package com.wasimaster.wmkeyboard.core.layout

/**
 * Side padding on the letter keys alone (#1943): how much blank space a row
 * keeps at each end, as shares of the board's width. [None] draws rows as they
 * always were.
 */
data class LetterRowPads(val left: Float, val right: Float) {
    companion object {
        val None = LetterRowPads(0f, 0f)
    }
}

/**
 * What [pads] come to for [row], as layout weights to put before its first key
 * and after its last, where everything else in the row weighs [contentWeight].
 *
 * Only an end where a character sits is moved in. A curved screen edge is hard
 * to hit with a letter's narrow key; Shift, Delete and Enter are wide, and
 * where one of them ends the row it keeps the edge and the letters are already
 * clear of it.
 */
fun letterPadWeights(row: List<Key>, contentWeight: Float, pads: LetterRowPads): Pair<Float, Float> {
    val left = if (row.firstOrNull()?.action == KeyAction.Text) pads.left.coerceIn(0f, MaxLetterPad) else 0f
    val right = if (row.lastOrNull()?.action == KeyAction.Text) pads.right.coerceIn(0f, MaxLetterPad) else 0f
    if (left == 0f && right == 0f) return 0f to 0f
    val whole = contentWeight / (1f - left - right)
    return whole * left to whole * right
}

/**
 * [letterPadWeights] for [rows] joined by a key that covers two of them, each
 * in the order it is drawn. They share one width, so they move in together, and
 * only where every one of them ends in a character on that side.
 */
fun bandPadWeights(rows: List<List<Key>>, contentWeight: Float, pads: LetterRowPads): Pair<Float, Float> {
    fun edge(end: (List<Key>) -> Key?): Key? {
        val ends = rows.mapNotNull(end)
        return ends.firstOrNull { it.action != KeyAction.Text } ?: ends.firstOrNull()
    }
    return letterPadWeights(listOfNotNull(edge { it.firstOrNull() }, edge { it.lastOrNull() }), contentWeight, pads)
}

/** The most of the width one end gives up, the side padding sliders' own top. */
private const val MaxLetterPad = 0.3f
