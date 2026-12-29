package com.wasimaster.wmkeyboard.docshots

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.provider.Settings
import android.view.View
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.view.drawToBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.findViewTreeLifecycleOwner
import com.wasimaster.wmkeyboard.app.EggPrefs
import com.wasimaster.wmkeyboard.app.FeedbackForm
import com.wasimaster.wmkeyboard.app.FeedbackRequest
import com.wasimaster.wmkeyboard.app.LauncherName
import com.wasimaster.wmkeyboard.app.SettingsDoors
import com.wasimaster.wmkeyboard.core.prediction.CorrectionMemory
import com.wasimaster.wmkeyboard.core.settings.LEARNED_CORRECTIONS_FILE
import com.wasimaster.wmkeyboard.core.settings.SettingsDepth
import com.wasimaster.wmkeyboard.core.shell.ShellFeatures
import com.wasimaster.wmkeyboard.core.tools.TypingStats
import com.wasimaster.wmkeyboard.core.tools.TypingStatsMath
import java.io.File
import java.util.TimeZone
import org.json.JSONObject

// ---------------------------------------------------------------- Privacy and About

/** Shizuku and root allowed to be used, or not. */
internal suspend fun Seed.restShell(on: Boolean) {
    repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    ShellFeatures.setEnabled(context, on)
}

/** Presses the "Off" that stands beside "No analytics": other rows have an Off of their own. */
internal fun Steps.restPickOff() {
    rule.onAllNodes(hasText("Off") and hasAnySibling(hasText("No analytics"))).onFirst().performClick()
    settle()
}

/** The view the settings app is drawn in. */
private fun Steps.restView(): View = (rule.onRoot().fetchSemanticsNode().root as ViewRootForTest).view

/** Closes the feedback form along with the app: what is pending outlives a test. */
private fun Steps.restForgetFeedback() {
    restView().findViewTreeLifecycleOwner()?.lifecycle?.addObserver(
        LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_DESTROY) FeedbackForm.pending.value = null
        },
    )
}

