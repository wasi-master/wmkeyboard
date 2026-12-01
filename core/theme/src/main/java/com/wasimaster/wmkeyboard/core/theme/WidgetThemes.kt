package com.wasimaster.wmkeyboard.core.theme

import com.wasimaster.wmkeyboard.theme.R

/*
 * The Expressive family (#1668): the look of Material 3 Expressive home-screen
 * widgets on a keyboard. What it takes from them is
 *
 * - one deep or pale container in the wallpaper's own colour, not a grey with
 *   a hint of it, with flat tiles on it: no borders, no shadows;
 * - one loud action (Enter here, the + pill on a widget) and a second accent
 *   from the far side of the palette (Delete);
 * - a few shapes from Material's library among plain rounded tiles, each with
 *   a job: a cookie on Enter, four lobes on Shift, pills and circles along the
 *   bottom. The letters stay plain, since a whole board of cookies is
 *   hard to read and leaves nothing to stand out.
 *
 * Not to be confused with [ExpressiveThemes], which are named after the
 * Expressive Keyboard project.
 */

/**
 * The colours one Expressive look is built from. Each is recorded as a shade
 * of one of the wallpaper's palettes ([roles]), and its stored value is that
 * same shade of a violet palette with a coral tertiary, which is what a phone
 * with no wallpaper palette draws.
 *
 * Shades rather than scheme roles, because the scheme's surfaces are nearly
 * grey and a widget's container is not. A shade is also a lightness, so the
 * contrast between two of them holds whatever the wallpaper is.
 *
 * Every value must be different: a colour is moved by its value, so two
 * shades that shared one would both follow the first.
 */
private class ExpressiveColors(
    val board: Long,
    val key: Long,
    val text: Long,
    val modifier: Long,
    val action: Long,
    val onAction: Long,
    val second: Long,
    val onSecond: Long,
    val pressed: Long,
    val popup: Long,
    val roles: Map<String, Long>,
)

private val ExpressiveLightColors = ExpressiveColors(
    board = 0xFFE9DDFF,
    key = 0xFFFDFCFF,
    text = 0xFF1D1146,
    modifier = 0xFFCDC1E5,
    action = 0xFF644FAB,
    onAction = 0xFFFFFFFF,
    second = 0xFFFFB4AA,
    onSecond = 0xFF69000A,
    pressed = 0xFFB79BFF,
    popup = 0xFFD1BCFF,
    roles = mapOf(
        wallpaperToneKey("primary", 90) to 0xFFE9DDFF,
        wallpaperToneKey("primary", 99) to 0xFFFDFCFF,
        wallpaperToneKey("primary", 10) to 0xFF1D1146,
        wallpaperToneKey("secondary", 80) to 0xFFCDC1E5,
        wallpaperToneKey("primary", 40) to 0xFF644FAB,
        wallpaperToneKey("primary", 100) to 0xFFFFFFFF,
        wallpaperToneKey("tertiary", 80) to 0xFFFFB4AA,
        wallpaperToneKey("tertiary", 20) to 0xFF69000A,
        wallpaperToneKey("primary", 70) to 0xFFB79BFF,
        wallpaperToneKey("primary", 80) to 0xFFD1BCFF,
    ),
)

private val ExpressiveDarkColors = ExpressiveColors(
    board = 0xFF1D1146,
    key = 0xFF3C2C83,
    text = 0xFFF4EEFF,
    modifier = 0xFF574D6D,
    action = 0xFFD1BCFF,
    onAction = 0xFF33206F,
    second = 0xFFFFB4AA,
    onSecond = 0xFF69000A,
    pressed = 0xFF725BB9,
    popup = 0xFF644FAB,
    roles = mapOf(
        wallpaperToneKey("primary", 10) to 0xFF1D1146,
        wallpaperToneKey("primary", 25) to 0xFF3C2C83,
        wallpaperToneKey("primary", 95) to 0xFFF4EEFF,
        wallpaperToneKey("secondary", 35) to 0xFF574D6D,
        wallpaperToneKey("primary", 80) to 0xFFD1BCFF,
        wallpaperToneKey("primary", 20) to 0xFF33206F,
        wallpaperToneKey("tertiary", 80) to 0xFFFFB4AA,
        wallpaperToneKey("tertiary", 20) to 0xFF69000A,
        wallpaperToneKey("primary", 45) to 0xFF725BB9,
        wallpaperToneKey("primary", 40) to 0xFF644FAB,
    ),
)

