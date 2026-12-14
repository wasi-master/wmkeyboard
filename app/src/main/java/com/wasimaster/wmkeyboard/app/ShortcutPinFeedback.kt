package com.wasimaster.wmkeyboard.app

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentSender
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.wasimaster.wmkeyboard.core.util.safeString
import com.wasimaster.wmkeyboard.core.util.AppToast as Toast
import androidx.core.content.pm.ShortcutManagerCompat
import com.wasimaster.wmkeyboard.R

/**
 * Says a home-screen icon was added (#1645). Android sends this once the
 * launcher has pinned it, and sends nothing when the user says no. The asking
 * itself says nothing about that: it succeeds as soon as the launcher has
 * been told.
 */
class ShortcutPinnedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val name = intent.getStringExtra(EXTRA_NAME) ?: return
        Toast.makeText(context, context.safeString(R.string.home_shortcut_added, name), Toast.LENGTH_SHORT).show()
    }

    companion object {
        private const val EXTRA_NAME = "name"

        /**
         * What Android sends once the icon for [id] is pinned. Null before
         * Android 8, where the compat library sends it whether or not an icon
         * was added; launchers of that age show a message of their own.
         */
        fun sender(context: Context, id: String, name: String): IntentSender? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
            val intent = Intent(context, ShortcutPinnedReceiver::class.java).putExtra(EXTRA_NAME, name)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            return PendingIntent.getBroadcast(context, id.hashCode(), intent, flags).intentSender
        }
    }
}

/**
 * Watches for a launcher that says nothing to a request for an icon (#1645).
 * Some phones keep home-screen icons behind a permission of their own and
 * drop the request without a word. A launcher that answers either puts its
 * question over [activity], which takes the focus away, or pins the icon.
 */
internal class ShortcutPinWatch private constructor(private val activity: Activity, private val id: String) : Runnable {

    private var checksLeft = CHECKS

    override fun run() {
        if (latest !== this) return
        if (activity.hasWindowFocus() && --checksLeft > 0) {
            main.postDelayed(this, CHECK_MS)
            return
        }
        latest = null
        if (!activity.hasWindowFocus() || isPinned()) return
        Toast.makeText(activity, R.string.home_shortcut_no_answer, Toast.LENGTH_LONG).show()
    }

    /** An icon that cannot be looked up counts as pinned: better silent than wrong. */
    private fun isPinned(): Boolean = runCatching {
        ShortcutManagerCompat.getShortcuts(activity, ShortcutManagerCompat.FLAG_MATCH_PINNED).any { it.id == id }
    }.getOrDefault(true)

    companion object {
        private const val CHECK_MS = 500L
        private const val CHECKS = 6

        /** Not the window's own queue: that drops the wait, and keeps the screen, if it closes first. */
        private val main = Handler(Looper.getMainLooper())

        /** The last icon asked for; a second tap starts the wait again. */
        private var latest: ShortcutPinWatch? = null

        /** Starts watching for an answer about [id]. Android 8 and up: before that nothing tells which icons are pinned. */
        fun start(context: Context, id: String) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val activity = generateSequence(context) { (it as? ContextWrapper)?.baseContext }
                .filterIsInstance<Activity>().firstOrNull() ?: return
            val watch = ShortcutPinWatch(activity, id)
            latest = watch
            main.postDelayed(watch, CHECK_MS)
        }
    }
}
