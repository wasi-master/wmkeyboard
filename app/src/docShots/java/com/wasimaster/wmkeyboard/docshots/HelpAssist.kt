package com.wasimaster.wmkeyboard.docshots

import android.content.Context
import com.wasimaster.wmkeyboard.core.notes.NoteStore
import com.wasimaster.wmkeyboard.core.notes.assist.NoteAssistCache
import com.wasimaster.wmkeyboard.core.settings.Extension
import com.wasimaster.wmkeyboard.core.settings.FlickDirection
import com.wasimaster.wmkeyboard.core.settings.FloatingAction
import com.wasimaster.wmkeyboard.core.settings.FloatingButtonShape
import com.wasimaster.wmkeyboard.core.settings.FloatingButtonStyle
import com.wasimaster.wmkeyboard.core.settings.NoteEditorKind
import com.wasimaster.wmkeyboard.core.settings.NoteStickyHeadings
import com.wasimaster.wmkeyboard.core.settings.NotesAssistSettings
import com.wasimaster.wmkeyboard.core.settings.SettingsDepth
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.core.vocab.VocabAccent
import com.wasimaster.wmkeyboard.core.vocab.VocabChipTap
import com.wasimaster.wmkeyboard.core.vocab.VocabFamily
import com.wasimaster.wmkeyboard.core.vocab.VocabNudgeLevel
import com.wasimaster.wmkeyboard.core.vocab.VocabNudgeScope
import com.wasimaster.wmkeyboard.core.vocab.VocabOrigin
import com.wasimaster.wmkeyboard.core.vocab.VocabPack
import com.wasimaster.wmkeyboard.core.vocab.VocabPackMeta
import com.wasimaster.wmkeyboard.core.vocab.VocabPacks
import com.wasimaster.wmkeyboard.core.vocab.VocabProgress
import com.wasimaster.wmkeyboard.core.vocab.VocabRelatedTap
import com.wasimaster.wmkeyboard.core.vocab.VocabScheduler
import com.wasimaster.wmkeyboard.core.vocab.VocabSense
import com.wasimaster.wmkeyboard.core.vocab.VocabTrigger
import com.wasimaster.wmkeyboard.core.vocab.VocabWord
import com.wasimaster.wmkeyboard.core.vocab.VocabWordInterval
import com.wasimaster.wmkeyboard.ime.PanelMode
import java.io.File

/*
 * Help pictures for the floating button, words to learn and notes here; AI,
 * plugins, add-ons and the provider pages are in HelpAssist2.kt.
 */

/** One keyboard frame per option, each with [set] called on [base]. */
internal fun <T> assistChoices(
    key: String,
    base: KbShot,
    vararg options: Pair<String, T>,
    crop: HelpCrop = HelpCrop.KEYBOARD,
    aboveDp: Int = 0,
    set: suspend SettingsRepository.(T) -> Unit,
): HelpShot = HelpShot(
    key,
    if (options.size == 2) HelpShot.COMPARE else HelpShot.GALLERY,
    options.map { (label, value) -> HelpFrameSpec(label, base.seededWith { repo.set(value) }) },
    crop,
    aboveDp,
)

/** Two keyboard frames that differ in more than one setting. */
internal fun assistPair(
    key: String,
    off: KbShot,
    on: KbShot,
    crop: HelpCrop = HelpCrop.KEYBOARD,
    labels: Pair<String, String> = "common_off" to "common_on",
    aboveDp: Int = 0,
): HelpShot = HelpShot(
    key, HelpShot.COMPARE,
    listOf(HelpFrameSpec(labels.first, off), HelpFrameSpec(labels.second, on)),
    crop, aboveDp,
)

