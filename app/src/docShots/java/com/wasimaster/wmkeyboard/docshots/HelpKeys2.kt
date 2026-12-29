package com.wasimaster.wmkeyboard.docshots

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.wasimaster.wmkeyboard.core.layout.AssetLayouts
import com.wasimaster.wmkeyboard.core.layout.BottomRowPreset
import com.wasimaster.wmkeyboard.core.layout.BuiltInLayouts
import com.wasimaster.wmkeyboard.core.layout.CornerHintSource
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.layout.KeyAlternate
import com.wasimaster.wmkeyboard.core.layout.KeyRole
import com.wasimaster.wmkeyboard.core.layout.KeyScreen
import com.wasimaster.wmkeyboard.core.layout.LayerSpec
import com.wasimaster.wmkeyboard.core.layout.LayoutAppearance
import com.wasimaster.wmkeyboard.core.layout.LayoutLayer
import com.wasimaster.wmkeyboard.core.layout.LayoutSpec
import com.wasimaster.wmkeyboard.core.layout.ShiftHintMode
import com.wasimaster.wmkeyboard.core.script.ComposerType
import com.wasimaster.wmkeyboard.core.settings.AlternateGroup
import com.wasimaster.wmkeyboard.core.settings.BackspaceSwipeUnit
import com.wasimaster.wmkeyboard.core.settings.OneHandedMode
import com.wasimaster.wmkeyboard.core.settings.PopTextMode
import com.wasimaster.wmkeyboard.core.settings.SplitCut
import com.wasimaster.wmkeyboard.core.settings.SplitHalfUnit
import com.wasimaster.wmkeyboard.core.settings.TextEditAction
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool

// ---------------------------------------------------------------- keys under the finger

/** The first node named by one of [names]: its text, or else what a screen reader calls it. */
internal fun KbSteps.keysNode(vararg names: String): SemanticsNodeInteraction {
    for (name in names) {
        val anyCase = name.length == 1
        val byText = rule.onAllNodesWithText(name, ignoreCase = anyCase)
        if (byText.fetchSemanticsNodes().isNotEmpty()) return byText.onFirst()
        val spoken = rule.onAllNodesWithContentDescription(name, ignoreCase = anyCase)
        if (spoken.fetchSemanticsNodes().isNotEmpty()) return spoken.onFirst()
    }
    error("no key named ${names.joinToString()}")
}

/** Holds the first key found under one of [names], finger still down. */
internal fun KbSteps.keysHold(vararg names: String, millis: Long = 800) {
    keysNode(*names).performTouchInput { down(center) }
    hold(millis)
}

/**
 * Slides from the key [from] by ([dx], [dy]) pixels and stays there. The
 * press and the whole slide are one piece of input, so a key that changes its
 * name while it is held is still the key that was pressed.
 */
internal fun KbSteps.keysSlide(from: String, dx: Float, dy: Float) {
    keysNode(from).performTouchInput {
        down(center)
        repeat(KEYS_SLIDE_STEPS) { moveBy(Offset(dx / KEYS_SLIDE_STEPS, dy / KEYS_SLIDE_STEPS)) }
    }
    hold(300L)
}

/** Slides from the key [from] onto the key [to] and stays there. */
internal fun KbSteps.keysSlideTo(from: String, to: String) {
    val start = keysNode(from).fetchSemanticsNode().boundsInRoot.center
    val end = keysNode(to).fetchSemanticsNode().boundsInRoot.center
    keysSlide(from, end.x - start.x, end.y - start.y)
}

private const val KEYS_SLIDE_STEPS = 10

/** Lifts the finger a [KbSteps.drag] left on backspace. */
internal fun KbSteps.keysLiftDelete() {
    keysNode("Delete").performTouchInput { up() }
    settle()
}

/** Swipes backspace by ([dx], [dy]) pixels and lifts at once, before a held key would start to repeat. */
private fun KbSteps.keysFlickDelete(dx: Float, dy: Float) {
    keysNode("Delete").performTouchInput {
        down(center)
        repeat(KEYS_SLIDE_STEPS) { moveBy(Offset(dx / KEYS_SLIDE_STEPS, dy / KEYS_SLIDE_STEPS)) }
        up()
    }
    settle()
}

/** The forward delete key swiped [dx] pixels and let go at once, before a held key would start to repeat. */
private fun KbSteps.keysFlickForwardDelete(dx: Float) {
    keysNode("Forward delete").performTouchInput {
        down(center)
        repeat(KEYS_SLIDE_STEPS) { moveBy(Offset(dx / KEYS_SLIDE_STEPS, 0f)) }
        up()
    }
    settle()
}

/**
 * ?123 held and dragged onto the letter g, caught there: any longer and the
 * key under the finger, or ?123 itself, would open what its long press holds.
 */
