package com.wasimaster.wmkeyboard.core.layout

import com.wasimaster.wmkeyboard.core.script.LanguageRegistry
import com.wasimaster.wmkeyboard.core.settings.TextEditAction
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import org.yaml.snakeyaml.LoaderOptions
import org.yaml.snakeyaml.Yaml
import org.yaml.snakeyaml.constructor.SafeConstructor

/**
 * Reading a FUTO Keyboard layout.
 *
 * FUTO's layouts are YAML, and its own are published as a repository of a few
 * hundred files. The document is a name and a list of rows, each row a list
 * of keys, and a key may be a bare string, a `[key, …moreKeys]` list or an
 * object with a type.
 *
 * ```yaml
 * name: "QWERTY"
 * rows:
 *   - letters: q w e r t y u i o p
 *   - letters: [[a, ą], s, d]
 *   - letters: $shift z x c v b n m $delete
 *   - bottom:  $symbols $space $enter
 * ```
 *
 * **Written from the published format, not from FUTO's source.** FUTO Keyboard
 * is under its own source-available licence and this app is MIT; what is
 * transcribed here is a file format (the `LayoutSpec.md` that ships with the
 * layouts repository), the same footing as the FlorisBoard and HeliBoard
 * readers beside it. Test fixtures are hand-written for the same reason.
 *
 * ### The key specs are the ones already read
 *
 * FUTO's keyboard descends from AOSP's, so its key specs are AOSP's: `a|b` for
 * a label that types something else, `!code/`, `!icon/`, `!text/`, and the
 * same `!autoColumnOrder!4` popup markers. [parseForeignLabel] reads most of
 * it. What it cannot read is FUTO's own: its codes are named (`key_delete`,
 * `action_undo`) and numbered AOSP's way rather than FlorisBoard's, and its
 * `!text/` names point into AOSP's table of per-language letters. Both are
 * resolved here, before the shared reader sees the spec.
 *
 * ### Attributes are inherited the format's way
 *
 * A key's attributes beat its row's, and a row's beat the keyboard's, except
 * on the bottom row, which takes nothing from the keyboard. The template keys
 * keep their own width and popup rules whatever the rows around them say. Of
 * the attributes, the ones this keyboard has a field for come across: width,
 * row span, label size, `shiftable: false` (the key keeps its case under
 * Shift), `moreKeyMode: OnlyExplicit` (the popup is what the file wrote, see
 * [Key.holdAsLaidOut]) and `repeatableEnabled`.
 *
 * ### The layer boundary is the same as everywhere else
 *
 * The letters come across, with the pages the letters reach by a key of their
 * own: `altPages` (the `$alt0` keys, an IPA layout's vowels and clicks) and
 * the extra alphabets of `subKeyboards`. The symbols and number layers belong
 * to the app that read the file, and an omitted layer inherits this one's,
 * which is what someone moving one grid over actually wants. FUTO's own
 * `layoutSetOverrides` names other layouts by id and is reported rather than
 * followed: those ids mean nothing here.
 */
object FutoLayouts {

    /** What the import picker accepts. `.yaml`, and whatever a provider calls it. */
    val IMPORT_MIME_TYPES = arrayOf(
        "application/yaml",
        "text/yaml",
        "text/x-yaml",
        "text/plain",
        "application/octet-stream",
    )

    /** Well above the longest layout in FUTO's own repository. */
    const val MAX_LENGTH = 512 * 1024

    /**
     * True when [text] looks like one of these rather than the JSON or plain
     * text the other readers take.
     *
     * The import screen dispatches on this, and it has to be decided before
     * anything is parsed: a YAML parser accepts a JSON document happily, so
     * asking it first would take every FlorisBoard layout as well.
     */
    fun looksLikeFutoLayout(text: String): Boolean {
        var sawName = false
        var sawRows = false
        for (raw in text.lineSequence()) {
            val line = raw.substringBefore('#').trimEnd()
            if (line.startsWith("name:")) sawName = true
            if (line.startsWith("rows:")) sawRows = true
            if (sawName && sawRows) return true
        }
        return false
    }

    /**
     * Converts [text]. Null when it is not one of these, or holds no keys.
     *
     * Never throws: the parser is bounded and every shape that is not a key is
     * skipped rather than rejected, because a layout with one odd row is still
     * worth importing.
     */
    fun convert(text: String, name: String): ConvertedLayout? {
        if (text.length > MAX_LENGTH) return null
        val root = asMap(load(text)) ?: return null
        val rowsValue = root["rows"] as? List<*> ?: return null
        val keyboardAttributes = asMap(root["attributes"]).orEmpty()
        val altPages = (root["altPages"] as? List<*>).orEmpty()
            .mapIndexedNotNull { i, page -> (page as? List<*>)?.takeIf { it.isNotEmpty() && i < MAX_ALT_PAGES }?.let { i to it } }
            .toMap()
        val subKeyboards = asMap(root["subKeyboards"]).orEmpty()
        val alphabets = (1 until MAX_ALPHABETS)
            .mapNotNull { i -> asMap(subKeyboards[ALPHABET_PREFIX + i])?.let { i to it } }
            .toMap()
        val doc = Doc(
            report = Report(),
            overrides = customWidths(root["overrideWidths"]),
            languages = languageTags(root["languages"]),
            numberRowMode = string(root["numberRowMode"]),
            altPages = altPages.keys,
            alphabets = alphabets.keys,
            here = LayoutLayer.LETTERS.key,
        )

        val main = doc.grid(rowsValue, keyboardAttributes)
        val extraLayers = buildMap<String, LayerSpec> {
            for ((i, rows) in altPages) {
                val layer = altLayer(i)
                doc.copy(here = layer).grid(rows, keyboardAttributes).toLayer()?.let { put(layer, it) }
            }
            for ((i, sub) in alphabets) {
                val rows = sub["rows"] as? List<*> ?: continue
                val layer = alphabetLayer(i)
                // The sub-keyboard's own attributes over the layout's, the
                // order the format resolves them in.
                val attributes = keyboardAttributes + asMap(sub["attributes"]).orEmpty()
                doc.copy(here = layer).grid(rows, attributes).toLayer()?.let { put(layer, it) }
            }
        }
        return ForeignLayouts.assemble(
            rows = main.rows,
            name = string(root["name"]).ifBlank { name },
            source = ForeignSource.FUTO_YAML,
            report = doc.report,
            langId = declaredLanguage(doc.languages),
            numberRow = main.numberRow,
            extraLayers = extraLayers,
        )
    }

