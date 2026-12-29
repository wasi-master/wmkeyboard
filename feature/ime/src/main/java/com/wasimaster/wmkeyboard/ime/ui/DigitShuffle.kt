package com.wasimaster.wmkeyboard.ime.ui

import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.settings.DigitShuffle
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import kotlin.random.Random

/** Whether either shuffle is on: the digits of the Numpad and the PIN keypads, or a password field's keys. */
internal fun KeyboardSettings.shufflesKeys(): Boolean =
    numpadDigitShuffle != DigitShuffle.OFF || layoutBehavior.passwordShuffle != DigitShuffle.OFF

/**
 * [rows] with the keys that type one digit trading places in an order drawn
 * from [seed] (#1927), for the Shuffle the digits setting: someone watching
 * a PIN typed on a pad that never moves reads it off the finger. 0 is the pad
 * as laid out.
 *
 * Only the digits move, each with its own popup and the letters a phone pad
 * prints under it; the keys around them (backspace, enter, the dialer's
 * marks) stay where the hand expects them. A slot keeps its own width and
 * height, so a wide 0 key does not reshape the row it lands in. The same seed
 * always draws the same order, so the pad holds still between frames and the
 * service decides when it changes.
 */
internal fun shuffleDigitKeys(rows: List<List<Key>>, seed: Int): List<List<Key>> =
    shuffleKeys(rows, seed) { it.typesOneDigit() }

/**
 * [rows] with the letters trading places among themselves and the digits among
 * themselves, for Shuffle keys in password fields (#1964). Shift, backspace,
 * the bottom row and the marks stay put, so only what a password is made of
 * has to be looked for. Each letter takes its popup and its capital with it.
 */
internal fun shufflePasswordKeys(rows: List<List<Key>>, seed: Int): List<List<Key>> =
    shuffleKeys(shuffleDigitKeys(rows, seed), seed) { it.typesLetter() }

private inline fun shuffleKeys(rows: List<List<Key>>, seed: Int, moves: (Key) -> Boolean): List<List<Key>> {
    if (seed == 0) return rows
    val slots = ArrayList<Pair<Int, Int>>()
    rows.forEachIndexed { r, row ->
        row.forEachIndexed { c, key -> if (moves(key)) slots += r to c }
    }
    if (slots.size < 2) return rows
    val order = slots.map { (r, c) -> rows[r][c] }.shuffled(Random(seed))
    val out = rows.map { it.toMutableList() }
    slots.forEachIndexed { i, (r, c) ->
        val slot = rows[r][c]
        out[r][c] = order[i].copy(width = slot.width, rowSpan = slot.rowSpan)
    }
    return out
}

private fun Key.typesLetter(): Boolean {
    if (action != KeyAction.Text) return false
    val text = output ?: label
    return text.isNotEmpty() && Character.isLetter(text.codePointAt(0))
}

private fun Key.typesOneDigit(): Boolean {
    if (action != KeyAction.Text) return false
    val text = output ?: label
    return text.length == 1 && text[0] in '0'..'9'
}