/** One settings frame per option, each with [set] called after [base]. */
internal fun <T> assistScreens(
    key: String,
    route: String,
    vararg options: Pair<String, T>,
    base: suspend Seed.() -> Unit = {},
    steps: Steps.() -> Unit = {},
    crop: HelpCrop = HelpCrop.DIFF,
    setting: String? = null,
    set: suspend SettingsRepository.(T) -> Unit,
): HelpScreen = HelpScreen(
    key,
    if (options.size == 2) HelpShot.COMPARE else HelpShot.GALLERY,
    options.map { (label, value) ->
        HelpScreenFrame(label, route, seed = { base(); repo.set(value) }, steps = steps, setting = setting)
    },
    crop,
)

// ------------------------------------------------------------ the floating button

private const val FLOATING_ROUTE = "floating_button"

/** The floating button's page draws the button itself at the top, in the look the settings give it. */
private fun <T> assistFloating(
    key: String,
    vararg options: Pair<String, T>,
    base: suspend Seed.() -> Unit = {},
    set: suspend SettingsRepository.(T) -> Unit,
): HelpScreen = assistScreens(
    key, FLOATING_ROUTE, *options,
    base = { repo.setSummonButton(true); base() },
    set = set,
)

private val shortMenu: List<FloatingAction> = listOf(FloatingAction.Keyboard, FloatingAction.AskAi, FloatingAction.Tool(ToolbarTool.NOTES))

private val longMenu: List<FloatingAction> = shortMenu + listOf(
    FloatingAction.Tool(ToolbarTool.CLIPBOARD),
    FloatingAction.Tool(ToolbarTool.CALCULATOR),
    FloatingAction.Tool(ToolbarTool.DICTIONARY),
)

private val floatingScreens: List<HelpScreen> = listOf(
    screenToggle("floating_button_enable_title", FLOATING_ROUTE) { setSummonButton(it) },
    assistFloating(
        "floating_button_style_title",
        "floating_button_style_auto" to FloatingButtonStyle.AUTO,
        "floating_button_style_dark" to FloatingButtonStyle.DARK,
        "floating_button_style_light" to FloatingButtonStyle.LIGHT,
        "floating_button_style_accent" to FloatingButtonStyle.ACCENT,
    ) { setFloatingButtonStyle(it) },
    assistFloating(
        "floating_button_shape_title",
        "floating_button_shape_circle" to FloatingButtonShape.CIRCLE,
        "floating_button_shape_rounded_square" to FloatingButtonShape.ROUNDED_SQUARE,
        "floating_button_shape_hexagon" to FloatingButtonShape.HEXAGON,
        "floating_button_shape_star" to FloatingButtonShape.STAR,
        "floating_button_shape_heart" to FloatingButtonShape.HEART,
    ) { setFloatingButtonShape(it) },
    assistFloating(
        "floating_button_corner_title", "=0%" to 0, "=100%" to 100,
        base = { repo.setFloatingButtonShape(FloatingButtonShape.HEXAGON) },
    ) { setFloatingButtonCornerRoundness(it) },
    assistFloating("floating_button_pill_title", "common_off" to false, "common_on" to true) { setFloatingButtonPill(it) },
    assistFloating(
        "floating_button_pill_thickness_title", "=2 dp" to 2, "=16 dp" to 16,
        base = { repo.setFloatingButtonPill(true) },
    ) { setFloatingButtonPillThickness(it) },
    assistFloating(
        "floating_button_pill_length_title", "=24 dp" to 24, "=200 dp" to 200,
        base = { repo.setFloatingButtonPill(true) },
    ) { setFloatingButtonPillLength(it) },
    assistFloating("floating_button_size_title", "=40 dp" to 40, "=72 dp" to 72) { setFloatingButtonSize(it) },
    assistFloating("floating_button_opacity_title", "=30%" to 0.3f, "=100%" to 1f) { setFloatingButtonOpacity(it) },
    // Fading takes seconds of being left alone, and the page never fades its
    // preview; the faded button is the same button at that opacity.
    assistFloating("floating_button_idle_opacity_title", "=30%" to 0.3f, "=80%" to 0.8f) { setFloatingButtonOpacity(it) },
    assistFloating("floating_button_menu_labels_title", "common_off" to false, "common_on" to true) { setFloatingButtonMenuLabels(it) },
    assistFloating("floating_button_menu_item_size_title", "=36 dp" to 36, "=80 dp" to 80) { setFloatingButtonMenuItemSize(it) },
    // Few actions and no names: either of those keeps the ring wide at any distance.
    assistFloating(
        "floating_button_menu_gap_title", "=8 dp" to 8, "=60 dp" to 60,
        base = { repo.setFloatingButtonMenu(shortMenu); repo.setFloatingButtonMenuLabels(false) },
    ) { setFloatingButtonMenuGap(it) },
    assistFloating("floating_button_menu_group", "=3" to shortMenu, "=6" to longMenu) { setFloatingButtonMenu(it) },
    screenToggle(
        "floating_button_docked_title", FLOATING_ROUTE,
        base = {
            repo.setSummonButton(true)
            repo.setFloatingButtonFlick(FlickDirection.UP, FloatingAction.Tool(ToolbarTool.CLIPBOARD))
        },
        setting = "floating_button_docked_title",
    ) { setFloatingButtonDocked(it) },
    screenStill("floating_button_gestures_group", FLOATING_ROUTE, seed = { repo.setSummonButton(true) }) {
        tap("Tap"); settle()
    },
    screenStill(
        "floating_button_typing_group", FLOATING_ROUTE,
        seed = {
            repo.setSettingsDepth(SettingsDepth.EVERYTHING)
            repo.setSummonButton(true)
            repo.setFloatingButtonWhileTyping(true)
        },
    ) { tap("Tap while open"); settle() },
)

