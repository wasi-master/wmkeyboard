package com.wasimaster.wmkeyboard.docshots

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import com.wasimaster.wmkeyboard.core.dictionaries.DictionaryStore
import com.wasimaster.wmkeyboard.core.input.composer.CjkDictCatalog
import com.wasimaster.wmkeyboard.core.input.composer.CjkDictStore
import com.wasimaster.wmkeyboard.core.input.composer.DoublePinyinScheme
import com.wasimaster.wmkeyboard.core.input.composer.HanVariant
import com.wasimaster.wmkeyboard.core.input.composer.VietnameseBareW
import com.wasimaster.wmkeyboard.core.layout.BuiltInLayouts
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.layout.KhiproSemicolon
import com.wasimaster.wmkeyboard.core.prediction.PackedTrie
import com.wasimaster.wmkeyboard.core.prediction.PackedTrieCodec
import com.wasimaster.wmkeyboard.core.prediction.PhoneticCandidateList
import com.wasimaster.wmkeyboard.core.prediction.PhoneticStripSource
import com.wasimaster.wmkeyboard.core.settings.CustomFancyFont
import com.wasimaster.wmkeyboard.core.settings.DynStickerFeed
import com.wasimaster.wmkeyboard.core.settings.ReadingOnSwitch
import com.wasimaster.wmkeyboard.core.settings.SettingsDepth
import com.wasimaster.wmkeyboard.core.settings.SwitcherExtraStop
import com.wasimaster.wmkeyboard.core.settings.TransliterationHintMode
import com.wasimaster.wmkeyboard.core.settings.VoiceServerOverride
import com.wasimaster.wmkeyboard.core.settings.ZalgoStyle
import com.wasimaster.wmkeyboard.ime.WMKeyboardService

// ------------------------------------------------------------------ seeding

/** The conversion pack [id], with a few rows of its own ("ni\t你\t900"). */
private fun Seed.langCjkPack(id: String, vararg rows: String) {
    val pack = requireNotNull(CjkDictCatalog.byId(id)) { "no CJK pack $id" }
    val file = CjkDictStore.packFile(context.filesDir, pack)
    file.parentFile?.mkdirs()
    file.writeText(rows.joinToString("\n", postfix = "\n"))
}

/** A word list for [langId], as if downloaded. */
private fun Seed.langDictionary(langId: String, vararg words: Pair<String, Int>) {
    val file = DictionaryStore.downloadedFile(context.filesDir, langId)
    file.parentFile?.mkdirs()
    file.outputStream().use { PackedTrieCodec.write(PackedTrie.of(words.toList()), it) }
}

/** The keyboard on [layoutId], with [steps] done on it. */
private fun langOn(layoutId: String, steps: KbSteps.() -> Unit = {}): KbShot =
    KbShot("", seed = { layout(layoutId) }, steps = steps)

private val langDelete = Key(label = "", action = KeyAction.Delete)

/**
 * Puts the keyboard's own converter between it and the field, where the real
 * service has it: [ShotKeyboard] hands out the bare field, so text for an old
 * font went in as plain Unicode.
 */
private fun KbSteps.langConvertedField() {
    val keyboard = service as ShotKeyboard
    val field = requireNotNull(keyboard.ic) { "no field in focus" }
    val convert = WMKeyboardService::class.java.declaredMethods.first { it.name.startsWith("fieldConnection") }
    convert.isAccessible = true
    keyboard.ic = convert.invoke(keyboard, field) as android.view.inputmethod.InputConnection
}

/** Taps the key [label], never the same letter in the field or on the strip above it. */
private fun KbSteps.langTapKey(label: String) {
    val described = rule.onAllNodesWithContentDescription(label)
    val key = if (described.fetchSemanticsNodes().isNotEmpty()) described.onLast() else rule.onAllNodesWithText(label).onLast()
    key.performClick()
    pause(200)
}

/** The list of languages over the spacebar, held open by the finger on it. */
private fun langPicker(vararg layouts: String): KbShot = KbShot("", seed = {
    repo.setEnabledLayoutIds(layouts.toList())
}, steps = { drag("Space", 180f) })

