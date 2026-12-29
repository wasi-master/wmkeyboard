package com.wasimaster.wmkeyboard.docshots

import android.text.InputType
import android.view.KeyEvent
import com.wasimaster.wmkeyboard.core.clipboard.ClipCopyRule
import com.wasimaster.wmkeyboard.core.clipboard.CopyTidy
import com.wasimaster.wmkeyboard.core.prediction.AppNextWords
import com.wasimaster.wmkeyboard.core.prediction.CorrectionMemory
import com.wasimaster.wmkeyboard.core.prediction.CorrectionStats
import com.wasimaster.wmkeyboard.core.prediction.CustomDictionaries
import com.wasimaster.wmkeyboard.core.prediction.TypedEmails
import com.wasimaster.wmkeyboard.core.prediction.TypedNumbers
import com.wasimaster.wmkeyboard.core.prediction.WordRanks
import com.wasimaster.wmkeyboard.core.settings.APP_NEXT_WORDS_FILE
import com.wasimaster.wmkeyboard.core.settings.AutomationPermission
import com.wasimaster.wmkeyboard.core.settings.BlacklistScope
import com.wasimaster.wmkeyboard.core.settings.FunctionKeyToolbarMode
import com.wasimaster.wmkeyboard.core.settings.LEARNED_CORRECTIONS_FILE
import com.wasimaster.wmkeyboard.core.settings.SettingsDepth
import com.wasimaster.wmkeyboard.core.settings.SuggestionHotkeyMode
import com.wasimaster.wmkeyboard.core.settings.SuggestionOverflow
import com.wasimaster.wmkeyboard.core.settings.TYPED_EMAILS_FILE
import com.wasimaster.wmkeyboard.core.settings.TYPED_NUMBERS_FILE
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.core.snippets.MultiExpand
import com.wasimaster.wmkeyboard.core.snippets.MultiExpandMode
import com.wasimaster.wmkeyboard.core.snippets.Snippet
import com.wasimaster.wmkeyboard.core.snippets.SnippetValues
import com.wasimaster.wmkeyboard.core.ui.LongWordFit
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.ime.PanelMode
import java.io.File

// ---------------------------------------------------------------- Suggestions

/** "birthday" typed and the grid of more suggestions pulled down, where the settings allow it. */
private val typingPages = typed {
    type("birthday")
    pause(1500)
    settle()
    if (service.uiState.value.settings.suggestionStrip.swipeForMore) {
        service.onSuggestionPagesToggle(true)
        // The emoji index is built off the main thread the first time.
        pause(1500)
        settle()
    }
}.seededWith {
    // The grid opens only when there are more words than the strip has room for.
    repo.setSuggestionSlotCount(2)
    lexicon("birthdays" to 300, "birthday's" to 200)
}

/** "hel" typed and the popup of more words open over the strip, where the settings allow it. */
private val typingMoreWords = typed {
    type("hel")
    pause(1500)
    settle()
    if (service.uiState.value.settings.suggestionStrip.swipeUpForMore) {
        service.onMoreSuggestionsPopup(true)
        settle()
    }
}

/** A downloaded dictionary for [langId]. */
internal fun Seed.typingDictionary(langId: String, vararg words: Pair<String, Int>) {
    val trie = com.wasimaster.wmkeyboard.core.prediction.PackedTrie.of(words.toList())
    val file = com.wasimaster.wmkeyboard.core.dictionaries.DictionaryStore.downloadedFile(context.filesDir, langId)
    file.parentFile?.mkdirs()
    file.outputStream().use { com.wasimaster.wmkeyboard.core.prediction.PackedTrieCodec.write(trie, it) }
}

/** An empty file at [path] under the app's own files, for a store to be built on. */
private fun Seed.typingStoreFile(path: String): File {
    val file = File(context.filesDir, path)
    file.delete()
    file.parentFile?.mkdirs()
    return file
}