private fun KbSteps.keysPeekLayer() {
    val start = keysNode("?123").fetchSemanticsNode().boundsInRoot.center
    val end = keysNode("g").fetchSemanticsNode().boundsInRoot.center
    val leg = (end - start) / KEYS_SLIDE_STEPS.toFloat()
    press("?123", 40)
    keysNode("?123").performTouchInput { repeat(KEYS_SLIDE_STEPS) { moveBy(leg) } }
    hold(100L)
    // One more sample, read on the page the drag opened.
    glideNudge("Space", 1f, 0f)
}

/** Puts the caret [at] so many characters into the field, and tells the keyboard. */
internal fun KbSteps.keysCaret(at: Int) {
    val ic = requireNotNull(service.currentInputConnection) { "no field focused" }
    val before = ic.getTextBeforeCursor(4000, 0)?.length ?: 0
    ic.setSelection(at, at)
    service.onUpdateSelection(before, before, at, at, -1, -1)
    settle()
}

/** Leaves the letters for the ?123 page. */
internal fun KbSteps.keysSymbols() {
    key(Key(label = "?123", action = KeyAction.Symbols))
    settle()
}

/** Turns shift on. */
internal fun KbSteps.keysShift() {
    key(Key(label = "", action = KeyAction.Shift))
    settle()
}

internal val keysHoldE = typed { hold("e") }

/** A line long enough that a held delete key cannot reach its start. */
internal const val KEYS_LONG_LINE = "the quick brown fox jumps over the lazy dog near the old river bank"

/** [KEYS_LONG_LINE] typed, then backspace held a moment. */
internal val keysHeldDelete = typed {
    type(KEYS_LONG_LINE)
    hold("Delete", 300)
}

/** A line typed and backspace held for [millis], caught there: any wait after it and the field is empty. */
private fun keysDeleting(millis: Long) = typed {
    type("meet me at the old river bank")
    press("Delete", millis)
}

/** [text] typed, then backspace swiped left far enough for one word, the finger still down. */
internal fun keysSwiped(text: String) = typed {
    type(text)
    drag("Delete", -260f)
}

// ---------------------------------------------------------------- layouts of one's own

/** [id]'s own grid with [change] made to it, enabled and showing: what the layout editor saves. */
internal suspend fun Seed.keysLayout(id: String = BuiltInLayouts.QWERTY_ID, change: (LayoutSpec) -> LayoutSpec) {
    AssetLayouts.load(context.assets)
    val shipped = requireNotNull(BuiltInLayouts.byId(id) ?: AssetLayouts.byId(id)) { "no layout $id" }
    repo.upsertCustomLayout(change(shipped))
    layout(id)
}

/** The letters page with [change] made to it. */
internal fun LayoutSpec.keysLetters(change: (LayerSpec) -> LayerSpec): LayoutSpec {
    val name = LayoutLayer.LETTERS.key
    return copy(layers = layers + (name to change(layers.getValue(name))))
}

/** Every key of the letters page put through [change]. */
internal fun LayoutSpec.keysEach(change: (Key) -> Key): LayoutSpec =
    keysLetters { layer -> layer.copy(rows = layer.rows.map { row -> row.map(change) }) }

/** The letters page's key labelled [label], put through [change]. */
internal fun LayoutSpec.keysOne(label: String, change: (Key) -> Key): LayoutSpec =
    keysEach { if (it.label == label) change(it) else it }

/** QWERTY with its 🌐 key swapped for [key]. */
internal suspend fun Seed.keysWithExtra(key: Key) =
    keysLayout { spec -> spec.keysEach { if (it.action == KeyAction.LanguageSwitch) key else it } }

/** QWERTY whose letters hold their own capital first, then what they held before. */
internal fun LayoutSpec.keysCapitalFirst(): LayoutSpec = keysEach { key ->
    if (key.action == KeyAction.Text && key.label.length == 1 && key.label[0].isLetter()) {
        key.copy(longPress = listOf(key.label.uppercase()) + key.longPress)
    } else {
        key
    }
}

internal const val KEYS_THAI = "asset_th_kedmanee"
internal const val KEYS_ENGLISH_FLICK = "asset_en_flick"

// ---------------------------------------------------------------- one-handed, split and floating

private val keysSplitOn: suspend Seed.() -> Unit = { repo.setSplitKeyboard(true) }

