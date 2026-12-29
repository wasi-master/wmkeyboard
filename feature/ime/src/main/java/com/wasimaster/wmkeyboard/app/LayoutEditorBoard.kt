package com.wasimaster.wmkeyboard.app

import androidx.compose.runtime.Immutable
import com.wasimaster.wmkeyboard.core.icons.IconSlots
import com.wasimaster.wmkeyboard.core.input.composer.composerFor
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.layout.KeyboardLayout
import com.wasimaster.wmkeyboard.core.layout.LayoutLayer
import com.wasimaster.wmkeyboard.core.layout.LayoutSpec
import com.wasimaster.wmkeyboard.core.layout.BuiltInLayouts
import com.wasimaster.wmkeyboard.core.layout.compile
import com.wasimaster.wmkeyboard.core.layout.composerType
import com.wasimaster.wmkeyboard.core.layout.fillRowFor
import com.wasimaster.wmkeyboard.core.layout.language
import com.wasimaster.wmkeyboard.core.layout.leadsWithDigitRow
import com.wasimaster.wmkeyboard.core.layout.numberRowFor
import com.wasimaster.wmkeyboard.core.layout.script
import com.wasimaster.wmkeyboard.core.layout.shiftLabelReplacesIcon
import com.wasimaster.wmkeyboard.core.layout.withLettersSwappedFor
import com.wasimaster.wmkeyboard.core.layout.withQwertyHolds
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.ime.EnterAction
import com.wasimaster.wmkeyboard.ime.FieldKind
import com.wasimaster.wmkeyboard.ime.KeyFaces
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import com.wasimaster.wmkeyboard.ime.LayoutMode
import com.wasimaster.wmkeyboard.ime.LayoutSet
import com.wasimaster.wmkeyboard.ime.authoredHolds
import com.wasimaster.wmkeyboard.ime.keepsNumberRowAway
import com.wasimaster.wmkeyboard.ime.ownDigitsRule
import com.wasimaster.wmkeyboard.ime.ui.ArrowGlyphs
import com.wasimaster.wmkeyboard.ime.ui.IconDefaults
import com.wasimaster.wmkeyboard.ime.ui.KeyIcons
import com.wasimaster.wmkeyboard.ime.ui.arrowKeySlot
import com.wasimaster.wmkeyboard.ime.ui.arrowRowShown
import com.wasimaster.wmkeyboard.ime.ui.currentLayout
import com.wasimaster.wmkeyboard.ime.ui.enterHintSlot
import com.wasimaster.wmkeyboard.ime.ui.numberRowHolds
import com.wasimaster.wmkeyboard.ime.ui.numberRowInUse
import com.wasimaster.wmkeyboard.ime.ui.numberRowShown
import com.wasimaster.wmkeyboard.ime.ui.spacebarText
import com.wasimaster.wmkeyboard.ime.ui.symbolBodyRows

/**
 * The kind of text field the layout editor's preview draws the keyboard for
 * (issue #769). An email box and a browser's address bar change keys on the
 * letters layer (an @ on the comma, / leading its popup, web endings on the
 * full stop), and a layout author could only find that out by typing in one.
 */
enum class EditorPreviewField { TEXT, EMAIL, WEB_ADDRESS }

/**
 * What the layout editor's preview draws the keyboard for: the kind of field,
 * and what the field has the enter key do (issue #1430). Apart, since an app
 * sets the two apart: any kind of field can ask for any enter key. A null
 * [enter] is the one that usually comes with [field]. Only how the preview
 * looks at a layout, never part of one.
 */
@Immutable
data class EditorPreviewAs(
    val field: EditorPreviewField = EditorPreviewField.TEXT,
    val enter: EnterAction? = null,
) {
    /** What the enter key does in this field. */
    val enterAction: EnterAction
        // `this.`, because a bare `field` in a getter is its backing field.
        get() = enter ?: if (this.field == EditorPreviewField.WEB_ADDRESS) EnterAction.GO else EnterAction.DEFAULT
}

/** What the enter key draws on the keyboard. */
@Immutable
data class EditorEnterFace(
    /** The icon slot it draws. */
    val slot: String = IconSlots.KEY_ENTER,
    /** It draws a word of the app's own, in place of an icon. */
    val appWord: Boolean = false,
    /** The icon slot in its corner, or null for none. */
    val hint: String? = null,
) {
    companion object {
        /** The return arrow alone. */
        val Plain = EditorEnterFace()
    }
}

