package com.wasimaster.wmkeyboard.core.settings

import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.layout.LayoutLayer
import com.wasimaster.wmkeyboard.core.layout.LayoutSpec
import com.wasimaster.wmkeyboard.core.layout.findLayout

/**
 * The grid [SwiftKeyHoldSymbols], [GboardHoldSymbols] and [SamsungHoldSymbols]
 * are written for, English QWERTY, by row.
 */
val QwertyLetterRows: List<List<String>> =
    listOf("qwertyuiop", "asdfghjkl", "zxcvbnm").map { row -> row.map(Char::toString) }

/** Fewer letters than this with a key each is a phone pad or a flick grid, not an alphabet to lay boxes out by. */
private const val AlphabetLetters = 20

/**
 * The letter rows the editor of [LayoutBehaviorSettings.holdSymbols] is laid
 * out in (#1800): the layout in use, or where that one is not Latin the first
 * Latin one the user has on, since the presets hold English's symbols. QWERTY
 * where nothing on the phone is an alphabet.
 *
 * Each row is everything its keys type, marks included, so a letter's place in
 * it is its place on the keyboard.
 */
fun holdSymbolLetterRows(custom: List<LayoutSpec>, activeId: String, enabledIds: List<String>): List<List<String>> {
    val grids = (listOf(activeId) + enabledIds).distinct()
        .mapNotNull { findLayout(custom, it)?.letterRows() }
        .filter { rows -> rows.sumOf { row -> row.count(::isOneLetter) } >= AlphabetLetters }
    return grids.firstOrNull { rows -> rows.sumOf { row -> row.count { it.singleOrNull() in 'a'..'z' } } >= AlphabetLetters }
        ?: grids.firstOrNull()
        ?: QwertyLetterRows
}

/** What each key of the rows holding letters types, lower case. */
private fun LayoutSpec.letterRows(): List<List<String>> =
    layer(LayoutLayer.LETTERS)?.rows.orEmpty()
        .map { row -> row.filter { it.action == KeyAction.Text }.map { (it.output ?: it.label).lowercase() } }
        .filter { row -> row.any(::isOneLetter) }

/** Whether [text] is one letter, which is what a hold symbol can be set for. */
fun isOneLetter(text: String): Boolean = text.singleOrNull()?.isLetter() == true

/**
 * [preset], a set keyed by the letters of English QWERTY, on the letters of
 * [rows] (#1800). A symbol belongs to a place, not a letter: 1 to 0 run along
 * the top row whatever it spells, so on QWERTZ the 6 goes to z and the symbol
 * under it to y.
 *
 * A letter with no counterpart in that place, such as AZERTY's m at the end of
 * the middle row, keeps the symbol its letter has on QWERTY, unless a key has
 * taken that one. The digits' own entries are kept as they are.
 */
fun holdSymbolsByPosition(preset: Map<String, String>, rows: List<List<String>>): Map<String, String> {
    val out = LinkedHashMap(preset.filterKeys { !isOneLetter(it) })
    val placed = HashSet<String>()
    for ((r, places) in QwertyLetterRows.withIndex()) {
        for ((c, letter) in rows.getOrNull(r).orEmpty().withIndex()) {
            val from = places.getOrNull(c) ?: break
            val symbol = preset[from]
            if (symbol == null || !isOneLetter(letter) || letter in out) continue
            out[letter] = symbol
            placed += from
        }
    }
    for (letter in rows.flatten()) {
        val symbol = preset[letter]
        if (symbol != null && letter !in out && letter !in placed && isOneLetter(letter)) out[letter] = symbol
    }
    return out
}
