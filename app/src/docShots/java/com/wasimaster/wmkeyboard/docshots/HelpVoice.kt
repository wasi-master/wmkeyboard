package com.wasimaster.wmkeyboard.docshots

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.os.PersistableBundle
import android.provider.UserDictionary
import android.speech.SpeechRecognizer
import androidx.compose.ui.test.performTouchInput
import com.wasimaster.wmkeyboard.app.lock.AppLockSecret
import com.wasimaster.wmkeyboard.app.lock.AppLockSession
import com.wasimaster.wmkeyboard.app.lock.AppLockTargets
import com.wasimaster.wmkeyboard.core.clipboard.ClipboardStore
import com.wasimaster.wmkeyboard.core.clipboard.LinkPreview
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.notes.NoteStore
import com.wasimaster.wmkeyboard.core.selection.SelectionMacro
import com.wasimaster.wmkeyboard.core.settings.AiProvider
import com.wasimaster.wmkeyboard.core.settings.AppLockMethod
import com.wasimaster.wmkeyboard.core.settings.ClipChipButton
import com.wasimaster.wmkeyboard.core.settings.ClipChipHoldButton
import com.wasimaster.wmkeyboard.core.settings.ClipHeaderItem
import com.wasimaster.wmkeyboard.core.settings.ClipHoldAction
import com.wasimaster.wmkeyboard.core.settings.ClipSwipePin
import com.wasimaster.wmkeyboard.core.settings.ClipTimeLabel
import com.wasimaster.wmkeyboard.core.settings.CopiedCodeChip
import com.wasimaster.wmkeyboard.core.settings.DigitShuffle
import com.wasimaster.wmkeyboard.core.settings.PrivacyShadePhoto
import com.wasimaster.wmkeyboard.core.settings.SelectionMacroPlacement
import com.wasimaster.wmkeyboard.core.settings.SensitiveClipHandling
import com.wasimaster.wmkeyboard.core.settings.SettingsDepth
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.core.settings.VoiceBarSettings
import com.wasimaster.wmkeyboard.core.settings.toolKeysOf
import com.wasimaster.wmkeyboard.core.tools.NoteLineExtra
import com.wasimaster.wmkeyboard.ime.ClipImageViewer
import com.wasimaster.wmkeyboard.ime.PanelMode
import com.wasimaster.wmkeyboard.ime.lock.LockableTools
import java.io.File
import org.robolectric.Robolectric

/** The app the harness's text field belongs to, as the keyboard sees it. */
private const val VOICE_HOST_APP = "com.example.messages"

private const val VOICE_ERRAND = "Pick up milk and eggs on the way home"
private const val VOICE_MEETING = "Meeting moved to 3 pm, room 204 on the second floor"
private const val VOICE_RECIPE = "https://example.com/recipes/apple-pie"
private const val VOICE_SECRET = "aB3!kZ9xQ7z"
private const val VOICE_MINUTE = 60_000L

// ---------------------------------------------------------------- voice typing

/** The recognizer's answer: [text] as its best guess. */
private fun voiceHeardBundle(text: String): Bundle = Bundle().apply {
    putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf(text))
}

/** The voice panel with the microphone open and half a sentence heard. */
private val voiceListening = KbShot("", seed = { grant(android.Manifest.permission.RECORD_AUDIO) }, steps = {
    panel(PanelMode.VOICE)
    speech { triggerOnReadyForSpeech(Bundle()); triggerOnRmsChanged(8f) }
    speech { triggerOnPartialResults(voiceHeardBundle("see you at the station")) }
})

/** The same dictation on the compact bar over the keys. */
private val voiceOnStrip = voiceListening.seededWith { repo.setVoiceUiMode(VoiceBarSettings.MODE_STRIP) }

/**
 * A phrase said behind a finished sentence, on the bar over the keys in the
 * typing mode [mode]: [landed] in the field, or still being heard. After a
 * full stop a phrase put in plain shows the space and the capital it lacks.
 */
private fun voiceAfterSentence(mode: String, landed: Boolean) = voiceOnStrip.copy(text = "I am late.", steps = {
    glideCaretToEnd()
    panel(PanelMode.VOICE)
    speech { triggerOnReadyForSpeech(Bundle()); triggerOnRmsChanged(8f) }
    val heard = voiceHeardBundle("see you at six")
    speech { if (landed) triggerOnResults(heard) else triggerOnPartialResults(heard) }
    settle()
}).seededWith { repo.setVoiceTypingMode(mode) }

/** [text] said, recognized and put in the field, the microphone closed again. */
private fun voiceSaid(text: String) = KbShot("", seed = {
    grant(android.Manifest.permission.RECORD_AUDIO)
    repo.setVoiceContinuous(false)
}, steps = {
    panel(PanelMode.VOICE)
    speech { triggerOnReadyForSpeech(Bundle()) }
    speech { triggerOnResults(voiceHeardBundle(text)) }
    settle()
})

/** A server for transcription, so there is a second engine to pick. */
private suspend fun Seed.voiceServer() {
    repo.setVoiceServerUrl("https://voice.example.com")
}

/** An empty field with the Voice tool on the toolbar. */
private val voiceToolbar = KbShot("", seed = {
    grant(android.Manifest.permission.RECORD_AUDIO)
    repo.setToolbarTools(toolKeysOf(ToolbarTool.CLIPBOARD, ToolbarTool.EMOJI, ToolbarTool.VOICE, ToolbarTool.TRANSLATE))
})