private val keysShapeShots: List<HelpShot> = listOf(
    gallery(
        "layout_one_handed_group_title",
        "layout_one_handed_title" to KbShot("", mode = "blank", seed = { repo.setOneHandedMode(OneHandedMode.RIGHT) }),
        "layout_split_title" to KbShot("", mode = "blank", seed = keysSplitOn),
        "layout_floating_title" to KbShot("", mode = "blank", seed = { repo.setFloatingKeyboard(false, true) }),
        crop = HelpCrop.SCREEN,
    ),
    gallery(
        "layout_one_handed_layout_title",
        "layout_one_handed_layout_same" to keysOneHanded(null),
        "=Dvorak" to keysOneHanded(BuiltInLayouts.DVORAK_ID),
    ),
    toggle("layout_split_large_only_title", KbShot("", mode = "blank", seed = keysSplitOn), crop = HelpCrop.KEYBOARD) {
        setSplitOnlyOnLargeScreens(it)
    },
    compare(
        "layout_split_left_dp_title",
        KbShot("", mode = "blank", seed = {
            keysSplitOn()
            repo.setSplitHalfUnit(SplitHalfUnit.DP)
            repo.setSplitRightWidthDp(160)
        }),
        off = { repo.setSplitLeftWidthDp(160) }, on = { repo.setSplitLeftWidthDp(220) },
        crop = HelpCrop.KEYBOARD, labels = "=160 dp" to "=220 dp",
    ),
    compare(
        "layout_split_right_dp_title",
        KbShot("", mode = "blank", seed = {
            keysSplitOn()
            repo.setSplitHalfUnit(SplitHalfUnit.DP)
            repo.setSplitLeftWidthDp(160)
        }),
        off = { repo.setSplitRightWidthDp(160) }, on = { repo.setSplitRightWidthDp(220) },
        crop = HelpCrop.KEYBOARD, labels = "=160 dp" to "=220 dp",
    ),
    compare(
        "layout_split_left_width_title", KbShot("", mode = "blank", seed = keysSplitOn),
        off = { repo.setSplitLeftWidth(60) }, on = { repo.setSplitLeftWidth(100) },
        crop = HelpCrop.KEYBOARD, labels = "=60%" to "=100%",
    ),
    compare(
        "layout_split_right_width_title", KbShot("", mode = "blank", seed = keysSplitOn),
        off = { repo.setSplitRightWidth(60) }, on = { repo.setSplitRightWidth(100) },
        crop = HelpCrop.KEYBOARD, labels = "=60%" to "=100%",
    ),
    gallery(
        "layout_split_cut_title",
        "layout_split_cut_middle_label" to keysCut(SplitCut.MIDDLE),
        "layout_split_cut_hands_label" to keysCut(SplitCut.HANDS),
    ),
    toggle(
        "layout_floating_halves_title",
        // Over a chat: the app between the halves is what the setting gives.
        KbShot("", mode = "chat", seed = { keysSplitOn(); repo.setFloatingKeyboard(false, true) }),
        crop = HelpCrop.SCREEN,
    ) { setSplitFloatApart(it) },
)

private fun keysOneHanded(layoutId: String?) = KbShot("", mode = "blank", seed = {
    repo.setEnabledLayoutIds(listOf(BuiltInLayouts.QWERTY_ID, BuiltInLayouts.DVORAK_ID))
    repo.setActiveLayoutId(BuiltInLayouts.QWERTY_ID)
    repo.setOneHandedMode(OneHandedMode.RIGHT)
    repo.setOneHandedLayout(layoutId)
})

/** Norwegian, whose eleven letters a row do not part in the middle of the hands, split by [cut]. */
private fun keysCut(cut: SplitCut) = KbShot("", mode = "blank", seed = {
    layout(AssetLayouts.NB_QWERTY_ID)
    keysSplitOn()
    repo.setSplitCut(cut)
})

// ---------------------------------------------------------------- backspace

