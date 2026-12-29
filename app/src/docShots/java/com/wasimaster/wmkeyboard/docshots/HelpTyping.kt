package com.wasimaster.wmkeyboard.docshots

import android.content.ClipboardManager
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.ContactsContract
import android.view.inputmethod.InputConnection
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.performTouchInput
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.notes.NoteStore
import com.wasimaster.wmkeyboard.core.otp.NotificationOtp
import com.wasimaster.wmkeyboard.core.otp.NotificationOtpBus
import com.wasimaster.wmkeyboard.core.prediction.SlipFixes
import com.wasimaster.wmkeyboard.core.prediction.UndoMemory
import com.wasimaster.wmkeyboard.core.settings.LanguageDetectionStrength
import com.wasimaster.wmkeyboard.core.settings.NumberGrouping
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.core.snippets.Snippet
import com.wasimaster.wmkeyboard.core.snippets.SnippetStore
import com.wasimaster.wmkeyboard.core.tools.NoteLineExtra
import com.wasimaster.wmkeyboard.core.tools.NoteLineJoin
import com.wasimaster.wmkeyboard.core.tools.SmartSuggest
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import com.wasimaster.wmkeyboard.ime.WMKeyboardService
import kotlinx.coroutines.flow.MutableStateFlow
import org.robolectric.Robolectric
import java.io.File

// ---------------------------------------------------------------- what the shots are made of

/** Presses the key that does [action], [times] times. */
internal fun KbSteps.typingPress(action: KeyAction, times: Int = 1) {
    repeat(times) { key(Key(label = "", action = action)) }
    settle()
}

/** Tells the keyboard where the caret is, as the field would after an edit, with the region [start]..[end] underlined. */
internal fun KbSteps.typingEcho(start: Int = -1, end: Int = -1) {
    val caret = requireNotNull(service.currentInputConnection).getTextBeforeCursor(4000, 0)?.length ?: 0
    service.onUpdateSelection(caret, caret, caret, caret, start, end)
    settle()
}

/** Puts the caret at [at], the way a tap in the field does. */
internal fun KbSteps.typingCaret(at: Int) {
    val ic = requireNotNull(service.currentInputConnection)
    val before = ic.getTextBeforeCursor(4000, 0)?.length ?: 0
    ic.setSelection(at, at)
    service.onUpdateSelection(before, before, at, at, -1, -1)
    settle()
}

/** Changes what the keyboard shows by hand, for an answer another app or a downloaded model would give. */
internal fun KbSteps.typingState(change: (KeyboardUiState) -> KeyboardUiState) {
    val field = WMKeyboardService::class.java.getDeclaredField("_uiState")
    field.isAccessible = true
    @Suppress("UNCHECKED_CAST")
    val flow = field.get(service) as MutableStateFlow<KeyboardUiState>
    flow.value = change(flow.value)
    settle()
}

/** Pastes the system clipboard into the field, as the app's own paste menu does. */
internal fun KbSteps.typingAppPaste() {
    val clipboard = service.getSystemService(ClipboardManager::class.java)
    val text = clipboard.primaryClip?.getItemAt(0)?.text ?: ""
    service.currentInputConnection?.commitText(text, 1)
    settle()
}

/** Touches the key [label] [dxDp] to the side of its middle. */
internal fun KbSteps.typingTouch(label: String, dxDp: Float) {
    keysNode(label).performTouchInput {
        down(center + Offset(dxDp * density, 0f))
        up()
    }
    settle()
}

/** The snippets file with only [snippets] in it, all in a folder when [folder] names one. */
internal fun Seed.typingSnippets(vararg snippets: Snippet, folder: String? = null, folderOn: Boolean = true) {
    val file = File(context.filesDir, SnippetStore.FILE_PATH)
    file.delete()
    file.parentFile?.mkdirs()
    val store = SnippetStore(file)
    val folderId = folder?.let { store.addFolder(it).id } ?: 0L
    for (snippet in snippets) store.add(snippet.copy(folderId = folderId))
    if (folder != null) store.setFolderEnabled(folderId, folderOn)
    store.save()
}

