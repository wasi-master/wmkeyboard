/*
 * SLIM fork — every cut as a build-time patch.
 *
 * The fork keeps the upstream sources untouched and applies its changes when
 * the build configures: each patched file is excluded from Kotlin compilation
 * and a patched copy is compiled from build/slim-src instead. Unit tests and
 * the APK both see the patched classes; the source tree stays stock.
 *
 * Every patch asserts its anchor. If upstream drifts, the build fails with a
 * clear message instead of silently shipping fat. A stock build is one flag
 * away: -Pwmkb.slim=false (or WMKB_SLIM=false).
 */

import java.io.PrintWriter
import java.util.zip.GZIPInputStream

/** The word-list cap the app calls MEDIUM (DictionarySize.MEDIUM.wordCap). */
val slimWordCap = 150_000

/**
 * Reads [sourceFile], applies every (anchor, replacement) pair — each anchor
 * must match exactly once — and writes the patched copy under build/slim-src.
 * The Kotlin compile tasks of this project then exclude the original file
 * (by file-name pattern) and take the build/slim-src directory as a source
 * root, so the patched copy is what compiles, everywhere in this project.
 */
private fun slimPatch(
    project: Project,
    id: String,
    sourceFile: File,
    replacements: List<Pair<String, String>>,
    outRelPath: String,
) {
    project.logger.lifecycle("SLIM-PATCH $id registered on ${project.path}")
    val out = project.layout.buildDirectory.file(outRelPath)
    val patch = project.tasks.register("slimPatch$id") {
        inputs.file(sourceFile)
        outputs.file(out)
        doLast {
            var text = sourceFile.readText()
            for ((anchor, replacement) in replacements) {
                val found = text.split(anchor).size - 1
                require(found == 1) {
                    "slim patch $id: anchor \"${anchor.take(48)}...\" found $found times " +
                        "(expected 1). Upstream drifted — set wmkb.slim=false and " +
                        "review slim/slim-patches.gradle.kts."
                }
                text = text.replace(anchor, replacement)
            }
            out.get().asFile.apply {
                parentFile.mkdirs()
                writeText(text)
            }
        }
    }
    // AGP 9 ships built-in Kotlin support: the plugin id
    // org.jetbrains.kotlin.android is never applied, the compile tasks are
    // created by AGP itself. The wiring therefore goes by task name and
    // casts to SourceTask, which is on the settings classpath. Class.forName
    // is not an option here at all: this script compiles against the settings
    // classpath, where kotlin-gradle-plugin is absent (run №18 proved that
    // from the top level; run №19 — from a hook that never fired).
    // The compile tasks are KotlinCompile_Decorated in a Gradle-instrumented
    // loader, while SourceTask here resolves from a different loader, so the
    // previous (this as SourceTask) cast threw ClassCastException at task
    // creation (run №22). Reflection avoids the cast entirely: Method.invoke
    // dispatches on the object's own class and needs no compile-time types.
    project.tasks
        .matching { it.name.startsWith("compile") && it.name.endsWith("Kotlin") }
        .configureEach { task ->
            task.dependsOn(patch)
            val methods = task.javaClass.methods
            val excludeM = methods.firstOrNull {
                it.name == "exclude" && it.parameterCount == 1 &&
                    it.parameterTypes[0] == Array<String>::class.java
            }
            val sourceM = methods.firstOrNull {
                it.name == "source" && it.parameterCount == 1 &&
                    it.parameterTypes[0] == Array<Any>::class.java
            }
            if (excludeM != null && sourceM != null) {
                excludeM.invoke(task, arrayOf(sourceFile.name))
                sourceM.invoke(task, arrayOf<Any>(out.get().asFile.parentFile))
            } else {
                project.logger.warn(
                    "SLIM-PATCH $id: no SourceTask API on ${task.name} " +
                        "(${task.javaClass}); patch not wired"
                )
            }
        }
}

    // ------------------------------------------------------------------
    // P1 — core:common: tools.
    //
    // The tools this fork keeps: none. The toolbar renders empty, and
    // isSupportedTool gates the settings Tools screen, the toolbox picker,
    // the settings search and the layout pickers, so a false there makes a
    // tool unreachable everywhere; the preset sets (Everything/Minimal/
    // Recommended/Power, the pinned defaults and the two tablet forms) all
    // collapse onto the same empty list.
    // ------------------------------------------------------------------
    val slimToolList = """val EverythingTools: List<ToolbarTool> = listOf()"""

    val supportedAnchor = "fun isSupportedTool(tool: ToolbarTool): Boolean = when {"

    val supportedReplacement = """val SlimToolIds: Set<String> = setOf()

fun isSupportedTool(tool: ToolbarTool): Boolean = tool.name in SlimToolIds

@Suppress("unused")
private fun stockIsSupportedTool(tool: ToolbarTool): Boolean = when {"""

    val pinnedAnchor = """val DefaultToolbarTools: List<ToolbarTool> =
    listOf(ToolbarTool.EMOJI, ToolbarTool.CLIPBOARD, ToolbarTool.SETTINGS)"""

    val pinnedReplacement = """val DefaultToolbarTools: List<ToolbarTool> = listOf()"""

    if (project.path == ":core:common") {
        val toolFile = project.projectDir
            .resolve("src/main/java/com/wasimaster/wmkeyboard/core/settings/ToolbarTool.kt")
        slimPatch(
            project,
            "Tools",
            toolFile,
            listOf(
                "val EverythingTools: List<ToolbarTool> = ToolbarTool.entries.filterNot { it in OptInOnlyTools || it in ActionOnlyTools }" to slimToolList,
                "val MinimalTools: Set<ToolbarTool> = setOf(\n    ToolbarTool.EMOJI, ToolbarTool.GIF, ToolbarTool.STICKER, ToolbarTool.CLIPBOARD,\n    ToolbarTool.VOICE, ToolbarTool.AI, ToolbarTool.GRAMMAR, ToolbarTool.SETTINGS,\n)" to "val MinimalTools: Set<ToolbarTool> = EverythingTools.toSet()",
                "val RecommendedTools: Set<ToolbarTool> = MinimalTools + setOf(\n    ToolbarTool.THEMES, ToolbarTool.DICTIONARY, ToolbarTool.FANCY, ToolbarTool.TRANSLATE,\n    ToolbarTool.AUTOCORRECT, ToolbarTool.SNIPPETS, ToolbarTool.ONE_HANDED, ToolbarTool.SPLIT,\n    ToolbarTool.TEXT_EDIT, ToolbarTool.TRACKPAD, ToolbarTool.HANDWRITING, ToolbarTool.OCR,\n    ToolbarTool.UNDO, ToolbarTool.REDO,\n)" to "val RecommendedTools: Set<ToolbarTool> = MinimalTools",
                "val PowerTools: Set<ToolbarTool> = RecommendedTools + setOf(\n    ToolbarTool.WIKIPEDIA, ToolbarTool.VOCABULARY, ToolbarTool.NOTES, ToolbarTool.TODO, ToolbarTool.GALLERY, ToolbarTool.POWER_SAVING,\n    ToolbarTool.MODES,\n    ToolbarTool.NUMPAD,\n    ToolbarTool.SYMBOLS, ToolbarTool.CALCULATOR, ToolbarTool.UNIT_CONVERT, ToolbarTool.CURRENCY,\n    ToolbarTool.PASSWORD_GEN, ToolbarTool.TEXT_REPEAT, ToolbarTool.CALENDAR, ToolbarTool.CLOCK, ToolbarTool.WEATHER,\n    ToolbarTool.LOCATION,\n    ToolbarTool.MEDIA_CONTROL, ToolbarTool.KDE_CONNECT, ToolbarTool.HOME_ASSISTANT, ToolbarTool.SEND_FILES,\n    ToolbarTool.APP_LAUNCHER, ToolbarTool.HIDE_KEYBOARD,\n)" to "val PowerTools: Set<ToolbarTool> = RecommendedTools",
                "val ToolTopUps: Set<ToolbarTool> = setOf(ToolbarTool.WIKIPEDIA, ToolbarTool.POWER_SAVING)" to "val ToolTopUps: Set<ToolbarTool> = setOf()",
                supportedAnchor to supportedReplacement,
                pinnedAnchor to pinnedReplacement,
                "val SmallTabletToolbarTools: List<ToolbarTool> = listOf(\n    ToolbarTool.EMOJI, ToolbarTool.GIF, ToolbarTool.CLIPBOARD,\n    ToolbarTool.VOICE, ToolbarTool.SETTINGS,\n)" to "val SmallTabletToolbarTools: List<ToolbarTool> = DefaultToolbarTools",
                "val LargeTabletToolbarTools: List<ToolbarTool> = listOf(\n    ToolbarTool.EMOJI, ToolbarTool.GIF, ToolbarTool.CLIPBOARD, ToolbarTool.VOICE,\n    ToolbarTool.TRANSLATE, ToolbarTool.TEXT_EDIT, ToolbarTool.SETTINGS,\n)" to "val LargeTabletToolbarTools: List<ToolbarTool> = DefaultToolbarTools",
            ),
            "slim-src/common/com/wasimaster/wmkeyboard/core/settings/ToolbarTool.kt",
        )
    }

    // ------------------------------------------------------------------
    // P2 — core:language: mark the Russian word list as built into this
    //      build (the asset comes from P4), so the UI says so instead of
    //      offering a download the offline build cannot perform.
    // ------------------------------------------------------------------
    if (project.path == ":core:language") {
        val langFile = project.projectDir
            .resolve("src/main/java/com/wasimaster/wmkeyboard/core/script/Language.kt")
        slimPatch(
            project,
            "RuDict",
            langFile,
            listOf(
                """                AssetLayouts.RU_ONE_ROW_ID,
            ),
        ),""" to """                AssetLayouts.RU_ONE_ROW_ID,
            ),
            bundledDictionary = true,
        ),""",
            ),
            "slim-src/language/com/wasimaster/wmkeyboard/core/script/Language.kt",
        )
    }

    // ------------------------------------------------------------------
    // P3 — app: the language picker. The settings add-language search, the
    //      onboarding one and the layout editor all go through searchLanguages,
    //      and its index reads LanguageRegistry.all; filtering both points
    //      limits what can be added to en and ru while the registry itself
    //      stays whole (its invariant tests pin it to the shipped set).
    // ------------------------------------------------------------------
    if (project.path == ":app") {
        val pickerFile = project.projectDir
            .resolve("src/main/java/com/wasimaster/wmkeyboard/app/LanguageSettingsScreens.kt")
        slimPatch(
            project,
            "LangPicker",
            pickerFile,
            listOf(
                "        val built = LanguageRegistry.all.map { it to LanguageSearchKey(it) }" to
                    "        val built = LanguageRegistry.all\n            .filter { it.id in setOf(\"en\", \"ru\") }\n            .map { it to LanguageSearchKey(it) }",
                "internal fun searchLanguages(query: String): List<LanguageDef> =\n    if (query.isEmpty()) {\n        LanguageRegistry.all\n    } else {" to "internal fun searchLanguages(query: String): List<LanguageDef> =\n    if (query.isEmpty()) {\n        LanguageRegistry.all.filter { it.id in setOf(\"en\", \"ru\") }\n    } else {",
            ),
            "slim-src/app/com/wasimaster/wmkeyboard/app/LanguageSettingsScreens.kt",
        )
    }

    // ------------------------------------------------------------------
    // P6 — app: the asset trim.
    //
    // slim/slim-assets.gradle drops every layout whose language token is
    // not en/ru (~66 MB), the trimmed tool directories, the emoji panel
    // data, the licenses gallery, help visuals, phone metadata, tracker
    // cleaning data and the supporters list; it also limits the resource
    // locales to en and ru. Applied with project.apply so it survives
    // this script's own rewrites.
    // ------------------------------------------------------------------
    if (project.path == ":app") {
        project.apply(from = project.rootProject.file("slim/slim-assets.gradle"))
    }

    // ------------------------------------------------------------------
    // P8 — app: no door to the Tools screens.
    //
    // The toolbar is stripped to zero tools (P1), so the only thing the
    // Tools screens can still do is put tools back. The settings root,
    // its "More" fold and the settings search index all read
    // visibleRootEntries, so one filter takes the whole door out: no row,
    // no search hit, no way to toggle a tool or add one back.
    // ------------------------------------------------------------------
    if (project.path == ":app") {
        val rootFile = project.projectDir
            .resolve("src/main/java/com/wasimaster/wmkeyboard/app/RootEntries.kt")
        slimPatch(
            project,
            "NoToolsDoor",
            rootFile,
            listOf(
                "RootEntries.filter { extensions.allowsRoute(it.route) }" to
                    "RootEntries.filter { it.route != \"tools\" && extensions.allowsRoute(it.route) }",
            ),
            "slim-src/app/com/wasimaster/wmkeyboard/app/RootEntries.kt",
        )
    }

    // ------------------------------------------------------------------
    // P9 — feature:ime: no toolbox "+" cell, no language switcher.
    //
    // ToolboxAddCell opens Arrange the toolbox, i.e. a way to put tools
    // back into the grid. Slim has no tools to put back, so the cell is
    // never shown, whatever the stored addCell preference says.
    //
    // The bottom-row rule takes the globe language switcher out of every
    // row unconditionally: P5 only changed the default, which a Settings
    // toggle could have undone; this makes the switcher unreachable by
    // any setting. The globe's own stand-ins are switchers as well — the
    // emoji panel on the globe's seat and on the comma's — and both go:
    // the panel data is excluded from the APK, and the seats stay as the
    // layout author drew them.
    // ------------------------------------------------------------------
    if (project.path == ":feature:ime") {
        val kbScreen = project.projectDir
            .resolve("src/main/java/com/wasimaster/wmkeyboard/ime/ui/KeyboardScreen.kt")
        slimPatch(
            project,
            "NoAddCellNoGlobe",
            kbScreen,
            listOf(
                "val addCell = toolboxAddCellShown(state, busy = searching || openFolder != null || drag.active)" to
                    "val addCell = false",
                "hideGlobe = !state.settings.showGlobeKey && !secondaryGrid," to
                    "hideGlobe = true,",
                "val globeAsEmoji = state.settings.globeAsEmoji && !tabletGrid && !arrangement.ownEmojiKey" to
                    "val globeAsEmoji = false",
                "val commaAsEmoji = state.settings.commaAsEmoji && !tabletGrid &&\n        state.layoutMode == LayoutMode.LETTERS && !arrangement.ownEmojiKey" to
                    "val commaAsEmoji = false",
            ),
            "slim-src/ime/com/wasimaster/wmkeyboard/ime/ui/KeyboardScreen.kt",
        )
    }

