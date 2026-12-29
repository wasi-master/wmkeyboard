package com.wasimaster.wmkeyboard.docshots

import android.app.Activity
import android.app.Application
import android.app.KeyguardManager
import android.content.Context
import android.os.Bundle
import android.view.KeyEvent
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import com.wasimaster.wmkeyboard.core.clock.Alarm
import com.wasimaster.wmkeyboard.core.clock.ClockData
import com.wasimaster.wmkeyboard.core.clock.ClockStore
import com.wasimaster.wmkeyboard.core.clock.Countdown
import com.wasimaster.wmkeyboard.core.clock.RunningTimer
import com.wasimaster.wmkeyboard.core.icons.IconLibrary
import com.wasimaster.wmkeyboard.core.icons.IconOverrides
import com.wasimaster.wmkeyboard.core.icons.IconPackStore
import com.wasimaster.wmkeyboard.core.icons.LibraryAddResult
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.plugins.PluginManifest
import com.wasimaster.wmkeyboard.core.plugins.PluginManifestCodec
import com.wasimaster.wmkeyboard.core.plugins.PluginStore
import com.wasimaster.wmkeyboard.core.plugins.PluginToolSpec
import com.wasimaster.wmkeyboard.core.settings.BoardMotion
import com.wasimaster.wmkeyboard.core.settings.KeyPopupMotion
import com.wasimaster.wmkeyboard.core.settings.PanelMotionStyle
import com.wasimaster.wmkeyboard.core.settings.RotationSourceKind
import com.wasimaster.wmkeyboard.core.settings.SelectionMacroPlacement
import com.wasimaster.wmkeyboard.core.settings.SuggestionMotion
import com.wasimaster.wmkeyboard.core.settings.ToolHoldAction
import com.wasimaster.wmkeyboard.core.settings.ToolKey
import com.wasimaster.wmkeyboard.core.settings.ToolbarColumn
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.core.settings.ToolboxSort
import com.wasimaster.wmkeyboard.core.settings.TopBarButton
import com.wasimaster.wmkeyboard.core.theme.FontAxesSpec
import com.wasimaster.wmkeyboard.core.theme.KeyLightingSpec
import com.wasimaster.wmkeyboard.core.theme.KeyPressMotion
import com.wasimaster.wmkeyboard.core.theme.reseeded
import com.wasimaster.wmkeyboard.core.todo.TodoStore
import com.wasimaster.wmkeyboard.ime.PanelMode
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowSettings
import java.io.File
import java.util.Calendar

// ---------------------------------------------------------------- state behind the pictures

private const val LOOKS_MINUTE = 60_000L

/**
 * Hands the clock tool [data]. The store is one per process, so it is emptied
 * again once the host's screen closes: the next picture must not find an alarm
 * about to ring.
 */
private fun Seed.looksClock(data: ClockData) {
    ClockStore.get(context).replace(data)
    val app = context.applicationContext as Application
    app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityStarted(activity: Activity) = Unit
        override fun onActivityResumed(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivityStopped(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) {
            ClockStore.get(activity).replace(ClockData())
        }
    })
}

/** An alarm that rings [minutes] from now. */
private fun looksAlarmIn(minutes: Int): ClockData {
    val at = Calendar.getInstance().apply { add(Calendar.MINUTE, minutes) }
    return ClockData(
        alarms = listOf(
            Alarm(id = 1, hour = at.get(Calendar.HOUR_OF_DAY), minute = at.get(Calendar.MINUTE), label = "Leave for work"),
        ),
        lastId = 1,
    )
}

private fun looksClockShot(data: () -> ClockData) =
    KbShot("", seed = { looksClock(data()) }, steps = { pause(1200); settle() })

/** One task, an hour late. */
private fun Seed.looksTodo() {
    val file = File(context.filesDir, TodoStore.FILE_PATH)
    file.delete()
    file.parentFile?.mkdirs()
    val store = TodoStore(file)
    store.add("Water the plants", due = System.currentTimeMillis() - 60 * LOOKS_MINUTE)
    store.save()
}

private fun looksTools(vararg tools: ToolbarTool): List<ToolKey> = tools.map { ToolKey.Builtin(it) }

