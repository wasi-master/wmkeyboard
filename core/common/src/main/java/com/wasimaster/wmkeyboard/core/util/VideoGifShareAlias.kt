package com.wasimaster.wmkeyboard.core.util

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * "Add to My GIFs" in other apps' share sheets (#1652): the manifest's
 * `VideoGifShareAlias`, on there, which the switch under Tools › GIFs takes
 * away and brings back. The settings screen sets it as the switch moves, and
 * the keyboard whenever the stored value changes, which also covers a restore
 * or a sync. Never rename the alias: Android keeps its enabled state, and
 * share sheets their pins, by component name.
 */
object VideoGifShareAlias {
    const val NAME = "com.wasimaster.wmkeyboard.app.VideoGifShareAlias"

    /** Puts the entry in other apps' share sheets, or takes it out. Does nothing when it is that way already. */
    fun sync(context: Context, on: Boolean) {
        runCatching {
            val component = ComponentName(context.packageName, NAME)
            val packages = context.packageManager
            if (AppName.enabled(packages.getComponentEnabledSetting(component), inManifest = true) == on) return
            packages.setComponentEnabledSetting(component, AppName.stateFor(on, inManifest = true), PackageManager.DONT_KILL_APP)
        }
    }
}