private val TYPING_SUGGESTIONS_WORDS: List<HelpShot> = listOf(
    toggle(
        "typing_app_next_words_title",
        typed {
            pause(1500)
            // The words of an app are handed over as its field opens, which was before the dictionary was in.
            val info = requireNotNull(service.currentInputEditorInfo)
            service.onStartInput(info, false)
            service.onStartInputView(info, false)
            pause(1500)
            type("good ")
            typingEcho()
            pause(1500)
            settle()
        }.seededWith {
            val words = AppNextWords(typingStoreFile(APP_NEXT_WORDS_FILE))
            repeat(4) { words.record("com.example.messages", "good", "game") }
            words.save()
        },
    ) { setNextWordsByApp(it) },
    toggle(
        "typing_rtl_words_from_right_title",
        typed { type("\u0645\u0631"); pause(1500); settle() }.seededWith {
            layout("builtin_arabic")
            typingDictionary(
                "ar",
                "\u0645\u0631\u062D\u0628\u0627" to 250, "\u0645\u0631\u0629" to 240,
                "\u0645\u0631\u0643\u0632" to 220, "\u0645\u0631\u0636" to 200,
            )
            // The best word first, not in the middle, and the buttons free to change sides with it.
            repo.setSuggestionPrimaryCenter(false)
            repo.setReverseToolbarForRtl(true)
        },
        crop = HelpCrop.KEYBOARD,
    ) { setRtlWordsFromRight(it) },
    toggle("typing_suggestion_pages_title", typingPages, crop = HelpCrop.KEYBOARD) { setSuggestionsSwipeForMore(it) },
    toggle(
        "typing_suggestion_pages_emoji_title", typingPages.seededWith { repo.setSuggestionsSwipeForMore(true) },
        crop = HelpCrop.KEYBOARD,
    ) { setSuggestionPagesEmoji(it) },
    toggle(
        "typing_suggestion_pages_fancy_title",
        typingPages.seededWith {
            repo.setSuggestionsSwipeForMore(true)
            repo.setSuggestionPagesEmoji(false)
            repo.setToolEnabled(ToolbarTool.FANCY, true)
        },
        crop = HelpCrop.KEYBOARD,
    ) { setSuggestionPagesFancy(it) },
    toggle("typing_suggestion_swipe_up_title", typingMoreWords, crop = HelpCrop.KEYBOARD, aboveDp = 200) { setSuggestionsSwipeUpForMore(it) },
    toggle(
        "typing_suggestion_expanded_grid_title", typingMoreWords.seededWith { repo.setSuggestionsSwipeUpForMore(true) },
        crop = HelpCrop.KEYBOARD, aboveDp = 200,
    ) { setSuggestionsExpandedGrid(it) },
    // Three plain words fill the strip either way: an emoji is what pushes them about.
    toggle("typing_suggestion_fixed_slots_title", typed { type("birthday"); pause(1500); settle() }) { setSuggestionFixedSlots(it) },
    toggle(
        "typing_number_prediction_title",
        // Pressed for real: the figure comes from the hint in each key's corner.
        typed { tap("t"); tap("r"); tap("y"); pause(1500); settle() }.seededWith { repo.setNumberRow(false) },
        crop = HelpCrop.KEYBOARD,
    ) { setNumberPrediction(it) },
    toggle(
        "typing_suggestion_more_arrow_title",
        typed { type("hel"); pause(1500); settle() }.seededWith { repo.setSuggestionScrollable(true) },
    ) { setSuggestionMoreArrow(it) },
    compare(
        "typing_learn_threshold_title",
        typed { pause(1500); type("wprld ") }.seededWith { typingPlainRule(); lexicon("wprld" to 1) },
        off = { repo.setLearnedWordMinCount(1) }, on = { repo.setLearnedWordMinCount(3) },
        crop = HelpCrop.TEXT, labels = "=1" to "=3",
    ),
    compare(
        "typing_new_word_sightings_title",
        typed {
            pause(1500)
            type("zelkodyne is here now ")
            // A word is learned as its field is left, so the field starts over before it is typed again.
            val info = requireNotNull(service.currentInputEditorInfo)
            service.onStartInput(info, false)
            service.onStartInputView(info, false)
            pause(1500)
            typingEcho()
            type("zelkod")
            pause(1500)
            settle()
        }.seededWith { repo.setAutocorrect(false) },
        off = { repo.setNewWordSightings(1) }, on = { repo.setNewWordSightings(5) },
        labels = "=1" to "=5",
    ),
    toggle(
        "typing_suggestions_all_fields_title",
        typed {
            // The field starts over as one that asks for no suggestions, the way some apps mark theirs.
            val info = requireNotNull(service.currentInputEditorInfo)
            info.inputType = info.inputType or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            service.onStartInput(info, false)
            service.onStartInputView(info, false)
            settle()
            type("hel")
            pause(1500)
            settle()
        },
        crop = HelpCrop.KEYBOARD,
    ) { setShowSuggestionsInAllFields(it) },
    gallery(
        "typing_suggestion_overflow_title",
        "typing_suggestion_overflow_middle" to typingLongWord(SuggestionOverflow.MIDDLE),
        "typing_suggestion_overflow_end" to typingLongWord(SuggestionOverflow.END),
        crop = HelpCrop.DIFF,
    ),
    toggle(
        "typing_compound_parts_title",
        typed { type("auto-pau"); pause(1500); settle() },
    ) { setCompoundParts(it) },
    toggle(
        "typing_in_addresses_title",
        KbShot("", text = "example.com/", steps = { typingCaret(12); type("sear"); pause(1500); settle() }),
    ) { setSuggestInAddresses(it) },
    toggle(
        "typing_rank_marks_title",
        typed { type("hel"); pause(1500); settle() }.seededWith {
            val ranks = WordRanks(typingStoreFile("learning/word_ranks.json"))
            ranks.set("help", 3)
            ranks.set("he", 2)
            ranks.save()
        },
        // The numbers are small: too small for the search for what differs.
        crop = HelpCrop.KEYBOARD,
    ) { setSuggestionRankMarks(it) },
    still(
        "typing_word_menu_title",
        typed { type("birthda"); pause(1500); settle(); hold("birthday") },
        aboveDp = 330,
    ),
)

