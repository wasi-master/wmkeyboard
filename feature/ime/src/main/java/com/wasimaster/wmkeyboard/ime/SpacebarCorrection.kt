package com.wasimaster.wmkeyboard.ime

import androidx.compose.runtime.mutableStateOf
import com.wasimaster.wmkeyboard.core.input.composer.Composer
import com.wasimaster.wmkeyboard.core.settings.AutoTextSettings
import com.wasimaster.wmkeyboard.core.settings.AutocorrectSettings
import com.wasimaster.wmkeyboard.core.settings.SuggestionStripSettings
import com.wasimaster.wmkeyboard.core.settings.VietnameseSettings

/** How a space turns the keys of a word into text, for [spaceOutput]. */
internal enum class SpaceBoard {
    /** The keys are the word, and autocorrect or an apostrophe may change it. */
    PLAIN,

    /** Telex or VNI: the word the keys compose, which a fix may change. */
    VIETNAMESE,

    /** Avro and its kin: a reading of the keys, which a fix may change. */
    PHONETIC,

    /** Any other board. None is corrected by the decision worked out ahead. */
    OTHER,
}

/**
 * What is known about the word being typed, for [spaceOutput]: the answers the
 * commit is holding, and what could still make it do something else.
 */
internal data class SpaceDecision(
    val board: SpaceBoard,
    /** The word as the field holds it, which a change has to differ from. */
    val fieldWord: String,
    /** The fix the decision makes, or null when it makes none. */
    val correction: String?,
    /** The word with its missing apostrophe, which goes in ahead of a fix. */
    val apostrophe: String? = null,
    /** What Space takes the top suggestion puts in when there is no fix. */
    val stripHead: String? = null,
    /**
     * Whether the word is known to stand alone, outside any address, so the
     * commit asks the field nothing before it uses the decision.
     */
    val knownPlain: Boolean,
    /** Whether a [SpaceBoard.VIETNAMESE] word is a slip, the one kind the field is read for. */
    val slip: Boolean = false,
    /** Whether a fix of this word was turned down often enough somewhere in the field. */
    val mayBeDeclined: Boolean,
)

/**
 * The text a space is certain to put in for [word] in place of what the field
 * shows, or null when it will leave the word alone or may yet do something
 * else. The order is the commit's own: an apostrophe, a fix, the strip's best
 * word.
 */
internal fun spaceOutput(word: SpaceDecision): String? {
    val readsField = when (word.board) {
        SpaceBoard.PLAIN -> true
        SpaceBoard.VIETNAMESE -> word.slip
        SpaceBoard.PHONETIC -> false
        SpaceBoard.OTHER -> return null
    }
    if (readsField && !word.knownPlain) return null
    val plain = word.board == SpaceBoard.PLAIN
    // A table's repair rather than a judgement, so a declined spot has no say.
    val apostrophe = word.apostrophe.takeIf { plain }
    val output = apostrophe
        ?: (word.correction ?: word.stripHead.takeIf { plain }).takeUnless { word.mayBeDeclined }
    return output?.takeIf { it.isNotEmpty() && it != word.fieldWord }
}

/**
 * The parts of the keyboard's state that decide what a space does with the
 * word being typed, as they were when its change was put on the spacebar. The
 * change is drawn, and committed as drawn, only while [matches] says they are
 * all the same.
 *
 * The state itself is not kept: it holds the strip, the clipboard and every
 * panel with it.
 */
internal class SpaceContext(state: KeyboardUiState) {
    private val composingPreview: String = state.composingPreview
    private val languageId: String = state.language.id
    private val composer: Composer = state.composer
    private val ambiguousKeys: Boolean = state.layouts.ambiguousKeys
    private val fieldKind: FieldKind = state.fieldKind
    private val correction: AutocorrectSettings = state.settings.correction
    private val autoText: AutoTextSettings = state.settings.autoText
    private val strip: SuggestionStripSettings = state.settings.suggestionStrip
    private val vietnamese: VietnameseSettings = state.settings.vietnamese
    private val fancyStyle: String? = state.activeFancyStyleId
    private val savedFancyStyle: String = state.settings.layoutBehavior.fancyStyleId

    fun matches(state: KeyboardUiState): Boolean =
        mayCorrect(state) && spaceEndsWord(state) &&
            composingPreview == state.composingPreview && languageId == state.language.id &&
            composer === state.composer && ambiguousKeys == state.layouts.ambiguousKeys &&
            fieldKind == state.fieldKind && correction == state.settings.correction &&
            autoText == state.settings.autoText && strip == state.settings.suggestionStrip &&
            vietnamese == state.settings.vietnamese && fancyStyle == state.activeFancyStyleId &&
            savedFancyStyle == state.settings.layoutBehavior.fancyStyleId

    companion object {
        /** Whether the setting and autocorrect are on and the field lets a word be corrected. */
        fun mayCorrect(state: KeyboardUiState): Boolean =
            state.settings.correction.spacebarPreview && state.composingPreview.isNotEmpty() &&
                state.correctsWords && state.settings.correction.enabledFor(state.language.id)

        /**
         * Whether a space pressed now would end the word in the app's field.
         * It would not while a box of the keyboard's own has the keys, nor with
         * Ctrl, Alt or Meta down, which make it a shortcut. A letter that Morse
         * or braille still has open joins the word first, and changes it.
         */
        fun spaceEndsWord(state: KeyboardUiState): Boolean =
            state.modifiers.isEmpty && state.captureTarget() == null &&
                state.morsePending.isEmpty() && state.braillePending.isEmpty()
    }
}

/** A change on the spacebar: [text] as the field will hold it, while [context] lasts. */
internal class SpacebarCorrection(val text: String, val context: SpaceContext)

/**
 * The change the spacebar shows. The service writes it, on the main thread; it
 * is only ever null while the setting is off. A snapshot state rather than a
 * [KeyboardUiState] field, so a new one recomposes the spacebar, not the key
 * grid.
 */
internal object SpacebarCorrectionReadout {
    val shown = mutableStateOf<SpacebarCorrection?>(null)
}
