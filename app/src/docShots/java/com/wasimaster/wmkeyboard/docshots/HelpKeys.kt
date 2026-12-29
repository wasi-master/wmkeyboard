package com.wasimaster.wmkeyboard.docshots

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.performSemanticsAction
import com.wasimaster.wmkeyboard.core.layout.AssetLayouts
import com.wasimaster.wmkeyboard.core.layout.BuiltInLayouts
import com.wasimaster.wmkeyboard.core.layout.FlickDirection
import com.wasimaster.wmkeyboard.core.layout.HoldActionsKey
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.layout.KeyAlternate
import com.wasimaster.wmkeyboard.core.layout.WebCommaKey
import com.wasimaster.wmkeyboard.core.script.NumeralCommitScope
import com.wasimaster.wmkeyboard.core.script.NumeralSystem
import com.wasimaster.wmkeyboard.core.settings.ArrowKey
import com.wasimaster.wmkeyboard.core.settings.BarRow
import com.wasimaster.wmkeyboard.core.settings.EmojiBarMode
import com.wasimaster.wmkeyboard.core.settings.KeyboardMode
import com.wasimaster.wmkeyboard.core.settings.ModeEnterAction
import com.wasimaster.wmkeyboard.core.settings.ModeField
import com.wasimaster.wmkeyboard.core.settings.ModeStartOn
import com.wasimaster.wmkeyboard.core.settings.OneHandedMode
import com.wasimaster.wmkeyboard.core.settings.RecentWordPlacement
import com.wasimaster.wmkeyboard.core.settings.SettingsDepth
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.settings.SymbolRowScroll
import com.wasimaster.wmkeyboard.core.settings.TextEditAction
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.core.settings.toolKeysOf
import com.wasimaster.wmkeyboard.core.snippets.SnippetStore
import com.wasimaster.wmkeyboard.core.tools.BuiltInSymbolSets
import com.wasimaster.wmkeyboard.core.tools.SymbolSet
import com.wasimaster.wmkeyboard.ime.PanelMode
import java.io.File

// ---------------------------------------------------------------- modes

/** Modes on, with one bound to plain text fields that [change] fills in. */
private suspend fun Seed.keysMode(change: KeyboardMode.() -> KeyboardMode) {
    repo.setModesEnabled(true)
    repo.upsertKeyboardMode(
        KeyboardMode(id = "mode_help", name = "Help", fieldKinds = listOf(ModeField.TEXT), priority = 9).change(),
    )
}

/** A keyboard whose mode is filled in by [change], over [base]. */
private fun keysInMode(base: KbShot = KbShot(""), change: KeyboardMode.() -> KeyboardMode) =
    base.seededWith { keysMode(change) }

/** The mode's Off beside its On. */
private fun keysModeToggle(
    key: String,
    base: KbShot = KbShot(""),
    crop: HelpCrop = HelpCrop.DIFF,
    aboveDp: Int = 0,
    set: KeyboardMode.(Boolean) -> KeyboardMode,
) = compare(
    key, base, off = { keysMode { set(false) } }, on = { keysMode { set(true) } }, crop = crop, aboveDp = aboveDp,
)

private fun Seed.keysSnippet(trigger: String, text: String) {
    val file = File(context.filesDir, "snippets/snippets.json")
    file.delete()
    file.parentFile?.mkdirs()
    val store = SnippetStore(file)
    store.add(text, text, trigger = trigger)
    store.save()
}

// ---------------------------------------------------------------- rows

private val keysThreeRows: suspend Seed.() -> Unit = {
    repo.setEmojiBarMode(EmojiBarMode.ALWAYS)
    repo.setSymbolRowEnabled(true)
}

/** A symbol row showing only a set of the user's own. */
private suspend fun Seed.keysSymbolSet(set: SymbolSet) {
    repo.setSymbolRowEnabled(true)
    repo.upsertSymbolSet(set)
    repo.setSymbolRowSetIds(listOf(set.id))
}

private val keysGreek = SymbolSet(
    "set_help_greek", "Greek",
    "α β γ δ ε ζ η θ ι κ λ μ ν ξ ο π ρ σ τ υ φ χ ψ ω Γ Δ Θ Λ Ξ Π Σ Φ Ψ Ω ∞ ≈ ≠ ≤ ≥ ±".split(" "),
)

