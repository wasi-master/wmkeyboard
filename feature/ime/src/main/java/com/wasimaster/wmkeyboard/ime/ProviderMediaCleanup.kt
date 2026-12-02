package com.wasimaster.wmkeyboard.ime

import android.content.Context
import com.wasimaster.wmkeyboard.core.tools.GifCollections
import java.io.File

/**
 * Keeps KLIPY's and GIPHY's media off the phone. Neither
 * lets an app keep copies of its GIFs: GIPHY's best practices forbid caching
 * its media or their addresses, and KLIPY's rules forbid a media cache of
 * the app's own without KLIPY's written approval.
 *
 * A GIF of theirs that is sent or copied is downloaded into a file of its
 * own ([ONCE_PREFIX]), which is never used for a second send and is deleted
 * once the app it went to has had time to read it ([sweep]). Their previews
 * skip the picture cache on the disk. And once, on the first start of a
 * version that does this, what older versions kept is deleted ([runOnce]).
 */
internal object ProviderMediaCleanup {

    /** How a file downloaded for one send or copy of a KLIPY or GIPHY GIF is named. */
    const val ONCE_PREFIX = "once_"

    /**
     * How long such a file stays. A chat app reads a sent GIF straight away,
     * and an hour leaves time to paste one that was copied.
     */
    const val ONCE_LIFE_MS = 60L * 60 * 1000

    /** How the media cache names a file it keeps for the next send of the same address. */
    private const val KEPT_PREFIX = "media_"

    /** Written once [runOnce] has done its work, under noBackupFilesDir. */
    private const val DONE_MARKER = "provider_media_cleanup_1"

    /** Deletes the [ONCE_PREFIX] files in [mediaDir] that are older than [ONCE_LIFE_MS]. */
    fun sweep(mediaDir: File, now: Long = System.currentTimeMillis()) {
        for (file in mediaDir.listFiles().orEmpty()) {
            if (file.name.startsWith(ONCE_PREFIX) && now - file.lastModified() > ONCE_LIFE_MS) file.delete()
        }
    }

    /**
     * At every start, [sweep]. The first time only, also: the favourites and
     * recent GIFs are read, which drops their KLIPY and GIPHY copies and the
     * addresses of their GIPHY GIFs ([GifCollections]); the media cache's
     * kept files go, since which provider each came from was never written
     * down; and [clearPictureCache] empties the previews' cache on the disk,
     * for the same reason. Each of those is a cache that fills again.
     * Blocking; call off the main thread, once credential storage is readable.
     */
    fun runOnce(context: Context, collections: GifCollections, clearPictureCache: () -> Unit) {
        val media = File(context.cacheDir, "media")
        sweep(media)
        val done = File(context.noBackupFilesDir, DONE_MARKER)
        if (done.exists()) return
        collections.favouriteIds()
        for (file in media.listFiles().orEmpty()) {
            if (file.name.startsWith(KEPT_PREFIX)) file.delete()
        }
        runCatching(clearPictureCache)
        runCatching { done.createNewFile() }
    }
}
