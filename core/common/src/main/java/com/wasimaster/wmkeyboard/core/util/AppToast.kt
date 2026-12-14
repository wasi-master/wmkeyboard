package com.wasimaster.wmkeyboard.core.util

import android.content.Context
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.annotation.RequiresApi
import androidx.annotation.StringRes
import androidx.core.content.edit

/**
 * Android's [Toast], with a way to leave the app's icon off it (#1735).
 *
 * Since Android 12 the system draws an app's icon into every toast it shows
 * for it, and there is no asking it not to. What an app can do is draw the
 * message itself. With the icon switched off ([setIcon]) that happens in one of
 * two places: as a panel of the keyboard's own window while the keyboard is up,
 * and as a toast with its own view while a screen of this app is in front,
 * which is the only time Android still takes one. A message with neither
 * behind it is the system's, icon included: a message that does not show is
 * worse than an icon.
 *
 * Named and shaped like [Toast], so a file uses it by importing it under that
 * name.
 */
class AppToast private constructor(
    private val context: Context,
    private val text: CharSequence,
    private val duration: Int,
) {
    private var shown: Toast? = null

    fun show() {
        if (!canHideIcon() || showsIcon(context)) return system(Toast.makeText(context, text, duration))
        val token = keyboardWindow?.invoke()
        when {
            StartedActivities.resumed > 0 -> system(withOwnView())
            token != null -> if (!overKeyboard(token)) system(Toast.makeText(context, text, duration))
            else -> system(Toast.makeText(context, text, duration))
        }
    }

    /** Takes the message down before its time. */
    fun cancel() {
        shown?.cancel()
        if (panelOwner === this) removePanel()
    }

    private fun system(toast: Toast) {
        shown = toast
        toast.show()
    }

    @RequiresApi(Build.VERSION_CODES.S)
    @Suppress("DEPRECATION")
    private fun withOwnView(): Toast = Toast(context).also {
        it.view = messageView(context, text)
        it.duration = duration
    }

    /** False when there is no drawing it here, and the system has to. */
    @RequiresApi(Build.VERSION_CODES.S)
    private fun overKeyboard(token: IBinder): Boolean {
        // The panel is taken down on the main thread, which only the thread
        // that put it up may do. Android's own toast takes any looper.
        if (Looper.myLooper() != Looper.getMainLooper()) return false
        val windows = context.getSystemService(WindowManager::class.java) ?: return false
        removePanel()
        val view = messageView(context, text)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_PANEL,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            this.token = token
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = view.dp(PANEL_BOTTOM_DP)
            windowAnimations = android.R.style.Animation_Toast
            setFitInsetsTypes(0)
        }
        if (runCatching { windows.addView(view, params) }.isFailure) return false
        panel = { runCatching { windows.removeView(view) } }
        panelOwner = this
        handler.postDelayed(dropPanel, if (duration == LENGTH_LONG) LONG_MS else SHORT_MS)
        return true
    }

    companion object {
        const val LENGTH_SHORT = Toast.LENGTH_SHORT
        const val LENGTH_LONG = Toast.LENGTH_LONG

        /** What Android does, and so what the app does until it is told otherwise. */
        const val DEFAULT_ICON = true

        private const val PREFS = "notifications"
        private const val KEY_ICON = "toast_icon"

        /** How long Android keeps a toast of each length up. */
        private const val SHORT_MS = 2_000L
        private const val LONG_MS = 3_500L

        /** Where Android puts a toast, over whatever is at the foot of the screen. */
        private const val PANEL_BOTTOM_DP = 64

        /**
         * The keyboard window's token while the keyboard is on the screen, and
         * null the rest of the time. Set by the keyboard service for as long as
         * it runs.
         */
        @Volatile
        var keyboardWindow: (() -> IBinder?)? = null

        private val handler by lazy { Handler(Looper.getMainLooper()) }
        private val dropPanel = Runnable { removePanel() }

        /** Takes down the message over the keyboard, of which there is one at a time. */
        private var panel: (() -> Unit)? = null
        private var panelOwner: AppToast? = null

        fun makeText(context: Context, text: CharSequence, duration: Int): AppToast = AppToast(context, text, duration)

        fun makeText(context: Context, @StringRes text: Int, duration: Int): AppToast =
            AppToast(context, context.getText(text), duration)

        /** Whether this Android puts the icon there in the first place. */
        @ChecksSdkIntAtLeast(api = Build.VERSION_CODES.S)
        fun canHideIcon(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

        fun showsIcon(context: Context): Boolean =
            runCatching { prefs(context).getBoolean(KEY_ICON, DEFAULT_ICON) }.getOrDefault(DEFAULT_ICON)

        fun setIcon(context: Context, on: Boolean) {
            runCatching { prefs(context).edit { putBoolean(KEY_ICON, on) } }
        }

        /**
         * Beside the notification switches, and in the same storage, for the
         * same reasons: every module shows messages and few can read the
         * settings, and the keyboard runs before the first unlock.
         */
        private fun prefs(context: Context) =
            context.applicationContext.createDeviceProtectedStorageContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        private fun removePanel() {
            handler.removeCallbacks(dropPanel)
            panel?.invoke()
            panel = null
            panelOwner = null
        }

        private fun View.dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

        /** The text on a pill in the system's own toast colours. */
        @RequiresApi(Build.VERSION_CODES.S)
        private fun messageView(context: Context, text: CharSequence): View = TextView(context).apply {
            val night = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
                Configuration.UI_MODE_NIGHT_YES
            this.text = text
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(
                context.getColor(
                    if (night) android.R.color.system_neutral1_50 else android.R.color.system_neutral1_900,
                ),
            )
            background = GradientDrawable().apply {
                cornerRadius = dp(24).toFloat()
                setColor(
                    context.getColor(
                        if (night) android.R.color.system_neutral1_800 else android.R.color.system_neutral1_50,
                    ),
                )
            }
            setPadding(dp(20), dp(13), dp(20), dp(13))
            maxWidth = resources.displayMetrics.widthPixels - dp(48)
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
    }
}