private fun langPinyin(steps: KbSteps.() -> Unit): KbShot = KbShot("", seed = {
    layout("asset_zh_pinyin")
    langCjkPack(
        "pinyin",
        "ni\t你\t900", "ni\t呢\t700", "ni\t泥\t300", "hao\t好\t900", "hao\t号\t600", "nihao\t你好\t800", "nihao\t您好\t400",
        "ma\t吗\t900", "ma\t妈\t600", "chu\t出\t900", "zu\t租\t700", "che\t车\t900", "chuzuche\t出租车\t950",
    )
}, steps = { steps(); runCatching { tap("Dismiss") }; settle() })

private fun langJapanese(layoutId: String, steps: KbSteps.() -> Unit): KbShot = KbShot("", seed = {
    layout(layoutId)
    langCjkPack(
        "ja_kana",
        "くに\t国\t900", "くに\t邦\t200", "がっこう\t学校\t950", "がく\t学\t700", "にほん\t日本\t900", "こんにちは\t今日は\t300",
    )
}, steps = { steps(); runCatching { tap("Dismiss") }; settle() })

/** Telex, with a small Vietnamese word list. */
private fun langVietnamese(text: String): KbShot = KbShot("", seed = {
    layout("asset_vi_telex")
    repo.setAutocorrect(true)
    langDictionary(
        "vi",
        "tiếng" to 900, "việt" to 900, "bạn" to 700, "bàn" to 500, "bán" to 400, "bank" to 850, "bang" to 950, "banh" to 900,
        "hoa" to 600, "hòa" to 500,
    )
}, steps = { type(text); pause(1500); settle() })

/** Avro, with a small Bengali word list and English beside it. */
private fun langAvro(text: String): KbShot = KbShot("", seed = {
    layout("builtin_avro")
    langDictionary("bn", "আমি" to 900, "আছি" to 850, "আম" to 500, "আমার" to 800, "আমরা" to 700, "তোমার" to 800)
    repo.setSecondaryLanguages(mapOf("bn" to listOf("en")))
}, steps = { type(text); pause(1500); settle() })

/** Khipro, with English linked to Bengali. */
private fun langKhipro(text: String): KbShot = KbShot("", seed = {
    layout("builtin_khipro")
    repo.setSecondaryLanguages(mapOf("bn" to listOf("en")))
}, steps = { type(text); pause(1500); settle() })

/** English with Spanish words offered beside it. */
private val langEnglishSpanish = KbShot("", seed = {
    repo.setEnabledLayoutIds(listOf("builtin_qwerty", "builtin_spanish"))
    langDictionary("es", "hola" to 900, "hora" to 700, "holanda" to 300, "holgado" to 200)
}, steps = { type("hol"); pause(1500); settle() })

/** The same over a word no English one starts like, so the Spanish ones have room on the strip. */
private val langSpanishWord = langEnglishSpanish.seededWith {
    langDictionary("es", "bueno" to 900, "buenos" to 850, "buenas" to 800)
}.copy(steps = { type("buen"); pause(1500); settle() })

// ------------------------------------------------------------------ switching