/** The tools left in a toolbox somebody has tidied. */
private val looksKept = setOf(
    ToolbarTool.CLIPBOARD,
    ToolbarTool.NOTES,
    ToolbarTool.CALCULATOR,
    ToolbarTool.CALENDAR,
    ToolbarTool.CLOCK,
    ToolbarTool.TODO,
    ToolbarTool.SETTINGS,
)

private suspend fun Seed.looksTidyToolbox() {
    for (tool in ToolbarTool.entries) {
        if (tool !in looksKept) repo.setToolHiddenInToolbox(ToolKey.Builtin(tool), true)
    }
}

private val looksToolbox = typed { panel(PanelMode.TOOLBOX) }

private const val LOOKS_HEART =
    "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 24 24\"><path fill=\"#FF5C8A\" d=\"M12 21 " +
        "C5 15 2 11.5 2 7.8 C2 5 4.2 3 7 3 C9 3 11 4.2 12 6 C13 4.2 15 3 17 3 C19.8 3 22 5 22 7.8 C22 11.5 19 15 12 21 Z\"/></svg>"

private const val LOOKS_DROP =
    "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 24 24\"><path fill=\"#4FC3F7\" d=\"M12 2 " +
        "C16 7 19 11 19 15 C19 19 16 22 12 22 C8 22 5 19 5 15 C5 11 8 7 12 2 Z\"/></svg>"

/** Puts two pictures of the user's own on the shift and delete keys. */
private suspend fun Seed.looksOwnIcons() {
    IconLibrary.attach(context)
    val library = IconLibrary.get(context)
    val slots = listOf("key.shift" to LOOKS_HEART, "key.backspace" to LOOKS_DROP, "key.enter" to LOOKS_HEART)
    for ((slot, svg) in slots) {
        val added = library.add(svg.toByteArray(), slot) as? LibraryAddResult.Added ?: continue
        repo.setIconOverride(slot, IconOverrides.librarySource(added.icon.id))
    }
}

/** Installs a small icon pack and picks it. */
private suspend fun Seed.looksIconPack() {
    IconPackStore.attach(context)
    val store = IconPackStore.get(context)
    val pack = store.createPack("Drops", id = "help_drops") ?: store.pack("help_drops") ?: return
    val slots = listOf("key.shift", "key.backspace", "key.enter", "key.emoji", "chrome.toolbox")
    for (slot in slots) store.setIcon(pack.id, slot, LOOKS_DROP)
    repo.setIconPack(pack.id)
}

/** Installs a plugin that is a tool, and pins it to the toolbar beside two others. */
private suspend fun Seed.looksPluginTool() {
    PluginStore.attach(context)
    val store = PluginStore.get(context)
    store.setSubsystemEnabled(true)
    store.adopt(
        PluginManifest(
            format = PluginManifestCodec.FORMAT,
            id = "com.example.recipes",
            name = "Recipes",
            pluginVersion = "1.0",
            author = "Example",
            tool = PluginToolSpec(icon = "kitchen", tile = true),
        ),
        script = "import wm\n",
    )
    repo.setToolbarTools(listOf(ToolKey.Plugin("com.example.recipes")) + looksTools(ToolbarTool.CLIPBOARD, ToolbarTool.NOTES))
    repo.setToolbarLabels(true)
}

// ---------------------------------------------------------------- floating boxes

/** The calculator out in its box over the app. */
private val looksBox = typed {
    service.openFloatingApplet(ToolbarTool.CALCULATOR)
    settle()
}.seededWith { ShadowSettings.setCanDrawOverlays(true) }

// ---------------------------------------------------------------- moving pictures

/** [millis] of the keyboard at 25 frames a second. */
private fun KbSteps.looksFilm(millis: Long) {
    var left = millis
    while (left > 0) {
        hold(40L)
        left -= 40
    }
}

/** [KbSteps.select] without its wait, for a clip of what the selection sets off. */
private fun KbSteps.looksSelect(text: String) {
    val ic = requireNotNull(service.currentInputConnection) { "no field focused" }
    val before = ic.getTextBeforeCursor(4000, 0)?.toString().orEmpty()
    val after = ic.getTextAfterCursor(4000, 0)?.toString().orEmpty()
    val start = (before + after).indexOf(text)
    require(start >= 0) { "\"$text\" is not in the field" }
    ic.setSelection(start, start + text.length)
    service.onUpdateSelection(before.length, before.length, start, start + text.length, -1, -1)
}