private val voiceTypingShots = listOf(
    toggle("voice_enabled_title", voiceToolbar) { setVoiceEnabled(it) },
    still(
        "voice_hold_picks_title",
        voiceToolbar.copy(steps = {
            holdDescription("Voice")
            // The menu opens as the finger lifts.
            keysNode("Voice").performTouchInput { up() }
            settle()
        }).seededWith {
            // There is a choice of modes only with the bar over the keys.
            repo.setVoiceUiMode(VoiceBarSettings.MODE_STRIP)
        },
        aboveDp = 190,
    ),
    gallery(
        "voice_typing_title",
        "voice_typing_block" to voiceAfterSentence(VoiceBarSettings.TYPING_BLOCK, landed = false),
        "voice_typing_interactive" to voiceAfterSentence(VoiceBarSettings.TYPING_INTERACTIVE, landed = true),
        "voice_typing_plain" to voiceAfterSentence(VoiceBarSettings.TYPING_PLAIN, landed = true),
        crop = HelpCrop.TEXT,
    ),
    gallery(
        "voice_listening_look_title",
        "voice_listening_look_ring" to voiceListening.seededWith { repo.setVoiceListeningLook(VoiceBarSettings.LOOK_RING) },
        "voice_listening_look_wave" to voiceListening.seededWith { repo.setVoiceListeningLook(VoiceBarSettings.LOOK_WAVE) },
    ),
    toggle(
        "voice_mic_switch_title",
        voiceListening.seededWith { repo.setVoiceMic(VoiceBarSettings.MIC_BLUETOOTH) },
        crop = HelpCrop.KEYBOARD,
    ) { setVoiceMicSwitch(it) },
    toggle("voice_engine_picker_title", voiceListening.seededWith { voiceServer() }, crop = HelpCrop.KEYBOARD) { setVoiceEnginePicker(it) },
    toggle(
        "voice_engine_pills_title",
        voiceListening.seededWith { voiceServer(); repo.setVoiceEnginePicker(true) },
        crop = HelpCrop.KEYBOARD,
    ) { setVoiceEnginePills(it) },
    toggle("voice_strip_language_title", voiceOnStrip.seededWith { repo.setVoiceLanguages(listOf("en", "es")) }, crop = HelpCrop.KEYBOARD) {
        setVoiceStripLanguageChip(it)
    },
    toggle("voice_strip_mic_right_title", voiceOnStrip) { setVoiceStripMicRight(it) },
    toggle("voice_strip_slim_title", voiceOnStrip, crop = HelpCrop.KEYBOARD) { setVoiceStripSlim(it) },
    toggle(
        "voice_strip_close_done_title",
        voiceSaid("see you at the station").seededWith { repo.setVoiceUiMode(VoiceBarSettings.MODE_STRIP) },
        crop = HelpCrop.KEYBOARD,
        aboveDp = 60,
    ) { setVoiceStripCloseWhenDone(it) },
    toggle("voice_punctuation_title", voiceSaid("hello comma how are you question mark"), crop = HelpCrop.TEXT) {
        setVoiceSpokenPunctuation(it)
    },
    toggle("voice_suppress_punctuation_title", voiceSaid("I am here, are you coming?"), crop = HelpCrop.TEXT) {
        setVoiceSuppressPunctuation(it)
    },
    toggle("voice_suppress_symbols_title", voiceSaid("It costs \$5 + tax, 50% off"), crop = HelpCrop.TEXT) {
        setVoiceSuppressSymbols(it)
    },
    toggle("voice_mask_swearing_title", voiceSaid("the bastard bus is late again"), crop = HelpCrop.TEXT) { setVoiceMaskSwearing(it) },
    toggle(
        "voice_ai_tidy_title",
        voiceSaid("um so let's meet at three no at four").let { said ->
            said.copy(steps = { said.steps(this); pause(1500); settle() })
        }.seededWith { voiceFakeAi("Let's meet at four.") },
        crop = HelpCrop.TEXT,
    ) { setVoiceAiTidy(it) },
)

// ---------------------------------------------------------------- a made-up AI server

private fun voiceJson(text: String): String =
    text.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")

/** A chat-completions endpoint that always says [answer], word by word when asked to stream. */
private fun voiceAiRoute(answer: String) = FakeApi.Route("/chat/completions", type = "text/event-stream") { req ->
    if (req.body.contains("\"stream\":true") || req.body.contains("\"stream\": true")) {
        answer.split(Regex("(?<= )")).map { piece ->
            "data: {\"choices\":[{\"delta\":{\"content\":\"${voiceJson(piece)}\"}}]}\n\n".toByteArray()
        } + "data: [DONE]\n\n".toByteArray()
    } else {
        listOf("{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"${voiceJson(answer)}\"}}]}".toByteArray())
    }
}

private suspend fun Seed.voiceFakeAi(answer: String) {
    val api = fakeWeb(voiceAiRoute(answer))
    repo.setAiProvider(AiProvider.OPENAI_COMPATIBLE)
    repo.setAiCompatibleUrl(api.base)
    repo.setAiCompatibleModel("gpt-4o-mini")
}

// ---------------------------------------------------------------- the clipboard

/** Fills the clipboard history before the keyboard starts; [fill] gets the store and the time now. */
private fun Seed.voiceHistory(fill: ClipboardStore.(now: Long) -> Unit) {
    val file = File(context.filesDir, "clipboard/history.json")
    file.delete()
    file.parentFile?.mkdirs()
    val store = ClipboardStore(file, imagesDir = File(context.filesDir, ClipImageViewer.IMAGES_DIR))
    store.fill(System.currentTimeMillis())
    store.save()
}

/** One pinned address, a link, an errand and a meeting, newest last. */
private fun Seed.voiceClips() = voiceHistory { now ->
    add("42 Example Street, Springfield", now = now - 90 * VOICE_MINUTE)?.let { setPinned(it.id, true) }
    add(VOICE_RECIPE, now = now - 40 * VOICE_MINUTE)
    add(VOICE_ERRAND, now = now - 20 * VOICE_MINUTE)
    add(VOICE_MEETING, now = now - 10 * VOICE_MINUTE)
}

/** A picture in the history, made up, [height] pixels tall. */
private fun ClipboardStore.voicePicture(context: android.content.Context, seed: Int, height: Int, now: Long) {
    val image = File(context.filesDir, "${ClipImageViewer.IMAGES_DIR}/voice-$seed.png")
    image.parentFile?.mkdirs()
    image.writeBytes(FakeApi.tile(seed, width = 240, height = height))
    addImage(image, "image/png", now = now)
}

