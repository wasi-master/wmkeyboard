package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.ime.ui.revealStart

/** One change to the text in front of the caret: take [delete] UTF-16 units away, then type [insert]. */
internal data class LiveTranslationEdit(val delete: Int, val insert: String)

/**
 * What turns [typed], the translation Translate has typed into the field, into
 * [wanted], the one on its panel now (#1624); null when they are the same.
 *
 * The words both start with are left alone, so a sentence that only grew does
 * not flash in the field each time it changes. Whole words, never part of one,
 * which also keeps the cut out of the middle of an emoji or a letter with its
 * marks. Text with no spaces is written again whole.
 */
internal fun liveTranslationEdit(typed: String, wanted: String): LiveTranslationEdit? {
    if (typed == wanted) return null
    val keep = revealStart(typed, wanted)
    return LiveTranslationEdit(delete = typed.length - keep, insert = wanted.substring(keep))
}
