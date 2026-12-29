package com.wasimaster.wmkeyboard.docshots

import com.wasimaster.wmkeyboard.core.layout.FlickDirection
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.layout.KeyAlternate
import com.wasimaster.wmkeyboard.core.layout.KeySwipePreset
import com.wasimaster.wmkeyboard.core.layout.SwipeDirection
import com.wasimaster.wmkeyboard.core.layout.plusPreset
import com.wasimaster.wmkeyboard.core.prediction.OctopusKind
import com.wasimaster.wmkeyboard.core.settings.GlideApostropheKey
import com.wasimaster.wmkeyboard.core.settings.GlidePauseLetters
import com.wasimaster.wmkeyboard.core.settings.GlidePickerSensitivity
import com.wasimaster.wmkeyboard.core.settings.GlideTrailColor
import com.wasimaster.wmkeyboard.core.settings.LanguagePickerStyle
import com.wasimaster.wmkeyboard.core.settings.LetterSwipeAction
import com.wasimaster.wmkeyboard.core.settings.OctopusDuringGlide
import com.wasimaster.wmkeyboard.core.settings.OctopusFlickSensitivity
import com.wasimaster.wmkeyboard.core.settings.OneFingerDelete
import com.wasimaster.wmkeyboard.core.settings.RetypeTarget
import com.wasimaster.wmkeyboard.core.settings.ShiftGlideMode
import com.wasimaster.wmkeyboard.core.settings.SpaceSwipeAction
import com.wasimaster.wmkeyboard.core.settings.SpaceSwipeUp
import com.wasimaster.wmkeyboard.core.settings.TextEditAction
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.core.settings.TwoThumbBackspace
import com.wasimaster.wmkeyboard.core.settings.TwoThumbWordEnd
import com.wasimaster.wmkeyboard.ime.HandwritingStatus
import com.wasimaster.wmkeyboard.ime.PanelMode

// ---------------------------------------------------------------- states

/** A letter key's flick types [text]. */
private fun glideMark(text: String) = KeyAlternate(KeyAction.Text, label = text)

private val glideDelete = Key(label = "", action = KeyAction.Delete)

/** Glide typing on, with nothing that stops a stroke to ask about it and no wait after a tap. */
private val glideOn: suspend Seed.() -> Unit = {
    repo.setGestureTyping(true)
    repo.setGestureAmbiguityPicker(false)
    repo.setGesturePostTypeCooldownMs(0)
    repo.setGestureTrailDurationMs(900)
}

/** Glide typing on and [steps] run. */
private fun glideWith(steps: KbSteps.() -> Unit) = KbShot("", seed = glideOn, steps = steps)

/** A glide of "hello" under way: the trail behind the finger, the word over it. */
private val glideHello = glideWith { glideStroke("hello", lift = false) }

/** Glide typing off, for the gestures that need the letters to themselves. */
private fun glideOff(text: String? = null, steps: KbSteps.() -> Unit) =
    KbShot("", text = text, seed = { repo.setGestureTyping(false) }, steps = steps)

/** Two-thumb typing on, its words ended by [end] after a pause of 300 ms, and no space taken back. */
private fun glideThumbs(end: TwoThumbWordEnd, steps: KbSteps.() -> Unit) = KbShot("", seed = {
    glideOn()
    repo.setGestureTwoThumb(true)
    repo.setGestureTwoThumbWordEnd(end)
    repo.setGestureTwoThumbPauseMs(300)
    repo.setGestureTwoThumbTapPauseMs(300)
    repo.setGestureTwoThumbOneLetterPauseMs(300)
    repo.setGestureTwoThumbRetractWindowMs(0)
}, steps = steps)

/** "together" as two gestures, taps then a swipe, and one Backspace on it. */
private fun glideThumbBackspace(action: TwoThumbBackspace) = glideThumbs(TwoThumbWordEnd.SPACE) {
    type("to")
    glideStroke("gether")
    key(glideDelete)
    settle()
}.seededWith { repo.setGestureTwoThumbBackspace(action) }

/** A quick spacebar swipe moves the cursor, which the field takes straight from the keyboard. */
private val glideCursorSlot: suspend Seed.() -> Unit = {
    repo.setSpaceShortSwipe(SpaceSwipeAction.CURSOR)
    repo.setSpaceCursorDirect(true)
}

private const val GLIDE_LINE = "see you at the station tonight"

/** The spacebar swiped [dx] px with the cursor at the end of a line, and a mark left where it stopped. */
private fun glideCursor(dx: Float, rest: Long = 0) = KbShot("", text = GLIDE_LINE, seed = glideCursorSlot, steps = {
    glideCaretToEnd()
    glideSwipe("Space", dx, rest = rest)
    glideMarkCaret()
})

/** The same swipe with the finger still down. */
private fun glideCursorHeld(dx: Float, dy: Float = 0f) =
    KbShot("", text = GLIDE_LINE, seed = glideCursorSlot, steps = {
        glideCaretToEnd()
        glideSwipe("Space", dx, dy, lift = false)
    })

private suspend fun Seed.glideLanguages(vararg ids: String, active: String = ids.first()) {
    repo.setEnabledLayoutIds(ids.toList())
    repo.setActiveLayoutId(active)
}