/** The clipboard panel over [voiceClips], with [more] done on it. */
private fun voicePanel(more: KbSteps.() -> Unit = {}) = KbShot("", seed = { voiceClips() }, steps = {
    panel(PanelMode.CLIPBOARD)
    more()
})

/** The clipboard's search open over [voiceClips], with [query] typed in it. */
private fun voiceSearch(query: String) = voicePanel {
    service.onClipboardSearchToggle()
    settle()
    type(query)
    settle()
}

private val voiceClipboardShots = listOf(
    still(
        "clipboard_named_group",
        voicePanel { tap("Clipboard, switch clipboard") }.seededWith {
            repo.addNamedClipboard("Work", "work")
            repo.addNamedClipboard("Recipes", "recipes")
        },
        // The menu opens upwards, over the app.
        aboveDp = 190,
    ),
    // With the search bar on: without it the header drops its name for a count when the button comes.
    toggle("clipboard_add_button_title", voicePanel().seededWith { repo.setClipboardSearch(true) }) { setClipboardAddButton(it) },
    toggle(
        "clipboard_backspace_undoes_paste_title",
        voicePanel {
            tap(VOICE_ERRAND)
            settle()
            key(Key(label = "", action = KeyAction.Delete))
            settle()
        },
        crop = HelpCrop.TEXT,
    ) { setClipboardBackspaceUndoesPaste(it) },
    toggle("clipboard_bump_on_paste_title", voicePanel { tap(VOICE_ERRAND); settle() }, crop = HelpCrop.KEYBOARD) { setClipboardBumpOnPaste(it) },
    gallery(
        "clipboard_collect_joiner_title",
        *listOf("clipboard_collect_joiner_newline" to "\n", "clipboard_collect_joiner_comma" to ", ", "clipboard_collect_joiner_bar" to " | ")
            .map { (label, joiner) ->
                label to typed {
                    copy("Milk")
                    tap("Collect copies here")
                    copy("Eggs")
                    copy("Bread")
                    panel(PanelMode.CLIPBOARD)
                }.seededWith {
                    repo.setClipboardChipButton(ClipChipButton.COLLECT)
                    repo.setClipboardCollectJoiner(joiner)
                }
            }.toTypedArray(),
    ),
    toggle(
        "clipboard_confirm_pinned_delete_title",
        voicePanel { tap("Delete"); settle() },
        crop = HelpCrop.KEYBOARD,
    ) { setClipboardConfirmPinnedDelete(it) },
    toggle(
        "clipboard_grid_rows_title",
        voicePanel().copy(seed = {
            voiceHistory { now ->
                add("Blue tickets", now = now - 50 * VOICE_MINUTE)
                add("Gate B12", now = now - 40 * VOICE_MINUTE)
                add("Bring the cake", now = now - 30 * VOICE_MINUTE)
                add("$VOICE_MEETING. Bring the drawings, the samples and last week's list of questions.", now = now - 20 * VOICE_MINUTE)
                add(VOICE_ERRAND, now = now - 10 * VOICE_MINUTE)
            }
        }),
        crop = HelpCrop.KEYBOARD,
    ) { setClipboardGridRows(it) },
    compare(
        "clipboard_header_items_title", voicePanel(),
        off = { repo.setClipboardHeaderItems(emptySet()) },
        on = { repo.setClipboardHeaderItems(setOf(ClipHeaderItem.SPACE, ClipHeaderItem.BACKSPACE, ClipHeaderItem.ENTER)) },
        labels = "=None" to "=Space, backspace and Enter",
    ),
    toggle("clipboard_hold_paste_title", voicePanel { hold(VOICE_ERRAND) }, crop = HelpCrop.KEYBOARD) { setClipboardHoldPaste(it) },
    compare(
        "clipboard_hold_shown_title", voicePanel { hold(VOICE_ERRAND) },
        off = { repo.setClipboardHoldHidden(emptySet()) },
        on = {
            repo.setClipboardHoldHidden(ClipHoldAction.entries.toSet() - setOf(ClipHoldAction.EDIT, ClipHoldAction.QR, ClipHoldAction.PIN, ClipHoldAction.DELETE))
        },
        crop = HelpCrop.KEYBOARD,
        labels = "=All" to "=Some turned off",
    ),
    toggle(
        "clipboard_image_view_button_title",
        voicePanel().copy(seed = {
            voiceHistory { now ->
                add(VOICE_ERRAND, now = now - 20 * VOICE_MINUTE)
                voicePicture(context, 3, 180, now - 10 * VOICE_MINUTE)
            }
        }),
        crop = HelpCrop.KEYBOARD,
    ) { setClipboardImageViewButton(it) },
    toggle(
        "clipboard_keep_deleted_places_title",
        voicePanel { tap("Delete"); settle() }.copy(seed = {
            voiceHistory { now ->
                add("Gate B12", now = now - 50 * VOICE_MINUTE)
                add(VOICE_RECIPE, now = now - 40 * VOICE_MINUTE)
                add(VOICE_ERRAND, now = now - 20 * VOICE_MINUTE)
                add(VOICE_MEETING, now = now - 10 * VOICE_MINUTE)
            }
        }),
        crop = HelpCrop.KEYBOARD,
    ) { setClipboardKeepDeletedPlaces(it) },
    toggle(
        "clipboard_keep_rich_text_title",
        typed {
            service.getSystemService(ClipboardManager::class.java).setPrimaryClip(
                ClipData.newHtmlText("", "Dinner on Friday, bring dessert", "<b>Dinner</b> on <i>Friday</i>, <a href=\"https://example.com\">bring dessert</a>"),
            )
            settle()
            panel(PanelMode.CLIPBOARD)
        }.seededWith { repo.setClipboardTypeTags(true) },
        crop = HelpCrop.KEYBOARD,
    ) { setClipboardKeepRichText(it) },
    compare(
        "clipboard_line_spacing_title", voicePanel(),
        off = { repo.setClipboardLineSpacing(100) }, on = { repo.setClipboardLineSpacing(200) },
        crop = HelpCrop.KEYBOARD, labels = "=100%" to "=200%",
    ),
    // A preview once fetched stays with its clip, so the clip that was copied with the setting off has none.
    compare(
        "clipboard_link_previews_title",
        voicePanel(),
        off = {
            voiceHistory { now ->
                add(VOICE_ERRAND, now = now - 20 * VOICE_MINUTE)
                add(VOICE_RECIPE, now = now - 10 * VOICE_MINUTE)
            }
            repo.setClipboardLinkPreviews(false)
        },
        on = {
            voiceHistory { now ->
                add(VOICE_ERRAND, now = now - 20 * VOICE_MINUTE)
                add(VOICE_RECIPE, now = now - 10 * VOICE_MINUTE)?.let {
                    setLinkPreview(it.id, LinkPreview(title = "Apple pie with a lattice top", description = "Six apples, one hour.", siteName = "Example Recipes"))
                }
            }
            repo.setClipboardLinkPreviews(true)
        },
        crop = HelpCrop.KEYBOARD,
    ),
    compare(
        "clipboard_over_keys_height_title", voicePanel { service.onClipboardKeysToggle(); settle() },
        off = { repo.setPanelOverKeysExtraHeightDp(0) }, on = { repo.setPanelOverKeysExtraHeightDp(120) },
        crop = HelpCrop.SCREEN, labels = "=+0 dp" to "=+120 dp",
    ),
    toggle(
        "clipboard_regex_whole_title",
        voiceSearch("[a-z]+ [a-z]+").copy(seed = {
            voiceHistory { now ->
                add(VOICE_ERRAND, now = now - 20 * VOICE_MINUTE)
                add("blue tickets", now = now - 10 * VOICE_MINUTE)
            }
            repo.setClipboardSearchRegex(true)
        }),
        crop = HelpCrop.KEYBOARD,
        aboveDp = 60,
    ) { setClipboardRegexWhole(it) },
    toggle(
        "clipboard_search_all_title",
        voiceSearch("milk").copy(seed = {
            repo.addNamedClipboard("Recipes", "recipes")
            voiceHistory { now ->
                add("Warm milk, two eggs and a cup of flour", now = now - 30 * VOICE_MINUTE)?.let { moveToShelf(listOf(it.id), "recipes") }
                add(VOICE_ERRAND, now = now - 20 * VOICE_MINUTE)
            }
            // Room over the keys for the other clipboard's clip as well.
            repo.setPanelOverKeysExtraHeightDp(120)
        }),
        crop = HelpCrop.KEYBOARD,
    ) { setClipboardSearchAll(it) },
    toggle(
        "clipboard_search_notes_title",
        voiceSearch("milk").seededWith {
            val file = File(context.filesDir, NoteStore.FILE_PATH)
            file.delete()
            file.parentFile?.mkdirs()
            val notes = NoteStore(file)
            notes.add("Oat milk, bread and apples for Saturday", title = "Shopping")
            notes.save()
        },
        crop = HelpCrop.KEYBOARD,
        aboveDp = 60,
    ) { setClipboardSearchNotes(it) },
    toggle("clipboard_search_regex_title", voiceSearch("milk|room"), crop = HelpCrop.KEYBOARD, aboveDp = 60) { setClipboardSearchRegex(it) },
    // Swiped and let go, and off the card by then: a finger left on a clip that does not swipe is a hold.
    toggle(
        "clipboard_swipe_delete_title",
        voicePanel { glideSwipe(VOICE_ERRAND, 420f) },
        crop = HelpCrop.KEYBOARD,
    ) { setClipboardSwipeToDelete(it) },
    // The same swipe to the right, which deletes as shipped and pins with Right picked.
    compare(
        "clipboard_swipe_pin_title", voicePanel { glideSwipe(VOICE_ERRAND, 420f) },
        off = { repo.setClipboardSwipePin(ClipSwipePin.OFF) },
        on = { repo.setClipboardSwipePin(ClipSwipePin.RIGHT) },
        crop = HelpCrop.KEYBOARD,
        labels = "core_settings_clip_swipe_pin_off_label" to "core_settings_clip_swipe_pin_right_label",
    ),
    clip(
        "clipboard_type_out_title",
        voicePanel { record { tap(VOICE_ERRAND); pause(1500) } }.seededWith { repo.setClipboardTypeOutPastes(true) },
        // Up to the field at the top of the screen, where the letters appear.
        aboveDp = 400,
    ),
    toggle(
        "clipboard_undo_delete_title",
        voicePanel { tap("Delete"); settle() }.seededWith { repo.setClipboardConfirmPinnedDelete(false) },
        crop = HelpCrop.KEYBOARD,
    ) { setClipboardUndoDelete(it) },
)

