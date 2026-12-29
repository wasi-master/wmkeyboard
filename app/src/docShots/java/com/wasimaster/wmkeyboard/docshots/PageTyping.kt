package com.wasimaster.wmkeyboard.docshots

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inspector.WindowInspector
import android.widget.EditText
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasScrollToKeyAction
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.core.grammar.GrammarFix
import com.wasimaster.wmkeyboard.core.grammar.GrammarLint
import com.wasimaster.wmkeyboard.core.layout.BuiltInLayouts
import com.wasimaster.wmkeyboard.core.layout.FlickDirection
import com.wasimaster.wmkeyboard.core.layout.HoldActionsKey
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.layout.KeyAlternate
import com.wasimaster.wmkeyboard.core.otp.NotificationOtp
import com.wasimaster.wmkeyboard.core.otp.NotificationOtpBus
import com.wasimaster.wmkeyboard.core.prediction.CorrectionMemory
import com.wasimaster.wmkeyboard.core.prediction.CustomDictionaries
import com.wasimaster.wmkeyboard.core.script.NumeralSystem
import com.wasimaster.wmkeyboard.core.selection.SelectionMacro
import com.wasimaster.wmkeyboard.core.settings.EmojiBarMode
import com.wasimaster.wmkeyboard.core.settings.EmojiMixSource
import com.wasimaster.wmkeyboard.core.settings.EmojiMixSourceKind
import com.wasimaster.wmkeyboard.core.settings.EmojiTabMode
import com.wasimaster.wmkeyboard.core.settings.LEARNED_CORRECTIONS_FILE
import com.wasimaster.wmkeyboard.core.settings.LanguagePickerStyle
import com.wasimaster.wmkeyboard.core.settings.MediaSwitcher
import com.wasimaster.wmkeyboard.core.settings.NumberGrouping
import com.wasimaster.wmkeyboard.core.settings.OctopusPlacement
import com.wasimaster.wmkeyboard.core.settings.RecentWordPlacement
import com.wasimaster.wmkeyboard.core.settings.SelectionMacroPlacement
import com.wasimaster.wmkeyboard.core.settings.SettingsDepth
import com.wasimaster.wmkeyboard.core.settings.SpaceSwipeAction
import com.wasimaster.wmkeyboard.core.settings.SuggestionHotkeyMode
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.core.settings.ToolboxLayout
import com.wasimaster.wmkeyboard.core.settings.TransliterationHintMode
import com.wasimaster.wmkeyboard.core.stickers.ProcessedSticker
import com.wasimaster.wmkeyboard.core.stickers.StickerPackStore
import com.wasimaster.wmkeyboard.core.tools.SmartSuggest
import com.wasimaster.wmkeyboard.ime.DeepLWriteUi
import com.wasimaster.wmkeyboard.ime.PanelMode
import com.wasimaster.wmkeyboard.ime.PasswordManagerUi
import com.wasimaster.wmkeyboard.ime.WordMenuAction
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.abs

// ---------------------------------------------------------------- seeds

/** English and [ids], for the page of the language they belong to. */
private suspend fun Seed.pageTypingLayouts(vararg ids: String) =
    repo.setEnabledLayoutIds(listOf("builtin_qwerty") + ids)

/** A layout of the user's own that a key opens, rather than a language. */
private suspend fun Seed.pageTypingSecondary() {
    val greek = requireNotNull(BuiltInLayouts.byId(BuiltInLayouts.GREEK_ID))
    repo.upsertCustomLayout(greek.copy(id = "custom_greek_letters", name = "Greek letters", secondary = true))
}

/** Letters with a symbol of their own on a swipe up and to the right. */
private suspend fun Seed.pageTypingArms() {
    repo.setKeySwipesOn(true)
    for ((letter, arm) in listOf("e" to "€", "t" to "™", "i" to "!", "s" to "§", "c" to "©")) {
        repo.setKeySwipe(letter, FlickDirection.UP_RIGHT, KeyAlternate(KeyAction.Text, label = arm))
    }
}

/** A file at [path] under the app's own files, gone if an earlier shot wrote it. */
private fun Seed.pageTypingFile(path: String): File {
    val file = File(context.filesDir, path)
    file.delete()
    file.parentFile?.mkdirs()
    return file
}

/** Three fixes the user makes by hand, learned. */
private fun Seed.pageTypingLearnedFixes() {
    val memory = CorrectionMemory(pageTypingFile(LEARNED_CORRECTIONS_FILE))
    memory.setPair("tomorow", "tomorrow", 5)
    memory.setPair("definately", "definitely", 3)
    memory.setPair("recieve", "receive", 4)
    memory.save()
}

/** A word list of the user's own for English. */
private fun Seed.pageTypingCustomDictionary() {
    val dir = CustomDictionaries.languageDir(context.filesDir, "en")
    dir.deleteRecursively()
    dir.mkdirs()
    File(dir, "sailing.txt").writeText("helm 200\nhelmsman 190\nhalyard 180\nmainsail 170\n")
}

/** One source of emoji mixes, on the user's own server. */
private suspend fun Seed.pageTypingMixes() = repo.setEmojiMixSources(
    listOf(
        EmojiMixSource(
            id = "mixes", kind = EmojiMixSourceKind.INDEX, address = "https://example.com/mixes.json",
            pairCount = 1200, refreshedAt = System.currentTimeMillis(),
        ),
    ),
)

/** A round face in [color], drawn as a sticker with nothing behind it. */
private fun pageTypingFace(color: Int): ByteArray {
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
    canvas.drawArc(RectF(95f, 120f, 225f, 235f), 20f, 140f, false, paint)
    return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
}

/** One pack of the user's own stickers, three of them for "hello". */
internal fun Seed.pageTypingStickers() {
    StickerPackStore.attach(context)
    val store = StickerPackStore.get(context)
    store.packs().forEach { store.deletePack(it.id) }
    val pack = requireNotNull(store.createPack("My stickers"))
    val faces = listOf(
        "hello" to 0xFFFFD54F.toInt(), "hello friend" to 0xFF81C784.toInt(), "hello there" to 0xFF64B5F6.toInt(),
    )
    for ((name, color) in faces) {
        // The store takes WebP or GIF; whatever draws the file goes by its bytes.
        val image = ProcessedSticker(pageTypingFace(color), "image/webp", animated = false, aspectRatio = 1f)
        store.addSticker(pack.id, image, name = name, keywords = listOf("hello"))
    }
}

// ---------------------------------------------------------------- answers a phone would give

private const val PAGE_TYPING_BROKEN = "This dont work good and it are broken."
private const val PAGE_TYPING_STORE = "Their going to the store, but there not sure when."
private const val PAGE_TYPING_DEEPL = "Can you send me the file when you have time for it"

/** One issue the checker finds: [word], what is wrong with it and the fixes. */
private class PageTypingIssue(val word: String, val kind: String, val message: String, vararg val fixes: String)

private val pageTypingIssues = mapOf(
    PAGE_TYPING_BROKEN to listOf(
        PageTypingIssue("dont", "Spelling", "Did you mean “don't”?", "don't", "doesn't"),
        PageTypingIssue("it are", "Agreement", "The verb does not agree with “it”.", "it is"),
    ),
    PAGE_TYPING_STORE to listOf(
        PageTypingIssue("Their", "WordChoice", "“Their” means belonging to them. Here it should be “They're”.", "They're"),
        PageTypingIssue("there", "WordChoice", "Did you mean “they're”?", "they're"),
    ),
)

