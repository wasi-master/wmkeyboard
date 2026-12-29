package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.keyman.KeymanLayers
import com.wasimaster.wmkeyboard.core.layout.AssetLayouts
import com.wasimaster.wmkeyboard.core.layout.BuiltInLayouts
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.layout.KeyboardLayout
import com.wasimaster.wmkeyboard.core.layout.SymbolsPage
import com.wasimaster.wmkeyboard.core.layout.areDigits
import com.wasimaster.wmkeyboard.core.layout.carriesDigits
import com.wasimaster.wmkeyboard.core.layout.forScreen
import com.wasimaster.wmkeyboard.core.layout.LayoutLayer
import com.wasimaster.wmkeyboard.core.layout.LayoutSpec
import com.wasimaster.wmkeyboard.core.layout.PanelKind
import com.wasimaster.wmkeyboard.core.layout.PanelLayoutSpec
import com.wasimaster.wmkeyboard.core.layout.compile
import com.wasimaster.wmkeyboard.core.layout.compiledSequenceRules
import com.wasimaster.wmkeyboard.core.layout.compileNamed
import com.wasimaster.wmkeyboard.core.layout.expandForTablet
import com.wasimaster.wmkeyboard.core.layout.fillRowFor
import com.wasimaster.wmkeyboard.core.layout.arrowRowFor
import com.wasimaster.wmkeyboard.core.layout.gridForTelevision
import com.wasimaster.wmkeyboard.core.layout.isShippedLayoutId
import com.wasimaster.wmkeyboard.core.layout.numberRowFor
import com.wasimaster.wmkeyboard.core.layout.pageLayerKeys
import com.wasimaster.wmkeyboard.core.layout.panelLayers
import com.wasimaster.wmkeyboard.core.layout.repair
import com.wasimaster.wmkeyboard.core.layout.secondaryLayouts
import com.wasimaster.wmkeyboard.core.layout.tabletGridWidth
import com.wasimaster.wmkeyboard.core.layout.televisionGridColumns
import com.wasimaster.wmkeyboard.core.layout.withBottomRowOf
import com.wasimaster.wmkeyboard.core.layout.withQwertyHolds
import com.wasimaster.wmkeyboard.core.script.LanguageDef
import com.wasimaster.wmkeyboard.core.script.resolveNumeralDigits
import com.wasimaster.wmkeyboard.core.settings.DeviceForm
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings

/**
 * The grids the keyboard draws for [spec], repaired and compiled for a field of
 * [fieldKind] on a screen of [form].
 *
 * One function for every host of [com.wasimaster.wmkeyboard.ime.ui.KeyboardScreen]:
 * the service, which caches the result per field, and the settings app's layout
 * previews, which have to draw exactly what the service would. A second copy of
 * this in the settings app would be a preview that drifts from the keyboard the
 * first time either side learns a new layer.
 *
 * [secondaries] rides along by reference (see [compileSecondaryGrids]), and
 * [television] swaps the tablet widening for the remote-friendly grid.
 */