    /**
     * What every key of one document is read against.
     *
     * [here] is the layer the grid being read will live at, which is what a
     * page key needs: over there `$alt0` opens the first page from anywhere
     * and closes it from on it.
     */
    private data class Doc(
        val report: Report,
        val overrides: Map<String, Float>,
        val languages: List<String>,
        val numberRowMode: String,
        val altPages: Set<Int>,
        val alphabets: Set<Int>,
        val here: String,
    )

    /** One grid of the document, and the number row it wrote for the number row's slot. */
    private class Grid(val rows: List<List<Key>>, val numberRow: List<Key>?) {
        /** A page of the layout, framed the way the letters are; null when it holds no keys. */
        fun toLayer(): LayerSpec? = rows.takeIf { it.isNotEmpty() }
            ?.let { LayerSpec(rows = withHouseStructure(it), numberRow = numberRow) }
    }

    // ---- rows ----

    private enum class RowKind(val field: String) {
        NUMBERS("numbers"),
        LETTERS("letters"),
        BOTTOM("bottom"),
    }

    /**
     * The rows of one grid.
     *
     * A number row goes where the file's `numberRowMode` puts it. Left to the
     * user (the default), it is this layout's own number row, shown while the
     * number row is on, which is what the setting does over there too. A
     * layout that *insists* on its own (the PC arrangements, which put
     * backtick and the bracket keys up there) keeps it in the grid. One that
     * never shows a number row loses nothing by dropping it.
     */
    private fun Doc.grid(rowsValue: List<*>, keyboardAttributes: Map<String, Any?>): Grid {
        val rows = mutableListOf<List<Key>>()
        var numberRow: List<Key>? = null
        for (rowValue in rowsValue) {
            val row = asMap(rowValue) ?: continue
            val kind = RowKind.entries.firstOrNull { row.containsKey(it.field) } ?: continue
            val keys = keysOf(row[kind.field], rowAttributes(row, kind, keyboardAttributes))
            if (kind == RowKind.NUMBERS && !numberRowMode.equals(NUMBER_ROW_ALWAYS, ignoreCase = true)) {
                if (keys.isNotEmpty() && !numberRowMode.equals(NUMBER_ROW_NEVER, ignoreCase = true)) {
                    numberRow = keys.map { if (it.width == GROW_MARKER) it.copy(width = 1f) else it }
                    report.numberRowKept = true
                }
                continue
            }
            if (keys.isNotEmpty()) rows += keys
        }
        return Grid(distributeGrowth(rows), numberRow)
    }

    /**
     * The attributes a row hands its keys: its own over the keyboard's, and on
     * the bottom row its own alone. A number row that says nothing about its
     * attributes takes the format's default for one, keys that share the row.
     */
    private fun rowAttributes(
        row: Map<String, Any?>,
        kind: RowKind,
        keyboardAttributes: Map<String, Any?>,
    ): Map<String, Any?> {
        val own = asMap(row["attributes"])
            ?: if (kind == RowKind.NUMBERS) mapOf(ATTR_WIDTH to WIDTH_GROW) else emptyMap()
        return if (kind == RowKind.BOTTOM) own else keyboardAttributes + own
    }

    /**
     * A row's keys, from either shape it may take: a space-separated string, or
     * a list of key entries.
     */
    private fun Doc.keysOf(value: Any?, rowAttributes: Map<String, Any?>): List<Key> {
        val entries: List<Any?> = when (value) {
            is String -> value.split(' ', '\t').filter { it.isNotEmpty() }
            is List<*> -> value
            else -> return emptyList()
        }
        return entries.mapNotNull { keyOf(it, rowAttributes) }
    }

    /**
     * One key.
     *
     * Three shapes, all of which the format's own examples use side by side: a
     * bare spec, `[spec, …moreKeys]`, and an object with a `type`.
     */
    private fun Doc.keyOf(value: Any?, inherited: Map<String, Any?>): Key? = when (value) {
        is String -> specKey(value, emptyList(), inherited)
        is List<*> -> {
            val head = value.firstOrNull()
            val moreKeys = value.drop(1).mapNotNull { it?.toString() }
            when (head) {
                is String -> specKey(head, moreKeys, inherited)
                // A nested object with its own popup list is legal and rare;
                // the object's own moreKeys win, because they are the more
                // specific statement.
                else -> keyOf(head, inherited)
            }
        }
        else -> asMap(value)?.let { objectKey(it, inherited) }
    }

    /**
     * A key written as an AOSP spec, with whatever popup list came with it.
     *
     * [code] is the object form's `code`, which beats whatever the spec says
     * the key types.
     */
    private fun Doc.specKey(
        spec: String,
        moreKeys: List<String>,
        attributes: Map<String, Any?>,
        code: Int? = null,
    ): Key? {
        // `$` on its own is a dollar key, not a template with no name.
        if (spec.startsWith(TEMPLATE_PREFIX) && spec != TEMPLATE_PREFIX) {
            ALT_TEMPLATE.matchEntire(spec)?.let { return altKey(it.groupValues[1].toInt(), attributes) }
            Templates[spec]?.let { return templateKey(it, attributes, emptyMap()) }
            // A template this build does not know: named, never silently
            // turned into a key that types its own name.
            report.droppedLabels += spec
            return null
        }
        val parsed = withCode(parseSpec(spec), code)
        if (parsed.dropped) {
            report.droppedLabels += spec
            return null
        }
        if (parsed.approximate) report.approximated++
        if (parsed.restyled) report.restyled++
        val popups = popupsOf(moreKeys)
        if (parsed.action != KeyAction.Text) {
            val key = Key(
                label = actionLabel(parsed.action, parsed.label),
                action = parsed.action,
                role = parsed.role,
                longPress = popups.letters,
                alternateColumns = popups.columns,
                actionAlternates = popups.actions,
            )
            return withAttributes(key.withPopupLabels(popups), attributes)
        }
        val label = parsed.label.ifEmpty { parsed.output.orEmpty() }
        if (label.isEmpty()) return null
        val key = Key(
            label = normalizeForScript(label),
            output = parsed.output?.let(::normalizeForScript)?.takeIf { it != label },
            role = parsed.role,
            longPress = popups.letters,
            alternateColumns = popups.columns,
            actionAlternates = popups.actions,
        )
        return withAttributes(key.withPopupLabels(popups), attributes)
    }