private val glideThree: suspend Seed.() -> Unit = {
    glideLanguages("builtin_qwerty", "builtin_avro", "builtin_probhat", active = "builtin_probhat")
}

private val glideFive: suspend Seed.() -> Unit = {
    glideLanguages("builtin_qwerty", "builtin_avro", "builtin_probhat", "builtin_jatiya", "asset_fancy")
}

/** Words over the keys, with the letters free for a flick. */
private fun glideWords(steps: KbSteps.() -> Unit) = KbShot("", seed = {
    repo.setGestureTyping(false)
    repo.setOctopusEnabled(true)
}, steps = steps)

// ---------------------------------------------------------------- flicks and swipes

private val glideFlicks: List<HelpShot> = listOf(
    toggle(
        "typing_symbol_chords_title",
        KbShot("", seed = {
            repo.setSymbolsLongPressNumpad(false)
            repo.setSymbolChord("a", KeyAlternate(KeyAction.Edit(TextEditAction.SELECT_ALL)))
            repo.setSymbolChord("c", KeyAlternate(KeyAction.Edit(TextEditAction.COPY)))
            repo.setSymbolChord("v", KeyAlternate(KeyAction.Edit(TextEditAction.PASTE)))
            repo.setSymbolChord("z", KeyAlternate(KeyAction.Tool(ToolbarTool.UNDO)))
        }, steps = { hold("?123") }),
        crop = HelpCrop.KEYBOARD,
    ) { setSymbolChords(it) },
    toggle(
        "typing_finger_swipes_title",
        glideOff("see you at six") {
            glideCaretToEnd()
            glideFingers("f", "j", 0f, -220f, 0f, -220f)
        },
        crop = HelpCrop.TEXT,
    ) { setMultiFingerSwipes(it) },
    toggle(
        "typing_pinch_gestures_title",
        glideOff { glideFingers("f", "j", -220f, 0f, 220f, 0f) },
        crop = HelpCrop.KEYBOARD,
    ) { setPinchGestures(it) },
    toggle(
        "typing_hint_flick_title",
        // The @ in the corner of the a. With the row of digits up, a letter of the first row has no hint to type.
        glideOff { type("sam"); glideSwipe("a", 0f, 100f, millis = 96) },
        crop = HelpCrop.TEXT,
    ) { setHintFlick(it) },
    toggle(
        "typing_capital_flick_title",
        glideOff { glideSwipe("h", 0f, -100f, millis = 96); type("ello") },
        crop = HelpCrop.TEXT,
    ) { setCapitalFlick(it) },
    toggle(
        "typing_lowercase_flick_title",
        // The first letter of an empty field has its automatic capital.
        glideOff { glideSwipe("h", 0f, 100f, millis = 96); type("ello") }
            .seededWith { repo.setAutoCapitalizeAnyField(true) },
        crop = HelpCrop.TEXT,
    ) { setLowercaseFlick(it) },
    toggle(
        "typing_divided_flick_title",
        KbShot("", seed = {
            layout("asset_en_hex_large")
            repo.setKeySwipe("e", FlickDirection.UP, glideMark("!"))
            repo.setKeySwipe("a", FlickDirection.UP, glideMark("@"))
            repo.setKeySwipe("r", FlickDirection.UP, glideMark("?"))
            repo.setKeySwipe("g", FlickDirection.UP, glideMark("&"))
            repo.setKeySwipe("u", FlickDirection.UP, glideMark("#"))
            repo.setKeySwipe("o", FlickDirection.UP, glideMark("-"))
        }),
        crop = HelpCrop.KEYBOARD,
    ) { setDividedFlickKeys(it) },
    toggle(
        "typing_flick_popup_title",
        KbShot("", seed = { layout("asset_en_flick") }, steps = { glideSwipe("o", 90f, 0f, lift = false) }),
        crop = HelpCrop.KEYBOARD, aboveDp = 60,
    ) { setFlickPopup(it) },
    toggle(
        "typing_swipe_only_tap_title",
        KbShot("", seed = { layout("asset_en_unexpected_qwerty") }, steps = {
            pause(800)
            // The arms go again by themselves in a moment.
            glideFreeze()
            glideTapRightOfSpace()
            // They open in a window of their own, a few frames after the tap.
            hold(500L)
        }),
        crop = HelpCrop.KEYBOARD,
    ) { setSwipeOnlyTapShowsArms(it) },
    compare(
        "typing_flick_distance_title",
        KbShot("", seed = {
            layout("asset_en_flick")
            repo.setGestureTyping(false)
        }, steps = { glideSwipe("o", 70f, 0f) }),
        off = { repo.setFlickDistanceDp(12) }, on = { repo.setFlickDistanceDp(40) },
        crop = HelpCrop.TEXT, labels = "=12 dp" to "=40 dp",
    ),
    compare(
        "typing_flick_reach_title",
        glideWith { glideStroke("wer") }.seededWith { repo.setKeySwipe("w", FlickDirection.RIGHT, glideMark("@")) },
        off = { repo.setFlickReachPct(80) }, on = { repo.setFlickReachPct(200) },
        crop = HelpCrop.TEXT, labels = "=80%" to "=200%",
    ),
    toggle(
        "typing_flick_onto_letter_title",
        glideWith { glideStroke("we") }.seededWith { repo.setKeySwipe("w", FlickDirection.RIGHT, glideMark("@")) },
        crop = HelpCrop.TEXT,
    ) { setFlickOntoLetterGlides(it) },
    compare(
        "typing_possessive_swipe_title",
        // A short hold on the comma types its "!": without the setting the stroke would read as one.
        glideWith { type("developer"); glideStroke(",s") }.seededWith { repo.setLongPressDelayMs(1500) },
        off = { repo.setGesturePossessiveKey(GlideApostropheKey.OFF) },
        on = { repo.setGesturePossessiveKey(GlideApostropheKey.COMMA) },
        crop = HelpCrop.TEXT, labels = "typing_glide_apostrophe_off_label" to "typing_glide_apostrophe_comma_label",
    ),
    toggle(
        "typing_edge_swipe_back_title",
        typed { panel(PanelMode.CLIPBOARD); glideFromEdge(400f) },
        crop = HelpCrop.KEYBOARD,
    ) { setEdgeSwipeBack(it) },
    toggle(
        "typing_key_swipes_title",
        KbShot("", seed = {
            repo.editKeySwipes { it.plusPreset(KeySwipePreset.NUMBERS).plusPreset(KeySwipePreset.SYMBOLS) }
        }),
        crop = HelpCrop.KEYBOARD,
    ) { setKeySwipesOn(it) },
    toggle(
        "typing_one_finger_swipes_title",
        glideOff { type("see you later"); glideSwipe("l", -260f, 0f, millis = 96) },
        crop = HelpCrop.TEXT,
    ) { setOneFingerSwipes(it) },
    gallery(
        "typing_one_finger_delete_title",
        "common_off" to glideDeleteSwipe(OneFingerDelete.OFF),
        "typing_backspace_unit_character" to glideDeleteSwipe(OneFingerDelete.LETTERS),
        "typing_backspace_unit_word" to glideDeleteSwipe(OneFingerDelete.WORDS),
        crop = HelpCrop.TEXT,
    ),
    toggle(
        "typing_one_finger_symbols_title",
        glideOff {
            type("see you later ")
            key(Key(label = "?123", action = KeyAction.Symbols))
            settle()
            glideSwipe("6", -260f, 0f, millis = 96)
        }.seededWith { repo.setOneFingerSwipes(true) },
        crop = HelpCrop.TEXT,
    ) { setOneFingerOnSymbols(it) },
    compare(
        "typing_one_finger_distance_title",
        glideOff { type("see you later"); glideSwipe("l", -160f, 0f, millis = 96) }
            .seededWith { repo.setOneFingerSwipes(true) },
        off = { repo.setOneFingerDistanceDp(24) }, on = { repo.setOneFingerDistanceDp(96) },
        crop = HelpCrop.TEXT, labels = "=24 dp" to "=96 dp",
    ),
)