/**
 * The shaped keys. The library shapes stretch to the key they are on, so the
 * cookie and the four lobes go only on the keys that are close to square on a
 * phone; the one-unit keys of the bottom row take circles, which do not
 * stretch.
 */
private fun expressiveKeys(c: ExpressiveColors): Map<String, KeyOverride> {
    val pill = KeyOverride(shape = KeyShapeKind.PILL.name)
    val circle = KeyOverride(shape = KeyShapeKind.CIRCLE.name)
    val mark = circle.copy(background = c.modifier, text = c.text)
    return mapOf(
        "SHIFT" to KeyOverride(shape = KeyShapeKind.COOKIE_4.name),
        "DELETE" to pill.copy(background = c.second, text = c.onSecond),
        "ENTER" to KeyOverride(shape = KeyShapeKind.COOKIE.name),
        "SPACE" to pill,
        "SYMBOLS" to pill,
        "LETTERS" to pill,
        "LANGUAGESWITCH" to circle,
        "EMOJI" to circle,
        "," to mark,
        "." to mark,
    )
}

private fun expressive(
    id: String,
    name: String,
    dark: Boolean,
    c: ExpressiveColors,
    variants: List<ThemeSpec> = emptyList(),
): ThemeSpec = ThemeSpec(
    id = id,
    name = name,
    dark = dark,
    boardBackground = c.board,
    keyBackground = c.key,
    keyText = c.text,
    modifierKeyBackground = c.modifier,
    modifierKeyText = c.text,
    enterKeyBackground = c.action,
    enterKeyText = c.onAction,
    // Not an inverted press: an armed Ctrl wears this fill under its ordinary
    // label, so the label has to stay readable on it.
    pressedKeyBackground = c.pressed,
    accent = c.action,
    popupBackground = c.popup,
    popupText = c.text,
    popupSelectedBackground = c.action,
    popupSelectedText = c.onAction,
    toolbarIcon = c.text,
    toolCircleBackground = c.key,
    toolCircleActiveBackground = c.action,
    toolCircleActiveIcon = c.onAction,
    chipBackground = c.key,
    chipText = c.text,
    suggestionText = c.text,
    keyShape = KeyShapeKind.ROUNDED,
    keyCornerRadiusDp = 16,
    keyOverrides = expressiveKeys(c),
    popupShape = KeyShapeKind.ROUNDED.name,
    popupCornerRadiusDp = 20,
    toolShape = KeyShapeKind.CIRCLE.name,
    chipShape = KeyShapeKind.PILL.name,
    cardShape = KeyShapeKind.ROUNDED.name,
    chipCornerRadiusDp = 20,
    // Material 3 Expressive's emphasised type.
    boldKeyLabels = true,
    // The pressed key widens and springs back, as a button in an Expressive
    // button group does. No light: the widgets are flat.
    touchBloom = TouchBloomSpec(light = 0f, dip = 0.5f, wobble = 0.6f, motion = KeyPressMotion.JELLY.name),
    glideTrail = GlideTrailSpec(colors = listOf(c.second, c.action)),
    followWallpaper = true,
    wallpaperRoles = c.roles,
    variants = variants,
)

/** The Expressive family, light look first. */
internal val ExpressiveWidgetTheme: ThemeSpec = expressive(
    id = "builtin_expressive",
    name = "Expressive",
    dark = false,
    c = ExpressiveLightColors,
    variants = listOf(
        expressive("builtin_expressive_dark", "Expressive dark", dark = true, c = ExpressiveDarkColors),
    ),
)

internal val WidgetThemeNameRes: Map<String, Int> = mapOf(
    "builtin_expressive" to R.string.core_theme_builtin_expressive_label,
    "builtin_expressive_dark" to R.string.core_theme_builtin_expressive_dark_label,
)

internal val WidgetThemeFamilyNameRes: Map<String, Int> = mapOf(
    "builtin_expressive" to R.string.core_theme_family_expressive_label,
)