// ------------------------------------------------------------ words to learn

private val abhor = VocabWord(
    word = "abhor",
    pos = listOf("verb"),
    ipa = mapOf("us" to "/əbˈhɔɹ/", "uk" to "/əbˈhɔː/"),
    respelling = "ab-HOR",
    senses = listOf(
        VocabSense(
            pos = "verb",
            definition = "To regard with horror or loathing; to hate deeply.",
            example = "She abhors cruelty in any form.",
            synonyms = listOf("detest", "loathe"),
        ),
    ),
    synonyms = listOf("hate", "detest", "loathe", "despise"),
    antonyms = listOf("love", "admire"),
    family = VocabFamily(derived = listOf("abhorrence", "abhorrent"), related = listOf("horror")),
    etymology = "From Latin abhorrēre, \"to shrink back from\".",
    origin = listOf(VocabOrigin("Middle English", "abhorren"), VocabOrigin("Latin", "abhorreō")),
    triggers = listOf(VocabTrigger("hate", forms = listOf("hated", "hates", "hating"), gap = 2.5)),
)

private val loathe = VocabWord(
    word = "loathe",
    pos = listOf("verb"),
    ipa = mapOf("us" to "/loʊð/", "uk" to "/ləʊð/"),
    senses = listOf(VocabSense(pos = "verb", definition = "To dislike somebody or something very much.", example = "I loathe waiting in line.")),
    synonyms = listOf("abhor", "detest"),
)

/** Enough words for a day's flashcards at any goal the picture shows. */
private val studyWords = listOf(
    "abate" to "To become less strong.",
    "brevity" to "The quality of using few words.",
    "candid" to "Honest and direct.",
    "diligent" to "Careful and hard-working.",
    "elated" to "Very happy and excited.",
    "frugal" to "Careful with money and food.",
    "gregarious" to "Fond of company.",
    "hinder" to "To make it hard for something to happen.",
    "impartial" to "Fair to every side.",
    "jovial" to "Cheerful and friendly.",
    "keen" to "Eager, or very sharp.",
    "lucid" to "Clear and easy to understand.",
    "meticulous" to "Very careful about small details.",
    "novice" to "Somebody new to a skill.",
    "obsolete" to "No longer used.",
    "placid" to "Calm and peaceful.",
    "quaint" to "Pleasantly old-fashioned.",
    "resilient" to "Quick to recover.",
    "serene" to "Calm and untroubled.",
    "tenacious" to "Not giving up easily.",
    "urbane" to "Polite and confident.",
    "vivid" to "Bright and full of detail.",
    "wary" to "Careful about danger.",
    "zealous" to "Full of energy for a cause.",
).map { (word, meaning) -> VocabWord(word = word, senses = listOf(VocabSense(definition = meaning))) }