private val LANG_SWITCHING: List<HelpShot> = listOf(
    still("langemoji_lang_your_languages_title", langPicker("builtin_qwerty", "builtin_spanish", "builtin_french", "builtin_avro")),
    toggle(
        "languages_picker_hidden_title",
        langPicker("builtin_qwerty", "builtin_spanish", "builtin_french", "builtin_avro"),
        crop = HelpCrop.KEYBOARD,
    ) { setLanguageHiddenFromPicker("es", it) },
    toggle(
        "langemoji_lang_steps_languages_title",
        langPicker("builtin_qwerty", "asset_en_colemak_dh", "builtin_avro", "builtin_probhat"),
        crop = HelpCrop.KEYBOARD,
    ) { setSwitcherStepsLanguages(it) },
    gallery(
        "langemoji_lang_switcher_extra_title",
        "langemoji_lang_switcher_extra_none_label" to langPicker("builtin_qwerty", "builtin_avro"),
        "langemoji_lang_switcher_extra_settings_label" to langPicker("builtin_qwerty", "builtin_avro").seededWith {
            repo.setSwitcherExtraStop(SwitcherExtraStop.LANGUAGE_SETTINGS)
        },
        "langemoji_lang_switcher_extra_keyboards_label" to langPicker("builtin_qwerty", "builtin_avro").seededWith {
            repo.setSwitcherExtraStop(SwitcherExtraStop.KEYBOARDS)
        },
    ),
    // Typed on QWERTY, then switched to Avro halfway through the word.
    toggle(
        "langemoji_lang_carry_word_title",
        typed { type("ami"); service.onLayoutSelected("builtin_avro"); pause(500); settle() },
        crop = HelpCrop.TEXT,
    ) { setCarryWordOnLanguageSwitch(it) },
    toggle(
        "languages_autocorrect_title",
        typed { type("teh "); pause(500); settle() }.seededWith { repo.setAutocorrect(true) },
        crop = HelpCrop.TEXT,
    ) { setAutocorrectForLanguage("en", it) },
    toggle(
        "languages_space_after_suggestion_title",
        typed { type("wal"); pause(1500); service.onSuggestionTapped("walk"); settle(); type("ing"); settle() },
        crop = HelpCrop.TEXT,
    ) { setAutoSpaceAfterSuggestionForLanguage("en", it) },
    compare(
        "languages_secondary_title", langSpanishWord,
        off = { repo.setSecondaryLanguages(emptyMap()) },
        on = { repo.setSecondaryLanguages(mapOf("en" to listOf("es"))) },
        crop = HelpCrop.KEYBOARD,
        labels = "=English only" to "=With Spanish",
    ),
    toggle(
        "languages_secondary_only_title",
        langEnglishSpanish.seededWith { repo.setSecondaryLanguages(mapOf("en" to listOf("es"))) },
        crop = HelpCrop.KEYBOARD,
    ) { setSecondariesOnly("en", it) },
    toggle(
        "languages_other_digits_title",
        langOn("builtin_avro") { key(Key(label = "?123", action = KeyAction.Symbols)); settle() }.seededWith { repo.setNumberRow(true) },
        crop = HelpCrop.KEYBOARD,
    ) { setOtherDigitsOnSymbols("bn", it) },
    // ------------------------------------------------------------ Vietnamese
    toggle("languages_vietnamese_old_tones_title", langVietnamese("hoaf"), crop = HelpCrop.TEXT) { setVietnameseOldToneStyle(it) },
    toggle("languages_vietnamese_strict_tones_title", langVietnamese("fas"), crop = HelpCrop.TEXT) { setVietnameseStrictTones(it) },
    toggle("languages_vietnamese_restore_marks_title", langVietnamese("tieng "), crop = HelpCrop.TEXT) { setVietnameseRestoreMarks(it) },
    gallery(
        "languages_vietnamese_bare_w_title",
        "languages_vietnamese_bare_w_horn_title" to langVietnamese("tw week").seededWith { repo.setVietnameseBareW(VietnameseBareW.HORN) },
        "languages_vietnamese_bare_w_start_title" to langVietnamese("tw week").seededWith {
            repo.setVietnameseBareW(VietnameseBareW.LETTER_AT_START)
        },
        "languages_vietnamese_bare_w_letter_title" to langVietnamese("tw week").seededWith { repo.setVietnameseBareW(VietnameseBareW.LETTER) },
        crop = HelpCrop.TEXT,
    ),
    toggle("languages_vietnamese_forms_first_title", langVietnamese("ban"), crop = HelpCrop.KEYBOARD) { setVietnameseFormsFirst(it) },
)

// ------------------------------------------------------------------ Bengali and the rest of South Asia

