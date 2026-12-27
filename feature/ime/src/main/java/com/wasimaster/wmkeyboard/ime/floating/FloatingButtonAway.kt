package com.wasimaster.wmkeyboard.ime.floating

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import com.wasimaster.wmkeyboard.core.accessibility.SystemButtons
import com.wasimaster.wmkeyboard.core.accessibility.SystemButtonsService
import com.wasimaster.wmkeyboard.core.settings.FloatingAction
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.settings.SummonButtonSettings
import com.wasimaster.wmkeyboard.core.util.AppToast
import com.wasimaster.wmkeyboard.ime.R
import com.wasimaster.wmkeyboard.ime.ui.CustomButtonFaces
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * The floating button while another keyboard is in use (Telegram 17095).
 * Android runs a keyboard's service only while it is the one in use, so the
 * button the keyboard draws goes as soon as another is picked. The system
 * buttons service runs all the same, and with **Stay with other keyboards**
 * on, the button is drawn for it here: the same button, in the same place.
 *
 * Most of what it does needs the keyboard. Pressing such an action makes WM
 * Keyboard the one in use again, and the action runs once it has started
 * ([takePending]). The system buttons and opening an app need no keyboard and
 * run as they are.
 */
object FloatingButtonAway {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var watchJob: Job? = null
    private var button: FloatingButton? = null

    private var pending: FloatingAction? = null
    private var pendingAt = 0L

    /** Dropped on the target or hidden: gone until the keyboard in use changes. */
    private var dismissed = false

    /** Waits for the system buttons service; nothing runs, and no setting is read, until it connects. */
    fun install(context: Context, repository: SettingsRepository) {
        if (!SystemButtonsService.canUseKeyboard) return
        val app = context.applicationContext
        SystemButtonsService.onChanged = { buttons ->
            scope.launch { if (buttons == null) stop() else start(app, repository, buttons) }
        }
    }

    /** The action pressed just before this keyboard was switched back to, once. */
    internal fun takePending(): FloatingAction? {
        val action = pending?.takeIf { SystemClock.uptimeMillis() - pendingAt < PENDING_MS }
        pending = null
        return action
    }

    private fun stop() {
        watchJob?.cancel()
        watchJob = null
        button?.hide()
        button = null
    }

    private fun start(app: Context, repository: SettingsRepository, buttons: SystemButtons) {
        stop()
        val host = AwayHost(app, repository, buttons)
        watchJob = scope.launch {
            val settings = repository.settings
                .map { it.summonButton to it.toolbox.customButtons }
                .distinctUntilChanged()
            val away = combine(keyboardInUse(app), ToolScreens.ready) { inUse, running ->
                !running && inUse.isNotEmpty() && !inUse.startsWith("${app.packageName}/")
            }.distinctUntilChanged()
            combine(settings, away, screen(app)) { (setting, custom), isAway, landscape -> Wanted(setting, custom, isAway, landscape) }
                .collectLatest { wanted ->
                    if (!wanted.away) dismissed = false
                    val setting = wanted.setting
                    val show = wanted.away && !dismissed && setting.enabled && setting.stayAway &&
                        !(setting.hideInLandscape && wanted.landscape)
                    if (!show) {
                        button?.hide()
                        return@collectLatest
                    }
                    CustomButtonFaces.buttons = wanted.custom
                    val shown = button ?: FloatingButton(app, host).also { button = it }
                    // Over the keys is this keyboard's own window, which is not there.
                    shown.update(setting.copy(overKeyboard = false), keyboardUp = false)
                    // The grant may come while the button waits for it.
                    awaitOverlayGrant(app)
                    shown.show(setting.xFraction, setting.yFraction)
                    shown.relayout()
                }
        }
    }

    /**
     * Returns once the app may draw over others. Nothing tells of the grant, so
     * it is asked for: every two seconds while the user may be in the settings
     * giving it, then once a minute, since a user who never does keeps this waiting for good.
     */
    private suspend fun awaitOverlayGrant(app: Context) {
        val eagerUntil = SystemClock.uptimeMillis() + GRANT_EAGER_MS
        while (!Settings.canDrawOverlays(app)) {
            delay(if (SystemClock.uptimeMillis() < eagerUntil) GRANT_CHECK_MS else GRANT_LATE_CHECK_MS)
        }
    }

    private class Wanted(
        val setting: SummonButtonSettings,
        val custom: List<com.wasimaster.wmkeyboard.core.settings.CustomButton>,
        val away: Boolean,
        val landscape: Boolean,
    )

    /** The keyboard in use, by its id, now and each time it changes. */
    private fun keyboardInUse(app: Context) = callbackFlow {
        fun read() = Settings.Secure.getString(app.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD).orEmpty()
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(read())
            }
        }
        app.contentResolver.registerContentObserver(
            Settings.Secure.getUriFor(Settings.Secure.DEFAULT_INPUT_METHOD),
            false,
            observer,
        )
        trySend(read())
        awaitClose { app.contentResolver.unregisterContentObserver(observer) }
    }.conflate().distinctUntilChanged()

    /** Whether the screen is sideways, now and at each turn. */
    private fun screen(app: Context) = callbackFlow {
        val listener = object : android.content.ComponentCallbacks {
            override fun onConfigurationChanged(newConfig: Configuration) {
                trySend(newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE)
            }

            @Deprecated("Deprecated in Java")
            override fun onLowMemory() = Unit
        }
        app.registerComponentCallbacks(listener)
        trySend(app.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)
        awaitClose { app.unregisterComponentCallbacks(listener) }
    }.conflate().distinctUntilChanged()

    private class AwayHost(
        private val app: Context,
        private val repository: SettingsRepository,
        private val buttons: SystemButtons,
    ) : FloatingButton.Host {

        override fun runFloatingAction(action: FloatingAction) {
            when (action) {
                is FloatingAction.System -> if (!buttons.press(action.button)) {
                    AppToast.makeText(app, R.string.ime_floating_system_failed, AppToast.LENGTH_SHORT).show()
                }
                is FloatingAction.App -> if (action.profile != null || !openApp(action.packageName)) switchBackFor(action)
                else -> switchBackFor(action)
            }
        }

        private fun openApp(name: String): Boolean {
            val intent = app.packageManager.getLaunchIntentForPackage(name) ?: return false
            return runCatching { app.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
        }

        /** WM Keyboard is the keyboard in use again, and runs [action] as it starts. */
        private fun switchBackFor(action: FloatingAction) {
            val id = app.getSystemService(InputMethodManager::class.java)
                ?.enabledInputMethodList?.firstOrNull { it.packageName == app.packageName }?.id
            pending = action
            pendingAt = SystemClock.uptimeMillis()
            if (id == null || !buttons.useKeyboard(id)) {
                pending = null
                AppToast.makeText(app, R.string.ime_floating_away_failed, AppToast.LENGTH_LONG).show()
            }
        }

        override fun floatingButtonMoved(xFraction: Float, yFraction: Float) {
            scope.launch { repository.setSummonButtonPosition(xFraction, yFraction) }
        }

        override fun floatingButtonDismissed() {
            dismissed = true
            button?.hide()
            AppToast.makeText(app, R.string.ime_floating_away_hidden, AppToast.LENGTH_SHORT).show()
        }
    }

    /** How long the switch back and the keyboard's start may take. */
    private const val PENDING_MS = 10_000L
    private const val GRANT_CHECK_MS = 2_000L
    private const val GRANT_EAGER_MS = 60_000L
    private const val GRANT_LATE_CHECK_MS = 60_000L
}
