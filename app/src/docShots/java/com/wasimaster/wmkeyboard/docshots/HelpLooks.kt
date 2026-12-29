package com.wasimaster.wmkeyboard.docshots

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.os.Looper
import android.os.SystemClock
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performTouchInput
import com.wasimaster.wmkeyboard.core.fonts.FontAxesReader
import com.wasimaster.wmkeyboard.core.fonts.FontStore
import com.wasimaster.wmkeyboard.core.fonts.InstalledFont
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.settings.ClipTimeLabel
import com.wasimaster.wmkeyboard.core.settings.OneHandedMode
import com.wasimaster.wmkeyboard.core.theme.BoardEffectSpec
import com.wasimaster.wmkeyboard.core.theme.DecalSpec
import com.wasimaster.wmkeyboard.core.theme.FontMotionSpec
import com.wasimaster.wmkeyboard.core.theme.FrostPreset
import com.wasimaster.wmkeyboard.core.theme.GlideTrailSpec
import com.wasimaster.wmkeyboard.core.theme.GradientSpec
import com.wasimaster.wmkeyboard.core.theme.KeyLightingSpec
import com.wasimaster.wmkeyboard.core.theme.KeyMaterialSpec
import com.wasimaster.wmkeyboard.core.theme.KeyOverride
import com.wasimaster.wmkeyboard.core.theme.KeyShapeKind
import com.wasimaster.wmkeyboard.core.theme.KeySkinSpec
import com.wasimaster.wmkeyboard.core.theme.LightingPalette
import com.wasimaster.wmkeyboard.core.theme.PaletteStyle
import com.wasimaster.wmkeyboard.core.theme.PopupHighlight
import com.wasimaster.wmkeyboard.core.theme.SkinLayer
import com.wasimaster.wmkeyboard.core.theme.SkinPaint
import com.wasimaster.wmkeyboard.core.theme.SkinSlot
import com.wasimaster.wmkeyboard.core.theme.ThemeAnimation
import com.wasimaster.wmkeyboard.core.theme.ThemeSpec
import com.wasimaster.wmkeyboard.core.theme.TouchBloomSpec
import com.wasimaster.wmkeyboard.core.theme.TrailPalette
import com.wasimaster.wmkeyboard.core.theme.appPalette
import com.wasimaster.wmkeyboard.core.theme.defaultOrbSpots
import com.wasimaster.wmkeyboard.core.theme.dressedForGlass
import com.wasimaster.wmkeyboard.core.theme.followingWallpaper
import com.wasimaster.wmkeyboard.core.theme.recoloredBy
import com.wasimaster.wmkeyboard.core.theme.themeFromSeed
import com.wasimaster.wmkeyboard.core.theme.wallpaperRoleKey
import com.wasimaster.wmkeyboard.core.theme.withPictureOnKeys
import com.wasimaster.wmkeyboard.core.theme.withPopupHighlight
import com.wasimaster.wmkeyboard.core.theme.withPressedKey
import com.wasimaster.wmkeyboard.ime.PanelMode
import org.robolectric.Shadows.shadowOf
import java.io.File
import java.time.Duration

// ---------------------------------------------------------------- the theme under the pictures

/** The theme every picture of the theme editor starts from: plain dark keys, nothing set. */
internal val looksTheme = ThemeSpec(id = "help-looks", name = "Help")

/** Its light counterpart. */
internal val looksLight = looksTheme.copy(
    dark = false,
    boardBackground = 0xFFE4E7EC,
    keyBackground = 0xFFFFFFFF,
    keyText = 0xFF1B1C1E,
    modifierKeyBackground = 0xFFCBD0D8,
    accent = 0xFF2F6FDE,
)

/** [looksTheme] over a picture: a clear board and keys that let it through. */
private val looksGlassy = looksTheme.copy(
    boardBackground = 0x00000000,
    keyBackground = 0x80202126,
    modifierKeyBackground = 0x99181920,
)

/** Stores [theme] as one of the user's own and puts it on. */
internal suspend fun Seed.looksPut(theme: ThemeSpec) {
    repo.upsertCustomTheme(theme)
    repo.setKeyboardThemeId(theme.id)
}

/** [base] wearing [theme]. */
internal fun looksWear(theme: ThemeSpec, base: KbShot = KbShot("")): KbShot = base.seededWith { looksPut(theme) }

/** [base] wearing a theme over picture [scene], changed by [edit]. */
internal fun looksScene(
    base: KbShot = KbShot(""),
    scene: Int = 0,
    edit: ThemeSpec.() -> ThemeSpec = { this },
): KbShot = base.seededWith { looksPut(looksGlassy.copy(backgroundImage = looksPicture(scene)).edit()) }

/** Two states that are more than one setter apart, side by side. */
internal fun looksPair(
    key: String,
    off: KbShot,
    on: KbShot,
    crop: HelpCrop = HelpCrop.KEYBOARD,
    labels: Pair<String, String> = "common_off" to "common_on",
    aboveDp: Int = 0,
) = HelpShot(
    key,
    HelpShot.COMPARE,
    listOf(HelpFrameSpec(labels.first, off), HelpFrameSpec(labels.second, on)),
    crop,
    aboveDp,
)

/** One colour of a theme: left as it comes, beside set by hand in [on]. */
private fun looksColour(
    key: String,
    base: KbShot = KbShot(""),
    aboveDp: Int = 0,
    from: ThemeSpec = looksTheme,
    on: ThemeSpec.() -> ThemeSpec,
) = looksPair(
    key,
    off = looksWear(from, base),
    on = looksWear(from.on(), base),
    labels = "common_default" to "common_custom",
    aboveDp = aboveDp,
)

/** Top and bottom of the sky, and the hills, of the pictures [looksPicture] draws. */
private val looksScenes: List<Triple<Long, Long, Long>> = listOf(
    Triple(0xFF3B2A6B, 0xFFF08A5D, 0xFF2A1E47),
    Triple(0xFF7FC8E8, 0xFFDDF3E4, 0xFF2F7D4F),
    Triple(0xFF0B3C6F, 0xFF38B6C9, 0xFF0A2744),
    Triple(0xFFFDFDFD, 0xFFE9F2FA, 0xFFD5E3EF),
)