/** A swipe left that keeps going, with [unit] deleted as it does. */
private fun glideDeleteSwipe(unit: OneFingerDelete) = glideOff {
    type("see you later at the station")
    glideSwipeOn("l", -230f, -300f)
}.seededWith {
    repo.setOneFingerSwipes(true)
    // Swipe left deletes a word of its own accord, which would show with this off.
    repo.setOneFingerSwipe(SwipeDirection.LEFT, KeyAlternate(KeyAction.None))
    // With this off nothing takes the finger, and so slow a one would be a hold on the L, which types its bracket.
    if (unit == OneFingerDelete.OFF) repo.setLongPressDelayMs(3000)
    repo.setOneFingerDelete(unit)
}

// ---------------------------------------------------------------- words over the keys

private val glideOctopus: List<HelpShot> = listOf(
    gallery(
        "typing_octopus_kinds_title",
        "typing_octopus_kind_completion" to glideWords { type("hel"); pause(1500) }
            .seededWith { repo.setOctopusKinds(setOf(OctopusKind.COMPLETION)) },
        "typing_octopus_kind_correction" to glideWords { type("thsnk"); pause(1500) }
            .seededWith { repo.setOctopusKinds(setOf(OctopusKind.CORRECTION)) },
        "typing_octopus_kind_next_word" to glideWords { type("see you "); pause(1500) }
            .seededWith { repo.setOctopusKinds(setOf(OctopusKind.NEXT_WORD)) },
    ),
    compare(
        "typing_octopus_glide_title", glideHello.seededWith { repo.setOctopusEnabled(true) },
        off = { repo.setOctopusDuringGlide(OctopusDuringGlide.NOTHING) },
        on = { repo.setOctopusDuringGlide(OctopusDuringGlide.ALTERNATES) },
        crop = HelpCrop.KEYBOARD,
        labels = "core_settings_octopus_glide_nothing_label" to "core_settings_octopus_glide_alternates_label",
    ),
    toggle(
        "typing_octopus_flick_title",
        glideWords { type("hel"); pause(1500); glideSwipe("l", 0f, -150f, millis = 96) },
        crop = HelpCrop.TEXT,
    ) { setOctopusFlickCommits(it) },
    compare(
        "typing_octopus_sensitivity_title",
        glideWords { type("hel"); pause(1500); glideSwipe("l", -110f, -140f, millis = 96) },
        off = { repo.setOctopusFlickSensitivity(OctopusFlickSensitivity.STRICT) },
        on = { repo.setOctopusFlickSensitivity(OctopusFlickSensitivity.RELAXED) },
        crop = HelpCrop.TEXT,
        labels = "core_settings_octopus_flick_strict_label" to "core_settings_octopus_flick_relaxed_label",
    ),
    toggle(
        "typing_octopus_tap_title",
        glideWords { type("hel"); pause(1500); glideTapTop("l") },
        crop = HelpCrop.TEXT,
    ) { setOctopusTapCommits(it) },
    toggle(
        // A word with the letter that this board keeps behind a hold on e.
        "typing_octopus_long_press_title",
        glideWords { type("caf"); pause(1500) }.seededWith {
            lexicon("caf\u00e9" to 220)
            // With the plain e words hidden, the key is bare with this off; "cafe" there differed by one accent.
            blacklist("/cafe.*/")
        },
        crop = HelpCrop.KEYBOARD,
    ) { setOctopusLongPressKeys(it) },
)

