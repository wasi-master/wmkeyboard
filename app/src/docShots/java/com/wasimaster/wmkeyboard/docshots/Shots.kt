package com.wasimaster.wmkeyboard.docshots

import android.content.res.Configuration
import android.os.Looper
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithText
import com.wasimaster.wmkeyboard.app.SettingsHighlight
import com.wasimaster.wmkeyboard.core.providers.ProviderChain
import com.wasimaster.wmkeyboard.core.providers.ProviderCredential
import com.wasimaster.wmkeyboard.core.providers.ProviderEntry
import com.wasimaster.wmkeyboard.core.providers.ProviderTool
import com.wasimaster.wmkeyboard.core.providers.ProviderTypes
import com.wasimaster.wmkeyboard.core.settings.AiProvider
import com.wasimaster.wmkeyboard.core.settings.AutoThemeTrigger
import com.wasimaster.wmkeyboard.core.settings.ColorVisionFilter
import com.wasimaster.wmkeyboard.core.settings.EmojiBarMode
import com.wasimaster.wmkeyboard.core.settings.HapticStyle
import com.wasimaster.wmkeyboard.core.settings.KeyboardMode
import com.wasimaster.wmkeyboard.core.settings.ModeField
import com.wasimaster.wmkeyboard.core.settings.OneHandedMode
import com.wasimaster.wmkeyboard.core.settings.PowerSavingTrigger
import com.wasimaster.wmkeyboard.core.settings.ProviderEdits
import com.wasimaster.wmkeyboard.core.settings.ScreenReaderMode
import com.wasimaster.wmkeyboard.core.settings.SettingsDepth
import com.wasimaster.wmkeyboard.core.theme.GradientSpec
import com.wasimaster.wmkeyboard.core.theme.SeedSwatches
import com.wasimaster.wmkeyboard.core.theme.ThemeSpec
import com.wasimaster.wmkeyboard.core.theme.themeFromSeed
import org.robolectric.Shadows.shadowOf
import java.time.Duration

/*
 * Every settings-app shot the docs carry, by manifest id. `setting` names the
 * row or group a shot is about by its title's resource name; it is scrolled
 * into view and ringed. Shots that show one screen for two pages are written
 * once and reused under the second id with [same].
 */

private fun same(id: String, of: Shot) = of.copy(id = id)

/**
 * Runs [step] on a page whose Compose root says it still has layout to do and
 * never gets round to it, which makes every look at the page wait for idle and
 * fail. The root is freed by hand first ([freeStuckRoots]), and again if the
 * step's own scrolling brought it back. For a shot with `freezeClock` on.
 */
private fun Steps.onStuckPage(step: Steps.() -> Unit) {
    var last: Throwable? = null
    repeat(4) {
        // The page's entrance, which the waits before this may have cut short.
        repeat(10) {
            rule.mainClock.advanceTimeBy(100)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
        }
        freeStuckRoots()
        val tried = runCatching { step() }
        if (tried.isSuccess) return
        last = tried.exceptionOrNull()
    }
    throw requireNotNull(last)
}

/**
 * Puts the ringed row in the upper third again, once the page has stopped
 * holding it where the link first left it: for three seconds the page scrolls
 * a linked row straight back, and a row near the end stays at the bottom edge.
 */
private fun Steps.ringAgain() {
    rule.mainClock.advanceTimeBy(3_200)
    settle()
    (this as SettingsSteps).ringHighlight()
}

/**
 * Walks a long page until the row titled [title], or the linked row when there
 * is none, has its top at [at]. One scroll of several screens stops short on
 * the heaviest pages, so it goes in steps, each with the time it takes.
 */
internal fun Steps.placeHigh(title: String? = null, at: Float = 655f) {
    // See [ringAgain]: a linked row is held where the link left it.
    rule.mainClock.advanceTimeBy(3_200)
    settle()
    var before = Float.NaN
    var stuck = 0
    repeat(60) {
        val found = if (title == null) {
            rule.onAllNodes(hasTestTag(SettingsHighlight.HIGHLIGHT_TAG)).fetchSemanticsNodes()
        } else {
            rule.onAllNodesWithText(title).fetchSemanticsNodes()
        }
        val row = found.firstOrNull() ?: error("${title ?: "The linked row"} is not on the page")
        val list = generateSequence(row.parent) { it.parent }.firstOrNull { SemanticsActions.ScrollBy in it.config } ?: return
        val top = row.positionInRoot.y
        val by = (top - at).coerceIn(-700f, 700f)
        if (kotlin.math.abs(by) < 4f) return
        // At an end of the page the row stays where it is.
        stuck = if (top == before) stuck + 1 else 0
        if (stuck == 3) return
        before = top
        rule.runOnUiThread { list.config[SemanticsActions.ScrollBy].action?.invoke(0f, by) }
        repeat(8) {
            rule.mainClock.advanceTimeBy(100)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
        }
    }
}

/** [placeHigh] for the linked row, and the ring where it ended up. */
internal fun Steps.ringHigh() {
    placeHigh()
    settle()
    (this as SettingsSteps).ringPlaced()
}

/** Waits until [text] is on screen: a page or a dialog that comes over the network. */
private fun Steps.waitFor(text: String) {
    val deadline = System.currentTimeMillis() + 40_000
    while (rule.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty()) {
        check(System.currentTimeMillis() < deadline) { "$text never appeared" }
        settle()
    }
}

private val TalkBackGestures: suspend Seed.() -> Unit = { repo.setScreenReaderMode(ScreenReaderMode.PASSTHROUGH) }

private val dictionaryWords: suspend Seed.() -> Unit = {
    lexicon("Wasi" to 200, "Dhaka" to 200, "tomorrow" to 41, "keyboard" to 27, "biryani" to 12, "lol" to 6)
}