    /** A key written as an object: a type, and whatever that type takes. */
    private fun Doc.objectKey(obj: Map<String, Any?>, inherited: Map<String, Any?>): Key? {
        val own = asMap(obj["attributes"]).orEmpty()
        val attributes = inherited + own
        val type = string(obj["type"]).lowercase()
        // The types with a body of their own are read first, and only then is
        // the template table asked. The three keys that take a `fallbackKey`
        // are spelled the same as the templates that have none, so asking the
        // table first turned `{type: contextual, fallbackKey: ","}` — a key
        // that is perfectly convertible — into a dropped one.
        return when (type) {
            TYPE_BASE, "" -> {
                val spec = string(obj["spec"])
                val moreKeys = moreKeysOf(obj["moreKeys"])
                val key = specKey(spec, moreKeys, attributes, (obj[FIELD_CODE] as? Number)?.toInt())
                    ?: return null
                // The corner hint the file chose, in place of the first
                // popup letter it would otherwise show.
                val hint = (obj[FIELD_HINT] as? String)?.takeIf { it.isNotBlank() }
                if (hint == null) key else key.copy(hint = normalizeForScript(hint))
            }
            // The shift states of one key. This keyboard holds two, so the
            // resting one and the shifted one are kept and the rest counted,
            // exactly as the FlorisBoard reader does for its selectors.
            //
            // `shiftedManually` is the shifted one when `shifted` is absent.
            // It is how a caseless script writes its second layer (Korean ㅂ
            // over ㅃ, Khmer, Myanmar, Bengali Akkhor): a layout that does not
            // auto-shift has only the manual state, and reading `shifted`
            // alone lost that whole layer.
            TYPE_CASE -> {
                val resting = CaseBranches.firstNotNullOfOrNull { obj[it] }
                    ?: return null
                val key = keyOf(resting, attributes) ?: return null
                if (obj.keys.count { it !in CaseBookkeeping } > CASE_KEPT_BRANCHES) {
                    report.selectors++
                }
                // No shifted branch: the resting key is the shifted one too,
                // cased (or not, under `shiftable: false`) the way it already is.
                val shiftedValue = (obj[CASE_SHIFTED] ?: obj[CASE_SHIFTED_MANUALLY])
                    ?.takeIf { it !== resting }
                    ?: return key
                val shifted = keyOf(shiftedValue, attributes)?.takeIf { it.action == KeyAction.Text }
                val shiftLabel = shifted?.label?.takeIf { it.isNotEmpty() && it != key.label.uppercase() }
                key.copy(
                    shiftLabel = shiftLabel,
                    shiftText = shifted?.output?.takeIf { shiftLabel != null && it.isNotEmpty() && it != shiftLabel },
                )
            }
            // "/" in a URL field, "@" in an email one: this app's own comma
            // slot, which does the same job from the same signal.
            TYPE_CONTEXTUAL, TYPE_ACTION, TYPE_OPTIONAL_ZWNJ -> {
                val fallback = obj[FIELD_FALLBACK_KEY]
                    ?: return null.also { report.droppedLabels += TEMPLATE_PREFIX + type }
                val key = keyOf(fallback, attributes) ?: return null
                if (type == TYPE_CONTEXTUAL) key.copy(role = KeyRole.Comma) else key
            }
            // The key that is one thing while the user-set action key is on
            // and another while it is off. The action key itself only ever
            // comes across as its fallback, so the grid this belongs to is the
            // one laid out for no action key.
            TYPE_ACTION_SELECT -> keyOf(obj[FIELD_ACTION_NONE] ?: obj[FIELD_ACTION_ENABLED], inherited)
            TYPE_FLICK -> flickKey(obj, inherited)
            TYPE_GAP -> withAttributes(Key(label = "", action = KeyAction.None), attributes)
            TYPE_ALT -> {
                val idx = (obj[FIELD_ALT_INDEX] as? Number)?.toInt()
                    ?: return null.also { report.droppedLabels += TEMPLATE_PREFIX + type }
                altKey(idx, inherited, own)
            }
            else -> Templates[TEMPLATE_PREFIX + type]
                ?.let { templateKey(it, inherited, own) }
                ?: null.also { report.droppedLabels += type }
        }
    }

    /**
     * A flick key: a tap, and up to eight arms a swipe types instead.
     *
     * Each arm is a key spec of its own, so an arm can draw one thing and type
     * another (`い|i`), and the drawn one goes to [Key.textLabels]; an arm
     * whose code is an action is an action arm. The format turns a flick
     * key's popup off, and so does this. `label` is what the key face draws
     * in place of the tap's own label (`ABC` over a key that taps `A`).
     */
    private fun Doc.flickKey(obj: Map<String, Any?>, inherited: Map<String, Any?>): Key? {
        val primary = keyOf(obj[FIELD_PRIMARY], inherited) ?: return null
        var key = primary.copy(longPress = emptyList(), actionAlternates = emptyList(), hint = null, textLabels = emptyMap())
        val face = string(obj[FIELD_LABEL])
        if (face.isNotEmpty() && key.action == KeyAction.Text) {
            key = key.copy(label = normalizeForScript(face), output = primary.output ?: primary.label)
        }
        if (string(obj[FIELD_ICON]).isNotEmpty()) report.restyled++
        val texts = LinkedHashMap<FlickDirection, String>()
        val actions = LinkedHashMap<FlickDirection, KeyAlternate>()
        val labels = mutableListOf<Pair<String, String>>()
        for ((field, direction) in FlickArms) {
            // Only a plain key can be an arm over there; anything else is
            // passed over the same way.
            val (spec, code) = armSpec(obj[field]) ?: continue
            val parsed = withCode(parseSpec(spec), code)
            when {
                parsed.dropped -> report.droppedLabels += spec
                parsed.action != KeyAction.Text -> actions[direction] = KeyAlternate(
                    action = parsed.action,
                    label = actionLabel(parsed.action, parsed.label),
                )
                else -> {
                    if (parsed.approximate) report.approximated++
                    val typed = normalizeForScript(parsed.output ?: parsed.label)
                    if (typed.isEmpty()) continue
                    texts[direction] = typed
                    val drawn = normalizeForScript(parsed.label)
                    if (drawn.isNotEmpty() && drawn != typed) labels += typed to drawn
                }
            }
        }
        key = key.copy(flick = texts, flickActions = actions)
        for ((typed, drawn) in labels) key = key.withTextLabel(typed, drawn)
        return key
    }

    /** The spec of a flick arm, and its `code`, when the arm is a plain key. */
    private fun armSpec(value: Any?): Pair<String, Int?>? = when (value) {
        is String -> value to null
        is List<*> -> (value.firstOrNull() as? String)?.let { it to null }
        else -> asMap(value)
            ?.takeIf { string(it["type"]).lowercase().let { type -> type == TYPE_BASE || type.isEmpty() } }
            ?.let { string(it["spec"]) to (it[FIELD_CODE] as? Number)?.toInt() }
    }