private val keysRowShots: List<HelpShot> = listOf(
    gallery(
        "rows_row_order_title",
        "=Rows over the keys" to KbShot("", seed = keysThreeRows),
        "=Symbols under the keys" to KbShot("", seed = {
            keysThreeRows()
            repo.setBarOrder(
                listOf(
                    BarRow.STICKERS, BarRow.EMOJI, BarRow.TOOLS, BarRow.MACROS, BarRow.CLIP_WRITE, BarRow.RECENT,
                    BarRow.TOPBAR, BarRow.SECOND_TOOLBAR, BarRow.DICTIONARY, BarRow.FANCY, BarRow.KEYBOARD, BarRow.SYMBOL,
                ),
            )
        }),
    ),
    still("rows_symbol_sets_title", docs("typing/symbol-row-picker"), aboveDp = 84),
    still(
        "rows_symbol_set_popups_title",
        KbShot("", seed = {
            keysSymbolSet(
                SymbolSet(
                    "set_help_popups", "Mine", listOf("α", "β", "→", "±", "°", "½", "™"),
                    popups = mapOf("→" to listOf("←", "↑", "↓", "↔"), "½" to listOf("⅓", "¼", "¾")),
                ),
            )
        }, steps = { keysHold("→") }),
        aboveDp = 96,
    ),
    toggle("rows_fancy_title", crop = HelpCrop.KEYBOARD) { on -> if (on) keysFancy() },
    toggle(
        "rows_recent_stack_plain_first_title",
        KbShot("", seed = {
            repo.setRecentWordBar(true)
            repo.setRecentWordPlacement(RecentWordPlacement.STACKED)
            // Or the tools have the row while the field is empty, and the first suggestions are not drawn at all.
            repo.setSuggestionsFirst(true)
        }, steps = {
            pause(1500)
            typingEcho()
            pause(1000)
            typingState { if (it.suggestions.size < 3) it.copy(suggestions = listOf("I", "The", "How")) else it }
        }),
        crop = HelpCrop.KEYBOARD,
    ) { setRecentStackPlainFirst(it) },
    gallery(
        "rows_symbol_row_scroll_title",
        "rows_symbol_row_scroll_together_label" to keysScrolled(SymbolRowScroll.TOGETHER),
        "rows_symbol_row_scroll_separate_label" to keysScrolled(SymbolRowScroll.SEPARATE),
        crop = HelpCrop.DIFF,
    ),
    compare(
        "rows_app_room_title", KbShot("", mode = "blank", seed = { keysThreeRows(); repo.setArrowRow(true) }),
        off = { repo.setAppRoomPercent(0) }, on = { repo.setAppRoomPercent(60) },
        crop = HelpCrop.SCREEN, labels = "common_off" to "=60%",
    ),
    toggle(
        "rows_app_room_needed_title",
        KbShot("", seed = { keysThreeRows(); repo.setArrowRow(true); repo.setAppRoomPercent(60) }),
        crop = HelpCrop.KEYBOARD,
    ) { setAppRoomWhenNeeded(it) },
    compare(
        "layout_arrow_row_height_title", KbShot("", seed = { repo.setArrowRow(true) }),
        off = { repo.setArrowRowHeightDp(28) }, on = { repo.setArrowRowHeightDp(60) },
        crop = HelpCrop.KEYBOARD, labels = "=28 dp" to "=60 dp",
    ),
    gallery(
        "layout_arrow_row_order_title",
        "=← ↑ ↓ →" to KbShot("", seed = { repo.setArrowRow(true) }),
        "=← ↓ ↑ →" to KbShot("", seed = {
            repo.setArrowRow(true)
            repo.setArrowRowOrder(listOf(ArrowKey.LEFT, ArrowKey.DOWN, ArrowKey.UP, ArrowKey.RIGHT))
        }),
        "=↑ ↓ ← →" to KbShot("", seed = {
            repo.setArrowRow(true)
            repo.setArrowRowOrder(listOf(ArrowKey.UP, ArrowKey.DOWN, ArrowKey.LEFT, ArrowKey.RIGHT))
        }),
        crop = HelpCrop.DIFF,
    ),
)

/** The Fancy text layout beside QWERTY, showing: what the switch on the Rows screen does. */
private suspend fun SettingsRepository.keysFancy() {
    setEnabledLayoutIds(listOf(BuiltInLayouts.QWERTY_ID, AssetLayouts.FANCY_ID))
    setActiveLayoutId(AssetLayouts.FANCY_ID)
}

