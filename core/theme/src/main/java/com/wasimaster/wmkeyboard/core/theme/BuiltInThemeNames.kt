package com.wasimaster.wmkeyboard.core.theme

import com.wasimaster.wmkeyboard.theme.R

/*
 * The labels of the built-in themes, apart from the themes themselves in
 * ThemeSpec.kt: that file's class initialiser is held to a size in
 * app/dex-method-budget.txt, and these tables were a good part of it.
 *
 * Read them only through [builtInThemeNameRes] and [builtInThemeFamilyNameRes].
 * Those are in ThemeSpec.kt, so its initialiser, and with it every theme, has
 * run before these tables pull in the other theme files' own.
 */

/**
 * The name resource of every theme in [BuiltInThemes], keyed by the id of the
 * theme. The ids stay exactly as they are stored and as they are written into a
 * `.wmtheme.json` file; only the label on screen comes from the resource.
 *
 * The entries for [PaletteThemes] live next to those themes, in the same file.
 */
internal val BuiltInThemeNameRes: Map<String, Int> = mapOf(
    "builtin_ocean" to R.string.core_theme_builtin_ocean_label,
    "builtin_forest" to R.string.core_theme_builtin_forest_label,
    "builtin_sunset" to R.string.core_theme_builtin_sunset_label,
    "builtin_berry" to R.string.core_theme_builtin_berry_label,
    "builtin_crimson" to R.string.core_theme_builtin_crimson_label,
    "builtin_slate" to R.string.core_theme_builtin_slate_label,
    "builtin_pitch" to R.string.core_theme_builtin_pitch_label,
    "builtin_all_black" to R.string.core_theme_builtin_all_black_label,
    "builtin_snow" to R.string.core_theme_builtin_snow_label,
    "builtin_mint" to R.string.core_theme_builtin_mint_label,
    "builtin_rose" to R.string.core_theme_builtin_rose_label,
    "builtin_sand" to R.string.core_theme_builtin_sand_label,
    "builtin_nebula" to R.string.core_theme_builtin_nebula_label,
    "builtin_sunset_drift" to R.string.core_theme_builtin_sunset_drift_label,
    "builtin_aurora" to R.string.core_theme_builtin_aurora_label,
    "builtin_swell" to R.string.core_theme_builtin_swell_label,
    "builtin_deep_sea" to R.string.core_theme_builtin_deep_sea_label,
    "builtin_glacier" to R.string.core_theme_builtin_glacier_label,
    "builtin_bubble" to R.string.core_theme_builtin_bubble_label,
    "builtin_facet" to R.string.core_theme_builtin_facet_label,
    "builtin_frost" to R.string.core_theme_builtin_frost_label,
    "builtin_frost_wallpaper" to R.string.core_theme_builtin_frost_wallpaper_label,
    "builtin_frost_light" to R.string.core_theme_builtin_frost_light_label,
    "builtin_frost_liquid" to R.string.core_theme_builtin_frost_liquid_label,
) + WidgetThemeNameRes + ExpressiveThemeNameRes + PaletteThemeNameRes

/**
 * The family label of every built-in theme that heads one, keyed by the
 * parent's id — the counterpart of [ThemeSpec.familyName], which only custom
 * themes carry, so a built-in family's label can translate.
 */
internal val BuiltInThemeFamilyNameRes: Map<String, Int> = mapOf(
    "builtin_ocean" to R.string.core_theme_family_ocean_label,
    "builtin_snow" to R.string.core_theme_family_snow_label,
    "builtin_deep_sea" to R.string.core_theme_family_gradient_label,
    "builtin_frost" to R.string.core_theme_family_frost_label,
) + WidgetThemeFamilyNameRes + ExpressiveThemeFamilyNameRes + PaletteThemeFamilyNameRes