/** A word too long for its slot, cut the way [overflow] says rather than made smaller. */
private fun typingLongWord(overflow: SuggestionOverflow) =
    typed { type("internationaliz"); pause(1500); settle() }.seededWith {
        lexicon("internationalization" to 300, "internationalizations" to 200)
        repo.setSuggestionLongWords(LongWordFit.CUT_OFF)
        repo.setSuggestionOverflow(overflow)
    }

private val TYPING_SUGGESTIONS_SOURCES: List<HelpShot> = listOf(
    toggle(
        "typing_contact_names_title",
        typed { type("lindq"); pause(1500); settle() }.seededWith { typingContacts() },
    ) { setContactSuggestions(it) },
    toggle(
        "typing_contact_emails_title",
        typed { type("nora"); pause(1500); settle() }.seededWith { typingContacts() },
    ) { setContactEmailSuggestions(it) },
    toggle(
        "typing_contact_emails_in_email_fields_title",
        KbShot("", kind = "email", steps = { type("no"); pause(1500); settle() }).seededWith { typingContacts() },
    ) { setContactEmailSuggestionsInEmailFields(it) },
    toggle(
        "typing_typed_emails_title",
        KbShot("", kind = "email", steps = { pause(1500); settle() }).seededWith {
            val emails = TypedEmails(typingStoreFile(TYPED_EMAILS_FILE))
            repeat(3) { emails.record("alex@example.com") }
            emails.record("orders@example.com")
            emails.save()
        },
    ) { setTypedEmailSuggestions(it) },
    toggle(
        "typing_email_domains_title",
        KbShot("", kind = "email", steps = { type("alex@"); pause(1500); settle() }),
    ) { setEmailDomainSuggestions(it) },
    toggle(
        "typing_typed_numbers_title",
        typed { type("555"); typingEcho(); pause(1500); settle() }.seededWith {
            val numbers = TypedNumbers(typingStoreFile(TYPED_NUMBERS_FILE))
            repeat(3) { numbers.record("5550142") }
            numbers.record("5550177")
            numbers.save()
        },
    ) { setTypedNumberSuggestions(it) },
    toggle(
        "typing_clipboard_words_title",
        typed { copy("Meet at Quillhaven station, platform nine"); pause(1500); type("quillh"); pause(1500); settle() },
    ) { setClipboardWordSuggestions(it) },
    toggle(
        "typing_notes_words_title",
        typed { type("quil"); pause(1500); settle() }.seededWith { typingNotes("Quillhaven trip: pack the blue tent and two lamps") },
        crop = HelpCrop.KEYBOARD,
    ) { setNotesWordSuggestions(it) },
    toggle(
        "customdict_only_my_lists_title",
        typed { type("hel"); pause(1500); settle() }.seededWith {
            val dir = CustomDictionaries.languageDir(context.filesDir, "en")
            dir.deleteRecursively()
            dir.mkdirs()
            File(dir, "sailing.txt").writeText("helm 200\nhelmsman 190\nheliograph 180\nhelix 170\n")
        },
    ) { setShippedDictionaryEnabled("en", !it) },
)