private val keysDeleteShots: List<HelpShot> = listOf(
    // Lifted at once, so that without the setting it is one press of the key: one letter.
    toggle(
        "typing_backspace_swipe_title",
        typed {
            type("see you at six")
            keysFlickDelete(-260f, 0f)
        },
        crop = HelpCrop.TEXT,
    ) { setBackspaceSwipeDelete(it) },
    gallery(
        "typing_backspace_unit_title",
        "typing_backspace_unit_word" to keysSwiped("see you at six").seededWith { repo.setBackspaceSwipeUnit(BackspaceSwipeUnit.WORD) },
        "typing_backspace_unit_character" to
            keysSwiped("see you at six").seededWith { repo.setBackspaceSwipeUnit(BackspaceSwipeUnit.CHARACTER) },
        crop = HelpCrop.TEXT,
    ),
    toggle(
        "typing_backspace_selects_title",
        typed {
            type("see you at six")
            drag("Delete", -260f)
            keysLiftDelete()
        },
        crop = HelpCrop.TEXT,
    ) { setBackspaceSwipeSelects(it) },
    compare(
        "typing_backspace_step_title",
        typed {
            type("see you at six")
            drag("Delete", -320f)
        },
        off = { repo.setBackspaceWordStepDp(32) }, on = { repo.setBackspaceWordStepDp(100) },
        crop = HelpCrop.TEXT, labels = "=32 dp" to "=100 dp",
    ),
    compare(
        "typing_backspace_char_step_title",
        KbShot("", seed = { repo.setBackspaceSwipeUnit(BackspaceSwipeUnit.CHARACTER) }, steps = {
            type("see you at six")
            drag("Delete", -260f)
        }),
        off = { repo.setBackspaceCharStepDp(10) }, on = { repo.setBackspaceCharStepDp(40) },
        crop = HelpCrop.TEXT, labels = "=10 dp" to "=40 dp",
    ),
    toggle(
        "typing_backspace_up_clears_title",
        typed {
            type("see you at six")
            keysFlickDelete(0f, -260f)
        },
        crop = HelpCrop.TEXT,
    ) { setBackspaceSwipeUpClears(it) },
    toggle("typing_backspace_lines_title", keysLineSwipe(up = true), crop = HelpCrop.TEXT) { setDeleteLineSwipes(it) },
    toggle(
        "typing_backspace_lines_up_title",
        keysLineSwipe(up = true).seededWith { repo.setDeleteLineSwipes(true) },
        crop = HelpCrop.TEXT,
    ) { setDeleteLineSwipeUp(it) },
    toggle(
        "typing_backspace_lines_down_title",
        keysLineSwipe(up = false).seededWith { repo.setDeleteLineSwipes(true) },
        crop = HelpCrop.TEXT,
    ) { setDeleteLineSwipeDown(it) },
    toggle(
        "typing_forward_delete_swipe_title",
        KbShot("", seed = { keysWithExtra(Key("⌦", action = KeyAction.ForwardDelete)) }, steps = {
            type("see you at six")
            keysCaret(0)
            keysFlickForwardDelete(260f)
        }),
        crop = HelpCrop.TEXT,
    ) { setForwardDeleteSwipe(it) },
    toggle(
        "typing_shift_backspace_forward_title",
        typed {
            type("hello world")
            keysCaret(5)
            keysShift()
            keysNode("Delete").performClick()
            settle()
        },
        crop = HelpCrop.TEXT,
    ) { setShiftBackspaceForwardDelete(it) },
    toggle("typing_modifier_drag_title", typed { keysSlideTo("Shift", "g") }, crop = HelpCrop.KEYBOARD, aboveDp = 40) { setModifierDrag(it) },
    toggle(
        "typing_layer_drag_title",
        typed { keysPeekLayer() }.seededWith {
            repo.setSymbolsLongPressNumpad(false)
            repo.setLongPressDelayMs(1500)
        },
        crop = HelpCrop.KEYBOARD,
    ) { setLayerDrag(it) },
    compare(
        "keypress_repeat_start_title", keysDeleting(700),
        off = { repo.setKeyRepeatStartDelayMs(150) }, on = { repo.setKeyRepeatStartDelayMs(800) },
        crop = HelpCrop.TEXT, labels = "=150 ms" to "=800 ms",
    ),
    compare(
        "keypress_delete_repeat_title", keysDeleting(800),
        off = { repo.setDeleteRepeatIntervalMs(30) }, on = { repo.setDeleteRepeatIntervalMs(150) },
        crop = HelpCrop.TEXT, labels = "=30 ms" to "=150 ms",
    ),
    toggle("keypress_hold_words_title", keysDeleting(700), crop = HelpCrop.TEXT) { setDeleteHoldDeletesWords(it) },
    compare(
        "keypress_letters_first_title", keysDeleting(700).seededWith { repo.setDeleteHoldDeletesWords(true) },
        off = { repo.setDeleteLettersFirstMs(0) }, on = { repo.setDeleteLettersFirstMs(1000) },
        crop = HelpCrop.TEXT, labels = "common_off" to "=1000 ms",
    ),
    // In the field from the start, as below, and not taken whole for the web address it is.
    toggle(
        "keypress_word_stops_punctuation_title",
        KbShot("", text = "open wmkeyboard.pages.dev", seed = { repo.setDeleteWordWholeAddresses(false) }, steps = {
            keysCaret("open wmkeyboard.pages.dev".length)
            drag("Delete", -260f)
        }),
        crop = HelpCrop.TEXT,
    ) { setDeleteWordStopsAtPunctuation(it) },
    toggle("keypress_word_stops_capitals_title", keysSwiped("open MyProjectNotes"), crop = HelpCrop.TEXT) { setDeleteWordStopsAtCapitals(it) },
    toggle("keypress_word_stops_digits_title", keysSwiped("open chapter12"), crop = HelpCrop.TEXT) { setDeleteWordStopsAtDigits(it) },
    // In the field from the start: typed key by key, the @ lands after the word it stands in.
    toggle(
        "keypress_word_whole_addresses_title",
        KbShot("", text = "mail me@example.com", steps = {
            keysCaret("mail me@example.com".length)
            drag("Delete", -260f)
        }),
        crop = HelpCrop.TEXT,
    ) { setDeleteWordWholeAddresses(it) },
    compare(
        "keypress_word_delete_repeat_title", keysHeldDelete.seededWith { repo.setDeleteHoldDeletesWords(true) },
        off = { repo.setWordDeleteRepeatIntervalMs(100) }, on = { repo.setWordDeleteRepeatIntervalMs(400) },
        crop = HelpCrop.TEXT, labels = "=100 ms" to "=400 ms",
    ),
    compare(
        "keypress_delete_speed_up_title",
        keysDeleting(1500).seededWith { repo.setDeleteRepeatIntervalMs(120) },
        off = { repo.setDeleteSpeedUp(1) }, on = { repo.setDeleteSpeedUp(5) },
        crop = HelpCrop.TEXT, labels = "common_off" to "=×5",
    ),
    compare(
        "keypress_custom_repeat_title", keysRepeatingStar(true),
        off = { repo.setCustomKeyRepeatIntervalMs(60) }, on = { repo.setCustomKeyRepeatIntervalMs(300) },
        crop = HelpCrop.TEXT, labels = "=60 ms" to "=300 ms",
    ),
    toggle(
        "keypress_flicks_repeat_title",
        KbShot("", seed = { layout(KEYS_ENGLISH_FLICK) }, steps = {
            keysSlide("o", 0f, -150f)
            hold(400L)
            // Lifted before anything settles: a few letters, not a line of them, and the one letter without repeating.
            keysNode("h").performTouchInput { up() }
            settle()
        }),
        crop = HelpCrop.TEXT,
    ) { setFlicksRepeat(it) },
)