    /**
     * One of the `$shift`-style keys, with the attributes of wherever it sat.
     *
     * The functional ones keep their own width and popup rules over whatever
     * the row or the keyboard says, as they do over there: a keyboard that
     * makes every key `Grow` does not make its shift key grow. The file's
     * attributes on the key itself ([own]) still win.
     */
    private fun Doc.templateKey(template: Template, inherited: Map<String, Any?>, own: Map<String, Any?>): Key? {
        if (template.action == null && template.text == null) {
            report.droppedLabels += template.spelling
            return null
        }
        val action = template.action ?: KeyAction.Text
        val base = if (template.functional) inherited - FunctionalFields else inherited
        val key = Key(
            label = if (action == KeyAction.Text) template.text.orEmpty() else action.fallbackLabel(),
            action = action,
            role = template.role,
            width = template.width,
            longPress = template.longPress,
        )
        return withAttributes(key, base + own)
    }

    /**
     * A key to one of the file's alternate pages: the page when there is one,
     * and the way back from it when this is that page. Dropped and named when
     * the file has no such page, since a key that switched to nothing would
     * strand the user.
     */
    private fun Doc.altKey(idx: Int, inherited: Map<String, Any?>, own: Map<String, Any?> = emptyMap()): Key? {
        val action = altSwitch(idx) ?: return null.also { report.droppedLabels += "${TEMPLATE_PREFIX}alt$idx" }
        return withAttributes(
            Key(label = idx.toString(), action = action, width = FUNCTIONAL_WIDTH),
            inherited - FunctionalFields + own,
        )
    }

    private fun Doc.altSwitch(idx: Int): KeyAction? = when {
        here == altLayer(idx) -> wayBack()
        idx in altPages -> KeyAction.LayerSwitch(altLayer(idx))
        else -> null
    }

    private fun Doc.alphabetSwitch(idx: Int): KeyAction? = when {
        idx == 0 -> wayBack()
        idx in alphabets -> KeyAction.LayerSwitch(alphabetLayer(idx))
        else -> null
    }

    /**
     * The key back to the letters from one of the file's own pages. It names
     * the letters layer rather than being the ABC key, because the house
     * bottom row has a slot of its own for that one and would set the file's
     * key aside, leaving the page with only `?123` to get off it.
     */
    private fun Doc.wayBack(): KeyAction =
        if (here == LayoutLayer.LETTERS.key) KeyAction.Letters else KeyAction.LayerSwitch(LayoutLayer.LETTERS.key)

    // ---- key specs ----

    /**
     * A FUTO key spec as the shared reader's result, with the parts of it that
     * are FUTO's own resolved first: a named or hex `!code/`, and a `!text/`
     * reference. Everything else is the AOSP spec [parseForeignLabel] reads.
     */
    private fun Doc.parseSpec(raw: String): ForeignLabel {
        CODE_SPEC.matchEntire(raw)?.let { match ->
            val labelPart = match.groupValues[1]
            val target = codeTarget(match.groupValues[2]) ?: return ForeignLabel(label = "", dropped = true)
            val drawn = when {
                labelPart.startsWith(TEXT_PREFIX) -> textReference(labelPart.removePrefix(TEXT_PREFIX))?.text.orEmpty()
                else -> parseForeignLabel(labelPart).label
            }
            return when (target) {
                is KeyAction -> ForeignLabel(label = drawn, action = target)
                // "Type the spec's own text", which the label half is.
                Unit -> parseForeignLabel(labelPart)
                else -> {
                    val text = target.toString()
                    ForeignLabel(
                        label = drawn.ifEmpty { text },
                        output = text.takeIf { it != drawn },
                        // An icon in place of a glyph, on a key that types.
                        restyled = labelPart.startsWith(ICON_PREFIX),
                    )
                }
            }
        }
        if (raw.startsWith(TEXT_PREFIX)) {
            val resolved = textReference(raw.removePrefix(TEXT_PREFIX))
                ?: return ForeignLabel(label = "", dropped = true)
            return ForeignLabel(label = resolved.text, approximate = resolved.approximate)
        }
        // A plain word is that word. The shared reader also reads HeliBoard's
        // reserved ones (`delete`, `space`, `alt`, `period`) as keys, which
        // this format has templates for instead: here they are text.
        if (raw.none { it in SPEC_SYNTAX }) return ForeignLabel(label = raw)
        return parseForeignLabel(raw)
    }

    /** [parsed] with the object form's `code` put over what the spec types. */
    private fun Doc.withCode(parsed: ForeignLabel, code: Int?): ForeignLabel {
        if (code == null || parsed.dropped) return parsed
        return when (val target = codeOf(code)) {
            null -> parsed.copy(dropped = true)
            // The output-text codes say "type the spec's own text", which is
            // what the spec already does.
            Unit -> parsed
            is KeyAction -> parsed.copy(action = target, output = null)
            else -> {
                val text = target.toString()
                parsed.copy(label = parsed.label.ifEmpty { text }, output = text.takeIf { it != parsed.label })
            }
        }
    }

    /**
     * What a `!code/` names: a [KeyAction], a [String] to type, or null when
     * nothing here does it.
     */
    private fun Doc.codeTarget(name: String): Any? {
        if (name.startsWith(HEX_PREFIX, ignoreCase = true)) {
            return name.drop(HEX_PREFIX.length).toIntOrNull(HEX_RADIX)?.let { codeOf(it) }
        }
        name.toIntOrNull()?.let { return codeOf(it) }
        if (name.startsWith(ACTION_PREFIX)) return FutoActions[name.removePrefix(ACTION_PREFIX)]
        ALT_CODE.matchEntire(name)?.let { return altSwitch(it.groupValues[1].toInt()) }
        ALPHABET_CODE.matchEntire(name)?.let { return alphabetSwitch(it.groupValues[1].toInt()) }
        return FutoCodes[name]
    }

    /**
     * A code by number, AOSP's numbering: what a `code:` field holds. A code
     * point types itself, except the three AOSP spells as characters and this
     * keyboard has keys for. [Unit] is "type the spec's text".
     */
    private fun Doc.codeOf(code: Int): Any? = when {
        code == CODE_TAB -> KeyAction.SendKey(KEYCODE_TAB)
        code == CODE_ENTER -> KeyAction.Enter
        code == CODE_SPACE -> KeyAction.Space
        code > 0 -> runCatching { String(Character.toChars(code)) }.getOrNull()
        code == CODE_OUTPUT_TEXT || code == CODE_OUTPUT_TEXT_WITH_SPACES -> Unit
        code in CODE_TO_ALT_2..CODE_TO_ALT_0 -> altSwitch(CODE_TO_ALT_0 - code)
        code in CODE_TO_ALPHA_3..CODE_TO_ALPHA_0 -> alphabetSwitch(CODE_TO_ALPHA_0 - code)
        else -> FutoCodeNumbers[code]
    }

