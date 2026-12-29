package com.wasimaster.wmkeyboard.ime

/** The way one step of a caret drag goes: on the screen for the arrows, through the text for the word moves. */
internal enum class DragWay { LEFT, RIGHT, UP, DOWN, WORD_BACK, WORD_ON }

/** [dragStepsOpen]'s answer when the text it was given may be from before the last keys: read it again. */
internal const val DRAG_LOOK_AGAIN = -1

/**
 * How many of [steps] arrow keys a drag of the trackpad or the spacebar may
 * send, with [before] and [after] the text either side of the caret (#2028).
 *
 * An arrow with no text that way does nothing to the caret, and the app then
 * takes it as a move to the next box or button: the field loses the focus,
 * and the trackpad, or the whole keyboard, closes under the finger. So a step
 * past either end of the text is spent on nothing.
 *
 * With [holdLine], a sideways step may not leave the line either. The drag has
 * just been going up or down, and on a blank line Left and Right are the lines
 * above and below, so a thumb that drifted a little sideways threw the caret
 * back and forth between them.
 *
 * Unless [sure], the text may still be as it was before the last [pending]
 * keys, which an app gets round to after it answers. Then only an answer they
 * could not change is given, else [DRAG_LOOK_AGAIN].
 */
internal fun dragStepsOpen(
    before: CharSequence,
    after: CharSequence,
    way: DragWay,
    steps: Int,
    holdLine: Boolean,
    pending: Int,
    sure: Boolean,
): Int {
    if (way == DragWay.LEFT || way == DragWay.RIGHT) {
        if (sure) return caretWalk(before, after, if (way == DragWay.LEFT) -steps else steps, holdLine).steps
        // An up or down step still on its way changes the line, and with it what is beside the caret.
        if (holdLine) return DRAG_LOOK_AGAIN
        val far = steps + pending + 1
        return if (caretWalk(before, after, if (way == DragWay.LEFT) -far else far).steps == far) steps else DRAG_LOOK_AGAIN
    }
    val back = way == DragWay.UP || way == DragWay.WORD_BACK
    val rest = if (back) before else after
    if (sure) return if (rest.isEmpty()) 0 else steps
    return if (rest.length >= DRAG_LINE_REACH || rest.count(::isLineBreak) > steps + pending) steps else DRAG_LOOK_AGAIN
}

/** How much text either side of the caret an up, down or word step reads: several lines on any screen. */
internal const val DRAG_LINE_REACH = 512