/** Writes a drawn landscape to the app's files and returns its path: a sky, a sun and two hills. */
internal fun Seed.looksPicture(scene: Int = 0): String {
    val (top, bottom, hills) = looksScenes[scene]
    val width = 1080
    val height = 780
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.shader = LinearGradient(0f, 0f, 0f, height * 0.8f, top.toInt(), bottom.toInt(), Shader.TileMode.CLAMP)
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
    paint.shader = null
    paint.color = 0xFFFFE9B0.toInt()
    canvas.drawCircle(760f, 300f, 110f, paint)
    paint.color = hills.toInt()
    paint.alpha = 190
    canvas.drawOval(300f, 430f, 1500f, 1200f, paint)
    paint.alpha = 255
    canvas.drawOval(-420f, 500f, 760f, 1300f, paint)
    return looksWrite("scene-$scene.png", bitmap)
}

/** A yellow star on nothing, for the stickers. */
private fun Seed.looksStar(): String {
    val bitmap = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888)
    val path = Path()
    for (i in 0 until 10) {
        val radius = if (i % 2 == 0) 96.0 else 42.0
        val angle = Math.PI * i / 5 - Math.PI / 2
        val x = (100 + radius * Math.cos(angle)).toFloat()
        val y = (100 + radius * Math.sin(angle)).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = 0xFFFFC83D.toInt()
    Canvas(bitmap).drawPath(path, paint)
    return looksWrite("star.png", bitmap)
}

/** A key drawn as a picture: a wooden plate with a lighter rim. */
private fun Seed.looksPlate(): String {
    val bitmap = Bitmap.createBitmap(200, 260, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = 0xFFD9A566.toInt()
    canvas.drawRect(0f, 0f, 200f, 260f, paint)
    paint.color = 0xFF8A5A2B.toInt()
    canvas.drawRect(14f, 14f, 186f, 246f, paint)
    paint.color = 0xFF9C6A36.toInt()
    paint.strokeWidth = 8f
    for (y in 40..230 step 38) canvas.drawLine(24f, y.toFloat(), 176f, y + 10f, paint)
    return looksWrite("plate.png", bitmap)
}

private fun Seed.looksWrite(name: String, bitmap: Bitmap): String {
    val file = File(context.filesDir, "help/$name")
    file.parentFile?.mkdirs()
    file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    return file.absolutePath
}

/** Installs one of the repository's own variable fonts and returns the id a setting names it by. */
internal fun Seed.looksFont(file: String, name: String): String {
    FontStore.attach(context)
    val store = FontStore.get(context)
    val id = "help" + file.lowercase()
    if (store.existingFileFor(id) == null) {
        val staged = File(context.cacheDir, "$id.ttf")
        File("../play/pipeline/fonts/$file.ttf").copyTo(staged, overwrite = true)
        val axes = FontAxesReader.read(staged)
        store.adoptFile(id, staged)
        store.adopt(InstalledFont(id = id, name = name, variations = axes))
        store.save()
    }
    return FontStore.fontIdFor(id)
}

// ---------------------------------------------------------------- keyboards in use

/** The strip with words on it. */
internal val looksStrip = typed {
    type("hel")
    pause(1500)
}

/** A finger on G, with its popup and without. */
private val looksPressG = typed { press("g") }
private val looksTouchG = typed { press("g", 200) }.seededWith { repo.setKeyPopup(false) }

/** The letters behind a held A. */
private val looksHoldA = typed { hold("a") }

/** Glide typing on, with nothing that covers the trail: the picker of close words ends the stroke when it opens. */
private fun looksGliding(steps: KbSteps.() -> Unit) = typed(steps).seededWith {
    repo.setGestureTyping(true)
    repo.setGestureAmbiguityPicker(false)
    repo.setGesturePostTypeCooldownMs(0)
    repo.setGestureTrailDurationMs(900)
}

private val looksGlide = looksGliding { glideStroke("hello", lift = false) }

/**
 * A stroke whose last part has only just been drawn. A sparkle is out in half a
 * second and a lit key soon after, and the reading at the end of [glideStroke]
 * takes that long.
 */
private val looksFreshGlide = looksGliding {
    glideStroke("he", lift = false)
    looksSweep("e", "l")
}

/** The finger, already down on [from], moved on to [to]. */
internal fun KbSteps.looksSweep(from: String, to: String) {
    fun node(letter: String) = rule.onAllNodesWithContentDescription(letter, ignoreCase = true)
        .takeIf { it.fetchSemanticsNodes().isNotEmpty() }?.onFirst()
        ?: rule.onAllNodesWithText(letter, ignoreCase = true).onFirst()
    val way = node(to).fetchSemanticsNode().boundsInRoot.center - node(from).fetchSemanticsNode().boundsInRoot.center
    node(from).performTouchInput { repeat(90) { moveBy(way / 90f, delayMillis = 8) } }
    repeat(4) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(40))
        rule.mainClock.advanceTimeBy(16)
    }
}

/**
 * Puts Compose's clock and the phone's at the same time. A burst is born on the
 * phone's clock and moves on Compose's, which here start apart.
 */
internal fun KbSteps.looksOneClock() {
    val behind = SystemClock.uptimeMillis() - rule.mainClock.currentTime
    if (behind > 0) {
        rule.mainClock.advanceTimeBy(behind)
    } else {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(-behind))
    }
}

/**
 * [looksTouchG] for what answers the finger by the clock (the bloom, its rings
 * and the letters that swell): with the two clocks apart they are not born yet,
 * or long spent.
 */
private val looksTimedG = typed { looksOneClock(); press("g", 200) }.seededWith {
    repo.setKeyPopup(false)
    repo.setLongPressDelayMs(3000)
}

/** A word tapped out fast and a finger still on G. */
private val looksTypedFast = typed { glideTaps("hello"); press("g", 200) }.seededWith { repo.setKeyPopup(false) }