// ---------------------------------------------------------------- glide typing

private val glideStrokes: List<HelpShot> = listOf(
    still("typing_group_glide_title", glideHello, aboveDp = 24),
    gallery(
        "typing_letter_swipe_action_title",
        "typing_letter_swipe_type_words_label" to
            glideHello.seededWith { repo.setLetterSwipeAction(LetterSwipeAction.TYPE_WORDS) },
        // The ink is drawn only once the handwriting model, a download, is ready.
        "typing_letter_swipe_handwrite_label" to
            glideWith {
                typingState { it.copy(handwriting = it.handwriting.copy(status = HandwritingStatus.READY)) }
                glideStroke("hello", lift = false)
            }.seededWith { repo.setLetterSwipeAction(LetterSwipeAction.HANDWRITE) },
        "typing_letter_swipe_select_key_label" to
            glideHello.seededWith { repo.setLetterSwipeAction(LetterSwipeAction.SELECT_KEY) },
        aboveDp = 24,
    ),
    toggle(
        "typing_space_glide_multiword_title", glideWith { glideStroke("good day") }, crop = HelpCrop.TEXT,
    ) { setGestureSpaceMultiWord(it) },
    toggle(
        "typing_swipe_continues_typed_title", glideWith { type("to"); glideStroke("gether") }, crop = HelpCrop.TEXT,
    ) { setGestureSwipeContinuesTyped(it) },
    toggle(
        // Two letters after Shift: with the way there and back cut out, one would leave no stroke to read.
        "typing_shift_glide_capitals_title", glideWith { glideStroke("a^nd") }, crop = HelpCrop.TEXT,
    ) { setGestureShiftCapitals(it) },
    compare(
        "typing_shift_glide_mode_title",
        // Once over Shift after the n: "And" for the word, "aNd" for the letter.
        glideWith { glideStroke("an^d") }.seededWith { repo.setGestureShiftCapitals(true) },
        off = { repo.setGestureShiftGlideMode(ShiftGlideMode.WORD) },
        on = { repo.setGestureShiftGlideMode(ShiftGlideMode.LETTER) },
        crop = HelpCrop.TEXT, labels = "typing_shift_glide_mode_word_label" to "typing_shift_glide_mode_letter_label",
    ),
    toggle(
        // A word that ends next to Delete, so the last leg adds no letter where the setting is off.
        "typing_glide_edit_targets_title", glideWith { type("the "); glideStroke("room<") }, crop = HelpCrop.TEXT,
    ) { setGestureEditTargets(it) },
    toggle(
        "typing_glide_picker_title", glideAsking(GlidePickerSensitivity.EVERY_PAUSE),
        crop = HelpCrop.KEYBOARD, aboveDp = 48,
    ) { setGestureAmbiguityPicker(it) },
    compare(
        "typing_glide_picker_sensitivity_title",
        glideAsking(GlidePickerSensitivity.NEAR_TIES).seededWith { repo.setGesturePickerHoldToAsk(false) },
        off = { repo.setGesturePickerSensitivity(GlidePickerSensitivity.NEAR_TIES) },
        on = { repo.setGesturePickerSensitivity(GlidePickerSensitivity.EVERY_PAUSE) },
        crop = HelpCrop.KEYBOARD, aboveDp = 48,
        labels = "core_settings_glide_picker_near_ties_label" to "core_settings_glide_picker_every_pause_label",
    ),
    toggle(
        "typing_glide_picker_hold_title", glideAsking(GlidePickerSensitivity.NEAR_TIES),
        crop = HelpCrop.KEYBOARD, aboveDp = 48,
    ) { setGesturePickerHoldToAsk(it) },
    compare(
        "typing_glide_picker_choices_title", glideAsking(GlidePickerSensitivity.EVERY_PAUSE),
        off = { repo.setGesturePickerChoices(2) }, on = { repo.setGesturePickerChoices(5) },
        crop = HelpCrop.KEYBOARD, labels = "=2" to "=5", aboveDp = 48,
    ),
    toggle(
        "typing_glide_pause_letters_title",
        glideWith { glideStroke("he", lift = false); glideRest() }
            .seededWith { repo.setGesturePauseLetterSource(GlidePauseLetters.ALTERNATES) },
        crop = HelpCrop.KEYBOARD, aboveDp = 48,
    ) { setGesturePauseLetters(it) },
    compare(
        "typing_glide_pause_letter_source_title",
        glideWith { glideStroke("te", lift = false); glideRest() }.seededWith {
            repo.setGesturePauseLetters(true)
            repo.setKeySwipe("e", FlickDirection.UP, glideMark("é"))
            repo.setKeySwipe("e", FlickDirection.LEFT, glideMark("è"))
        },
        off = { repo.setGesturePauseLetterSource(GlidePauseLetters.FLICKS) },
        on = { repo.setGesturePauseLetterSource(GlidePauseLetters.ALTERNATES) },
        crop = HelpCrop.KEYBOARD, aboveDp = 48,
        labels = "core_settings_glide_pause_letters_flicks_label" to "core_settings_glide_pause_letters_alternates_label",
    ),
    toggle(
        "typing_glide_hold_first_letter_title",
        glideWith { glide("e", lift = false); glideRest() }.seededWith {
            repo.setGesturePauseLetters(true)
            repo.setGesturePauseLetterSource(GlidePauseLetters.ALTERNATES)
        },
        crop = HelpCrop.KEYBOARD, aboveDp = 48,
    ) { setGestureHoldFirstLetter(it) },
    toggle(
        "typing_space_after_glide_title", glideWith { glideStroke("hello"); type("you") }, crop = HelpCrop.TEXT,
    ) { setGestureAutoSpace(it) },
    toggle(
        "typing_space_before_glide_title", glideWith { type("say"); glideStroke("hello") }, crop = HelpCrop.TEXT,
    ) { setGestureAutoSpaceBefore(it) },
    toggle(
        "typing_glide_backspace_undo_title",
        glideWith { type("say "); glideStroke("hello"); key(glideDelete); settle() },
        crop = HelpCrop.TEXT,
    ) { setGestureBackspaceUndoesGlide(it) },
    compare(
        "typing_glide_apostrophe_title", glideWith { glideStroke("it,s") },
        off = { repo.setGestureApostropheKey(GlideApostropheKey.OFF) },
        on = { repo.setGestureApostropheKey(GlideApostropheKey.COMMA) },
        crop = HelpCrop.TEXT, labels = "typing_glide_apostrophe_off_label" to "typing_glide_apostrophe_comma_label",
    ),
    toggle(
        "typing_glide_next_words_title", glideWith { type("see "); typingEcho(); glideStroke("you"); pause(1500) },
        crop = HelpCrop.KEYBOARD,
    ) { setGestureNextWordsAfterGlide(it) },
    toggle(
        "typing_glide_loop_title", glideWith { glideStroke("to", loop = true) }, crop = HelpCrop.TEXT,
    ) { setGestureLoopDouble(it) },
)