// ---------------------------------------------------------------- accessibility
private val visionGroup = Shot("accessibility/vision-group", "accessibility", setting = "accessibility_vision_title")
private val touchGroup = Shot("accessibility/touch-group", "accessibility", setting = "accessibility_touch_title")
private val screenReaderGroup = Shot(
    "accessibility/gestures-service-required", "accessibility",
    setting = "accessibility_passthrough_service_title_required", seed = TalkBackGestures,
)

// ---------------------------------------------------------------- typing
private val keypressTop = Shot("typing/keypress-settings-overview", "keypress/haptics", setting = "keypress_haptics_group_title")
private val hapticCustom = Shot(
    "typing/haptic-style-custom-sliders", "keypress/haptics", setting = "keypress_haptic_strength_title",
    seed = { repo.setHapticStyle(HapticStyle.CUSTOM) },
)
// The words sit below the add and import rows, under the sort box.
private val personalDictionary = Shot(
    "smart/personal-dictionary-list", "dictionary", seed = dictionaryWords, steps = { scrollTo("Sort by") },
)
private val privacyGroups = Shot("privacy/privacy-screen-groups", "privacy")
private val clearLearned = Shot("privacy/clear-learned-words-button", "privacy", setting = "privacy_data_group_title")
private val hwShortcuts = Shot("typing/hardware-shortcuts-list", "hwshortcuts")
private val grammar = Shot(
    "smart/grammar-settings", "tool/GRAMMAR", setting = "tooldetail_grammar_dialect_title", steps = { ringAgain() },
)
private val autocorrect = Shot(
    "smart/autocorrect-options", "typing/corrections", setting = "typing_autocorrect_confidence_title",
    // Below this depth the slider is folded away at the very end of the page.
    seed = { repo.setSettingsDepth(SettingsDepth.EVERYTHING) },
    steps = { ringHigh() },
)
private val suggestions = Shot("smart/suggestions-settings-group", "typing/suggestions")
private val smartChips = Shot("smart/options", "typing/chips", setting = "typing_smart_chips_title")
private val blacklist = Shot("smart/blacklist-editor", "blacklist", seed = { blacklist("idk", "whatever", "ugh") })
private val gesturesGroup = Shot("typing/glide-settings-gestures", "typing/gestures/glide", setting = "typing_glide_typing_title")
private val spacebarGestures = Shot(
    "reference/gestures-typing-screen", "typing/gestures/spacebar", setting = "typing_space_short_swipe_title",
)
private val sizeGroup = Shot("typing/size-position-settings-overview", "layout/size", setting = "layout_size_position_title")
// Each screen shape has a page of its own since 0.6.8 (#43); it used to unfold under its row.
private val perScreen = Shot(
    "typing/size-position-per-screen", "layout/size/landscape", setting = "layout_keyboard_scale_title",
)

// ---------------------------------------------------------------- languages
private val languagesTop = Shot("languages/list-overview", "languages", setting = "langemoji_lang_your_languages_title")
private val addLanguage = Shot("languages/add-language-search", "add_language", steps = { type("ban") })
private val bengali = Shot("languages/language-detail-screen", "language/bn", setting = "languages_layouts_title")
private val systemSwitcher = Shot(
    "languages/system-switcher-toggle", "languages", setting = "langemoji_lang_system_switcher_title",
    seed = { repo.setOsLanguageSwitcher(true) },
)
private val keyLayouts = Shot("languages/key-layouts-gallery", "keymaps")
private val layoutEditor = Shot("languages/layout-editor-grid", "keymap_edit/builtin_qwerty", steps = { tap("q") })
private val keyEditSheet = Shot(
    "languages/key-edit-sheet", "keymap_edit/builtin_qwerty",
    // The key's settings open under the grid, below the screen's edge.
    steps = { tap("e"); tap("e"); scrollTo("Label and action") },
)
private val layoutJson = Shot("languages/layout-json-editor", "keymap_json/builtin_qwerty")
private val globeToggle = Shot("languages/globe-key-toggle", "layout/bottomrow", setting = "layout_globe_emoji_title")

// ---------------------------------------------------------------- emoji
private val emojiTop = Shot("reference/settings/emoji-overview", "emoji", setting = "langemoji_emoji_access_title")
private val emojiStyle = Shot("emoji/settings-overview", "emoji", setting = "langemoji_emoji_style_title")
private val emojiKeywords = Shot("emoji/keyword-packs", "emojikeywords")

// ---------------------------------------------------------------- tools
private val toolsList = Shot("reference/settings/tools-list", "tools", steps = { scrollTo("Panels") })
private val clipboardSettings = Shot("tools/clipboard-settings", "clipboard", setting = "clipboard_history_title")
private val passwordsGroup = Shot("privacy/clipboard-settings-passwords", "clipboard/rules", setting = "clipboard_sensitive_group", seed = {
    // What a new install has. A profile already past onboarding is kept on the older answer.
    repo.setClipboardSensitiveHandling(com.wasimaster.wmkeyboard.core.settings.SensitiveClipHandling.NEVER_SAVE)
})

/** A service's key and model are asked for in the Setup sheet of its own page. */
private val aiProviders = Shot(
    "tools/ai-settings-providers", "provider/ai/anthropic",
    seed = {
        val type = ProviderTypes.ANTHROPIC.id
        repo.saveProviders(
            ProviderEdits.Change(
                ProviderTool.AI,
                ProviderChain(listOf(ProviderEntry(type))),
                listOf(ProviderCredential(id = type, typeId = type, apiKey = "sk-ant-example", model = "claude-sonnet-5-5")),
            ),
        )
    },
    steps = { tap("Setup") },
)

// ---------------------------------------------------------------- themes
private val themesTop = Shot("reference/settings/themes-gallery-overview", "themes", setting = "theme_modes_title")

/**
 * The theme editor on a theme just made, as the gallery's Create theme button
 * leaves it. Opened by its link: the button opens the editor from the end of a
 * coroutine that has written the theme, and under the test rule's dispatcher
 * that is a background thread, where navigation refuses to run.
 */