fun compileLayoutSet(
    spec: LayoutSpec,
    fieldKind: FieldKind,
    form: DeviceForm,
    numberRowShown: Boolean,
    secondaries: Map<String, KeyboardLayout>,
    television: Boolean,
    landscape: Boolean = false,
    /** The page `?123` opens when [spec] has no symbols page of its own. */
    symbolsPage: SymbolsPage = SymbolsPage.STANDARD,
    /** The symbols pages show the letters' bottom row and number row; see [withLettersRowsOnSymbols]. */
    lettersRowsOnSymbols: Boolean = false,
    /** When a digit row on the letters page stands in for the number row; see [ownDigitsRule]. */
    ownDigits: OwnDigitsRule = OwnDigitsRule(),
): LayoutSet {
    val safe = spec.repair().spec
    val compiled = safe.compile(LayoutLayer.LETTERS).forScreen(landscape)
    val authored = authoredHolds(spec, compiled)
    val letters = compiled.withQwertyHolds(keep = authored)
    // Only the letters layer widens. The symbols and Fn layers have no shift
    // key and so decline on their own, and the numeric keypads must never be
    // stretched to twelve columns — a four-column PIN pad at that width is
    // not a keypad any more.
    // A television takes the grid transform instead of the tablet one, even
    // though its screen reports as a large tablet's: the two want opposite
    // things. A tablet widens the board so two hands can reach more keys at
    // once; a remote wants the *fewest* presses between keys, which is an
    // even rectangle. `tabletExpand` gates both — a layout whose geometry is
    // authored (T9, the kana pads) says no to being rebuilt at all.
    val reflow = television && safe.tabletExpand && televisionGridColumns(letters) != null
    val expand = !reflow && form.isTablet && safe.tabletExpand
    val gridWidth = if (expand) tabletGridWidth(letters, form) else null
    val board = if (reflow) letters.gridForTelevision() else letters
    // Before the tablet widening, which moves backspace up to the number row
    // when there is one: a board that goes without it keeps its backspace.
    val digitsHere = safe.keepsNumberRowAway(board, ownDigits)
    // The vowel-sign page an Indic layout shows after a consonant, when the
    // page it names is one of the pages compiled below.
    val consonantLayer = safe.layer(LayoutLayer.LETTERS)?.afterConsonant
        ?.takeIf { it.isAnExtraGrid() && it in safe.layers }
    val set = LayoutSet(
        letters = if (gridWidth != null) {
            board.expandForTablet(form, numberRowShown && !digitsHere)
        } else {
            board
        },
        symbols = safe.compile(LayoutLayer.SYMBOLS, symbolsPage).forScreen(landscape),
        symbolsShifted = safe.compile(LayoutLayer.SYMBOLS_SHIFTED).forScreen(landscape),
        // Only when the layout actually defines one: compile() falls back
        // to the shipped grid for a missing layer, which would give every
        // layout an Fn layer that is really a second copy of the letters.
        fn = safe.layer(LayoutLayer.FN)?.let { safe.compile(LayoutLayer.FN) },
        numeric = fieldKind.numericLayer?.let(safe::compile),
        numericAuthored = fieldKind.numericLayer?.let(safe::authorsLayer) == true,
        // Same "only when authored" rule as Fn: the Numpad panel draws its
        // own hardcoded pad otherwise, with the calculator-order setting.
        number = if (safe.authorsLayer(LayoutLayer.NUMBER)) safe.compile(LayoutLayer.NUMBER) else null,
        // The layout's own panel grids, already through the panel repair
        // as part of `safe`. Not through the panel-layout cache: they are
        // this layout's, so they live and die with its set.
        panels = safe.panelLayers.mapValues { (kind, grid) ->
            PanelLayoutSpec(kind, grid, appearance = safe.appearance)
        },
        numberRows = buildMap {
            safe.numberRowFor(LayoutLayer.LETTERS)?.let { put(LayoutMode.LETTERS, it) }
            safe.numberRowFor(LayoutLayer.SYMBOLS)?.let { put(LayoutMode.SYMBOLS, it) }
            safe.numberRowFor(LayoutLayer.SYMBOLS_SHIFTED)
                ?.let { put(LayoutMode.SYMBOLS_SHIFTED, it) }
            safe.numberRowFor(LayoutLayer.FN)?.let { put(LayoutMode.FN, it) }
        },
        symbolsFillRow = safe.fillRowFor(LayoutLayer.SYMBOLS),
        arrowRows = buildMap {
            safe.arrowRowFor(LayoutLayer.LETTERS)?.let { put(LayoutMode.LETTERS, it) }
            safe.arrowRowFor(LayoutLayer.SYMBOLS)?.let { put(LayoutMode.SYMBOLS, it) }
            safe.arrowRowFor(LayoutLayer.SYMBOLS_SHIFTED)?.let { put(LayoutMode.SYMBOLS_SHIFTED, it) }
            safe.arrowRowFor(LayoutLayer.FN)?.let { put(LayoutMode.FN, it) }
        },
        gridWidth = gridWidth,
        secondaries = secondaries,
        themeId = safe.themeId,
        keymanShift = safe.compileNamed(KeymanLayers.SHIFT),
        keymanCaps = safe.compileNamed(KeymanLayers.CAPS),
        // Every grid this layout defines that is not one of the fixed layers:
        // a converted Keyman layout's further pages, and the pages a paginated
        // layout reaches with a `KeyAction.LayerSwitch` key (issue #498). Both
        // are drawn by `LayoutMode.NAMED`, so both are compiled here. Keyman's
        // shift and caps pages are left out because they are our shift state
        // rather than places, and have their own slots above.
        named = safe.layers.keys
            .filter { it.isAnExtraGrid() }
            .mapNotNull { name -> safe.compileNamed(name)?.let { name to it } }
            .toMap(),
        keymanLayerKeys = safe.layers.keys.takeIf { keys ->
            safe.keyman != null || keys.any { it.startsWith(KeymanLayers.PREFIX) }
        },
        consonantLayer = consonantLayer,
        consonantPages = if (consonantLayer == null) emptyList() else safe.pageLayerKeys(),
        handwriting = safe.handwriting,
        strip = safe.strip,
        authoredHolds = authored,
        sequenceRules = safe.compiledSequenceRules(),
        addressHolds = safe.addressHolds,
        ownDigits = digitsHere,
    )
    return if (lettersRowsOnSymbols) set.withLettersRowsOnSymbols() else set
}

