package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupPositionProvider

/*
 * Keeping a popup on the screen (#1456).
 *
 * Compose measures a popup, and tells its position provider how big the window
 * is, by the visible frame of the window it opens from. The floating box's
 * window has FLAG_LAYOUT_NO_LIMITS, so it can be pushed part way off the
 * screen, and Android gives such a window a frame of 20,000 px, or 200,000
 * since Android 12, whatever the screen's size. So a clip's menu in the box
 * was 440 dp wide on any phone, and the end of it was off the screen.
 */

/** No bigger than the screen, whatever window the popup opens from. Goes before any padding round its card. */
@Composable
internal fun Modifier.onScreenSize(): Modifier {
    val configuration = LocalConfiguration.current
    return sizeIn(maxWidth = configuration.screenWidthDp.dp, maxHeight = configuration.screenHeightDp.dp)
}

/**
 * This provider, kept on the screen where it opens from the floating box. A
 * popup's place is told from the corner of the box's window, so 0 is the
 * box's edge there, and the screen's far edge is nearer than the provider
 * thinks.
 */
@Composable
internal fun PopupPositionProvider.onScreenFromBox(): PopupPositionProvider {
    if (!LocalInFloatingBox.current) return this
    val view = LocalView.current
    return remember(this, view) {
        OnScreenPopupPosition(this) {
            val onScreen = IntArray(2)
            val inWindow = IntArray(2)
            view.getLocationOnScreen(onScreen)
            view.getLocationInWindow(inWindow)
            val metrics = view.resources.displayMetrics
            PopupScreen(
                window = IntOffset(onScreen[0] - inWindow[0], onScreen[1] - inWindow[1]),
                size = IntSize(metrics.widthPixels, metrics.heightPixels),
            )
        }
    }
}

/** The screen, and where on it the top-left corner of a popup's parent [window] is, in pixels. */
internal class PopupScreen(val window: IntOffset, val size: IntSize)

private class OnScreenPopupPosition(
    private val inner: PopupPositionProvider,
    private val screen: () -> PopupScreen,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val place = inner.calculatePosition(anchorBounds, windowSize, layoutDirection, popupContentSize)
        return keptOnScreen(place, popupContentSize, windowSize, screen())
    }
}

/**
 * [place], moved as little as keeps a popup of [popup]'s size on [screen].
 *
 * Only where [frame], the visible frame Compose was given, is far bigger than
 * the screen. A full-screen tool counts as a box too, but its window's frame
 * is a real one, and in split screen its display metrics are the window's, so
 * the place would be moved by how far down the screen the window is.
 */
internal fun keptOnScreen(place: IntOffset, popup: IntSize, frame: IntSize, screen: PopupScreen): IntOffset {
    if (frame.width <= screen.size.width * 2) return place
    return IntOffset(
        place.x.coerceAtMost(screen.size.width - popup.width - screen.window.x).coerceAtLeast(-screen.window.x),
        place.y.coerceAtMost(screen.size.height - popup.height - screen.window.y).coerceAtLeast(-screen.window.y),
    )
}

/**
 * A popup's icons: one line, or as many as they need, so none is cut off or
 * scrolled out of sight (#1456). They end at the thumb's side, and a part-full
 * last line does too.
 */
@Composable
internal fun PopupIcons(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.End) { content() }
}