/** The notes file with only [bodies] in it. */
internal fun Seed.typingNotes(vararg bodies: String) {
    val file = File(context.filesDir, NoteStore.FILE_PATH)
    file.delete()
    file.parentFile?.mkdirs()
    val store = NoteStore(file)
    for (body in bodies) store.add(body)
    store.save()
}

/** A contacts provider whose people have a name, a number and an address of their own. */
class TypingContacts : ContentProvider() {
    class Person(val name: String, val number: String, val email: String)

    companion object {
        val people = mutableListOf<Person>()
    }

    override fun onCreate() = true

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, sort: String?): Cursor {
        val columns = projection ?: arrayOf(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY)
        val emails = "email" in uri.toString()
        val cursor = MatrixCursor(columns)
        people.forEachIndexed { index, person ->
            val row = columns.map { column ->
                when (column) {
                    ContactsContract.CommonDataKinds.Phone.CONTACT_ID, "_id" -> index + 1
                    ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY -> 1
                    // The number and the address are the same column, told apart by where it was asked.
                    ContactsContract.CommonDataKinds.Phone.NUMBER -> if (emails) person.email else person.number
                    else -> person.name
                }
            }
            cursor.addRow(row.toTypedArray<Any?>())
        }
        return cursor
    }

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?) = 0
}

internal fun Seed.typingContacts() {
    grant(android.Manifest.permission.READ_CONTACTS)
    TypingContacts.people.clear()
    TypingContacts.people += TypingContacts.Person("Nora Fielding", "+1 202 555 0142", "nora.fielding@example.com")
    TypingContacts.people += TypingContacts.Person("Oscar Lindqvist", "+1 202 555 0177", "oscar.lindqvist@example.com")
    Robolectric.buildContentProvider(TypingContacts::class.java).create(ContactsContract.AUTHORITY)
}

// ---------------------------------------------------------------- Typing

private val TYPING_KEYS: List<HelpShot> = listOf(
    toggle(
        "typing_shift_enter_title",
        KbShot("", action = "send", steps = { typingPress(KeyAction.Shift) }),
        crop = HelpCrop.KEYBOARD,
    ) { setShiftEnterNewline(it) },
    toggle(
        "typing_enter_hold_newline_title",
        KbShot("", action = "send", steps = { hold("Send") }),
        crop = HelpCrop.KEYBOARD, aboveDp = 72,
    ) { setEnterHoldNewline(it) },
    toggle("typing_volume_cursor_title", docs("typing/volume-cursor-control"), crop = HelpCrop.TEXT) { setVolumeCursor(it) },
)

// ---------------------------------------------------------------- Autopilot

/** "th" pressed on the keys: the overlay is drawn only after a real press, and only for a few seconds. */
private val typingPilot = typed { tap("t"); tap("h") }.seededWith {
    repo.setSmartHitDetection(true)
    repo.setAutopilotStrength(15)
    repo.setAutopilotVisualScale(2f)
}

private val TYPING_AUTOPILOT: List<HelpShot> = listOf(
    toggle("typing_smart_hit_detection_title", typingPilot.seededWith { repo.setAutopilotShowEffect(true) }, crop = HelpCrop.KEYBOARD) { setSmartHitDetection(it) },
    compare(
        "typing_autopilot_strength_title", typingPilot.seededWith { repo.setAutopilotShowEffect(true) },
        off = { repo.setAutopilotStrength(1) }, on = { repo.setAutopilotStrength(20) },
        crop = HelpCrop.KEYBOARD, labels = "=1" to "=20",
    ),
    toggle("typing_autopilot_show_title", typingPilot, crop = HelpCrop.KEYBOARD) { setAutopilotShowEffect(it) },
    compare(
        "typing_autopilot_size_title", typingPilot.seededWith { repo.setAutopilotShowEffect(true) },
        off = { repo.setAutopilotVisualScale(1f) }, on = { repo.setAutopilotVisualScale(3f) },
        crop = HelpCrop.KEYBOARD, labels = "=×1.0" to "=×3.0",
    ),
    toggle("typing_autopilot_outline_title", typingPilot, crop = HelpCrop.KEYBOARD) { setAutopilotOutline(it) },
    clip(
        "typing_autopilot_animate_title",
        typed {
            tap("t")
            record {
                key(Key(label = "h")); hold(700)
                key(Key(label = "e")); hold(700)
            }
        }.seededWith {
            repo.setSmartHitDetection(true)
            repo.setAutopilotStrength(15)
            repo.setAutopilotVisualScale(2f)
            repo.setAutopilotShowEffect(true)
            repo.setAutopilotAnimate(true)
        },
    ),
)