    /** A resolved `!text/` reference, and whether the file's languages disagree on it. */
    private class TextValue(val text: String, val approximate: Boolean)

    /**
     * An AOSP `!text/` name, as the letter it stands for in this layout's
     * language.
     *
     * The table is per language over there, and a layout written for several
     * (the Nordic grid serves Finnish, Swedish, Danish, Estonian and Bokmål)
     * shows each its own. A converted layout is one grid, so it takes the
     * first declared language's letter, and says the key was approximated
     * when another declared language would have had a different one.
     */
    private fun Doc.textReference(name: String): TextValue? {
        val byLanguage = TextReferences[name] ?: return null
        val values = languages.mapNotNull {
            byLanguage[it] ?: byLanguage[it.substringBefore('_')] ?: byLanguage[DEFAULT_LANGUAGE]
        }
        val chosen = values.firstOrNull() ?: byLanguage[DEFAULT_LANGUAGE] ?: byLanguage.values.first()
        val approximate = values.distinct().size > 1 ||
            (values.isEmpty() && DEFAULT_LANGUAGE !in byLanguage)
        return TextValue(chosen, approximate)
    }

    /** What an action key draws: its own glyph or icon, unless it is a key drawn as text and the file named it. */
    private fun actionLabel(action: KeyAction, given: String): String {
        val fallback = action.fallbackLabel()
        if (fallback.isEmpty() || action == KeyAction.Space) return fallback
        return normalizeForScript(given).ifEmpty { fallback }
    }

    // ---- attributes ----

    /** [plain] with the attributes it was given, as far as this keyboard has fields for them. */
    private fun Doc.withAttributes(plain: Key, attributes: Map<String, Any?>): Key {
        if (attributes.isEmpty()) return plain
        val widthToken = string(attributes[ATTR_WIDTH])
        val span = (attributes["rowSpan"] as? Number)?.toInt()?.coerceAtLeast(1)
        var key = plain.copy(
            width = widthFor(widthToken, overrides) ?: plain.width,
            rowSpan = span ?: plain.rowSpan,
            labelScale = labelScaleOf(asMap(attributes["labelFlags"])) ?: plain.labelScale,
        )
        // A key that stays as it is under Shift: an IPA layout's ɐ is not the
        // lowercase of anything, and Shift over there leaves it alone.
        if (attributes[ATTR_SHIFTABLE] == false) key = key.keepingCase()
        // The popup is what the file wrote and nothing more, the one mode of
        // three this keyboard has the same switch for.
        if (string(attributes[ATTR_MORE_KEY_MODE]).equals(MORE_KEYS_EXPLICIT, ignoreCase = true) &&
            key.action == KeyAction.Text
        ) {
            key = key.copy(holdAsLaidOut = true)
        }
        if (attributes[ATTR_REPEATABLE] == true && key.canRepeatOnHold() && !key.holdRepeats()) {
            key = key.copy(repeatOnHold = true)
        }
        return key
    }

    /**
     * This key typing and drawing the same thing under Shift. Nothing to do on
     * a key whose text has no capital, or that already says what Shift does.
     */
    private fun Key.keepingCase(): Key {
        if (action != KeyAction.Text || shiftLabel != null || shiftText != null) return this
        val typed = output ?: label
        if (typed.isEmpty() || keyUppercase(typed) == typed) return this
        return copy(shiftLabel = label, shiftText = output)
    }

    /**
     * A width token as this app's own unit.
     *
     * The two units are not the same: over there a width is a token resolved
     * against the row, here it is a weight against the ten-key row every
     * shipped grid is built on. A regular key is 1 either way; the functional
     * keys are the minimum the format states, scaled the same way;
     * [GROW_MARKER] is resolved once the whole row is known.
     */
    private fun widthFor(token: String, overrides: Map<String, Float>): Float? = when {
        token.isEmpty() -> null
        token.equals(WIDTH_REGULAR, ignoreCase = true) -> 1f
        token.equals(WIDTH_FUNCTIONAL, ignoreCase = true) -> FUNCTIONAL_WIDTH
        token.equals(WIDTH_GROW, ignoreCase = true) -> GROW_MARKER
        else -> overrides[token.lowercase()]
    }

    /** `overrideWidths` as fractions of the keyboard, on this app's grid. */
    private fun customWidths(value: Any?): Map<String, Float> {
        val map = asMap(value) ?: return emptyMap()
        return buildMap {
            for ((token, width) in map) {
                val fraction = (width as? Number)?.toFloat() ?: continue
                if (fraction > 0f) put(token.lowercase(), fraction * GRID_COLUMNS)
            }
        }
    }

    /**
     * The flags that set a label size, as this app's label scale.
     *
     * The same four the HeliBoard reader maps, and to the same sizes: the
     * formats are cousins and a key that asks for the letter ratio means the
     * same thing in both. `autoXScale` needs nothing, since every label here
     * already shrinks to fit its key; the alignment flags are drawing this
     * keyboard has no form of, and are counted.
     */
    private fun Doc.labelScaleOf(flags: Map<String, Any?>?): Float? {
        if (flags.isNullOrEmpty()) return null
        fun on(name: String) = flags[name] == true
        val scale = when {
            on(FLAG_LARGE_LETTER_RATIO) -> LARGE_LETTER_SCALE
            on(FLAG_LETTER_RATIO) -> 1f
            on(FLAG_LABEL_RATIO) -> LABEL_SCALE
            on(FLAG_HINT_LABEL_RATIO) -> HINT_LABEL_SCALE
            else -> null
        }
        if (flags.any { (name, value) -> value == true && name !in HandledFlags }) report.restyled++
        return scale
    }

    // ---- popups ----

    private fun moreKeysOf(value: Any?): List<String> = when (value) {
        // "a,b,c" is the documented shorthand. The escape is the format's own:
        // a comma inside a key is written `\,`.
        is String -> value.split(UNESCAPED_COMMA).map { it.replace("\\,", ",") }
        is List<*> -> value.mapNotNull { it?.toString() }
        else -> emptyList()
    }

