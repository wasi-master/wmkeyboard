package com.wasimaster.wmkeyboard.app.lock

import android.content.Intent
import android.os.Bundle
import com.wasimaster.wmkeyboard.core.util.AppToast as Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.platform.LocalConfiguration
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.wasimaster.wmkeyboard.app.AppTheme
import com.wasimaster.wmkeyboard.app.rememberLiveSettings
import com.wasimaster.wmkeyboard.core.settings.DeviceForm
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.ime.lock.ToolLock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * The app lock's check in front of one of the keyboard's tools (#1811): the
 * fingerprint prompt, or the sheet for the app's own PIN, password or
 * pattern, over whatever app the keyboard is open in. A keyboard cannot put
 * either up itself, so it starts this and goes on when [ToolLock] hears the
 * answer.
 *
 * The window is empty and see-through; only the check is ever drawn. It never
 * turns with the phone by being rebuilt (see the manifest), so the check that
 * is up always answers to the activity that raised it.
 *
 * A bare [AppLock.authenticate], which opens nothing in the settings app, and
 * a lock that leaves that app's session alone: unlocking the clipboard over a
 * chat says nothing about the settings screens.
 */
class ToolUnlockActivity : FragmentActivity() {

    private var answered = false

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Brought back by Android with the keyboard's process gone: nothing is waiting.
        if (ToolLock.gate.asked == null) {
            answered = true
            finish()
            return
        }
        val repository = SettingsRepository(applicationContext)
        val appLock = BiometricAppLock(this, repository, endsSession = false)
        setContent {
            val stored = repository.settings.collectAsStateWithLifecycle(null as KeyboardSettings?)
            val deviceForm = DeviceForm.of(LocalConfiguration.current.smallestScreenWidthDp)
            val settings = rememberLiveSettings(stored, deviceForm) ?: return@setContent
            AppTheme(settings) { AppLockSecretPrompt(appLock) }
        }
        lifecycleScope.launch {
            // Which kind of check to raise is in the settings, read off the disk.
            appLock.config.first { it != null }
            // The settings have only just landed. Judged on what the lock knew
            // before them, a phone with no fingerprint and a PIN of the app's
            // own would look like one with nothing to ask for, and stand aside.
            appLock.refresh()
            // Asked again on the way back to the front, for a check that went
            // without an answer. One that is still up is left alone.
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                if (!answered) appLock.authenticate(::onResult)
            }
        }
    }

    /** Another locked tool asked for while this is up: the one check does for both. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    private fun onResult(result: AppLockResult) {
        if (answered) return
        if (result.explains) Toast.makeText(this, result.message, Toast.LENGTH_LONG).show()
        answer(result.succeeded)
    }

    private fun answer(passed: Boolean) {
        answered = true
        ToolLock.answered(passed)
        finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (!answered && !isChangingConfigurations) ToolLock.answered(false)
    }
}