// ---------------------------------------------------------------- Smart chips

private const val TYPING_NOTE = "Call the plumber about the kitchen tap\nAsk for a visit on Monday morning"

/** The start of a note's line typed, and the rest of the line on the strip. */
private val typingNoteLine = typed {
    type("Call the ")
    // The notes are read on another thread once the first words are there.
    pause(1500)
    type("plumber")
    pause(1500)
    settle()
}.seededWith {
    typingNotes(TYPING_NOTE, "Kitchen shelf measurements: 60 by 24")
    repo.setSmartChipNoteLines(true)
}

/** [text], figures and signs, typed: the chip over them is worked out when the field says where the caret went. */
private fun typingFigures(text: String) = typed { type(text); typingEcho(); pause(500); settle() }

private val TYPING_CHIPS: List<HelpShot> = listOf(
    toggle("typing_smart_calc_title", typingFigures("12*4")) { setSmartCalc(it) },
    toggle("typing_smart_two_for_sums_title", typingFigures("2+4")) { setSmartChipTwoForSums(it) },
    toggle("typing_smart_numbers_title", typingFigures("1234567")) { setSmartChipNumbers(it) },
    gallery(
        "typing_smart_number_grouping_title",
        "typing_smart_number_grouping_western" to
            typingFigures("1234567").seededWith { repo.setSmartChipNumberGrouping(NumberGrouping.WESTERN) },
        "typing_smart_number_grouping_south_asian" to
            typingFigures("1234567").seededWith { repo.setSmartChipNumberGrouping(NumberGrouping.SOUTH_ASIAN) },
        crop = HelpCrop.DIFF,
    ),
    toggle("typing_smart_date_words_title", typed { type("3 weeks ago"); typingEcho(); settle() }) { setSmartChipDateWords(it) },
    toggle(
        "typing_smart_weather_title",
        typed { type("will it rain"); typingEcho(); pause(2500); settle() }.seededWith {
            fakeWeb()
            repo.setWeatherLocation(51.5f, 0f, "Greenwich")
        },
    ) { setSmartChipWeather(it) },
    toggle(
        "typing_smart_colours_title",
        typed {
            type("#3366cc")
            typingEcho()
            if (service.uiState.value.settings.smartChips.colours) {
                // WM Chroma is another app, so its answer is put on the strip by hand.
                typingState {
                    it.copy(
                        smart = SmartSuggest.SmartHit(
                            kind = SmartSuggest.Kind.COLOUR,
                            query = "#3366cc",
                            result = "rgb(51, 102, 204)",
                            insert = "rgb(51, 102, 204)",
                            replaceSpan = 7,
                            tool = ToolbarTool.WM_CHROMA,
                            prefill = null,
                            tiers = listOf(SmartSuggest.ChipTier("#3366cc", "rgb(51, 102, 204)")),
                            swatch = 0xFF3366CC.toInt(),
                        ),
                    )
                }
            }
        },
    ) { setSmartChipColours(it) },
    toggle(
        "typing_smart_contacts_title",
        typed { type("Nora Fielding"); typingEcho(); pause(800); settle() }.seededWith { typingContacts() },
    ) { setSmartChipContacts(it) },
    toggle("typing_smart_note_lines_title", typingNoteLine) { setSmartChipNoteLines(it) },
    gallery(
        "typing_smart_note_line_join_title",
        "typing_smart_note_line_join_own" to typingJoined(NoteLineJoin.OWN_LINE),
        "typing_smart_note_line_join_same" to typingJoined(NoteLineJoin.SAME_LINE),
        crop = HelpCrop.TEXT,
    ),
    compare(
        "typing_smart_note_line_extras_title", typingNoteLine,
        off = { repo.setSmartChipNoteLineExtras(emptySet()) },
        on = { repo.setSmartChipNoteLineExtras(setOf(NoteLineExtra.PICK_LINE)) },
        labels = "common_off" to "typing_smart_note_line_extras_pick",
    ),
    compare(
        "typing_smart_repeat_after_title", typed { type("ha ha ") },
        off = { repo.setSmartChipRepeatAfter(2) }, on = { repo.setSmartChipRepeatAfter(4) },
        labels = "=2" to "=4",
    ),
    toggle(
        "typing_smart_keep_text_title",
        // Opened the way the strip opens it: the chip's own call, then the tool.
        typed { type("12*4"); typingEcho(); service.onSmartSuggestionOpen(); tool(ToolbarTool.CALCULATOR); pause(500); settle() },
        crop = HelpCrop.TEXT,
    ) { setSmartChipKeepText(it) },
)