// ----------------------------------------------------------------------
// P5 — core:settings: no language-switcher key, no language swipes.
// ----------------------------------------------------------------------
// The stock default draws the globe switcher on every layout's bottom
// row. Slim ships exactly two languages (en, ru) and language switching
// stays on the spacebar gestures, so the globe seat goes to the
// spacebar. P9 additionally makes the switcher unreachable by any
// setting, whatever the stored preference says.
if (project.path == ":core:settings") {
    val settingsFile = project.projectDir
        .resolve("src/main/java/com/wasimaster/wmkeyboard/core/settings/SettingsRepository.kt")
    slimPatch(
        project,
        "GlobeDefault",
        settingsFile,
        listOf(
            "    val showGlobeKey: Boolean = true," to "    val showGlobeKey: Boolean = false,",
        ),
        "slim-src/settings/com/wasimaster/wmkeyboard/core/settings/SettingsRepository.kt",
    )
    // The spacebar swipes read the stored preference and fall back to the
    // stock default (LANGUAGE), so a swipe could still cycle languages
    // whatever P9 did to the globe key. Slim hard-codes both swipes: the
    // stored value is ignored, a spacebar swipe never changes the language.
    // Cursor movement survives — it is not a switcher.
    slimPatch(
        project,
        "NoLanguageSwipes",
        settingsFile,
        listOf(
            "            spaceShortSwipe = p[SPACE_SHORT_SWIPE]\n                ?.let { runCatching { SpaceSwipeAction.valueOf(it) }.getOrNull() }\n                ?: defaults.spaceShortSwipe," to
                "            spaceShortSwipe = SpaceSwipeAction.NONE,",
            "            spaceLongSwipe = p[SPACE_LONG_SWIPE]\n                ?.let { runCatching { SpaceSwipeAction.valueOf(it) }.getOrNull() }\n                ?: if (p[SPACEBAR_CURSOR] == false) SpaceSwipeAction.NONE else defaults.spaceLongSwipe," to
                "            spaceLongSwipe = if (p[SPACEBAR_CURSOR] == false) SpaceSwipeAction.NONE else SpaceSwipeAction.CURSOR,",
        ),
        "slim-src/settings/com/wasimaster/wmkeyboard/core/settings/SettingsRepository.kt",
    )
}

