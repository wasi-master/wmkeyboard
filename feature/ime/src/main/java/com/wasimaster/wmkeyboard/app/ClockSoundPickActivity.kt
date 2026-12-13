package com.wasimaster.wmkeyboard.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.wasimaster.wmkeyboard.core.clock.ClockSounds

/**
 * Invisible trampoline for an alarm's own sound, picked in the keyboard's
 * Clock tool (#1791): Android's sound list and its file picker are both
 * activity-result flows, which an input method cannot run. The same shape as
 * [VaultPickActivity].
 *
 * The pick goes back through [ClockSounds.picked] to the alarm still open in
 * the editor. A picked file's read grant is made persistable first.
 */
class ClockSoundPickActivity : ComponentActivity() {

    companion object {
        private const val EXTRA_FILE = "file"
        private const val EXTRA_CURRENT = "current"

        /** [file] picks a file; otherwise the phone's own list, standing on [current]. */
        fun intent(context: Context, file: Boolean, current: String?): Intent =
            Intent(context, ClockSoundPickActivity::class.java)
                .putExtra(EXTRA_FILE, file)
                .putExtra(EXTRA_CURRENT, current)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private val sounds = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) ClockSounds.offer(ClockSounds.pickedFrom(result.data))
        finish()
    }

    private val files = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            ClockSounds.keep(this, uri)
            ClockSounds.offer(uri.toString())
        }
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A restarted activity is already waiting on the picker it started.
        if (savedInstanceState != null) return
        val started = runCatching {
            if (intent.getBooleanExtra(EXTRA_FILE, false)) {
                files.launch(ClockSounds.FILE_TYPES)
            } else {
                sounds.launch(ClockSounds.phonePicker(intent.getStringExtra(EXTRA_CURRENT)))
            }
        }
        if (started.isFailure) finish()
    }
}