    /**
     * The press-and-hold entries, with the markers and the automatic-key
     * placeholder taken out.
     *
     * `%` says where this keyboard's *own* extra letters should be dropped into
     * the list. There is no such list here, so the placeholder goes; left in it
     * would be a key that types a percent sign. An entry that draws one thing
     * and types another keeps the drawing, in [Key.textLabels]; an entry whose
     * code is an action is an action alternate. A `!text/morekeys_…` entry is
     * a whole list kept in the other keyboard's own tables, and is counted as
     * missing.
     */
    private fun Doc.popupsOf(moreKeys: List<String>): Popups {
        var columns = 0
        var lost = false
        val letters = mutableListOf<String>()
        val labels = mutableListOf<Pair<String, String>>()
        val actions = mutableListOf<KeyAlternate>()
        for (entry in moreKeys) {
            val text = entry.trim()
            val marker = parseForeignPopupMarker(text)
            when {
                marker != null -> if (marker.columns != 0) columns = marker.columns
                text == AUTOMATIC_MORE_KEYS || text.isEmpty() -> Unit
                text.startsWith(TEXT_PREFIX + MORE_KEYS_LIST) -> lost = true
                else -> {
                    val parsed = parseSpec(text)
                    when {
                        parsed.dropped -> Unit
                        parsed.action != KeyAction.Text ->
                            actions += KeyAlternate(action = parsed.action, label = actionLabel(parsed.action, parsed.label))
                        else -> {
                            val letter = normalizeForScript(parsed.output ?: parsed.label)
                            if (letter.isEmpty()) continue
                            letters += letter
                            val drawn = normalizeForScript(parsed.label)
                            if (drawn.isNotEmpty() && drawn != letter) labels += letter to drawn
                        }
                    }
                }
            }
        }
        if (lost) report.lostPopups++
        return Popups(letters.distinct(), columns, actions, labels)
    }

    private class Popups(
        val letters: List<String>,
        val columns: Int,
        val actions: List<KeyAlternate>,
        val labels: List<Pair<String, String>>,
    )

    private fun Key.withPopupLabels(popups: Popups): Key =
        popups.labels.fold(this) { key, (typed, drawn) -> key.withTextLabel(typed, drawn) }

    // ---- widths across a row ----

    /**
     * Resolves the grow keys, now that every row's fixed width is known.
     *
     * A grow key takes what is left of its row, which cannot be known until the
     * row is built, and "what is left" is measured against the widest row of
     * real keys rather than against a constant: a ten-key layout and a
     * twelve-key one both have to end up with a spacebar that spans the middle.
     */
    private fun distributeGrowth(rows: List<List<Key>>): List<List<Key>> {
        if (rows.isEmpty()) return rows
        val target = rows
            .filter { row -> row.none { it.width == GROW_MARKER } }
            .maxOfOrNull { row -> row.sumOf { it.width.toDouble() } }
            ?.toFloat()
            ?: GRID_COLUMNS
        return rows.map { row ->
            val growing = row.count { it.width == GROW_MARKER }
            if (growing == 0) return@map row
            val fixed = row.filter { it.width != GROW_MARKER }.sumOf { it.width.toDouble() }.toFloat()
            val each = ((target - fixed) / growing).coerceAtLeast(MIN_GROW_WIDTH)
            row.map { if (it.width == GROW_MARKER) it.copy(width = each) else it }
        }
    }

    // ---- the document ----

    /**
     * The file's languages, as base tags. The format writes them as one
     * space-separated string (`fi sv da et nb`); a YAML list is read too.
     */
    private fun languageTags(value: Any?): List<String> {
        val tags = when (value) {
            is String -> value.split(' ', '\t', ',')
            is List<*> -> value.mapNotNull { it?.toString() }
            else -> return emptyList()
        }
        return tags.map { it.trim().replace('-', '_').lowercase() }.filter { it.isNotEmpty() }
    }

    private fun declaredLanguage(tags: List<String>): String? =
        // The file states a language, which the other two formats never do, so
        // the picker can start from a fact rather than from a guess at the
        // script. Only a language this app knows counts.
        tags.firstNotNullOfOrNull { id ->
            LanguageRegistry.all.firstOrNull { it.id.equals(id, ignoreCase = true) }?.id
                ?: LanguageRegistry.all.firstOrNull {
                    it.id.equals(id.substringBefore('_'), ignoreCase = true)
                }?.id
        }

    private fun load(text: String): Any? {
        val options = LoaderOptions().apply {
            codePointLimit = MAX_LENGTH
            maxAliasesForCollections = MAX_ALIASES
            setAllowRecursiveKeys(false)
            nestingDepthLimit = MAX_DEPTH
        }
        // SafeConstructor for the reason `:core:content` uses it: the default
        // one instantiates whatever class a `!!` tag names, and every file that
        // reaches here was written by somebody else.
        return runCatching { Yaml(SafeConstructor(options)).load<Any?>(text) }.getOrNull()
    }

    private fun asMap(value: Any?): Map<String, Any?>? {
        val map = value as? Map<*, *> ?: return null
        val out = LinkedHashMap<String, Any?>(map.size)
        for ((key, entry) in map) if (key is String) out[key] = entry
        return out
    }

    private fun string(value: Any?): String = (value as? String)?.trim().orEmpty()

    private fun altLayer(idx: Int) = "futo_alt$idx"

    private fun alphabetLayer(idx: Int) = "futo_alphabet$idx"

    /** One of the `$`-prefixed keys the format supplies. */
    private class Template(
        val spelling: String,
        val action: KeyAction? = null,
        val text: String? = null,
        val role: KeyRole? = null,
        val width: Float = 1f,
        val longPress: List<String> = emptyList(),
        /** Keeps its own width and popup rules over the row's and the keyboard's. */
        val functional: Boolean = false,
    )

    private val Templates: Map<String, Template> = buildMap {
        fun add(name: String, template: Template) = put(TEMPLATE_PREFIX + name, template)
        add("shift", Template("\$shift", KeyAction.Shift, width = FUNCTIONAL_WIDTH, functional = true))
        add("delete", Template("\$delete", KeyAction.Delete, width = FUNCTIONAL_WIDTH, functional = true))
        add("space", Template("\$space", KeyAction.Space, width = GROW_MARKER, functional = true))
        add("enter", Template("\$enter", KeyAction.Enter, width = FUNCTIONAL_WIDTH, functional = true))
        add("symbols", Template("\$symbols", KeyAction.Symbols, width = FUNCTIONAL_WIDTH, functional = true))
        add("alphabet", Template("\$alphabet", KeyAction.Letters, width = FUNCTIONAL_WIDTH, functional = true))
        add("number", Template("\$number", KeyAction.Numpad, width = FUNCTIONAL_WIDTH))
        add("period", Template("\$period", text = ".", role = KeyRole.Period))
        // The joiner rides on the non-joiner's hold, as it does over there.
        add("zwnj", Template("\$zwnj", text = ZWNJ, longPress = listOf(ZWJ)))
        add("gap", Template("\$gap", KeyAction.None))
        // The four fixed currency keys of a symbols grid. Over there each
        // gives way to `$` where it is the local currency already; here the
        // sign the file named stays.
        add("currency1", Template("\$currency1", text = "£"))
        add("currency2", Template("\$currency2", text = "¢"))
        add("currency3", Template("\$currency3", text = "€"))
        add("currency4", Template("\$currency4", text = "¥"))
        // Everything below has no equivalent here and is dropped by name. The
        // user-set action key and the contextual key are only keys at all when
        // they carry a fallback, which is the object form, handled above.
        add("action", Template("\$action"))
        add("contextual", Template("\$contextual"))
        add("optionalzwnj", Template("\$optionalzwnj"))
    }