private fun newThemeEditor(
    id: String,
    change: (ThemeSpec) -> ThemeSpec = { it },
    steps: Steps.() -> Unit = {},
) = Shot(
    id, "theme_edit/docs-new",
    seed = {
        val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        val theme = change(
            themeFromSeed("docs-new", "My theme", SeedSwatches.first(), dark = night == Configuration.UI_MODE_NIGHT_YES),
        )
        repo.upsertCustomTheme(theme)
        repo.setKeyboardThemeId(theme.id)
    },
    steps = steps,
)

private val themeEditor = newThemeEditor("themes/editor-live-preview")

// ---------------------------------------------------------------- backup
// The link carries the setting and `setting` stays empty, because the page has
// to be freed before anything on it can be looked for.
private val backupScreen = Shot(
    "privacy/backup-restore-screen", "backup", freezeClock = true,
    launch = { link("wmkeyboard://settings/backup?setting=backup_files_title") },
    steps = { onStuckPage { (this as SettingsSteps).ringHighlight() } },
)

// ---------------------------------------------------------------- about
// Ringed by its rows: placing the group itself scrolls up on a page already at
// its top, which pull-to-refresh takes, and its spinner stays half out.
private val diagnostics = Shot(
    "development/diagnostics-screen", "debug_log",
    steps = { ring("Share diagnostics"); ring("Copy to clipboard"); ring("Include the system log") },
)

private const val SAMPLE_REPO = "https://raw.githubusercontent.com/wasi-master/wmkeyboard-addon-repository/HEAD/wmkeyboard-repo.json"

/** An addon's own page in the sample repository, which the run fetches from GitHub. */
private fun addonDetail(
    id: String,
    addonId: String,
    setting: String? = null,
    seed: suspend Seed.() -> Unit = {},
    steps: Steps.() -> Unit = {},
) = Shot(
    id,
    "addon/" + java.net.URLEncoder.encode(SAMPLE_REPO, "UTF-8") + "/" + java.net.URLEncoder.encode(addonId, "UTF-8"),
    setting = setting,
    seed = seed,
    steps = steps,
)

/**
 * Nothing installed and no question left open: the add-on store and the
 * question outlive a shot, and the light one's install would leave the dark
 * one nothing to install. Notifications are allowed, or the first download
 * asks for them. The repository is already on the list, as it is on a phone:
 * Install adds one that is not, and the page then loses what it fetched.
 */
private val nothingInstalled: suspend Seed.() -> Unit = {
    grant(android.Manifest.permission.POST_NOTIFICATIONS)
    com.wasimaster.wmkeyboard.core.addons.AddonStore.attach(context)
    val store = com.wasimaster.wmkeyboard.core.addons.AddonStore.get(context)
    store.installed().keys.forEach { store.markUninstalled(it) }
    store.addRepo(SAMPLE_REPO)
    com.wasimaster.wmkeyboard.core.addons.AddonDownloadManager.clearPendingApply()
    // Room for the download: Robolectric reports none free where the app keeps its files.
    org.robolectric.shadows.ShadowStatFs.registerStats(context.filesDir, 1_000_000, 1_000_000, 1_000_000)
}

private const val DOCS_PLUGIN = "com.example.recipes"

/** One plugin installed and turned on, and nothing else in the plugin store. */
private fun Seed.docsPlugin() {
    com.wasimaster.wmkeyboard.core.plugins.PluginStore.attach(context)
    val store = com.wasimaster.wmkeyboard.core.plugins.PluginStore.get(context)
    store.reload()
    store.plugins().forEach { store.delete(it.id) }
    store.setSubsystemEnabled(true)
    store.adopt(
        com.wasimaster.wmkeyboard.core.plugins.PluginManifest(
            format = com.wasimaster.wmkeyboard.core.plugins.PluginManifestCodec.FORMAT,
            id = DOCS_PLUGIN,
            name = "Recipe Helper",
            pluginVersion = "1.2",
            author = "Example Studio",
            description = "Turns recipe amounts into grams and keeps your favorite ones.",
            permissions = listOf("storage", "selection"),
        ),
        "import wm\n",
    )
    store.setEnabled(DOCS_PLUGIN, true)
}

/** Installs the repository's own [fonts] (play/pipeline/fonts), file name to shown name. */
private fun Seed.docsFonts(vararg fonts: Pair<String, String>) {
    com.wasimaster.wmkeyboard.core.fonts.FontStore.attach(context)
    val store = com.wasimaster.wmkeyboard.core.fonts.FontStore.get(context)
    for ((file, name) in fonts) {
        val id = "docs" + file.lowercase()
        if (store.existingFileFor(id) != null) continue
        val staged = java.io.File(context.cacheDir, "$id.ttf")
        java.io.File("../play/pipeline/fonts/$file.ttf").copyTo(staged, overwrite = true)
        val axes = com.wasimaster.wmkeyboard.core.fonts.FontAxesReader.read(staged)
        store.adoptFile(id, staged)
        store.adopt(com.wasimaster.wmkeyboard.core.fonts.InstalledFont(id = id, name = name, variations = axes))
    }
    store.save()
}

private val englishFonts = Shot(
    "reference/settings/fonts-english-section", "fonts/LATIN",
    seed = { docsFonts("Inter" to "Inter", "Manrope" to "Manrope", "SpaceGrotesk" to "Space Grotesk") },
)

private val importTheme = Shot(
    "reference/file-import-dialog", "",
    launch = { openFile(file("Aurora.wmtheme.json", java.io.File("../docs/src/assets/themes/aurora.wmtheme.json").readText())) },
)