// ---------------------------------------------------------------- the copy chip on the strip

private val voiceCopied = typed { copy(VOICE_MEETING) }

/** A full number, spelt the way its chip spells it: a shorter one is not a number to dial, and gets no chip. */
private const val VOICE_PHONE = "+1 202-555-0143"

/** The parts of a clip, an order code, a number and a link, as chips over the history. */
private val voiceParts = typed {
    copy(VOICE_ERRAND)
    copy("Call me at $VOICE_PHONE or see https://example.com")
    panel(PanelMode.CLIPBOARD)
}

/** A password copied a moment ago, kept for a short while as a hidden clip. */
private suspend fun Seed.voiceCopiedSecret() {
    repo.setClipboardSensitiveHandling(SensitiveClipHandling.SHORT_LIVED)
    voiceHistory { now -> add(VOICE_SECRET, now = now - 5_000, sensitive = true) }
}

private val voiceChipShots = listOf(
    gallery(
        "clipboard_chip_button_title",
        "clipboard_chip_button_recent" to typed { copy(VOICE_ERRAND); copy(VOICE_MEETING) }.seededWith {
            repo.setClipboardChipButton(ClipChipButton.RECENT)
            repo.setClipboardRecentChips(3)
        },
        "clipboard_chip_button_collect" to voiceCopied.seededWith { repo.setClipboardChipButton(ClipChipButton.COLLECT) },
        "clipboard_chip_button_delete" to voiceCopied.seededWith { repo.setClipboardChipButton(ClipChipButton.DELETE) },
        "clipboard_chip_button_pin" to voiceCopied.seededWith { repo.setClipboardChipButton(ClipChipButton.PIN) },
        "clipboard_chip_button_none" to voiceCopied.seededWith { repo.setClipboardChipButton(ClipChipButton.NONE) },
        crop = HelpCrop.DIFF,
    ),
    toggle("clipboard_chip_hold_labels_title", typed { copy("Gate B12"); hold("Gate B12") }) { setClipboardChipHoldLabels(it) },
    compare(
        // Icons alone: with their words the three buttons are wider than the strip.
        "clipboard_chip_hold_title",
        typed { copy("Gate B12"); hold("Gate B12") }.seededWith { repo.setClipboardChipHoldLabels(false) },
        off = { repo.setClipboardChipHoldButtons(setOf(ClipChipHoldButton.DELETE)) },
        on = { repo.setClipboardChipHoldButtons(ClipChipHoldButton.entries.toSet()) },
        labels = "=One ticked" to "=All ticked",
    ),
    toggle(
        "clipboard_entity_icons_keep_chips_title",
        voiceParts.seededWith { repo.setClipboardEntityIcons(true) },
        crop = HelpCrop.KEYBOARD,
    ) { setClipboardEntityIconsKeepChips(it) },
    toggle(
        "clipboard_entity_to_clipboard_title",
        voiceParts.copy(steps = { voiceParts.steps(this); tap(VOICE_PHONE); settle() }),
        crop = HelpCrop.SCREEN,
    ) { setClipboardEntityToClipboard(it) },
    // The whole screen for both: which field it is, a password's or any other, is what tells the two apart.
    toggle(
        "clipboard_secret_chip_title",
        KbShot("", kind = "password", hint = "Password", seed = { voiceCopiedSecret() }, steps = {
            // The chip is offered as the field opens, which was before the stored clip had been read.
            val info = requireNotNull(service.currentInputEditorInfo)
            service.onStartInput(info, false)
            service.onStartInputView(info, false)
            settle()
        }),
        crop = HelpCrop.SCREEN,
    ) { setClipboardSecretChipInPasswordFields(it) },
    toggle(
        "clipboard_secret_chip_everywhere_title",
        KbShot("", hint = "Message", seed = { voiceCopiedSecret(); repo.setClipboardSecretChipInPasswordFields(true) }),
        crop = HelpCrop.SCREEN,
    ) { setClipboardSecretChipEverywhere(it) },
    compare(
        "clipboard_suggest_codes_title",
        // With secrets kept like any other clip a code is one too, and its chip comes up whatever this says.
        typed { copy("483920") }.seededWith {
            repo.setClipboardDetectSensitive(true)
            repo.setClipboardSensitiveHandling(SensitiveClipHandling.SHORT_LIVED)
        },
        off = { repo.setClipboardCopiedCodeChip(CopiedCodeChip.OFF) },
        on = { repo.setClipboardCopiedCodeChip(CopiedCodeChip.ANY_FIELD) },
        labels = "core_settings_copied_code_chip_off_label" to "core_settings_copied_code_chip_any_field_label",
    ),
    compare(
        "clipboard_tuck_after_title", typed { copy(VOICE_MEETING); pause(300); settle() }.seededWith { repo.setClipboardTuckExpiredChip(true) },
        off = { repo.setClipboardTuckAfterSeconds(-1) }, on = { repo.setClipboardTuckAfterSeconds(0) },
        labels = "clipboard_tuck_after_expired" to "clipboard_tuck_after_now",
    ),
    toggle(
        "clipboard_tuck_expired_chip_title",
        typed { copy(VOICE_MEETING); pause(2500); settle() }.seededWith { repo.setPasteChipSeconds(1) },
    ) { setClipboardTuckExpiredChip(it) },
)