/** A finger resting at the end of a glide long enough to be asked about it. */
private fun glideAsking(sensitivity: GlidePickerSensitivity) =
    glideWith { glideStroke("hello", lift = false); glideRest() }.seededWith {
        repo.setGestureAmbiguityPicker(true)
        repo.setGesturePickerSensitivity(sensitivity)
    }

private val glideTrails: List<HelpShot> = listOf(
    gallery(
        "typing_trail_style_title",
        "typing_trail_style_thin_label" to glideTrail(6f, 250, 0.45f),
        "typing_trail_style_normal_label" to glideHello.seededWith { repo.setGestureTrailDurationMs(350) },
        "typing_trail_style_bold_label" to glideTrail(16f, 500, 0.75f),
    ),
    compare(
        "typing_trail_color_title", glideHello.seededWith { repo.setGestureTrailWidthDp(12f) },
        off = { repo.setGestureTrailColor(GlideTrailColor.THEME) },
        on = { repo.setGestureTrailColor(GlideTrailColor.RAINBOW) },
        crop = HelpCrop.KEYBOARD, labels = "typing_trail_color_theme_label" to "typing_trail_color_rainbow_label",
    ),
    compare(
        "typing_trail_length_title", glideHello,
        off = { repo.setGestureTrailDurationMs(250) }, on = { repo.setGestureTrailDurationMs(1200) },
        crop = HelpCrop.KEYBOARD, labels = "=250 ms" to "=1200 ms",
    ),
    compare(
        "typing_glide_preview_height_title", glideHello,
        off = { repo.setGestureWordPreviewOffsetYDp(10) }, on = { repo.setGestureWordPreviewOffsetYDp(90) },
        crop = HelpCrop.KEYBOARD, labels = "=10 dp" to "=90 dp", aboveDp = 60,
    ),
    compare(
        "typing_glide_preview_shift_title", glideWith { glideStroke("ought", lift = false) },
        off = { repo.setGestureWordPreviewOffsetXDp(-60) }, on = { repo.setGestureWordPreviewOffsetXDp(60) },
        crop = HelpCrop.KEYBOARD, labels = "=-60 dp" to "=60 dp", aboveDp = 24,
    ),
    compare(
        "typing_glide_preview_size_title", glideHello,
        off = { repo.setGestureWordPreviewFontSp(14) }, on = { repo.setGestureWordPreviewFontSp(30) },
        crop = HelpCrop.KEYBOARD, labels = "=14 sp" to "=30 sp", aboveDp = 40,
    ),
    compare(
        "typing_glide_preview_color_title", glideHello,
        off = { repo.setGestureWordPreviewBackground(null) },
        // Readable under the dark look's white text and the light look's own.
        on = { repo.setGestureWordPreviewBackground(0xFF1E88E5L) },
        crop = HelpCrop.KEYBOARD, labels = "common_default" to "=#1E88E5", aboveDp = 24,
    ),
    compare(
        "typing_glide_preview_text_color_title", glideHello,
        off = { repo.setGestureWordPreviewTextColor(null) },
        on = { repo.setGestureWordPreviewTextColor(0xFFD32F2FL) },
        crop = HelpCrop.KEYBOARD, labels = "common_default" to "=#D32F2F", aboveDp = 24,
    ),
)