private val looksClips = typed {
    copy("Pick up milk and eggs on the way home")
    copy("https://example.com/recipes/pancakes")
    copy("Meeting moved to 3 pm, room 204")
    panel(PanelMode.CLIPBOARD)
}

/** Shift pressed once. */
private val looksShift = typed {
    key(Key(label = "", action = KeyAction.Shift))
    settle()
}

/** [base] in the light of a theme made from one colour. */
private fun looksSeeded(seed: Long, dark: Boolean = true) =
    looksWear(themeFromSeed("help-looks", "Help", seed, dark))

private val looksBlue = themeFromSeed("help-looks", "Help", 0xFF3B82C4, dark = true)

/** [looksBlue] in the colours of an app whose main colour is [seed]. */
internal fun looksApp(seed: Long, style: PaletteStyle = PaletteStyle.TONAL_SPOT) =
    looksWear(looksBlue.recoloredBy(appPalette(seed, style)))

private fun looksLighting(change: KeyLightingSpec) = looksTheme.copy(keyLighting = change)

private fun looksTrail(change: GlideTrailSpec, stroke: KbShot = looksGlide) =
    looksWear(looksTheme.copy(glideTrail = change, gestureTrailWidthDp = 10f), stroke)

private fun looksBurst(change: ThemeSpec.() -> ThemeSpec) = looksWear(
    looksTheme.copy(keyEffect = "HEARTS", keyEffectIntensity = 2f, keyEffectSize = 1.5f).change(),
    typed { looksOneClock(); press("g", 280) }.seededWith {
        repo.setKeyPopup(false)
        // Or the characters behind G come up over the burst.
        repo.setLongPressDelayMs(3000)
    },
)

private fun looksKeyG(override: KeyOverride, base: KbShot = KbShot("")) =
    looksWear(looksTheme.copy(keyOverrides = mapOf("g" to override)), base)

/** Glass over a picture. [change] is made after the glass is put on. */
private fun looksGlass(
    preset: FrostPreset = FrostPreset.FROSTED,
    base: KbShot = KbShot(""),
    change: ThemeSpec.() -> ThemeSpec = { this },
) = looksScene(base) { copy(boardBackground = 0x00000000).dressedForGlass(preset).change() }

/** A theme whose board follows the wallpaper's accent, worn with a green wallpaper. */
private fun looksAccentBoard(accent: Boolean): KbShot {
    // Far darker than the wallpaper's own shade for the role, or the two boards come out alike.
    val following = looksTheme.dressedForGlass(FrostPreset.FROSTED).copy(
        boardBackground = 0xFF101C2E,
        followWallpaper = true,
        wallpaperRoles = mapOf(wallpaperRoleKey(true, "primaryContainer") to 0xFF101C2E),
    )
    val worn = following.copy(frost = following.frost?.copy(accentBoard = accent))
        .followingWallpaper(appPalette(0xFF2E9E5B, PaletteStyle.VIBRANT))
    return looksWear(worn.copy(followWallpaper = false, wallpaperRoles = emptyMap()))
}

private const val LOOKS_CAP = "M18 6 H82 Q94 6 94 18 V74 Q94 86 82 86 H18 Q6 86 6 74 V18 Q6 6 18 6 Z"
private const val LOOKS_CAP_BASE = "M18 14 H82 Q94 14 94 26 V82 Q94 94 82 94 H18 Q6 94 6 82 V26 Q6 14 18 14 Z"

/** A key as three shapes: the side, the face and a highlight along its top. */
private fun looksSlot(colour: String) = SkinSlot(
    stretchX = listOf(35f, 65f),
    layers = listOf(
        SkinLayer(d = LOOKS_CAP_BASE, fill = SkinPaint(color = "$colour:darken:0.5")),
        SkinLayer(d = LOOKS_CAP, fill = SkinPaint(color = colour)),
        SkinLayer(d = "M20 14 H80", stroke = SkinPaint(color = "#FFFFFF:alpha:0.55"), strokeWidth = 5f),
    ),
)

/** A theme with a face of its own for each part around the keys. */
private val looksParts = looksTheme.copy(
    suggestionBarBackground = 0xFF23324A,
    toolbarBackground = 0xFF23324A,
    toolbarIcon = 0xFFFFD479,
    toolCircleBackground = 0xFF35507A,
    popupBackground = 0xFFFFD479,
    popupText = 0xFF1B1C1E,
)

// ---------------------------------------------------------------- the entries

/** The Themes screen and its colours that change by themselves. */
private fun looksThemeScreens(): List<HelpShot> = listOf(
    toggle("theme_key_borders_title", crop = HelpCrop.KEYBOARD) { setKeyBorders(it) },
    still("theme_builtin_section_title", typed { panel(PanelMode.THEMES) }),
    toggle("theme_material_you_title", crop = HelpCrop.KEYBOARD) { setDynamicColor(it) },
    gallery(
        "theme_auto_section_title",
        "theme_auto_light_title" to looksWear(themeFromSeed("help-looks", "Help", 0xFF2E7D6B, dark = false)),
        "theme_auto_dark_title" to looksWear(themeFromSeed("help-looks", "Help", 0xFF2E7D6B, dark = true)),
    ),
    gallery(
        "theme_auto_title",
        "=12:00" to looksWear(looksLight),
        "=22:00" to looksWear(looksTheme),
    ),
    gallery(
        "theme_shuffle_interval_title",
        "=1" to KbShot("", seed = { repo.setKeyboardThemeId("builtin_ocean") }),
        "=2" to KbShot("", seed = { repo.setKeyboardThemeId("builtin_sunset_drift") }),
        "=3" to KbShot("", seed = { repo.setKeyboardThemeId("builtin_snow") }),
    ),
    gallery(
        "theme_app_colors_section_title",
        "=1" to looksApp(0xFF1E9E54),
        "=2" to looksApp(0xFFD23B3B),
        "=3" to looksApp(0xFF7B3FD1),
    ),
    looksPair("theme_app_colors_title", off = looksWear(looksBlue), on = looksApp(0xFF1E9E54)),
    looksPair(
        "theme_app_colors_scope_title",
        off = looksWear(looksBlue),
        on = looksApp(0xFFD23B3B),
        labels = "theme_app_colors_scope_following_label" to "theme_app_colors_scope_all_label",
    ),
    looksPair(
        "theme_app_colors_source_title",
        off = looksApp(0xFFE08A1E),
        on = looksApp(0xFF1E7FBF),
        labels = "theme_app_colors_source_icon_label" to "theme_app_colors_source_app_label",
    ),
    gallery(
        "theme_app_colors_style_title",
        "core_theme_palette_style_tonal_spot" to looksApp(0xFFD23B3B, PaletteStyle.TONAL_SPOT),
        "core_theme_palette_style_vibrant" to looksApp(0xFFD23B3B, PaletteStyle.VIBRANT),
        "core_theme_palette_style_expressive" to looksApp(0xFFD23B3B, PaletteStyle.EXPRESSIVE),
        "core_theme_palette_style_rainbow" to looksApp(0xFFD23B3B, PaletteStyle.RAINBOW),
        "core_theme_palette_style_monochrome" to looksApp(0xFFD23B3B, PaletteStyle.MONOCHROME),
    ),
)