/** The keyboard opening once more: up since the shot began, its window never tells it that it arrived. */
private fun looksArrive() {
    val type = Class.forName("com.wasimaster.wmkeyboard.ime.ui.KeyboardArrivals")
    val arrivals = type.getDeclaredField("INSTANCE").apply { isAccessible = true }.get(null)
    type.getDeclaredMethod("arrived").apply { isAccessible = true }.invoke(arrivals)
}

private val looksSymbols = Key(label = "?123", action = KeyAction.Symbols)
private val looksLetters = Key(label = "ABC", action = KeyAction.Letters)

/** The words of the strip changing twice. */
private val looksWords = typed {
    type("he")
    pause(1500)
    record {
        service.onKey(Key(label = "l"))
        looksFilm(1000)
        service.onKey(Key(label = "p"))
        looksFilm(1000)
    }
}

/** The toolbox opening, staying a moment and closing. */
private val looksPanelTrip = typed {
    record {
        looksFilm(200)
        service.onPanelChange(PanelMode.TOOLBOX)
        looksFilm(1100)
        service.onPanelChange(PanelMode.NONE)
        looksFilm(800)
    }
}

private fun looksPress(motion: KeyPressMotion) = typed { press("g", 160) }.seededWith {
    repo.setKeyPopup(false)
    repo.updateAnimations { it.copy(keyPress = motion, keyPressStrength = 1f) }
}

private fun looksLit(effects: Boolean, reduced: Boolean): suspend Seed.() -> Unit = {
    looksPut(looksTheme.copy(keyLighting = KeyLightingSpec(pattern = "STEADY", intensity = 1f, sizeDp = 12f, hueSpanDeg = 240f)))
    repo.setThemeEffectsWithReduceMotion(effects)
    repo.setReduceMotion(reduced)
}

// ---------------------------------------------------------------- the entries

/** Backgrounds that change by themselves, and the icons. */
private fun looksPhotosAndIcons(): List<HelpShot> = listOf(
    gallery(
        "photo_rotation_on_title",
        "=1" to looksScene(scene = 0),
        "=2" to looksScene(scene = 1),
        "=3" to looksScene(scene = 2),
    ),
    looksPair(
        "photo_rotation_seed_palette_title",
        off = looksScene(scene = 1),
        on = looksScene(scene = 1) { reseeded(0xFF2F7D4F, true) },
    ),
    looksPair(
        "photo_rotation_readability_title",
        off = looksScene(scene = 3) { copy(keyBackground = 0x14FFFFFF, modifierKeyBackground = 0x14FFFFFF) },
        on = looksScene(scene = 3) {
            copy(keyBackground = 0x14FFFFFF, modifierKeyBackground = 0x14FFFFFF, boardBackground = 0x99101114)
        },
    ),
    looksPair(
        "photo_rotation_key_opacity_title",
        off = looksScene { copy(keyBackground = 0x33303338, modifierKeyBackground = 0x33222428) },
        on = looksScene { copy(keyBackground = 0xFF303338, modifierKeyBackground = 0xFF222428) },
        labels = "=20%" to "=100%",
    ),
    looksPair(
        "photo_applied_title",
        off = looksWear(looksTheme),
        on = looksScene(scene = 1),
        labels = "common_default" to "common_custom",
    ),
    looksPair(
        "plugins_icons_library_title",
        off = KbShot(""),
        on = KbShot("", seed = { looksOwnIcons() }),
        labels = "common_default" to "common_custom",
    ),
    looksPair(
        "plugins_icons_pack_title",
        off = KbShot(""),
        on = KbShot("", seed = { looksIconPack() }),
        labels = "common_default" to "common_custom",
    ),
    looksPair(
        "fonts_pick_group_title",
        off = KbShot(""),
        on = KbShot("", seed = { repo.setKeyFontId(looksFont("SpaceGrotesk", "Space Grotesk")) }),
        labels = "common_default" to "=Space Grotesk",
    ),
    gallery(
        "fonts_axes_title",
        "=200" to looksWeight(200f),
        "=500" to looksWeight(500f),
        "=800" to looksWeight(800f),
    ),
)

/** The keys in Manrope, at [weight]. */
private fun looksWeight(weight: Float) = KbShot("", seed = {
    val id = looksFont("Manrope", "Manrope")
    repo.setKeyFontId(id)
    repo.setFontAxes(id, FontAxesSpec(keys = mapOf("wght" to weight)))
})

