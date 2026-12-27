package com.wasimaster.wmkeyboard.core.media

import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.wasimaster.wmkeyboard.core.otp.NotificationOtpCapture
import com.wasimaster.wmkeyboard.core.otp.NotificationOtpMonitor
import kotlin.concurrent.thread

/**
 * The keyboard's one notification listener, worn by two features:
 *
 *  - The media-control tool needs the *grant*, not the notifications.
 *    [android.media.session.MediaSessionManager.getActiveSessions] and its
 *    change listener both demand the caller name an enabled notification
 *    listener component — the grant is the platform's gate for "this app may
 *    see and control other apps' media". For that feature this class stays
 *    what it always was: an empty stub.
 *
 *  - The one-time-code chip reads arriving notifications' text — on the
 *    device, in this process, never stored — to offer a verification code on
 *    the suggestion strip. That reading happens *only* while its setting is
 *    on, checked here per notification via [NotificationOtpCapture] because
 *    this module cannot see the settings repository. While it is off the
 *    listener is not even bound: it lets go as it connects, and keeps the
 *    grant, so nothing wakes this process for every notification on the phone.
 *
 * One class rather than one per feature because Android grants notification
 * access per component: a second listener would mean a second, near-identical
 * row on the system screen, and renaming this one would silently revoke the
 * grant existing users already gave. The disclosure copy for both features
 * (`strings_ui.xml`, `common_special_access_*`) names both uses.
 */
class MediaNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        if (!NotificationOtpCapture.isEnabled(this)) {
            // [followSetting] asks for it back.
            runCatching { requestUnbind() }
            return
        }
        instance = this
        // A code that came while nothing was listening is still in the shade.
        thread(name = "otp-shade-scan") { scanActive() }
    }

    override fun onListenerDisconnected() {
        if (instance === this) instance = null
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        // The gate lives out here, not in the monitor: while the code chip is
        // off this method must read nothing of the notification at all.
        if (!NotificationOtpCapture.isEnabled(this)) return
        NotificationOtpMonitor.process(this, sbn)
    }

    companion object {
        /**
         * The live listener, while the system has one bound. Kept so the
         * "clear the notification after use" option can cancel the code's
         * notification — cancellation is a listener method, and the IME
         * service has no other way to reach it.
         */
        @Volatile
        private var instance: MediaNotificationListener? = null

        /**
         * Looks for a code in the notifications already showing, on the same
         * gate as a posted one. A binder call: not for the main thread.
         */
        fun scanActive() {
            val listener = instance ?: return
            if (!NotificationOtpCapture.isEnabled(listener)) return
            // Throws when the system has just unbound the listener.
            val active = runCatching { listener.activeNotifications }.getOrNull() ?: return
            NotificationOtpMonitor.scan(listener, active)
        }

        /**
         * Binds the listener when the code chip is [on], and lets go of it when
         * it is not. The grant is untouched either way, and media control
         * needs no more than that.
         */
        fun followSetting(context: Context, on: Boolean) {
            if (!on) {
                val listener = instance ?: return
                // Forgotten here, not as it disconnects: the setting may be back on before that.
                instance = null
                runCatching { listener.requestUnbind() }
            } else if (instance == null) {
                // Asked without the grant too: letting go is remembered through losing it and getting
                // it back, and only this undoes it. Without the grant it binds nothing.
                runCatching { NotificationListenerService.requestRebind(ComponentName(context, MediaNotificationListener::class.java)) }
            }
        }

        /** Cancels the notification with [key], if the listener is connected. */
        fun dismissNotification(key: String) {
            runCatching { instance?.cancelNotification(key) }
        }
    }
}
