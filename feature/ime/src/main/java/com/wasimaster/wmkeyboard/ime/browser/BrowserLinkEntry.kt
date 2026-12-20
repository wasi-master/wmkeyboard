package com.wasimaster.wmkeyboard.ime.browser

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri

/**
 * The Browser tool as one of the apps Android offers for a web link tapped
 * in another app (Telegram 17696). An `<activity-alias>` of the tool's full
 * screen with a `VIEW` filter for http and https, off in the manifest and
 * switched on by **Open links from other apps** on the tool's page. As with
 * the tools' app-list entries, the component's state is the setting: Android
 * keeps it across updates and reboots, and nothing else stands behind it.
 *
 * The link waits here for the keyboard, which runs the full screen: the
 * screen opens it in a tab of its own as it comes up, even when the keyboard
 * only starts afterwards.
 */
object BrowserLinkEntry {
    /** The alias's name, in the manifest. Stored state: renaming it switches the setting off for everyone. */
    const val ALIAS = "com.wasimaster.wmkeyboard.app.BrowserLinkEntry"

    @Volatile
    private var waiting: String? = null

    private fun component(context: Context) = ComponentName(context.packageName, ALIAS)

    /** Whether Android offers the Browser tool for web links. */
    fun isOn(context: Context): Boolean = runCatching {
        context.packageManager.getComponentEnabledSetting(component(context)) ==
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
    }.getOrDefault(false)

    /** Off returns it to the manifest's default, which is off. */
    fun setOn(context: Context, on: Boolean) {
        runCatching {
            context.packageManager.setComponentEnabledSetting(
                component(context),
                if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,
                PackageManager.DONT_KILL_APP,
            )
        }
    }

    /** The web address [intent] carries, when it came through the alias; null for anything else. */
    fun linkOf(intent: Intent?): String? {
        if (intent?.component?.className != ALIAS) return null
        val data: Uri = intent.data ?: return null
        val scheme = data.scheme?.lowercase()
        return data.toString().takeIf { scheme == "http" || scheme == "https" }
    }

    /** Keeps [url] for the Browser tool's screen to open, the newest one only. */
    fun offer(url: String) {
        waiting = url
    }

    /** The link waiting to be opened, taken so it opens once. */
    internal fun take(): String? = waiting.also { waiting = null }

    /**
     * Whether a web link would come straight back here: the user picked
     * this app as the one that always opens them. The tool's own "open in
     * the phone's browser" has to go round it then.
     */
    internal fun answersLinks(context: Context): Boolean =
        context.packageManager
            .resolveActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com/")), PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName == context.packageName
}