/**
 * What the settings have to say about a layout with a digit row of its own.
 *
 * A value on its own, so that every cache of compiled sets can key on it: a set
 * decided under one numeral system is another set under the next.
 */
data class OwnDigitsRule(
    /** The digits the number row draws, as [resolveNumeralDigits] gives them; null for 0 to 9. */
    val glyphs: String? = null,
    /** The keyboard-wide number row, where the user made one, has nothing but those digits in it. */
    val customRowIsDigits: Boolean = true,
)

/** The [OwnDigitsRule] of these settings for a layout in [language]. */
fun KeyboardSettings.ownDigitsRule(language: LanguageDef): OwnDigitsRule {
    val glyphs = resolveNumeralDigits(layoutBehavior.numeralSystemFor(language.id), language)
    return OwnDigitsRule(glyphs, layoutBehavior.customNumberRow?.areDigits(glyphs) ?: true)
}

/**
 * Whether the number row stays away from this layout, on every layer, because
 * its [letters] open with the same ten digits: Jyutping's tones, the converted
 * desktop keyboards. Only the same ones: a page led by Khmer numerals still
 * wants 0 to 9 over it where the language is set to those.
 *
 * Not with a row somebody wrote for the slot, in the layout or for the whole
 * keyboard, on any layer that draws one, unless that is the digits as well.
 */
internal fun LayoutSpec.keepsNumberRowAway(letters: KeyboardLayout, rule: OwnDigitsRule): Boolean {
    if (!letters.carriesDigits(rule.glyphs)) return false
    return NUMBER_ROW_LAYERS.all { layer ->
        // Only a layout that wrote an Fn layer has one to draw a row over.
        (layer == LayoutLayer.FN && this.layer(layer) == null) ||
            (numberRowFor(layer)?.areDigits(rule.glyphs) ?: rule.customRowIsDigits)
    } && (numberRowFor(LayoutLayer.SYMBOLS_SHIFTED)?.areDigits(rule.glyphs) ?: true)
}

/**
 * The layers whose number row is the digits. The second symbols page has arrows
 * and signs in that slot, and never the keyboard-wide row, so only a row the
 * layout wrote for it counts.
 */
private val NUMBER_ROW_LAYERS = listOf(LayoutLayer.LETTERS, LayoutLayer.SYMBOLS, LayoutLayer.FN)

/**
 * QWERTY as [compileLayoutSet] sees it: it carries the symbols pages and the
 * keypads every layout without its own falls back to.
 */
private val sharedGrids: LayoutSpec by lazy { BuiltInLayouts.QWERTY.repair().spec }