/** The theme editor: the colours of the board, the bars, the popups and the panels. */
private fun looksEditorColours(): List<HelpShot> = listOf(
    gallery(
        "theme_seed_section_title",
        "=#C2185B" to looksSeeded(0xFFC2185B),
        "=#2E7D32" to looksSeeded(0xFF2E7D32),
        "=#E08A1E" to looksSeeded(0xFFE08A1E),
    ),
    looksPair(
        "theme_editor_dark_title",
        off = looksSeeded(0xFF3B82C4, dark = false),
        on = looksSeeded(0xFF3B82C4, dark = true),
    ),
    looksPair("theme_follow_wallpaper_title", off = looksWear(looksBlue), on = looksApp(0xFFC2185B, PaletteStyle.VIBRANT)),
    gallery(
        "theme_board_section_title",
        "theme_board_background_title" to looksWear(looksTheme.copy(boardBackground = 0xFF1F4D45)),
        "theme_board_gradient_title" to looksWear(
            looksTheme.copy(boardGradient = GradientSpec(listOf(0xFF7B2AB3, 0xFFFF8A5C))),
        ),
        "theme_background_image_title" to looksScene(),
    ),
    looksPair(
        "theme_image_brightness_title",
        off = looksScene { copy(backgroundImageBrightness = 0.35f) },
        on = looksScene { copy(backgroundImageBrightness = 1f) },
        labels = "=35%" to "=100%",
    ),
    looksColour(
        "theme_one_handed_title",
        base = KbShot("", seed = { repo.setOneHandedMode(OneHandedMode.RIGHT) }),
    ) { copy(oneHandedPanelBackground = 0xFF6A3FA0, oneHandedPanelIcon = 0xFFFFFFFF) },
    looksColour("theme_toolbar_background_title") { copy(toolbarBackground = 0xFF6A3FA0) },
    looksColour("theme_suggestion_bar_title", looksStrip) { copy(suggestionBarBackground = 0xFF1F6F63) },
    looksColour("theme_other_suggestions_title", looksStrip) { copy(secondarySuggestionText = 0xFFFF9E5E) },
    looksPair(
        "theme_other_suggestions_size_title",
        off = looksWear(looksTheme.copy(secondarySuggestionScale = 0.6f), looksStrip),
        on = looksWear(looksTheme.copy(secondarySuggestionScale = 1f), looksStrip),
        crop = HelpCrop.DIFF,
        labels = "=60%" to "=100%",
    ),
    looksColour(
        "theme_suggestion_pill_title",
        looksStrip.seededWith { repo.setSuggestionTintedSlots(true) },
    ) { copy(suggestionPillBackground = 0xFF8A2F5B) },
    looksColour(
        "theme_primary_suggestion_pill_title",
        looksStrip.seededWith { repo.setSuggestionTintedSlots(true) },
    ) { copy(primarySuggestionPillBackground = 0xFFD9822B) },
    looksColour("theme_divider_title", looksStrip) { copy(dividerColor = 0xFFFFC83D) },
    looksPair(
        "theme_popup_placement_title",
        off = looksWear(looksTheme.copy(popupPlacement = "key"), looksPressG),
        on = looksWear(looksTheme.copy(popupPlacement = "float"), looksPressG),
        labels = "theme_popup_placement_key_label" to "theme_popup_placement_float_label",
        aboveDp = 72,
    ),
    looksColour("theme_popup_selected_title", looksHoldA, aboveDp = 140) {
        copy(popupSelectedBackground = 0xFFFFC83D, popupSelectedText = 0xFF1B1C1E)
    },
    gallery(
        "theme_popup_highlight_shape_title",
        "theme_popup_highlight_shape_circle" to
            looksWear(looksTheme.withPopupHighlight(PopupHighlight.CIRCLE), looksHoldA),
        "theme_popup_highlight_shape_square" to
            looksWear(looksTheme.withPopupHighlight(PopupHighlight.SQUARE), looksHoldA),
        "theme_popup_highlight_shape_border" to
            looksWear(looksTheme.withPopupHighlight(PopupHighlight.BORDER), looksHoldA),
        aboveDp = 140,
    ),
    gallery(
        "theme_accent_title",
        "=#8AB4F8" to looksWear(looksTheme, looksShift),
        "=#FF7A59" to looksWear(looksTheme.copy(accent = 0xFFFF7A59), looksShift),
        "=#5BD18B" to looksWear(looksTheme.copy(accent = 0xFF5BD18B), looksShift),
    ),
    looksPair(
        "theme_parts_section_title",
        off = looksWear(looksTheme, looksPressG),
        on = looksWear(looksParts, looksPressG),
        labels = "common_default" to "common_custom",
        aboveDp = 72,
    ),
    // The time under each clip is the quiet text.
    looksColour("theme_secondary_text_title", looksClips.seededWith { repo.setClipboardTimeLabel(ClipTimeLabel.COPIED) }) {
        copy(secondaryText = 0xFFFFC83D)
    },
    // The bar is only there once a search is open.
    looksColour(
        "theme_emoji_search_background_title",
        typed { panel(PanelMode.EMOJI); service.onEmojiSearchToggled(); settle(); type("cat"); pause(1500); settle() },
    ) {
        copy(emojiSearchBackground = 0xFF6A3FA0, emojiSearchText = 0xFFFFFFFF)
    },
    // Plain text: a code is offered in an outline, which has no fill to colour.
    looksColour("theme_clip_chip_background_title", typed { copy("Pick up milk and eggs") }) {
        copy(clipboardChipBackground = 0xFFD9822B, clipboardChipText = 0xFF1B1C1E)
    },
    looksColour("theme_card_button_title", looksClips) {
        copy(cardButtonBackground = 0xFFD9822B, cardButtonIcon = 0xFF1B1C1E)
    },
    looksPair(
        "theme_chips_section_title",
        off = looksWear(looksTheme, typed { panel(PanelMode.UNIT_CONVERT) }),
        on = looksWear(
            looksTheme.copy(
                chipBackground = 0xFF23324A,
                chipActiveBackground = 0xFFFFC83D,
                chipActiveText = 0xFF1B1C1E,
                chipBorderColor = 0xFFFFC83D,
                chipBorderWidthDp = 1.5f,
                chipCornerRadiusDp = 4,
            ),
            typed { panel(PanelMode.UNIT_CONVERT) },
        ),
        labels = "common_default" to "common_custom",
    ),
)