/** Tools: their boxes, their height and the plugins among them. */
private fun looksToolRows(): List<HelpShot> = listOf(
    toggle("tools_box_gestures_title", looksBox, crop = HelpCrop.SCREEN) { setFloatingBoxGestures(it) },
    toggle(
        "tools_box_hide_title_title",
        looksBox.seededWith { repo.setFloatingBoxGestures(true) },
        crop = HelpCrop.SCREEN,
    ) { setFloatingBoxHideTitle(it) },
    toggle(
        "tools_box_hide_frame_title",
        looksBox.seededWith { repo.setFloatingBoxGestures(true) },
        crop = HelpCrop.SCREEN,
    ) { setFloatingBoxHideFrame(it) },
    looksPair(
        "tools_swipe_up_float_title",
        // Off, a swipe up on the button does nothing: the keyboard stays as it was.
        off = typed { }.seededWith { ShadowSettings.setCanDrawOverlays(true) },
        on = looksBox,
        crop = HelpCrop.SCREEN,
    ),
    looksPair(
        "tools_plugins_group_title",
        off = KbShot("", seed = {
            repo.setToolbarTools(looksTools(ToolbarTool.CLIPBOARD, ToolbarTool.NOTES))
            repo.setToolbarLabels(true)
        }),
        on = KbShot("", seed = { looksPluginTool() }),
        crop = HelpCrop.DIFF,
    ),
    compare(
        "tools_tool_height_title",
        docs("tools/snippets-panel"),
        off = { repo.setFullBleedExtraHeightDp(0) },
        on = { repo.setFullBleedExtraHeightDp(160) },
        crop = HelpCrop.SCREEN,
        labels = "tools_tool_height_same" to "=160 dp",
    ),
)