private val LANG_INDIC: List<HelpShot> = listOf(
    toggle(
        "languages_conjunct_backspace_title",
        KbShot("", text = "রক্ষা বিজ্ঞ", seed = { layout("builtin_avro") }, steps = { key(langDelete); settle() }),
        crop = HelpCrop.TEXT,
    ) { setConjunctBackspace("bn", it) },
    toggle(
        "languages_bengali_vowel_no_glide_title",
        langOn("builtin_probhat") { type("কা"); type("া") },
        crop = HelpCrop.TEXT,
    ) { setBengaliVowelNoGlide(it) },
    toggle(
        "languages_bengali_vowel_twice_title",
        langOn("builtin_probhat") { type("কা"); key(Key(label = "া")); key(Key(label = "া")); settle() },
        crop = HelpCrop.TEXT,
    ) { setBengaliVowelTwice(it) },
    toggle("languages_spelling_map_row_title", langAvro("table "), crop = HelpCrop.TEXT) { setSpellingMapEnabled("bn", it) },
    toggle(
        "languages_phonetic_siblings_row_title",
        langAvro("asi ").seededWith { repo.setSpellingMapEnabled("bn", false); repo.setAutocorrect(true) },
        crop = HelpCrop.TEXT,
    ) { setPhoneticSiblingsEnabled("bn", it) },
    gallery(
        "languages_translit_hints_row_title",
        "languages_translit_hints_off_label" to langOn("builtin_avro") { type("k") }.seededWith {
            repo.setTransliterationHints(TransliterationHintMode.OFF)
        },
        "languages_translit_hints_added_label" to langOn("builtin_avro") { type("k") }.seededWith {
            repo.setTransliterationHints(TransliterationHintMode.ADDED)
        },
        "languages_translit_hints_cluster_label" to langOn("builtin_avro") { type("k") }.seededWith {
            repo.setTransliterationHints(TransliterationHintMode.CLUSTER)
        },
    ),
    toggle("languages_raw_keys_chip_title", langKhipro("kof"), crop = HelpCrop.KEYBOARD) { setRawKeysChip("bn", it) },
    toggle("languages_khipro_english_title", langKhipro("hello "), crop = HelpCrop.TEXT) { setKhiproEnglish(it) },
    toggle("languages_phonetic_english_title", langAvro("hello "), crop = HelpCrop.TEXT) { setPhoneticEnglish("bn", it) },
    toggle(
        "languages_phonetic_english_switch_title",
        langAvro("ami").seededWith { repo.setPhoneticEnglish("bn", true) },
        crop = HelpCrop.KEYBOARD,
    ) { setPhoneticEnglishSwitch(it) },
    gallery(
        "languages_phonetic_strip_source_title",
        "languages_phonetic_strip_source_smart_label" to langStripSource(PhoneticStripSource.SMART),
        "=Bengali" to langStripSource(PhoneticStripSource.NATIVE),
        "languages_phonetic_strip_source_english_label" to langStripSource(PhoneticStripSource.ENGLISH),
    ),
    gallery(
        "languages_phonetic_candidates_title",
        "languages_phonetic_candidates_off_label" to langAvro("ami").seededWith { repo.setPhoneticCandidateList("bn", PhoneticCandidateList.OFF) },
        "languages_phonetic_candidates_strip_label" to langAvro("ami").seededWith {
            repo.setPhoneticCandidateList("bn", PhoneticCandidateList.STRIP)
        },
        "languages_phonetic_candidates_bar_label" to langAvro("ami").seededWith { repo.setPhoneticCandidateList("bn", PhoneticCandidateList.BAR) },
    ),
    gallery(
        "languages_khipro_semicolon_title",
        "=Right of the spacebar" to langOn("builtin_khipro").seededWith { repo.setKhiproSemicolon(KhiproSemicolon.RIGHT_OF_SPACE) },
        "=Left of the spacebar" to langOn("builtin_khipro").seededWith { repo.setKhiproSemicolon(KhiproSemicolon.LEFT_OF_SPACE) },
        "=Swapped with ।" to langOn("builtin_khipro").seededWith { repo.setKhiproSemicolon(KhiproSemicolon.SWAPPED_WITH_DARI) },
    ),
    // ------------------------------------------------------------ writing for old fonts
    toggle("languages_ansi_allowed_title", langAvro("ami"), crop = HelpCrop.KEYBOARD) { setBengaliAnsiAllowed(it) },
    gallery(
        "languages_ansi_version_title",
        "=1" to langAnsi(1),
        "=2" to langAnsi(2),
        "=3" to langAnsi(3),
        crop = HelpCrop.TEXT,
    ),
    compare(
        "languages_legacy_font_title",
        langOn("builtin_hindi") { langConvertedField(); type("नमस्ते "); settle() },
        off = { },
        on = { repo.setLegacyFont("hi", "krutidev"); repo.setLegacyFontOn(true) },
        crop = HelpCrop.SCREEN,
        labels = "=Unicode" to "=Kruti Dev",
    ),
    // The converter is a download the harness does not have, so the word it would write is put in by hand.
    compare(
        "lipi_output_title",
        langOn("asset_sa_inscript") {
            val iast = service.uiState.value.settings.suggestionStrip.legacyFontOn
            if (iast) service.currentInputConnection?.commitText("namaḥ ", 1) else type("नमः ")
            typingState { it.copy(suggestions = listOf("अस्तु", "ते", "शिवाय"), caretAtFieldStart = false) }
        },
        off = { },
        on = { repo.setLegacyFont("sa", "lipi_iast"); repo.setLegacyFontOn(true) },
        crop = HelpCrop.SCREEN,
        labels = "common_off" to "=IAST",
    ),
    // The button sits beside the suggestions, and the Burmese word list is a download: three of its words by hand.
    toggle(
        "languages_zawgyi_allowed_title",
        langOn("asset_my_letter_row") {
            type("က")
            typingState { it.copy(suggestions = listOf("ကို", "ကောင်း", "ကျွန်တော်"), caretAtFieldStart = false) }
        },
        crop = HelpCrop.KEYBOARD,
    ) { setBurmeseZawgyiAllowed(it) },
)