/** The theme editor: the keys, their shape and size, and the pictures on them. */
private fun looksEditorKeys(): List<HelpShot> = listOf(
    still("theme_key_caps_art_section_title", looksScene(scene = 2) { withPictureOnKeys(true) }),
    looksPair(
        "theme_picture_on_keys_title",
        off = looksScene { copy(keyBackground = 0xFF303338, modifierKeyBackground = 0xFF222428) },
        on = looksScene {
            copy(keyBackground = 0xFF303338, modifierKeyBackground = 0xFF222428, boardBackground = 0xFF17181C)
                .withPictureOnKeys(true)
        },
    ),
    looksPair(
        "theme_honeycomb_title",
        off = looksWear(looksTheme.copy(honeycomb = false)),
        on = looksWear(looksTheme.copy(honeycomb = true)),
    ),
    looksPair(
        "theme_key_text_outline_title",
        off = looksScene(scene = 1) { copy(keyBackground = 0x10FFFFFF, modifierKeyBackground = 0x10FFFFFF) },
        on = looksScene(scene = 1) {
            copy(keyBackground = 0x10FFFFFF, modifierKeyBackground = 0x10FFFFFF, keyTextOutline = 0xFF101114)
        },
        labels = "common_off" to "common_on",
    ),
    looksPair(
        "theme_pressed_highlight_title",
        off = looksWear(looksTheme, looksTouchG),
        on = looksWear(
            looksTheme.withPressedKey { it.copy(shape = KeyShapeKind.PILL.name, highlight = 0xFFFFC83D) },
            looksTouchG,
        ),
    ),
    looksPair(
        "theme_key_elevation_title",
        off = looksWear(looksLight.copy(keyElevationDp = 0f)),
        on = looksWear(looksLight.copy(keyElevationDp = 8f)),
        labels = "=0 dp" to "=8 dp",
    ),
    looksColour("theme_key_shadow_color_title", from = looksLight.copy(keyElevationDp = 8f)) {
        copy(keyShadowColor = 0xFFE0218A)
    },
    looksPair(
        "theme_texture_section_title",
        off = looksWear(looksTheme),
        on = KbShot("", seed = { looksPut(looksTheme.copy(keyTexture = looksPlate())) }),
    ),
    still(
        "theme_key_override_section_title",
        looksWear(
            looksTheme.copy(
                keyOverrides = mapOf(
                    "w" to KeyOverride(background = 0xFF2F9E8F, text = 0xFFFFFFFF),
                    "a" to KeyOverride(background = 0xFF7B2AB3, text = 0xFFFFFFFF, shape = KeyShapeKind.CIRCLE.name),
                    "s" to KeyOverride(background = 0xFF7B2AB3, text = 0xFFFFFFFF, shape = KeyShapeKind.CIRCLE.name),
                    "d" to KeyOverride(background = 0xFF7B2AB3, text = 0xFFFFFFFF, shape = KeyShapeKind.CIRCLE.name),
                    "SPACE" to KeyOverride(background = 0xFFD9822B, text = 0xFF1B1C1E),
                ),
            ),
        ),
    ),
    looksPair(
        "theme_decal_section_title",
        off = looksWear(looksTheme),
        on = KbShot("", seed = {
            val star = looksStar()
            looksPut(
                looksTheme.copy(
                    decals = listOf(
                        DecalSpec(id = "a", image = star, x = 0.12f, y = 0.24f, scale = 0.2f, rotationDeg = -14f),
                        DecalSpec(id = "b", image = star, x = 0.86f, y = 0.66f, scale = 0.28f, rotationDeg = 18f),
                    ),
                ),
            )
        }),
    ),
    looksPair(
        "theme_custom_radii_title",
        off = looksWear(looksTheme),
        on = looksWear(looksTheme.copy(keyCornerRadiusDp = 24, modifierKeyCornerRadiusDp = 24, actionKeyCornerRadiusDp = 24)),
    ),
    gallery(
        "theme_layout_section_title",
        "=×0.5" to looksWear(looksTheme.copy(keyGapScale = 0.5f)),
        "=×2" to looksWear(looksTheme.copy(keyGapScale = 2f)),
    ),
    looksPair(
        "theme_custom_layout_title",
        off = looksWear(looksTheme),
        // The side padding is a share of the width, 0.3 at the most.
        on = looksWear(looksTheme.copy(keyHeightDp = 60, keyGapScale = 1.6f, sidePadScale = 0.04f, fontScale = 1.2f)),
    ),
    still("theme_material_section_title", looksWear(looksTheme.copy(keyMaterial = KeyMaterialSpec(kind = "WOOD")))),
    still(
        "theme_skin_section_title",
        looksWear(
            looksTheme.copy(
                keySkin = KeySkinSpec(
                    slots = mapOf(
                        "letter" to looksSlot("face"),
                        "special" to looksSlot("face"),
                        "enter" to looksSlot("accent"),
                        "space" to looksSlot("accent"),
                    ),
                ),
                keyBackground = 0xFF4B5563,
                modifierKeyBackground = 0xFF8A4B2F,
            ),
        ),
    ),
    looksPair(
        "theme_font_sound_section_title",
        off = looksWear(looksTheme),
        on = KbShot("", seed = {
            looksPut(looksTheme.copy(fontId = looksFont("SpaceGrotesk", "Space Grotesk"), boldKeyLabels = true))
        }),
        labels = "common_default" to "=Space Grotesk",
    ),
    looksPair(
        "theme_key_icons_section_title",
        off = looksWear(looksTheme),
        on = KbShot("", seed = {
            val star = looksStar()
            looksPut(looksTheme.copy(keyIcons = mapOf("key.shift" to star, "key.backspace" to star, "key.enter" to star)))
        }),
        labels = "common_default" to "common_custom",
    ),
    looksPair(
        "theme_key_override_gradient_title",
        off = looksKeyG(KeyOverride(background = 0xFF7B2AB3)),
        on = looksKeyG(KeyOverride(background = 0xFF7B2AB3, gradient = GradientSpec(listOf(0xFF7B2AB3, 0xFFFFB85C)))),
    ),
    looksPair(
        "theme_key_override_pressed_glow_strength_title",
        off = looksKeyG(KeyOverride(glow = 0xFF3DF5C6, glowDp = 14f, pressedGlow = 0xFF3DF5C6, pressedGlowStrength = 0.2f), looksTouchG),
        on = looksKeyG(KeyOverride(glow = 0xFF3DF5C6, glowDp = 14f, pressedGlow = 0xFF3DF5C6, pressedGlowStrength = 3f), looksTouchG),
        labels = "=20%" to "=300%",
    ),
    looksPair(
        "theme_key_override_glow_spill_title",
        off = looksKeyG(KeyOverride(glow = 0xFF3DF5C6, glowDp = 14f, glowSpill = 0f)),
        on = looksKeyG(KeyOverride(glow = 0xFF3DF5C6, glowDp = 14f, glowSpill = 1f)),
        labels = "=0%" to "=100%",
    ),
    looksPair(
        "theme_key_override_radius_title",
        off = looksKeyG(KeyOverride(background = 0xFF7B2AB3)),
        on = looksKeyG(KeyOverride(background = 0xFF7B2AB3, cornerRadiusDp = 28)),
    ),
    looksPair(
        "theme_key_override_label_size_title",
        off = looksKeyG(KeyOverride(background = 0xFF7B2AB3)),
        on = looksKeyG(KeyOverride(background = 0xFF7B2AB3, labelScale = 1.8f)),
    ),
    still(
        "theme_assets_sizes_section",
        KbShot("", seed = {
            looksPut(looksGlassy.copy(backgroundImage = looksPicture(2), keyTexture = looksPlate(), keyGapScale = 1.6f))
        }),
    ),
)

