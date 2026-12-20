package com.wasimaster.wmkeyboard.core.layout

/**
 * The sugar a HeliBoard key label carries, and what it means here.
 *
 * HeliBoard's label is not only what a key draws. The same field spells the
 * functional keys (`delete`, `alpha`, `action`), the local currency (`$$$`),
 * a key whose label and output differ (`aa|bb`), an explicit code
 * (`abc|!code/-10043`) and an icon (`!icon/previous_key`). Its simple text
 * format has no other field to put any of that in, so a reader that treats the
 * label as plain text turns every one of those into a key that types the word
 * "delete" or the string `aa|bb`.
 *
 * **Written from the published format** (HeliBoard's `layouts.md` documents
 * every form here), on the same footing as the key codes in [ForeignLayouts] —
 * see that file's header for why no upstream code is read.
 *
 * Kept beside the converter rather than inside it because both formats need it:
 * the JSON reader for a key whose `label` carries sugar, and the text reader for
 * every line of the file, including the press-and-hold letters after the first
 * token.
 */
internal data class ForeignLabel(
    /** What the key draws. Empty means "let the action decide". */
    val label: String,
    /** What it commits, when that differs from [label]. */
    val output: String? = null,
    val action: KeyAction = KeyAction.Text,
    /** Which punctuation slot this key fills, for field adaptation. */
    val role: KeyRole? = null,
    /** Press-and-hold letters the label itself implies, such as the currencies. */
    val longPress: List<String> = emptyList(),
    /** The label named something this keyboard does not have; drop the key. */
    val dropped: Boolean = false,
    /** Mapped onto something close rather than something equal. */
    val approximate: Boolean = false,
    /** Asked for a drawing this keyboard has no form of, such as an icon. */
    val restyled: Boolean = false,
    /**
     * The label is HeliBoard's `KEY_REPEAT` code, which is valid in a popup
     * list only and means "no popup: repeat the key while it is held".
     */
    val repeat: Boolean = false,
) {

    /** True when nothing is left to draw or commit. */
    val isEmpty: Boolean
        get() = !dropped && label.isEmpty() && output.isNullOrEmpty() && action == KeyAction.Text
}

/**
 * Reads one HeliBoard label.
 *
 * Order matters and follows the format: a leading `\` escapes everything after
 * it, then the label and the output are split on the first unescaped `|`, and
 * only then is each half looked at. A file that wants a literal key called
 * "space" writes `\space`, and this is the only thing that stops it becoming a
 * spacebar.
 *
 * [heliboard] turns on what HeliBoard reads and FUTO's AOSP-style specs do
 * not: the toolbar keys and FlorisBoard's view names as label words
 * ([HeliBoardLabels]), the `!code/key_delete` code names, the currency slot
 * codes, the repeat code, and a `!code/` written on its own as the whole
 * label. FUTO's reader leaves it off, so its keys read exactly as before.
 */
internal fun parseForeignLabel(raw: String, heliboard: Boolean = false): ForeignLabel {
    if (raw.isEmpty()) return ForeignLabel(label = "")
    if (raw.startsWith(ESCAPE)) return ForeignLabel(label = raw.drop(1))
    val split = splitOnPipe(raw)
    // A bare `!code/-7` is a key spec with no label at all, not text to type.
    if (heliboard && split.second == null && split.first.startsWith(CODE_PREFIX)) {
        return applyOutput(ForeignLabel(label = ""), split.first, heliboard)
    }
    val left = resolveLabel(split.first, heliboard)
    val right = split.second ?: return left
    return applyOutput(left, right, heliboard)
}

/**
 * The label half joined to the output half.
 *
 * `!code/` on the right names an action or a code point and wins outright —
 * that is what `abc|!code/-10043` means. Anything else on the right is literal
 * text to commit, which is the `aa|bb` form.
 */