/** Three lines with the caret at the end (or the start), and backspace swiped up (or down). */
private fun keysLineSwipe(up: Boolean) = KbShot("", kind = "multiline", text = KEYS_LINES, steps = {
    keysCaret(if (up) KEYS_LINES.length else 0)
    keysFlickDelete(0f, if (up) -110f else 110f)
})

private const val KEYS_LINES = "milk and eggs\nfresh bread\napples"

/** A ★ key in the bottom row, held for just over a second and no longer; [repeats] is the key's own switch. */
private fun keysRepeatingStar(repeats: Boolean) = KbShot("", seed = {
    keysWithExtra(Key("★", repeatOnHold = repeats))
}, steps = { press("★", 1200) })

// ---------------------------------------------------------------- what a held key offers

private val keysHoldShots: List<HelpShot> = listOf(
    toggle("keypress_alternates_hold_title", keysHoldE, crop = HelpCrop.KEYBOARD, aboveDp = 140) { setAlternatesHoldToSelect(it) },
    compare(
        "keypress_alternates_gap_title", keysHoldE,
        off = { repo.setAlternatesGapDp(0) }, on = { repo.setAlternatesGapDp(48) },
        crop = HelpCrop.KEYBOARD, labels = "=0 dp" to "=48 dp", aboveDp = 160,
    ),
    compare(
        "keypress_remember_punctuation_title",
        KbShot("", seed = { repo.rememberPunctuationPick(",", "?") }),
        off = { repo.setRememberPunctuationPick(false) }, on = { repo.setRememberPunctuationPick(true) },
    ),
    toggle(
        "keypress_alternates_by_use_title",
        keysHoldE.seededWith { repeat(3) { repo.countAlternatePick("ê") } },
        crop = HelpCrop.KEYBOARD, aboveDp = 140,
    ) { setAlternatesByUse(it) },
    gallery(
        "keypress_alternates_order_title",
        "=Accents first" to keysAlternateOrder(AlternateGroup.ACCENTS, AlternateGroup.LAYOUT, AlternateGroup.SHIFTED),
        "=The layout's own first" to keysAlternateOrder(AlternateGroup.LAYOUT, AlternateGroup.ACCENTS, AlternateGroup.SHIFTED),
        "=Capital first" to keysAlternateOrder(AlternateGroup.SHIFTED, AlternateGroup.LAYOUT, AlternateGroup.ACCENTS),
        aboveDp = 140,
    ),
    compare(
        "keypress_long_press_delay_title", typed { press("e", 340) },
        off = { repo.setLongPressDelayMs(150) }, on = { repo.setLongPressDelayMs(600) },
        crop = HelpCrop.KEYBOARD, labels = "=150 ms" to "=600 ms", aboveDp = 140,
    ),
    // No number row: the loose tiles over a row of digits read as part of it.
    toggle(
        "keypress_alternates_tiles_title", keysHoldE.seededWith { repo.setNumberRow(false) },
        crop = HelpCrop.KEYBOARD, aboveDp = 140,
    ) { setAlternatesTiles(it) },
    gallery(
        "keypress_pop_text_title",
        "keypress_pop_text_never" to keysPops(PopTextMode.NEVER),
        "keypress_pop_text_words" to keysPops(PopTextMode.WORDS),
        "keypress_pop_text_keys" to keysPops(PopTextMode.KEYS),
        "keypress_pop_text_every_key" to keysPops(PopTextMode.EVERY_KEY),
        aboveDp = 60,
    ),
    compare(
        "keypress_pop_text_copies_title",
        KbShot("", seed = { repo.setPopText(PopTextMode.KEYS) }, steps = {
            keysNode("g").performClick()
            press("Shift", 320)
        }),
        off = { repo.setPopTextCopies(1) }, on = { repo.setPopTextCopies(5) },
        crop = HelpCrop.KEYBOARD, labels = "=1" to "=5", aboveDp = 60,
    ),
    gallery(
        "keypress_hint_source_title",
        "keypress_hint_source_hold" to keysThaiHints(CornerHintSource.LONG_PRESS),
        "keypress_hint_source_shift" to keysThaiHints(CornerHintSource.SHIFT),
    ),
    gallery(
        "keypress_shift_hints_title",
        "keypress_shift_hints_hide" to keysShifted { repo.setShiftHints(ShiftHintMode.HIDE); keysLayout { it.keysCapitalFirst() } },
        "keypress_shift_hints_next" to keysShifted { repo.setShiftHints(ShiftHintMode.NEXT_OR_HIDE); keysLayout { it.keysCapitalFirst() } },
        "keypress_shift_hints_keep" to keysShifted { repo.setShiftHints(ShiftHintMode.KEEP); keysLayout { it.keysCapitalFirst() } },
    ),
    toggle(
        "keypress_native_letters_title",
        KbShot("", seed = { layout(BuiltInLayouts.FRENCH_ID); repo.setNumberRow(false) }, steps = { hold("u") }),
        crop = HelpCrop.KEYBOARD, aboveDp = 96,
    ) { setNativeLettersFirst(it) },
    toggle(
        "keypress_other_languages_letters_title",
        KbShot("", seed = {
            repo.setEnabledLayoutIds(listOf(BuiltInLayouts.QWERTY_ID, AssetLayouts.TR_TURKISH_Q_ID))
            repo.setActiveLayoutId(BuiltInLayouts.QWERTY_ID)
        }, steps = { hold("s") }),
        crop = HelpCrop.KEYBOARD, aboveDp = 96,
    ) { setOtherLanguagesLetters(it) },
    compare(
        "keypress_currency_keys_title",
        typed {
            keysSymbols()
            keysHold("$", "Dollar sign")
        },
        off = {}, on = { repo.setCurrencyKeys(listOf("₹", "€", "£")) },
        crop = HelpCrop.KEYBOARD, labels = "=As it comes" to "=₹ € £", aboveDp = 96,
    ),
    toggle("keypress_hold_actions_title", typed { hold("a") }, crop = HelpCrop.KEYBOARD, aboveDp = 140) { setLongPressASelectAll(it) },
    gallery(
        "keypress_hold_action_position_title",
        "keypress_hold_action_position_first" to typed { hold("a") }.seededWith { repo.setLongPressActionPosition(0) },
        "keypress_hold_action_position_last" to typed { hold("a") }.seededWith { repo.setLongPressActionPosition(-1) },
        aboveDp = 140,
    ),
    toggle(
        "keypress_globe_drag_title",
        KbShot("", seed = {
            repo.setEnabledLayoutIds(listOf(BuiltInLayouts.QWERTY_ID, BuiltInLayouts.FRENCH_ID))
            repo.setActiveLayoutId(BuiltInLayouts.QWERTY_ID)
            // As it ships the emoji key stands where the globe would.
            repo.setGlobeAsEmoji(false)
        }, steps = { keysSlideTo("Switch language", "c") }),
        crop = HelpCrop.KEYBOARD, aboveDp = 40,
    ) { setGlobeDragShortcuts(it) },
)