/** One installed pack and nothing learnt yet: both live in files, which the test before may have written. */
private suspend fun Seed.assistWords(
    words: List<VocabWord> = listOf(abhor, loathe),
    id: String = "ws1",
    name: String = "Word Smart 1",
    learnt: List<String> = emptyList(),
) {
    repo.setExtensionEnabled(Extension.VOCABULARY, true)
    // The word of the day has a chip of its own, in the nudge's place.
    repo.setVocabWordOfTheDayChip(false)
    VocabPacks.root(context.filesDir).deleteRecursively()
    val progressFile = File(context.filesDir, VocabProgress.FILE_PATH)
    progressFile.delete()
    VocabPacks.write(context.filesDir, VocabPack(meta = VocabPackMeta(id = id, name = name, langId = "en"), words = words), 1, "docs")
    if (learnt.isNotEmpty()) {
        progressFile.parentFile?.mkdirs()
        val progress = VocabProgress(progressFile)
        val today = (System.currentTimeMillis() / 86_400_000L).toInt()
        learnt.forEach { progress.markLearnt(it, true, today) }
        progress.save()
    }
}

private val nudged = KbShot("", seed = { assistWords() }, steps = { pause(1000); type("i hate "); pause(1500); settle() })
private val nudgeTapped = KbShot("", seed = { assistWords() }, steps = {
    pause(1000); type("i hate "); pause(1500); settle()
    tap("abhor", substring = true); pause(1000); settle()
})
private val wordCard = KbShot("", hint = "Message", text = "abhor", seed = { assistWords() }, steps = {
    panel(PanelMode.VOCABULARY); pause(1000); settle()
})
private val wordReview = KbShot("", seed = { assistWords(studyWords) }, steps = {
    panel(PanelMode.VOCABULARY); pause(1000); settle(); tap("Review"); pause(500); settle()
})