/** A note's line taken from its chip, then the line after it, put in by [join]. */
private fun typingJoined(join: NoteLineJoin) = KbShot(
    "", kind = "multiline",
    seed = typingNoteLine.seed,
    steps = {
        typingNoteLine.steps(this)
        repeat(2) {
            service.onSmartSuggestionTapped()
            typingEcho()
            pause(1200)
            settle()
        }
    },
).seededWith {
    // Two lines that fit beside each other: longer ones wrap where the new line would be.
    typingNotes("Call the plumber today\nAsk for Sam")
    repo.setSmartChipNoteLineJoin(join)
}

// ---------------------------------------------------------------- Codes

/** A code that just came in a notification. The app's id is new each time: a code once offered is not offered twice. */
private val typingCode = typed {
    NotificationOtpBus.publish(
        NotificationOtp(
            code = "483920",
            sourcePackage = "com.example.messages.code${System.nanoTime()}",
            sourceApp = "Messages",
            message = "Your verification code is 483920",
            notificationKey = null,
            postedAt = System.currentTimeMillis(),
        ),
    )
    settle()
}

private val TYPING_CODES: List<HelpShot> = listOf(
    toggle("typing_otp_chip_title", typingCode) { setOtpChipEnabled(it) },
    toggle("typing_otp_code_fields_title", typingCode.seededWith { repo.setOtpChipEnabled(true) }) { setOtpCodeFieldsOnly(it) },
)

// ---------------------------------------------------------------- Corrections

/** "hello" pressed fast and wide: every letter lands on the neighbour, close to the key that was meant. */
private val typingWide = typed {
    typingTouch("j", -14f)
    typingTouch("r", -14f)
    typingTouch("l", 0f)
    typingTouch("l", 0f)
    typingTouch("p", -14f)
    type(" ")
}.seededWith {
    // Autopilot would read each press as the letter meant before the word is done.
    repo.setSmartHitDetection(false)
}

/** "teh" corrected, taken back with a backspace, and typed once more after it. */
private val typingRefused = typed {
    type("teh ")
    typingEcho()
    typingPress(KeyAction.Delete)
    typingEcho()
    type("teh ")
}

/**
 * Corrections by the plain rule: a lead over the next word, held to the bar
 * the user set. Reading whole phrases and the learned judge both want a
 * context model, which is a download, and answer for a dial's two ends alike.
 */
internal suspend fun Seed.typingPlainRule() {
    repo.setAutocorrectWholePhrases(false)
    repo.setAutocorrectLearnedGate(false)
}

