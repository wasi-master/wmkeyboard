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
import com.wasimaster.wmkeyboard.core.layout.withQwertyHolds
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.ime.EnterAction
import com.wasimaster.wmkeyboard.ime.FieldKind
import com.wasimaster.wmkeyboard.ime.KeyFaces
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import com.wasimaster.wmkeyboard.ime.LayoutMode
import com.wasimaster.wmkeyboard.ime.LayoutSet
import com.wasimaster.wmkeyboard.ime.authoredHolds
import com.wasimaster.wmkeyboard.ime.ui.ArrowGlyphs
import com.wasimaster.wmkeyboard.ime.ui.IconDefaults
import com.wasimaster.wmkeyboard.ime.ui.KeyIcons
import com.wasimaster.wmkeyboard.ime.ui.arrowKeySlot
import com.wasimaster.wmkeyboard.ime.ui.arrowRowShown
import com.wasimaster.wmkeyboard.ime.ui.currentLayout
import com.wasimaster.wmkeyboard.ime.ui.numberRowHolds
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
    /** The symbols layer's first row gives way to its fill row. */
    val fillRowShown: Boolean,
    /** The arrow keys row is drawn under this layer. */
    val arrowRowShown: Boolean,
    /** The icon slot the enter key draws in this field. */
    val enterSlot: String,
    /** What the spacebar says. */
    val spaceText: String,
    /** A number row of these keys with the holds the keyboard draws it with. */
    val numberRowHolds: (List<Key>) -> List<Key> = { it },
)

/**
 * [grid], the editor's compiled copy of [layer] of [spec], as the keyboard
 * would draw it in a [field] with [settings] in force. The numeric pads come
 * back as they are: a number field draws them as laid out. [page] says [spec]
 * has a further page in the letters' place, as the editor edits one; only the
 * real letters borrow QWERTY's holds.
 */
fun editorBoardView(
    settings: KeyboardSettings,
    spec: LayoutSpec,
    layer: LayoutLayer,
    grid: KeyboardLayout,
    field: EditorPreviewField,
    page: Boolean = false,
): EditorBoardView {
    val mode = when {
        spec.secondary -> LayoutMode.SECONDARY
        layer == LayoutLayer.LETTERS -> LayoutMode.LETTERS
        layer == LayoutLayer.SYMBOLS -> LayoutMode.SYMBOLS
        layer == LayoutLayer.SYMBOLS_SHIFTED -> LayoutMode.SYMBOLS_SHIFTED
        layer == LayoutLayer.FN -> LayoutMode.FN
        else -> null
    }
    val enter = if (field == EditorPreviewField.WEB_ADDRESS) EnterAction.GO else EnterAction.DEFAULT
    val enterSlot = IconDefaults.enterActionSlot(enter) ?: IconSlots.KEY_ENTER
    val script = spec.script()
    val laidOutLetters = if (layer == LayoutLayer.LETTERS) grid else spec.compile(LayoutLayer.LETTERS)
    val authored = authoredHolds(spec, laidOutLetters)
    val letters = if (page || spec.secondary) laidOutLetters else laidOutLetters.withQwertyHolds(keep = authored)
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
        fieldKind = when (field) {
            EditorPreviewField.TEXT -> FieldKind.TEXT
            EditorPreviewField.EMAIL -> FieldKind.EMAIL
            EditorPreviewField.WEB_ADDRESS -> FieldKind.URI
        },
        keyFaces = KeyFaces(enterAction = enter),
    )
    val spaceText = spacebarText(state)
    if (mode == null) return EditorBoardView(grid.rows, false, false, false, enterSlot, spaceText)
    val numberRow = numberRowShown(state)
    val laidOut = currentLayout(state).rows
    // The editor draws the fill row over the digits itself, as a row to edit;
    // without it the digits hold its characters, and the second page its
    // number row's (#1560).
    val fillRow = settings.numberRow && mode == LayoutMode.SYMBOLS && leadsWithDigitRow(laidOut)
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
        fillRowShown = fillRow,
        arrowRowShown = arrowRowShown(state),
        enterSlot = enterSlot,
        spaceText = spaceText,
        numberRowHolds = { keys -> numberRowHolds(state, keys) },
    )
}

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