private val backupImport = Shot(
    "privacy/backup-import-confirm", "",
    launch = {
        theme("aurora")
        theme("midnight")
        blacklist("idk", "whatever")
        val text = repo.exportConfig(
            setOf(
                com.wasimaster.wmkeyboard.core.settings.ConfigBackup.Section.SETTINGS,
                com.wasimaster.wmkeyboard.core.settings.ConfigBackup.Section.THEMES,
            ),
            includeSecrets = false,
            appVersion = 23,
            appVersionName = "0.5.11",
        )
        // Imported into a fresh install, not back into the one that wrote it.
        repo.clearAllPreferences()
        repo.setOnboardingDone(true)
        openFile(file("wmkeyboard-backup.wmconfig.json", text))
    },
)

private val themeDelete = Shot(
    "reference/settings/themes-delete-confirm", "themes",
    seed = { theme("aurora") },
    steps = { tapIcon("Delete Aurora") },
)

val SHOTS: List<Shot> = listOf(
    // accessibility
    visionGroup,
    same("reference/settings/accessibility-vision-group", visionGroup),
    Shot(
        "accessibility/screen-reader-modes", "accessibility", seed = TalkBackGestures,
        steps = { tap("TalkBack support") },
    ),
    screenReaderGroup,
    same("reference/settings/accessibility-screen-reader-group", screenReaderGroup.copy(setting = "accessibility_screen_reader_title")),
    touchGroup,
    same("reference/settings/accessibility-touch-group", touchGroup),
    Shot(
        "reference/settings/accessibility-color-vision-picker", "accessibility",
        seed = { repo.setColorVisionFilter(ColorVisionFilter.DEUTERANOPIA) },
        steps = { tap("Colour vision") },
    ),

    // addons (the seeded sample repository is fetched from GitHub)
    Shot("addons/addons-home", "addons"),
    same("reference/settings/addons-home", Shot("addons/addons-home", "addons")),
    // addons/add-repository-dialog stays a device shot: its focused field
    // never lets Compose idle under Robolectric, typed into or pre-filled.
    Shot("addons/repo-catalogue-grid", "addons", steps = { tap("WM Keyboard Official Addons") }),

    // tools
    aiProviders,
    // The catalog is far taller than the screen, so it is scrolled to, not ringed.
    Shot(
        "tools/ai-settings-local-catalog", "provider/ai/on_device_ai",
        seed = { repo.setAiProvider(AiProvider.ON_DEVICE) },
        steps = { scrollTo("Available to download") },
    ),
    Shot(
        "privacy/ai-ollama-plain-http", "provider/ai/ollama",
        seed = {
            repo.setAiProvider(AiProvider.OLLAMA)
            repo.setAiOllamaUrl("http://192.168.1.20:11434")
            repo.setAiOllamaModel("llama3.2")
        },
        // The address is asked for in the provider's Setup sheet.
        steps = { tap("Setup") },
    ),
    Shot("tools/calendar-options", "tool/CALENDAR", setting = "tooldetail_calendar_first_title", seed = {
        // The Second calendar row is one of those kept back until everything is shown.
        repo.setSettingsDepth(com.wasimaster.wmkeyboard.core.settings.SettingsDepth.EVERYTHING)
        repo.setCalendarAltOne(com.wasimaster.wmkeyboard.core.tools.AltCalendar.BENGALI)
        repo.setCalendarAltTwo(com.wasimaster.wmkeyboard.core.tools.AltCalendar.HIJRI)
    }),
    Shot("tools/camera-options", "tool/CAMERA", setting = "tooldetail_camera_mirror_title", steps = { ringAgain() }),
    clipboardSettings,
    passwordsGroup,
    // A bare section header, not a group: scrolled to, not ringed.
    Shot("tools/handwriting-model-manager", "tool/HANDWRITING", steps = { scrollTo("Recognition models") }),
    Shot("tools/whisper-engine-choice", "voice", setting = "voice_engine_title"),
    Shot("tools/snippets-settings", "expander", steps = { tap("Template variables"); scrollTo("Template variables") }),
    // At Simple the picture section is left out, so the label, the text and the trigger fit on one screen.
    Shot("tools/snippets-add-dialog", "expander", seed = { repo.setSettingsDepth(SettingsDepth.SIMPLE) }, steps = {
        tapIcon("Add snippet"); type("On my way", 0); type("There by {time}!", 1); type("omw", 2)
        scrollTo("Label")
    }),
    Shot("tools/instruments-settings-utilities-group", "tools", setting = "tools_group_utilities_title"),
    Shot("tools/weather-options-location", "tool/WEATHER", setting = "privacy_weather_location_title", steps = { ringAgain() }),
    // Built-in search needs no key, so only a list without it leaves Web search switched off for want of one.
    Shot("tools/search-needs-key", "tools", setting = "fonts_tool_web_search_title", seed = {
        repo.saveProviders(
            ProviderEdits.Change(ProviderTool.SEARCH, ProviderChain(listOf(ProviderEntry(ProviderTypes.TAVILY.id))), null),
        )
    }, steps = { ringHigh() }),
    Shot("reference/settings/sticker-packs-list", "sticker_packs", seed = { pageTypingStickers() }),
    toolsList,
    // The groups are folds; one is opened so its tools' switches show.
    Shot("privacy/tools-enabled-switches", "tools", steps = { tap("Online tools"); scrollTo("Online tools") }),
    // Recommended / Everything now lives only in the setup wizard; the page
    // gets the Tools screen with one group open.
    Shot("start/migrating-tools-recommended", "tools", steps = { tap("Scanners"); scrollTo("Panels") }),
    Shot("reference/settings/tool-detail-top", "tool/CALCULATOR"),
    Shot("reference/settings/plugins-screen", "plugins", setting = "plugins_allow_title"),
    Shot(
        "typing/power-saving-settings-triggers", "tool/POWER_SAVING", setting = "tooldetail_power_group",
        seed = { repo.setPowerSavingTrigger(PowerSavingTrigger.EITHER) },
    ),
    Shot("typing/power-saving-what-to-drop", "tool/POWER_SAVING", setting = "tooldetail_power_drop_group"),

    // emoji
    emojiStyle,
    same("reference/settings/emoji-style-group", emojiStyle),
    emojiTop,
    Shot("reference/settings/emoji-panel-group", "emoji/panel", setting = "langemoji_emoji_panel_title"),
    Shot(
        "reference/settings/emoji-row-group", "emoji", setting = "langemoji_emoji_row_title",
        seed = { repo.setEmojiBarMode(EmojiBarMode.ALWAYS) },
    ),
    emojiKeywords,
    same("reference/settings/emoji-keywords-screen", emojiKeywords),
    same("reference/settings/dictionary-emoji-keywords", emojiKeywords),

    // start
    Shot("start/editions-about-version", "about", setting = "about_version_title"),
    Shot("start/faq-privacy-summary", "privacy", setting = "privacy_data_group_title"),
    same("start/faq-personal-dictionary", personalDictionary),
    same("start/migrating-personal-dictionary", personalDictionary),
    Shot("start/setup-card-not-enabled", "home", steps = { ring("Setup"); ring("Turn on keyboard"); ring("Switch keyboard") }),
    Shot("tour/settings-entry", "home"),

    // languages
    languagesTop,
    // Switch order is the pencil on the Your languages heading now: reorder mode.
    same("languages/languages-screen-order", languagesTop.copy(steps = { tapIcon("Switch order") })),
    same("reference/settings/languages-top", languagesTop.copy(setting = null)),
    addLanguage,
    same("reference/settings/add-language-screen", Shot("x", "add_language")),
    Shot("languages/notation-add-language-search", "add_language", steps = { type("morse") }),
    bengali,
    same("languages/bengali-language-screen", bengali),
    same("reference/settings/language-detail-bengali", bengali.copy(setting = null)),
    Shot(
        "languages/list-per-app-and-switcher", "languages", setting = "langemoji_lang_per_app_title",
        seed = { repo.setOsLanguageSwitcher(true) },
    ),
    systemSwitcher,
    // Per language now, in its Clusters group.
    Shot("languages/conjunct-backspace-toggle", "language/bn", setting = "languages_conjunct_backspace_title"),
    same("reference/settings/languages-bottom", systemSwitcher),
    globeToggle,
    same("reference/settings/layout-bottom-row-keys", globeToggle.copy(setting = "layout_comma_emoji_title")),
    keyLayouts,
    keyLayouts.copy(id = "reference/settings/key-layouts-list", seed = {
        val qwerty = requireNotNull(com.wasimaster.wmkeyboard.core.layout.BuiltInLayouts.byId("builtin_qwerty"))
        repo.upsertCustomLayout(qwerty.copy(id = "custom_docs_qwerty", name = "My QWERTY"))
        repo.setEnabledLayoutIds(listOf("builtin_qwerty", "builtin_avro", "custom_docs_qwerty"))
    }),
    layoutEditor,
    same("reference/settings/layout-editor-grid", layoutEditor),
    keyEditSheet,
    same("reference/settings/key-edit-sheet", keyEditSheet),
    layoutJson,
    same("reference/settings/layout-json", layoutJson),
    Shot("languages/dictionary-download-row", "language/fr", setting = "languages_dictionaries_title", seed = {
        repo.setEnabledLayoutIds(listOf("builtin_qwerty", "builtin_avro", "builtin_french"))
    }),
    Shot("reference/troubleshooting-empty-dictionary-state", "language/de", setting = "languages_dictionaries_title", seed = {
        repo.setEnabledLayoutIds(listOf("builtin_qwerty", "builtin_avro", "builtin_qwertz"))
    }),
    Shot("languages/fancy-text-layout-toggles", "language/fancy", setting = "languages_layouts_title"),
    Shot("reference/settings/cjk-options-chinese", "language/zh", setting = "languages_cjk_traditional_title", seed = {
        repo.setEnabledLayoutIds(listOf("builtin_qwerty", "builtin_avro", "asset_zh_pinyin")); repo.setCjkTraditionalOutput(true)
    }),

    // privacy
    Shot("privacy/on-device-learning-toggles", "typing/suggestions", setting = "privacy_learning_group_title"),
    clearLearned,
    same("smart/personal-dictionary-clear", clearLearned),
    same("reference/settings/privacy-clear-learned-words", clearLearned),
    privacyGroups,
    same("reference/settings/privacy-screen-groups", privacyGroups),
    // Android's own backup moved from Privacy to the foot of Backup & restore.
    Shot(
        "reference/settings/privacy-backup-info-dialog", "backup", freezeClock = true,
        steps = { onStuckPage { tapIcon("More about Back up with Android") } },
    ),
    Shot("privacy/smart-chips-currency-toggle", "typing/chips", setting = "typing_smart_currency_title"),

    // typing
    keypressTop,
    same("reference/settings/keypress-overview", keypressTop),
    hapticCustom,
    same("reference/settings/keypress-haptic-custom-sliders", hapticCustom),
    Shot(
        "typing/keysound-style-chips", "keypress/haptics", setting = "hardware_sound_style_title",
        // The linked row is only the list's heading: the ring goes on down to the last built-in sound.
        seed = { repo.setKeySound(true) },
        steps = {
            placeHigh(at = 800f)
            settle()
            (this as SettingsSteps).ringPlaced()
            ring("Chime")
        },
    ),
    Shot("reference/settings/keypress-popup-timing", "keypress/popup", setting = "keypress_popup_font_size_title"),
    Shot(
        "reference/settings/keypress-long-press-shortcuts", "keypress/shortcuts", setting = "keypress_currency_keys_title",
        steps = { ringAgain() },
    ),
    gesturesGroup,
    spacebarGestures,
    same("reference/settings/typing-gestures-group", spacebarGestures),
    hwShortcuts,
    same("reference/settings/typing-hwshortcuts-screen", hwShortcuts),
    sizeGroup,
    perScreen,
    same("reference/settings/layout-per-screen-editor", perScreen),
    Shot(
        "reference/settings/layout-one-handed-split-floating", "layout/onehanded", setting = "layout_one_handed_title",
        seed = { repo.setOneHandedMode(OneHandedMode.RIGHT) },
    ),
    Shot(
        "reference/settings/layout-overview", "layout", setting = "langemoji_lang_your_layouts_title",
        // The group is drawn only for a layout that is the user's own.
        seed = {
            val qwerty = requireNotNull(com.wasimaster.wmkeyboard.core.layout.BuiltInLayouts.byId("builtin_qwerty"))
            repo.upsertCustomLayout(qwerty.copy(id = "custom_docs_qwerty", name = "My QWERTY"))
            repo.setEnabledLayoutIds(listOf("builtin_qwerty", "builtin_avro", "custom_docs_qwerty"))
        },
    ),
    Shot("reference/settings/typing-overview", "typing"),
    // The end of the page: the rows that open the dictionaries and the blacklist.
    Shot(
        "reference/settings/typing-suggestions-group", "typing/suggestions",
        seed = { repo.setSettingsDepth(com.wasimaster.wmkeyboard.core.settings.SettingsDepth.EVERYTHING) },
        steps = {
            placeHigh("Personal dictionary")
            ring("Personal dictionary"); ring("Custom dictionaries"); ring("Suggestion blacklist")
        },
    ),
    same("reference/settings/typing-smart-chips-group", smartChips),
    Shot(
        "reference/settings/typing-volume-keys-group", "typing", setting = "typing_group_volume_title",
        seed = { repo.setVolumeCursor(true) },
    ),
    Shot("reference/settings/typing-physical-keyboard-group", "typing/hardware", setting = "typing_hw_shortcuts_title"),

    // smart
    autocorrect,
    blacklist,
    same("reference/settings/dictionary-blacklist", blacklist),
    Shot("smart/blacklist-add-dialog", "blacklist", freezeClock = true, steps = { tapIcon("Add word"); type("whatever") }),
    smartChips,
    grammar,
    Shot("smart/spell-checker-options", "tool/GRAMMAR", setting = "tooldetail_grammar_system_group"),
    personalDictionary,
    same("reference/settings/dictionary-personal", personalDictionary),
    Shot(
        "smart/personal-dictionary-add", "dictionary", freezeClock = true, seed = dictionaryWords,
        steps = { tapIcon("Add word"); type("Rahim") },
    ),
    suggestions,
    Shot("reference/settings/dictionary-custom", "customdictionaries", seed = {
        val dir = com.wasimaster.wmkeyboard.core.prediction.CustomDictionaries.languageDir(context.filesDir, "en")
        dir.deleteRecursively()
        dir.mkdirs()
        java.io.File(dir, "sailing.txt").writeText("helm 200\nhelmsman 190\nhalyard 180\nmainsail 170\n")
    }),

    // backup
    backupScreen,
    same("reference/settings/backup-screen", backupScreen),
    Shot("smart/personal-dictionary-backup-toggle", "backup/contents", setting = "backup_section_dictionary_label"),

    // about
    Shot("reference/settings/about-screen", "about"),
    Shot("reference/settings/licenses-screen", "licenses"),
    diagnostics,
    same("reference/troubleshooting-diagnostics-screen", diagnostics),
    same("reference/settings/diagnostics-screen", diagnostics.copy(setting = "shell_debug_log_app_log_title", steps = {})),
    Shot("reference/settings/home-screen", "home"),
    Shot("reference/settings/search-results", "search", steps = { type("haptic") }),

    // appearance
    Shot("reference/settings/appearance-overview", "appearance", setting = "appearance_style_section_title"),
    Shot("reference/settings/appearance-keys", "appearance/keys", setting = "appearance_keys_section_title"),
    Shot("reference/settings/appearance-toolbar", "appearance/toolbar", steps = { siteSwitch("Show the toolbar") }),
    englishFonts,
    same("themes/font-picker-english", englishFonts),
    Shot("reference/settings/icons-overview", "icons", setting = "plugins_icons_pack_title"),
    same("themes/icons-screen-overview", Shot("x", "icons")),

    // rows & modes
    Shot("reference/settings/rows-overview", "rows"),
    Shot("reference/settings/rows-symbol-sets", "rows/symbol", setting = "rows_symbol_sets_title"),
    // Modes ship switched off, and the list is greyed out until they are on.
    Shot("reference/settings/modes-list", "modes", seed = { repo.setModesEnabled(true) }),
    Shot("reference/settings/mode-editor-top", "mode_edit/mode_chat", seed = { repo.setModesEnabled(true) }),
    // The Chat mode pins tools of its own as it ships.
    Shot(
        "reference/settings/mode-editor-custom-tools", "mode_edit/mode_chat", setting = "modes_pinned_tools_title",
        seed = { repo.setModesEnabled(true) }, steps = { ringHigh() },
    ),
    Shot(
        // A mode with a short list: the Chat mode's two dozen apps fill the screen by themselves.
        "reference/settings/mode-editor-activation", "mode_edit/mode_docs",
        seed = {
            for ((label, pkg) in listOf("Slack" to "com.Slack", "Thunderbird" to "net.thunderbird.android")) {
                shadowOf(context.packageManager).installPackage(
                    android.content.pm.PackageInfo().apply {
                        packageName = pkg
                        applicationInfo = android.content.pm.ApplicationInfo().apply {
                            packageName = pkg; name = label; nonLocalizedLabel = label
                        }
                    },
                )
            }
            repo.setModesEnabled(true)
            repo.upsertKeyboardMode(
                KeyboardMode(
                    id = "mode_docs", name = "Work", icon = "work",
                    apps = listOf("com.Slack", "net.thunderbird.android"),
                    fieldKinds = listOf(ModeField.TEXT, ModeField.MULTILINE),
                    hints = listOf("Message"),
                ),
            )
        },
        steps = { placeHigh("Turn on automatically for", at = 300f) },
    ),

    // themes
    themesTop,
    Shot(
        "reference/settings/themes-auto-schedule", "themes/modes", setting = "theme_auto_section_title",
        seed = { repo.setAutoThemeEnabled(true); repo.setAutoThemeTrigger(AutoThemeTrigger.SCHEDULE) },
    ),
    Shot(
        "themes/auto-theme-sun", "themes/modes", setting = "theme_auto_section_title",
        // With a place saved, or the page warns that there is none.
        seed = {
            repo.setAutoThemeEnabled(true); repo.setAutoThemeTrigger(AutoThemeTrigger.SUN)
            repo.setWeatherLocation(51.5f, -0.12f, "London")
        },
    ),
    // Built-in is a bare header over the grid, not a group.
    Shot("themes/gallery-grid", "themes", seed = { theme("aurora"); theme("midnight") }, steps = { scrollTo("Your themes") }),
    // Themes of the user's own come first in the gallery, and each card has an export icon.
    Shot(
        "themes/gallery-export-import", "themes", seed = { theme("aurora"); theme("midnight") },
        steps = { scrollTo("Import a theme"); ring("Import a theme") },
    ),
    themeEditor,
    same("reference/settings/themes-editor-overview", themeEditor),
    // The editor's sections are folds, closed until their heading is pressed.
    newThemeEditor("themes/editor-seed-swatches") { tap("Start from a color"); scrollTo("Dark theme") },
    // On from the start: a press on the row's words leaves its switch alone.
    newThemeEditor("themes/editor-gradient", change = {
        it.copy(boardGradient = GradientSpec(colors = listOf(0xFF7FA8F5, 0xFFE3B7F2), angleDeg = 135f))
    }) { tap("Board"); scrollTo("Gradient background") },
    // Radii of the theme's own, or the section is one switch and no sliders.
    newThemeEditor("themes/editor-corners-animation", change = { it.copy(keyCornerRadiusDp = 16) }) {
        // The sliders sit behind the fold's own row for the rarer settings.
        tap("Corners"); tap("more settings", substring = true); scrollTo("Key corner radius")
    },
    Shot("reference/settings-deep-link-destination", "themes"),

    // development / reference
    Shot("reference/settings/plugin-detail-screen", "plugin/$DOCS_PLUGIN", seed = { docsPlugin() }),

    // ------------------------------------------------ with files and fixtures
    importTheme,
    same("reference/import-file-confirm-dialog", importTheme),
    Shot("reference/plugin-import-gate", "", launch = { openFile(resourceFile("addons/hello.wmplugin")) }),
    backupImport,
    same("reference/settings/backup-import-confirm", backupImport),
    Shot(
        "reference/addon-link-prefilled-repo", "", freezeClock = true,
        launch = { link("wmkeyboard://repo?url=github.com/wasi-master/wmkeyboard-addon-repository") },
    ),
    themeDelete,
    same("themes/editor-delete-confirm", themeDelete),
    Shot(
        "start/wizard-gestures-page", "", onboarding = true,
        // The first page waits for the keyboard to be on, and the gestures page
        // is only in the wizard for a balanced or power-user setup.
        seed = { keyboardReady(); repo.setPersonaDepth(com.wasimaster.wmkeyboard.core.settings.PersonaDepth.BALANCED) },
        launch = { link("wmkeyboard://settings") },
        steps = { tapUntil("Next", "Spacebar and keys") },
    ),
    Shot("start/first-launch", "", onboarding = true, launch = { link("wmkeyboard://settings") }),
    Shot("addons/import-from-link-confirm", "", launch = { sharedLink("https://github.com/wasi-master/wmkeyboard-addon-repository") }),
    Shot(
        "reference/settings/app-lock-screen", "applock",
        seed = {
            repo.setAppLockEnabled(true)
            repo.setAppLockTargets(com.wasimaster.wmkeyboard.app.lock.AppLockTargets.defaultIds)
            // Opened already, the way it is right after the fingerprint was accepted.
            com.wasimaster.wmkeyboard.app.lock.AppLockSession.grantConfig()
            com.wasimaster.wmkeyboard.app.lock.AppLockSession.grant(System.currentTimeMillis())
        },
    ),
    Shot("reference/settings/emoji-categories-screen", "emojicategories", steps = { tapIcon("Hide the Smileys tab", substring = true) }),
    Shot(
        "reference/settings/permissions-screen", "permissions",
        // The All files access row asks about the phone's own storage, and
        // Robolectric has none until it is given some.
        seed = { org.robolectric.shadows.ShadowEnvironment.addExternalDir("sdcard") },
    ),
    Shot(
        "reference/settings/phone-formats-screen", "phoneformats",
        seed = { repo.addClipboardPhoneFormat("+880 XXXX-XXXXXX"); repo.addClipboardPhoneFormat("(XXX) XXX-XXXX") },
    ),
    Shot("reference/settings/statistics-screen", "statistics", seed = { typingStats() }, steps = { scrollTo("History") }),
    Shot("privacy/network-activity-screen", "network_activity", seed = { networkLog() }),
    Shot(
        "themes/random-picker-light", "themes/modes",
        seed = { repo.setAutoThemeEnabled(true) },
        steps = { tap("Light theme"); tap("Random"); tap("Forest"); tap("Sunset"); tap("Berry"); tap("Crimson") },
    ),
    Shot(
        "reference/settings/themes-random-dark", "themes/modes",
        seed = { repo.setAutoThemeEnabled(true) },
        steps = { tap("Dark theme"); tap("Random"); tapIcon("Select every look in this family", substring = true) },
    ),
    Shot("languages/download-language-data-prompt", "add_language", steps = { type("french"); tap("Français", substring = true) }),
    Shot(
        "languages/dictionary-download-progress", "language/fr", setting = "languages_dictionaries_title",
        seed = {
            repo.setEnabledLayoutIds(listOf("builtin_qwerty", "builtin_avro", "builtin_french"))
            dictionaryDownloading("fr", 1_310_000L, 3_464_732L)
        },
    ),
    Shot(
        "themes/font-picker-script", "fonts/DEVANAGARI",
        seed = {
            repo.setEnabledLayoutIds(listOf("builtin_qwerty", "builtin_avro", "builtin_hindi"))
            docsFonts("NotoSansDevanagari" to "Noto Sans Devanagari")
        },
    ),
    Shot(
        "tools/whisper-catalog", "provider/voice/whisper",
        seed = { repo.setVoiceEngine("whisper") },
        // The whole catalog is folded away below the suggested models.
        steps = { tap("Show all ", substring = true); scrollTo("All ", substring = true) },
    ),
    // A plain row, which no link can point at: found by its words.
    addonDetail("addons/detail-page-licence", "arcade-cabinet", steps = { scrollTo("Licence"); ring("Licence") }),
    addonDetail("reference/settings/addon-detail-page", "arcade-cabinet"),
    // Preview downloads the plugin and lists what it asks for; nothing is installed.
    addonDetail("addons/plugin-trust-preview", "regex-tool", seed = nothingInstalled, steps = {
        waitFor("Preview"); tap("Preview")
        waitFor("What this plugin can do"); scrollTo("What this plugin can do")
    }),
    // The theme names a font and a sound of its own, which the app asks about first.
    addonDetail("addons/apply-prompt", "sakura-breeze", seed = nothingInstalled, steps = {
        waitFor("Install"); tap("Install"); waitFor("Only this one"); tap("Only this one"); waitFor("Switch to it")
    }),
    addonDetail("themes/icons-addon-apply-prompt", "lucide", seed = nothingInstalled, steps = {
        waitFor("Install"); tap("Install"); waitFor("Switch to it")
    }),
    Shot(
        "reference/settings/icons-delete-confirm", "icons",
        seed = {
            val store = com.wasimaster.wmkeyboard.core.icons.IconPackStore.get(context)
            resourceFile("addons/lucide.wmicons").inputStream().use {
                com.wasimaster.wmkeyboard.core.icons.IconPackFile.import(it, store, "Lucide")
            }
        },
        steps = { tapIcon("Delete ", substring = true) },
    ),
    Shot(
        "reference/settings/key-layouts-delete-confirm", "keymaps",
        // An edited copy of a shipped layout is what carries a Reset, in its row's menu.
        seed = {
            val qwerty = requireNotNull(com.wasimaster.wmkeyboard.core.layout.BuiltInLayouts.byId("builtin_qwerty"))
            repo.upsertCustomLayout(qwerty)
        },
        steps = { tapIcon("More options for QWERTY"); tap("Reset QWERTY") },
    ),
)

