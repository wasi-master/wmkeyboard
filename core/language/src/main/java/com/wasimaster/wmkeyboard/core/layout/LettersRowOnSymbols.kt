package com.wasimaster.wmkeyboard.core.layout

/**
 * This symbols page with the bottom row of [letters] in place of its own
 * (#1430), for someone who arranged that row once and wants it under every
 * page. Each key keeps its place and its share of the width.
 *
 * Two keys cannot come over as they are. The `?123` key would turn to the other
 * symbols page here, so this page's own way back to the letters takes its
 * place. And a key the page cannot do without, with no other like it left once
 * the old row is gone, stays: one that changes the page at the front of the new
 * row, Enter and backspace at its end.
 *
 * Unchanged where there is no bottom row to take over: a page whose last row
 * has no spacebar or belongs to a digit pad, a letters grid of one row or with
 * no spacebar in its last, a honeycomb under rows or the other way round, a
 * converted Keyman page, and a grid with a tall key reaching into its last row.
 */
fun KeyboardLayout.withBottomRowOf(letters: KeyboardLayout, gridWidth: Float? = null): KeyboardLayout {
    val last = rows.lastIndex
    val from = letters.rows.lastIndex
    if (last < 1 || from < 1 || digitPad || hex != letters.hex) return this
    if (keymanFrames.isNotEmpty() || letters.keymanFrames.isNotEmpty()) return this
    val own = rows[last]
    val theirs = letters.rows[from]
    if (own.none { it.action == KeyAction.Space } || theirs.none { it.action == KeyAction.Space }) return this
    if (rows.reachIntoLast() || letters.rows.reachIntoLast()) return this
    val width = gridWeightOf(rows)
    val scale = if (gridWidth != null) 1f else width / gridWeightOf(letters.rows).coerceAtLeast(1f)
    val above = rows.dropLast(1).flatten()
    val back = own.firstOrNull { it.action == KeyAction.Letters }
        ?: above.firstOrNull { it.action == KeyAction.Letters }
        ?: Key("ABC", action = KeyAction.Letters)
    val taken = theirs.map { key ->
        val drawn = if (key.action == KeyAction.Symbols) back.copy(width = key.width, rowSpan = 1) else key
        if (scale == 1f) drawn else drawn.copy(width = roundGridUnit(drawn.width * scale))
    }
    val kept = own.filter { key ->
        key.action in Needed && above.none { it.action == key.action } && taken.none { it.action == key.action }
    }
    val (front, end) = kept.partition { it.action == KeyAction.Letters || it.action == KeyAction.Symbols }
    val row = taken.narrowingSpaceBy(kept.sumOf { it.width.toDouble() }.toFloat())
    val newRows = rows.dropLast(1) + listOf(front + row + end)
    val height = letters.rowHeights?.getOrNull(from) ?: 1f
    val heights = List(rows.size) { if (it == last) height else rowHeights?.getOrNull(it) ?: 1f }
    return copy(
        rows = fillSpaceRows(newRows, gridWidth ?: width),
        rowHeights = heights.takeIf { list -> list.any { it != 1f } },
        // Laid out by hand there is laid out by hand here: the Bottom row
        // settings leave it alone on both, or arrange it on both.
        bottomRowAsLaidOut = letters.bottomRowAsLaidOut,
        rowPages = (rowPages - last) + listOfNotNull(letters.rowPages[from]?.let { last to it }),
    )
}

/** What a symbols page has to have somewhere on it. */
private val Needed: Set<KeyAction> = setOf(KeyAction.Letters, KeyAction.Symbols, KeyAction.Enter, KeyAction.Delete)

/** Whether a tall key above the last of these rows hangs down into it. */
private fun List<List<Key>>.reachIntoLast(): Boolean =
    dropLast(1).withIndex().any { (r, row) -> row.any { r + it.rowSpan > lastIndex } }

/** This row with its spacebar [by] narrower, and never under two keys wide. */
private fun List<Key>.narrowingSpaceBy(by: Float): List<Key> {
    if (by <= 0f) return this
    val at = indexOfFirst { it.action == KeyAction.Space }
    return mapIndexed { index, key ->
        if (index == at) key.copy(width = roundGridUnit((key.width - by).coerceAtLeast(minOf(key.width, 2f)))) else key
    }
}
