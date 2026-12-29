package com.wasimaster.wmkeyboard.docshots

import android.app.AppOpsManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Environment
import android.os.Process
import com.wasimaster.wmkeyboard.core.files.FileEntry
import com.wasimaster.wmkeyboard.core.grammar.GrammarFix
import com.wasimaster.wmkeyboard.core.grammar.GrammarLint
import com.wasimaster.wmkeyboard.core.handwriting.HwPoint
import com.wasimaster.wmkeyboard.core.handwriting.HwStroke
import com.wasimaster.wmkeyboard.core.settings.AiProvider
import com.wasimaster.wmkeyboard.core.settings.FilesRecycleBin
import com.wasimaster.wmkeyboard.core.settings.GrammarDialect
import com.wasimaster.wmkeyboard.core.settings.InkFade
import com.wasimaster.wmkeyboard.core.settings.StickerSuggestStyle
import com.wasimaster.wmkeyboard.core.settings.StickerTriggerAction
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.core.settings.TranslateEngine
import com.wasimaster.wmkeyboard.core.settings.toolKeysOf
import com.wasimaster.wmkeyboard.core.stickers.ProcessedSticker
import com.wasimaster.wmkeyboard.core.stickers.StickerAddResult
import com.wasimaster.wmkeyboard.core.stickers.StickerPackStore
import com.wasimaster.wmkeyboard.core.stickers.StickerUses
import com.wasimaster.wmkeyboard.core.tools.ReplySource
import com.wasimaster.wmkeyboard.core.tools.TypingTestMode
import com.wasimaster.wmkeyboard.core.translate.OfflineModelState
import com.wasimaster.wmkeyboard.ime.AiUi
import com.wasimaster.wmkeyboard.ime.DeepLWriteUi
import com.wasimaster.wmkeyboard.ime.HandwritingStatus
import com.wasimaster.wmkeyboard.ime.HandwritingUi
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import com.wasimaster.wmkeyboard.ime.PanelMode
import com.wasimaster.wmkeyboard.ime.ReplyEntry
import com.wasimaster.wmkeyboard.ime.WMKeyboardService
import com.wasimaster.wmkeyboard.ime.files.FileAction
import com.wasimaster.wmkeyboard.ime.files.FileManagerCallbacks
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow

// ---------------------------------------------------------------- what the pictures are made of

// ---- handwriting

private fun toolsAStroke(vararg points: Pair<Int, Int>): HwStroke =
    HwStroke(points.mapIndexed { index, (x, y) -> HwPoint(x.toFloat(), y.toFloat(), index * 16L) })

/** "hi!" by hand, in the canvas's pixels. */
private val toolsAHello = listOf(
    toolsAStroke(300 to 90, 298 to 160, 296 to 230, 295 to 300, 294 to 360),
    toolsAStroke(295 to 270, 320 to 235, 355 to 215, 390 to 225, 405 to 260, 408 to 310, 412 to 360),
    toolsAStroke(520 to 225, 518 to 270, 518 to 315, 524 to 360),
    toolsAStroke(520 to 150, 524 to 154),
    toolsAStroke(650 to 90, 647 to 160, 644 to 230, 642 to 290),
    toolsAStroke(641 to 350, 645 to 356),
)

/** Opens the writing canvas with a model on the phone and [strokes] on it. */
private fun KbSteps.toolsAInk(strokes: List<HwStroke> = toolsAHello) {
    panel(PanelMode.HANDWRITING)
    pause(800)
    settle()
    typingState { it.copy(handwriting = it.handwriting.copy(status = HandwritingStatus.READY, strokes = strokes)) }
}

/** Changes the canvas and moves on at once: waiting here would swallow the fade a clip is about. */
private fun KbSteps.toolsAInkNow(change: (HandwritingUi) -> HandwritingUi) {
    val field = WMKeyboardService::class.java.getDeclaredField("_uiState").apply { isAccessible = true }
    @Suppress("UNCHECKED_CAST")
    val flow = field.get(service) as MutableStateFlow<KeyboardUiState>
    flow.value = flow.value.let { it.copy(handwriting = change(it.handwriting)) }
}

private val toolsAWriting = typed { toolsAInk() }

// ---- translate

private const val TOOLS_A_ASKED = "Where is the station?"
private const val TOOLS_A_ANSWER = "¿Dónde está la estación?"