/** Appearance > Toolbar. */
private fun looksToolbarRows(): List<HelpShot> = listOf(
    gallery(
        "appearance_toolbar_landscape_column_title",
        "appearance_toolbar_landscape_column_off_label" to looksLandscape(ToolbarColumn.OFF),
        "appearance_toolbar_landscape_column_left_label" to looksLandscape(ToolbarColumn.LEFT),
        "appearance_toolbar_landscape_column_right_label" to looksLandscape(ToolbarColumn.RIGHT),
    ),
    toggle(
        "appearance_toolbar_drag_title",
        typed { drag("Clipboard", dx = 220f, holdMillis = 700) }.seededWith {
            repo.setToolbarTools(looksTools(ToolbarTool.CLIPBOARD, ToolbarTool.NOTES, ToolbarTool.CALCULATOR, ToolbarTool.CLOCK))
        },
        crop = HelpCrop.KEYBOARD,
        aboveDp = 72,
    ) { setToolbarDragToRearrange(it) },
    toggle(
        "appearance_toolbar_hold_icons_title",
        // Caught mid-hold: the bubble goes by itself after three quarters of a second.
        typed { press("Clipboard", 650) }.seededWith {
            repo.setToolbarTools(looksTools(ToolbarTool.CLIPBOARD, ToolbarTool.NOTES, ToolbarTool.CALCULATOR, ToolbarTool.CLOCK))
            repo.setToolHoldAction(ToolbarTool.CLIPBOARD, ToolHoldAction.Run(ToolbarTool.TODO))
        },
        crop = HelpCrop.KEYBOARD,
        aboveDp = 72,
    ) { setToolbarHoldHintIcons(it) },
    toggle(
        "appearance_toolbar_hardware_auto_hide_title",
        KbShot("", hardwareKeyboard = true, seed = {
            repo.setToolbarOnlyWithHardwareKeyboard(true)
            repo.setHardwareKeysShown(true)
        }, steps = {
            looksPhysicalKey(KeyEvent.KEYCODE_H)
            looksPhysicalKey(KeyEvent.KEYCODE_I)
            looksPhysicalKey(KeyEvent.KEYCODE_T)
            looksPhysicalKey(KeyEvent.KEYCODE_DEL)
            settle()
        }),
        crop = HelpCrop.SCREEN,
    ) { setHardwareKeysAutoHide(it) },
    toggle(
        "appearance_toolbar_lock_title",
        KbShot("", seed = {
            shadowOf(context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).setKeyguardLocked(true)
        }),
        crop = HelpCrop.KEYBOARD,
    ) { setToolbarHideWhenLocked(it) },
    toggle("appearance_status_alarm_title", looksClockShot { looksAlarmIn(12) }) { on -> updateStatusIcons { it.copy(alarm = on) } },
    compare(
        "appearance_status_alarm_minutes_title",
        looksClockShot { looksAlarmIn(20) },
        off = { repo.updateStatusIcons { it.copy(alarmMinutes = 5) } },
        on = { repo.updateStatusIcons { it.copy(alarmMinutes = 30) } },
        labels = "=5 min" to "=30 min",
    ),
    toggle(
        "appearance_status_special_days_title",
        looksClockShot { ClockData(countdowns = listOf(Countdown(id = 1, title = "Holiday starts", target = System.currentTimeMillis())), lastId = 1) },
    ) { on -> updateStatusIcons { it.copy(specialDays = on) } },
    toggle(
        "appearance_status_clock_title",
        looksClockShot {
            val now = System.currentTimeMillis()
            ClockData(
                timers = listOf(
                    RunningTimer(id = 1, label = "Tea", totalMs = 10 * LOOKS_MINUTE, endsAt = now + 8 * LOOKS_MINUTE, startedAt = now - 2 * LOOKS_MINUTE),
                ),
                lastId = 1,
            )
        },
    ) { on -> updateStatusIcons { it.copy(clock = on) } },
    toggle(
        "appearance_status_todo_title",
        KbShot("", seed = {
            looksTodo()
            repo.updateTodo { it.copy(dueChip = false) }
        }, steps = { pause(1200); settle() }),
    ) { on -> updateStatusIcons { it.copy(todo = on) } },
    toggle("appearance_status_chips_title", looksClockShot { looksAlarmIn(12) }) { on -> updateStatusIcons { it.copy(chips = on) } },
    toggle(
        "appearance_tool_size_over_theme_title",
        KbShot("", seed = {
            looksPut(looksTheme.copy(toolWidthDp = 64))
            repo.setToolbarGreedy(false)
            repo.setToolbarToolWidthDp(34)
        }),
        crop = HelpCrop.KEYBOARD,
    ) { setToolbarSizeOverTheme(it) },
    compare(
        "appearance_field_button_size_title",
        typed { panel(PanelMode.TRANSLATE) },
        off = { repo.setFieldButtonDp(24) },
        on = { repo.setFieldButtonDp(48) },
        crop = HelpCrop.KEYBOARD,
        labels = "=24 dp" to "=48 dp",
    ),
    compare(
        "appearance_second_toolbar_height_title",
        KbShot("", seed = {
            repo.setSecondToolbar(true)
            repo.setSecondToolbarTools(
                looksTools(ToolbarTool.CALCULATOR, ToolbarTool.CLOCK, ToolbarTool.NOTES, ToolbarTool.CALENDAR, ToolbarTool.TODO),
            )
        }),
        off = { repo.setSecondToolbarHeightDp(30) },
        on = { repo.setSecondToolbarHeightDp(64) },
        crop = HelpCrop.KEYBOARD,
        labels = "=30 dp" to "=64 dp",
    ),
    toggle("appearance_strip_buttons_drag_title", looksToolbox, crop = HelpCrop.KEYBOARD) { setToolboxStripRow(it) },
    toggle(
        "langemoji_strip_own_size_title",
        looksStrip.seededWith {
            repo.setStripShortcuts(listOf(ToolbarTool.EMOJI, ToolbarTool.CLIPBOARD))
            repo.setStripToolWidthDp(60)
            repo.setStripIconSizeDp(30)
        },
    ) { setStripOwnSize(it) },
    compare(
        "langemoji_strip_tool_gap_title",
        looksStrip.seededWith { repo.setStripShortcuts(listOf(ToolbarTool.EMOJI, ToolbarTool.CLIPBOARD)) },
        off = { repo.setStripToolGapDp(0) },
        on = { repo.setStripToolGapDp(12) },
        labels = "=0 dp" to "=12 dp",
    ),
    toggle(
        "appearance_toolbar_tools_right_title",
        KbShot("", seed = {
            repo.setToolbarGreedy(false)
            repo.setToolbarScrollable(false)
            repo.setToolbarTools(looksTools(ToolbarTool.CLIPBOARD, ToolbarTool.NOTES, ToolbarTool.CALCULATOR))
        }),
    ) { setToolbarToolsAtEnd(it) },
)