internal val TYPING_SUGGESTIONS: List<HelpShot> = TYPING_SUGGESTIONS_WORDS + TYPING_SUGGESTIONS_SOURCES

// ---------------------------------------------------------------- A physical keyboard

/** The shortcut key, as it comes set: Ctrl twice. */
private fun KbSteps.typingShortcutKey() {
    hardwareKey(KeyEvent.KEYCODE_CTRL_LEFT)
    hardwareKey(KeyEvent.KEYCODE_CTRL_LEFT)
    settle()
}

/**
 * One press on a physical keyboard. A key the keyboard leaves alone goes to
 * the app, which types [plain] for it. [scanCode] says where the key is.
 */
private fun KbSteps.typingPhysical(keyCode: Int, plain: String, scanCode: Int = 0) {
    val now = android.os.SystemClock.uptimeMillis()
    val down = KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0, 0, 0, scanCode)
    val up = KeyEvent(now, now + 30, KeyEvent.ACTION_UP, keyCode, 0, 0, 0, scanCode)
    if (!service.onKeyDown(keyCode, down)) service.currentInputConnection?.commitText(plain, 1)
    service.onKeyUp(keyCode, up)
}

/** [text], of small letters and spaces, typed on a physical keyboard. */
private fun KbSteps.typingPhysicalText(text: String) {
    for (c in text) {
        typingPhysical(if (c == ' ') KeyEvent.KEYCODE_SPACE else KeyEvent.KEYCODE_A + (c - 'a'), c.toString())
    }
    settle()
}

/** [steps] with a physical keyboard connected. */
private fun typingWithKeyboard(steps: KbSteps.() -> Unit) = KbShot("", hardwareKeyboard = true, steps = steps)

private const val TYPING_CTRL = KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON
private const val TYPING_ALT = KeyEvent.META_ALT_ON or KeyEvent.META_ALT_LEFT_ON
private const val TYPING_SHIFT = KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON
private const val TYPING_META = KeyEvent.META_META_ON or KeyEvent.META_META_LEFT_ON

/** English on the keys, with French to switch to: AZERTY tells the two apart at a glance. */
private val typingTwoLanguages: suspend Seed.() -> Unit = {
    repo.setEnabledLayoutIds(listOf("builtin_qwerty", "builtin_french"))
    repo.setActiveLayoutId("builtin_qwerty")
}

/** Space pressed with [meta] held, with two languages to go between. */
private fun typingLanguageChord(meta: Int) =
    typingWithKeyboard { hardwareKey(KeyEvent.KEYCODE_SPACE, meta); settle() }.seededWith(typingTwoLanguages)

/** The snippets panel, opened and walked with the arrow keys. */
private val typingArrowed = typingWithKeyboard {
    panel(PanelMode.SNIPPETS)
    repeat(3) { hardwareKey(KeyEvent.KEYCODE_DPAD_DOWN) }
    hardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT)
    settle()
}.seededWith { typingFourSnippets() }

private fun Seed.typingFourSnippets() = typingSnippets(
    Snippet(id = 0, label = "Thanks", text = "Thanks so much!", trigger = "tysm"),
    Snippet(id = 0, label = "Address", text = "12 Example Street", trigger = "addr"),
    Snippet(id = 0, label = "Sign-off", text = "Best wishes", trigger = "bw"),
    Snippet(id = 0, label = "Front desk", text = "555-0142", trigger = "desk"),
)