    /** The attributes the format's own functional attributes set, which the rows cannot change on a template key. */
    private val FunctionalFields = setOf(ATTR_WIDTH, "style", "anchored", "showPopup", ATTR_MORE_KEY_MODE, "labelFlags")

    /**
     * FUTO's named codes (`!code/key_…`) that are keys here. The page codes
     * are resolved against the document; `key_action_next`, `key_shortcut`,
     * `key_unspecified` and the like have no key here and are dropped.
     */
    private val FutoCodes: Map<String, KeyAction> = mapOf(
        "key_tab" to KeyAction.SendKey(KEYCODE_TAB),
        "key_enter" to KeyAction.Enter,
        "key_space" to KeyAction.Space,
        "key_shift" to KeyAction.Shift,
        "key_capslock" to KeyAction.CapsLock,
        "key_switch_alpha_symbol" to KeyAction.Symbols,
        "key_delete" to KeyAction.Delete,
        "key_settings" to KeyAction.Tool(ToolbarTool.SETTINGS),
        "key_shift_enter" to KeyAction.Newline,
        "key_language_switch" to KeyAction.LanguageSwitch,
        "key_emoji" to KeyAction.Emoji,
        "key_alpha_from_emoji" to KeyAction.Letters,
        "key_to_number_layout" to KeyAction.Numpad,
    )

    /** The same codes by number, AOSP's: what a `code:` field holds. */
    private val FutoCodeNumbers: Map<Int, KeyAction> = mapOf(
        -1 to KeyAction.Shift,
        -2 to KeyAction.CapsLock,
        -3 to KeyAction.Symbols,
        -5 to KeyAction.Delete,
        -6 to KeyAction.Tool(ToolbarTool.SETTINGS),
        -10 to KeyAction.LanguageSwitch,
        -11 to KeyAction.Emoji,
        -12 to KeyAction.Newline,
        -14 to KeyAction.Letters,
        -15 to KeyAction.Numpad,
    )

    /**
     * FUTO's actions (`!code/action_…`), the things its toolbar does, as the
     * key or tool that does the same here. `mem_dbg`, `bugs` and `more` are
     * that app's own screens; `keyboard_modes` is its one-handed and floating
     * picker, which no single key here opens. Those are dropped.
     */
    private val FutoActions: Map<String, KeyAction> = mapOf(
        "emoji" to KeyAction.Emoji,
        "settings" to KeyAction.Tool(ToolbarTool.SETTINGS),
        "themes" to KeyAction.Tool(ToolbarTool.THEMES),
        "text_edit" to KeyAction.Tool(ToolbarTool.TEXT_EDIT),
        "undo" to KeyAction.Tool(ToolbarTool.UNDO),
        "redo" to KeyAction.Tool(ToolbarTool.REDO),
        "voice_input" to KeyAction.Tool(ToolbarTool.VOICE),
        "system_voice_input" to KeyAction.Tool(ToolbarTool.VOICE),
        "clipboard_history" to KeyAction.Tool(ToolbarTool.CLIPBOARD),
        "switch_language" to KeyAction.LanguageSwitch,
        "paste" to KeyAction.Edit(TextEditAction.PASTE),
        "cut" to KeyAction.Edit(TextEditAction.CUT),
        "copy" to KeyAction.Edit(TextEditAction.COPY),
        "select_all" to KeyAction.Edit(TextEditAction.SELECT_ALL),
        "up" to KeyAction.Edit(TextEditAction.UP),
        "down" to KeyAction.Edit(TextEditAction.DOWN),
        "left" to KeyAction.Edit(TextEditAction.LEFT),
        "right" to KeyAction.Edit(TextEditAction.RIGHT),
    )

    /**
     * AOSP's `!text/keyspec_…` letters that FUTO's layouts name, by language
     * (`""` is the table's default). Transcribed from the values AOSP's
     * keyboard text table publishes, which is data, not code. Only the names
     * that stand for a letter or a bracket are here; the `morekeys_` lists
     * are whole popups and are counted as missing instead.
     */
    private val TextReferences: Map<String, Map<String, String>> = mapOf(
        "keyspec_q" to mapOf("" to "q", "eo" to "ŝ"),
        "keyspec_w" to mapOf("" to "w", "eo" to "ĝ"),
        "keyspec_y" to mapOf("" to "y", "eo" to "ŭ"),
        "keyspec_x" to mapOf("" to "x", "eo" to "ĉ"),
        "keyspec_spanish_row2_10" to mapOf("" to "ñ", "ca" to "ç", "eo" to "ĵ"),
        "keyspec_nordic_row1_11" to mapOf("da" to "å", "et" to "ü", "fi" to "å", "nb" to "å", "sv" to "å"),
        "keyspec_nordic_row2_10" to mapOf("da" to "æ", "et" to "ö", "fi" to "ö", "nb" to "ø", "sv" to "ö"),
        "keyspec_nordic_row2_11" to mapOf("da" to "ø", "et" to "ä", "fi" to "ä", "nb" to "æ", "sv" to "ä"),
        "keyspec_swiss_row1_11" to mapOf("de" to "ü", "fr" to "è", "it" to "ü"),
        "keyspec_swiss_row2_10" to mapOf("de" to "ö", "fr" to "é", "it" to "ö"),
        "keyspec_swiss_row2_11" to mapOf("de" to "ä", "fr" to "à", "it" to "ä"),
        "keyspec_south_slavic_row1_6" to mapOf("mk" to "ѕ", "sr" to "з"),
        "keyspec_south_slavic_row2_11" to mapOf("mk" to "ќ", "sr" to "ћ"),
        "keyspec_south_slavic_row3_1" to mapOf("mk" to "з", "sr" to "ѕ"),
        "keyspec_south_slavic_row3_8" to mapOf("mk" to "ѓ", "sr" to "ђ"),
        "keyspec_left_square_bracket" to mapOf("" to "["),
        "keyspec_right_square_bracket" to mapOf("" to "]"),
        "keyspec_left_curly_bracket" to mapOf("" to "{"),
        "keyspec_right_curly_bracket" to mapOf("" to "}"),
        "keyspec_currency" to mapOf("" to "$"),
    )