/** Two lines of Greek, the first one pulled to the left. */
private fun keysScrolled(scroll: SymbolRowScroll) = KbShot("", seed = {
    keysSymbolSet(keysGreek)
    repo.setSymbolRowLines(2)
    repo.setSymbolRowScroll(scroll)
}, steps = { keysSlide("η", -300f, 0f) })

// ---------------------------------------------------------------- spaces and address bars

private val keysTypingShots: List<HelpShot> = listOf(
    toggle(
        "typing_address_bar_dot_joins_title",
        KbShot("", kind = "uri", steps = { type("chrome web store.") }),
        crop = HelpCrop.TEXT,
    ) { setAddressBarDotJoins(it) },
    toggle(
        "typing_next_key_space_title",
        typed {
            type("repor")
            service.onSuggestionTapped("report")
            settle()
            type("(")
            typingEcho()
            type("2)")
        },
        crop = HelpCrop.TEXT,
    ) { setSpaceWaitsForNextKey(it) },
    toggle(
        "typing_space_before_paste_title",
        typed {
            type("meet")
            copy("tomorrow")
            panel(PanelMode.CLIPBOARD)
            tap("tomorrow")
        },
        crop = HelpCrop.TEXT,
    ) { setSpaceBeforePaste(it) },
)

// ---------------------------------------------------------------- what a mode changes

private val keysModeShots: List<HelpShot> = listOf(
    compare(
        "modes_changes_group_title",
        off = { keysMode { copy(enabled = false) } },
        on = {
            keysMode {
                copy(
                    emojiBarMode = EmojiBarMode.ALWAYS,
                    symbolRowEnabled = true,
                    toolbarTools = toolKeysOf(ToolbarTool.CALCULATOR, ToolbarTool.TRANSLATE, ToolbarTool.CLIPBOARD),
                    enterAction = ModeEnterAction.SEND.id,
                )
            }
        },
        crop = HelpCrop.KEYBOARD, labels = "=Without the mode" to "=With the mode",
    ),
    toggle("modes_enabled_title", KbShot("", kind = "email"), crop = HelpCrop.KEYBOARD) { setModesEnabled(it) },
    keysModeToggle("modes_use_title", crop = HelpCrop.KEYBOARD) {
        copy(enabled = it, symbolRowEnabled = true, keyHeightPercent = 90)
    },
    keysModeToggle("modes_commit_as_typed_title", typed { type("git status") }, crop = HelpCrop.TEXT) { copy(commitAsTyped = it) },
    keysModeToggle("modes_incognito_title", crop = HelpCrop.KEYBOARD) { copy(incognito = it) },
    gallery(
        "modes_enter_newline_title",
        "modes_enter_newline_label" to keysInMode { copy(enterNewline = true) },
        "modes_enter_send_label" to keysInMode { copy(enterAction = ModeEnterAction.SEND.id) },
        "modes_enter_search_label" to keysInMode { copy(enterAction = ModeEnterAction.SEARCH.id) },
        "modes_enter_done_label" to keysInMode { copy(enterAction = ModeEnterAction.DONE.id) },
        crop = HelpCrop.DIFF,
    ),
    keysModeToggle("modes_number_row_title", crop = HelpCrop.KEYBOARD) { copy(numberRow = it) },
    gallery(
        "modes_one_handed_override_title",
        "common_off" to keysInMode { copy(oneHandedOverride = OneHandedMode.OFF) },
        "modes_one_handed_left" to keysInMode { copy(oneHandedOverride = OneHandedMode.LEFT) },
        "modes_one_handed_right" to keysInMode { copy(oneHandedOverride = OneHandedMode.RIGHT) },
    ),
    compare(
        "modes_snippets_title", KbShot("", seed = { keysSnippet("brb", "be right back") }, steps = { type("ok brb ") }),
        off = { keysMode { copy(snippets = false) } }, on = { keysMode { copy(snippets = null) } },
        crop = HelpCrop.TEXT, labels = "common_off" to "modes_inherit_label",
    ),
    compare(
        "modes_key_height_title",
        off = { keysMode { copy(keyHeightPercent = 80) } }, on = { keysMode { copy(keyHeightPercent = 120) } },
        crop = HelpCrop.KEYBOARD, labels = "=80%" to "=120%",
    ),
    keysModeToggle("modes_key_preview_title", typed { press("g") }, crop = HelpCrop.KEYBOARD, aboveDp = 72) { copy(keyPreview = it) },
    compare(
        "modes_long_press_title", typed { press("e", 340) },
        off = { keysMode { copy(longPressDelayMs = 150) } }, on = { keysMode { copy(longPressDelayMs = 500) } },
        crop = HelpCrop.KEYBOARD, labels = "=150 ms" to "=500 ms", aboveDp = 140,
    ),
    keysModeToggle("modes_clipboard_chip_title", typed { copy("Meet at noon by the main gate") }) { copy(clipboardChip = it) },
    keysModeToggle("modes_key_swipes_title", KbShot("", seed = { keysArms() }), crop = HelpCrop.KEYBOARD) { copy(keySwipes = it) },
    gallery(
        "modes_field_types_title",
        "=Text field" to KbShot("", seed = { keysEmailMode() }),
        "=Email field" to KbShot("", kind = "email", seed = { keysEmailMode() }),
    ),
    gallery(
        "modes_priority_title",
        "modes_priority_low" to KbShot("", seed = { keysTwoModes(-1) }),
        "modes_priority_high" to KbShot("", seed = { keysTwoModes(1) }),
    ),
    gallery(
        "modes_one_handed_title",
        "=Full width" to KbShot("", mode = "blank", seed = { keysMode { copy(oneHanded = true, emojiBarMode = EmojiBarMode.ALWAYS) } }),
        "=One-handed" to KbShot("", mode = "blank", seed = {
            keysMode { copy(oneHanded = true, emojiBarMode = EmojiBarMode.ALWAYS) }
            repo.setOneHandedMode(OneHandedMode.RIGHT)
        }),
    ),
    gallery(
        "modes_field_empty_title",
        "modes_field_empty_on" to KbShot("", seed = { keysMode { copy(fieldEmpty = true, emojiBarMode = EmojiBarMode.ALWAYS) } }),
        "modes_field_empty_off" to KbShot("", text = "Hi there", seed = {
            keysMode { copy(fieldEmpty = true, emojiBarMode = EmojiBarMode.ALWAYS) }
        }),
        crop = HelpCrop.SCREEN,
    ),
)