/** The theme editor: what moves, glows or answers a finger. */
private fun looksEditorEffects(): List<HelpShot> = listOf(
    clip(
        "theme_animation_section_title",
        looksWear(
            looksTheme.copy(
                boardGradient = GradientSpec(listOf(0xFF7B2AB3, 0xFF2979FF, 0xFFFF8A5C)),
                animation = ThemeAnimation.FLOW,
                animationSpeed = 3f,
            ),
            typed { record { hold(2600) } },
        ),
    ),
    still("theme_effect_section_title", looksBurst { copy(keyEffect = "STARS", keyEffectSpread = 1.4f) }),
    gallery(
        "theme_effect_color_title",
        "theme_effect_color_natural_label" to looksBurst { copy(keyEffectColor = "NATURAL") },
        "theme_effect_color_key_text_label" to looksBurst { copy(keyEffectColor = "KEY_TEXT") },
        "theme_effect_color_accent_label" to looksBurst { copy(keyEffectColor = "ACCENT") },
        "theme_effect_color_random_label" to looksBurst { copy(keyEffectColor = "RANDOM") },
    ),
    gallery(
        "theme_effect_gravity_title",
        "=-1" to looksBurst { copy(keyEffectGravity = -1f) },
        "=0" to looksBurst { copy(keyEffectGravity = 0f) },
        "=3" to looksBurst { copy(keyEffectGravity = 3f) },
    ),
    clip(
        "theme_board_effect_section_title",
        looksWear(
            looksTheme.copy(boardEffect = BoardEffectSpec(kind = "SNOW", intensity = 0.9f)),
            typed { record { hold(2600) } },
        ),
    ),
    looksPair(
        "theme_board_effect_reactive_title",
        // Faint until typed on, and keys that let it through: the glow is what a still can show.
        off = looksWear(looksReactive(0f), looksTypedFast),
        on = looksWear(looksReactive(1f), looksTypedFast),
        labels = "=0%" to "=100%",
    ),
    looksPair(
        "theme_board_effect_orb_spots_title",
        off = looksWear(
            looksTheme.copy(boardEffect = BoardEffectSpec(kind = "ORBS", colors = LightingPalette.DUSK.colors, intensity = 1f, speed = 0f)),
        ),
        on = looksWear(
            looksTheme.copy(
                boardEffect = BoardEffectSpec(
                    kind = "ORBS",
                    colors = LightingPalette.DUSK.colors,
                    intensity = 1f,
                    speed = 0f,
                    orbSpots = defaultOrbSpots(4),
                ),
            ),
        ),
    ),
    // Only an effect thrown by a press has this choice; each press takes one of its colours.
    gallery(
        "theme_board_effect_palette_title",
        "theme_board_effect_palette_rainbow_label" to
            looksWear(looksTheme.copy(boardEffect = BoardEffectSpec(kind = "PAINT", intensity = 1f)), looksTypedFast),
        "theme_lighting_palette_sky_label" to looksWear(
            looksTheme.copy(boardEffect = BoardEffectSpec(kind = "PAINT", colors = LightingPalette.SKY.colors, intensity = 1f)),
            looksTypedFast,
        ),
        "theme_lighting_palette_festival_label" to looksWear(
            looksTheme.copy(boardEffect = BoardEffectSpec(kind = "PAINT", colors = LightingPalette.FESTIVAL.colors, intensity = 1f)),
            looksTypedFast,
        ),
        "theme_lighting_palette_dusk_label" to looksWear(
            looksTheme.copy(boardEffect = BoardEffectSpec(kind = "PAINT", colors = LightingPalette.DUSK.colors, intensity = 1f)),
            looksTypedFast,
        ),
    ),
    looksPair(
        "theme_board_effect_keycap_wash_title",
        off = looksWear(
            looksTheme.copy(
                boardEffect = BoardEffectSpec(kind = "WATERCOLOR", colors = LightingPalette.CANDY.colors, intensity = 1f, keycapWash = false),
            ),
            looksTouchG,
        ),
        on = looksWear(
            looksTheme.copy(
                boardEffect = BoardEffectSpec(kind = "WATERCOLOR", colors = LightingPalette.CANDY.colors, intensity = 1f, keycapWash = true),
            ),
            looksTouchG,
        ),
    ),
    clip(
        "theme_lighting_section_title",
        looksWear(
            looksLighting(KeyLightingSpec(pattern = "WAVE", intensity = 1f, sizeDp = 12f, hueSpanDeg = 240f)),
            typed { record { hold(2600) } },
        ),
    ),
    gallery(
        "theme_lighting_color_mode_title",
        "theme_lighting_color_mode_fixed_label" to
            looksWear(looksLighting(KeyLightingSpec(pattern = "STEADY", target = "FACE", intensity = 1f, colorMode = "FIXED"))),
        "theme_lighting_color_mode_random_label" to
            looksWear(looksLighting(KeyLightingSpec(pattern = "STEADY", target = "FACE", intensity = 1f, colorMode = "RANDOM"))),
        "theme_lighting_color_mode_pastel_label" to
            looksWear(looksLighting(KeyLightingSpec(pattern = "STEADY", target = "FACE", intensity = 1f, colorMode = "PASTEL"))),
        "theme_lighting_palette_dusk_label" to looksWear(
            looksLighting(
                KeyLightingSpec(
                    pattern = "STEADY",
                    target = "FACE",
                    intensity = 1f,
                    colorMode = "PALETTE",
                    palette = LightingPalette.DUSK.colors,
                ),
            ),
        ),
    ),
    gallery(
        "theme_lighting_hue_span_title",
        "=0°" to looksWear(looksLighting(KeyLightingSpec(pattern = "STEADY", color = 0xFF2979FF, intensity = 1f, sizeDp = 12f, hueSpanDeg = 0f))),
        "=120°" to looksWear(looksLighting(KeyLightingSpec(pattern = "STEADY", color = 0xFF2979FF, intensity = 1f, sizeDp = 12f, hueSpanDeg = 120f))),
        "=360°" to looksWear(looksLighting(KeyLightingSpec(pattern = "STEADY", color = 0xFF2979FF, intensity = 1f, sizeDp = 12f, hueSpanDeg = 360f))),
    ),
    still("theme_touch_bloom_section_title", looksWear(looksTheme.copy(touchBloom = TouchBloomSpec(light = 1f, radiusDp = 130f, dip = 0.8f)), looksTouchG)),
    looksPair(
        "theme_touch_bloom_radius_title",
        off = looksWear(looksTheme.copy(touchBloom = TouchBloomSpec(light = 1f, radiusDp = 48f)), looksTimedG),
        on = looksWear(looksTheme.copy(touchBloom = TouchBloomSpec(light = 1f, radiusDp = 220f)), looksTimedG),
        labels = "=48 dp" to "=220 dp",
    ),
    looksPair(
        "theme_touch_bloom_dip_title",
        off = looksWear(looksTheme.copy(touchBloom = TouchBloomSpec(radiusDp = 140f, dip = 0f)), looksTimedG),
        on = looksWear(looksTheme.copy(touchBloom = TouchBloomSpec(radiusDp = 140f, dip = 1f)), looksTimedG),
        labels = "=0%" to "=100%",
    ),
    looksPair(
        "theme_motion_section_title",
        off = looksMotion(null),
        on = looksMotion(FontMotionSpec(trigger = "TOUCH", axes = mapOf("wght" to 900f), radiusDp = 150f, scale = 1.3f)),
    ),
    looksPair(
        "theme_motion_scale_title",
        off = looksMotion(FontMotionSpec(trigger = "TOUCH", axes = mapOf("wght" to 900f), radiusDp = 150f, scale = 1f)),
        on = looksMotion(FontMotionSpec(trigger = "TOUCH", axes = mapOf("wght" to 900f), radiusDp = 150f, scale = 1.8f)),
        labels = "=×1" to "=×1.8",
    ),
)