/**
 * One layer of a layout as the keyboard draws it, for the layout editor's
 * preview (issue #769).
 *
 * [rows] is the grid run through `currentLayout`, the very pass the keyboard
 * draws every grid through: the Bottom row settings, the field's adaptations,
 * the hold shortcuts the settings add to a/c/v/x/z/y, accents merged in,
 * digits taken off the letters while the number row is up. The symbols a
 * shipped layout's letters borrow from QWERTY, and the ones the symbols pages
 * hold for a number row that is off, are there too. So the corner hint
 * on a preview key and the popup the editor lists for it are the board's own,
 * not a guess at them. Keys keep their seats: every pass but one rewrites a key
 * where it stands, and the one that adds a key (the symbols pages' 1234 key)
 * makes a row longer, which the caller can see and fall back on.
 */
@Immutable
class EditorBoardView(
    val rows: List<List<Key>>,
    /** The number row is drawn above this layer. */
    val numberRowShown: Boolean,
    /**
     * The setting would draw a number row above this layer, but the letters
     * have digits of their own, so it stays away until one is written that is
     * something else.
     */
    val numberRowHeldBack: Boolean = false,
    /** The symbols layer's first row gives way to its fill row. */
    val fillRowShown: Boolean,
    /** The arrow keys row is drawn under this layer. */
    val arrowRowShown: Boolean,
    /** What the enter key draws in this field. */
    val enter: EditorEnterFace,
    /** What the spacebar says. */
    val spaceText: String,
    /** A number row of these keys with the holds the keyboard draws it with. */
    val numberRowHolds: (List<Key>) -> List<Key> = { it },
    /** The enter key's popup may have an entry that this field's enter key adds. */
    val enterAdds: Boolean = false,
)

/**
 * Whether [key]'s popup is only there to be looked at: an enter key's, with
 * what the previewed enter key adds to it. Moving an entry keeps every entry
 * on screen, so an edit would save the preview's own into the layout.
 */
fun EditorBoardView?.previewsPopupOf(key: Key): Boolean =
    this != null && enterAdds && key.action == KeyAction.Enter

/**
 * [grid], the editor's compiled copy of [layer] of [spec], as the keyboard
 * would draw it in the field of [preview] with [settings] in force. The
 * numeric pads come back as they are: a number field draws them as laid out.
 * [page] names the further page [spec] has in the letters' place, as the editor
 * edits one ([withLettersSwappedFor]); only the real letters borrow QWERTY's
 * holds, and it is they that say whether the number row is drawn.
 */
