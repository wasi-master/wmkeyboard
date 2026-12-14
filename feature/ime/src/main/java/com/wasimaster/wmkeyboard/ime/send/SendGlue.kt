package com.wasimaster.wmkeyboard.ime.send

import com.wasimaster.wmkeyboard.core.support.Site
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import com.wasimaster.wmkeyboard.core.util.AppToast as Toast
import com.wasimaster.wmkeyboard.core.notify.NotificationIds
import com.wasimaster.wmkeyboard.core.notify.WmNotifications
import com.wasimaster.wmkeyboard.core.send.SendSink
import com.wasimaster.wmkeyboard.core.send.SendSinkFile
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.util.AppName
import com.wasimaster.wmkeyboard.ime.KeyboardClipboard
import com.wasimaster.wmkeyboard.ime.R
import com.wasimaster.wmkeyboard.ime.kdeconnect.KdeReceivedFiles
import java.io.OutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Where a received file is written: Downloads/WM Keyboard, the same place a
 * computer's files land, through the KDE Connect tool's sink. The protocol
 * module only knows a stream and a "done".
 */
internal class SendFileSink(context: Context) : SendSink {
    private val files = KdeReceivedFiles(context)

    override fun create(name: String, size: Long, type: String): SendSinkFile? {
        val target = files.create(FOLDER_LABEL, withExtension(name, type), size) ?: return null
        return object : SendSinkFile {
            override val stream: OutputStream = target.stream
            override fun finish(success: Boolean): String? = target.finish(success)
        }
    }

    /** A name with no extension gets one from its type, so the file opens in something. */
    private fun withExtension(name: String, type: String): String {
        if (name.contains('.') && !name.endsWith('.')) return name
        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(type) ?: return name
        return "$name.$ext"
    }

    private companion object {
        const val FOLDER_LABEL = "Send"
    }
}

/** How long [copySendLink] waits for the settings. A broadcast has about ten seconds in all. */
private const val SETTINGS_WAIT_MS = 5_000L

/**
 * Copies the link to an upload as the keyboard's panels copy: it stays off the
 * system clipboard while copies are private.
 *
 * A notification's button or a share can start the app before the keyboard is
 * running, and only the keyboard says whether copies are private. Until it has
 * said they are, the settings are asked, and no answer counts as yes. Nothing
 * could paste a private copy yet then, so the link isn't copied: a message
 * says so, and this returns false.
 */
suspend fun copySendLink(context: Context, url: String): Boolean {
    val app = context.applicationContext
    if (!KeyboardClipboard.isPrivate && asksForPrivateCopies(app) && !KeyboardClipboard.isPrivate) {
        Toast.makeText(app, R.string.ime_send_copy_private, Toast.LENGTH_LONG).show()
        return false
    }
    KeyboardClipboard.copy(app, url, "Send link")
    // Android says so itself only for a copy it was given.
    if (KeyboardClipboard.isPrivate) Toast.makeText(app, R.string.ime_applet_copied, Toast.LENGTH_SHORT).show()
    return true
}

private suspend fun asksForPrivateCopies(app: Context): Boolean = try {
    val settings = withTimeoutOrNull(SETTINGS_WAIT_MS) { SettingsRepository(app).settings.first() }
    // Whether incognito is on here and now is the keyboard's to say once it runs.
    val keyboardRunning = KeyboardClipboard.onPrivateCopy != null
    settings == null || settings.clipboard.privateCopies ||
        (!keyboardRunning && settings.incognito && settings.incognitoPrivateClipboard)
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    true
}

/**
 * The buttons on the tool's notifications: copy the link an upload ended
 * with, open the file a download ended with. Not exported.
 */
class SendActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            ACTION_COPY_LINK -> {
                val url = intent.getStringExtra(EXTRA_URL) ?: return
                val app = context.applicationContext
                val pending = goAsync()
                CoroutineScope(Dispatchers.Main.immediate).launch {
                    try {
                        // With the link not copied, the button stays for another try.
                        if (copySendLink(app, url)) WmNotifications.cancel(app, NotificationIds.SEND_UPLOAD)
                    } finally {
                        pending?.finish()
                    }
                }
            }
            ACTION_OPEN_FILE -> {
                val location = intent.getStringExtra(EXTRA_LOCATION) ?: return
                val type = intent.getStringExtra(EXTRA_TYPE) ?: "*/*"
                runCatching {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW)
                            .setDataAndType(Uri.parse(location), type)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
                WmNotifications.cancel(context, NotificationIds.SEND_RECEIVE)
            }
        }
    }

    companion object {
        const val ACTION_COPY_LINK = "com.wasimaster.wmkeyboard.send.COPY_LINK"
        const val ACTION_OPEN_FILE = "com.wasimaster.wmkeyboard.send.OPEN_FILE"
        const val EXTRA_URL = "url"
        const val EXTRA_LOCATION = "location"
        const val EXTRA_TYPE = "type"
    }
}

/**
 * "Send with WM Keyboard" in other apps' share sheets: an `activity-alias`
 * disabled in the manifest and switched on here while the tool is on and the
 * setting says so, so someone who never uses the tool never sees the entry.
 * The same dance as the KDE Connect tool's "Send to computer".
 */
object SendShareAlias {
    /** The settings app's screens for the tool. */
    const val HISTORY_ROUTE = "send/history"
    const val INSTANCES_ROUTE = "send/instances"

    /** The documentation site, whose `/open/#` page hands a `wmkeyboard://` link to the app from a camera scan. */
    val DOCS_BASE: String get() = Site.url()

    private var lastWanted: Boolean? = null

    /** Under whichever name the app goes by; a name change moves the entry itself ([AppName.follow]). */
    fun sync(context: Context, wanted: Boolean) {
        if (lastWanted == wanted) return
        runCatching {
            AppName.set(context, AppName.Entry.SEND, wanted)
            lastWanted = wanted
        }
    }
}