/** A finger on G, on keys lettered in a font whose weight can move. */
private fun looksMotion(motion: FontMotionSpec?): KbShot = looksTimedG.seededWith {
    looksPut(looksTheme.copy(fontId = looksFont("Inter", "Inter"), fontMotions = listOfNotNull(motion)))
}

/** The theme editor: the glass and the glide trail. */
private fun looksEditorGlass(): List<HelpShot> = listOf(
    gallery(
        "theme_glass_section_title",
        "theme_glass_preset_frosted" to looksGlass(FrostPreset.FROSTED),
        "theme_glass_preset_clear" to looksGlass(FrostPreset.CLEAR),
        "theme_glass_preset_mica" to looksGlass(FrostPreset.MICA),
        "theme_glass_preset_smoked" to looksGlass(FrostPreset.SMOKED),
        "theme_glass_preset_liquid" to looksGlass(FrostPreset.LIQUID),
    ),
    looksPair(
        "theme_glass_title",
        off = looksScene { copy(keyBackground = 0xFF303338, modifierKeyBackground = 0xFF222428) },
        on = looksGlass(),
    ),
    looksPair(
        "theme_glass_popup_blur_title",
        off = looksGlass(base = looksHoldA) { copy(frost = frost?.copy(blurBehindPopups = false, windowBlurRadiusDp = 40)) },
        on = looksGlass(base = looksHoldA) { copy(frost = frost?.copy(blurBehindPopups = true, windowBlurRadiusDp = 40)) },
        aboveDp = 140,
    ),
    looksPair(
        "theme_glass_fallback_title",
        off = looksWear(looksTheme.dressedForGlass(FrostPreset.FROSTED).withLooksFallback(0.3f)),
        on = looksWear(looksTheme.dressedForGlass(FrostPreset.FROSTED).withLooksFallback(1f)),
        labels = "=30%" to "=100%",
    ),
    looksPair("theme_glass_accent_board_title", off = looksAccentBoard(false), on = looksAccentBoard(true)),
    looksPair(
        "theme_glass_blur_board_title",
        off = looksGlass { copy(keyGapScale = 2f, frost = frost?.copy(blurBoard = false, backdropBlur = 25f)) },
        on = looksGlass { copy(keyGapScale = 2f, frost = frost?.copy(blurBoard = true, backdropBlur = 25f)) },
    ),
    looksPair(
        "theme_glass_backdrop_blur_title",
        off = looksGlass { copy(frost = frost?.copy(backdropBlur = 0f)) },
        on = looksGlass { copy(frost = frost?.copy(backdropBlur = 25f)) },
        labels = "=0" to "=25",
    ),
    looksPair(
        "theme_glass_rim_title",
        off = looksGlass { copy(frost = frost?.copy(rim = 0f)) },
        on = looksGlass { copy(frost = frost?.copy(rim = 1f)) },
        labels = "=0%" to "=100%",
    ),
    still(
        "theme_glide_trail_section_title",
        looksTrail(GlideTrailSpec(colors = TrailPalette.RAINBOW.colors, glow = 0.8f, sparkles = "SPARKLES"), looksFreshGlide),
    ),
    gallery(
        "theme_glide_trail_colors_title",
        "theme_glide_trail_colors_one_label" to looksTrail(GlideTrailSpec()),
        "theme_glide_trail_palette_rainbow_label" to looksTrail(GlideTrailSpec(colors = TrailPalette.RAINBOW.colors)),
        "theme_glide_trail_palette_neon_label" to looksTrail(GlideTrailSpec(colors = TrailPalette.NEON.colors)),
        "theme_glide_trail_palette_fire_label" to looksTrail(GlideTrailSpec(colors = TrailPalette.FIRE.colors)),
        "theme_glide_trail_palette_ocean_label" to looksTrail(GlideTrailSpec(colors = TrailPalette.OCEAN.colors)),
    ),
    looksPair(
        "theme_glide_trail_glow_title",
        off = looksTrail(GlideTrailSpec(colors = TrailPalette.NEON.colors, glow = 0f)),
        on = looksTrail(GlideTrailSpec(colors = TrailPalette.NEON.colors, glow = 1f)),
        labels = "=0%" to "=100%",
    ),
    gallery(
        "theme_glide_trail_sparkles_title",
        "theme_glide_trail_sparkles_stars_label" to looksSparkles("SPARKLES"),
        "theme_glide_trail_sparkles_sparks_label" to looksSparkles("SPARKS"),
        "theme_glide_trail_sparkles_confetti_label" to looksSparkles("CONFETTI"),
        "theme_glide_trail_sparkles_dust_label" to looksSparkles("DUST"),
        "theme_glide_trail_sparkles_mixed_label" to looksSparkles("MIXED"),
    ),
    looksPair(
        "theme_glide_trail_ring_title",
        off = looksWear(looksTheme.copy(glideTrail = GlideTrailSpec(colors = TrailPalette.NEON.colors)), looksTimedG),
        on = looksWear(
            looksTheme.copy(glideTrail = GlideTrailSpec(colors = TrailPalette.NEON.colors, ring = "PRESS", ringSizeDp = 110f)),
            looksTimedG,
        ),
        labels = "common_off" to "theme_glide_trail_ring_press_label",
    ),
    looksPair(
        "theme_glide_trail_lights_keys_title",
        off = looksLitGlide(false),
        on = looksLitGlide(true),
    ),
)