/**
 * [text], ending in a mark, typed and answered by the field as an app does.
 * The field here can leave the caret in front of the mark, so the answer puts
 * it behind everything typed so far.
 */
private fun KbSteps.keysMark(text: String) {
    type(text)
    glideCaretToEnd()
}

/** Five keys with something of their own on a swipe up and to the right. */
private suspend fun Seed.keysArms() {
    repo.setKeySwipesOn(true)
    for ((letter, arm) in listOf("e" to "€", "t" to "™", "i" to "!", "s" to "§", "c" to "©")) {
        repo.setKeySwipe(letter, FlickDirection.UP_RIGHT, KeyAlternate(KeyAction.Text, label = arm))
    }
}

/** One mode, for email fields only, with a symbol row of email marks. */
private suspend fun Seed.keysEmailMode() =
    keysMode { copy(fieldKinds = listOf(ModeField.EMAIL), symbolRowEnabled = true, symbolSetIds = listOf(BuiltInSymbolSets.EMAIL_ID)) }

/** Two modes for the same field: one with a symbol row, and at [priority] one with an emoji row. */
private suspend fun Seed.keysTwoModes(priority: Int) {
    keysMode { copy(priority = priority, emojiBarMode = EmojiBarMode.ALWAYS, symbolRowEnabled = false) }
    repo.upsertKeyboardMode(
        KeyboardMode(id = "mode_help_other", name = "Other", fieldKinds = listOf(ModeField.TEXT), symbolRowEnabled = true),
    )
}