/** The keyboard on a phone held sideways, its tools in [column]. */
private fun looksLandscape(column: ToolbarColumn) = KbShot("", seed = {
    RuntimeEnvironment.setQualifiers("+w851dp-h393dp-land")
    repo.setToolbarLandscapeColumn(column)
})

/** Appearance > Toolbox. */
private fun looksToolboxRows(): List<HelpShot> = listOf(
    toggle(
        "appearance_toolbox_back_lowers_title",
        typed {
            panel(PanelMode.TRANSLATE)
            hardwareKey(KeyEvent.KEYCODE_BACK)
            settle()
        },
        crop = HelpCrop.KEYBOARD,
    ) { setToolboxBackLowersKeys(it) },
    toggle(
        "appearance_toolbox_return_title",
        typed {
            panel(PanelMode.TOOLBOX)
            panel(PanelMode.CALCULATOR)
            hardwareKey(KeyEvent.KEYCODE_BACK)
            settle()
        },
        crop = HelpCrop.KEYBOARD,
    ) { setToolboxReturn(it) },
    looksPair(
        "appearance_toolbox_search_sort_title",
        off = looksToolSearch(ToolboxSort.CUSTOM),
        on = looksToolSearch(ToolboxSort.ALPHABETICAL),
        labels = "appearance_toolbox_sort_custom_label" to "appearance_toolbox_sort_alphabetical_label",
    ),
    toggle(
        "appearance_toolbox_add_cell_title",
        looksToolbox.seededWith { looksTidyToolbox() },
        crop = HelpCrop.KEYBOARD,
    ) { setToolboxAddCell(it) },
    looksPair(
        "toolbox_arrange_group_title",
        off = looksToolbox,
        on = looksToolbox.seededWith {
            looksTidyToolbox()
            repo.setToolboxOrder(looksKept.map { ToolKey.Builtin(it) })
        },
        labels = "common_default" to "common_custom",
    ),
)

private fun looksToolSearch(sort: ToolboxSort) = typed {
    panel(PanelMode.TOOLBOX)
    service.onToolboxSearchToggle()
    settle()
}.seededWith { repo.setToolboxSearchSort(sort) }

/** A key of a keyboard that is really plugged in: one from the virtual device never puts the keys away. */
private fun KbSteps.looksPhysicalKey(code: Int) {
    val now = android.os.SystemClock.uptimeMillis()
    service.onKeyDown(code, KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0, 0, 5, 0))
    service.onKeyUp(code, KeyEvent(now, now + 30, KeyEvent.ACTION_UP, code, 0, 0, 5, 0))
    pause(100)
}

