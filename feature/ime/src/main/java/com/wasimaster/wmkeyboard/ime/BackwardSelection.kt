package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.text.Graphemes

/**
 * Remembers that the selection standing in the field is one the keyboard set
 * with its moving end in front of the fixed one, as Shift and Word left does
 * (#665).
 *
 * Many apps drop that direction. Compose's value-based text fields sort the
 * two offsets they are given, and Chromium always makes the far end the one
 * that moves. The next Shift+Left sent as a key then moved the right-hand end,
 * and the selection shrank instead of growing. While this [stands], the
 * keyboard moves the left-hand end itself.
 *
 * A selection grown only by key presses is never noted. The app made that one
 * itself and knows its direction.
 */
internal class BackwardSelection {

    private var anchor = -1

    /** The app has shown that it took the selection, so it takes the next step too. */
    private var taken = false

    /**
     * The keyboard has set a selection from [anchor] to [focus]. [standing]
     * says the app had already reported the same span, so it will not report
     * it again.
     */
    fun set(anchor: Int, focus: Int, standing: Boolean = false) {
        if (focus >= anchor) {
            forget()
            return
        }
        taken = standing || (taken && anchor == this.anchor)
        this.anchor = anchor
    }

    /** What the app reports as its selection, in the order it gives it. */
    fun onReport(start: Int, end: Int) {
        when {
            anchor < 0 -> Unit
            // Given backwards, as a TextView does: this app keeps the direction.
            start > end -> forget()
            start < end && end == anchor -> taken = true
            // An echo from before the selection was made is a caret at the anchor.
            start == anchor && end == anchor -> Unit
            else -> forget()
        }
    }

    /** Whether the selection [start] to [end] is the noted one. */
    fun stands(start: Int, end: Int): Boolean = taken && start < end && end == anchor

    fun forget() {
        anchor = -1
        taken = false
    }
}

/**
 * How many UTF-16 chars one Left ([back]) or Right covers in [beside], the text
 * beside the moving end on the side it goes: one character as the user sees
 * it, or 0 at the end of the text. -1 when [beside] holds right-to-left text,
 * where Left is not always back, so the app's own arrow key has to decide.
 */
internal fun selectionStepChars(beside: CharSequence, back: Boolean): Int = when {
    beside.isEmpty() -> 0
    beside.runsRightToLeft() -> -1
    back -> Graphemes.lastLength(beside)
    else -> Graphemes.firstLength(beside)
}

/** Whether any of this is right-to-left text, where Left is not always back. */
internal fun CharSequence.runsRightToLeft(): Boolean = any { it.isRightToLeft() }

private fun Char.isRightToLeft(): Boolean = when (Character.getDirectionality(this)) {
    Character.DIRECTIONALITY_RIGHT_TO_LEFT, Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC,
    Character.DIRECTIONALITY_RIGHT_TO_LEFT_EMBEDDING, Character.DIRECTIONALITY_RIGHT_TO_LEFT_OVERRIDE,
    -> true
    else -> false
}

/** How much of the text beside the moving end a step reads: a whole emoji sequence fits. */
internal const val SELECTION_STEP_REACH = 64