private fun applyOutput(label: ForeignLabel, right: String, heliboard: Boolean): ForeignLabel {
    if (!right.startsWith(CODE_PREFIX)) {
        return label.copy(output = right.takeIf { it != label.label })
    }
    val spec = right.removePrefix(CODE_PREFIX)
    val code = spec.toIntOrNull()
        // A named code (`!code/key_delete`). HeliBoard documents the form and
        // its names are a short fixed list ([HeliBoardCodeNames]); anything
        // else names a constant in some keyboard's source, and the key is
        // dropped and reported rather than guessed at.
        ?: HeliBoardCodeNames[spec]?.takeIf { heliboard }
        ?: return label.copy(dropped = true)
    if (!heliboard) {
        return when {
            code > 0 -> label.copy(
                output = String(Character.toChars(code)).takeIf { it != label.label },
                action = KeyAction.Text,
            )
            else -> when (val action = keyActionForCode(code)) {
                null -> label.copy(dropped = true)
                else -> label.copy(action = action, output = null)
            }
        }
    }
    if (code == KEY_REPEAT_CODE) return label.copy(repeat = true)
    currencyLabelForCode(code)?.let { sign ->
        return if (label.label.isEmpty()) {
            sign
        } else {
            label.copy(output = sign.label.takeIf { it != label.label }, approximate = true)
        }
    }
    val action = foreignCodeAction(code)
    return when {
        action != null -> label.copy(action = action, output = null, approximate = code in ApproximateCodes)
        code > 0 -> label.copy(
            output = String(Character.toChars(code)).takeIf { it != label.label },
            action = KeyAction.Text,
        )
        else -> label.copy(dropped = true)
    }
}

/** The label half, with every special spelling the format gives it. */
private fun resolveLabel(text: String, heliboard: Boolean): ForeignLabel {
    if (text.isEmpty()) return ForeignLabel(label = "")
    if (text.startsWith(ICON_PREFIX)) {
        // The icon names are the other keyboard's own drawable slots. Nothing
        // here maps onto them one for one, so the key keeps whatever its action
        // draws and the loss is reported instead of a wrong icon being picked.
        return ForeignLabel(label = "", restyled = true)
    }
    CurrencyLabels[text]?.let { return it }
    if (heliboard) HeliBoardLabels[text]?.let { return it }
    return SpecialLabels[text] ?: ForeignLabel(label = text)
}

/**
 * Splits at the first `|` that is not escaped.
 *
 * Written by hand rather than with a regex because the escape is a single
 * backslash and `Regex` would need it doubled twice over, once for Kotlin and
 * once for the pattern — which is exactly the kind of thing that reads as
 * correct and is not.
 */
private fun splitOnPipe(text: String): Pair<String, String?> {
    var i = 0
    val label = StringBuilder()
    while (i < text.length) {
        val ch = text[i]
        when {
            ch == ESCAPE_CHAR && i + 1 < text.length -> {
                label.append(text[i + 1])
                i += 2
            }
            ch == '|' -> return label.toString() to text.substring(i + 1)
            else -> {
                label.append(ch)
                i++
            }
        }
    }
    return label.toString() to null
}

/**
 * What a popup entry that is a marker rather than a letter asks for.
 *
 * HeliBoard spells popup *options* as entries in the popup list itself, wrapped
 * in exclamation marks. Read as letters they become keys that type
 * `!hasLabels!`, which is what they used to do here.
 */
internal data class ForeignPopupMarker(
    /** Columns the popup should lay itself out on, or 0 for no opinion. */
    val columns: Int = 0,
    /**
     * `!noPanelAutoPopupKey!`: open no popup, and let a long press type the
     * first entry straight away. That is [Key.holdAction] here.
     */
    val autoPick: Boolean = false,
)

/** Null when [text] is an ordinary letter rather than one of the markers. */
internal fun parseForeignPopupMarker(text: String): ForeignPopupMarker? {
    if (!text.startsWith("!")) return null
    val name = text.drop(1).substringBefore('!').lowercase()
    if (name.isEmpty() || !text.drop(1).contains('!')) return null
    val digits = text.substringAfterLast('!').trim().toIntOrNull() ?: 0
    return when (name) {
        "autocolumnorder", "fixedcolumnorder" -> ForeignPopupMarker(
            columns = digits.takeIf { it in AlternateColumnsRange } ?: 0,
        )
        "nopanelautopopupkey" -> ForeignPopupMarker(autoPick = true)
        // The rest are drawing options with no field here: dividers and
        // label-sized popup text. They are still markers, so they are
        // swallowed rather than typed.
        "needsdividers", "haslabels" -> ForeignPopupMarker()
        else -> null
    }
}

private const val ESCAPE = "\\"
private const val ESCAPE_CHAR = '\\'
private const val CODE_PREFIX = "!code/"
private const val ICON_PREFIX = "!icon/"

/**
 * HeliBoard's `KEY_REPEAT`, which it accepts in a popup list only: the key
 * opens no popup and repeats while held instead.
 */
