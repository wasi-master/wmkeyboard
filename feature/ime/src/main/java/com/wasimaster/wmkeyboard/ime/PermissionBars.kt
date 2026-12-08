package com.wasimaster.wmkeyboard.ime

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.edit
import com.wasimaster.wmkeyboard.core.directboot.DirectBoot

/**
 * The tools' permission bars that were told "Don't ask again" (#1718): the
 * calendar's request to read events, the clock's three grants an alarm wants
 * and the gallery's two for photos it cannot see. A silenced bar stays away
 * until Settings > Tools > Show permission bars again; the tool still works
 * with what it has, and the system's own settings still grant the permission.
 *
 * One mechanism for every bar, keyed by the ids below, so a tool that grows
 * a bar of the same kind only needs an id here. Its own `SharedPreferences`
 * file for [BottomRowNoticePrefs]' reason: it records what the user has been
 * shown, not a setting to carry to another phone. Device-protected storage,
 * because the keyboard opens tools on the lock screen. The settings app and
 * the keyboard share the process, so the reset reaches an open panel at once
 * through [quiet]'s state.
 */
object PermissionBars {
    const val CALENDAR_READ = "calendar_read"
    const val CLOCK_EXACT = "clock_exact"
    const val CLOCK_FULL_SCREEN = "clock_full_screen"
    const val CLOCK_NOTIFICATIONS = "clock_notifications"
    const val GALLERY_PARTIAL = "gallery_partial"
    const val GALLERY_VIDEOS = "gallery_videos"

    private var prefs: SharedPreferences? = null
    private var state: MutableState<Set<String>>? = null

    private fun load(context: Context): MutableState<Set<String>> = state ?: synchronized(this) {
        state ?: run {
            val file = DirectBoot.deviceContext(context.applicationContext ?: context)
                .getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)
            prefs = file
            mutableStateOf(file.getStringSet(KEY_QUIET, emptySet()).orEmpty().toSet()).also { state = it }
        }
    }

    /** The silenced bars' ids. Read in a composable, a change recomposes it. */
    fun quiet(context: Context): Set<String> = load(context).value

    /** Silences the bar [id] for good, or until [reset]. */
    fun silence(context: Context, id: String) {
        val current = load(context)
        val next = current.value + id
        current.value = next
        prefs?.edit { putStringSet(KEY_QUIET, HashSet(next)) }
    }

    /** Brings every silenced bar back. */
    fun reset(context: Context) {
        load(context).value = emptySet()
        prefs?.edit { remove(KEY_QUIET) }
    }

    private const val FILE_NAME = "permission_bars"
    private const val KEY_QUIET = "quiet"
}