/** Avro's fixed strip over "ami", with the rest of it filled from [source]. */
private fun langStripSource(source: PhoneticStripSource): KbShot = langAvro("ami").seededWith {
    repo.setPhoneticFixedStrip("bn", true)
    repo.setPhoneticStripSource("bn", source)
    // Two chips are fixed; with one after them Smart and Bengali show the same word.
    repo.setSuggestionSlotCount(4)
}

/** Words that the three ANSI versions store differently: 1 and 2 part at ক্ষ, 3 everywhere. */
private fun langAnsi(version: Int): KbShot = langAvro("").seededWith {
    repo.setBengaliAnsiAllowed(true)
    repo.setBengaliAnsiOn(true)
    repo.setBengaliAnsiVersion(version)
}.copy(steps = { langConvertedField(); type("kkhoma bijoy "); pause(1500); settle() })

// ------------------------------------------------------------------ Chinese, Japanese and Korean

private val LANG_CJK: List<HelpShot> = listOf(
    gallery(
        "languages_cjk_reading_on_switch_title",
        "=First candidate" to langReadingSwitched(ReadingOnSwitch.CONVERT),
        "=What you typed" to langReadingSwitched(ReadingOnSwitch.TYPED),
        "=Nothing" to langReadingSwitched(ReadingOnSwitch.DISCARD),
        crop = HelpCrop.TEXT,
    ),
    gallery(
        "languages_cjk_region_title",
        "=Standard" to langRegion(HanVariant.HanRegion.GENERIC),
        "=Taiwan wording" to langRegion(HanVariant.HanRegion.TAIWAN_WORDING),
    ),
    toggle(
        "languages_cjk_lazy_title",
        KbShot("", seed = {
            layout("asset_yue_jyutping")
            // The layout brings its own digits.
            repo.setNumberRow(false)
            langCjkPack("jyutping", "nei\t你\t900", "nei\t尼\t300", "lei\t梨\t400", "lei\t離\t500", "hou\t好\t900", "neihou\t你好\t800")
        }, steps = { type("lei"); pause(1000); runCatching { tap("Dismiss") }; settle() }),
        crop = HelpCrop.KEYBOARD,
    ) { setJyutpingLazy(it) },
    toggle(
        "languages_cjk_hanja_title",
        KbShot("", seed = {
            layout("builtin_korean")
            langCjkPack("hanja", "학교\t學校\t900", "학\t學\t500")
        }, steps = { type("ㅎㅏㄱㄱㅛ"); pause(1500); settle() }),
        crop = HelpCrop.KEYBOARD,
    ) { setHanjaSuggestions(it) },
    toggle(
        "languages_cjk_loose_marks_title",
        langJapanese("asset_ja_flick") { type("かつこう"); pause(1000) },
        crop = HelpCrop.KEYBOARD,
    ) { setKanaLooseMarks(it) },
    toggle(
        "languages_cjk_kyujitai_title",
        langJapanese("asset_ja_romaji") { type("kuni"); pause(1000) },
        crop = HelpCrop.KEYBOARD,
    ) { setCjkKyujitaiOutput(it) },
    toggle(
        "languages_cjk_kyujitai_button_title",
        langJapanese("asset_ja_romaji") { type("kuni"); pause(1000) },
        crop = HelpCrop.KEYBOARD,
    ) { setCjkTraditionalButton(it) },
    toggle(
        "languages_cjk_kana_backspace_title",
        langJapanese("asset_ja_romaji") { type("konnichiha"); key(langDelete); pause(500) },
        crop = HelpCrop.TEXT,
    ) { setKanaBackspace(it) },
    // Two presses of あ: the next kana of its row, or あ again.
    toggle(
        "languages_cjk_flick_only_title",
        langJapanese("asset_ja_flick") { langTapKey("あ"); langTapKey("あ") }.seededWith { repo.setMultitapTimeoutMs(3000) },
        crop = HelpCrop.TEXT,
    ) { setKanaFlickOnly(it) },
    toggle(
        "languages_cjk_full_width_space_title",
        KbShot("", text = "東京", seed = { layout("asset_ja_romaji") }, steps = {
            type(" ")
            service.currentInputConnection?.commitText("大阪", 1)
            settle()
        }),
        crop = HelpCrop.TEXT,
    ) { setFullWidthSpace("ja", it) },
    toggle(
        "languages_cjk_space_steps_title",
        langPinyin { type("nihao"); pause(1000); type(" "); pause(500) },
        crop = HelpCrop.SCREEN,
    ) { setSpaceStepsCandidates("zh", it) },
    toggle(
        "languages_cjk_prediction_title",
        // Next words wait for the field to say the caret has left its start.
        langPinyin { type("nihao"); pause(1000); type(" "); typingEcho(); pause(1000) }.seededWith {
            langCjkPack(
                "pinyin_ngrams",
                "你好\t90000", "吗\t80000", "朋友\t50000", "世界\t40000",
                "你好\t吗\t5000", "你好\t朋友\t3000", "你好\t世界\t2000",
            )
        },
        crop = HelpCrop.KEYBOARD,
    ) { setPinyinPrediction(it) },
    still("languages_cjk_pinyin_group_title", langPinyin { type("nihao"); pause(1000) }),
    // The same four keys: letters with the scheme off, two whole syllables with it on.
    compare(
        "languages_cjk_double_pinyin_title",
        langPinyin { type("nihc"); pause(1000) },
        off = { },
        on = { repo.setPinyinDoublePinyin(DoublePinyinScheme.XIAOHE) },
        crop = HelpCrop.SCREEN,
        labels = "common_off" to "=Xiaohe",
    ),
    toggle(
        "languages_cjk_double_pinyin_backspace_title",
        langPinyin { type("nihc"); key(langDelete); pause(1000) }.seededWith { repo.setPinyinDoublePinyin(DoublePinyinScheme.XIAOHE) },
        crop = HelpCrop.SCREEN,
    ) { setPinyinDoublePinyinBackspace(it) },
)