/**
 * A see-through board asked to stand on a blurred app, on a phone that can't
 * blur. The fallback counts only with no picture behind the glass, and with
 * none named the wallpaper steps in.
 */
private fun ThemeSpec.withLooksFallback(opacity: Float): ThemeSpec = copy(
    boardBackground = 0x332B5A9E,
    frost = frost?.copy(windowBlur = true, fallbackOpacity = opacity, backdrop = "NONE"),
)

private fun looksSparkles(kind: String) =
    looksTrail(GlideTrailSpec(colors = TrailPalette.GALAXY.colors, sparkles = kind, sparkleAmount = 2f), looksFreshGlide)

/** A theme with a faint aurora that typing drives by [reactive]. */
private fun looksReactive(reactive: Float) = looksTheme.copy(
    keyBackground = 0x80202126,
    modifierKeyBackground = 0x99181920,
    boardEffect = BoardEffectSpec(kind = "AURORA", intensity = 0.25f, reactive = reactive),
)

private fun looksLitGlide(on: Boolean) = looksWear(
    looksTheme.copy(
        glideTrail = GlideTrailSpec(lightsKeys = on),
        keyLighting = KeyLightingSpec(pattern = "KEY", target = "FILL", color = 0xFF3DF5C6, intensity = 1f, decayMs = 1500),
    ),
    looksFreshGlide,
)

/** Help pictures for themes, the toolbar, fonts, icons and accessibility: on the keyboard. */
internal val HELP_LOOKS: List<HelpShot> =
    looksThemeScreens() + looksEditorColours() + looksEditorKeys() + looksEditorEffects() + looksEditorGlass() + HELP_LOOKS_MORE

/** Help pictures for themes, the toolbar, fonts, icons and accessibility: in the settings app. */
internal val SCREENS_LOOKS: List<HelpScreen> = SCREENS_LOOKS_MORE