/** The Grammar panel with the issues in [text]. Harper is native code this machine cannot load, so they are put there by hand. */
private fun KbSteps.pageTypingLints(text: String) {
    panel(PanelMode.GRAMMAR)
    pause(1500)
    typingState { state ->
        state.copy(
            grammar = state.grammar.copy(
                sourceText = text,
                lints = pageTypingIssues.getValue(text).map { issue ->
                    val at = text.indexOf(issue.word)
                    GrammarLint(
                        at, at + issue.word.length, original = issue.word, kind = issue.kind, message = issue.message,
                        suggestions = issue.fixes.map { GrammarFix("replace", it) },
                    )
                },
                checking = false, checkedOnce = true, available = true, moduleHint = null, notice = null,
            ),
        )
    }
}

/** The Grammar panel with a sentence DeepL Write has put another way. */
private fun KbSteps.pageTypingRephrase() {
    panel(PanelMode.GRAMMAR)
    pause(1500)
    typingState {
        it.copy(
            grammar = it.grammar.copy(
                sourceText = PAGE_TYPING_DEEPL,
                checking = false, checkedOnce = true, available = true, moduleHint = null, notice = null,
                rephrase = DeepLWriteUi(
                    source = PAGE_TYPING_DEEPL,
                    result = "Could you send me the file when you have a moment?",
                    working = false,
                ),
            ),
        )
    }
}

