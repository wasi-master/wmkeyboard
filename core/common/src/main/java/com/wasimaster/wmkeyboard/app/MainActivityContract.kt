package com.wasimaster.wmkeyboard.app

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * How library modules (the IME service in particular) launch the settings
 * activity without a compile-time dependency on the :app module above them.
 * The component is named as a string; the manifest entry and MainActivity's
 * companion constants both key off these values, so they cannot drift apart
 * without one of them failing to resolve.
 */
object MainActivityContract {
    const val CLASS_NAME = "com.wasimaster.wmkeyboard.app.MainActivity"

    /** A [com.wasimaster.wmkeyboard.core.settings.ToolbarTool].name to open the settings page for. */
    const val EXTRA_OPEN_TOOL = "open_tool"

    /**
     * A settings navigation route to open directly (e.g. "themes",
     * "typing/corrections", "tool/CLIPBOARD").
     *
     * Checked against the app's route allowlist before it is used, so an
     * unknown route opens nothing rather than throwing. The same routes are
     * addressable as `wmkeyboard://settings/<route>` links.
     */
    const val EXTRA_OPEN_ROUTE = "open_route"

    /**
     * One row on that screen, named by the resource name of its title (e.g.
     * "typing_autocorrect_title"). The row scrolls itself into view and pulses
     * once; nothing is toggled.
     *
     * Valid on its own: with no [EXTRA_OPEN_ROUTE] the app looks the row up in
     * its settings index and opens whichever screen holds it.
     */
    const val EXTRA_OPEN_SETTING = "open_setting"

    /**
     * True: open the favourites list (#898) over whichever screen is showing,
     * for a custom button that jumps to it (#1236). Nothing opens where the
     * favourites button is switched off.
     */
    const val EXTRA_OPEN_FAVOURITES = "open_favourites"

    fun intent(context: Context): Intent =
        Intent()
            .setClassName(context, CLASS_NAME)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /**
     * The settings activity, pointed at one screen and optionally at one row
     * on it. Both are named as strings and validated on arrival, so a caller
     * built against an older version can name a screen this one no longer has
     * without breaking anything.
     */
    fun intent(context: Context, route: String?, setting: String? = null): Intent =
        intent(context).apply {
            route?.takeIf { it.isNotEmpty() }?.let { putExtra(EXTRA_OPEN_ROUTE, it) }
            setting?.takeIf { it.isNotEmpty() }?.let { putExtra(EXTRA_OPEN_SETTING, it) }
        }

    /** The activity that opens a keyboard tool outside the keyboard, full screen where it can. */
    const val TOOL_CLASS_NAME = "com.wasimaster.wmkeyboard.app.ToolShortcutActivity"

    /** The address scheme that makes each tool opened that way a document, and so a task, of its own. */
    const val TOOL_SCHEME = "wmkeyboard-tool"

    /** The tool's [com.wasimaster.wmkeyboard.core.settings.ToolbarTool].name, beside the address. */
    const val EXTRA_TOOL = "tool"

    /**
     * The start of each tool's app-list entry, an activity alias named this
     * plus the tool's name. Stored state: a rename drops every tool the user
     * had in the app list. The keyboard's app launcher lists them too (#1757).
     */
    const val TOOL_ALIAS_PREFIX = "com.wasimaster.wmkeyboard.tool."

    /**
     * Opens the tool named [toolName] the way its home screen icon does: full
     * screen, run by the keyboard. For a module that cannot see the app's
     * activity, such as the clock's "next alarm" in the shade (#1734).
     */
    fun toolIntent(context: Context, toolName: String): Intent =
        Intent(Intent.ACTION_VIEW, Uri.parse("$TOOL_SCHEME:$toolName"))
            .setClassName(context, TOOL_CLASS_NAME)
            .putExtra(EXTRA_TOOL, toolName)
}