private val keysModeShots2: List<HelpShot> = listOf(
    gallery(
        "modes_emoji_row_title",
        "common_off" to keysInMode { copy(emojiBarMode = EmojiBarMode.OFF) },
        "modes_emoji_row_button_label" to keysInMode { copy(emojiBarMode = EmojiBarMode.BUTTON) },
        "modes_emoji_row_row_label" to keysInMode { copy(emojiBarMode = EmojiBarMode.ALWAYS) },
    ),
    keysModeToggle("modes_symbol_row_title", crop = HelpCrop.KEYBOARD) { copy(symbolRowEnabled = it) },
    keysModeToggle("modes_autocorrect_title", typed { type("teh cat ") }, crop = HelpCrop.TEXT) { copy(autocorrect = it) },
    keysModeToggle(
        "modes_autocapitalize_title",
        // The sentence ends while the mode is on: a capital already waiting when the field opened is typed either way.
        KbShot("", text = "Dinner is at eight", seed = { repo.setAutoCapitalizeAnyField(true) }, steps = {
            typingCaret(18)
            // A mark lands behind the caret, and what follows it would be typed in front.
            type(".")
            glideCaretToEnd()
            type(" ")
            glideCaretToEnd()
            type("see you soon")
        }),
        crop = HelpCrop.TEXT,
    ) { copy(autoCapitalize = it) },
    keysModeToggle("modes_suggestions_title", typed { type("hel"); pause(1500) }) { copy(suggestions = it) },
    keysModeToggle(
        "modes_autospace_title",
        KbShot("", seed = { repo.setAutoSpaceAfterPunctuation(true) }, steps = {
            pause(1500)
            keysMark("yes,")
            keysMark("no,")
            type("maybe")
            settle()
        }),
        crop = HelpCrop.TEXT,
    ) { copy(autoSpace = it) },
    keysModeToggle(
        "modes_glide_title",
        // Without the picker of close words, which ends the stroke when it opens.
        KbShot("", seed = {
            repo.setGestureTyping(true)
            repo.setGestureAmbiguityPicker(false)
            repo.setGesturePostTypeCooldownMs(0)
            repo.setGestureTrailDurationMs(900)
        }, steps = { glideStroke("hello", lift = false) }),
        crop = HelpCrop.KEYBOARD,
    ) { copy(glide = it) },
    gallery(
        "modes_layout_title",
        "modes_inherit_label" to keysInMode { copy(layoutId = null) },
        "=AZERTY" to KbShot("", seed = {
            repo.setEnabledLayoutIds(listOf(BuiltInLayouts.QWERTY_ID, BuiltInLayouts.AZERTY_ID))
            repo.setActiveLayoutId(BuiltInLayouts.QWERTY_ID)
            keysMode { copy(layoutId = BuiltInLayouts.AZERTY_ID) }
        }),
    ),
    gallery(
        "modes_start_on_title",
        "modes_start_on_letters" to keysInMode { copy(startOn = null) },
        "modes_start_on_symbols" to keysInMode { copy(startOn = ModeStartOn.SYMBOLS) },
        "modes_start_on_number_pad" to keysInMode { copy(startOn = ModeStartOn.NUMBER_PAD) },
    ),
    compare(
        "modes_pinned_tools_title",
        KbShot("", seed = { repo.setToolbarTools(toolKeysOf(ToolbarTool.CLIPBOARD, ToolbarTool.SETTINGS)) }),
        off = { keysMode { copy(toolbarTools = null) } },
        on = { keysMode { copy(toolbarTools = toolKeysOf(ToolbarTool.CALCULATOR, ToolbarTool.UNIT_CONVERT, ToolbarTool.CURRENCY)) } },
    ),
    gallery(
        "modes_pinned_behaviour_title",
        "modes_pinned_behaviour_append_label" to keysPinned(append = true),
        "modes_pinned_behaviour_replace_label" to keysPinned(append = false),
        crop = HelpCrop.DIFF,
    ),
    compare(
        "modes_toolbox_order_title", typed { panel(PanelMode.TOOLBOX) },
        off = { keysMode { copy(toolboxOrder = null) } },
        on = {
            keysMode {
                copy(
                    toolboxOrder = toolKeysOf(
                        ToolbarTool.CALCULATOR, ToolbarTool.UNIT_CONVERT, ToolbarTool.CURRENCY, ToolbarTool.QR_GEN,
                    ),
                )
            }
        },
        crop = HelpCrop.KEYBOARD,
    ),
    compare(
        "modes_symbol_sets_title",
        off = { keysMode { copy(symbolRowEnabled = true, symbolSetIds = null) } },
        on = { keysMode { copy(symbolRowEnabled = true, symbolSetIds = listOf(BuiltInSymbolSets.MATH_ID)) } },
    ),
)

