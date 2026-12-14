package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.input.composer.Composer
import com.wasimaster.wmkeyboard.core.input.composer.VietnameseOrthography
import com.wasimaster.wmkeyboard.core.prediction.SuggestionEngine
import com.wasimaster.wmkeyboard.core.prediction.TouchPoint
import com.wasimaster.wmkeyboard.core.prediction.VietnameseKeys

/**
 * A Telex or VNI word about to be committed with autocorrect on, and all that
 * deciding about it reads.
 *
 * Taken on the main thread while it still describes this word. [decide] may
 * then run beside it: [WMKeyboardService] works it out as the key lands, so a
 * space has the answer waiting, as it does on a Latin board.
 */
internal class VietnameseCommit(
    /** The buffer: the keys as typed. */
    private val typed: String,
    /** The word they compose, which is what the field holds. */
    private val composed: String,
    private val composer: Composer,
    private val restoreMarks: Boolean,
    private val touch: List<TouchPoint?>?,
    private val timingMultiplier: Double,
    private val previousWord: String?,
    private val previousWord2: String?,
    private val ownCapital: Boolean,
) {

    /**
     * A word that is a slip ([VietnameseOrthography.isSlip]) is corrected with
     * autocorrect alone: it is spelled like nothing, so it is nobody's choice.
     *
     * Any other word is ranked only with Restore marks on
     * (`VietnameseSettings.restoreMarks`). Typing without marks is a choice
     * people make, and autocorrect being on for their other languages does not
     * say they want marks added. A word list knows more about a composed word
     * than the composer does: the spelling with the mark that was left out is
     * in the list, and the one the keys made is not, while a word the list has
     * is left as it was written.
     *
     * With it off, only a fix the user taught for the word is made: their own
     * pairs apply in every language (#1334). The same goes for a word whose
     * mark was taken back by pressing its key again ([markTakenBack]), whatever
     * the switch says: `themee` is theme, and must not be made thêm again.
     */
    fun decide(engine: SuggestionEngine): SuggestionEngine.CorrectionDecision {
        if (VietnameseOrthography.isSlip(composed)) {
            val slip = engine.decideVietnameseSlip(
                composed,
                VietnameseKeys(
                    typed,
                    compose = composer::composeBuffer,
                    isSyllable = VietnameseOrthography::isSyllable,
                    respelled = VietnameseOrthography.respelled(composed),
                    retoned = VietnameseOrthography.retoned(composed),
                ),
                touch = touch,
                timingMultiplier = timingMultiplier,
                previousWord = previousWord,
                previousWord2 = previousWord2,
                ownCapital = ownCapital,
            )
            if (!restoreMarks || slip.apply != null || slip.offer != null) return slip
        }
        return if (restoreMarks && !markTakenBack()) {
            engine.decideCorrection(composed, timingMultiplier = timingMultiplier, previousWord = previousWord)
        } else {
            engine.decideTaughtFix(composed, previousWord)
        }
    }

    /**
     * Whether the word is plain because the user took a mark off it: there are
     * more keys than letters, and no letter shows what the others did.
     */
    private fun markTakenBack(): Boolean =
        typed.length > composed.length && !VietnameseOrthography.hasVietnameseMark(composed)
}