private fun glideTrail(width: Float, millis: Int, opacity: Float) = glideHello.seededWith {
    repo.setGestureTrailWidthDp(width)
    repo.setGestureTrailDurationMs(millis)
    repo.setGestureTrailOpacity(opacity)
}

// ---------------------------------------------------------------- two thumbs

private val glideTwoThumbs: List<HelpShot> = listOf(
    toggle(
        "typing_two_thumb_title",
        glideWith { glideBoth("ter", "oik"); hold(300L) }.seededWith {
            repo.setGestureTrailDurationMs(1200)
            repo.setKeyPopup(false)
        },
        crop = HelpCrop.KEYBOARD,
    ) { setGestureTwoThumb(it) },
    compare(
        "typing_two_thumb_word_end_title",
        glideThumbs(TwoThumbWordEnd.SPACE) { glideTaps("good"); hold(700L); glideTaps("day") },
        off = { repo.setGestureTwoThumbWordEnd(TwoThumbWordEnd.SPACE) },
        on = { repo.setGestureTwoThumbWordEnd(TwoThumbWordEnd.ALL_UP) },
        crop = HelpCrop.TEXT,
        labels = "typing_two_thumb_word_end_space_label" to "typing_two_thumb_word_end_all_up_label",
    ),
    compare(
        "typing_two_thumb_pause_title",
        // The second stroke a quarter of a second behind the first.
        glideThumbs(TwoThumbWordEnd.ALL_UP) { glideStroke("so", rest = 0); glide("me") },
        off = { repo.setGestureTwoThumbPauseMs(200) }, on = { repo.setGestureTwoThumbPauseMs(1500) },
        crop = HelpCrop.TEXT, labels = "=200 ms" to "=1500 ms",
    ),
    compare(
        "typing_two_thumb_tap_pause_title",
        glideThumbs(TwoThumbWordEnd.ALL_UP) { glideTaps("so"); hold(600L); glideTaps("me") },
        off = { repo.setGestureTwoThumbTapPauseMs(200) }, on = { repo.setGestureTwoThumbTapPauseMs(1200) },
        crop = HelpCrop.TEXT, labels = "=200 ms" to "=1200 ms",
    ),
    compare(
        "typing_two_thumb_retract_title",
        glideThumbs(TwoThumbWordEnd.ALL_UP) { glideTaps("car"); hold(500L); glideTaps("pet") },
        off = { repo.setGestureTwoThumbRetractWindowMs(0) }, on = { repo.setGestureTwoThumbRetractWindowMs(2000) },
        crop = HelpCrop.TEXT, labels = "=0 ms" to "=2000 ms",
    ),
    toggle(
        "typing_two_thumb_pause_band_title",
        // Inside the pause: the line is gone with the end of it.
        glideThumbs(TwoThumbWordEnd.ALL_UP) { pause(800); glideFreeze(); glideTaps("hello"); hold(300L) }
            .seededWith { repo.setGestureTwoThumbTapPauseMs(1500) },
        crop = HelpCrop.KEYBOARD,
    ) { setGestureTwoThumbPauseBand(it) },
    toggle(
        "typing_two_thumb_pinyin_pause_title",
        docs("languages/cjk-pinyin-candidate-strip").copy(steps = {
            glideTaps("nihao")
            hold(900L)
            pause(1000)
            runCatching { tap("Dismiss") }
        }).seededWith {
            repo.setGestureTyping(true)
            repo.setGestureTwoThumb(true)
            repo.setGestureTwoThumbWordEnd(TwoThumbWordEnd.ALL_UP)
            repo.setGestureTwoThumbTapPauseMs(500)
        },
        crop = HelpCrop.TEXT,
    ) { setGestureTwoThumbPausePinyin(it) },
    gallery(
        "typing_two_thumb_backspace_title",
        "typing_two_thumb_backspace_undo_label" to glideThumbBackspace(TwoThumbBackspace.UNDO_STEP),
        "typing_two_thumb_backspace_character_label" to glideThumbBackspace(TwoThumbBackspace.DELETE_CHARACTER),
        "typing_two_thumb_backspace_retype_label" to glideThumbBackspace(TwoThumbBackspace.RETYPE_WORD),
        crop = HelpCrop.TEXT,
    ),
    toggle(
        "typing_two_thumb_backspace_space_first_title",
        glideThumbs(TwoThumbWordEnd.ALL_UP) {
            type("see ")
            typingEcho()
            glideTaps("you")
            hold(700L)
            // The keyboard takes a word back only where it knows the caret to be.
            typingEcho()
            key(glideDelete)
            settle()
        }
            .seededWith { repo.setGestureTwoThumbBackspace(TwoThumbBackspace.RETYPE_WORD) },
        crop = HelpCrop.TEXT,
    ) { setGestureTwoThumbBackspaceSpaceFirst(it) },
    toggle(
        "typing_two_thumb_backspace_join_first_title",
        glideThumbs(TwoThumbWordEnd.ALL_UP) { glideTaps("car"); hold(500L); glideTaps("p"); key(glideDelete); settle() }
            .seededWith {
                repo.setGestureTwoThumbRetractWindowMs(2000)
                repo.setGestureTwoThumbTapPauseMs(400)
                repo.setGestureTwoThumbBackspace(TwoThumbBackspace.DELETE_CHARACTER)
            },
        crop = HelpCrop.TEXT,
    ) { setGestureTwoThumbBackspaceJoinFirst(it) },
    compare(
        "typing_retype_target_title",
        glideThumbs(TwoThumbWordEnd.SPACE) {
            type("car then")
            glideCaretReport(composing = 4)
            key(glideDelete)
            settle()
        }.seededWith { repo.setGestureTwoThumbBackspace(TwoThumbBackspace.RETYPE_WORD) },
        off = { repo.setGestureRetypeTarget(RetypeTarget.WORD_AT_CARET) },
        on = { repo.setGestureRetypeTarget(RetypeTarget.LAST_FINISHED) },
        crop = HelpCrop.TEXT, labels = "typing_retype_target_caret_label" to "typing_retype_target_finished_label",
    ),
)