    /** The arms of a flick key, by the format's field names. */
    private val FlickArms: List<Pair<String, FlickDirection>> = listOf(
        "up" to FlickDirection.UP,
        "down" to FlickDirection.DOWN,
        "left" to FlickDirection.LEFT,
        "right" to FlickDirection.RIGHT,
        "upLeft" to FlickDirection.UP_LEFT,
        "upRight" to FlickDirection.UP_RIGHT,
        "downLeft" to FlickDirection.DOWN_LEFT,
        "downRight" to FlickDirection.DOWN_RIGHT,
    )

    private const val TEMPLATE_PREFIX = "$"
    private const val TEXT_PREFIX = "!text/"
    private const val ICON_PREFIX = "!icon/"
    private const val ACTION_PREFIX = "action_"
    private const val HEX_PREFIX = "0x"
    private const val HEX_RADIX = 16
    private const val MORE_KEYS_LIST = "morekeys_"
    private const val DEFAULT_LANGUAGE = ""
    private const val ALPHABET_PREFIX = "Alphabet"
    private const val TYPE_BASE = "base"
    private const val TYPE_CASE = "case"
    private const val TYPE_CONTEXTUAL = "contextual"
    private const val TYPE_ACTION = "action"
    private const val TYPE_ACTION_SELECT = "actionkeyselect"
    private const val TYPE_OPTIONAL_ZWNJ = "optionalzwnj"
    private const val TYPE_FLICK = "flick"
    private const val TYPE_GAP = "gap"
    private const val TYPE_ALT = "alt"
    private const val FIELD_FALLBACK_KEY = "fallbackKey"
    private const val FIELD_ACTION_ENABLED = "enabled"
    private const val FIELD_ACTION_NONE = "none"
    private const val FIELD_ALT_INDEX = "idx"
    private const val FIELD_CODE = "code"
    private const val FIELD_HINT = "hint"
    private const val FIELD_PRIMARY = "primary"
    private const val FIELD_LABEL = "label"
    private const val FIELD_ICON = "icon"
    private const val CASE_SHIFTED = "shifted"
    private const val CASE_SHIFTED_MANUALLY = "shiftedManually"
    private val CaseBranches = listOf("normal", CASE_SHIFTED, CASE_SHIFTED_MANUALLY, "shiftLocked")

    /** Fields of a case key that are not a shift state. */
    private val CaseBookkeeping = setOf("type", "attributes", "swipeLetter", "symbols", "symbolsShifted")

    /** The resting branch and one shifted one both land, so only a third is a loss. */
    private const val CASE_KEPT_BRANCHES = 2

    private const val NUMBER_ROW_ALWAYS = "AlwaysEnabled"
    private const val NUMBER_ROW_NEVER = "AlwaysDisabled"
    private const val ATTR_WIDTH = "width"
    private const val ATTR_SHIFTABLE = "shiftable"
    private const val ATTR_MORE_KEY_MODE = "moreKeyMode"
    private const val ATTR_REPEATABLE = "repeatableEnabled"
    private const val MORE_KEYS_EXPLICIT = "OnlyExplicit"
    private const val WIDTH_REGULAR = "Regular"
    private const val WIDTH_FUNCTIONAL = "FunctionalKey"
    private const val WIDTH_GROW = "Grow"
    private const val AUTOMATIC_MORE_KEYS = "%"

    private const val FLAG_LARGE_LETTER_RATIO = "followKeyLargeLetterRatio"
    private const val FLAG_LETTER_RATIO = "followKeyLetterRatio"
    private const val FLAG_LABEL_RATIO = "followKeyLabelRatio"
    private const val FLAG_HINT_LABEL_RATIO = "followKeyHintLabelRatio"
    private val HandledFlags = setOf(
        FLAG_LARGE_LETTER_RATIO, FLAG_LETTER_RATIO, FLAG_LABEL_RATIO, FLAG_HINT_LABEL_RATIO, "autoXScale",
    )
    private const val LARGE_LETTER_SCALE = 1.15f
    private const val LABEL_SCALE = 0.68f
    private const val HINT_LABEL_SCALE = 0.44f

    /** The width this file format's own minimum works out to on a ten-key row. */
    private const val FUNCTIONAL_WIDTH = 1.25f

    /** Stands in for "take what is left of the row" until the row is built. */
    private const val GROW_MARKER = -1f
    private const val MIN_GROW_WIDTH = 1f
    private const val GRID_COLUMNS = 10f

    /** `$alt0` to `$alt2`: the format has three pages, and three alphabets past the first. */
    private const val MAX_ALT_PAGES = 3
    private const val MAX_ALPHABETS = 4

    // AOSP's key codes, as FUTO numbers them (they are not FlorisBoard's).
    private const val CODE_TAB = 9
    private const val CODE_ENTER = 10
    private const val CODE_SPACE = 32
    private const val CODE_OUTPUT_TEXT = -4
    private const val CODE_TO_ALT_0 = -16
    private const val CODE_TO_ALT_2 = -18
    private const val CODE_TO_ALPHA_0 = -19
    private const val CODE_TO_ALPHA_3 = -22
    private const val CODE_OUTPUT_TEXT_WITH_SPACES = -23

    private const val KEYCODE_TAB = 61
    private const val ZWNJ = "\u200C"
    private const val ZWJ = "\u200D"

    private const val MAX_ALIASES = 64
    private const val MAX_DEPTH = 32

    private val UNESCAPED_COMMA = Regex("(?<!\\\\),")

    /** The characters that make a spec more than plain text: a bar, a code or icon, an escape. */
    private val SPEC_SYNTAX = charArrayOf('|', '!', '\\')

    /** `label|!code/name`, split at the last bar that is not escaped, or a bare `!code/name`. */
    private val CODE_SPEC = Regex("^(?:(.*?)(?<!\\\\)\\|)?!code/([A-Za-z0-9_\\-]+)$")
    private val ALT_TEMPLATE = Regex("^\\\$alt([0-2])$")
    private val ALT_CODE = Regex("^key_to_alt_([0-2])_layout$")
    private val ALPHABET_CODE = Regex("^key_to_alpha_([0-3])_layout$")
}