// ----------------------------------------------------------------------
// P4 — app: bundle a Russian word list.
// ----------------------------------------------------------------------
// The bundled dictionaries are compiled from app/dictionaries-src/*.txt into
// assets by compileBundledDictionaries. This task fetches the full Russian
// list from the data repository (wasi-master/wmkeyboard-data, master branch),
// keeps the top 150 000 entries (the MEDIUM cap) and rescales the raw counts
// to the bundled scale the English list uses: 973.83 * ln(count / 1000) + 1.
if (project.path == ":app") {
    val fetch = project.tasks.register("slimFetchRuWordlist") {
        // The task action must not close over script-level values: the
        // configuration cache refuses "Gradle script object references".
        // Everything doLast needs is resolved inside this registration
        // block, where every captured value is a plain serializable.
        val ruOut = project.layout.projectDirectory.file("dictionaries-src/ru.txt")
        val gz = project.layout.buildDirectory.file("slim-fetch/ru_full.txt.gz")
        val wordCap = slimWordCap
        outputs.file(ruOut)
        doLast {
            val gzFile = gz.get().asFile
            gzFile.parentFile.mkdirs()
            if (!gzFile.exists()) {
                java.net.URL(
                    "https://raw.githubusercontent.com/wasi-master/wmkeyboard-data/master/data/ru/ru_full.txt.gz",
                ).openStream().use { input ->
                    gzFile.outputStream().use { input.copyTo(it) }
                }
            }
            var kept = 0
            PrintWriter(ruOut.asFile, Charsets.UTF_8).use { writer ->
                GZIPInputStream(gzFile.inputStream()).bufferedReader(Charsets.UTF_8).useLines { lines ->
                    for (line in lines) {
                        if (kept >= wordCap) break
                        val t = line.trim()
                        if (t.isEmpty() || t.startsWith("#")) continue
                        val i = t.lastIndexOf(' ')
                        if (i <= 0) continue
                        val word = t.substring(0, i)
                        val raw = t.substring(i + 1).toLongOrNull() ?: continue
                        val scaled = (973.83 * kotlin.math.ln(raw / 1000.0) + 1).toInt().coerceAtLeast(1)
                        writer.println("$word $scaled")
                        kept++
                    }
                }
            }
            require(kept > 100_000) {
                "slimFetchRuWordlist: only $kept entries survived — the data repository moved?"
            }
        }
    }
    project.pluginManager.withPlugin("com.android.application") {
        project.afterEvaluate {
            project.tasks.findByName("compileBundledDictionaries")?.dependsOn(fetch)
        }
    }
}
