package com.wasimaster.wmkeyboard.docshots

/*
 * Every list of help pictures, joined: what HelpShots and HelpScreens render. A list by area
 * has the last word: a key it names is taken out of the older lists, so a
 * picture is redone by writing the new one.
 */

private val AREA_HELP_SHOTS: List<HelpShot> = HELP_GLIDE +
    HELP_TYPING +
    HELP_KEYS +
    HELP_LOOKS +
    HELP_LANGUAGES +
    HELP_VOICE +
    HELP_ASSIST +
    HELP_TOOLSA +
    HELP_TOOLSB +
    HELP_REST +
    HELP_RETRY

private val AREA_HELP_SCREENS: List<HelpScreen> = SCREENS_GLIDE + SCREENS_TYPING + SCREENS_KEYS + SCREENS_LOOKS + SCREENS_LANGUAGES + SCREENS_VOICE + SCREENS_ASSIST + SCREENS_TOOLSA + SCREENS_TOOLSB + SCREENS_REST + SCREENS_RETRY

private val AREA_KEYS: Set<String> = (AREA_HELP_SHOTS.map { it.key } + AREA_HELP_SCREENS.map { it.key }).toSet()

internal val ALL_HELP_SHOTS: List<HelpShot> = (HELP_SHOTS + HELP_SHOTS_2).filterNot { it.key in AREA_KEYS } + AREA_HELP_SHOTS

internal val ALL_HELP_SCREENS: List<HelpScreen> = HELP_SCREENS.filterNot { it.key in AREA_KEYS } + AREA_HELP_SCREENS