/** Accessibility and Animations. */
private fun looksMotionRows(): List<HelpShot> = listOf(
    compare(
        "accessibility_reduce_motion_title",
        off = looksLit(effects = false, reduced = false),
        on = looksLit(effects = false, reduced = true),
        crop = HelpCrop.KEYBOARD,
    ),
    compare(
        "accessibility_theme_effects_title",
        off = looksLit(effects = false, reduced = true),
        on = looksLit(effects = true, reduced = true),
        crop = HelpCrop.KEYBOARD,
    ),
    clip("accessibility_panel_motion_title", looksPanelTrip.seededWith { repo.setPanelMotion(true) }),
    clip(
        "accessibility_selection_motion_title",
        // The buttons of the selection bar coming in: the app draws its own highlight, and it does not slide.
        KbShot("", text = "Meet me at the north gate at noon", seed = {
            repo.setSelectionMotion(true)
            repo.setSelectionMacrosEnabled(true)
            repo.setSelectionMacroPlacement(SelectionMacroPlacement.STRIP)
        }, steps = {
            record {
                looksFilm(300)
                looksSelect("north gate")
                looksFilm(1800)
            }
        }),
    ),
    clip(
        "accessibility_language_switch_motion_title",
        typed {
            record {
                looksFilm(200)
                service.onLayoutSelected("builtin_probhat")
                looksFilm(1200)
                service.onLayoutSelected("builtin_qwerty")
                looksFilm(1000)
            }
        }.seededWith {
            repo.setEnabledLayoutIds(listOf("builtin_qwerty", "builtin_probhat"))
            repo.setLanguageSwitchMotion(true)
        },
    ),
    clip("animations_suggestions_title", looksWords.seededWith { repo.updateAnimations { it.copy(suggestions = SuggestionMotion.WAVE, suggestionsSpeed = 0.6f) } }),
    gallery(
        "animations_key_press_title",
        "theme_touch_bloom_motion_sink_label" to looksPress(KeyPressMotion.SINK),
        "theme_touch_bloom_motion_grow_label" to looksPress(KeyPressMotion.GROW),
        "theme_touch_bloom_motion_rise_label" to looksPress(KeyPressMotion.RISE),
        "theme_touch_bloom_motion_tilt_label" to looksPress(KeyPressMotion.TILT),
        "theme_touch_bloom_motion_squish_label" to looksPress(KeyPressMotion.SQUISH),
    ),
    clip(
        "animations_key_popup_title",
        typed { record { press("g", 900) } }.seededWith {
            // Longer than the clip, so the key's own bubble is not swapped for its alternates.
            repo.setLongPressDelayMs(2500)
            repo.updateAnimations { it.copy(keyPopup = KeyPopupMotion.BOUNCE, keyPopupSpeed = 0.5f) }
        },
        aboveDp = 72,
    ),
    clip(
        "animations_opening_title",
        typed {
            record {
                looksArrive()
                looksFilm(1800)
            }
        }.seededWith { repo.updateAnimations { it.copy(opening = BoardMotion.DOMINO) } },
    ),
    clip(
        "animations_layers_title",
        typed {
            record {
                looksFilm(200)
                service.onKey(looksSymbols)
                looksFilm(1100)
                service.onKey(looksLetters)
                looksFilm(1100)
            }
        }.seededWith { repo.updateAnimations { it.copy(layers = BoardMotion.FLIP) } },
    ),
    clip("animations_panels_title", looksPanelTrip.seededWith { repo.updateAnimations { it.copy(panels = PanelMotionStyle.SLIDE) } }),
)

/** The second half of [HELP_LOOKS]. */
internal val HELP_LOOKS_MORE: List<HelpShot> =
    looksPhotosAndIcons() + looksToolRows() + looksToolbarRows() + looksToolboxRows() + looksMotionRows()

/** Two sections of the theme editor opened one after the other, with [limit] of them allowed. */
private fun looksFolds(label: String, limit: Int) = HelpScreenFrame(
    label,
    "theme_edit/${looksTheme.id}",
    seed = {
        looksPut(looksTheme)
        repo.setOpenFoldsLimit(limit)
        // Its button sits over the headings' arrows.
        repo.setKeyboardPreviewButton(false)
    },
    steps = {
        tap("Corners")
        settle()
        tap("Layout")
        settle()
        // Both headings and what is open under them, from the first one down.
        scrollTo("Corners")
    },
)

/** The pictures of [SCREENS_LOOKS]. */
internal val SCREENS_LOOKS_MORE: List<HelpScreen> = listOf(
    screenStill(
        "photo_rotation_online_section_title",
        "photo_rotation",
        seed = {
            repo.setPhotoRotateEnabled(true)
            repo.setPhotoRotateSources(setOf(RotationSourceKind.SAVED, RotationSourceKind.ONLINE))
        },
        steps = {
            scrollTo("Subjects")
            tap("Subjects")
        },
    ),
    // The whole bar: cut to the difference it was three loose icons beside nothing.
    screenToggle("top_bar_group", "typing", steps = {
        ringNode { onAllNodesWithContentDescription("Search settings").onFirst() }
        ringNode { onAllNodesWithText("Typing").onFirst() }
    }, crop = HelpCrop.ROWS) { on ->
        setTopBarButton(TopBarButton.UNDO, on)
        setTopBarButton(TopBarButton.REDO, on)
        setTopBarButton(TopBarButton.HOME, on)
    },
    screenToggle("top_bar_page_undo_title", "accessibility", steps = {
        // Its switch: the words of the row take no press.
        siteSwitch("High contrast keys")
        settle()
    }) { setPageUndoButton(it) },
    screenToggle("accessibility_keyboard_preview_title", "typing") { setKeyboardPreviewButton(it) },
    HelpScreen(
        "accessibility_open_folds_title",
        HelpShot.COMPARE,
        listOf(looksFolds("accessibility_open_folds_any", 0), looksFolds("=1", 1)),
        crop = HelpCrop.SCREEN,
    ),
)