/**
 * Puts the app's own connection [name] between the keyboard and the field, as
 * it is on a phone: [ShotKeyboard] hands the keyboard the bare field. [more]
 * is what that connection is told besides the field.
 */
private fun KbSteps.typingThrough(name: String, vararg more: Any) {
    val keyboard = service as ShotKeyboard
    val wrapper = Class.forName("com.wasimaster.wmkeyboard.ime.$name").constructors.first { it.parameterCount == more.size + 1 }
    keyboard.ic = wrapper.newInstance(requireNotNull(keyboard.ic), *more) as InputConnection
}

/**
 * A Banglish message on the English keyboard, going on with letters both
 * languages have a word for: "tomake" where the keyboard follows the message,
 * "tomorrow" where it does not.
 */
internal fun typingBanglish() = typed {
    pause(1500)
    type("tumi kemon acho ")
    typingEcho()
    pause(500)
    type("tom")
    pause(1500)
    settle()
}.seededWith {
    // A language lends the strip its words only while a layout of its own is on.
    repo.setEnabledLayoutIds(listOf("builtin_qwerty", "asset_bn_rom"))
    repo.setSecondaryLanguages(mapOf("en" to listOf("bn_rom")))
    typingDictionary("bn_rom", "ami" to 250, "tumi" to 245, "kemon" to 240, "acho" to 230, "tomake" to 8)
}