private fun keysAlternateOrder(vararg order: AlternateGroup) = keysHoldE.seededWith {
    repo.setNumberRow(false)
    repo.setShiftedPopupKeys(true)
    repo.setAlternatesOrder(order.toList())
}

/** "hello" and a space tapped on the keys, caught while what they typed is still rising. */
private fun keysPops(mode: PopTextMode) = KbShot("", seed = {
    repo.setPopText(mode)
    // Words alone on the strip: one of the emoji for "hello" is missing from the font here.
    repo.setEmojiPrediction(false)
}, steps = {
    type("hell")
    keysNode("o").performClick()
    hold(80L)
    keysNode("Space").performClick()
    press("Shift", 160)
})

private fun keysThaiHints(source: CornerHintSource) = KbShot("", seed = {
    layout(KEYS_THAI)
    repo.setCornerHintSource(source)
})

/** Shift on, over what [seed] sets up. */
private fun keysShifted(seed: suspend Seed.() -> Unit) = KbShot("", seed = seed, steps = { keysShift() })

// ---------------------------------------------------------------- the layout editor's switches

private val keysEditorShots: List<HelpShot> = listOf(
    compare(
        "layout_editor_hold_as_laid_out_title", typed { hold("a") },
        off = { keysOwnHold(false) }, on = { keysOwnHold(true) },
        crop = HelpCrop.KEYBOARD, aboveDp = 140,
    ),
    compare(
        "layout_editor_flick_hints_title",
        off = { keysLayout(KEYS_ENGLISH_FLICK) { spec -> spec.keysLetters { it.copy(flickHints = false) } } },
        on = { keysLayout(KEYS_ENGLISH_FLICK) { spec -> spec.keysLetters { it.copy(flickHints = true) } } },
        crop = HelpCrop.KEYBOARD,
    ),
    compare(
        "layout_rules_sets_group", typed { type("caesar") },
        off = { keysLayout { it.copy(ruleSets = null) } }, on = { keysLayout { it.copy(ruleSets = listOf("latin_ligatures")) } },
        crop = HelpCrop.TEXT,
    ),
    still(
        "layout_editor_your_layouts_title",
        KbShot("", seed = {
            keysLayout { spec ->
                spec.keysLetters { layer ->
                    layer.copy(
                        rows = layer.rows + listOf(
                            listOf(
                                Key("Undo", action = KeyAction.Tool(ToolbarTool.UNDO), width = 2f),
                                Key("—"), Key("★"), Key("€"), Key("°"), Key("→"), Key("½"),
                                Key("Paste", action = KeyAction.Edit(TextEditAction.PASTE), width = 2f),
                            ),
                        ),
                    )
                }
            }
        }),
    ),
    still(
        "layout_editor_secondary_title",
        KbShot("", seed = { keysArrowsPad() }, steps = {
            key(Key(label = "", action = KeyAction.Layout(KEYS_ARROWS_PAD)))
            settle()
        }),
    ),
    compare(
        "layout_editor_bottom_row_laid_out_title", KbShot("", seed = { repo.setBottomRowPreset(BottomRowPreset.MINIMAL) }),
        off = { keysLayout { spec -> spec.keysLetters { it.copy(bottomRowAsLaidOut = false) } } },
        on = { keysLayout { spec -> spec.keysLetters { it.copy(bottomRowAsLaidOut = true) } } },
    ),
    gallery(
        "layout_editor_composer_title",
        "layout_editor_composer_none" to keysComposed(ComposerType.NONE),
        "layout_editor_composer_telex" to keysComposed(ComposerType.TELEX),
        crop = HelpCrop.TEXT,
    ),
    compare(
        "layout_editor_repeat_hold_title", KbShot("", steps = { keysHold("★", millis = 900) }),
        off = { keysWithExtra(Key("★", repeatOnHold = false)) }, on = { keysWithExtra(Key("★", repeatOnHold = true)) },
        crop = HelpCrop.TEXT,
    ),
    compare(
        "layout_editor_icon_beside_label_title",
        off = { keysSpaceIcon(false) }, on = { keysSpaceIcon(true) },
    ),
    compare(
        "layout_editor_kana_variant_title", typed { type("か") },
        off = { keysKana(false) }, on = { keysKana(true) },
        crop = HelpCrop.KEYBOARD,
    ),
    gallery(
        "layout_editor_hint_title",
        "layout_editor_hint_always" to KbShot("", seed = {
            repo.setLongPressHints(false)
            keysLayout { spec -> spec.keysOne("d") { it.copy(forceHint = true) } }
        }),
        "layout_editor_hint_never" to KbShot("", seed = { keysLayout { spec -> spec.keysOne("d") { it.copy(hideHint = true) } } }),
    ),
    gallery(
        "layout_editor_key_hint_source_title",
        // Hints at twice their size: one corner of one key is all that differs.
        "keypress_hint_source_hold" to KbShot("", seed = {
            repo.setHintFontScale(2f)
            keysLayout(KEYS_THAI) { spec -> spec.keysOne("ฟ") { it.copy(hintSource = CornerHintSource.LONG_PRESS) } }
        }),
        "keypress_hint_source_shift" to KbShot("", seed = {
            repo.setHintFontScale(2f)
            keysLayout(KEYS_THAI) { spec -> spec.keysOne("ฟ") { it.copy(hintSource = CornerHintSource.SHIFT) } }
        }),
        crop = HelpCrop.DIFF,
    ),
    compare(
        "layout_editor_corner_hints_title",
        off = { keysLayout { it.copy(cornerHints = false) } }, on = { keysLayout { it.copy(cornerHints = true) } },
        crop = HelpCrop.KEYBOARD, labels = "layout_editor_corner_hints_off" to "layout_editor_corner_hints_on",
    ),
    gallery(
        "layout_editor_hint_source_title",
        "keypress_hint_source_hold" to KbShot("", seed = { keysLayout(KEYS_THAI) { it.copy(cornerHintSource = CornerHintSource.LONG_PRESS) } }),
        "keypress_hint_source_shift" to KbShot("", seed = { keysLayout(KEYS_THAI) { it.copy(cornerHintSource = CornerHintSource.SHIFT) } }),
    ),
    gallery(
        "layout_editor_shift_hints_title",
        "keypress_shift_hints_hide" to keysShifted { keysLayout { it.keysCapitalFirst().copy(shiftCornerHintMode = ShiftHintMode.HIDE) } },
        "keypress_shift_hints_next" to
            keysShifted { keysLayout { it.keysCapitalFirst().copy(shiftCornerHintMode = ShiftHintMode.NEXT_OR_HIDE) } },
        "keypress_shift_hints_keep" to keysShifted { keysLayout { it.keysCapitalFirst().copy(shiftCornerHintMode = ShiftHintMode.KEEP) } },
    ),
    compare(
        "layout_editor_fill_rows_title",
        off = { keysLayout { it.copy(appearance = LayoutAppearance(fillRows = false)) } },
        on = { keysLayout { it.copy(appearance = LayoutAppearance(fillRows = true)) } },
        crop = HelpCrop.KEYBOARD, labels = "layout_editor_fill_rows_off" to "layout_editor_fill_rows_on",
    ),
    compare(
        "layout_editor_alternate_columns_title", typed { hold("a") },
        off = { keysLayout { spec -> spec.keysOne("a") { it.copy(alternateColumns = 3) } } },
        on = { keysLayout { spec -> spec.keysOne("a") { it.copy(alternateColumns = 6) } } },
        crop = HelpCrop.KEYBOARD, labels = "=3" to "=6", aboveDp = 140,
    ),
    gallery(
        "layout_editor_action_position_title",
        "keypress_hold_action_position_first" to typed { hold("d") }.seededWith { keysActionAt(0) },
        "keypress_hold_action_position_last" to typed { hold("d") }.seededWith { keysActionAt(null) },
        aboveDp = 140,
    ),
    gallery(
        "layout_editor_role_title",
        "layout_editor_role_comma" to keysCommaRole(KeyRole.Comma),
        "layout_editor_role_plain" to keysCommaRole(KeyRole.Plain),
        crop = HelpCrop.DIFF,
    ),
    gallery(
        "layout_editor_key_screen_title",
        "layout_editor_key_screen_always" to KbShot("", seed = { keysWithExtra(Key("★", showOn = KeyScreen.ALWAYS)) }),
        "layout_editor_key_screen_landscape" to KbShot("", seed = { keysWithExtra(Key("★", showOn = KeyScreen.LANDSCAPE)) }),
        crop = HelpCrop.DIFF,
    ),
    compare(
        "layout_editor_hex_grid_title",
        // Rows cut to fit a honeycomb: QWERTY's own do not all step half a key.
        KbShot("", seed = { repo.setNumberRow(false) }),
        off = { keysLayout("asset_en_hex_qwerty") { it.copy(grid = null) } },
        on = { keysLayout("asset_en_hex_qwerty") { it.copy(grid = "hex") } },
        crop = HelpCrop.KEYBOARD,
    ),
)

