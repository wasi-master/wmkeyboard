package com.wasimaster.wmkeyboard.app

import android.os.Build
import android.view.ViewTreeObserver
import android.view.Window
import android.view.WindowManager
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import java.util.WeakHashMap

/**
 * Tells the window not to pan for the keyboard while the calling screen is on
 * screen, for a screen that makes room for the keyboard itself with
 * `imePadding()` (a chat composer, a code editor, the keyboard test field).
 *
 * MainActivity leaves its soft input mode unset, which on a focused field means
 * the system pans the whole window up until the field clears the keyboard.
 * Every settings screen with a text field in a scrolling list relies on that.
 * A screen that also pads itself by the keyboard's inset gets both: the field
 * rises by the keyboard's height twice and ends up under the status bar with an
 * empty screen below it.
 *
 * What to set instead depends on who gets the keyboard's inset:
 *
 * * From Android 15 every window is edge to edge, and so is a window that
 *   called enableEdgeToEdge on an older one ([edgeToEdge]). The inset reaches
 *   the screen, so the window is set to adjustNothing. Not adjustResize: the
 *   window still pans under it, whenever the inset arrives before the screen
 *   has moved its field up. Android checks where the focused field is at that
 *   moment, finds it behind the keyboard and slides the window; a chat with a
 *   long transcript, whose frames are slower, lost that race some of the time.
 * * Before 15 the settings window fits the system bars, and such a window
 *   swallows every inset before the screens see one. Under adjustNothing the
 *   keyboard then covered the composer and nothing moved (#1806), so the
 *   window is set to adjustResize: it shrinks to end at the keyboard, and the
 *   screen's own `imePadding()` reads nothing and adds nothing.
 * * Before 11 only a resizing window is told about the keyboard at all.
 *
 * Counted per window, so two such screens overlapping during a transition hand
 * over cleanly, and the mode the window had before comes back once the last of
 * them is gone.
 */
@Composable
internal fun ResizeForKeyboard(edgeToEdge: Boolean = false) {
    val window = LocalContext.current.findActivity()?.window ?: return
    DisposableEffect(window) {
        SoftInputResize.acquire(window, SoftInputResize.adjustFor(Build.VERSION.SDK_INT, edgeToEdge))
        onDispose { SoftInputResize.release(window) }
    }
}

/**
 * Lets the dialog this is called in shrink to end at the keyboard instead of
 * being panned up behind it (#612). Called from inside the dialog's content.
 *
 * A dialog window is panned by default: on every layout Android checks the
 * focused view against the keyboard and slides the window until it clears.
 * For a Compose dialog the focused view is its whole content, so a text field
 * of several lines low in the dialog was slid up on each letter typed while
 * the field itself asked for its cursor line, and the box jumped with every
 * key, empty or not. Resized, the dialog sits above the keys and its own
 * scroll keeps the cursor line in view; the content should scroll.
 */
@Composable
internal fun DialogResizesForKeyboard() {
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window ?: return
    DisposableEffect(window) {
        val mode = window.attributes.softInputMode
        window.setSoftInputMode(
            (mode and WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST.inv()) or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE,
        )
        onDispose { }
    }
}

/**
 * Re-pans the window whenever the keyboard changes height, so a focused field
 * that was cleared once stays cleared (#679).
 *
 * The pan is ViewRootImpl's: on each draw it checks whether the focused view is
 * behind the keyboard, and for Compose that view is the whole AndroidComposeView,
 * whose getFocusedRect reports the focused node (the text field). But it only
 * re-checks after a layout pass; a draw with no layout keeps the old offset.
 * A field gets its first pan because focusing it lays out for a while (cursor,
 * label, ripple) while the keyboard comes up. Once that settles, a keyboard that
 * grows afterwards, a suggestion strip or toolbar row arriving with the field's
 * input, or one that came up late, changes the window's visible insets without
 * any layout, and the field stays where the old pan left it, under the keys.
 *
 * Asking the root view for a layout on every change of the keyboard's inset
 * makes ViewRootImpl look again. Nothing in Compose is dirty, so the pass is a
 * no-op apart from that. Harmless under [ResizeForKeyboard]: with adjustNothing
 * there are no visible insets to pan for, and a resized window already ends at
 * the keyboard.
 */