internal val TYPING_HARDWARE: List<HelpShot> = listOf(
    toggle(
        "typing_hardware_input_title",
        typingWithKeyboard { typingPhysicalText("ami") }.seededWith { layout("builtin_avro") },
        crop = HelpCrop.TEXT,
    ) { setHardwareKeyboardInput(it) },
    toggle("typing_hw_shortcuts_title", typingWithKeyboard { typingShortcutKey() }, crop = HelpCrop.KEYBOARD) { setHwShortcutsEnabled(it) },
    toggle(
        "typing_hw_digit_chord_title",
        typingWithKeyboard { hardwareKey(KeyEvent.KEYCODE_1, TYPING_CTRL); settle() },
        crop = HelpCrop.KEYBOARD,
    ) { setHwToolbarDigitChord(it) },
    toggle("typing_hw_panel_nav_title", typingArrowed, crop = HelpCrop.KEYBOARD) { setHwPanelNavigation(it) },
    toggle(
        "typing_hw_dpad_keys_title",
        typed {
            repeat(3) { hardwareKey(KeyEvent.KEYCODE_DPAD_DOWN) }
            repeat(3) { hardwareKey(KeyEvent.KEYCODE_DPAD_RIGHT) }
            settle()
        },
        crop = HelpCrop.KEYBOARD,
    ) { setHwDpadKeyNavigation(it) },
    toggle(
        "typing_hw_esc_title",
        typingWithKeyboard { panel(PanelMode.SNIPPETS); hardwareKey(KeyEvent.KEYCODE_ESCAPE); settle() }.seededWith { typingFourSnippets() },
        crop = HelpCrop.KEYBOARD,
    ) { setHwEscClosesPanel(it) },
    gallery(
        "typing_hw_suggestion_hotkeys_title",
        "common_off" to typingHotkeys(SuggestionHotkeyMode.OFF),
        "core_settings_suggestion_hotkey_leader_digit_label" to typingHotkeys(SuggestionHotkeyMode.LEADER_DIGIT),
        "core_settings_suggestion_hotkey_alt_digit_label" to typingHotkeys(SuggestionHotkeyMode.ALT_DIGIT),
    ),
    compare(
        "typing_hw_function_keys_title", typingWithKeyboard { typingShortcutKey() },
        off = { repo.setHwFunctionKeyToolbar(FunctionKeyToolbarMode.OFF) },
        on = { repo.setHwFunctionKeyToolbar(FunctionKeyToolbarMode.ALWAYS) },
        crop = HelpCrop.KEYBOARD, labels = "common_off" to "core_settings_function_keys_always_label",
    ),
    toggle(
        "typing_hw_mac_title",
        typingWithKeyboard { typingPhysicalText("see you soon"); hardwareKey(KeyEvent.KEYCODE_A, TYPING_META); settle() },
        crop = HelpCrop.TEXT,
    ) { setHwMacShortcuts(it) },
    toggle("typing_hw_lang_chord_title", typingLanguageChord(TYPING_CTRL), crop = HelpCrop.KEYBOARD) { setHwLanguageSwitchChord(it) },
    toggle(
        "typing_hw_lang_ctrl_shift_title",
        typingWithKeyboard {
            val now = android.os.SystemClock.uptimeMillis()
            fun press(action: Int, code: Int, meta: Int) = KeyEvent(now, now, action, code, 0, meta)
            val both = TYPING_CTRL or TYPING_SHIFT
            service.onKeyDown(KeyEvent.KEYCODE_CTRL_LEFT, press(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_CTRL_LEFT, TYPING_CTRL))
            service.onKeyDown(KeyEvent.KEYCODE_SHIFT_LEFT, press(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SHIFT_LEFT, both))
            service.onKeyUp(KeyEvent.KEYCODE_SHIFT_LEFT, press(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_SHIFT_LEFT, TYPING_CTRL))
            service.onKeyUp(KeyEvent.KEYCODE_CTRL_LEFT, press(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_CTRL_LEFT, 0))
            settle()
        }.seededWith(typingTwoLanguages),
        crop = HelpCrop.KEYBOARD,
    ) { setHwLanguageSwitchCtrlShift(it) },
    toggle("typing_hw_lang_alt_space_title", typingLanguageChord(TYPING_ALT), crop = HelpCrop.KEYBOARD) { setHwLanguageSwitchAltSpace(it) },
    toggle("typing_hw_lang_shift_space_title", typingLanguageChord(TYPING_SHIFT), crop = HelpCrop.KEYBOARD) { setHwLanguageSwitchShiftSpace(it) },
    compare(
        "typing_hw_physical_layout_title",
        typingWithKeyboard {
            // The key right of L: a semicolon on a US board, ç on a Portuguese one.
            typingPhysical(KeyEvent.KEYCODE_P, "p", scanCode = 25)
            typingPhysical(KeyEvent.KEYCODE_R, "r", scanCode = 19)
            typingPhysical(KeyEvent.KEYCODE_A, "a", scanCode = 30)
            typingPhysical(KeyEvent.KEYCODE_SEMICOLON, ";", scanCode = 39)
            typingPhysical(KeyEvent.KEYCODE_A, "a", scanCode = 30)
            settle()
        },
        off = { repo.setHwPhysicalLayout("") }, on = { repo.setHwPhysicalLayout("pt_pt") },
        crop = HelpCrop.TEXT, labels = "typing_hw_physical_layout_phone" to "=Portuguese (Portugal)",
    ),
    toggle(
        "typing_hw_follow_layout_title",
        typingWithKeyboard { typingPhysicalText("qwerty") }.seededWith { layout("builtin_french") },
        crop = HelpCrop.TEXT,
    ) { setHwFollowOnScreenLayout(it) },
)

