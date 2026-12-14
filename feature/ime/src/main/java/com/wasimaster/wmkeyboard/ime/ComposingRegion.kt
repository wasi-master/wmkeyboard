package com.wasimaster.wmkeyboard.ime

/**
 * Whether a selection update reports a composing region without a collapsed
 * caret at its end, which is where every edit of the keyboard's leaves the
 * caret. With nothing in the keyboard's buffer, that is a region it has
 * already finished and the app has brought back (#1418).
 *
 * Compose's value-based text fields do this. They work out an arrow key from
 * the value they last drew. The keyboard finishes the word and sends the arrow
 * straight after it, before the field has drawn again, so the caret moves and
 * the old region comes back with it. The next letter then replaced that word.
 *
 * A caret at the region's end is left alone. A late echo of a word just typed
 * looks like that, and so does a word about to be resumed there. This also
 * keeps an ordinary keystroke's echo from costing another call to the app.
 */
internal fun composingRegionOffCaret(
    selStart: Int,
    selEnd: Int,
    candidatesStart: Int,
    candidatesEnd: Int,
): Boolean = candidatesStart >= 0 && candidatesEnd > candidatesStart &&
    (selStart != selEnd || selEnd != candidatesEnd)

/**
 * Whether [before], the text in front of the caret, is the word [text] with
 * its own first [gap] letters left standing in front of it: "in" and "invis"
 * as "ininvis". See [WMKeyboardService.undoDoubledWord].
 */
internal fun holdsWordTwice(before: String, text: String, gap: Int): Boolean =
    gap in 1..text.length && before.length == gap + text.length &&
        before.endsWith(text) && before.startsWith(text.substring(0, gap))