/** "nihao" left unconverted as the keyboard goes to English. */
private fun langReadingSwitched(policy: ReadingOnSwitch): KbShot = langPinyin {
    type("nihao")
    pause(1000)
    service.onLayoutSelected("builtin_qwerty")
    pause(500)
}.seededWith { repo.setCjkReadingOnSwitch(policy) }

/** "taxi" in Traditional characters, as [region] writes it. */
private fun langRegion(region: HanVariant.HanRegion): KbShot = langPinyin { type("chuzuche"); pause(1000) }.seededWith {
    repo.setCjkTraditionalOutput(true)
    repo.setCjkHanRegion(region)
}

// ------------------------------------------------------------------ fancy text

private val langFancy = langOn("asset_fancy") { type("hello") }

private val LANG_FANCY: List<HelpShot> = listOf(
    still(
        "languages_fancy_fonts_group",
        langFancy.seededWith {
            repo.editCustomFancyFonts {
                listOf(CustomFancyFont(id = "custom_help", name = "Greekish", lower = "αɓcδεƒɠɦιʝƙʅɱɳσρϙɾʂƚυʋɯxγȥ"))
            }
            repo.setFancyStyleArrangement(listOf("custom_help"), emptySet())
            repo.setFancyStyle("custom_help")
        },
        crop = HelpCrop.SCREEN,
    ),
    gallery(
        "languages_fancy_zalgo_group",
        "=1" to langZalgo(1),
        "=3" to langZalgo(3),
        "=8" to langZalgo(8),
        crop = HelpCrop.TEXT,
    ),
    compare(
        "languages_fancy_arrange_group",
        langFancy,
        off = { },
        on = { repo.setFancyStyleArrangement(listOf("circled", "script", "bold_script", "bold"), setOf("normal")) },
        crop = HelpCrop.KEYBOARD,
        labels = "common_default" to "=Rearranged",
    ),
)