/** Words on the strip and the shortcut key pressed, with the numbers that pick them set to [mode]. */
private fun typingHotkeys(mode: SuggestionHotkeyMode) = typingWithKeyboard {
    typingPhysicalText("hel")
    pause(1500)
    typingShortcutKey()
}.seededWith { repo.setHwSuggestionHotkeys(mode) }

// ---------------------------------------------------------------- Text expander

/** "btw" for "by the way", as plain as a snippet gets. */
private val typingBtw = Snippet(id = 0, label = "By the way", text = "by the way", trigger = "btw")

/** Two addresses behind one trigger. */
private val typingAddresses = Snippet(
    id = 0, label = "Address", text = "12 Example Street", trigger = "addr",
    alternates = listOf("Unit 4, 30 Sample Road"),
)

/** [text] typed with [off] in the snippets beside the same with [on] there. */
private fun typingSnippetPair(
    key: String,
    text: String,
    off: Snippet,
    on: Snippet,
    crop: HelpCrop = HelpCrop.TEXT,
    labels: Pair<String, String> = "common_off" to "common_on",
) = compare(
    key, typed { type(text); pause(800); settle() },
    off = { typingSnippets(off) }, on = { typingSnippets(on) },
    crop = crop, labels = labels,
)

internal val TYPING_SNIPPETS: List<HelpShot> = listOf(
    compare(
        "expander_folder_enabled_title", typed { type("btw ") },
        off = { typingSnippets(typingBtw, folder = "Chat", folderOn = false) },
        on = { typingSnippets(typingBtw, folder = "Chat", folderOn = true) },
        crop = HelpCrop.TEXT,
    ),
    typingSnippetPair("rows_snippet_propagate_case_label", "Btw ", typingBtw, typingBtw.copy(propagateCase = true)),
    typingSnippetPair("rows_snippet_confirm_label", "btw", typingBtw, typingBtw.copy(confirm = true), crop = HelpCrop.DIFF),
    typingSnippetPair("rows_snippet_immediate_label", "btw", typingBtw, typingBtw.copy(immediate = true)),
    typingSnippetPair(
        "rows_snippet_inside_words_label", "20eur",
        Snippet(id = 0, label = "Euro", text = "\u20AC", trigger = "eur", immediate = true),
        Snippet(id = 0, label = "Euro", text = "\u20AC", trigger = "eur", immediate = true, insideWords = true),
    ),
    gallery(
        "rows_snippet_multi_expand_label",
        "expander_multi_expand_chips_label" to
            typed { type("addr"); pause(800); settle() }.seededWith { typingSnippets(typingAddresses.copy(multiExpand = MultiExpand.CHIPS_ONLY)) },
        "expander_multi_expand_insert_label" to
            typed { type("addr "); pause(800); settle() }.seededWith { typingSnippets(typingAddresses.copy(multiExpand = MultiExpand.INSERT_FIRST)) },
        crop = HelpCrop.TEXT,
    ),
    typingSnippetPair(
        "rows_snippet_offer_from_label", "Kind",
        Snippet(id = 0, label = "Sign-off", text = "Kind regards from the front desk"),
        Snippet(id = 0, label = "Sign-off", text = "Kind regards from the front desk", offerFrom = 3),
        crop = HelpCrop.DIFF,
        labels = "rows_snippet_offer_from_off_label" to "=After 3 characters",
    ),
    gallery(
        "expander_multi_expand_title",
        "expander_multi_expand_chips_label" to
            typed { type("addr"); pause(800); settle() }.seededWith { typingSnippets(typingAddresses); repo.setSnippetMultiExpand(MultiExpandMode.CHIPS_ONLY) },
        "expander_multi_expand_insert_label" to
            typed { type("addr "); pause(800); settle() }.seededWith { typingSnippets(typingAddresses); repo.setSnippetMultiExpand(MultiExpandMode.INSERT_FIRST) },
        crop = HelpCrop.TEXT,
    ),
    toggle(
        "expander_show_triggers_title",
        typed { panel(PanelMode.SNIPPETS) }.seededWith { typingFourSnippets() },
        crop = HelpCrop.KEYBOARD,
    ) { setSnippetShowTriggers(it) },
    toggle(
        "expander_secure_fields_title",
        KbShot("", kind = "password", hint = "Password", steps = { type("btw ") }).seededWith { typingSnippets(typingBtw) },
        crop = HelpCrop.TEXT,
    ) { setSnippetsInSecureFields(it) },
    toggle(
        "expander_number_fields_title",
        KbShot("", kind = "phone", hint = "Phone number", steps = { pause(800); settle() }).seededWith {
            typingSnippets(
                Snippet(id = 0, label = "Front desk", text = "555-0142"),
                Snippet(id = 0, label = "Workshop", text = "555-0177"),
            )
        },
    ) { setSnippetsInNumberFields(it) },
    compare(
        "expander_escape_title",
        typed { type("\\btw") }.seededWith { typingSnippets(typingBtw.copy(immediate = true)) },
        off = { repo.setSnippetEscape("\\") }, on = { repo.setSnippetEscape("") },
        crop = HelpCrop.TEXT, labels = "expander_escape_backslash_label" to "expander_escape_off_label",
    ),
    toggle(
        "expander_backspace_undo_title",
        typed { type("btw "); typingEcho(); typingPress(KeyAction.Delete) }.seededWith { typingSnippets(typingBtw) },
        crop = HelpCrop.TEXT,
    ) { setBackspaceUndoesSnippet(it) },
)