/** Two tools the user pinned, and a mode with two of its own. */
private fun keysPinned(append: Boolean) = KbShot("", seed = {
    repo.setToolbarTools(toolKeysOf(ToolbarTool.CLIPBOARD, ToolbarTool.SETTINGS))
    keysMode { copy(toolbarTools = toolKeysOf(ToolbarTool.CALCULATOR, ToolbarTool.CURRENCY), toolbarToolsAppend = append) }
})

// ---------------------------------------------------------------- symbols pages, bottom row and sizes

private val keysPageShots: List<HelpShot> = listOf(
    toggle(
        "layout_letters_rows_title",
        KbShot("", seed = { keysWithExtra(Key("★", longPress = listOf("☆"))) }, steps = { keysSymbols() }),
        crop = HelpCrop.KEYBOARD,
    ) { setLettersRowsOnSymbols(it) },
    compare(
        "layout_symbols_return_chars_title",
        KbShot("", seed = { repo.setSymbolsReturnToLetters(true) }, steps = { keysSymbols(); type("5%") }),
        off = { repo.setSymbolsReturnChars(".,?!") }, on = { repo.setSymbolsReturnChars("%") },
        crop = HelpCrop.SCREEN, labels = "=. , ? !" to "=%",
    ),
    toggle(
        "layout_symbols_return_send_title",
        KbShot("", action = "send", steps = { type("ok"); keysSymbols(); type("\n") }),
        crop = HelpCrop.KEYBOARD,
    ) { setSymbolsReturnOnSend(it) },
    toggle(
        "layout_symbols_return_newline_title",
        KbShot("", kind = "multiline", steps = { type("ok"); keysSymbols(); type("\n") }),
        crop = HelpCrop.KEYBOARD,
    ) { setSymbolsReturnOnNewline(it) },
    toggle(
        "layout_rtl_brackets_as_written_title",
        // Arabic on both sides: a bracket at the end of the line is not mirrored in an app written left to right.
        KbShot("", seed = { layout(BuiltInLayouts.ARABIC_ID) }, steps = { type("مرحبا (سلام") }),
        crop = HelpCrop.TEXT,
    ) { setRtlBracketsAsWritten(it) },
    gallery(
        "layout_numeral_scope_title",
        "core_lang_numeral_scope_text_fields" to keysBengaliDigits(NumeralCommitScope.TEXT_ONLY),
        "core_lang_numeral_scope_display_only" to keysBengaliDigits(NumeralCommitScope.DISPLAY_ONLY),
        crop = HelpCrop.TEXT,
    ),
    compare(
        "layout_numerals_title", KbShot("", seed = { layout(BuiltInLayouts.PROBHAT_ID); repo.setNumberRow(true) }),
        off = { repo.setNumeralSystemForLanguage("bn", NumeralSystem.LATIN) },
        on = { repo.setNumeralSystemForLanguage("bn", NumeralSystem.BENGALI) },
        labels = "=0-9" to "=০-৯",
    ),
    gallery(
        "layout_hold_actions_key_title",
        "layout_hold_actions_key_enter" to keysHoldActions(HoldActionsKey.ENTER, "Enter", "New line", "Done", "⏎"),
        "layout_hold_actions_key_comma" to keysHoldActions(HoldActionsKey.COMMA, "Comma", ","),
        "layout_hold_actions_key_globe" to keysHoldActions(HoldActionsKey.GLOBE, "Switch language", "🌐"),
        aboveDp = 40,
    ),
    gallery(
        "layout_web_comma_title",
        "layout_web_comma_comma" to KbShot("", kind = "uri", seed = { repo.setWebCommaKey(WebCommaKey.COMMA) }),
        "layout_web_comma_slash" to KbShot("", kind = "uri", seed = { repo.setWebCommaKey(WebCommaKey.SLASH) }),
        "layout_web_comma_dot_com" to KbShot("", kind = "uri", seed = { repo.setWebCommaKey(WebCommaKey.DOT_COM) }),
        crop = HelpCrop.DIFF,
    ),
    toggle(
        "layout_side_padding_letters_title",
        KbShot("", mode = "blank", seed = {
            repo.setSidePadLeftScale(0.1f)
            repo.setSidePadRightScale(0.1f)
        }),
        crop = HelpCrop.KEYBOARD,
    ) { setSidePadLettersOnly(it) },
    compare(
        "layout_key_spacing_columns_title", off = { repo.setKeyGapColumnScale(0f) }, on = { repo.setKeyGapColumnScale(2f) },
        crop = HelpCrop.KEYBOARD, labels = "=0%" to "=200%",
    ),
    compare(
        "layout_key_spacing_rows_title", off = { repo.setKeyGapRowScale(0f) }, on = { repo.setKeyGapRowScale(2f) },
        crop = HelpCrop.KEYBOARD, labels = "=0%" to "=200%",
    ),
    toggle("layout_fill_rows_title", crop = HelpCrop.KEYBOARD) { setFillRows(it) },
    compare(
        "layout_size_position_title", KbShot("", mode = "blank"),
        off = {},
        on = {
            repo.setKeyHeightDp(42)
            repo.setKeyboardWidthPercent(85)
            repo.setBottomPaddingDp(32)
        },
        crop = HelpCrop.KEYBOARD, labels = "=As it comes" to "=Smaller and higher",
    ),
)

