package com.wasimaster.wmkeyboard.core.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.os.Build
import android.view.accessibility.AccessibilityEvent
import com.wasimaster.wmkeyboard.core.settings.SystemButton

/**
 * Presses Android's own system buttons for the keyboard: the screenshot, for
 * the Screenshot tool and the floating button (#1148), and Back, recent apps,
 * the app drawer, the notification shade, quick settings, Home, the lock
 * screen and the power menu, for the floating button's system button
 * actions (#1170, #1171). A screenshot is the one
 * the power and volume keys take, and Android saves it and shows its own
 * preview.
 *
 * Android lets another app press those buttons only through an accessibility
 * service, as `performGlobalAction`. There is no other route.
 *
 * Its one power, and nothing else:
 *
 *  * it presses one of those buttons, and only when the user presses the
 *    tool or the floating button action bound to it;
 *  * with the floating button set to stay while another keyboard is in use,
 *    a press on that button makes WM Keyboard the keyboard in use again;
 *  * it reads nothing: no window content, no window list, and its events are
 *    ignored (it subscribes to none);
 *  * it injects no input and keeps nothing.
 *
 * Separate from [SplitScreenHelperService], [ScreenContextService] and
 * [TouchPassthroughService] on purpose: turning on split screen help or
 * screen reading must not also let the keyboard press system buttons, nor
 * the other way round. The split screen switch stays with its helper, which
 * also reads the window list to know whether split screen is up.
 */
class SystemButtonsService : AccessibilityService() {

    private val part = SystemButtons(this)

    override fun onServiceConnected() {
        super.onServiceConnected()
        current = part
    }

    override fun onDestroy() {
        if (current === part) current = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    companion object {
        /**
         * The connected buttons, from this service or the combined
         * [WMAccessibilityService], or null while neither is on.
         */
        @Volatile
        var current: SystemButtons? = null
            internal set(value) {
                field = value
                onChanged?.invoke(value)
            }

        /**
         * Told each time the buttons connect or go, for the floating button
         * kept up while another keyboard is in use: nothing else of this app
         * runs then. Set as the process starts.
         */
        @Volatile
        var onChanged: ((SystemButtons?) -> Unit)? = null

        /** Android 9 is where the screenshot action arrived; before it the Screenshot tool has nothing to press. */
        val supported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P

        /** Android 11 is where a service may switch the keyboard; see [SystemButtons.useKeyboard]. */
        val canUseKeyboard: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

        /**
         * Whether the user has turned the service on in Settings › Accessibility,
         * this one or the combined one standing in for it. Read from the secure
         * setting rather than [current], which is only set once the system has
         * bound it.
         */
        fun isEnabled(context: Context): Boolean = AccessibilityEntries.isOn(context, SystemButtonsService::class.java)
    }
}

/** What [SystemButtonsService] does, for whichever service hosts it. */
class SystemButtons internal constructor(private val host: AccessibilityService) {

    /**
     * Makes the keyboard with [id] the one in use (Android 11). False when
     * the system refused it, or before that. Only ever WM Keyboard, and only
     * on a press of the floating button kept up while another one is in use.
     */
    fun useKeyboard(id: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        return runCatching { host.softKeyboardController.switchToInputMethod(id) }.getOrDefault(false)
    }

    /** Presses Android's screenshot button. False when the system refused it, or before Android 9. */
    fun takeScreenshot(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        return runCatching { host.performGlobalAction(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT) }.getOrDefault(false)
    }

    /**
     * Presses [button] (#1170). False when the system refused it, or when
     * this Android has no such button for another app to press.
     */
    fun press(button: SystemButton): Boolean {
        if (!button.available) return false
        val action = when (button) {
            SystemButton.BACK -> AccessibilityService.GLOBAL_ACTION_BACK
            SystemButton.RECENTS -> AccessibilityService.GLOBAL_ACTION_RECENTS
            SystemButton.NOTIFICATIONS -> AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS
            SystemButton.QUICK_SETTINGS -> AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS
            SystemButton.HOME -> AccessibilityService.GLOBAL_ACTION_HOME
            SystemButton.POWER_DIALOG -> AccessibilityService.GLOBAL_ACTION_POWER_DIALOG
            SystemButton.LOCK_SCREEN -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN
            } else {
                return false
            }
            SystemButton.APP_DRAWER -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                AccessibilityService.GLOBAL_ACTION_ACCESSIBILITY_ALL_APPS
            } else {
                return false
            }
        }
        return runCatching { host.performGlobalAction(action) }.getOrDefault(false)
    }
}
