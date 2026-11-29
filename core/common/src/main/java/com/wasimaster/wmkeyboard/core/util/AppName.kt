package com.wasimaster.wmkeyboard.core.util

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
import android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED
import android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED

/**
 * Which name the app goes by, and the entries in other apps that carry it.
 *
 * About › Short app name is the state of the launcher's two aliases
 * (`LauncherName` in :app), and this reads it for everyone else. Besides the
 * icon, three entries in other apps have the name in their label (#1602): two
 * in the share sheet and one in the text selection menu. A manifest label
 * cannot change at run time, so each of them is a pair of aliases, one per
 * name, of which at most one is enabled.
 *
 * The application label, the keyboard's own label and the labels of the
 * services Android lists (accessibility, notifications, spell checker) belong
 * to components that cannot be swapped: the keyboard would stop being the
 * default one, and a service would lose its grant. Those keep the full name.
 */
object AppName {
    /** The short name, as the manifest's `app_name_short` has it. A name, so never translated. */
    const val SHORT = "WMK"

    /** `LauncherName.SHORT_ALIAS`: off its default exactly while the short name is on. */
    private const val LAUNCHER_SHORT_ALIAS = "com.wasimaster.wmkeyboard.app.LauncherShortName"

    /**
     * One entry named after the app. Never rename an alias: Android keeps the
     * enabled state, and share sheets their pins, by component name.
     */
    enum class Entry(val fullAlias: String, private val onInManifest: Boolean) {
        /** "Send with WM Keyboard" in the share sheet. */
        SEND("com.wasimaster.wmkeyboard.app.SendShareAlias", onInManifest = false),

        /** "Add to WM Keyboard clipboard" in the share sheet. */
        CLIP("com.wasimaster.wmkeyboard.app.ClipShareAlias", onInManifest = false),

        /** "WM Keyboard" in the text selection menu. */
        TEXT_ACTIONS("com.wasimaster.wmkeyboard.app.TextActionsSelectionMenu", onInManifest = true),
        ;

        /** The same entry under the short name. Always off in the manifest. */
        val shortAlias: String get() = fullAlias + "Short"

        /** Whether the manifest has [alias], one of the two, on. */
        fun manifestHas(alias: String): Boolean = onInManifest && alias == fullAlias
    }

    /** Whether the app goes by its short name. */
    fun isShort(context: Context): Boolean =
        runCatching { state(context, LAUNCHER_SHORT_ALIAS) != COMPONENT_ENABLED_STATE_DEFAULT }.getOrDefault(false)

    /** Whether [entry] is there at all, under either name. */
    fun isOn(context: Context, entry: Entry): Boolean =
        listOf(entry.fullAlias, entry.shortAlias).any { enabled(state(context, it), entry.manifestHas(it)) }

    /** Puts [entry] in other apps, or takes it out, under the name in use. */
    fun set(context: Context, entry: Entry, on: Boolean) {
        val short = isShort(context)
        val wanted = mapOf(entry.fullAlias to (on && !short), entry.shortAlias to (on && short))
        // The new one first, so the entry is never missing while it changes name.
        for ((alias, want) in wanted.entries.sortedByDescending { it.value }) {
            val inManifest = entry.manifestHas(alias)
            if (enabled(state(context, alias), inManifest) == want) continue
            context.packageManager.setComponentEnabledSetting(
                ComponentName(context.packageName, alias),
                stateFor(want, inManifest),
                PackageManager.DONT_KILL_APP,
            )
        }
    }

    /**
     * Moves every entry that is there over to the name in use: after the name
     * changed, and at a start, for whoever picked the short name in a version
     * that had only the icon to rename.
     */
    fun follow(context: Context) {
        for (entry in Entry.entries) runCatching { set(context, entry, isOn(context, entry)) }
    }

    /**
     * The name lists of components store [className] under: the full-name
     * alias for either of a pair, so a pinned share target stays pinned when
     * the name changes.
     */
    fun storedClass(className: String): String =
        Entry.entries.firstOrNull { it.shortAlias == className }?.fullAlias ?: className

    /** The half of the pair [component] belongs to that is enabled now; any other component as it is. */
    fun current(context: Context, component: ComponentName): ComponentName {
        if (component.packageName != context.packageName) return component
        val entry = Entry.entries.firstOrNull { it.fullAlias == component.className } ?: return component
        return if (isShort(context)) ComponentName(component.packageName, entry.shortAlias) else component
    }

    /** Whether a component in [state] is on, `default` being what the manifest says. */
    fun enabled(state: Int, inManifest: Boolean): Boolean = when (state) {
        COMPONENT_ENABLED_STATE_ENABLED -> true
        COMPONENT_ENABLED_STATE_DEFAULT -> inManifest
        else -> false
    }

    /** The state that makes a component [on]: its default where the manifest agrees. */
    fun stateFor(on: Boolean, inManifest: Boolean): Int = when {
        on == inManifest -> COMPONENT_ENABLED_STATE_DEFAULT
        on -> COMPONENT_ENABLED_STATE_ENABLED
        else -> COMPONENT_ENABLED_STATE_DISABLED
    }

    private fun state(context: Context, alias: String): Int =
        context.packageManager.getComponentEnabledSetting(ComponentName(context.packageName, alias))
}
