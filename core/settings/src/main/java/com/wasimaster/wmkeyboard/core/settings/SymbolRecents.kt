package com.wasimaster.wmkeyboard.core.settings

/** How many symbols the Symbols tool's Recents keep. */
const val SYMBOL_RECENTS_MAX = 24

/**
 * The Symbols tool's Recents once [picked] (newest first) go in front of
 * [stored]: each symbol once, the oldest dropped past [SYMBOL_RECENTS_MAX].
 * The one rule for what the panel shows and what is written, so the row does
 * not change when a write lands.
 */
fun withSymbolRecents(picked: List<String>, stored: List<String>): List<String> =
    if (picked.isEmpty()) stored else (picked + stored).distinct().take(SYMBOL_RECENTS_MAX)