private val TYPING_CORRECTIONS: List<HelpShot> = listOf(
    compare(
        "typing_autocorrect_confidence_title",
        typed { pause(1500); type("i like teh hoise ") }.seededWith { typingPlainRule() },
        off = { repo.setAutocorrectConfidence(1f) }, on = { repo.setAutocorrectConfidence(10f) },
        crop = HelpCrop.TEXT, labels = "=×1" to "=×10",
    ),
    // A start autocorrect leaves alone, as three letters are missing, with one word on the strip for it.
    toggle(
        "typing_space_takes_top_title",
        typed { pause(1500); type("greenho"); pause(1500); type(" ") }.seededWith {
            typingPlainRule()
            repo.setAutocorrectSplits(false)
            lexicon("greenhouse" to 400)
        },
        crop = HelpCrop.TEXT,
    ) { setAutocorrectSpaceTakesTop(it) },
    toggle(
        "typing_space_takes_top_known_title",
        typed { type("birth"); pause(1500); type(" ") }.seededWith {
            lexicon("birthday" to 400)
            repo.setAutocorrectSpaceTakesTop(true)
        },
        crop = HelpCrop.TEXT,
    ) { setSpaceTakesTopKnown(it) },
    toggle(
        "typing_spacebar_preview_title",
        typed { type("teh"); typingEcho(0, 3); pause(1500); settle() },
        crop = HelpCrop.KEYBOARD,
    ) { setSpacebarPreview(it) },
    compare(
        // The chip waits for the field to say the caret is no longer at its start.
        "typing_undo_chip_obviousness_title", typed { pause(1500); type("teh "); typingEcho(); pause(1500); settle() },
        off = { repo.setUndoChipObviousness(0.05f) }, on = { repo.setUndoChipObviousness(1f) },
        labels = "=5%" to "=100%",
    ),
    gallery(
        "typing_undo_memory_title",
        "typing_undo_memory_off" to typingRefused.seededWith { repo.setAutocorrectUndoMemory(UndoMemory.OFF); repo.setAutocorrectStopAfterDeclines(0) },
        "typing_undo_memory_strict" to typingRefused.seededWith { repo.setAutocorrectUndoMemory(UndoMemory.STRICT); repo.setAutocorrectStopAfterDeclines(0) },
        crop = HelpCrop.TEXT,
    ),
    compare(
        "typing_stop_after_declines_title",
        typed {
            pause(1500)
            // The spot counts by where the word starts, so the field answers every step, the letters before the space too.
            type("teh")
            typingEcho(0, 3)
            type(" ")
            typingEcho()
            // One press puts "teh " back, four more take it away, and it is typed again in the same place.
            repeat(5) {
                typingPress(KeyAction.Delete)
                typingEcho()
            }
            type("teh")
            typingEcho(0, 3)
            type(" ")
        }.seededWith { repo.setAutocorrectUndoMemory(UndoMemory.OFF) },
        off = { repo.setAutocorrectStopAfterDeclines(0) }, on = { repo.setAutocorrectStopAfterDeclines(1) },
        crop = HelpCrop.TEXT, labels = "typing_stop_after_declines_never" to "=1",
    ),
    toggle("typing_whole_phrases_title", typed { type("see yountomorrow "); pause(1500); settle() }, crop = HelpCrop.TEXT) { setAutocorrectWholePhrases(it) },
    toggle("typing_two_letter_words_title", typed { pause(1500); type("i want ot go ") }.seededWith { typingPlainRule() }, crop = HelpCrop.TEXT) { setAutocorrectTwoLetterWords(it) },
    compare(
        // Two slips, one more than the keyboard allows by itself.
        "typing_typo_percent_title", typed { pause(1500); type("neccesary ") }.seededWith { typingPlainRule() },
        off = { repo.setAutocorrectTypoPercent(0) }, on = { repo.setAutocorrectTypoPercent(25) },
        crop = HelpCrop.TEXT, labels = "typing_typo_percent_auto" to "=25%",
    ),
    toggle(
        "typing_autocorrect_mark_title",
        // The chat's box is the one field here that draws a mark, and it lies behind the keys until lifted.
        KbShot("", mode = "chat", steps = { toolsALiftApp(); pause(1500); type("teh ") }),
        crop = HelpCrop.TEXT,
    ) { setAutocorrectMarkInField(it) },
    toggle(
        "typing_autocorrect_on_emoji_title",
        typed { type("teh"); service.onEmojiTapped("\uD83D\uDE02"); settle() },
        crop = HelpCrop.TEXT,
    ) { setAutocorrectOnEmoji(it) },
    toggle("typing_autocorrect_in_address_fields_title", KbShot("", kind = "uri", steps = { type("teh wprld ") }), crop = HelpCrop.TEXT) { setAutocorrectInAddressFields(it) },
    toggle(
        "typing_dictionary_capitals_title",
        typed { type("london to paris ") }.seededWith { repo.setAutoCapitalize(false) },
        crop = HelpCrop.TEXT,
    ) { setDictionaryCapitals(it) },
    toggle(
        "typing_context_revision_title",
        typed {
            type("i want to by a car")
            // The offer comes from the context model, which is a download.
            if (service.uiState.value.settings.suggestionStrip.contextRevision) typingState { it.copy(revisionSuggestion = "buy") }
        },
        crop = HelpCrop.KEYBOARD,
    ) { setContextRevision(it) },
    toggle(
        "typing_shortcuts_converting_title",
        docs("languages/cjk-pinyin-candidate-strip").seededWith {
            typingSnippets(Snippet(id = 0, label = "Greeting", text = "Nice to meet you", trigger = "nihao"))
        }.let { base ->
            // The chip waits behind every candidate, past the edge of the strip: fewer of them bring it into view.
            base.copy(steps = {
                base.steps(this)
                typingState { state ->
                    state.copy(
                        suggestions = state.suggestions.take(2) + state.suggestions.drop(2).filter { it.startsWith("Nice") },
                        emojiSuggestions = emptyList(),
                    )
                }
            })
        },
        crop = HelpCrop.KEYBOARD,
    ) { setShortcutsWhileConverting(it) },
    compare(
        "typing_language_detection_strength_title", typingBanglish(),
        off = { repo.setLanguageDetectionStrength(LanguageDetectionStrength.GENTLE) },
        on = { repo.setLanguageDetectionStrength(LanguageDetectionStrength.AGGRESSIVE) },
        labels = "typing_language_detection_gentle" to "typing_language_detection_aggressive",
    ),
    compare(
        "typing_mistype_tolerance_title", typingWide,
        off = { repo.setMistypeTolerance(50) }, on = { repo.setMistypeTolerance(200) },
        crop = HelpCrop.TEXT, labels = "=50%" to "=200%",
    ),
    compare(
        // Reading the word as a whole phrase mends it too, whatever this one says.
        "typing_fix_several_slips_title", typingWide.seededWith { typingPlainRule() },
        off = { repo.setSlipFixes(SlipFixes.OFF) }, on = { repo.setSlipFixes(SlipFixes.EAGER) },
        crop = HelpCrop.TEXT, labels = "typing_fix_several_slips_off" to "typing_fix_several_slips_eager",
    ),
    toggle(
        "typing_curly_apostrophe_title",
        typed {
            if (service.uiState.value.settings.autoText.curlyApostrophe) typingThrough("CurlyApostropheConnection")
            pause(1500)
            type("dont cant wont isnt ")
        },
        crop = HelpCrop.TEXT,
    ) { setCurlyApostrophe(it) },
)