/** The chip for a color code. WM Chroma is another app, so its answer is put on the strip by hand. */
private fun KbSteps.pageTypingColour() = typingState {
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

/** A code that just came in a notification. The app's id is new each time: a code once offered is not offered twice. */
private fun KbSteps.pageTypingCode() {
    NotificationOtpBus.publish(
        NotificationOtp(
            code = "483920",
            sourcePackage = "com.example.messages.page${System.nanoTime()}",
            sourceApp = "Messages",
            message = "Your verification code is 483920",
            notificationKey = null,
            postedAt = System.currentTimeMillis(),
        ),
    )
    settle()
}

/** Enter in a panel's search box: the keys go down and the results get their room. */
private fun KbSteps.pageTypingSearch() {
    key(Key(label = "", action = KeyAction.Enter))
    pause(2000)
    settle()
}

/** Moves an open menu that runs past the right edge back onto the screen, as a phone's window manager does. */
private fun KbSteps.pageTypingMenuOnScreen() {
    val width = service.resources.displayMetrics.widthPixels
    for (view in WindowInspector.getGlobalWindowViews()) {
        val params = view.layoutParams as? WindowManager.LayoutParams ?: continue
        val over = params.x + view.width - width
        if (params.x <= 0 || over <= 0) continue
        params.x = maxOf(0, params.x - over)
        view.context.getSystemService(WindowManager::class.java).updateViewLayout(view, params)
    }
    settle()
}

/** This view and every view inside it. */
private fun View.pageTypingViews(): List<View> =
    listOf(this) + ((this as? ViewGroup)?.let { group -> (0 until group.childCount).flatMap { group.getChildAt(it).pageTypingViews() } }.orEmpty())

/**
 * Ends the chat above the keyboard, where the keyboard's insets would end it on
 * a phone: here it runs on behind the keys, its field and messages hidden.
 */
private fun KbSteps.pageTypingChatUp() {
    val field = WindowInspector.getGlobalWindowViews().flatMap { it.pageTypingViews() }.first { it is EditText }
    val decor = field.rootView
    var board = (keysNode("a").fetchSemanticsNode().root as ViewRootForTest).view
    while (board.parent !== decor) board = board.parent as View
    decor.findViewById<View>(android.R.id.content).setPadding(0, 0, 0, board.height)
    settle()
}

/**
 * The answer of a sum typed on a number field's keypad. The keyboard holds the
 * sum itself there, and puts its answer up again by hand if it was let go.
 */
private fun KbSteps.pageTypingSum(sum: String, answer: String, digits: Int) = typingState {
    if (it.smart != null) return@typingState it
    it.copy(
        smart = SmartSuggest.SmartHit(
            kind = SmartSuggest.Kind.CALC,
            query = sum,
            result = answer,
            insert = answer,
            replaceSpan = digits,
            tool = ToolbarTool.CALCULATOR,
            prefill = null,
            tiers = listOf(SmartSuggest.ChipTier(sum, answer)),
        ),
    )
}

/**
 * Slides from ?123 onto the "&" of the symbols page, which stands just left of
 * G. The finger waits by ?123 for the page to come up and then goes straight
 * there: on the way it would pass keys that open their own popup.
 */
private fun KbSteps.pageTypingLayerDrag() {
    val start = keysNode("?123").fetchSemanticsNode().boundsInRoot.center
    val target = keysNode("g").fetchSemanticsNode().boundsInRoot
    val out = -45f
    keysNode("?123").performTouchInput {
        down(center)
        moveBy(Offset(0f, out))
    }
    hold(100L)
    // The key under the finger reads ABC by now, so the move goes through one that keeps its name.
    keysNode("Space").performTouchInput {
        moveBy(Offset(target.center.x - target.width * 0.45f - start.x, target.center.y - start.y - out))
    }
    hold(200L)
}

/** Small letters typed on a physical keyboard. */
private fun KbSteps.pageTypingPhysical(word: String) {
    for (letter in word) hardwareKey(KeyEvent.KEYCODE_A + (letter - 'a'))
    settle()
}

/** Glide typing with nothing that stops a stroke to ask about it, and a trail that lasts. */
private suspend fun Seed.pageTypingGlide() {
    repo.setGestureTyping(true)
    repo.setGestureAmbiguityPicker(false)
    repo.setGesturePostTypeCooldownMs(0)
    repo.setGestureTrailDurationMs(900)
}

// ---------------------------------------------------------------- on the keyboard

private val PAGE_TYPING_KB_TYPING: List<KbShot> = listOf(
    KbShot("typing/basics-bangla-digits", seed = {
        layout("builtin_probhat")
        repo.setNumberRow(true)
        repo.setNumeralSystemForLanguage("bn", NumeralSystem.BENGALI)
    }),
    KbShot("typing/autopilot-effect", seed = {
        repo.setSmartHitDetection(true)
        repo.setAutopilotStrength(15)
        repo.setAutopilotVisualScale(2f)
        repo.setAutopilotShowEffect(true)
    }, steps = {
        type("the wea")
        keysNode("t").performClick()
        settle()
        keysNode("h").performClick()
        settle()
    }),
    KbShot("typing/enter-hold-newline", action = "send", seed = {
        repo.setEnterHoldNewline(true)
    }, steps = {
        hold("Send")
    }),
    KbShot("typing/field-adaptation-number-sum", kind = "number", seed = {
        repo.setSmartCalc(true)
    }, steps = {
        // The sum starts from the number the field holds, so its last digit has to be in first.
        type("120")
        pause(500)
        type("/4")
        pause(500)
        settle()
        pageTypingSum("120 ÷ 4", "30", digits = 3)
    }),
    KbShot("typing/flick-keys-grid", seed = {
        layout("asset_en_flick")
        repo.setFlickHints(true)
    }),
    KbShot("typing/thumb-key-grid", seed = {
        layout("asset_en_thumbkey")
    }),
    KbShot("typing/key-swipes-arms", seed = {
        pageTypingArms()
        repo.setFlickHints(true)
    }),
    KbShot("typing/backspace-swipe-selects", seed = {
        repo.setBackspaceSwipeDelete(true)
        repo.setBackspaceSwipeSelects(true)
    }, steps = {
        type("see you at the station")
        drag("Delete", -400f)
        keysLiftDelete()
    }),
    KbShot("typing/modifier-drag", seed = {
        repo.setModifierDrag(true)
    }, steps = {
        keysSlideTo("Shift", "g")
    }),
    KbShot("typing/layer-drag", seed = {
        repo.setLayerDrag(true)
    }, steps = {
        pageTypingLayerDrag()
    }),
    KbShot("typing/numpad-open", steps = {
        panel(PanelMode.NUMPAD)
    }),
    KbShot("typing/spacebar-hold-keys", seed = {
        repo.setSpaceHoldKeys(listOf("@", "#", "&", "%"))
    }, steps = {
        hold("Space")
    }),
    KbShot("typing/glide-trail", seed = {
        pageTypingGlide()
    }, steps = {
        type("say ")
        glideStroke("hello", lift = false)
    }),
    KbShot("typing/glide-live-preview", seed = {
        pageTypingGlide()
        repo.setGestureWordPreview(true)
    }, steps = {
        type("a ")
        glideStroke("wonder", lift = false)
    }),
    KbShot("typing/glide-alternates", seed = {
        pageTypingGlide()
    }, steps = {
        type("say ")
        // Until the field says where its caret is, the strip rests behind the toolbar.
        typingEcho()
        glideStroke("hello")
        pause(1500); settle()
    }),
    KbShot("typing/hardware-numbered-suggestions", hardwareKeyboard = true, seed = {
        repo.setHwSuggestionHotkeys(SuggestionHotkeyMode.LEADER_DIGIT)
        repo.setHwSuggestionHintsAlways(true)
    }, steps = {
        pageTypingPhysical("birthda")
        pause(1500); settle()
        // The numbers wait for the shortcut key, Ctrl pressed twice.
        repeat(2) { hardwareKey(KeyEvent.KEYCODE_CTRL_LEFT) }
        settle()
    }),
    KbShot("typing/symbol-row-two-lines", seed = {
        repo.setSymbolRowEnabled(true)
        repo.setSymbolRowLines(2)
    }),
    KbShot("typing/size-resize-mode", steps = {
        tool(ToolbarTool.RESIZE)
    }),
    KbShot("typing/size-position-floating-resize", mode = "blank", seed = {
        repo.setFloatingKeyboard(false, true)
        repo.setFloatingSize(240, 0.8f)
    }),
    KbShot("typing/glide-multiword", seed = {
        repo.setGestureSpaceMultiWord(true)
    }, steps = { glideStroke("good day", lift = false) }),
    KbShot("tools/toolbox-pills", seed = {
        repo.setToolboxLayout(ToolboxLayout.PILLS)
        repo.setToolboxPillFilled(true)
    }, steps = { panel(PanelMode.TOOLBOX) }),
    KbShot("typing/size-position-halves", mode = "blank", seed = {
        repo.setSplitKeyboard(true)
        repo.setFloatingKeyboard(false, true)
        repo.setSplitFloatApart(true)
    }),
    KbShot("typing/size-position-narrow", mode = "blank", seed = {
        repo.setKeyboardWidthPercent(80)
    }),
    KbShot("typing/television-key-focus", seed = {
        repo.setHwDpadKeyNavigation(true)
    }, steps = {
        hardwareKey(KeyEvent.KEYCODE_DPAD_DOWN)
        // Up to a letter: on Enter the mark has the key's own color.
        repeat(2) { hardwareKey(KeyEvent.KEYCODE_DPAD_UP) }
        settle()
    }),
    KbShot("typing/octopus-placement-strip", seed = {
        repo.setOctopusEnabled(true)
        repo.setOctopusPlacement(OctopusPlacement.STRIP)
    }, steps = {
        type("th")
        pause(1500); settle()
    }),
)

private val PAGE_TYPING_KB_SMART: List<KbShot> = listOf(
    KbShot("smart/undo-correction-chip", seed = {
        repo.setUndoCorrectionChip(true)
        repo.setUndoChipObviousness(1f)
    }, steps = {
        type("teh ")
        // Until the field says where its caret is, the strip rests behind the toolbar.
        typingEcho()
        pause(1500); settle()
        typingState { it.copy(undoChips = it.undoChips.copy(correctionUndo = "teh")) }
    }),
    KbShot("smart/whole-phrase-fix", seed = {
        repo.setAutocorrectWholePhrases(true)
    }, steps = {
        type("see yountomorrow ")
        pause(1500); settle()
    }),
    KbShot("smart/context-revision-chip", seed = {
        repo.setContextRevision(true)
    }, steps = {
        type("i want to by a car")
        typingState { it.copy(revisionSuggestion = "buy") }
    }),
    KbShot("smart/smart-punctuation-key", seed = {
        repo.setSmartPunctuation(true)
    }, steps = {
        type("how are you")
        typingState { it.copy(keyFaces = it.keyFaces.copy(smartPunctuation = "?")) }
    }),
    // Ends on the new dash: letters typed after an Enter land on the line before it here.
    KbShot("smart/continue-lists", kind = "multiline", text = "- milk\n- eggs", seed = {
        repo.setContinueLists(true)
    }, steps = {
        typingCaret(13)
        type("\n")
    }),
    KbShot("smart/auto-close-brackets", seed = {
        repo.setAutoCloseBrackets(true)
    }, steps = {
        type("call me later (")
        typingEcho()
    }),
    KbShot("smart/two-for-sum-chip", seed = {
        repo.setSmartChipTwoForSums(true)
    }, steps = {
        type("2+4")
        typingEcho()
        pause(500)
        settle()
    }),
    KbShot("smart/unit-chip", seed = {
        repo.setSmartUnits(true)
    }, steps = {
        type("10 km")
        typingEcho()
        pause(500)
        settle()
    }),
    KbShot("smart/number-group-chip", seed = {
        repo.setSmartChipNumbers(true)
        repo.setSmartChipNumberGrouping(NumberGrouping.WESTERN)
    }, steps = {
        type("1234567")
        typingEcho()
        pause(500)
        settle()
    }),
    KbShot("smart/colour-chip", seed = {
        repo.setSmartChipColours(true)
    }, steps = {
        type("#3366cc")
        typingEcho()
        pageTypingColour()
    }),
    KbShot("smart/date-words-chip", seed = {
        repo.setSmartChipDates(true)
        repo.setSmartChipDateWords(true)
    }, steps = {
        type("3 weeks ago")
        typingEcho()
        pause(500)
        settle()
    }),
    KbShot("smart/weather-chip", seed = {
        fakeWeb()
        repo.setSmartChipWeather(true)
        repo.setWeatherLocation(51.5f, -0.12f, "London")
    }, steps = {
        type("will it rain")
        typingEcho()
        pause(2500)
        settle()
    }),
    KbShot("smart/contact-chip", seed = {
        typingContacts()
        repo.setSmartChipContacts(true)
    }, steps = {
        type("Nora Fielding")
        typingEcho()
        pause(800)
        settle()
    }),
    KbShot("smart/note-line-chip", seed = {
        typingNotes("Call the plumber about the kitchen tap\nAsk for a visit on Monday morning", "Kitchen shelf measurements: 60 by 24")
        repo.setSmartChipNoteLines(true)
    }, steps = {
        type("Call the ")
        pause(1500)
        type("plumber")
        pause(1500); settle()
    }),
    KbShot("smart/repeat-chip", seed = {
        repo.setSmartChipRepeats(true)
        repo.setSmartChipRepeatAfter(2)
    }, steps = {
        type("ha ha ")
        pause(1500); settle()
    }),
    KbShot("smart/contact-email-suggestion", seed = {
        typingContacts()
        repo.setContactEmailSuggestions(true)
    }, steps = {
        type("nora")
        pause(1500); settle()
    }),
    KbShot("smart/email-domain-suggestion", kind = "email", seed = {
        repo.setEmailDomainSuggestions(true)
    }, steps = {
        type("alex@")
        pause(1500); settle()
    }),
    KbShot("smart/clipboard-word-suggestion", seed = {
        repo.setClipboardWordSuggestions(true)
        // The copy's own chip would take the room of the word it completes.
        repo.setClipboardSuggestRecent(false)
    }, steps = {
        copy("Meet at Quillhaven station, platform nine")
        pause(1500)
        type("quillh")
        pause(1500); settle()
    }),
    KbShot("smart/password-manager-button", kind = "password", seed = {
        repo.setPasswordManagerChip(true)
    }, steps = {
        pause(800)
        settle()
        // The button names the phone's autofill app, and there is none here.
        typingState { it.copy(passwordManager = PasswordManagerUi(app = "Passwords")) }
    }),
    KbShot("smart/grammar-panel-open", text = PAGE_TYPING_BROKEN, steps = {
        pageTypingLints(PAGE_TYPING_BROKEN)
    }),
    KbShot("smart/grammar-fix-chips", text = PAGE_TYPING_STORE, steps = {
        pageTypingLints(PAGE_TYPING_STORE)
    }),
    KbShot("smart/grammar-filter-open", text = PAGE_TYPING_STORE, steps = {
        pageTypingLints(PAGE_TYPING_STORE)
        tap("Filter which issues are shown")
        tap("Show the kinds in this category")
        pageTypingMenuOnScreen()
    }),
    KbShot("smart/deepl-write", text = PAGE_TYPING_DEEPL, steps = {
        pageTypingRephrase()
    }),
    KbShot("smart/otp-notification-chip", seed = {
        repo.setOtpChipEnabled(true)
    }, steps = {
        pageTypingCode()
    }),
    KbShot("smart/word-menu", steps = {
        type("birthda")
        pause(1500); settle()
        hold("birthday")
    }),
    KbShot("smart/word-card", steps = {
        type("hel")
        pause(1500)
        service.onWordMenuAction(WordMenuAction.Open("hello"))
        pause(800)
        settle()
    }),
    KbShot("smart/selection-actions-lines-bar", kind = "multiline", text = "pears\napples\nbread", seed = {
        repo.setSelectionMacrosEnabled(true)
        // First on the bar, or they sit past its edge.
        repo.setSelectionMacroOrder(
            listOf(SelectionMacro.LINES_SORT, SelectionMacro.LINES_DEDUPE, SelectionMacro.LINES_NUMBER, SelectionMacro.LINES_BULLET),
        )
    }, steps = {
        select("pears\napples\nbread")
        settle()
    }),
    KbShot("smart/selection-actions-strip", text = "the quick brown fox", seed = {
        repo.setSelectionMacrosEnabled(true)
        repo.setSelectionMacroPlacement(SelectionMacroPlacement.STRIP)
    }, steps = {
        select("quick")
        settle()
    }),
    KbShot("smart/suggestions-more-grid", seed = {
        repo.setSuggestionsSwipeForMore(true)
    }, steps = {
        type("birthday")
        pause(1500); settle()
        service.onSuggestionPagesToggle(true)
        pause(1500); settle()
    }),
    KbShot("smart/suggestions-more-popup", seed = {
        repo.setSuggestionsSwipeUpForMore(true)
    }, steps = {
        type("hel")
        pause(1500); settle()
        service.onMoreSuggestionsPopup(true)
        settle()
    }),
    KbShot("smart/suggestions-next-words", steps = {
        type("good ")
        // Until the field says where its caret is, the strip rests behind the toolbar.
        typingEcho()
        pause(1500); settle()
    }),
    KbShot("smart/suggestions-rest-words", seed = {
        repo.setRestWords("On my way, Thank you, See you soon")
        // Otherwise the toolbar is what an empty field shows.
        repo.setSuggestionsFirst(true)
    }, steps = {
        pause(1500); settle()
        // Put up by hand: the field opens before the dictionary is loaded, and nothing asks again.
        typingState { it.copy(suggestions = it.settings.suggestionStrip.restWords) }
    }),
    KbShot("smart/suggestions-recent-stacked", seed = {
        repo.setRecentWordBar(true)
        repo.setRecentWordPlacement(RecentWordPlacement.STACKED)
    }, steps = {
        // Few enough words that none slides under the emoji button.
        type("meet at the station tomorr")
        pause(1500); settle()
    }),
    KbShot("smart/suggestions-recent-row", seed = {
        repo.setRecentWordBar(true)
        repo.setRecentWordPlacement(RecentWordPlacement.OWN_ROW)
    }, steps = {
        type("see you at the station tomorr")
        pause(1500); settle()
    }),
)

private val PAGE_TYPING_KB_LANGUAGES: List<KbShot> = listOf(
    KbShot("languages/ambiguous-compact", seed = {
        layout("builtin_compact")
    }, steps = {
        type("hello")
        pause(1500); settle()
    }),
    KbShot("languages/ambiguous-one-row", seed = {
        layout("asset_en_one_row")
    }),
    KbShot("languages/ambiguous-bangla-t9", seed = {
        layout("asset_bn_t9")
    }),
    KbShot("languages/bengali-khipro", seed = {
        layout("builtin_khipro")
    }),
    KbShot("languages/bengali-khipro-dark", seed = {
        layout("builtin_khipro_dark")
    }, steps = {
        type("lagbe")
        pause(1500); settle()
    }),
    KbShot("languages/bengali-key-hints", seed = {
        layout("builtin_avro")
        repo.setTransliterationHints(TransliterationHintMode.ADDED)
    }),
    KbShot("languages/burmese-layout", seed = {
        layout("asset_my_myanmar3")
    }),
    KbShot("languages/burmese-letter-row", seed = {
        layout("asset_my_letter_row")
    }, steps = {
        pause(4000); settle()
    }),
    KbShot("languages/cjk-zhuyin", seed = {
        layout("asset_zh_zhuyin")
    }),
    KbShot("languages/cjk-14-key-pinyin", seed = {
        layout("asset_zh_pinyin_14key")
    }),
    KbShot("languages/cjk-jyutping", seed = {
        layout("asset_yue_jyutping")
    }),
    KbShot("languages/honeycomb-layout", seed = {
        layout("asset_en_hex_abc")
    }),
    KbShot("languages/hindi-phonetic-typing", seed = {
        layout("builtin_hindi_phonetic")
    }, steps = {
        type("namaste")
        pause(1500); settle()
    }),
    KbShot("languages/hindi-varnamala", seed = {
        layout("asset_hi_devanagari")
    }),
    KbShot("languages/urdu-phonetic-typing", seed = {
        layout("builtin_urdu_phonetic")
    }, steps = {
        type("shukriya")
        pause(1500); settle()
    }),
    KbShot("languages/vietnamese-telex", seed = {
        layout("asset_vi_telex")
    }, steps = {
        type("tieengs vieetj")
        settle()
    }),
    KbShot("languages/vietnamese-vni", seed = {
        layout("asset_vi_vni")
    }, steps = {
        type("tie61ng vie65t")
        settle()
    }),
    KbShot("languages/phonetic-tamil", seed = {
        layout("builtin_tamil_phonetic")
    }, steps = {
        type("vanakkam")
        pause(1500); settle()
    }),
    KbShot("languages/phonetic-arabic", seed = {
        layout("builtin_arabic_phonetic")
    }, steps = {
        type("marhaba")
        pause(1500); settle()
    }),
    KbShot("languages/phonetic-greek", seed = {
        layout("builtin_greek_phonetic")
    }, steps = {
        type("kalimera")
        pause(1500); settle()
    }),
    KbShot("languages/phonetic-amharic", seed = {
        layout("asset_am_sera")
    }, steps = {
        // The keys themselves: what they type is Ethiopic, not the letter on them.
        for (letter in "selam") {
            keysNode(letter.toString()).performClick()
            settle()
        }
        pause(1500); settle()
    }),
    KbShot("languages/notation-ipa", seed = {
        layout("asset_ipa_qwerty")
    }, steps = {
        type("fəˈnɛtɪk")
    }),
    KbShot("languages/keyman-khmer-angkor", seed = {
        layout("asset_kmn_khmer_angkor")
    }),
    KbShot("languages/klingon-layout", seed = {
        layout("asset_tlh_qwerty")
    }),
    KbShot("languages/switching-carousel", seed = {
        // The picker needs five layouts, and a hold that is not the cursor's.
        repo.setEnabledLayoutIds(listOf("builtin_qwerty", "builtin_avro", "builtin_french", "builtin_hindi", "builtin_spanish"))
        repo.setSpaceLongSwipe(SpaceSwipeAction.LANGUAGE)
        repo.setLanguagePickerStyle(LanguagePickerStyle.CAROUSEL)
    }, steps = {
        hold("Space")
    }),
    KbShot("languages/switching-live-wpm-spacebar", seed = {
        repo.setSpacebarLiveWpm(true)
    }, steps = {
        type("hello there how are you doing ")
    }),
)

/**
 * The emoji panel on a history of [used], the [starred] ones pinned first, with
 * [held] pressed long enough for its popup and let go of again.
 */
private fun KbSteps.pageTypingHeldEmoji(held: String, used: List<String>, starred: List<String> = emptyList()) {
    used.forEach { service.onEmojiTapped(it) }
    starred.forEach { service.onEmojiFavouriteToggled(it) }
    settle()
    panel(PanelMode.EMOJI)
    // The field and the emoji row can show the same emoji: the panel's own cell comes last.
    val cells = rule.onAllNodesWithText(held)
    val cell = cells[cells.fetchSemanticsNodes().size - 1]
    cell.performTouchInput { down(center) }
    hold(700L)
    cell.performTouchInput { up() }
    hold(600L)
}

/** The two-person picker's swatches: twelve plain 26 dp circles, a row for each person. */
private fun KbSteps.pageTypingTone(person: Int, tone: Int) {
    val swatch = SemanticsMatcher("a tone swatch") { node ->
        val side = 26 * node.layoutInfo.density.density
        SemanticsActions.OnClick in node.config && SemanticsProperties.Text !in node.config &&
            SemanticsProperties.ContentDescription !in node.config &&
            abs(node.size.width - side) < 2 && abs(node.size.height - side) < 2
    }
    rule.onAllNodes(swatch)[person * 6 + tone].performClick()
    hold(300L)
}

private val PAGE_TYPING_USED = listOf("🎉", "😂", "☕", "🌻", "🚲", "🤝", "👍", "🙏", "❤️")

private val PAGE_TYPING_KB_EMOJI: List<KbShot> = listOf(
    KbShot("emoji/variant-popup", steps = { pageTypingHeldEmoji("👍", PAGE_TYPING_USED) }),
    KbShot("emoji/dual-tone-picker", steps = {
        // Not the handshake: this machine's emoji font has no glyph for a pair of hands in two tones.
        pageTypingHeldEmoji("👫", PAGE_TYPING_USED.map { if (it == "🤝") "👫" else it })
        pageTypingTone(person = 0, tone = 2)
        pageTypingTone(person = 1, tone = 5)
    }),
    KbShot("emoji/history-tab", steps = {
        pageTypingHeldEmoji("🌻", PAGE_TYPING_USED, starred = listOf("❤️", "🌻", "☕"))
    }),
    KbShot("emoji/favourites-reorder", steps = {
        pageTypingHeldEmoji("🌻", PAGE_TYPING_USED, starred = listOf("❤️", "🌻", "☕", "🎉"))
        tap("Reorder favourites")
        // A row and a bit down once the slop is spent, and still held.
        val handle = rule.onAllNodesWithContentDescription("Move 🌻", substring = true).onFirst()
        handle.performTouchInput { down(center) }
        repeat(8) { handle.performTouchInput { moveBy(Offset(0f, 10.dp.toPx())) }; hold(40L) }
        hold(200L)
    }),
    KbShot("emoji/kaomoji-mood-groups", seed = {
        repo.setEmojiKaomojiTabs(true)
        repo.setToolEnabled(ToolbarTool.KAOMOJI, true)
        repo.setKaomojiTagTabs(false)
    }, steps = {
        tool(ToolbarTool.KAOMOJI)
        pause(1500)
        // Several lists can go to a key; only the faces' own has this one.
        val lists = rule.onAllNodes(hasScrollToKeyAction())
        for (i in lists.fetchSemanticsNodes().indices) runCatching { lists[i].performScrollToKey("§Table flip") }
        settle()
    }),
    KbShot("emoji/recents-tab", seed = {
        repo.setEmojiTabMode(EmojiTabMode.BOTH)
    }, steps = {
        listOf("🎉", "❤️", "😂", "👍", "🙏", "☕", "🌻", "🚲").forEach { service.onEmojiTapped(it) }
        settle()
        panel(PanelMode.EMOJI)
    }),
    KbShot("emoji/picker-switcher-on-panel", mode = "chat", seed = {
        repo.setEmojiMediaSwitcher(MediaSwitcher.TOP)
    }, steps = {
        panel(PanelMode.EMOJI)
    }),
    KbShot("emoji/sticker-panel-search", mode = "chat", seed = {
        fakeWeb()
        repo.setKlipyApiKey("docs")
        repo.setGiphyApiKey("docs")
    }, steps = {
        panel(PanelMode.STICKER)
        pause(2000)
        service.onMediaQueryTap()
        settle()
        type("cat")
        pageTypingSearch()
    }),
    KbShot("emoji/gif-search-results", mode = "chat", seed = {
        fakeWeb()
        repo.setKlipyApiKey("docs")
        repo.setGiphyApiKey("docs")
    }, steps = {
        panel(PanelMode.GIF)
        pause(2000)
        service.onMediaQueryTap()
        settle()
        type("thank you")
        pageTypingSearch()
    }),
    KbShot("emoji/kaomoji-suggestion", seed = {
        repo.setKaomojiSuggest(true)
    }, steps = {
        // "happy" is one of the tags the faces come with.
        type("happy")
        pause(1500); settle()
    }),
    KbShot("emoji/sticker-suggestions", mode = "chat", seed = {
        pageTypingStickers()
        repo.setStickerSuggest(true)
    }, steps = {
        type("hello")
        pause(2000)
        pageTypingChatUp()
    }),
    KbShot("emoji/dynamic-while-typing-row", mode = "chat", seed = {
        repo.setDynStickersEnabled(true)
        repo.setDynStickersInTray(true)
        repo.setStickerSuggest(true)
    }, steps = {
        type("happy birthday")
        pause(2500)
        pageTypingChatUp()
    }),
)

/** Docs screenshots for the typing, smart and language pages: on the keyboard. */
internal val KB_PAGE_TYPING: List<KbShot> =
    PAGE_TYPING_KB_TYPING + PAGE_TYPING_KB_SMART + PAGE_TYPING_KB_LANGUAGES + PAGE_TYPING_KB_EMOJI

// ---------------------------------------------------------------- in the settings app

/**
 * Brings the ringed row up from the bottom edge, clear of the keyboard button:
 * the page holds a linked row where it first landed for three seconds.
 */
private fun Steps.pageTypingRing() {
    ringHigh()
}

/** Gives pictures drawn in the background [millis] of real time to arrive. */
private fun Steps.pageTypingWait(millis: Long) {
    val until = System.currentTimeMillis() + millis
    while (System.currentTimeMillis() < until) settle()
}

private val PAGE_TYPING_APP_TYPING_1: List<Shot> = listOf(
    Shot("typing/autopilot-settings", "typing/autopilot", setting = "typing_smart_hit_detection_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setSmartHitDetection(true)
    }),
    Shot("typing/alternates-settings", "keypress/shortcuts", setting = "keypress_hold_actions_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }),
    Shot("typing/enter-newline-settings", "typing", setting = "typing_shift_enter_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }),
    Shot("typing/haptics-per-event", "keypress/haptics", setting = "keypress_cursor_haptics_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setHapticFeedback(true)
    }),
    Shot("typing/spacebar-gestures-screen", "typing/gestures/spacebar", setting = "typing_space_long_swipe_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }),
    Shot("typing/flicks-screen", "typing/gestures/flicks", setting = "typing_hint_flick_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }),
    Shot("typing/multi-finger-actions", "typing/gestures/flicks", setting = "typing_finger_swipes_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setMultiFingerSwipes(true)
    }),
    Shot("typing/pinch-stretch-actions", "typing/gestures/flicks", setting = "typing_pinch_gestures_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setPinchGestures(true)
    }),
    Shot("typing/one-finger-swipe-actions", "typing/gestures/flicks", setting = "typing_one_finger_swipes_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setOneFingerSwipes(true)
    }),
    Shot("typing/symbol-chords-list", "typing/gestures/flicks", setting = "typing_symbol_chords_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setSymbolChords(true)
    }),
    Shot("typing/key-swipes-list", "typing/gestures/flicks", setting = "typing_key_swipes_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setKeySwipesOn(true)
        repo.setKeySwipe("e", FlickDirection.UP_RIGHT, KeyAlternate(KeyAction.Text, label = "\u20ac"))
    }),
    Shot("typing/possessive-swipe-setting", "typing/gestures/flicks", setting = "typing_possessive_swipe_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }),
    Shot("typing/hold-actions-settings", "layout/bottomrow", setting = "layout_hold_actions_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setHoldActionsKey(HoldActionsKey.COMMA)
        repo.setHoldActions(
            listOf(
                KeyAlternate(KeyAction.Edit(com.wasimaster.wmkeyboard.core.settings.TextEditAction.SELECT_ALL), label = "All"),
                KeyAlternate(KeyAction.Edit(com.wasimaster.wmkeyboard.core.settings.TextEditAction.PASTE), label = "Paste"),
            ),
        )
    }),
    Shot("typing/spacebar-hold-keys-setting", "typing/gestures/spacebar", setting = "typing_space_hold_keys_label", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setSpaceHoldKeys(listOf("@", "#", "&", "%"))
    }),
    Shot("typing/backspace-swipe-settings", "keypress/delete", setting = "typing_backspace_swipe_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }),
    Shot("typing/glide-picker-settings", "typing/gestures/glide", setting = "typing_glide_picker_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setGestureTyping(true)
    }, steps = { ringHigh() }),
    Shot("typing/glide-pause-letters-setting", "typing/gestures/glide", setting = "typing_glide_pause_letters_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setGestureTyping(true)
    }, steps = { ringHigh() }),
    Shot("typing/two-thumb-settings", "typing/gestures/glide", setting = "typing_two_thumb_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setGestureTyping(true)
        repo.setGestureTwoThumb(true)
        // The pause has a row only when lifting both thumbs ends the word.
        repo.setGestureTwoThumbWordEnd(com.wasimaster.wmkeyboard.core.settings.TwoThumbWordEnd.ALL_UP)
    }, steps = { ringHigh() }),
    Shot("typing/glide-checkup-screen", "typing/gestures/glide/checkup", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setGestureTyping(true)
    }),
    Shot("typing/glide-advanced-radii", "typing/gestures/glide", setting = "typing_glide_start_radius_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setGestureTyping(true)
    }, steps = { ringHigh() }),
    Shot("typing/glide-trail-settings", "typing/gestures/glide", setting = "typing_trail_style_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setGestureTyping(true)
    }, steps = { ringHigh() }),
    Shot("typing/hardware-screen", "typing/hardware", setting = "typing_hardware_input_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }),
    Shot("typing/hardware-physical-layout", "typing/hardware", setting = "typing_hw_physical_layout_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setHwPhysicalLayout("pt_pt")
    }),
    Shot("typing/hardware-digit-chord", "typing/hardware", setting = "typing_hw_digit_chord_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setHwToolbarDigitChord(true)
    }),
    Shot("typing/hardware-pick-mode-key", "typing/hardware", setting = "typing_hw_pick_mode_key_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }),
    Shot("typing/hardware-suggestion-numbers", "typing/hardware", setting = "typing_hw_suggestion_hotkeys_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setHwSuggestionHotkeys(SuggestionHotkeyMode.LEADER_DIGIT)
    }),
    Shot("typing/hardware-mac-shortcuts", "typing/hardware", setting = "typing_hw_mac_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setHwMacShortcuts(true)
    }),
    Shot("typing/hardware-auto-show", "typing/hardware", setting = "typing_hw_auto_show_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }),
    Shot("typing/modes-list-screen", "modes", seed = {
        repo.setModesEnabled(true); repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }),
    Shot("typing/modes-manual-duration", "modes", setting = "modes_manual_duration_title", seed = {
        repo.setModesEnabled(true); repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }),
    Shot("typing/modes-chat-editor", "mode_edit/mode_chat", setting = "modes_changes_group_title", seed = {
        repo.setModesEnabled(true); repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }),
    Shot("typing/modes-conditions", "mode_edit/mode_chat", setting = "modes_auto_group_title", seed = {
        repo.setModesEnabled(true); repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }),
    Shot("typing/row-order-screen", "rows", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }),
    Shot("typing/power-saving-busy", "tool/POWER_SAVING", setting = "tooldetail_power_load_group", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }),
    Shot("typing/power-saving-low-memory", "tool/POWER_SAVING", setting = "tooldetail_power_low_memory_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }),
)