// ---------------------------------------------------------------- the spacebar

private val glideSpacebar: List<HelpShot> = listOf(
    gallery(
        "typing_space_short_swipe_title",
        "home_space_swipe_language_label" to glideSlot(SpaceSwipeAction.LANGUAGE, 0),
        "home_space_swipe_cursor_label" to glideSlot(SpaceSwipeAction.CURSOR, 0),
        "home_space_swipe_numpad_label" to glideSlot(SpaceSwipeAction.NUMPAD, 0),
        aboveDp = 90,
    ),
    gallery(
        "typing_space_long_swipe_title",
        "home_space_swipe_cursor_label" to glideSlot(SpaceSwipeAction.CURSOR, 600),
        "home_space_swipe_numpad_label" to glideSlot(SpaceSwipeAction.NUMPAD, 600),
        aboveDp = 90,
    ),
    compare(
        "typing_space_swipe_distance_title",
        KbShot("", seed = {
            glideLanguages("builtin_qwerty", "builtin_avro")
            // Held still under this one, the key stays a key: no language picker comes up over it.
            repo.setSpaceLongSwipe(SpaceSwipeAction.NUMPAD)
        }, steps = {
            glideSwipe("Space", 70f, lift = false)
        }),
        off = { repo.setSpaceSwipeDistanceDp(12) }, on = { repo.setSpaceSwipeDistanceDp(40) },
        crop = HelpCrop.KEYBOARD, labels = "=12 dp" to "=40 dp",
    ),
    gallery(
        "typing_space_swipe_up_title",
        "typing_space_swipe_up_touchpad_label" to glideUp(SpaceSwipeUp.TOUCHPAD),
        "home_space_swipe_numpad_label" to glideUp(SpaceSwipeUp.NUMPAD),
    ),
    toggle(
        "typing_space_cursor_2d_title",
        KbShot("", kind = "multiline", text = "bread and milk\napples\ncoffee beans", seed = glideCursorSlot, steps = {
            glideCaretToEnd()
            glideSwipe("Space", 0f, -290f, millis = 400)
            pause(400)
            glideMarkCaret()
        }),
        crop = HelpCrop.TEXT,
    ) { setSpaceCursor2d(it) },
    compare(
        "typing_space_cursor_step_title", glideCursor(-270f),
        off = { repo.setSpaceCursorStepDp(8) }, on = { repo.setSpaceCursorStepDp(32) },
        crop = HelpCrop.TEXT, labels = "=8 dp" to "=32 dp",
    ),
    toggle(
        "typing_space_cursor_accelerate_title", glideCursor(-440f), crop = HelpCrop.TEXT,
    ) { setSpaceCursorAccelerate(it) },
    compare(
        "typing_space_cursor_top_speed_title",
        glideCursor(-440f).seededWith { repo.setSpaceCursorAccelerate(true) },
        off = { repo.setSpaceCursorTopSpeed(2) }, on = { repo.setSpaceCursorTopSpeed(16) },
        crop = HelpCrop.TEXT, labels = "=2×" to "=16×",
    ),
    toggle(
        "typing_space_cursor_shift_selects_title",
        KbShot("", text = GLIDE_LINE, seed = glideCursorSlot, steps = {
            glideCaretToEnd()
            key(Key(label = "", action = KeyAction.Shift))
            settle()
            glideSwipe("Space", -350f)
        }),
        crop = HelpCrop.TEXT,
    ) { setSpaceCursorShiftSelects(it) },
    toggle(
        "typing_space_cursor_edge_repeat_title", glideCursor(-380f, rest = 1000), crop = HelpCrop.TEXT,
    ) { setSpaceCursorEdgeRepeat(it) },
    toggle(
        "typing_space_cursor_whole_keyboard_title", glideCursorHeld(-200f), crop = HelpCrop.KEYBOARD,
    ) { setSpaceCursorWholeKeyboard(it) },
    toggle(
        "typing_space_cursor_five_zone_title",
        KbShot("", text = GLIDE_LINE, seed = {
            glideCursorSlot()
            repo.setSpaceCursor2d(true)
            repo.setSpaceCursorWholeKeyboard(true)
            repo.setSpaceCursorMagnifier(false)
        }, steps = {
            glideCaretToEnd()
            glideSwipe("Space", 0f, -270f, millis = 400, lift = false)
            glideNudge("Space", -350f, 0f)
        }),
        crop = HelpCrop.KEYBOARD,
    ) { setSpaceCursorFiveZone(it) },
    toggle(
        "typing_space_cursor_magnifier_title", glideCursorHeld(-200f), crop = HelpCrop.KEYBOARD, aboveDp = 110,
    ) { setSpaceCursorMagnifier(it) },
    compare(
        "typing_language_echo_title",
        KbShot("", seed = { glideLanguages("builtin_qwerty", "builtin_probhat") }, steps = {
            pause(800)
            glideFreeze()
            glideSwipe("Space", 180f, millis = 64, settles = false)
            hold(200L)
        }),
        off = { repo.setLanguageEchoMs(0) }, on = { repo.setLanguageEchoMs(1000) },
        crop = HelpCrop.KEYBOARD, labels = "common_off" to "=1000 ms",
    ),
    toggle(
        "typing_language_swipe_loops_title",
        KbShot("", seed = glideThree, steps = { glideSwipe("Space", 100f, lift = false) }),
        crop = HelpCrop.KEYBOARD,
    ) { setLanguageSwipeLoops(it) },
    toggle(
        "typing_one_language_per_swipe_title",
        KbShot("", seed = glideFive, steps = { glideSwipe("Space", 340f, millis = 1600, lift = false) }),
        crop = HelpCrop.KEYBOARD,
    ) { setOneLanguagePerSwipe(it) },
    compare(
        "typing_language_picker_style_title",
        KbShot("", seed = { glideFive(); repo.setSpaceLongSwipe(SpaceSwipeAction.LANGUAGE) }, steps = { hold("Space") }),
        off = { repo.setLanguagePickerStyle(LanguagePickerStyle.LIST) },
        on = { repo.setLanguagePickerStyle(LanguagePickerStyle.CAROUSEL) },
        crop = HelpCrop.KEYBOARD,
        labels = "typing_language_picker_style_list_label" to "typing_language_picker_style_carousel_label",
        aboveDp = 60,
    ),
    toggle(
        "typing_space_hold_picker_long_ring_title",
        KbShot("", seed = { glideFive(); repo.setSpaceLongSwipe(SpaceSwipeAction.LANGUAGE) }, steps = { hold("Space") }),
        crop = HelpCrop.KEYBOARD, aboveDp = 60,
    ) { setSpaceHoldPickerForLongRing(it) },
)