/** An email box on a QWERTY whose comma key plays [role]. */
private fun keysCommaRole(role: KeyRole) = KbShot("", kind = "email", seed = {
    // Kept as laid out, or the bottom row seats a plain comma somewhere else.
    keysLayout { spec -> spec.keysLetters { it.copy(bottomRowAsLaidOut = true) }.keysOne(",") { it.copy(role = role) } }
})

/** An a that holds three characters of the user's choice, its popup kept to them when [only]. */
private suspend fun Seed.keysOwnHold(only: Boolean) =
    keysLayout { spec -> spec.keysOne("a") { it.copy(longPress = listOf("@", "ª", "æ"), holdAsLaidOut = only) } }

private suspend fun Seed.keysActionAt(position: Int?) = keysLayout { spec ->
    spec.keysOne("d") {
        it.copy(
            longPress = listOf("$", "ð", "ď"),
            actionAlternates = listOf(KeyAlternate(KeyAction.Edit(TextEditAction.PASTE), label = "Paste")),
            actionAlternatesAt = position,
        )
    }
}

/** QWERTY read as [composer] reads it, with "tieengs" typed on it. */
private fun keysComposed(composer: ComposerType) = KbShot("", seed = {
    keysLayout { it.copy(langId = "vi", composer = composer) }
}, steps = { type("tieengs Vieetj") })