private val PAGE_TYPING_APP_TYPING_2: List<Shot> = listOf(
    Shot("typing/size-spacing-settings", "layout/size", setting = "layout_key_height_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }),
    Shot("typing/size-width-settings", "layout/size", setting = "layout_keyboard_width_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setKeyboardWidthPercent(80)
    }, steps = { ringHigh() }),
    Shot("typing/floating-settings", "layout/onehanded", setting = "layout_floating_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setFloatingKeyboard(false, true)
    }, steps = { ringHigh() }),
    Shot("typing/persistent-setting", "layout/onehanded", setting = "layout_persistent_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }, steps = { ringHigh() }),
    Shot("typing/tv-arrow-keys-setting", "typing/hardware", setting = "typing_hw_dpad_keys_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setHwDpadKeyNavigation(true)
    }),
    Shot("typing/octopus-settings", "typing/octopus", setting = "typing_octopus_enabled_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setOctopusEnabled(true)
    }),
    Shot("typing/octopus-density", "typing/octopus", setting = "typing_octopus_stack_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setOctopusEnabled(true)
    }),
)

private val PAGE_TYPING_APP_SMART: List<Shot> = listOf(
    Shot("smart/autocorrect-undo-chip-setting", "typing/corrections", setting = "typing_undo_chip_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setUndoCorrectionChip(true)
    }, steps = { ringHigh() }),
    Shot("smart/autocorrect-near-miss-setting", "typing/suggestions", setting = "typing_offer_near_miss_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }),
    Shot("smart/learned-corrections-screen", "learnedcorrections", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        pageTypingLearnedFixes()
    }),
    Shot("smart/auto-close-settings", "typing/writing", setting = "typing_auto_close_brackets_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setAutoCloseBrackets(true)
    }),
    Shot("smart/smart-punctuation-setting", "typing/writing", setting = "typing_smart_punctuation_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setSmartPunctuation(true)
    }, steps = { ringHigh() }),
    Shot("smart/continue-lists-setting", "typing/writing", setting = "typing_continue_lists_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setContinueLists(true)
    }),
    Shot("smart/whole-phrases-setting", "typing/corrections", setting = "typing_whole_phrases_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }, steps = { ringHigh() }),
    Shot("smart/blacklist-scope", "blacklist", setting = "backup_blacklist_scope_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.addSuggestionBlacklistWord("hella")
        repo.addSuggestionBlacklistWord("irregardless", "en")
    }),
    Shot("smart/blacklist-pattern-dialog", "blacklist", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }, steps = { tapIcon("Add word"); type("/ha{3,}/") }),
    Shot("smart/blacklist-one-language", "blacklist", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setEnabledLayoutIds(listOf("builtin_qwerty", "builtin_french"))
        repo.addSuggestionBlacklistWord("hella")
        repo.addSuggestionBlacklistWord("chat", "en")
    }),
    Shot("smart/search-shortcuts-list", "typing/chips", setting = "search_shortcuts_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setSearchTriggers(true)
    }, steps = { ringHigh() }),
    Shot("smart/number-grouping-setting", "typing/chips", setting = "typing_smart_numbers_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setSmartChipNumbers(true)
    }, steps = { ringHigh() }),
    Shot("smart/note-lines-options", "typing/chips", setting = "typing_smart_note_line_extras_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setSmartChipNoteLines(true)
    }),
    Shot("smart/contacts-settings", "typing/suggestions", setting = "typing_contact_names_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }, steps = { ringHigh() }),
    Shot("smart/grammar-providers", "tool/GRAMMAR", setting = "tooldetail_grammar_providers_group", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }),
    Shot("smart/grammar-giella", "tool/GRAMMAR", setting = "tooldetail_grammar_giella_group", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }),
    Shot("smart/detection-strength", "typing/corrections", setting = "typing_language_detection_strength_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setLanguageDetection(true)
        repo.setEnabledLayoutIds(listOf("builtin_qwerty", "builtin_french"))
    }, steps = { ringHigh(); tap("Balanced") }),
    Shot("smart/phonetic-english-setting", "language/bn", setting = "languages_phonetic_english_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setEnabledLayoutIds(listOf("builtin_qwerty", "builtin_avro"))
        repo.setSecondaryLanguages(mapOf("bn" to listOf("en")))
    }),
    Shot("smart/other-letters-setting", "keypress/shortcuts", setting = "keypress_other_languages_letters_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setEnabledLayoutIds(listOf("builtin_qwerty", "builtin_french"))
    }),
    Shot("smart/otp-settings", "typing/codes", setting = "typing_otp_chip_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setOtpChipEnabled(true)
    }),
    Shot("smart/ask-before-learning-setting", "typing/suggestions", setting = "typing_ask_before_learning_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }),
    Shot("smart/synonym-sources-setting", "typing/suggestions", setting = "typing_synonym_sources_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }),
    Shot("smart/android-dictionary-settings", "typing/suggestions", setting = "privacy_use_system_dictionary_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }),
    Shot("smart/search-by-meaning-setting", "ai", setting = "semantic_mode_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }),
    Shot("smart/selection-actions-screen", "selection_macros", setting = "selection_macros_placement_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setSelectionMacrosEnabled(true)
    }),
    Shot("smart/selection-actions-list", "selection_macros/actions", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setSelectionMacrosEnabled(true)
    }),
    Shot("smart/selection-actions-lines", "selection_macros/actions", setting = "selection_macros_group_lines_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setSelectionMacrosEnabled(true)
    }),
    Shot("smart/selection-actions-icons", "selection_macros/icons", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setSelectionMacrosEnabled(true)
    }),
    Shot("smart/next-words-setting", "typing/suggestions", setting = "typing_next_word_amount_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }),
    Shot("smart/large-next-words-setting", "typing/corrections", setting = "typing_large_next_words_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }, steps = { ringHigh() }),
    Shot("smart/rest-words-setting", "typing/suggestions", setting = "typing_rest_words_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }, steps = { ringHigh() }),
    Shot("smart/recent-words-setting", "typing/suggestions", setting = "typing_recent_word_bar_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setRecentWordBar(true)
    }, steps = { ringHigh() }),
    Shot("smart/suggestion-strip-settings", "typing/suggestions", setting = "typing_suggestion_slots_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }, steps = { ringHigh() }),
)

private val PAGE_TYPING_APP_LANGUAGES_1: List<Shot> = listOf(
    Shot("languages/bengali-key-map", "language/bn", setting = "languages_keymap_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        pageTypingLayouts("builtin_avro")
    }),
    Shot("languages/bengali-layouts", "language/bn", setting = "languages_layouts_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        pageTypingLayouts("builtin_avro", "builtin_probhat", "builtin_khipro")
    }),
    Shot("languages/bengali-khipro-settings", "language/bn", setting = "languages_khipro_specs_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        pageTypingLayouts("builtin_khipro")
    }),
    Shot("languages/bengali-ansi-settings", "language/bn", setting = "languages_ansi_allowed_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        pageTypingLayouts("builtin_avro")
        repo.setBengaliAnsiAllowed(true)
    }),
    Shot("languages/bengali-key-hints-setting", "language/bn", setting = "languages_translit_hints_row_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        pageTypingLayouts("builtin_avro")
    }),
    Shot("languages/burmese-screen", "language/my", setting = "languages_layouts_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        pageTypingLayouts("asset_my_myanmar3")
    }),
    Shot("languages/burmese-zawgyi-settings", "language/my", setting = "languages_zawgyi_allowed_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        pageTypingLayouts("asset_my_myanmar3")
        repo.setBurmeseZawgyiAllowed(true)
    }),
    Shot("languages/hindi-screen", "language/hi", setting = "languages_layouts_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        pageTypingLayouts("builtin_hindi_phonetic")
    }),
    Shot("languages/hindi-key-map", "language/hi", setting = "languages_keymap_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        pageTypingLayouts("builtin_hindi_phonetic")
    }),
    Shot("languages/hindi-strip-options", "language/hi", setting = "languages_translit_hints_row_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        pageTypingLayouts("builtin_hindi_phonetic")
    }),
    Shot("languages/hindi-legacy-font", "language/hi", setting = "languages_legacy_font_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        pageTypingLayouts("builtin_hindi_phonetic")
        repo.setLegacyFont("hi", "krutidev")
    }),
    Shot("languages/urdu-screen", "language/ur", setting = "languages_layouts_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        pageTypingLayouts("builtin_urdu_phonetic")
    }),
    Shot("languages/urdu-options", "language/ur", setting = "languages_translit_hints_row_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        pageTypingLayouts("builtin_urdu_phonetic")
        // Off, the model's two rows are greyed out and drawn on top of each other.
        repo.setNeuralPhonetic("ur", true)
    }),
    Shot("languages/vietnamese-screen", "language/vi", setting = "languages_layouts_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        pageTypingLayouts("asset_vi_telex", "asset_vi_vni")
    }),
    Shot("languages/vietnamese-tones-settings", "language/vi", setting = "languages_vietnamese_tones_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        pageTypingLayouts("asset_vi_telex")
    }),
    Shot("languages/phonetic-layouts", "language/ta", setting = "languages_layouts_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        pageTypingLayouts("builtin_tamil_phonetic")
    }),
    Shot("languages/cjk-chinese-screen", "language/zh", setting = "languages_layouts_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        pageTypingLayouts("asset_zh_pinyin", "asset_zh_zhuyin")
    }),
    Shot("languages/typing-rules-editor", "keymap_rules/builtin_qwerty", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }),
    Shot("languages/secondary-layouts-list", "keymaps", setting = "layout_editor_secondary_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        pageTypingSecondary()
    }),
    Shot("languages/panel-layouts-list", "layout/panels", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }),
    Shot("languages/panel-layout-editor", "panel_edit/CLIPBOARD", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }),
    Shot("languages/dictionary-custom-screen", "customdictionaries", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        pageTypingCustomDictionary()
    }),
    Shot("languages/dictionary-size-dialog", "language/fr", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        pageTypingLayouts("builtin_french")
    }, steps = { scrollTo("Word list"); tap("Download") }),
    Shot("languages/fancy-zalgo", "language/fancy", setting = "languages_fancy_zalgo_group", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        pageTypingLayouts("asset_fancy")
    }),
    Shot("languages/fancy-own-fonts", "language/fancy", setting = "languages_fancy_fonts_group", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        pageTypingLayouts("asset_fancy")
    }),
    Shot("languages/fancy-strip-order", "language/fancy", setting = "languages_fancy_arrange_group", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        pageTypingLayouts("asset_fancy")
    }),
    Shot("languages/keyman-more-layouts", "language/km/more", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        pageTypingLayouts("asset_km_nida")
    }, steps = { pageTypingWait(12_000) }),
    Shot("languages/suggested-languages", "add_language", setting = "languages_suggested_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }),
    Shot("languages/legacy-font-setting", "language/ta", setting = "languages_legacy_font_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        pageTypingLayouts("builtin_tamil_phonetic")
    }),
    Shot("languages/switching-steps-languages", "languages", setting = "langemoji_lang_steps_languages_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        pageTypingLayouts("builtin_avro", "builtin_probhat")
    }),
    Shot("languages/switching-extra-stop", "languages", setting = "langemoji_lang_switcher_extra_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        pageTypingLayouts("builtin_french")
    }),
    Shot("languages/switching-globe-drag", "keypress/shortcuts", setting = "keypress_globe_drag_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        pageTypingLayouts("builtin_french")
    }),
    Shot("languages/switching-carousel-setting", "typing/gestures/spacebar", setting = "typing_language_picker_style_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        pageTypingLayouts("builtin_french")
    }, steps = { pageTypingRing() }),
)