// ---------------------------------------------------------------- what the history keeps

/** Eight short clips, so a limit of five is seen to bite. */
private fun Seed.voiceManyClips() = voiceHistory { now ->
    listOf("Gate B12", "Blue tickets", "Room 204", "Bring the cake", "Platform 3", "Oat milk", "Half past six", "Ask for Sam")
        .forEachIndexed { i, text -> add(text, now = now - (90 - i * 10) * VOICE_MINUTE) }
}

/** The clipboard panel with every clip saying how long it has left. */
private fun voiceTimeLeft(seed: suspend Seed.() -> Unit) = voicePanel().copy(seed = {
    seed()
    repo.setClipboardTimeLabel(ClipTimeLabel.EXPIRES)
})

private val voiceHistoryShots = listOf(
    toggle(
        "clipboard_history_title",
        typed { copy(VOICE_ERRAND); copy(VOICE_MEETING); panel(PanelMode.CLIPBOARD) },
        crop = HelpCrop.KEYBOARD,
    ) { setClipboardHistory(it) },
    compare(
        "clipboard_expiry_title",
        voiceTimeLeft { voiceHistory { now -> add(VOICE_ERRAND, now = now - 20 * VOICE_MINUTE); add(VOICE_MEETING, now = now - 10 * VOICE_MINUTE) } },
        off = { repo.setClipboardExpiryMinutes(60) }, on = { repo.setClipboardExpiryMinutes(24 * 60) },
        crop = HelpCrop.KEYBOARD, labels = "=1 hour" to "=24 hours",
    ),
    compare(
        "clipboard_max_title", voicePanel().copy(seed = { voiceManyClips() }),
        off = { repo.setClipboardMaxItems(5) }, on = { repo.setClipboardMaxItems(100) },
        crop = HelpCrop.KEYBOARD, labels = "=5" to "=100",
    ),
    compare(
        "clipboard_max_chars_title",
        typed {
            copy("The path starts behind the old mill, follows the river for a mile and crosses it at the second bridge. Keep left at the fork.")
            panel(PanelMode.CLIPBOARD)
        },
        off = { repo.setClipboardMaxTextChars(0) }, on = { repo.setClipboardMaxTextChars(40) },
        crop = HelpCrop.KEYBOARD, labels = "=No limit" to "=40 characters",
    ),
    toggle(
        "clipboard_pinned_folders_title",
        voicePanel().copy(seed = {
            voiceHistory { now ->
                listOf("42 Example Street, Springfield", "Booking EX-2041").forEachIndexed { i, text ->
                    add(text, now = now - (90 - i * 10) * VOICE_MINUTE)?.let { setPinned(it.id, true); setTags(it.id, listOf("Trip")) }
                }
                add(VOICE_ERRAND, now = now - 20 * VOICE_MINUTE)
                add(VOICE_MEETING, now = now - 10 * VOICE_MINUTE)
            }
        }),
        crop = HelpCrop.KEYBOARD,
    ) { setClipboardPinnedFolders(it) },
    toggle("clipboard_pinned_in_place_title", voicePanel(), crop = HelpCrop.KEYBOARD) { setClipboardPinnedInPlace(it) },
    // ------------------------------------------------------------ rules for copies
    toggle(
        "clipboard_detect_sensitive_title",
        typed { copy(VOICE_ERRAND); copy(VOICE_SECRET); panel(PanelMode.CLIPBOARD) }
            .seededWith { repo.setClipboardSensitiveHandling(SensitiveClipHandling.SHORT_LIVED) },
        crop = HelpCrop.KEYBOARD,
    ) { setClipboardDetectSensitive(it) },
    toggle("clipboard_file_ending_links_title", typed { copy("bun.sh"); panel(PanelMode.CLIPBOARD) }, crop = HelpCrop.KEYBOARD) {
        setClipboardFileEndingLinks(it)
    },
    toggle(
        "clipboard_password_paste_title",
        KbShot("", kind = "password", seed = {
            repo.setClipboardSensitiveHandling(SensitiveClipHandling.KEEP)
            voiceHistory { now ->
                add(VOICE_ERRAND, now = now - 20 * VOICE_MINUTE)
                add(VOICE_SECRET, now = now - VOICE_MINUTE)
            }
        }, steps = { panel(PanelMode.CLIPBOARD); tap(VOICE_SECRET); settle() }),
        crop = HelpCrop.KEYBOARD,
    ) { setClipboardClearAfterPasswordPaste(it) },
    compare(
        "clipboard_sensitive_expiry_title",
        voiceTimeLeft { voiceCopiedSecret() },
        off = { repo.setClipboardSensitiveExpiryMinutes(5) }, on = { repo.setClipboardSensitiveExpiryMinutes(60) },
        crop = HelpCrop.KEYBOARD, labels = "=5 minutes" to "=60 minutes",
    ),
    gallery(
        "clipboard_sensitive_title",
        *listOf(
            "core_settings_sensitive_clip_keep_label" to SensitiveClipHandling.KEEP,
            "core_settings_sensitive_clip_short_lived_label" to SensitiveClipHandling.SHORT_LIVED,
            "core_settings_sensitive_clip_never_save_label" to SensitiveClipHandling.NEVER_SAVE,
        ).map { (label, handling) ->
            label to typed { copy(VOICE_ERRAND); copy(VOICE_SECRET); panel(PanelMode.CLIPBOARD) }
                .seededWith { repo.setClipboardSensitiveHandling(handling) }
        }.toTypedArray(),
    ),
    toggle(
        "clipboard_trust_app_mark_title",
        typed {
            val marked = ClipData.newPlainText("", "Dinner at eight on Friday")
            marked.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
            service.getSystemService(ClipboardManager::class.java).setPrimaryClip(marked)
            settle()
            panel(PanelMode.CLIPBOARD)
        }.seededWith { repo.setClipboardSensitiveHandling(SensitiveClipHandling.SHORT_LIVED) },
        crop = HelpCrop.KEYBOARD,
    ) { setClipboardTrustAppMark(it) },
)

