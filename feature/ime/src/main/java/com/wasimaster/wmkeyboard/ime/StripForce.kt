package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.settings.ToolbarPlacement
import com.wasimaster.wmkeyboard.ime.ui.clipboardStacked

/**
 * What the Show or hide suggestions tool asked for (#413): the suggestion bar
 * [shown] where it was hidden, or hidden where it was up.
 *
 * It is about the place it was pressed in and no other. [place] is null for
 * the app's field, and otherwise the tool whose own boxes the keys were typing
 * into, so a bar hidden over a search box does not stay hidden in the message
 * behind it. It ends at the next press, when the keyboard closes and when
 * another field takes it. An app that only restarts the same field does not
 * end it. Never stored: what the settings say is always what comes back.
 *
 * Nothing but the bar is touched. Words are still worked out with it hidden,
 * so autocorrect and learning do what they did, and what may be learned never
 * reads this.
 */
data class StripForce(val shown: Boolean, val place: PanelMode?)

/** What one press of the tool does, or why it can't do anything. */
enum class StripPress {
    /** Ends what an earlier press asked for. */
    BACK,
    SHOW,
    HIDE,

    /** The bar is how this language is typed, or all there is of the keyboard. */
    NEEDED,

    /** Something else has the bar's place, or a tool is open over the app's field. */
    ELSEWHERE,

    /** The Suggestions setting is off, so there is nothing to show. */
    OFF,

    /** A password, number or code box, or a terminal: never any words. */
    NO_WORDS,
}

/** Where the tool would act right now; see [StripForce.place]. */
val KeyboardUiState.stripPlace: PanelMode?
    get() = when (panelFieldTarget()) {
        null -> null
        // These two stand in for the bar over the app's field, whatever tool
        // is in the floating box.
        CaptureTarget.SNIPPET_ASK, CaptureTarget.CLIP_WRITE -> PanelMode.NONE
        else -> if (panel != PanelMode.NONE) panel else appletPanel ?: PanelMode.NONE
    }

/** What an earlier press asked for in this place, or null: the tool's light, and what a press ends. */
val KeyboardUiState.stripForceHere: StripForce?
    get() = stripOffers.force?.takeIf { it.place == stripPlace }

/**
 * Whether the app's field may have the bar put up in it: the fields "Suggestions
 * in every field" covers. Never a password box, one Fill password made into
 * one included, a terminal, or a box for numbers.
 */
val KeyboardUiState.fieldStripAllowed: Boolean
    get() = settings.suggestions && !secureField && !nullField &&
        (fieldKind == FieldKind.TEXT || fieldKind == FieldKind.URI || fieldKind == FieldKind.EMAIL)

/** The bar can't go: its candidates are how the language is typed, or it is all there is of the keyboard. */
private val KeyboardUiState.stripNeeded: Boolean
    get() = composer.isConversion || hardwareCandidateWindow

/**
 * Whether the bar over the app's field is put up (true) or taken down (false)
 * by the tool; null leaves it to the settings. A bar taken down comes back
 * while a tool is open, since the arrow on it can be the way out, and while
 * one of the keyboard's own boxes is being typed into.
 */
val KeyboardUiState.fieldStripForce: Boolean?
    get() {
        val force = stripOffers.force?.takeIf { it.place == null } ?: return null
        return when {
            force.shown -> if (fieldStripAllowed) true else null
            stripNeeded || panel != PanelMode.NONE || panelFieldTarget() != null -> null
            else -> false
        }
    }

/**
 * The field asked for no suggestions and nothing overrides that: neither
 * "Suggestions in every field" ([KeyboardUiState.fieldNoSuggestions] already
 * counts it) nor the tool. Only for what the bar shows. What types, learns or
 * sends text on its own reads the field's own flag.
 */
val KeyboardUiState.stripSilenced: Boolean
    get() = fieldNoSuggestions && fieldStripForce != true

/**
 * Whether the app's words want a row over a tool's box: the box has handed
 * its keys to the app's field (#665), and that field may have words. Any box,
 * the calculator's and a link's included (#413).
 */
val KeyboardUiState.appStripOverBox: Boolean
    get() = captureHandedToApp && (composer.isConversion || (fieldStripAllowed && !stripSilenced))

/**
 * Whether the strip of the keyboard's own focused box is put up (true) or
 * taken down (false) by the tool; null leaves it to the box and the settings.
 */
val KeyboardUiState.boxStripForce: Boolean?
    get() {
        val force = stripOffers.force ?: return null
        val target = panelFieldTarget() ?: return null
        if (force.place == null || force.place != stripPlace) return null
        return when {
            force.shown -> if (settings.suggestions && (target.takesWords || target.wordsOnRequest)) true else null
            stripNeeded -> null
            else -> false
        }
    }

/** Whether [target]'s strip offers words: always, or because the tool put it up over a box that normally has none. */
fun KeyboardUiState.offersWords(target: CaptureTarget): Boolean =
    target.takesWords || (target.wordsOnRequest && boxStripForce == true)

/**
 * What a press does now. [rowUp] is whether the bar over the app's field has
 * a row on screen, which only the layout knows, and [lockHidden] whether the
 * lock screen keeps it off.
 */
fun KeyboardUiState.stripPress(rowUp: Boolean, lockHidden: Boolean): StripPress {
    if (stripForceHere != null) return StripPress.BACK
    val target = panelFieldTarget()
    val canShow: Boolean
    val showing: Boolean
    if (target == null) {
        // The clipboard stacked over the keys (#414) has them typing into
        // the app, so the bar can go up under it (#413).
        if (lockHidden || (panel != PanelMode.NONE && !clipboardStacked(this))) return StripPress.ELSEWHERE
        canShow = fieldStripAllowed
        showing = rowUp && !(canShow && (stripSilenced || stripFoldedEmpty))
    } else {
        // A clip in a row of its own leaves the bar over the app's field to
        // its words, so it is shown and hidden as that bar is (#1635).
        val clipRow = target == CaptureTarget.CLIP_WRITE && clipWriteInOwnRow
        // Their own row stands where the bar would be, or the tool's keys are
        // down and the strip with them.
        if ((target.ownsStripRow && !clipRow) || captureKeysLowered) return StripPress.ELSEWHERE
        if (clipRow && lockHidden) return StripPress.ELSEWHERE
        canShow = settings.suggestions && (target.wordsOnRequest || clipRow)
        showing = ((settings.suggestions && target.takesWords) || appStripOverBox) && (rowUp || !clipRow)
    }
    return when {
        showing && stripNeeded -> StripPress.NEEDED
        showing -> StripPress.HIDE
        canShow -> StripPress.SHOW
        !settings.suggestions -> StripPress.OFF
        else -> StripPress.NO_WORDS
    }
}

/** "Hide the strip until there are words" has the bar folded away, with no word to bring it back. */
private val KeyboardUiState.stripFoldedEmpty: Boolean
    get() = settings.toolbarBehavior.stripOnlyWithWords &&
        settings.toolbarBehavior.placement == ToolbarPlacement.ALWAYS_ROW &&
        suggestions.isEmpty() && emojiSuggestions.isEmpty()