internal const val KEY_REPEAT_CODE = -11000

/** Zero-width non-joiner, which the other keyboard names rather than spells. */
private const val ZWNJ = "\u200C"

/**
 * The words HeliBoard puts in a label to mean a functional key.
 *
 * Both spellings are here: the documentation writes them in italics
 * (`_delete_`), and the files write them bare. This is the table FUTO's specs
 * share, so `dpad` is dropped here; a HeliBoard file reads it, and the toolbar
 * words, through [HeliBoardLabels] first.
 */
private val SpecialLabels: Map<String, ForeignLabel> = buildMap {
    // Named `add`, not `put`: a local `put` inside `buildMap` shadows the map's
    // own and calls itself, which compiles and overflows the stack at class
    // initialisation time.
    fun add(name: String, label: ForeignLabel) {
        put(name, label)
        put("_${name}_", label)
    }
    add("alpha", ForeignLabel(label = "ABC", action = KeyAction.Letters))
    add("symbol", ForeignLabel(label = "?123", action = KeyAction.Symbols))
    // One key that steps between the two views. The symbols key here already
    // steps back, so the pair collapse onto it.
    add("symbol_alpha", ForeignLabel(label = "?123", action = KeyAction.Symbols, approximate = true))
    add("numpad", ForeignLabel(label = "123", action = KeyAction.Numpad))
    add("emoji", ForeignLabel(label = "", action = KeyAction.Emoji))
    add("language_switch", ForeignLabel(label = "", action = KeyAction.LanguageSwitch))
    add("action", ForeignLabel(label = "", action = KeyAction.Enter))
    add("delete", ForeignLabel(label = "", action = KeyAction.Delete))
    add("shift", ForeignLabel(label = "", action = KeyAction.Shift))
    add("space", ForeignLabel(label = "", action = KeyAction.Space))
    add("zwnj", ForeignLabel(label = ZWNJ))
    // The two punctuation slots. Their popups and their email/URI behaviour are
    // this keyboard's own job once the slot is tagged, which is why the role is
    // the whole mapping and no letters are invented here.
    add("period", ForeignLabel(label = ".", role = KeyRole.Period))
    add("comma", ForeignLabel(label = ",", role = KeyRole.Comma))
    add("ctrl", ForeignLabel(label = "", action = KeyAction.Mod(ModifierKey.CTRL)))
    add("alt", ForeignLabel(label = "", action = KeyAction.Mod(ModifierKey.ALT)))
    add("meta", ForeignLabel(label = "", action = KeyAction.Mod(ModifierKey.META)))
    add("fn", ForeignLabel(label = "", action = KeyAction.Fn))
    // Domain suffixes, which the other keyboard localises per language. A
    // literal ".com" is the closest thing here and says so.
    add("com", ForeignLabel(label = ".com", approximate = true))
    add("dpad", ForeignLabel(label = "", dropped = true))
}

/**
 * `$$$` and its numbered siblings.
 *
 * Over there the bare one is the *local* currency and the numbered ones are the
 * others on long press, both decided from the layout's language at draw time.
 * A converted layout has no language yet — the import asks for one afterwards —
 * so each lands on a fixed sign and the key is counted as approximated. The set
 * is the one every keyboard offers; picking it is a smaller lie than leaving a
 * key that types `$$$`.
 */
private val CurrencyLabels: Map<String, ForeignLabel> = mapOf(
    "$$$" to ForeignLabel(label = "$", longPress = listOf("€", "£", "¥", "₹"), approximate = true),
    "$$$1" to ForeignLabel(label = "€", approximate = true),
    "$$$2" to ForeignLabel(label = "£", approximate = true),
    "$$$3" to ForeignLabel(label = "¥", approximate = true),
    "$$$4" to ForeignLabel(label = "₹", approximate = true),
    "$$$5" to ForeignLabel(label = "₽", approximate = true),
)

/**
 * FlorisBoard's currency slot codes, `-801` to `-806`, which are the same six
 * signs as `$$$` and `$$$1`…`$$$5` (HeliBoard converts one to the other). Null
 * for every other code.
 */
internal fun currencyLabelForCode(code: Int): ForeignLabel? =
    CurrencySlotCodes[code]?.let { CurrencyLabels[it] }

private val CurrencySlotCodes: Map<Int, String> = mapOf(
    -801 to "$$$",
    -802 to "$$$1",
    -803 to "$$$2",
    -804 to "$$$3",
    -805 to "$$$4",
    -806 to "$$$5",
)