// ---------------------------------------------------------------- Copy rules

/** "TEA" in Old Italic letters, as some fancy text spells it. */
private val typingOldItalic = listOf(0x10315, 0x10304, 0x10300).joinToString("") { String(Character.toChars(it)) }

internal val TYPING_CLIPS: List<HelpShot> = listOf(
    toggle(
        "clipboard_copy_rules_system_title",
        typed { copy("Room 204 at 3 pm (sent from my phone)"); pause(800); typingAppPaste() }.seededWith {
            repo.setClipboardCopyRules(listOf(ClipCopyRule(pattern = " \\(sent from my phone\\)")))
        },
        crop = HelpCrop.TEXT,
    ) { setClipboardCopyRulesToSystem(it) },
    toggle(
        "clipboard_old_italic_title",
        typed { copy(typingOldItalic); pause(800); panel(PanelMode.CLIPBOARD) }.seededWith { repo.setClipboardPlainLetters(true) },
        crop = HelpCrop.KEYBOARD,
    ) { setClipboardCopyTidy(CopyTidy.OLD_ITALIC, it) },
    toggle(
        "clipboard_trim_copies_title",
        // The word is ended first: a paste takes the place of one still being typed.
        typed { type("Meet in "); copy("      room 204      "); pause(800); typingAppPaste(); service.currentInputConnection?.commitText(" at 3 pm", 1); settle() },
        crop = HelpCrop.TEXT,
    ) { setClipboardCopyTidy(CopyTidy.TRIM_ENDS, it) },
)

// ---------------------------------------------------------------- In the settings app

private const val TYPING_CORRECTION_STATS = "learning/correction_stats.json"

/** Slips a few weeks of typing would leave behind. */
private fun Seed.typingHabits() {
    val memory = CorrectionMemory(typingStoreFile(LEARNED_CORRECTIONS_FILE))
    val slips = listOf(
        CorrectionMemory.Habit(CorrectionMemory.HabitKind.SUBSTITUTION, 'r', 'e', 12),
        CorrectionMemory.Habit(CorrectionMemory.HabitKind.SPACE_SLIP, 'b', null, 7),
        CorrectionMemory.Habit(CorrectionMemory.HabitKind.MISSING, null, 't', 4),
    )
    for (slip in slips) memory.setHabit("builtin_qwerty", slip.key, slip.count)
    memory.save()
}