// ---------------------------------------------------------------- privacy, learning and lists

/** Android's personal dictionary with two rows: a name, and "omw" for "On my way!". */
internal class VoiceWordsProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
        val columns = projection?.map { it }?.toTypedArray() ?: arrayOf(UserDictionary.Words._ID, UserDictionary.Words.WORD)
        val cursor = MatrixCursor(columns)
        listOf(Triple(1L, "Kavindra", null), Triple(2L, "On my way!", "omw")).forEach { (id, word, shortcut) ->
            cursor.addRow(
                columns.map<String, Any?> { column ->
                    when (column) {
                        UserDictionary.Words._ID -> id
                        UserDictionary.Words.WORD -> word
                        UserDictionary.Words.SHORTCUT -> shortcut
                        UserDictionary.Words.FREQUENCY -> 250
                        else -> null
                    }
                }.toTypedArray(),
            )
        }
        return cursor
    }

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}

private fun voiceAndroidWords() {
    Robolectric.setupContentProvider(VoiceWordsProvider::class.java, UserDictionary.AUTHORITY)
}

/** A made-up photo on the privacy shade, the shade up over a chat. */
private val voiceShadePhoto = KbShot("", mode = "chat", seed = {
    val name = "photo_1.img"
    PrivacyShadePhoto.file(context.filesDir, name)?.let { photo ->
        photo.parentFile?.mkdirs()
        photo.writeBytes(FakeApi.tile(2, width = 540, height = 960))
    }
    repo.setPrivacyShadePhoto(name)
    repo.setPrivacyShadeOn(true)
}, steps = {
    toolsAShade()
    // The photo is decoded on a thread of its own.
    pause(1000)
})