/**
 * The names `!code/` may give instead of a number, by the number each stands
 * for. HeliBoard's `KeyboardCodesSet` lists exactly these; the format guide's
 * own example (`a|!code/key_action_previous`) uses one. A name whose code has
 * no key here (`key_action_previous`) still drops, through the code table.
 */
private val HeliBoardCodeNames: Map<String, Int> = mapOf(
    "key_tab" to 0x09,
    "key_enter" to 0x0A,
    "key_space" to 0x20,
    "key_shift" to -11,
    "key_capslock" to -13,
    "key_switch_alpha_symbol" to -10001,
    "key_switch_alpha" to -201,
    "key_switch_symbol" to -202,
    "key_delete" to -7,
    "key_settings" to -301,
    "key_voice_input" to -233,
    "key_action_next" to -10006,
    "key_action_previous" to -10007,
    "key_shift_enter" to -10005,
    "key_language_switch" to -227,
    "key_emoji" to -212,
    "key_clipboard" to -213,
    "key_toggle_onehanded" to -10002,
    "key_start_onehanded" to -10002,
    "key_stop_onehanded" to -10002,
    "key_switch_onehanded" to -10004,
    "key_emoji_search" to -10050,
)

/**
 * The label words HeliBoard reads beyond the ones [SpecialLabels] has: its
 * toolbar keys by their lowercase names (`undo`, `left`, `copy`…, which its
 * guide says a layout may use as keys), `tab`, `esc`, `timestamp` and
 * `emoji_search`, and the FlorisBoard spellings it converts on the way in
 * (`view_symbols`, `currency_slot_1`, `half_space`…).
 *
 * Each toolbar word is read through the code HeliBoard gives that toolbar key,
 * so a word and the code it stands for can never land on different keys here.
 * Kept apart from [SpecialLabels] because FUTO's specs share that table and
 * none of these are words there.
 */
private val HeliBoardLabels: Map<String, ForeignLabel> = buildMap {
    fun add(name: String, label: ForeignLabel) {
        put(name, label)
        put("_${name}_", label)
    }
    fun code(name: String, code: Int) {
        val action = foreignCodeAction(code)
        add(
            name,
            if (action == null) {
                ForeignLabel(label = "", dropped = true)
            } else {
                ForeignLabel(label = "", action = action, approximate = code in ApproximateCodes)
            },
        )
    }
    fun alias(name: String, target: String) {
        (CurrencyLabels[target] ?: SpecialLabels[target])?.let { add(name, it) }
    }
    // The toolbar keys, by the code each one sends.
    code("voice", -233)
    code("clipboard", -213)
    code("close_history", -213)
    code("numpad", -205)
    code("dpad", -10054)
    code("undo", -131)
    code("redo", -132)
    code("settings", -301)
    code("select_all", -35)
    code("select_word", -34)
    code("copy", -31)
    code("cut", -32)
    code("paste", -33)
    code("one_handed", -10002)
    code("floating", -109)
    code("split", -113)
    code("incognito", -244)
    code("autocorrect", -245)
    code("clear_clipboard", -36)
    code("emoji", -212)
    code("left", -21)
    code("right", -22)
    code("up", -23)
    code("down", -24)
    code("word_left", -10015)
    code("word_right", -10016)
    code("page_up", -10010)
    code("page_down", -10011)
    code("full_left", -27)
    code("full_right", -28)
    code("page_start", -25)
    code("page_end", -26)
    code("background_gathering", -10052)
    // HeliBoard's own key words.
    code("tab", -10014)
    code("esc", -10017)
    code("timestamp", -10043)
    code("emoji_search", -10050)
    // FlorisBoard's names, as HeliBoard converts them.
    alias("view_characters", "alpha")
    alias("view_symbols", "symbol")
    alias("view_numeric_advanced", "numpad")
    alias("view_phone", "alpha")
    alias("view_phone2", "symbol")
    alias("ime_ui_mode_text", "alpha")
    alias("ime_ui_mode_media", "emoji")
    code("ime_ui_mode_clipboard", -213)
    alias("enter", "action")
    alias("half_space", "zwnj")
    alias("currency_slot_1", "$$$")
    alias("currency_slot_2", "$$$1")
    alias("currency_slot_3", "$$$2")
    alias("currency_slot_4", "$$$3")
    alias("currency_slot_5", "$$$4")
    alias("currency_slot_6", "$$$5")
}