/** The Translate panel with a sentence and its Spanish in it, as if a provider had answered. */
private fun KbSteps.toolsATranslated(asked: String = TOOLS_A_ASKED, answer: String = TOOLS_A_ANSWER, typing: Boolean = false, quiet: Boolean = false) {
    panel(PanelMode.TRANSLATE)
    pause(800)
    typingState {
        it.copy(
            mediaQuery = asked,
            mediaSearchActive = typing,
            translate = it.translate.copy(
                translated = answer, detectedSource = "en", translating = false, error = null, liveTyping = quiet,
            ),
        )
    }
}

private fun toolsATranslate(steps: KbSteps.() -> Unit) = typed(steps).seededWith { repo.setTranslateTargetLang("es") }

/** The list of languages to translate into, three of them on the phone. */
private val toolsALanguages = typed {
    toolsATranslated(asked = "", answer = "")
    typingState { it.copy(translate = it.translate.copy(models = listOf("es", "ja", "sv").associateWith { OfflineModelState.Downloaded })) }
    tap("Select the language")
}.seededWith {
    repo.setTranslateTargetLang("es")
    repo.setTranslateEngine(TranslateEngine.ON_DEVICE)
}

// ---- stickers

/** A round face in [color], drawn as a sticker with nothing behind it. */
private fun toolsAFace(color: Int, smile: Boolean): ByteArray {
    val bitmap = Bitmap.createBitmap(320, 320, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = 0xFFFFFFFF.toInt()
    canvas.drawCircle(160f, 160f, 152f, paint)
    paint.color = color
    canvas.drawCircle(160f, 160f, 138f, paint)
    paint.color = 0xFF2B2B2B.toInt()
    canvas.drawCircle(115f, 130f, 14f, paint)
    canvas.drawCircle(205f, 130f, 14f, paint)
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 12f
    paint.strokeCap = Paint.Cap.ROUND
    if (smile) canvas.drawArc(RectF(95f, 120f, 225f, 235f), 20f, 140f, false, paint)
    else canvas.drawArc(RectF(120f, 185f, 200f, 245f), 200f, 140f, false, paint)
    return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
}

/** One pack of the user's own stickers; the last of them is the one sent most recently. */
private fun Seed.toolsAStickers() {
    StickerPackStore.attach(context)
    val store = StickerPackStore.get(context)
    store.packs().forEach { store.deletePack(it.id) }
    StickerUses.clear(context)
    val pack = requireNotNull(store.createPack("My stickers"))
    val faces = listOf(
        Triple("hello", 0xFFFFD54F.toInt(), true), Triple("hello friend", 0xFF81C784.toInt(), true),
        Triple("hello there", 0xFF64B5F6.toInt(), true), Triple("miss you", 0xFFBA68C8.toInt(), false),
        Triple("thank you", 0xFFFF8A65.toInt(), true),
    )
    for ((name, color, smile) in faces) {
        val keywords = if (name.startsWith("hello")) listOf("hello") else emptyList()
        // The store takes WebP or GIF; whatever draws the file goes by its bytes.
        val image = ProcessedSticker(toolsAFace(color, smile), "image/webp", animated = false, aspectRatio = 1f)
        val added = store.addSticker(pack.id, image, name = name, keywords = keywords)
        if (name == "thank you" && added is StickerAddResult.Added) StickerUses.used(context, "local_${pack.id}_${added.sticker.id}")
    }
}

/** A chat with "hello" typed, which the user's own stickers answer. */
private val toolsAStickerWord = KbShot("", mode = "chat", seed = {
    toolsAStickers()
    repo.setStickerSuggest(true)
}, steps = { type("hello"); pause(2000); settle() })

// ---- grammar

private const val TOOLS_A_COLOURS = "My favourite colour is gray."

/** What the checker says about [TOOLS_A_COLOURS] in one kind of English. */
private fun KbSteps.toolsALints(vararg fixes: Pair<String, String>) {
    panel(PanelMode.GRAMMAR)
    pause(1500)
    typingState { state ->
        state.copy(
            grammar = state.grammar.copy(
                sourceText = TOOLS_A_COLOURS,
                lints = fixes.map { (word, fix) ->
                    val at = TOOLS_A_COLOURS.indexOf(word)
                    GrammarLint(
                        at, at + word.length, original = word, kind = "Spelling",
                        message = "Did you mean “$fix”?", suggestions = listOf(GrammarFix("replace", fix)),
                    )
                },
                checking = false, checkedOnce = true, available = true, moduleHint = null, notice = null,
            ),
        )
    }
}

// ---- files

private fun toolsAFolder() = File(Environment.getExternalStorageDirectory(), "Trip")

/** A folder of a trip: two folders, two photos, two texts and a hidden file. */
private fun Seed.toolsATrip() {
    shadowOf(context.getSystemService(AppOpsManager::class.java))
        .setMode("android:manage_external_storage", Process.myUid(), context.packageName, AppOpsManager.MODE_ALLOWED)
    val trip = toolsAFolder()
    File(trip, "Maps").mkdirs()
    File(trip, "Tickets").mkdirs()
    File(trip, "Beach.jpg").writeBytes(FakeApi.tile(3, "jpg"))
    File(trip, "Harbour.jpg").writeBytes(FakeApi.tile(12, "jpg"))
    File(trip, "Notes.txt").writeText("Train at nine from platform four.\nThe room is booked for two nights.\nAsk at the desk for the garden key.")
    File(trip, "Packing list.txt").writeText("Raincoat\nCharger\nBook")
    File(trip, ".places").writeText("cache")
}

/** Does [action] in the Files tool, as a tap in its panel would. */
private fun KbSteps.toolsAFile(action: FileAction) {
    val held = WMKeyboardService::class.java.getDeclaredField("filesToolDelegate").apply { isAccessible = true }.get(service) as Lazy<*>
    val controller = requireNotNull(held.value)
    val callbacks = controller.javaClass.getMethod("getCallbacks").apply { isAccessible = true }.invoke(controller) as FileManagerCallbacks
    callbacks.onAction(action)
    pause(1200)
    settle()
}

/** The Files tool on the trip's folder, then [then]. */
private fun toolsAFiles(then: KbSteps.() -> Unit = {}) = typed {
    // Opened as its button does: the panel alone is there for another tool's pick, and lists nothing.
    tool(ToolbarTool.FILES)
    pause(800)
    toolsAFile(FileAction.OpenFolder(toolsAFolder().path))
    then()
}.seededWith { toolsATrip() }

private fun toolsAEntry(name: String): FileEntry {
    val file = File(toolsAFolder(), name)
    return FileEntry(file.path, file.name, isDirectory = false, size = file.length(), modifiedMs = file.lastModified(), mime = "text/plain")
}

// ---- AI reply

/** An AI that is set up and never asked: what it says is put in by hand. */
private suspend fun Seed.toolsAAi() {
    repo.setAiProvider(AiProvider.OPENAI_COMPATIBLE)
    repo.setAiCompatibleUrl("http://127.0.0.1:9")
    repo.setAiCompatibleModel("gpt-4o-mini")
}

private val toolsATheirs = ReplyEntry("Are you free for lunch on Friday?", source = ReplySource.CLIPBOARD)

/** The reply panel holding [entries] and the drafted [replies]. */
private fun KbSteps.toolsAReplies(entries: List<ReplyEntry>, replies: List<String> = emptyList()) {
    panel(PanelMode.AI_REPLY)
    pause(1000)
    typingState { it.copy(ai = AiUi.Idle, aiReply = it.aiReply.copy(entries = entries, candidates = replies, notice = null)) }
}

private fun toolsADrafts(vararg replies: String) =
    typed { toolsAReplies(listOf(toolsATheirs), replies.toList()) }.seededWith { toolsAAi() }

private fun toolsAReplyFrames(key: String, vararg frames: Pair<String, KbShot>) =
    HelpShot(key, HelpShot.COMPARE, frames.map { HelpFrameSpec(it.first, it.second) }, HelpCrop.KEYBOARD)

// ---------------------------------------------------------------- the pictures

private fun toolsAHandwriting(): List<HelpShot> = listOf(
    // A finger's writing, taken as ink or not.
    toggle(
        "tooldetail_handwriting_stylus_title",
        typed { toolsAInk(if (toolsANow().settings.handwritingStylusOnly) emptyList() else toolsAHello) },
        crop = HelpCrop.KEYBOARD,
    ) { setHandwritingStylusOnly(it) },
    // Two words written one after the other, and what they came to.
    toggle(
        "tooldetail_handwriting_auto_space_title",
        typed {
            toolsAInk(emptyList())
            val gap = if (toolsANow().settings.handwritingBehavior.handwritingAutoSpace) " " else ""
            service.currentInputConnection?.commitText("good${gap}morning", 1)
            settle()
        },
        crop = HelpCrop.TEXT,
    ) { setHandwritingAutoSpace(it) },
    toggle("tooldetail_handwriting_draw_title", toolsAWriting, crop = HelpCrop.KEYBOARD) { setHandwritingDrawOnScreen(it) },
    compare(
        "tooldetail_handwriting_pen_width_title", toolsAWriting,
        off = { repo.setHandwritingPenWidth(2f) }, on = { repo.setHandwritingPenWidth(10f) },
        crop = HelpCrop.KEYBOARD, labels = "=2 dp" to "=10 dp",
    ),
    compare(
        "tooldetail_handwriting_pen_color_title", toolsAWriting,
        off = { repo.setHandwritingPenColor(null) }, on = { repo.setHandwritingPenColor(0xFFE53935) },
        crop = HelpCrop.KEYBOARD, labels = "=Theme" to "=Red",
    ),
    clip(
        "tooldetail_handwriting_ink_fade_title",
        typed {
            toolsAInk()
            record {
                hold(300)
                // Only ink that was being read dissolves, as the word lands.
                toolsAInkNow { it.copy(recognizing = true) }
                hold(300)
                service.currentInputConnection?.commitText("hi! ", 1)
                toolsAInkNow { it.copy(strokes = emptyList(), recognizing = false) }
                repeat(6) { hold(40) }
                hold(800)
            }
        }.seededWith { repo.setHandwritingInkFade(InkFade.DISSOLVE) },
    ),
    compare(
        "tooldetail_handwriting_height_title", toolsAWriting,
        off = { repo.setHandwritingPanelExtraHeight(0) }, on = { repo.setHandwritingPanelExtraHeight(120) },
        crop = HelpCrop.KEYBOARD, labels = "=0 dp" to "=120 dp",
    ),
    still(
        "tooldetail_handwriting_full_screen_title",
        KbShot("", mode = "chat", steps = {
            toolsAInk(emptyList())
            typingState { it.copy(handwriting = it.handwriting.copy(fullScreen = true, strokes = toolsAHello)) }
        }),
        crop = HelpCrop.SCREEN,
    ),
    gallery(
        "tooldetail_handwriting_models_header",
        "=No model" to typed {
            toolsAInk(emptyList())
            typingState { it.copy(handwriting = it.handwriting.copy(status = HandwritingStatus.NEED_MODEL, modelBytes = 20_000_000L)) }
        },
        "=Downloaded" to toolsAWriting,
    ),
)

private fun toolsATranslation(): List<HelpShot> = listOf(
    toggle(
        "tooldetail_translate_type_into_field_title",
        toolsATranslate {
            val into = toolsANow().settings.translate.typeIntoField
            toolsATranslated(typing = true, quiet = into)
            if (into) service.currentInputConnection?.commitText(TOOLS_A_ANSWER, 1)
            settle()
        },
        crop = HelpCrop.TEXT,
    ) { setTranslateTypeIntoField(it) },
    toggle("tooldetail_translate_small_panel_title", toolsATranslate { toolsATranslated(typing = true) }, crop = HelpCrop.KEYBOARD) {
        setTranslateSmallPanel(it)
    },
    toggle(
        "tooldetail_translate_two_rows_title",
        toolsATranslate { toolsATranslated(typing = true) }.seededWith { RuntimeEnvironment.setQualifiers("+w851dp-h393dp-land") },
        crop = HelpCrop.KEYBOARD,
    ) { setTranslateTwoRowsSideways(it) },
    toggle(
        "tooldetail_translate_clear_on_insert_title",
        toolsATranslate {
            toolsATranslated()
            service.onTranslateInsert()
            settle()
        },
        crop = HelpCrop.KEYBOARD,
    ) { setTranslateClearOnInsert(it) },
    toggle(
        "tooldetail_translate_manual_title",
        toolsATranslate { toolsATranslated(answer = if (toolsANow().settings.translate.manual) "" else TOOLS_A_ANSWER, typing = true) },
        crop = HelpCrop.KEYBOARD,
    ) { setTranslateManual(it) },
    // A tap on the chip opens Translate on the words, or puts the Spanish where they stood.
    HelpShot(
        "tooldetail_translate_hint_replaces_title", HelpShot.COMPARE,
        listOf(
            HelpFrameSpec("common_off", toolsATranslate {
                type("good morning in spanish")
                toolsATranslated("good morning", "buenos días")
            }),
            HelpFrameSpec("common_on", toolsATranslate { type("buenos días ") }),
        ),
        HelpCrop.TEXT,
    ),
    toggle(
        "tooldetail_translate_word_at_caret_title",
        toolsATranslate {
            type("what is thunder")
            panel(PanelMode.TRANSLATE)
            pause(1500)
            typingState {
                if (it.mediaQuery.isEmpty()) it
                else it.copy(translate = it.translate.copy(translated = "trueno", detectedSource = "en", translating = false, error = null))
            }
        },
        crop = HelpCrop.KEYBOARD,
    ) { setTranslateWordAtCaret(it) },
    // The engine's own button on the panel. Its menu hangs off the edge of the screen here.
    gallery(
        "tooldetail_translate_engine_title",
        "core_settings_translate_engine_online_label" to
            toolsATranslate { toolsATranslated() }.seededWith { repo.setTranslateEngine(TranslateEngine.ONLINE) },
        "core_settings_translate_engine_on_device_label" to
            toolsATranslate { toolsATranslated() }.seededWith { repo.setTranslateEngine(TranslateEngine.ON_DEVICE) },
        "core_settings_translate_engine_auto_label" to
            toolsATranslate { toolsATranslated() }.seededWith { repo.setTranslateEngine(TranslateEngine.AUTO) },
        crop = HelpCrop.KEYBOARD,
    ),
    toggle("tooldetail_translate_downloaded_first_title", toolsALanguages.seededWith { repo.setTranslateOnlyDownloaded(false) }, crop = HelpCrop.KEYBOARD) {
        setTranslateDownloadedFirst(it)
    },
    toggle("tooldetail_translate_only_downloaded_title", toolsALanguages.seededWith { repo.setTranslateDownloadedFirst(false) }, crop = HelpCrop.KEYBOARD) {
        setTranslateOnlyDownloaded(it)
    },
)

private fun toolsAPictures(): List<HelpShot> = listOf(
    toggle(
        "tooldetail_sticker_recent_first_title",
        KbShot("", mode = "chat", seed = { toolsAStickers() }, steps = {
            panel(PanelMode.STICKER)
            pause(1500)
            settle()
            // The panel opens on its online tab.
            tap("My stickers")
            pause(2500)
            settle()
        }),
        crop = HelpCrop.KEYBOARD,
    ) { setOwnStickersRecentFirst(it) },
    toggle("tooldetail_sticker_suggest_title", toolsAStickerWord, crop = HelpCrop.KEYBOARD) { setStickerSuggest(it) },
    gallery(
        "tooldetail_sticker_suggest_style_title",
        "tooldetail_sticker_suggest_style_tray" to toolsAStickerWord.seededWith { repo.setStickerSuggestStyle(StickerSuggestStyle.TRAY) },
        "tooldetail_sticker_suggest_style_strip" to toolsAStickerWord.seededWith { repo.setStickerSuggestStyle(StickerSuggestStyle.STRIP) },
        "tooldetail_sticker_suggest_style_chip" to toolsAStickerWord.seededWith { repo.setStickerSuggestStyle(StickerSuggestStyle.CHIP) },
    ),
    gallery(
        "tooldetail_sticker_suggest_trigger_title",
        "tooldetail_sticker_suggest_trigger_delete" to toolsASent(StickerTriggerAction.DELETE),
        "tooldetail_sticker_suggest_trigger_keep" to toolsASent(StickerTriggerAction.KEEP),
        crop = HelpCrop.SCREEN,
    ),
    toggle(
        "tooldetail_sticker_suggest_magnify_title",
        toolsAStickerWord.copy(steps = {
            type("hello")
            pause(2000)
            settle()
            holdDescription("Send sticker hello")
        }).seededWith { repo.setStickerSuggestStyle(StickerSuggestStyle.TRAY) },
        crop = HelpCrop.SCREEN,
    ) { setStickerSuggestMagnify(it) },
    compare(
        "tooldetail_media_gif_per_row_title", docs("emoji/gif-panel-trending"),
        off = { repo.setGifPerRow(2) }, on = { repo.setGifPerRow(4) },
        crop = HelpCrop.KEYBOARD, labels = "=2" to "=4",
    ),
    toggle(
        "tooldetail_media_hide_header_title",
        docs("emoji/gif-panel-trending").copy(steps = {
            panel(PanelMode.GIF)
            pause(2000)
            settle()
            // By the GIF's description: a chip over the results has the same words, and scrolls nothing.
            glideSwipe("gif 2", 0f, -400f, millis = 320, lift = false)
        }),
        crop = HelpCrop.KEYBOARD,
    ) { setMediaHideHeaderOnScroll(it) },
    still("tooldetail_gif_collections_group", docs("emoji/gif-long-press")),
    compare(
        "tooldetail_media_limit_title", docs("emoji/gif-panel-trending"),
        off = { repo.setGifPerRow(4); repo.setGifResultLimit(6) }, on = { repo.setGifPerRow(4); repo.setGifResultLimit(24) },
        crop = HelpCrop.KEYBOARD, labels = "=6" to "=24",
    ),
)

/** The word, after the sticker it brought up was sent. */
private fun toolsASent(action: StickerTriggerAction) = toolsAStickerWord.copy(steps = {
    type("see you soon hello")
    pause(2000)
    settle()
    tap("Send sticker hello", substring = true)
    pause(800)
    settle()
    toolsALiftApp()
}).seededWith { repo.setStickerSuggestTrigger(action) }

private fun toolsAWords(): List<HelpShot> = listOf(
    toggle("tooldetail_autocorrect_title", typed { type("teh ") }, crop = HelpCrop.TEXT) { setAutocorrect(it) },
    toggle("tooldetail_selection_actions_title", docs("smart/selection-actions-phone")) { setSelectionMacrosEnabled(it) },
    gallery(
        "tooldetail_grammar_dialect_title",
        "core_settings_grammar_dialect_american_label" to
            KbShot("", text = TOOLS_A_COLOURS, steps = { toolsALints("favourite" to "favorite", "colour" to "color") })
                .seededWith { repo.setGrammarDialect(GrammarDialect.AMERICAN) },
        "core_settings_grammar_dialect_british_label" to
            KbShot("", text = TOOLS_A_COLOURS, steps = { toolsALints("gray" to "grey") })
                .seededWith { repo.setGrammarDialect(GrammarDialect.BRITISH) },
    ),
    still(
        "tooldetail_deepl_group",
        KbShot("", text = "Can you send me the file when you have time for it", steps = {
            panel(PanelMode.GRAMMAR)
            pause(1500)
            typingState {
                it.copy(
                    grammar = it.grammar.copy(
                        sourceText = "Can you send me the file when you have time for it",
                        checking = false, checkedOnce = true, available = true, moduleHint = null, notice = null,
                        rephrase = DeepLWriteUi(
                            source = "Can you send me the file when you have time for it",
                            result = "Could you send me the file when you have a moment?",
                            working = false,
                        ),
                    ),
                )
            }
        }).seededWith { repo.setDeepLApiKey("test-key"); repo.setDeepLWrite(true) },
    ),
    // "WIKI" is not spelled the way the trigger word is.
    toggle("toolai_keyword_case_title", docs("smart/keyword-chip").copy(steps = { type("WIKI"); pause(1000); settle() })) {
        setToolKeywordCaseSensitive(ToolbarTool.WIKIPEDIA, it)
    },
    still("tooldetail_symbols_recents_group", docs("tools/symbols-panel").seededWith { repo.addSymbolRecents(listOf("½", "≈", "→", "€", "π", "x²", "§", "°")) }),
    toggle("tooldetail_currency_auto_fetch_title", docs("smart/currency-chip")) { setCurrencyAutoFetch(it) },
    still("tooldetail_crypto_group_title", toolsACoins("0.5 eth").seededWith { repo.setCryptoEnabled(true) }),
    toggle("tooldetail_crypto_enable_title", toolsACoins("1 btc")) { setCryptoEnabled(it) },
    compare(
        "tooldetail_qr_max_chars_title",
        KbShot("", text = "Meet at the library at ten, then walk to the park. ".repeat(14).trim(), steps = { panel(PanelMode.QR_GEN); pause(800); settle() }),
        off = { repo.setQrMaxChars(500) }, on = { repo.setQrMaxChars(2000) },
        crop = HelpCrop.KEYBOARD, labels = "=500" to "=2,000",
    ),
    still("tooldetail_password_group", docs("tools/password-generator-panel")),
    still("tooldetail_passphrase_group", docs("tools/password-generator-panel").seededWith { repo.setPwPassphraseMode(true) }),
    still("tooldetail_repeat_group", docs("tools/text-repeat-panel")),
    compare(
        "tooldetail_icon_colour_title",
        KbShot("", seed = {
            repo.setToolbarTools(toolKeysOf(ToolbarTool.CLIPBOARD, ToolbarTool.EMOJI, ToolbarTool.NOTES))
            repo.setColoredToolIcons(true)
            repo.setToolbarPinnedToolColors(true)
            repo.setToolIconGradients(false)
        }),
        off = {},
        on = { repo.setToolColor(ToolbarTool.CLIPBOARD, 0xFFE53935) },
        // The bar's icons touch the top of the board: a closer cut comes out a different shape in the dark.
        crop = HelpCrop.KEYBOARD, labels = "=Default" to "=Red",
    ),
)

private fun toolsACoins(amount: String) = docs("smart/currency-chip").copy(steps = { type(amount); pause(1500); settle() })

private fun toolsATypingTest(): List<HelpShot> = listOf(
    gallery(
        "toolai_typing_default_test_title",
        "toolai_typing_mode_time_label" to docs("tools/typing-test-panel").seededWith { repo.setTypingTestMode(TypingTestMode.TIME) },
        "toolai_typing_mode_words_label" to docs("tools/typing-test-panel").seededWith { repo.setTypingTestMode(TypingTestMode.WORDS) },
        "toolai_typing_mode_quote_label" to docs("tools/typing-test-panel").seededWith { repo.setTypingTestMode(TypingTestMode.QUOTE) },
    ),
    compare(
        "toolai_typing_length_title",
        docs("tools/typing-test-panel").seededWith { repo.setTypingTestMode(TypingTestMode.WORDS) },
        off = { repo.setTypingTestWordCount(10) }, on = { repo.setTypingTestWordCount(50) },
        crop = HelpCrop.KEYBOARD, labels = "=10 words" to "=50 words",
    ),
    compare(
        "toolai_typing_assist_title",
        docs("tools/typing-test-panel").copy(steps = {
            panel(PanelMode.TYPING_TEST)
            type(toolsANow().typingTest.words.first { it.length > 2 }.take(2))
            pause(1500)
            settle()
        }),
        off = { repo.setTypingTestSuggestions(false) }, on = { repo.setTypingTestSuggestions(true) },
        crop = HelpCrop.KEYBOARD,
    ),
    still("toolai_typing_achievements_title", docs("tools/typing-test-results")),
)

private fun toolsAFileList(): List<HelpShot> = listOf(
    toggle("files_tool_two_panes_title", toolsAFiles(), crop = HelpCrop.KEYBOARD) { setFilesTwoPanes(it) },
    toggle("files_tool_grid_title", toolsAFiles(), crop = HelpCrop.KEYBOARD) { setFilesGrid(it) },
    toggle("files_tool_tap_previews_title", toolsAFiles { toolsAFile(FileAction.Tap(toolsAEntry("Notes.txt"))) }, crop = HelpCrop.KEYBOARD) {
        setFilesTapPreviews(it)
    },
    toggle("files_tool_thumbnails_title", toolsAFiles(), crop = HelpCrop.KEYBOARD) { setFilesThumbnails(it) },
    toggle("files_tool_folders_first_title", toolsAFiles(), crop = HelpCrop.KEYBOARD) { setFilesFoldersFirst(it) },
    toggle("files_tool_show_hidden_title", toolsAFiles(), crop = HelpCrop.KEYBOARD) { setFilesShowHidden(it) },
    compare(
        "files_tool_recycle_bin_title",
        toolsAFiles {
            toolsAFile(FileAction.Hold(toolsAEntry("Notes.txt")))
            toolsAFile(FileAction.AskDelete)
        },
        off = { repo.setFilesRecycleBin(FilesRecycleBin.OFF) }, on = { repo.setFilesRecycleBin(FilesRecycleBin.MONTH) },
        crop = HelpCrop.KEYBOARD,
        labels = "files_tool_recycle_bin_off" to "files_tool_recycle_bin_month",
    ),
)

private fun toolsAAnswers(): List<HelpShot> = listOf(
    toolsAReplyFrames(
        "toolai_reply_count_title",
        "=2" to toolsADrafts("Yes, Friday works for me!", "Friday is good. Where shall we meet?"),
        "=4" to toolsADrafts(
            "Yes, Friday works for me!", "Friday is good. Where shall we meet?",
            "Sorry, I'm busy on Friday.", "Could we make it Saturday?",
        ),
    ),
    HelpShot(
        "toolai_reply_length_title", HelpShot.GALLERY,
        listOf(
            HelpFrameSpec("toolai_reply_length_short", toolsADrafts("Friday works!", "Sure, what time?")),
            HelpFrameSpec(
                "toolai_reply_length_medium",
                toolsADrafts("Yes, Friday works for me. What time suits you?", "I'd love to. Shall we meet at noon near the office?"),
            ),
            HelpFrameSpec(
                "toolai_reply_length_long",
                toolsADrafts(
                    "Yes, Friday works for me. I have a meeting until half past eleven, so any time after twelve is good. Shall we try the new place by the park?",
                    "I'd love to! I'm free from noon until two. If you tell me what you feel like eating, I can book us a table in the morning.",
                ),
            ),
        ),
        HelpCrop.KEYBOARD,
    ),
    // Match theirs is one or the other of these, by what the other person wrote.
    toolsAReplyFrames(
        "toolai_reply_emoji_title",
        "toolai_reply_emoji_allow" to toolsADrafts("Yes, Friday works for me! 😄", "Lunch sounds great 🍜 Where shall we meet?"),
        "toolai_reply_emoji_avoid" to toolsADrafts("Yes, Friday works for me!", "Lunch sounds great. Where shall we meet?"),
    ),
    toolsAReplyFrames(
        "toolai_reply_image_mode_title",
        "toolai_reply_image_mode_image" to
            typed { toolsAReplies(listOf(ReplyEntry("Screenshot", source = ReplySource.SCREENSHOT, image = true))) }.seededWith { toolsAAi() },
        "toolai_reply_image_mode_ocr" to
            typed {
                toolsAReplies(
                    listOf(
                        ReplyEntry("Are you free for lunch on Friday?", source = ReplySource.SCREENSHOT),
                        ReplyEntry("I think so, let me check", fromMe = true, source = ReplySource.SCREENSHOT),
                    ),
                )
            }.seededWith { toolsAAi() },
    ),
    toggle(
        "toolai_reply_catch_shots_title",
        typed {
            // The newest screenshot of the chat, taken in as the panel opens.
            val caught = toolsANow().settings.ai.reply.catchScreenshots
            toolsAReplies(if (caught) listOf(ReplyEntry("Screenshot", source = ReplySource.SCREENSHOT, image = true)) else emptyList())
        }.seededWith { toolsAAi() },
        crop = HelpCrop.KEYBOARD,
    ) { setAiReplyCatchScreenshots(it) },
    toggle(
        "toolai_reply_strip_chip_title",
        KbShot("", action = "send", seed = { toolsAAi() }, steps = { copy("Are you free for lunch on Friday?"); pause(800); settle() }),
    ) { setAiReplyStripChip(it) },
    // The panel again, after one of its replies was used.
    toggle(
        "toolai_reply_tidy_title",
        typed { toolsAReplies(if (toolsANow().settings.ai.reply.tidyUp) emptyList() else listOf(toolsATheirs)) }.seededWith { toolsAAi() },
        crop = HelpCrop.KEYBOARD,
    ) { setAiReplyTidyUp(it) },
)

/** The second half of [HELP_TOOLSA]: writing, translating, pictures, words, files and replies. */
internal val HELP_TOOLSA_2: List<HelpShot> =
    toolsAHandwriting() + toolsATranslation() + toolsAPictures() + toolsAWords() +
        toolsATypingTest() + toolsAFileList() + toolsAAnswers()