private val voicePrivacyShots = listOf(
    still("privacy_incognito_group_title", KbShot("", seed = { repo.setIncognito(true) })),
    compare(
        "privacy_incognito_apps_title",
        off = { repo.setIncognitoApp(VOICE_HOST_APP, null) }, on = { repo.setIncognitoApp(VOICE_HOST_APP, true) },
        crop = HelpCrop.KEYBOARD, labels = "=App not added" to "=Always incognito",
    ),
    compare(
        "privacy_password_shuffle_title", KbShot("", kind = "password"),
        off = { repo.setPasswordShuffle(DigitShuffle.OFF) }, on = { repo.setPasswordShuffle(DigitShuffle.EACH_OPEN) },
        crop = HelpCrop.KEYBOARD, labels = "tooldetail_numpad_shuffle_off" to "tooldetail_numpad_shuffle_open",
    ),
    toggle("privacy_dict_shortcuts_title", typed { type("omw"); pause(1500); settle() }.seededWith { voiceAndroidWords() }) {
        setExpandUserDictShortcuts(it)
    },
    // Whole: the one word that differs, cut out alone, is not cut the same in both looks.
    toggle(
        "privacy_use_system_dictionary_title",
        typed { type("kavin"); pause(1500); settle() }.seededWith { voiceAndroidWords() },
        crop = HelpCrop.KEYBOARD,
    ) {
        setUseSystemDictionary(it)
    },
    // A new word is counted once its text has settled, long after a shot is over, so the kept word is there from the start.
    compare(
        "privacy_learn_typing_title",
        typed { type("rimel"); pause(1500); settle() }.seededWith { repo.setAutocorrect(false) },
        off = { repo.setLearnFromTyping(false) },
        on = { repo.setLearnFromTyping(true); lexicon("rimello" to 6) },
        crop = HelpCrop.KEYBOARD,
    ),
    toggle(
        "typing_smart_note_line_clips_incognito_title",
        // Not "north", which puts the flags of two countries on the strip.
        typed { type("meet at the garden"); pause(1500); settle() }.seededWith {
            voiceHistory { now -> add("Meet at the garden gate at six\nBring the blue tickets", now = now - 10 * VOICE_MINUTE) }
            repo.setSmartChipNoteLines(true)
            repo.setSmartChipNoteLineExtras(setOf(NoteLineExtra.CLIPS))
            repo.setIncognito(true)
        },
    ) { setSmartChipNoteLineClipsInIncognito(it) },
    compare(
        "typing_continue_lists_apps_title",
        KbShot("", kind = "multiline", seed = { repo.setContinueLists(true) }, steps = { type("- milk"); typingEcho(); type("\n"); glideCaretToEnd(); type("eggs") }),
        off = { repo.setContinueListsSkipped(VOICE_HOST_APP, false) }, on = { repo.setContinueListsSkipped(VOICE_HOST_APP, true) },
        crop = HelpCrop.TEXT, labels = "=App not added" to "=App added",
    ),
    compare(
        "tooldetail_privacy_shade_apps_title", KbShot("", mode = "chat", steps = { toolsAShade() }),
        off = { repo.setPrivacyShadeApp(VOICE_HOST_APP, false) }, on = { repo.setPrivacyShadeApp(VOICE_HOST_APP, true) },
        crop = HelpCrop.SCREEN, labels = "=App not added" to "=App added",
    ),
    still("tooldetail_privacy_shade_photo_group", voiceShadePhoto, crop = HelpCrop.SCREEN),
    compare(
        "tooldetail_privacy_shade_photo_opacity_title", voiceShadePhoto,
        off = { repo.setPrivacyShadePhotoOpacity(0.2f) }, on = { repo.setPrivacyShadePhotoOpacity(0.9f) },
        crop = HelpCrop.SCREEN, labels = "=20%" to "=90%",
    ),
)

// ---------------------------------------------------------------- the selection actions

/** "north gate" selected in a short message, the selection actions on. */
private val voiceSelected = KbShot(
    "", text = "Meet me at the north gate at noon",
    seed = { repo.setSelectionMacrosEnabled(true) },
    steps = { select("north gate") },
)

/** The actions with an icon of their own, drawn as icons. */
private suspend fun Seed.voiceIconsOnly() {
    listOf(SelectionMacro.SELECT_ALL, SelectionMacro.COPY, SelectionMacro.CUT, SelectionMacro.PASTE, SelectionMacro.DELETE, SelectionMacro.SHARE)
        .forEach { repo.setSelectionMacroIconOnly(it, true) }
}

/** A bar with little on it but AI, two of the AI actions picked. */
private val voiceAiButtons = voiceSelected.seededWith {
    voiceFakeAi("Meet me at the north gate.")
    repo.setSelectionMacros(setOf(SelectionMacro.AI, SelectionMacro.COPY))
}

/** A time in a message, and the Zones action opened on it. */
private val voiceZones = KbShot(
    "", text = "Call at 6:30 PM",
    seed = {
        repo.setSelectionMacrosEnabled(true)
        repo.setSelectionMacros(setOf(SelectionMacro.TIME_ZONES, SelectionMacro.COPY))
        repo.setSelectionMacroTimeZones(listOf("Asia/Tokyo", "America/New_York", "UTC"))
    },
    steps = { select("6:30 PM"); tap("Zones"); settle() },
)

/** 4,500 characters, past what the keyboard reads of a selection. */
private val voiceLongText = "The north gate opens at noon. ".repeat(150)