@Composable
internal fun RepanOnKeyboardResize() {
    val view = LocalView.current
    val density = LocalDensity.current
    val ime = WindowInsets.ime
    LaunchedEffect(view, density, ime) {
        snapshotFlow { ime.getBottom(density) }.collect { view.requestLayout() }
    }
}

/**
 * Back with the keyboard up puts the keyboard away and does nothing else
 * (Telegram, Priyanshu Mishra): the screen under it stays as it was, the way
 * Back behaves in any app that leaves it to the system.
 *
 * From Android 13 that order is a matter of who registered last. The keyboard's
 * own back callback is forwarded into this window when it comes up, at the same
 * priority as the screens' BackHandlers, and the newest of those wins. A
 * handler that switches on after the keyboard is already up (the theme editor's
 * docked preview, picking, a part's sheet, a search) went in on top of it, and
 * Back closed the screen's layer, or the screen, with the keyboard still open.
 * An overlay-priority callback, held only while the keyboard is showing, sits
 * above all of them. Before 13 Back reaches the keyboard first anyway.
 */
@Composable
internal fun ImeBackFirst() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val activity = LocalContext.current.findActivity() ?: return
    val view = LocalView.current
    DisposableEffect(activity, view) {
        val dispatcher = activity.onBackInvokedDispatcher
        val callback = OnBackInvokedCallback {
            WindowCompat.getInsetsController(activity.window, view).hide(WindowInsetsCompat.Type.ime())
        }
        var registered = false
        // Every layout, which is cheap to look at: the keyboard coming or going
        // changes the window's insets, and that lays the window out again.
        val listener = ViewTreeObserver.OnGlobalLayoutListener {
            val up = ViewCompat.getRootWindowInsets(view)?.isVisible(WindowInsetsCompat.Type.ime()) == true
            if (up && !registered) {
                dispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_OVERLAY, callback)
                registered = true
            } else if (!up && registered) {
                dispatcher.unregisterOnBackInvokedCallback(callback)
                registered = false
            }
        }
        view.viewTreeObserver.addOnGlobalLayoutListener(listener)
        onDispose {
            view.viewTreeObserver.removeOnGlobalLayoutListener(listener)
            if (registered) dispatcher.unregisterOnBackInvokedCallback(callback)
        }
    }
}

/**
 * Dark status and navigation bar icons over a [light] page, white ones over a
 * dark page (#1859).
 *
 * From Android 15 the window runs under both bars and they are see-through,
 * so the icons stand on the page itself. The window theme never says which
 * kind it wants, and the default is white: on a light page the clock, the
 * battery, every notification icon and the navigation buttons were invisible.
 * The page's own colours decide, since the app's theme mode can differ from
 * the phone's. Before 15 the bars have a dark colour of their own, where
 * white is right. A see-through window (the sheets) is left alone: what is
 * under the status bar there is the app behind it.
 */
@Composable
internal fun SystemBarIcons(light: Boolean) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
    val activity = LocalContext.current.findActivity() ?: return
    LaunchedEffect(activity, light) {
        val style = activity.theme.obtainStyledAttributes(intArrayOf(android.R.attr.windowIsTranslucent))
        val seeThrough = style.getBoolean(0, false)
        style.recycle()
        if (seeThrough) return@LaunchedEffect
        val window = activity.window
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = light
            isAppearanceLightNavigationBars = light
        }
    }
}

internal object SoftInputResize {
    private class Held(val before: Int, var count: Int)

    private val held = WeakHashMap<Window, Held>()

    /** The adjust mode for a screen that pads itself, on Android [sdk]; see [ResizeForKeyboard]. */
    fun adjustFor(sdk: Int, edgeToEdge: Boolean): Int {
        val told = sdk >= Build.VERSION_CODES.VANILLA_ICE_CREAM || (edgeToEdge && sdk >= Build.VERSION_CODES.R)
        return if (told) {
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
        } else {
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }
    }

    fun acquire(window: Window, adjust: Int) {
        val entry = held[window]
        if (entry != null) {
            entry.count++
            return
        }
        val before = window.attributes.softInputMode
        held[window] = Held(before, 1)
        window.setSoftInputMode((before and WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST.inv()) or adjust)
    }

    fun release(window: Window) {
        val entry = held[window] ?: return
        if (--entry.count > 0) return
        held.remove(window)
        window.setSoftInputMode(entry.before)
    }
}