private val vocabShots: List<HelpShot> = listOf(
    still("tooldetail_vocab_nudges_group", nudged),
    toggle("tooldetail_vocab_nudges_title", nudged) { setVocabNudges(it) },
    toggle(
        "tooldetail_vocab_nudge_self_title",
        KbShot("", seed = { assistWords() }, steps = { pause(1000); type("abhor "); pause(1500); settle() }),
    ) { setVocabNudgeOnVocabWord(it) },
    assistChoices(
        "tooldetail_vocab_tap_title", nudgeTapped,
        "tooldetail_vocab_tap_open_label" to VocabChipTap.OPEN,
        "tooldetail_vocab_tap_replace_label" to VocabChipTap.REPLACE,
        crop = HelpCrop.SCREEN,
    ) { setVocabChipTapAction(it) },
    assistChoices(
        "tooldetail_vocab_scope_title",
        KbShot("", seed = { assistWords(learnt = listOf("abhor")) }, steps = { pause(1000); type("i hate "); pause(1500); settle() }),
        "tooldetail_vocab_scope_unlearnt_label" to VocabNudgeScope.UNLEARNT,
        "tooldetail_vocab_scope_all_label" to VocabNudgeScope.ALL,
        crop = HelpCrop.DIFF,
    ) { setVocabNudgeScope(it) },
    assistChoices(
        "tooldetail_vocab_level_title",
        KbShot(
            "",
            seed = { assistWords(listOf(abhor.copy(triggers = listOf(VocabTrigger("hate", gap = 1.6))))) },
            steps = { pause(1000); type("i hate "); pause(1500); settle() },
        ),
        "tooldetail_vocab_level_low_label" to VocabNudgeLevel.LOW,
        "tooldetail_vocab_level_high_label" to VocabNudgeLevel.HIGH,
        crop = HelpCrop.DIFF,
    ) { setVocabNudgeLevel(it) },
    assistChoices(
        "tooldetail_vocab_card_group", wordCard,
        "tooldetail_vocab_visibility_off_label" to "ipa=off,respelling=off,examples=off,synonyms=off,antonyms=off",
        "tooldetail_vocab_visibility_keyboard_label" to "",
    ) { setVocabCardFields(it) },
    assistChoices(
        "tooldetail_vocab_related_title",
        // The word is selected, so the one put in takes its place.
        KbShot("", hint = "Message", text = "I abhor waiting", seed = { assistWords() }, steps = {
            select("abhor"); panel(PanelMode.VOCABULARY); pause(1000); settle(); tap("loathe"); pause(500); settle()
        }),
        "tooldetail_vocab_related_open_label" to VocabRelatedTap.OPEN_CARD_ELSE_INSERT,
        "tooldetail_vocab_related_insert_label" to VocabRelatedTap.INSERT,
        crop = HelpCrop.SCREEN,
    ) { setVocabRelatedTap(it) },
    assistChoices(
        "tooldetail_vocab_accent_title", wordCard,
        "tooldetail_vocab_accent_us_label" to VocabAccent.US,
        "tooldetail_vocab_accent_uk_label" to VocabAccent.UK,
        crop = HelpCrop.KEYBOARD,
    ) { setVocabAccent(it) },
    still("tooldetail_vocab_flashcards_group", wordReview),
    assistChoices("tooldetail_vocab_goal_title", wordReview, "=5" to 5, "=20" to 20) { setVocabDailyGoal(it) },
    toggle(
        "tooldetail_vocab_wotd_chip_title",
        KbShot("", seed = {
            assistWords(listOf(abhor))
            // In an empty field the toolbar covers the chip, unless the strip rests on its words.
            repo.setSuggestionsFirst(true)
        }, steps = {
            pause(1500)
            // The chip comes with a new field and keeps hours between two showings: forget the showing, start over.
            service.getSharedPreferences("vocab_prefs", Context.MODE_PRIVATE).edit().clear().commit()
            val info = requireNotNull(service.currentInputEditorInfo)
            service.onStartInput(info, false)
            service.onStartInputView(info, false)
            pause(2000)
            settle()
        }),
    ) { setVocabWordOfTheDayChip(it) },
)

private val vocabScreens: List<HelpScreen> = listOf(
    assistScreens(
        "tooldetail_vocab_scheduler_title", "vocab/review",
        "tooldetail_vocab_scheduler_leitner_label" to VocabScheduler.LEITNER,
        "tooldetail_vocab_scheduler_sm2_label" to VocabScheduler.SM2,
        base = { assistWords(listOf(abhor)) },
        steps = { tap("Show answer"); settle() },
        crop = HelpCrop.SCREEN,
    ) { setVocabScheduler(it) },
    screenToggle("tooldetail_vocab_wotd_card_title", "home", base = { assistWords(listOf(abhor)) }) { setVocabWordOfTheDayCard(it) },
    assistScreens(
        "tooldetail_vocab_wotd_interval_title", "home",
        "tooldetail_vocab_wotd_interval_day_label" to VocabWordInterval.DAILY,
        "tooldetail_vocab_wotd_interval_hour_label" to VocabWordInterval.HOURLY,
        base = { assistWords(studyWords); repo.setVocabWordOfTheDayCard(true) },
    ) { setVocabWordInterval(it) },
    // What a list holds once it has words in it; the page itself starts empty.
    screenStill("vocab_lists_title", "vocab/list/user_travel", seed = {
        assistWords(studyWords.take(6), id = "user_travel", name = "Words from the book club")
    }),
    screenStill("vocab_packs_available_title", "vocab/word/ws1/abhor", seed = { assistWords() }),
)