// ---------------------------------------------------------------- Writing

/** Half a sentence in a field that asks for no capitals, with them asked for everywhere. */
private val typingUncapped = KbShot("", text = "Hello. ", steps = { typingCaret(7); type("how are you") }).seededWith { repo.setAutoCapitalizeAnyField(true) }

/** [glyph] is the mark the punctuation model would put on the full stop key after "how are you". */
private fun KbSteps.typingMark(glyph: String) =
    typingState { it.copy(keyFaces = it.keyFaces.copy(smartPunctuation = glyph)) }

private val TYPING_WRITING: List<HelpShot> = listOf(
    compare(
        "typing_capitals_apps_title", typingUncapped,
        off = { }, on = { repo.setCapitalsForApp("com.example.messages", false) },
        crop = HelpCrop.TEXT, labels = "common_default" to "typing_capitals_apps_none",
    ),
    toggle(
        "typing_auto_capitalize_word_parts_title",
        // Shift is asked about when the field says where the caret went, so it answers after each hyphen.
        typed {
            pause(1500)
            typingEcho()
            type("well-")
            typingEcho()
            type("known twenty-")
            typingEcho()
            type("one")
        }.seededWith {
            repo.setAutoCapitalizeAnyField(true)
            repo.setAutoCapitalizeWords(true)
        },
        crop = HelpCrop.TEXT,
    ) { setAutoCapitalizeWordParts(it) },
    toggle(
        "typing_caps_lock_after_send_title",
        KbShot("", action = "send", steps = {
            typingPress(KeyAction.CapsLock)
            type("HELLO")
            typingPress(KeyAction.Enter)
        }),
        crop = HelpCrop.KEYBOARD,
    ) { setCapsLockAfterSend(it) },
    toggle(
        "typing_shift_recase_caret_title",
        KbShot("", text = "hello world", steps = { typingCaret(11); typingPress(KeyAction.Shift) }),
        crop = HelpCrop.TEXT,
    ) { setShiftRecasesWordAtCaret(it) },
    toggle(
        "typing_shift_recase_inside_title",
        KbShot("", text = "hello world", steps = { typingCaret(8); typingPress(KeyAction.Shift) }),
        crop = HelpCrop.TEXT,
    ) { setShiftRecasesWordAroundCaret(it) },
    toggle(
        "typing_shift_recase_space_title",
        typed { type("hello "); typingEcho(); typingPress(KeyAction.Shift) },
        crop = HelpCrop.TEXT,
    ) { setShiftRecasesWordBeforeSpace(it) },
    toggle(
        "typing_shift_recase_title_first_title",
        // In a mix of cases, and with no word that keeps capitals of its own.
        KbShot("", text = "see you Monday", steps = { select("see you Monday"); typingPress(KeyAction.Shift) }),
        crop = HelpCrop.TEXT,
    ) { setRecaseTitleFirst(it) },
    toggle(
        "typing_dot_endings_title",
        // The space typed after the mark leaves the caret behind it until the field answers.
        typed { type("google."); glideCaretToEnd(); type("com "); glideCaretToEnd(); type("is up ") }.seededWith { repo.setAutoSpaceAfterPunctuation(true) },
        crop = HelpCrop.TEXT,
    ) { setJoinDotEndings(it) },
    toggle(
        "typing_language_punctuation_spacing_title",
        // The space put before a mark leaves the caret behind it until the field answers.
        typed { type("bonjour!"); glideCaretToEnd(); type(" merci!"); glideCaretToEnd() }.seededWith { layout("builtin_french") },
        crop = HelpCrop.TEXT,
    ) { setLanguagePunctuationSpacing(it) },
    toggle(
        "typing_space_mixed_scripts_title",
        KbShot("", text = "\u6211\u7528", steps = { typingCaret(2); type("iPhone ") }),
        crop = HelpCrop.TEXT,
    ) { setSpaceMixedScripts(it) },
    toggle(
        "typing_smart_punctuation_title",
        typed {
            type("how are you")
            // The mark comes from a model the user downloads.
            if (service.uiState.value.settings.autoText.smartPunctuation) typingMark("?")
        },
        crop = HelpCrop.KEYBOARD,
    ) { setSmartPunctuation(it) },
    toggle(
        "typing_smart_punctuation_comma_title",
        typed {
            type("if you have time")
            typingMark(if (service.uiState.value.settings.autoText.smartPunctuationComma) "," else ".")
        }.seededWith { repo.setSmartPunctuation(true) },
        crop = HelpCrop.KEYBOARD,
    ) { setSmartPunctuationComma(it) },
    toggle(
        "typing_space_after_suggestion_title",
        typed { type("birthd"); pause(1500); settle(); tap("birthday"); type("cake") },
        crop = HelpCrop.TEXT,
    ) { setAutoSpaceAfterSuggestion(it) },
    toggle(
        "typing_auto_close_before_text_title",
        KbShot("", text = "hello", steps = { typingCaret(0); type("(") }).seededWith { repo.setAutoCloseBrackets(true) },
        crop = HelpCrop.TEXT,
    ) { setAutoCloseBeforeText(it) },
    toggle(
        "typing_backspace_empty_pair_title",
        // Three pairs: one closing bracket left over is no wider than the cursor beside it.
        typed {
            type("see ")
            for (opener in listOf("(", "[", "{")) {
                type(opener)
                typingEcho()
            }
            repeat(3) {
                typingPress(KeyAction.Delete)
                typingEcho()
            }
        }.seededWith { repo.setAutoCloseBrackets(true) },
        crop = HelpCrop.TEXT,
    ) { setBackspaceDeletesEmptyPair(it) },
    toggle(
        "typing_continue_lists_title",
        KbShot("", kind = "multiline", steps = { type("- milk"); typingEcho(); type("\n"); glideCaretToEnd(); type("eggs") }),
        crop = HelpCrop.TEXT,
    ) { setContinueLists(it) },
    toggle(
        "typing_hide_composing_underline_title",
        // The chat's box draws the line only where the text asks for it; the other fields draw it whatever comes.
        KbShot("", mode = "chat", steps = {
            toolsALiftApp()
            val hidden = { service.uiState.value.settings.textEditing.hideComposingUnderline }
            typingThrough("PlainComposingConnection", { false }, hidden)
            type("hello")
        }),
        crop = HelpCrop.TEXT,
    ) { setHideComposingUnderline(it) },
)

/** Help pictures for corrections, suggestions, chips, codes and the writing aids: on the keyboard. */
internal val HELP_TYPING: List<HelpShot> =
    TYPING_KEYS + TYPING_AUTOPILOT + TYPING_CHIPS + TYPING_CODES + TYPING_CORRECTIONS + TYPING_WRITING +
        TYPING_SUGGESTIONS + TYPING_HARDWARE + TYPING_SNIPPETS + TYPING_CLIPS

/** Help pictures for corrections, suggestions, chips, codes and the writing aids: in the settings app. */
internal val SCREENS_TYPING: List<HelpScreen> = TYPING_SCREENS
