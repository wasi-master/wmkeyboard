package com.wasimaster.wmkeyboard.core.clock

/**
 * Numbers typed into a row of boxes, an hour and a minute or a timer's hours,
 * minutes and seconds (#1571).
 *
 * Each box knows the numbers it can hold ([limits]), and a digit goes where
 * it makes sense: a box that is full, or that no further digit could fit,
 * hands over to the next one, so 7, 3, 0 is half past seven with no leading
 * zero and no tap in between. A second digit that would make an hour there is
 * none of (the 4 of 1, 4 on a 12-hour clock) starts the next box instead.
 *
 * [values] always holds a time that can be used as it stands, with or without
 * the digit still being waited for, so whoever draws this saves it as it is.
 */
data class DigitBoxes(
    val values: List<Int>,
    val limits: List<IntRange>,
    /** The box the next digit goes into. */
    val box: Int = 0,
    /** The digit already typed into [box] that another one may follow; empty when the next digit replaces the number. */
    val typed: String = "",
) {
    /** Whether [digit] does anything now. Only a second zero in an hour that starts at 1 does not. */
    fun accepts(digit: Int): Boolean {
        val both = joined(digit)
        return typed.isEmpty() || both in limits[box] || both > limits[box].last
    }

    /** [digit] typed into the box in hand. */
    fun type(digit: Int): DigitBoxes {
        if (!accepts(digit)) return this
        val both = joined(digit)
        val limit = limits[box]
        return when {
            // No such number here: the digit is the next box's, or a fresh start in the last one.
            typed.isNotEmpty() && both > limit.last -> next().type(digit)
            typed.isNotEmpty() -> put(both).next()
            // No second digit could follow: 7 is the whole hour.
            digit * 10 > limit.last -> put(digit).next()
            else -> (if (digit in limit) put(digit) else this).copy(typed = digit.toString())
        }
    }

    /** Takes the digit in hand back, then empties the box, then goes back a box. */
    fun backspace(): DigitBoxes {
        val empty = 0 in limits[box]
        return when {
            typed.isNotEmpty() || (empty && values[box] != 0) -> (if (empty) put(0) else this).copy(typed = "")
            box > 0 -> select(box - 1)
            else -> this
        }
    }

    /** Every box that can be empty emptied, from the first one on. */
    fun clear(): DigitBoxes =
        copy(values = values.mapIndexed { i, v -> if (0 in limits[i]) 0 else v }, box = 0, typed = "")

    /** Puts the next digit into box [index]. */
    fun select(index: Int): DigitBoxes = copy(box = index.coerceIn(values.indices), typed = "")

    /** These boxes with [set] in them, for a time changed from outside; the digit in hand stays if nothing moved. */
    fun holding(set: List<Int>): DigitBoxes = if (set == values) this else copy(values = set, typed = "")

    /** What box [index] shows: the digit in hand as typed, anything else in two digits where [pad] asks. */
    fun text(index: Int, pad: Boolean = true): String = when {
        index == box && typed.isNotEmpty() -> typed
        pad -> values[index].toString().padStart(2, '0')
        else -> values[index].toString()
    }

    private fun joined(digit: Int): Int = (typed + digit).toInt()

    private fun put(value: Int): DigitBoxes = copy(values = values.mapIndexed { i, v -> if (i == box) value else v })

    private fun next(): DigitBoxes = select((box + 1).coerceAtMost(values.lastIndex))

    companion object {
        /** A time of day. On a 12-hour clock the hour is 1 to 12 and AM or PM is kept elsewhere. */
        fun time(hour: Int, minute: Int, hour24: Boolean, box: Int = 0): DigitBoxes = DigitBoxes(
            values = listOf(if (hour24) hour else hourOn12(hour), minute),
            limits = listOf(if (hour24) 0..23 else 1..12, 0..59),
            box = box,
        )

        /** A length of time, up to 99 hours. */
        fun duration(hours: Int, minutes: Int, seconds: Int, box: Int = 0): DigitBoxes = DigitBoxes(
            values = listOf(hours, minutes, seconds),
            limits = listOf(0..99, 0..59, 0..59),
            box = box,
        )

        /** 0 to 23 as a 12-hour clock shows it. */
        fun hourOn12(hour: Int): Int = if (hour % 12 == 0) 12 else hour % 12

        /** The hour 0 to 23 a 12-hour clock's [hour] is, before noon or after. */
        fun hourOf12(hour: Int, pm: Boolean): Int = hour % 12 + if (pm) 12 else 0
    }
}
