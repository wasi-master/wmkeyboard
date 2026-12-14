package com.wasimaster.wmkeyboard.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import com.wasimaster.wmkeyboard.core.util.AppToast as Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.ui.platform.LocalConfiguration
import androidx.core.content.IntentCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.settings.DeviceForm
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository

/**
 * "Add to My GIFs" in another app's share sheet (#1652), for a video: asks
 * which part of it to use over the app it came from, then makes the GIF
 * ([VideoGifFlow]). Nothing is made until the user says so.
 *
 * Reached only through the manifest's `VideoGifShareAlias`, which takes one
 * video and nothing else. Every other share target is left as it was. This
 * stays open until the GIF is done, because the other app lends the video to
 * this window. If it goes before then, the job stops ([SharedVideoWindow]).
 */
class VideoGifShareActivity : ComponentActivity() {

    // Made here, not by reflection, so R8 has nothing to keep for it.
    private val sharedWindow: SharedVideoWindow by viewModels {
        viewModelFactory { initializer { SharedVideoWindow() } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val shared = intent?.takeIf { it.action == Intent.ACTION_SEND }
            ?.let { IntentCompat.getParcelableExtra(it, Intent.EXTRA_STREAM, Uri::class.java) }
        val video = SharedUris.foreign(this, listOfNotNull(shared)).firstOrNull()
        if (video == null) {
            Toast.makeText(applicationContext, R.string.video_gif_error_unreadable, Toast.LENGTH_LONG).show()
            finish()
            return
        }
        // The job gets this and not the activity, which it would keep in memory.
        val lender = sharedWindow
        val repository = SettingsRepository(applicationContext)
        setContent {
            val stored = repository.settings
                .collectAsStateWithLifecycle(null as KeyboardSettings?)
            val deviceForm = DeviceForm.of(LocalConfiguration.current.smallestScreenWidthDp)
            val settings = rememberLiveSettings(stored, deviceForm) ?: return@setContent
            AppTheme(settings) {
                VideoGifFlow(listOf(video), lent = { lender.open }, onClose = ::finish)
            }
        }
    }
}

/**
 * Whether the window a video was shared to is still there. Turning the screen
 * makes the window again and keeps this. Anything else that ends the window
 * also ends this, even when Android may bring the window back later.
 */
internal class SharedVideoWindow : ViewModel() {

    /** Read by the job, on its own thread. */
    @Volatile
    var open: Boolean = true
        private set

    override fun onCleared() {
        open = false
    }
}
