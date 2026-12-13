package com.wasimaster.wmkeyboard.core.clock

import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.provider.Settings
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Picking and naming the sound an alarm or a timer rings with: one from the
 * phone's own list, or any audio file (#1791). A sound is kept as its address;
 * an empty one is silence.
 */
object ClockSounds {

    /** What a file picker is asked for. Some phones call an .ogg file an application of its own. */
    val FILE_TYPES: Array<String> = arrayOf("audio/*", "application/ogg")

    private val _picked = MutableSharedFlow<String>(extraBufferCapacity = 1)

    /** Sounds picked for the alarm in the keyboard's editor, from the activity that ran the picker. */
    val picked: SharedFlow<String> = _picked.asSharedFlow()

    fun offer(sound: String) {
        _picked.tryEmit(sound)
    }

    /** Android's own sound list, standing on [current]: null for the phone's default alarm sound, empty for silence. */
    fun phonePicker(current: String?): Intent {
        val default = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        return Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, default)
            .putExtra(
                RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                when {
                    current == null -> default
                    current.isEmpty() -> null
                    else -> Uri.parse(current)
                },
            )
    }

    /** What [phonePicker] came back with: a sound's address, or empty for silence. */
    fun pickedFrom(data: Intent?): String {
        val uri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        }
        return uri?.toString().orEmpty()
    }

    /** Whether [sound] is the phone's default alarm sound, whatever that is set to. */
    fun isPhoneDefault(sound: String): Boolean =
        sound == RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)?.toString()

    /**
     * Keeps the right to read a picked file past this run of the app, which is
     * when the alarm needs it. False when the app it came from grants no such
     * thing; the alarm then rings with the clock's own sound.
     */
    fun keep(context: Context, uri: Uri): Boolean =
        runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }.isSuccess

    /** The name of [sound], or null when it cannot be read: a file since deleted, or a sound the phone no longer has. */
    fun title(context: Context, sound: String): String? {
        val uri = runCatching { Uri.parse(sound) }.getOrNull() ?: return null
        return when (uri.authority) {
            Settings.AUTHORITY, MEDIA_AUTHORITY, null -> runCatching { RingtoneManager.getRingtone(context, uri)?.getTitle(context) }.getOrNull()
            // A ringtone's title is looked up in the media library, which
            // answers for a picked file with the tail of its address.
            else -> runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0)?.substringBeforeLast('.')?.takeIf { it.isNotBlank() } else null
                }
            }.getOrNull()
        }
    }

    private const val MEDIA_AUTHORITY = "media"
}