internal val TYPING_SCREENS: List<HelpScreen> = listOf(
    screenStill(
        "automation_export_group_title", "automation",
        seed = {
            repo.setSettingsDepth(SettingsDepth.EVERYTHING)
            repo.setAutomationEnabled(true)
            repo.setAutomationAllowed(AutomationPermission.EXPORT_DATA, true)
            repo.setAutomationExportFolder("content://com.android.externalstorage.documents/tree/primary%3ADocuments%2FKeyboard")
        },
        setting = "automation_export_group_title",
    ),
    screenStill(
        "automation_enabled_title", "automation",
        seed = { repo.setSettingsDepth(SettingsDepth.EVERYTHING); repo.setAutomationEnabled(true) },
    ),
    screenStill(
        "typing_undone_title", "learnedcorrections",
        seed = {
            repo.setSettingsDepth(SettingsDepth.EVERYTHING)
            val stats = CorrectionStats(typingStoreFile(TYPING_CORRECTION_STATS))
            stats.setPair("nora", "nor", 1)
            stats.setPair("gonna", "gone", 3)
            stats.setPair("brb", "bribe", 6, held = true)
            stats.save()
        },
        setting = "typing_undone_title",
    ),
    screenStill(
        "typing_learn_corrections_title", "learnedcorrections",
        seed = {
            repo.setSettingsDepth(SettingsDepth.EVERYTHING)
            val memory = CorrectionMemory(typingStoreFile(LEARNED_CORRECTIONS_FILE))
            memory.setPair("tomorow", "tomorrow", 5)
            memory.setPair("wrk", "work", 3)
            memory.setPair("definately", "definitely", 2)
            memory.save()
        },
    ),
    screenStill(
        "typing_habits_title", "learnedcorrections",
        seed = { repo.setSettingsDepth(SettingsDepth.EVERYTHING); typingHabits() },
        setting = "typing_habits_title",
    ),
    screenStill(
        "typing_habit_edit", "learnedcorrections",
        seed = { repo.setSettingsDepth(SettingsDepth.EVERYTHING); typingHabits() },
    ) { tap("r typed instead of e") },
    screenStill(
        "expander_folders_title", "expander",
        seed = {
            repo.setSettingsDepth(SettingsDepth.EVERYTHING)
            typingSnippets(
                Snippet(id = 0, label = "By the way", text = "by the way", trigger = "btw"),
                Snippet(id = 0, label = "Thanks", text = "Thanks so much!", trigger = "tysm"),
                folder = "Chat",
            )
        },
        setting = "expander_folders_title",
    ),
    screenStill(
        "expander_values_title", "expander",
        seed = {
            repo.setSettingsDepth(SettingsDepth.EVERYTHING)
            typingSnippets(Snippet(id = 0, label = "Order", text = "Order {set:order=4021}is on its way", trigger = "ord"))
            val values = SnippetValues(typingStoreFile(SnippetValues.FILE_PATH))
            values.put("order", "4021")
            values.put("room", "204")
            // The app keeps one reading of the values for its whole life, and another picture may have opened it.
            val cached = Class.forName("com.wasimaster.wmkeyboard.app.SnippetScreensKt").getDeclaredField("settingsSnippetValues")
            cached.isAccessible = true
            cached.set(null, null)
        },
        setting = "expander_values_title",
    ),
    HelpScreen(
        "backup_blacklist_scope_title", HelpShot.GALLERY,
        listOf(
            HelpScreenFrame(
                "backup_blacklist_scope_all_label", "blacklist",
                seed = {
                    repo.setSettingsDepth(SettingsDepth.EVERYTHING)
                    repo.setSuggestionBlacklistScope(BlacklistScope.ALL_LANGUAGES)
                    repo.addSuggestionBlacklistWord("gonna", null)
                },
            ),
            HelpScreenFrame(
                "backup_blacklist_scope_current_label", "blacklist",
                seed = {
                    repo.setSettingsDepth(SettingsDepth.EVERYTHING)
                    repo.setSuggestionBlacklistScope(BlacklistScope.CURRENT_LANGUAGE)
                    repo.addSuggestionBlacklistWord("gonna", "en")
                },
            ),
        ),
        HelpCrop.SCREEN,
    ),
)
