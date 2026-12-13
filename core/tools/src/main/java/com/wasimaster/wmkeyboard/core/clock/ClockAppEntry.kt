package com.wasimaster.wmkeyboard.core.clock

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.AlarmClock
import com.wasimaster.wmkeyboard.core.debug.DebugLog
import kotlin.concurrent.thread

/**
 * The clock tool as the phone's clock app (#1797).
 *
 * A tap on the clock in the notification shade starts the next alarm's own
 * screen when an alarm is set, and Android's "show the alarms" intent when none
 * is. With every clock app on the phone switched off, nothing answered the
 * second one and the shade only closed onto the home screen.
 *
 * [ALIAS] answers it, and is off in the manifest. It is on only while no other
 * app does: beside the phone's own clock app it would turn one tap into a
 * chooser for everybody who has both. So its state follows what is installed,
 * looked at as the process starts, as the clock opens, and as an app is
 * installed, removed or switched off, and it is nobody's setting.
 */
object ClockAppEntry {

    /** The alias of the app's tool screen that answers Android's intent. Not named like a tool's app-list entry. */
    const val ALIAS = "com.wasimaster.wmkeyboard.app.ClockAppEntry"

    /** Whether an app other than this one shows alarms when Android asks. */
    fun hasOtherClockApp(context: Context): Boolean {
        // Both flags: before the first unlock the plain query leaves out the
        // apps that cannot run yet, and the phone's clock could be one.
        val flags = PackageManager.MATCH_DEFAULT_ONLY or
            PackageManager.MATCH_DIRECT_BOOT_AWARE or PackageManager.MATCH_DIRECT_BOOT_UNAWARE
        return context.packageManager.queryIntentActivities(Intent(AlarmClock.ACTION_SHOW_ALARMS), flags)
            .any { it.activityInfo?.packageName != context.packageName }
    }

    /** Puts [ALIAS] in step with the phone's apps, off the main thread. Free for anyone who never used the clock. */
    fun sync(context: Context) {
        val app = context.applicationContext ?: context
        if (!ClockStore.exists(app)) return
        thread(name = "clock-entry", isDaemon = true) {
            runCatching { apply(app) }.onFailure { DebugLog.e("Clock", "clock entry not updated", it) }
        }
    }

    private fun apply(context: Context) {
        val component = ComponentName(context.packageName, ALIAS)
        val on = context.packageManager.getComponentEnabledSetting(component) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        val wanted = !hasOtherClockApp(context)
        if (on == wanted) return
        context.packageManager.setComponentEnabledSetting(
            component,
            if (wanted) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,
            PackageManager.DONT_KILL_APP,
        )
    }
}