/** The network log with a morning of requests in it, and one still under way. */
private fun Seed.networkLog() {
    val log = com.wasimaster.wmkeyboard.core.netlog.NetLog
    log.attach(context)
    log.clear()
    log.enabled = true
    listOf(
        Triple(com.wasimaster.wmkeyboard.core.netlog.NetSource.WEATHER, "api.open-meteo.com", "/v1/forecast"),
        Triple(com.wasimaster.wmkeyboard.core.netlog.NetSource.TRANSLATE, "translate.googleapis.com", "/translate_a/single"),
        Triple(com.wasimaster.wmkeyboard.core.netlog.NetSource.GIF, "api.klipy.com", "/api/v1/{key}/gifs/trending"),
        Triple(com.wasimaster.wmkeyboard.core.netlog.NetSource.GIF, "api.klipy.com", "/api/v1/{key}/gifs/search"),
        Triple(com.wasimaster.wmkeyboard.core.netlog.NetSource.DICTIONARY, "api.dictionaryapi.dev", "/api/v2/entries"),
        Triple(com.wasimaster.wmkeyboard.core.netlog.NetSource.CURRENCY, "open.er-api.com", "/v6/latest/USD"),
        Triple(com.wasimaster.wmkeyboard.core.netlog.NetSource.WEB_SEARCH, "api.search.brave.com", "/res/v1/web/search"),
    ).forEachIndexed { i, (source, host, route) ->
        log.callTo(source, "GET", "https", host, route = route).apply {
            status = 200
            sent(420L + i * 30)
            received(18_000L + i * 7_400)
            end()
        }
    }
    // Left open, so the live line reads as talking to it.
    log.callTo(com.wasimaster.wmkeyboard.core.netlog.NetSource.AI, "POST", "https", "api.anthropic.com", route = "/v1/messages")
}

/** A dictionary download partway through, held there for the shot. */
private fun Seed.dictionaryDownloading(id: String, bytes: Long, total: Long) {
    val manager = com.wasimaster.wmkeyboard.core.dictionaries.WordlistDownloadManager
    val type = manager::class.java
    // The manager keeps a download's status across a refresh only while its
    // job runs; a job that never finishes holds this one in place.
    type.getDeclaredField("activeId").apply { isAccessible = true }.set(manager, id)
    type.getDeclaredField("activeJob").apply { isAccessible = true }.set(manager, kotlinx.coroutines.Job())
    @Suppress("UNCHECKED_CAST")
    val states = type.getDeclaredField("_states").apply { isAccessible = true }.get(manager)
        as kotlinx.coroutines.flow.MutableStateFlow<Map<String, com.wasimaster.wmkeyboard.core.dictionaries.WordlistDownloadManager.DownloadStatus>>
    states.value = states.value + (id to com.wasimaster.wmkeyboard.core.dictionaries.WordlistDownloadManager.DownloadStatus.Downloading(bytes, total))
}