private val PAGE_TYPING_APP_LANGUAGES_2: List<Shot> = listOf(
    Shot("languages/switching-live-wpm", "typing/gestures/spacebar", setting = "typing_spacebar_live_wpm_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }, steps = { pageTypingRing() }),
    Shot("languages/switching-off-switcher", "language/fr", setting = "languages_picker_hidden_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        pageTypingLayouts("builtin_french", "builtin_qwertz")
    }),
)

private val PAGE_TYPING_APP_EMOJI: List<Shot> = listOf(
    Shot("emoji/emoji-added-screen", "emojiadded", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }),
    Shot("emoji/emoji-categories-screen", "emojicategories", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }),
    Shot("emoji/emoji-row-settings", "emoji", setting = "langemoji_emoji_row_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setEmojiBarMode(EmojiBarMode.ALWAYS)
    }),
    Shot("emoji/dynamic-while-typing", "dynamic_stickers", setting = "dynsticker_in_tray_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setDynStickersEnabled(true)
    }),
    Shot("emoji/dynamic-fonts", "dynamic_stickers", setting = "dynsticker_fonts_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setDynStickersEnabled(true)
    }),
    Shot("emoji/dynamic-packs", "dynamic_stickers", setting = "dynsticker_packs_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setDynStickersEnabled(true)
    }),
    Shot("emoji/dynamic-feeds", "dynamic_stickers", setting = "dynsticker_feeds_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setDynStickersEnabled(true)
    }),
    Shot("emoji/dynamic-builder", "dynamic_stickers", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setDynStickersEnabled(true)
    }, steps = { tap("Make a template") }),
    Shot("emoji/dynamic-settings", "dynamic_stickers", setting = "dynsticker_enabled_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setDynStickersEnabled(true)
    }),
    Shot("emoji/mixes-sources", "emoji/mixes", setting = "emojimix_sources_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        pageTypingMixes()
    }),
    Shot("emoji/mixes-where", "emoji/mixes", setting = "emojimix_where_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        pageTypingMixes()
    }),
    Shot("emoji/mixes-behaviour", "emoji/mixes", setting = "emojimix_behaviour_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        pageTypingMixes()
    }),
    Shot("emoji/gif-providers", "tool/GIF", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }, steps = { scrollTo("Providers") }),
    Shot("emoji/kaomoji-settings", "emoji/panel", setting = "langemoji_emoji_kaomoji_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setEmojiKaomojiTabs(true)
    }, steps = { pageTypingRing() }),
    Shot("emoji/kaomoji-tag-tabs", "kaomoji", setting = "langemoji_kaomoji_tag_tabs_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setEmojiKaomojiTabs(true)
        repo.setKaomojiTagTabs(true)
    }),
    Shot("emoji/kaomoji-edit-buttons", "kaomoji", setting = "langemoji_kaomoji_rail_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setEmojiKaomojiTabs(true)
    }),
    Shot("emoji/kaomoji-faces-screen", "kaomoji/faces", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setEmojiKaomojiTabs(true)
    }),
    Shot("emoji/kaomoji-tags-screen", "kaomoji/tags", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setEmojiKaomojiTabs(true)
    }),
    Shot("emoji/kaomoji-suggest-setting", "kaomoji", setting = "langemoji_kaomoji_suggest_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setEmojiKaomojiTabs(true)
        repo.setKaomojiSuggest(true)
    }),
    Shot("emoji/kaomoji-import-setting", "kaomoji", setting = "langemoji_kaomoji_import_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        repo.setEmojiKaomojiTabs(true)
    }),
    Shot("emoji/picker-continuous-setting", "emoji/panel", setting = "langemoji_emoji_continuous_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }, steps = { pageTypingRing() }),
    Shot("emoji/picker-media-switcher", "emoji/panel", setting = "langemoji_media_switcher_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }, steps = { pageTypingRing() }),
    Shot("emoji/picker-suggested-tab-setting", "emoji/panel", setting = "langemoji_emoji_suggested_tab_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }, steps = { pageTypingRing() }),
    Shot("emoji/picker-send-as-image", "emoji/panel", setting = "langemoji_emoji_sticker_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }, steps = { pageTypingRing() }),
    Shot("emoji/picker-grid-size", "emoji/panel", setting = "langemoji_emoji_grid_size_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }),
    Shot("emoji/sticker-generator-screen", "sticker_generator", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }),
    // The Engine group at the top offers a choice only once a second service is set up; the list is at the foot.
    Shot("emoji/sticker-generator-engine", "sticker_generator", setting = "stickergen_engines_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }, steps = { pageTypingRing() }),
    Shot("emoji/sticker-generator-advanced", "sticker_generator", setting = "stickergen_advanced_title", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }),
    Shot("emoji/sticker-pack-manage", "sticker_packs", seed = {
        pageTypingStickers()
    }, steps = { tap("My stickers"); pageTypingWait(2_000) }),
    Shot("emoji/signal-packs-screen", "signal_stickers", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }),
    Shot("emoji/telegram-sets-screen", "telegram_stickers", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }),
    Shot("emoji/sticker-options", "tool/STICKER", seed = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    }),
)

/** Docs screenshots for the typing, smart and language pages: in the settings app. */
internal val PAGE_TYPING: List<Shot> =
    PAGE_TYPING_APP_TYPING_1 + PAGE_TYPING_APP_TYPING_2 + PAGE_TYPING_APP_SMART + PAGE_TYPING_APP_LANGUAGES_1 + PAGE_TYPING_APP_LANGUAGES_2 + PAGE_TYPING_APP_EMOJI