/**
 * Whether this repaired layout wrote [layer] itself. QWERTY defines all of the
 * shared layers, and so does every edit or copy of it, so a grid that is still
 * the shipped one key for key is inherited, not authored: read as authored it
 * kept the Numpad tool's calculator order off the default layout.
 */
internal fun LayoutSpec.authorsLayer(layer: LayoutLayer): Boolean =
    this.layer(layer).let { it != null && it != sharedGrids.layer(layer) }

/**
 * This set with the letters' bottom row under both symbols pages, and the
 * number row this layout wrote for its letters over the first of them (#1430):
 * the "Bottom row and number row from Letters" setting.
 *
 * The second page's slot never had the digits: it shows the arrows and
 * comparison signs there are no keys for anywhere else, and keeps them. A
 * layout with no number row of its own changes nothing in that slot.
 */
fun LayoutSet.withLettersRowsOnSymbols(): LayoutSet {
    val digits = numberRows[LayoutMode.LETTERS]
    return copy(
        symbols = symbols.withBottomRowOf(letters, gridWidth),
        symbolsShifted = symbolsShifted.withBottomRowOf(letters, gridWidth),
        numberRows = if (digits == null) numberRows else numberRows + (LayoutMode.SYMBOLS to digits),
    )
}

/**
 * The letter keys whose long-press list the user wrote, which the keyboard
 * then draws in the order written (issue #622). Every key of a layout of the
 * user's own; on an edit of a shipped layout, only the keys whose popup no
 * longer matches the shipped key typing the same text. Empty for a shipped
 * layout as it ships.
 *
 * A key that keeps its popup to itself ([Key.holdAsLaidOut]) counts whatever
 * it holds.
 *
 * A key with no popup counts too: a popup left empty, or emptied, is one the
 * user wrote, and [withQwertyHolds] must not lend it QWERTY's symbol (an @
 * nobody put on their own layout's a, reported in the Telegram group).
 *
 * Compared against the shipped grid rather than recorded by the editor, so an
 * edit made before this existed, an imported file and a hand-written JSON
 * layout all count the same way.
 */
fun authoredHolds(spec: LayoutSpec, letters: KeyboardLayout): Set<Key> {
    val keys = letters.rows.flatten().filter { it.action == KeyAction.Text }
    if (keys.isEmpty()) return emptySet()
    val shipped = if (isShippedLayoutId(spec.id)) {
        BuiltInLayouts.byId(spec.id) ?: AssetLayouts.byId(spec.id)
    } else {
        null
    }
    if (shipped == spec) return keys.filterTo(HashSet()) { it.holdAsLaidOut }
    if (shipped == null) return keys.toSet()
    val shippedHolds = shipped.repair().spec.compile(LayoutLayer.LETTERS).rows.flatten()
        .associate { (it.output ?: it.label) to it.longPress }
    return keys.filterTo(HashSet()) { it.holdAsLaidOut || shippedHolds[it.output ?: it.label] != it.longPress }
}

/** The layer keys that already have a slot of their own on [LayoutSet]. */
private val RESERVED_LAYER_KEYS: Set<String> =
    LayoutLayer.entries.mapTo(mutableSetOf()) { it.key }
        .apply { addAll(PanelKind.entries.map { it.layerKey }) }
        .apply {
            add(KeymanLayers.SHIFT)
            add(KeymanLayers.CAPS)
        }

/**
 * Whether this layer key names a grid [LayoutSet.named] should hold: one of the
 * layout's own further pages, rather than a fixed layer, a panel or Keyman's
 * shift and caps grids.
 */
private fun String.isAnExtraGrid(): Boolean = this !in RESERVED_LAYER_KEYS

/**
 * The user's secondary layouts (issue #62), each compiled to its letters grid,
 * by id. Callers cache the map against the custom list's identity: every
 * [LayoutSet] shares the one instance, which is how a cached set can tell an
 * unchanged secondary list from a re-decoded one.
 */
fun compileSecondaryGrids(customs: List<LayoutSpec>): Map<String, KeyboardLayout> =
    secondaryLayouts(customs).associate { spec ->
        spec.id to spec.repair().spec.compile(LayoutLayer.LETTERS)
    }