private suspend fun Seed.keysSpaceIcon(name: Boolean) = keysLayout { spec ->
    spec.keysEach { if (it.action == KeyAction.Space) it.copy(icon = "mic", iconBesideLabel = name) else it }
}

/** The Japanese flick pad with its ^_^ key turning into 小゛゜ or staying as it is. */
private suspend fun Seed.keysKana(turns: Boolean) = keysLayout("asset_ja_flick") { spec ->
    spec.keysOne("^_^") { it.copy(kanaVariantWhileComposing = turns) }
}

private const val KEYS_ARROWS_PAD = "layout_help_arrows"

/** A small layout of arrows and marks that opens over the letters. */
private suspend fun Seed.keysArrowsPad() {
    val rows = listOf(
        "← ↑ → ↓ ↔ ↕ ↖ ↗".split(" ").map { Key(it) },
        "★ ☆ ♥ ♦ ♣ ♠ ♪ ♫".split(" ").map { Key(it) },
        "½ ¼ ¾ ° ± × ÷ ≈".split(" ").map { Key(it) },
        listOf(
            Key("ABC", action = KeyAction.Letters, width = 1.5f),
            Key(" ", action = KeyAction.Space, width = 5f),
            Key("⌫", action = KeyAction.Delete, width = 1.5f),
        ),
    )
    repo.upsertCustomLayout(
        LayoutSpec(
            id = KEYS_ARROWS_PAD,
            name = "Arrows and marks",
            secondary = true,
            layers = mapOf(LayoutLayer.LETTERS.key to LayerSpec(rows)),
        ),
    )
}

/** The half of [HELP_KEYS] about shapes, backspace, held keys and the layout editor. */
internal val HELP_KEYS_2: List<HelpShot> = keysShapeShots + keysDeleteShots + keysHoldShots + keysEditorShots