/** A date typed on a Bengali layout that draws its own digits, written the way [scope] says. */
private fun keysBengaliDigits(scope: NumeralCommitScope) = KbShot("", seed = {
    layout(BuiltInLayouts.PROBHAT_ID)
    repo.setNumeralSystemForLanguage("bn", NumeralSystem.BENGALI)
    repo.setNumeralCommitScope(scope)
}, steps = { type("21/02/2026") })

/** Three actions of the user's own on [key], which is held under one of [names]. */
private fun keysHoldActions(key: HoldActionsKey, vararg names: String) = KbShot("", seed = {
    repo.setEnabledLayoutIds(listOf(BuiltInLayouts.QWERTY_ID, BuiltInLayouts.FRENCH_ID))
    repo.setHoldActionsKey(key)
    // As it ships the emoji key stands where the globe would.
    if (key == HoldActionsKey.GLOBE) repo.setGlobeAsEmoji(false)
    repo.setHoldActions(
        listOf(
            KeyAlternate(KeyAction.Edit(TextEditAction.SELECT_ALL), label = "All"),
            KeyAlternate(KeyAction.Edit(TextEditAction.PASTE), label = "Paste"),
            KeyAlternate(KeyAction.Emoji),
        ),
    )
}, steps = { keysHold(*names) })

/** Help pictures for key presses, rows, layouts and modes: on the keyboard. */
internal val HELP_KEYS: List<HelpShot> = keysRowShots + keysTypingShots + keysModeShots + keysModeShots2 +
    keysPageShots + HELP_KEYS_2

private val keysEverything: suspend Seed.() -> Unit = { repo.setSettingsDepth(SettingsDepth.EVERYTHING) }

/** Scrolls to the row titled [title] and on past it, clear of the round button over the foot of the list. */
private fun Steps.keysClearRow(title: String) {
    scrollTo(title)
    val list = rule.onAllNodes(hasScrollAction()).fetchSemanticsNodes().maxBy { it.size.height }
    rule.onNode(SemanticsMatcher("the list of settings") { it.id == list.id })
        .performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 330f) }
    settle()
}

/** The layout editor on QWERTY before and after the switch titled [row] is turned on: the preview stays up over the list. */
private fun keysEditorPreview(key: String, row: String, seed: suspend Seed.() -> Unit = keysEverything) = HelpScreen(
    key, HelpShot.COMPARE,
    listOf(
        HelpScreenFrame("common_off", "keymap_edit/builtin_qwerty", seed, steps = { keysClearRow(row) }),
        // The row's words take no press, only its switch.
        HelpScreenFrame("common_on", "keymap_edit/builtin_qwerty", seed, steps = {
            keysClearRow(row)
            siteSwitch(row)
        }),
    ),
    HelpCrop.SCREEN,
)

/** Help pictures for key presses, rows, layouts and modes: in the settings app. */
internal val SCREENS_KEYS: List<HelpScreen> = listOf(
    keysEditorPreview("layout_editor_show_shift_title", "Show the shift plane"),
    keysEditorPreview("layout_editor_actual_size_title", "Preview at your key height") {
        keysEverything()
        repo.setKeyHeightDp(76)
    },
    screenStill("panel_layouts_title", "panel_edit/CLIPBOARD"),
    screenStill("layout_per_screen_title", "layout/size/landscape"),
)