fun editorBoardView(
    settings: KeyboardSettings,
    spec: LayoutSpec,
    layer: LayoutLayer,
    grid: KeyboardLayout,
    preview: EditorPreviewAs,
    page: String? = null,
): EditorBoardView {
    val mode = when {
        spec.secondary -> LayoutMode.SECONDARY
        layer == LayoutLayer.LETTERS -> LayoutMode.LETTERS
        layer == LayoutLayer.SYMBOLS -> LayoutMode.SYMBOLS
        layer == LayoutLayer.SYMBOLS_SHIFTED -> LayoutMode.SYMBOLS_SHIFTED
        layer == LayoutLayer.FN -> LayoutMode.FN
        else -> null
    }
    val script = spec.script()
    val laidOutLetters = if (layer == LayoutLayer.LETTERS) grid else spec.compile(LayoutLayer.LETTERS)
    val authored = authoredHolds(spec, laidOutLetters)
    val borrows = page == null && !spec.secondary
    val letters = if (borrows) laidOutLetters.withQwertyHolds(keep = authored) else laidOutLetters
    val home = spec.withLettersSwappedFor(page)
    val homeLetters = if (page == null) laidOutLetters else home.compile(LayoutLayer.LETTERS)
    val layouts = LayoutSet(
        letters = letters,
        symbols = if (layer == LayoutLayer.SYMBOLS) {
            grid
        } else {
            spec.compile(LayoutLayer.SYMBOLS, settings.layoutBehavior.symbolsPage)
        },
        symbolsShifted = if (layer == LayoutLayer.SYMBOLS_SHIFTED) grid else spec.compile(LayoutLayer.SYMBOLS_SHIFTED),
        fn = grid.takeIf { layer == LayoutLayer.FN },
        secondaries = if (spec.secondary) mapOf(spec.id to grid) else emptyMap(),
        authoredHolds = authored,
        addressHolds = spec.addressHolds,
        numberRows = spec.numberRowFor(LayoutLayer.LETTERS)?.let { mapOf(LayoutMode.LETTERS to it) }.orEmpty(),
        ownDigits = home.keepsNumberRowAway(homeLetters, settings.ownDigitsRule(spec.language())),
    )
    val state = KeyboardUiState(
        settings = settings,
        language = spec.language(),
        script = script,
        composer = composerFor(script, spec.composerType(), spec.langId),
        layoutId = spec.id,
        layoutName = spec.name,
        layouts = layouts,
        layoutMode = mode ?: LayoutMode.LETTERS,
        secondaryLayoutId = spec.id.takeIf { spec.secondary },
        fieldKind = when (preview.field) {
            EditorPreviewField.TEXT -> FieldKind.TEXT
            EditorPreviewField.EMAIL -> FieldKind.EMAIL
            EditorPreviewField.WEB_ADDRESS -> FieldKind.URI
        },
        keyFaces = KeyFaces(enterAction = preview.enterAction),
    )
    // What the key does, which is what the keyboard draws, and not only what
    // the field asks for: the settings can have it type a new line anyway.
    val enter = EditorEnterFace(
        slot = IconDefaults.enterActionSlot(state.effectiveEnterAction) ?: IconSlots.KEY_ENTER,
        appWord = state.effectiveEnterAction == EnterAction.CUSTOM,
        hint = enterHintSlot(state),
    )
    val spaceText = spacebarText(state)
    if (mode == null) return EditorBoardView(
        grid.rows, numberRowShown = false, fillRowShown = false, arrowRowShown = false, enter = enter, spaceText = spaceText,
    )
    val numberRow = numberRowShown(state)
    val laidOut = currentLayout(state).rows
    // The editor draws the fill row over the digits itself, as a row to edit;
    // without it the digits hold its characters, and the second page its
    // number row's (#1560).
    val fillRow = numberRowInUse(state) && mode == LayoutMode.SYMBOLS && leadsWithDigitRow(laidOut)
    val drawn = if (fillRow) {
        laidOut
    } else {
        symbolBodyRows(
            rows = laidOut,
            mode = mode,
            symbolsGiveUpDigits = false,
            numberRowShown = numberRow,
            fillRow = spec.fillRowFor(LayoutLayer.SYMBOLS) ?: BuiltInLayouts.SYMBOLS_FILL_ROW,
            symbols2Row = spec.numberRowFor(LayoutLayer.SYMBOLS_SHIFTED)
                ?: BuiltInLayouts.defaultNumberRow(LayoutLayer.SYMBOLS_SHIFTED),
        )
    }
    return EditorBoardView(
        rows = drawn,
        numberRowShown = numberRow,
        numberRowHeldBack = layouts.ownDigits && !numberRow && numberRowWithoutOwnDigits(state),
        fillRowShown = fillRow,
        arrowRowShown = arrowRowShown(state),
        enter = enter,
        spaceText = spaceText,
        numberRowHolds = { keys -> numberRowHolds(state, keys) },
        enterAdds = state.enterAction != EnterAction.DEFAULT,
    )
}

/** Whether the number row would be drawn if the letters had no digits of their own. */
private fun numberRowWithoutOwnDigits(state: KeyboardUiState): Boolean =
    numberRowShown(state.copy(layouts = state.layouts.copy(ownDigits = false)))

/**
 * The icon slot [key] draws its face from on the keyboard, or null for a key
 * that draws its label, a named icon or an icon of its own. The same choices
 * `KeyContent` makes, so the editor can draw the face through the slot and an
 * icon pack redresses the preview with the board.
 */
fun editorKeySlot(key: Key, enterSlot: String): String? {
    if (KeyIcons.byName(key.icon) != null || KeyIcons.libraryIdOf(key.icon) != null) return null
    return when (val action = key.action) {
        KeyAction.Shift -> IconSlots.KEY_SHIFT.takeUnless { shiftLabelReplacesIcon(key.label) }
        KeyAction.CapsLock -> IconSlots.KEY_CAPS_LOCK.takeUnless { shiftLabelReplacesIcon(key.label) }
        KeyAction.Delete -> IconSlots.KEY_BACKSPACE
        KeyAction.ForwardDelete -> IconSlots.KEY_FORWARD_DELETE
        KeyAction.Enter -> enterSlot
        KeyAction.Newline -> IconSlots.KEY_ENTER
        KeyAction.LanguageSwitch -> IconSlots.KEY_GLOBE
        KeyAction.InputMethodPicker, is KeyAction.SwitchInputMethod -> IconSlots.KEY_INPUT_METHOD_PICKER
        KeyAction.Emoji -> IconSlots.KEY_EMOJI
        KeyAction.Toolbox -> IconSlots.CHROME_TOOLBOX.takeIf { key.label.isBlank() }
        is KeyAction.Tool -> (action.custom?.let { com.wasimaster.wmkeyboard.ime.ui.customToolSlot(it) } ?: IconSlots.forTool(action.tool))
            .takeIf { key.label.isBlank() }
        is KeyAction.SendKey -> arrowKeySlot(action.keyCode)
            ?.takeIf { key.label.isBlank() || key.label in ArrowGlyphs }
        else -> null
    }
}