/** The feedback form over the page on screen, with a picture of that page attached. */
private fun Steps.restFeedbackOverPage() {
    restForgetFeedback()
    val view = restView().rootView
    val file = File(view.context.cacheDir, "feedback/screenshot.png")
    file.parentFile?.mkdirs()
    file.outputStream().use { view.drawToBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    FeedbackForm.pending.value = FeedbackRequest(file)
    settle()
}

/** An update that brought two rows, the first of them hidden while its switch is off. */
private suspend fun Seed.restNewSettings(skipHidden: Boolean) {
    repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    repo.setNeuralContext(false)
    val rows = setOf(
        "typing/corrections#typing_lm_strength_title",
        "typing/corrections#typing_context_revision_title",
    )
    val version = PackageInfoCompat.getLongVersionCode(context.packageManager.getPackageInfo(context.packageName, 0))
    context.getSharedPreferences("new_settings", Context.MODE_PRIVATE).edit()
        .putLong("version_code", version)
        .putStringSet("fresh", rows)
        .putStringSet("last_added", rows)
        .putBoolean("bar_open", true)
        .putBoolean("skip_hidden", skipHidden)
        .commit()
}

private fun Seed.restLauncherName(short: Boolean) {
    context.packageManager.setComponentEnabledSetting(
        ComponentName(context, LauncherName.SHORT_ALIAS),
        if (short) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,
        PackageManager.DONT_KILL_APP,
    )
}

internal val REST_ABOUT: List<HelpScreen> = listOf(
    screenStill("about_feedback_title", "about", seed = { FeedbackForm.pending.value = null }) {
        restForgetFeedback()
        tap("Send feedback")
    },
    screenStill("feedback_shake_title", "typing", seed = { FeedbackForm.pending.value = null }) { restFeedbackOverPage() },
    screenStill("feedback_screenshot_title", "appearance", seed = { FeedbackForm.pending.value = null }) { restFeedbackOverPage() },
    screenStill("about_notes_after_update_title", "about") { tap("What's new") },
    restPair(
        "new_settings_skip_hidden_title", "typing",
        off = { restNewSettings(skipHidden = false) },
        on = { restNewSettings(skipHidden = true) },
        crop = HelpCrop.SCREEN,
        offSteps = { tap("Show me") },
    ),
    screenToggle(
        "settings_also_under_title", "home",
        base = { SettingsDoors.record("emoji/panel#Emoji panel", listOf("Home", "Layout & size", "Key layouts")) },
        steps = { tap("Emoji"); tap("Emoji panel") },
    ) { setAlsoUnderLine(it) },
    restPair(
        "about_launcher_name_title", "home",
        off = { restLauncherName(short = false) },
        on = { restLauncherName(short = true) },
    ),
    screenStill("about_section_bundled_title", "licenses") { tap("JSch") },
    screenStill("about_section_data_packs_title", "licenses") { tap("Firefox Translations models") },
)

// ---------------------------------------------------------------- Statistics

private const val REST_QWERTY = "builtin_qwerty"

private fun restToday() = TypingStatsMath.localEpochDay(System.currentTimeMillis(), TimeZone.getDefault())

/** The last [count] days for which [typed] says so, as the counts are stored. */
private fun restDays(count: Int, typed: (Int) -> Boolean = { true }): Map<String, Any> =
    (0 until count).filter(typed).associate { back ->
        val chars = 1_800 + back * 37 % 11 * 240
        (restToday() - back).toString() to mapOf(
            "chars" to chars,
            "words" to chars / 5,
            "backspaces" to chars / 12,
            "activeMs" to chars * 190,
        )
    }

/** Keystrokes for each hour of a day, [busy] hours holding most of them. */
private fun restHours(busy: Set<Int>): List<Int> = (0 until 24).map { hour ->
    when {
        hour in busy -> 1_400
        hour in 1..6 -> 0
        else -> 160
    }
}

/** Keystrokes for each hour of a week from Monday, [heavy] days holding most of them. */
private fun restWeek(heavy: Set<Int>, busy: Set<Int> = (9..21).toSet()): List<Int> = (0 until 7).flatMap { day ->
    restHours(busy).map { if (day in heavy) it else it / 24 }
}

private val REST_WEEKDAYS = setOf(0, 1, 2, 3, 4)
private val REST_WEEKEND = setOf(5, 6)

/** A few months of everyday typing, before a frame changes the part it is about. */
private fun restCounts(): Map<String, Any> = mapOf(
    "days" to restDays(20),
    "totalChars" to 214_000,
    "totalWords" to 42_800,
    "totalBackspaces" to 17_000,
    "totalActiveMs" to 40_600_000L,
    "hourHistogram" to restHours((9..21).toSet()),
    "weekHourHistogram" to restWeek(REST_WEEKDAYS),
    "keystrokesSaved" to 31_000,
    "wordsPredicted" to 5_200,
    "wordsCompleted" to 8_400,
    "wordLetters" to 188_000,
    "peakBurstWpm" to 61.0,
    "autocorrects" to 1_300,
    "autocorrectsKept" to 1_180,
    "autocorrectsUndone" to 90,
    "offersTaken" to 64,
    "handFixes" to 410,
    "bestCleanRun" to 88,
)

private fun restWriteCounts(file: File, counts: Map<String, Any>) {
    file.delete()
    file.parentFile?.mkdirs()
    file.writeText(JSONObject(counts).toString())
}

/** This device's statistics: [restCounts] with [changes] over them. */
private suspend fun Seed.restStats(changes: Map<String, Any>) {
    repo.setTypingStatsEnabled(true)
    restWriteCounts(File(context.filesDir, TypingStats.FILE_PATH), restCounts() + changes)
}

/** Slips and fixes the keyboard has learned from. */
private fun Seed.restSlips() {
    val file = File(context.filesDir, LEARNED_CORRECTIONS_FILE)
    file.delete()
    file.parentFile?.mkdirs()
    val memory = CorrectionMemory(file)
    val slips = listOf(
        CorrectionMemory.Habit(CorrectionMemory.HabitKind.SUBSTITUTION, 'r', 'e', 12),
        CorrectionMemory.Habit(CorrectionMemory.HabitKind.SPACE_SLIP, 'b', null, 7),
        CorrectionMemory.Habit(CorrectionMemory.HabitKind.MISSING, null, 't', 4),
    )
    for (slip in slips) memory.setHabit(REST_QWERTY, slip.key, slip.count)
    memory.setPair("tomorow", "tomorrow", 5)
    memory.save()
}

/** The tap map of a QWERTY board whose taps land [dx], [dy] key widths off the middle of the keys. */
private fun restHeatmap(dx: Double, dy: Double): Map<String, Any> {
    val keys = listOf("qwertyuiop" to 0.0, "asdfghjkl" to 0.5, "zxcvbnm" to 1.5).flatMapIndexed { row, (letters, start) ->
        letters.mapIndexed { i, letter -> Triple(letter, start + i + 0.5, row + 0.5) }
    }
    // Common letters are tapped more, and every key a little to each side of where it is aimed at.
    val cells = HashMap<String, Int>()
    var taps = 0
    for ((letter, x, y) in keys) {
        val weight = 26 - "etaoinsrhldcumfpgwybvkxjqz".indexOf(letter)
        for (stepY in -1..1) for (stepX in -1..1) {
            val column = ((x + dx + stepX * 0.25) / 0.25).toInt().coerceAtLeast(0)
            val line = ((y + dy + stepY * 0.25) / 0.25).toInt().coerceAtLeast(0)
            val count = weight * (if (stepX == 0 && stepY == 0) 6 else 2)
            cells.merge((line * 512 + column).toString(), count, Int::plus)
            taps += count
        }
    }
    val board = mapOf(
        "name" to "QWERTY",
        "taps" to taps,
        "cells" to cells,
        "keys" to keys.map { (letter, x, y) -> mapOf("label" to letter.toString(), "x" to x, "y" to y) },
    )
    return mapOf(REST_QWERTY to board)
}

/** Brings the section headed [header] up and cuts to it, down to each of [last]. */
private fun Steps.restSection(header: String, vararg last: String) {
    scrollTo(header)
    ring(header)
    for (text in last) ring(text, substring = true)
}

/** The section headed [header] for two people whose counts differ in [left] and [right]. */
private fun restStatsPair(
    key: String,
    header: String,
    left: Pair<String, Map<String, Any>>,
    right: Pair<String, Map<String, Any>>,
    leftLast: List<String>,
    rightLast: List<String> = leftLast,
) = restPair(
    key, "statistics",
    off = { restStats(left.second) },
    on = { restStats(right.second) },
    labels = left.first to right.first,
    crop = HelpCrop.ROWS,
    offSteps = { restSection(header, *leftLast.toTypedArray()) },
    onSteps = { restSection(header, *rightLast.toTypedArray()) },
)

private suspend fun Seed.restGame(score: Int, level: Int, rounds: Int, minutes: Int, keys: Long, words: Int) {
    restStats(emptyMap())
    EggPrefs(context).apply {
        gameFound = true
        gameHighScore = score
        gameBestLevel = level
        gameRounds = rounds
        gamePlayMs = minutes * 60_000L
        gameKeysCaught = keys
        gameWordsSpelled = words
    }
}

/** This phone's counts and a tablet's, which sync brought. */
private suspend fun Seed.restTwoDevices() {
    restStats(emptyMap())
    Settings.Global.putString(context.contentResolver, "device_name", "Pixel 9")
    val tablet = restCounts() + mapOf(
        "days" to restDays(9),
        "totalChars" to 21_000,
        "totalWords" to 4_200,
        "wordsPredicted" to 300,
        "wordsCompleted" to 500,
        "keystrokesSaved" to 1_900,
        "deviceName" to "Pixel tablet",
    )
    restWriteCounts(File(context.filesDir, TypingStats.DEVICES_FILE_PATH), mapOf("0f1e2d3c4b5a69788796a5b4c3d2e1f0" to tablet))
}

internal val REST_STATISTICS: List<HelpScreen> = listOf(
    screenToggle(
        "statistics_toggle_title", "statistics",
        base = { restStats(emptyMap()) },
        steps = { ring("Your level") },
        crop = HelpCrop.ROWS,
        setting = "statistics_toggle_title",
    ) { setTypingStatsEnabled(it) },
    restStatsPair(
        "statistics_level_section", "Your level",
        "=First week" to mapOf(
            "days" to restDays(5), "totalChars" to 3_100, "totalWords" to 610, "totalActiveMs" to 700_000L,
            "keystrokesSaved" to 200, "wordsPredicted" to 30, "wordsCompleted" to 60,
        ),
        "=After a year" to mapOf("totalChars" to 1_450_000, "totalWords" to 290_000, "keystrokesSaved" to 240_000),
        leftLast = listOf("XP to level"),
    ),
    restStatsPair(
        "statistics_streak_section", "Streaks",
        "=Every day" to mapOf("days" to restDays(182)),
        "=Now and then" to mapOf("days" to restDays(182) { it % 7 < 2 || it % 11 == 0 }),
        leftLast = listOf("Days with typing in the last 26 weeks"),
    ),
    restStatsPair(
        "statistics_typos_section", "Typos",
        "=Few typos" to mapOf("autocorrects" to 420, "autocorrectsKept" to 410, "autocorrectsUndone" to 8, "handFixes" to 90),
        "=Many typos" to mapOf("autocorrects" to 5_600, "autocorrectsKept" to 3_300, "autocorrectsUndone" to 2_100, "handFixes" to 2_400),
        leftLast = listOf("Fixes you accepted"),
    ),
    screenStill("statistics_slips_section", "statistics", seed = { restStats(emptyMap()); restSlips() }, crop = HelpCrop.ROWS) {
        restSection("Your signature slips", "All learned corrections")
    },
    restStatsPair(
        "statistics_heatmap_section", "Where you tap",
        "=On the keys" to mapOf("heatmaps" to restHeatmap(0.0, 0.0)),
        "=Low and to the right" to mapOf("heatmaps" to restHeatmap(0.35, 0.3)),
        leftLast = listOf("taps on this layout"),
    ),
    restStatsPair(
        "statistics_sources_section", "Where your words come from",
        "=Mostly tapping" to emptyMap(),
        "=Gliding and voice" to mapOf(
            "glideWords" to 24_000, "glideDistanceMm" to 1_900_000.0, "wordsPredicted" to 2_100, "wordsCompleted" to 1_200,
            "voiceWords" to 11_000, "voicePhrases" to 900, "voiceMs" to 4_900_000L,
        ),
        leftLast = listOf("Completed"),
        rightLast = listOf("Spoken"),
    ),
    restStatsPair(
        "statistics_persona_section", "Who you are when you type",
        "=One typist" to mapOf(
            "hourHistogram" to restHours(setOf(22, 23, 0, 1)),
            "weekHourHistogram" to restWeek(REST_WEEKEND, busy = setOf(22, 23, 0, 1)),
            "totalBackspaces" to 39_000,
            "punctuation" to mapOf("!" to 900, "." to 210, "?" to 80, "," to 300),
        ),
        "=Another" to mapOf(
            "hourHistogram" to restHours(setOf(5, 6, 7, 8)),
            "weekHourHistogram" to restWeek(REST_WEEKDAYS, busy = setOf(5, 6, 7, 8)),
            "totalBackspaces" to 6_400,
            "punctuation" to mapOf("." to 1_400, "?" to 40, "!" to 20, "," to 700),
        ),
        leftLast = listOf("Most of your sentences end in !"),
        rightLast = listOf("Nine in ten of your sentences"),
    ),
    restStatsPair(
        "statistics_punctuation_section", "Punctuation",
        "=Calm" to mapOf("punctuation" to mapOf("." to 1_400, "," to 900, "?" to 120, "!" to 30), "shoutedWords" to 12),
        "=Excited" to mapOf("punctuation" to mapOf("!" to 1_300, "?" to 420, "." to 240, "," to 160), "shoutedWords" to 1_900),
        leftLast = listOf("Words shouted"),
    ),
    restStatsPair(
        "statistics_languages_section", "Languages",
        "=One language" to mapOf("wordsByLanguage" to mapOf("en" to 42_800)),
        "=Three languages" to mapOf("wordsByLanguage" to mapOf("en" to 29_700, "es" to 12_288, "fr" to 812)),
        leftLast = listOf("You have typed in"),
        rightLast = listOf("You have typed in", "812 ·"),
    ),
    restPair(
        "statistics_voice_section", "statistics",
        off = { restStats(mapOf("voiceWords" to 640, "voicePhrases" to 48, "voiceMs" to 420_000L)) },
        on = { restStats(mapOf("voiceWords" to 18_400, "voicePhrases" to 1_260, "voiceMs" to 7_200_000L)) },
        labels = "=First tries" to "=Daily dictation",
        crop = HelpCrop.ROWS,
        offSteps = {
            scrollTo("Words spoken")
            // An achievement further up has the same name as the section.
            ringNode { onAllNodesWithText("Voice typing").onLast() }
            ring("Words spoken")
            ring("Speaking speed")
        },
    ),
    restStatsPair(
        "statistics_punch_section", "Your week",
        "=Weekdays" to mapOf("weekHourHistogram" to restWeek(REST_WEEKDAYS)),
        "=Weekend evenings" to mapOf("weekHourHistogram" to restWeek(REST_WEEKEND, busy = (18..23).toSet())),
        leftLast = listOf("Busiest day"),
    ),
    restPair(
        "egg_game_title", "statistics",
        off = { restGame(score = 180, level = 2, rounds = 1, minutes = 1, keys = 34, words = 3) },
        on = { restGame(score = 4_260, level = 11, rounds = 27, minutes = 38, keys = 2_910, words = 214) },
        labels = "=First round" to "=After a week",
        crop = HelpCrop.ROWS,
        offSteps = { restSection("Keycap catcher", "Play again") },
    ),
    restPair(
        "statistics_devices_section", "statistics",
        off = { restTwoDevices() },
        on = { restTwoDevices() },
        labels = "statistics_devices_all" to "=One device",
        crop = HelpCrop.ROWS,
        offSteps = { restSection("Devices", "XP to level") },
        onSteps = { tap("Pixel tablet"); restSection("Devices", "XP to level") },
    ),
)
