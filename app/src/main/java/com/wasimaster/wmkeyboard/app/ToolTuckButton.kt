package com.wasimaster.wmkeyboard.app

import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.wasimaster.wmkeyboard.app.lock.AppLockTargets
import com.wasimaster.wmkeyboard.app.lock.LocalAppLock
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Remove
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.ime.R as ImeR
import com.wasimaster.wmkeyboard.ime.floating.ToolScreens

/**
 * The bar's button on the screens the clock, the notes and the to-do list
 * have of their own here (#1571): [tool] goes to its floating box, tucked
 * into the side of the screen, and the app steps back to what was behind it.
 * The other tools have the same button on [ToolShortcutActivity].
 *
 * Not there while the keyboard isn't running, as the box is its window, nor
 * while [route] is behind the app lock or its extension is off.
 */
@Composable
internal fun ToolTuckButton(tool: ToolbarTool, route: String) {
    val ready by ToolScreens.ready.collectAsState()
    val screen = remember(tool) { ToolScreens.session(tool) } ?: return
    if (!ready || !screen.canFloat || extensionRedirect(route, LocalExtensions.current) != null) return
    if (routeLocked(route)) return
    val context = LocalContext.current
    IconButton(onClick = { if (screen.float(tucked = true)) context.findActivity()?.moveTaskToBack(true) }) {
        Icon(Icons.Outlined.Remove, contentDescription = stringResource(ImeR.string.ime_applet_tuck))
    }
}

/** Whether the app lock shuts [route] right now, kept live. */
@Composable
private fun routeLocked(route: String): Boolean {
    val target = AppLockTargets.screen(route) ?: return false
    val lock = LocalAppLock.current
    // What the lock's answer is made of, read so that a change asks again.
    lock.config.collectAsState().value
    lock.status.collectAsState().value
    return lock.isLocked(target)
}