private fun langZalgo(level: Int): KbShot = langFancy.seededWith {
    repo.editZalgoStyles { listOf(ZalgoStyle(id = "zalgo_help", level = level)) }
    repo.setFancyStyle("zalgo_help")
}

/** Languages, layouts and fancy text: joined into [HELP_LANGUAGES]. */
internal val HELP_LANGUAGES_LAYOUTS: List<HelpShot> = LANG_SWITCHING + LANG_INDIC + LANG_CJK + LANG_FANCY

// ------------------------------------------------------------------ the settings app

/** Presses the button or row called [label], where a heading has the same words. */
private fun Steps.langPress(label: String) {
    val node = rule.onAllNodes(hasText(label) and hasClickAction()).onFirst()
    rule.bringIntoView(node)
    node.performClick()
    settle()
}

/** Every screen of settings pictures: becomes [SCREENS_LANGUAGES]. */
internal val SCREENS_LANGUAGES_ALL: List<HelpScreen> = listOf(
    // Switched off, the language stays in the list with a line through it.
    HelpScreen(
        "languages_off_title", HelpShot.COMPARE,
        listOf(
            HelpScreenFrame("common_off", "languages", seed = {
                repo.setEnabledLayoutIds(listOf("builtin_qwerty", "builtin_avro"))
                repo.setLanguageOff("es", listOf("builtin_spanish"))
            }, setting = "langemoji_lang_your_languages_title"),
            HelpScreenFrame("common_on", "languages", seed = {
                repo.setEnabledLayoutIds(listOf("builtin_qwerty", "builtin_avro", "builtin_spanish"))
            }, setting = "langemoji_lang_your_languages_title"),
        ),
        HelpCrop.ROWS,
    ),
    screenStill(
        "langemoji_lang_per_app_title", "languages",
        seed = {
            repo.setSettingsDepth(SettingsDepth.EVERYTHING)
            repo.setEnabledLayoutIds(listOf("builtin_qwerty", "builtin_avro", "builtin_spanish"))
            repo.setAppLayoutRule("com.example.messages", "builtin_avro")
        },
    ) { tap("com.example.messages") },
    screenStill(
        "languages_dictionaries_title", "language/es",
        seed = { repo.setEnabledLayoutIds(listOf("builtin_qwerty", "builtin_spanish")) },
    ) { langPress("Download") },
    screenStill("langemoji_emoji_added_group_title", "emojiadded") { langPress("Add") },
    screenStill(
        "dynsticker_feeds_title", "dynamic_stickers",
        seed = {
            repo.setDynStickersEnabled(true)
            repo.setDynStickerFeeds(listOf(DynStickerFeed(id = "help", url = "https://example.com/packs.json", name = "Holiday templates")))
        },
    ) { tap("Holiday templates") },
    screenStill("dynsticker_builder_json_title", "dynamic_sticker_builder/new") {
        runCatching { scrollTo("Lottie JSON") }
        if (rule.onAllNodes(hasText("Edit the JSON")).fetchSemanticsNodes().isEmpty()) tap("Lottie JSON")
        tap("Edit the JSON")
    },
    screenStill("stickergen_engines_title", "sticker_generator") { tap("Add a provider") },
    screenStill("import_signal_section_title", "signal_stickers") { tap("Add a pack from a link") },
    screenStill(
        "import_telegram_section_title", "telegram_stickers",
        // The right shape and nothing more: the link row waits for a token.
        seed = { repo.setTelegramBotToken("123456789:" + "A".repeat(35)) },
    ) { tap("Add a set from a link") },
    screenStill(
        "voice_server_languages_group", "provider/voice/transcription_server",
        seed = {
            repo.setSettingsDepth(SettingsDepth.EVERYTHING)
            repo.setVoiceServerUrl("https://voice.example.com")
            // One row for each language that has a layout switched on.
            repo.setEnabledLayoutIds(listOf(BuiltInLayouts.QWERTY_ID, BuiltInLayouts.SPANISH_ID))
            repo.setVoiceServerForLanguage("es", VoiceServerOverride(model = "whisper-large-es"))
        },
    ) { tap("Spanish") },
)
