package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection

/**
 * A [TextMeasurer] whose cache can be emptied: the strip's words and the key
 * bubbles' letters, each a laid-out line of about 2 KB.
 *
 * A TextMeasurer cannot let go of what it has laid out, and the composition
 * that holds one is only paused while the keyboard is hidden, so the last
 * field's words stayed laid out until the next. Here the measurer itself is
 * dropped and made again by the next line. That only works for whoever asks
 * for [measurer] when they measure: one kept from before the [release] keeps
 * its cache with it. Main thread only.
 */
@Stable // Compared by identity, and nothing in it is for a composition to observe.
internal class KeyboardTextCache(
    private val resolver: FontFamily.Resolver,
    private val density: Density,
    private val direction: LayoutDirection,
    private val size: Int,
) {
    private var made: TextMeasurer? = null

    val measurer: TextMeasurer
        get() = made ?: TextMeasurer(resolver, density, direction, size).also { made = it }

    /** Drops every layout held. Lines on screen keep their own. */
    fun release() {
        made = null
    }
}

/** Every [KeyboardTextCache] in a composition now, for the idle release to empty. Main thread only. */
internal object KeyboardTextCaches {

    private val live = ArrayList<KeyboardTextCache>()

    fun add(cache: KeyboardTextCache) {
        live += cache
    }

    fun remove(cache: KeyboardTextCache) {
        live -= cache
    }

    fun release() {
        live.forEach { it.release() }
    }
}

/** `rememberTextMeasurer`, with the same keys, for a cache [KeyboardTextCaches] can empty. */
@Composable
internal fun rememberKeyboardTextCache(size: Int): KeyboardTextCache {
    val resolver = LocalFontFamilyResolver.current
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val cache = remember(resolver, density, direction, size) { KeyboardTextCache(resolver, density, direction, size) }
    DisposableEffect(cache) {
        KeyboardTextCaches.add(cache)
        onDispose { KeyboardTextCaches.remove(cache) }
    }
    return cache
}