private val voiceSelectionShots = listOf(
    toggle("selection_macros_title", voiceSelected.copy(seed = {}), crop = HelpCrop.KEYBOARD) { setSelectionMacrosEnabled(it) },
    gallery(
        "selection_macros_placement_title",
        "selection_macros_placement_row" to voiceSelected.seededWith { repo.setSelectionMacroPlacement(SelectionMacroPlacement.OWN_ROW) },
        "selection_macros_placement_strip" to voiceSelected.seededWith { repo.setSelectionMacroPlacement(SelectionMacroPlacement.STRIP) },
    ),
    toggle(
        "selection_macros_every_title",
        KbShot("", text = voiceLongText, seed = { repo.setSelectionMacrosEnabled(true) }, steps = {
            val end = voiceLongText.length
            requireNotNull(service.currentInputConnection).setSelection(0, end)
            service.onUpdateSelection(end, end, 0, end, -1, -1)
            settle()
        }),
        crop = HelpCrop.KEYBOARD,
    ) { setSelectionMacrosInEverySelection(it) },
    toggle("selection_macros_count_title", voiceSelected) { setSelectionMacrosShowCount(it) },
    toggle(
        "selection_macros_caret_title",
        KbShot("", text = "Meet me at the north gate at noon", seed = { repo.setSelectionMacrosEnabled(true) }),
        crop = HelpCrop.KEYBOARD,
    ) { setSelectionMacrosWithoutSelection(it) },
    compare("selection_macros_icons_title", voiceSelected, off = {}, on = { voiceIconsOnly() }, labels = "=Names" to "=Icon only"),
    compare(
        "selection_macros_icon_size_title", voiceSelected.seededWith { voiceIconsOnly() },
        off = { repo.setSelectionMacroIconSize(12f) }, on = { repo.setSelectionMacroIconSize(28f) },
        labels = "=12" to "=28",
    ),
    compare(
        "selection_macros_text_size_title", voiceSelected,
        off = { repo.setSelectionMacroTextSize(10f) }, on = { repo.setSelectionMacroTextSize(18f) },
        labels = "=10" to "=18",
    ),
    compare(
        "selection_macros_reorder_title", voiceSelected, off = {},
        on = { repo.setSelectionMacroOrder(listOf(SelectionMacro.SHARE, SelectionMacro.TRANSLATE, SelectionMacro.COPY)) },
        labels = "=As shipped" to "=Share and Translate first",
    ),
    compare(
        "selection_macros_ai_title", voiceAiButtons,
        off = { repo.setSelectionMacroAiActions(emptyList()) },
        on = { repo.setSelectionMacroAiActions(listOf("builtin_fix_grammar", "builtin_shorter")) },
        labels = "=None picked" to "=Two picked",
    ),
    toggle(
        "selection_macros_ai_icons_title",
        voiceAiButtons.seededWith { repo.setSelectionMacroAiActions(listOf("builtin_fix_grammar", "builtin_shorter")) },
    ) { setSelectionMacroAiIconOnly(it) },
    still("selection_macros_zones_title", voiceZones),
    toggle("selection_macros_zones_sort_title", voiceZones) { setSelectionMacroSortZones(it) },
)

/** Help pictures for voice, the clipboard, privacy and the selection menu: on the keyboard. */
internal val HELP_VOICE: List<HelpShot> =
    voiceTypingShots + voiceClipboardShots + voiceChipShots + voiceHistoryShots + voicePrivacyShots + voiceSelectionShots

// ---------------------------------------------------------------- the settings app

/** The app lock on, answered with [method] and [secret], nothing opened yet. */
private suspend fun Seed.voiceLocked(method: AppLockMethod, secret: String) {
    AppLockSession.clear()
    AppLockSession.clearConfig()
    AppLockSession.prompting = null
    repo.setAppLockMethod(method, AppLockSecret.hash(secret))
    repo.setAppLockTargets(AppLockTargets.defaultIds)
    repo.setAppLockEnabled(true)
}

/** The app lock on, and its own screen already opened with the PIN. */
private suspend fun Seed.voiceUnlocked() {
    voiceLocked(AppLockMethod.PIN, "2580")
    AppLockSession.grantConfig()
    AppLockSession.grant(android.os.SystemClock.elapsedRealtime())
    repo.setSettingsDepth(SettingsDepth.EVERYTHING)
}

/** Help pictures for voice, the clipboard, privacy and the selection menu: in the settings app. */
internal val SCREENS_VOICE: List<HelpScreen> = listOf(
    screenStill("voice_mic_title", "voice", setting = "voice_mic_title", crop = HelpCrop.SCREEN) { tap("Microphone") },
    screenStill("voice_engine_title", "voice", seed = { voiceServer() }, setting = "voice_engine_title"),
    screenStill(
        "voice_hold_engine_title", "voice",
        seed = { voiceServer(); repo.setSettingsDepth(SettingsDepth.EVERYTHING) },
        setting = "voice_hold_engine_title", crop = HelpCrop.SCREEN,
    ) { tap("Engine for press and hold") },
    screenStill(
        "clipboard_refused_image_title", "clipboard/rules",
        seed = { repo.setSettingsDepth(SettingsDepth.EVERYTHING) },
        setting = "clipboard_refused_image_title", crop = HelpCrop.SCREEN,
    ) { tap("Pictures an app won't take") },
    screenStill(
        "lipi_latin_input_title", "selection_macros",
        seed = {
            repo.setSelectionMacrosEnabled(true)
            repo.setSelectionMacroEnabled(SelectionMacro.CONVERT_SCRIPT, true)
            repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        },
        setting = "lipi_latin_input_title", crop = HelpCrop.SCREEN,
    ) { tap("Plain letters are read as") },
    // ------------------------------------------------------------ the app lock
    screenStill("privacy_lock_enabled_title", "applock", seed = { voiceLocked(AppLockMethod.PIN, "2580") }),
    // The locked page with no sheet over it: the gate asks once by itself, unless a check is marked open already.
    screenStill(
        "privacy_lock_behaviour_group_title", "dictionary",
        seed = { voiceLocked(AppLockMethod.PIN, "2580"); AppLockSession.prompting = "docs" },
    ) { AppLockSession.prompting = null },
    HelpScreen(
        "privacy_lock_method_title", HelpShot.GALLERY,
        listOf(
            HelpScreenFrame("privacy_lock_method_pin", "dictionary", seed = { voiceLocked(AppLockMethod.PIN, "2580") }),
            HelpScreenFrame("privacy_lock_method_pattern", "dictionary", seed = { voiceLocked(AppLockMethod.PATTERN, "0124678") }),
        ),
        HelpCrop.SCREEN,
    ),
    screenStill(
        "privacy_lock_relock_title", "applock", seed = { voiceUnlocked() },
        setting = "privacy_lock_relock_title", crop = HelpCrop.SCREEN,
    ) { tap("Ask again") },
    screenStill(
        "privacy_lock_tools_title", "applock",
        seed = {
            voiceUnlocked()
            for (tool in listOf(ToolbarTool.CLIPBOARD, ToolbarTool.NOTES)) repo.setAppLockTarget(LockableTools.idOf(tool), true)
        },
        // The link opens the group's fold by itself: a tap on its heading would close it.
        setting = "privacy_lock_tools_title", crop = HelpCrop.SCREEN,
    ),
)