/** What a sideways swipe on the spacebar does under [action], after [holdMillis] of holding it. */
private fun glideSlot(action: SpaceSwipeAction, holdMillis: Long) = KbShot("", text = GLIDE_LINE, seed = {
    glideLanguages("builtin_qwerty", "builtin_avro")
    repo.setSpaceCursorDirect(true)
    if (holdMillis > 0) repo.setSpaceLongSwipe(action) else repo.setSpaceShortSwipe(action)
}, steps = {
    glideCaretToEnd()
    glideSwipe("Space", -180f, holdMillis = holdMillis, lift = false)
})

private fun glideUp(action: SpaceSwipeUp) = KbShot("", text = GLIDE_LINE, seed = {
    repo.setSpaceSwipeUp(action)
    repo.setSpaceCursorWholeKeyboard(true)
}, steps = {
    glideCaretToEnd()
    glideSwipe("Space", 0f, -330f, lift = false)
})

/** Help pictures for gestures, glide typing and the flicks, swipes and pinches: on the keyboard. */
internal val HELP_GLIDE: List<HelpShot> =
    glideFlicks + glideOctopus + glideStrokes + glideTrails + glideTwoThumbs + glideSpacebar

/** Help pictures for gestures, glide typing and the flicks, swipes and pinches: in the settings app. */
internal val SCREENS_GLIDE: List<HelpScreen> = listOf()