// ------------------------------------------------------------ notes

/** The notes file written fresh, as the user's phone would hold it, and what the assistant remembers of it dropped. */
private fun Seed.assistNotes(fill: NoteStore.() -> Unit) {
    NoteAssistCache.fileIn(context.noBackupFilesDir).delete()
    val file = File(context.filesDir, NoteStore.FILE_PATH)
    file.delete()
    file.parentFile?.mkdirs()
    NoteStore(file).apply {
        fill()
        save()
    }
}

/** The notes panel with the note whose card reads [title] open. */
private fun assistNote(title: String, fill: NoteStore.() -> Unit, then: KbSteps.() -> Unit = {}) =
    KbShot("", seed = { assistNotes(fill) }, steps = {
        panel(PanelMode.NOTES); pause(1000); settle()
        tap(title, substring = true); pause(1000); settle()
        then()
    })

private val tripNote = """
    ## Packing
    - [x] Passport
    - [ ] Charger
    - [ ] Rain jacket

    ## Train
    Leaves at **7:40** from platform 3.
""".trimIndent()

private val longNote = (
    listOf("## Packing") + listOf("Passport", "Charger", "Rain jacket", "Water bottle", "Snacks", "Book", "Camera", "Socks", "Towel", "Map")
        .map { "- $it" } + listOf("## Train", "The first train leaves at 7:40 from platform 3.", "The last one back is at 21:15.")
    ).joinToString("\n")

private const val MEETING =
    "We talked about the garden project and agreed to plant the tomatoes first. The beds need new soil before the end of the month. " +
        "Somebody has to order the seeds, and the watering plan still needs a second person for the weekends. We meet again in two weeks " +
        "to look at the budget and to choose the paint for the shed."

private val quietAssist = NotesAssistSettings(
    enabled = true, headings = false, summaries = false, highlights = false,
    reminders = false, related = false, decks = false, organise = false, tags = false,
)

/** One of the notes assistant's parts off and on, with the others off. */
private fun assistPart(
    key: String,
    base: KbShot,
    crop: HelpCrop = HelpCrop.KEYBOARD,
    change: NotesAssistSettings.(Boolean) -> NotesAssistSettings,
): HelpShot = toggle(key, base, crop) { on -> updateNotesAssist { quietAssist.change(on) } }

private val headedNote = KbShot("", seed = {
    assistNotes {
        val note = add(MEETING)
        NoteAssistCache(NoteAssistCache.fileIn(context.noBackupFilesDir)).apply {
            putHeading(note, "Garden project plan")
            save()
        }
    }
}, steps = {
    panel(PanelMode.NOTES); pause(1000); settle()
    tap("We talked about", substring = true); pause(1000); settle()
})

private val summedNote = KbShot("", seed = {
    assistNotes {
        val note = add(MEETING, title = "Garden meeting")
        NoteAssistCache(NoteAssistCache.fileIn(context.noBackupFilesDir)).apply {
            putSummary(note, "Tomatoes go in first, once the beds have new soil. Seeds and weekend watering still need somebody.")
            save()
        }
    }
}, steps = {
    panel(PanelMode.NOTES); pause(1000); settle()
    tap("Garden meeting", substring = true); pause(1000); settle()
})

private val datedNote = assistNote("Library books", {
    add("Return the books, due tomorrow at 5 pm. Late fee is \$12.50, ask at desk@example.com.", title = "Library books")
})

private val noteShots: List<HelpShot> = listOf(
    assistChoices(
        "tooldetail_notes_editor_title",
        assistNote("Weekend trip", { add(tripNote, title = "Weekend trip") }).seededWith { repo.setNotesOpenInEditor(true) },
        "tooldetail_notes_editor_rich_label" to NoteEditorKind.RICH,
        "tooldetail_notes_editor_markdown_label" to NoteEditorKind.MARKDOWN,
    ) { setNotesEditor(it) },
    toggle(
        "tooldetail_notes_fold_title",
        assistNote("Weekend trip", { add(tripNote, title = "Weekend trip") }).seededWith { repo.setNotesOpenInEditor(false) },
        HelpCrop.KEYBOARD,
    ) { setNotesFoldHeadings(it) },
    assistChoices(
        "tooldetail_notes_sticky_title",
        assistNote("Weekend trip", { add(longNote, title = "Weekend trip") }, then = { drag("Rain jacket", 0f, -420f) })
            .seededWith { repo.setNotesOpenInEditor(false) },
        "tooldetail_notes_sticky_off_label" to NoteStickyHeadings.OFF,
        "tooldetail_notes_sticky_all_label" to NoteStickyHeadings.ALL,
    ) { setNotesStickyHeadings(it) },
    toggle(
        "tooldetail_notes_open_editor_title",
        assistNote("Weekend trip", { add(tripNote, title = "Weekend trip") }),
        HelpCrop.KEYBOARD,
    ) { setNotesOpenInEditor(it) },
    toggle("tooldetail_notes_assist_title", datedNote, HelpCrop.KEYBOARD) { on ->
        updateNotesAssist { quietAssist.copy(enabled = on, highlights = true, reminders = true, tags = true) }
    },
    assistPart("tooldetail_notes_assist_headings_title", headedNote) { copy(headings = it) },
    assistPart("tooldetail_notes_assist_summaries_title", summedNote) { copy(summaries = it) },
    assistPart("tooldetail_notes_assist_highlights_title", datedNote) { copy(highlights = it) },
    assistPart("tooldetail_notes_assist_reminders_title", datedNote) { copy(reminders = it) },
    assistPart(
        "tooldetail_notes_assist_related_title",
        assistNote("Tomato seeds", {
            add("Plant the tomato seeds in the garden beds, then water the garden twice a week.", title = "Garden plan")
            add("Chain oil and a new inner tube.", title = "Bike repair")
            add("Order tomato seeds for the garden beds before the spring.", title = "Tomato seeds")
        }),
    ) { copy(related = it) },
    assistPart(
        "tooldetail_notes_assist_decks_title",
        assistNote("Spanish food words", {
            add("- **la manzana**: the apple\n- **el pan**: the bread\n- **la leche**: the milk\n- **el queso**: the cheese", title = "Spanish food words")
        }),
    ) { copy(decks = it) },
    assistPart(
        "tooldetail_notes_assist_tags_title",
        assistNote("Leaking tap", {
            setTags(add("The landlord sends a plumber for the kitchen sink.", title = "Kitchen sink").id, listOf("Flat"))
            add("Call the landlord about the leaking tap, the plumber knows the kitchen.", title = "Leaking tap")
        }),
    ) { copy(tags = it) },
)

private val noteScreens: List<HelpScreen> = listOf(
    assistScreens(
        "tooldetail_notes_trash_days_title", "notes/trash",
        "tooldetail_notes_trash_30_label" to 30,
        "tooldetail_notes_trash_never_label" to 0,
        base = {
            assistNotes { trash(add("Milk, eggs, bread and a lemon.", title = "Old shopping list").id) }
        },
    ) { setNotesTrashDays(it) },
)

/** Help pictures for AI, the floating button, notes, words to learn and plugins: on the keyboard. */
internal val HELP_ASSIST: List<HelpShot> = vocabShots + noteShots + ASSIST_MORE_SHOTS

/** Help pictures for AI, the floating button, notes, words to learn and plugins: in the settings app. */
internal val SCREENS_ASSIST: List<HelpScreen> = floatingScreens + vocabScreens + noteScreens + ASSIST_MORE_SCREENS
