package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.netlog.InternetPermission
import com.wasimaster.wmkeyboard.core.netlog.NetSource
import com.wasimaster.wmkeyboard.core.tools.CommonsClient
import com.wasimaster.wmkeyboard.core.tools.GifCollections
import com.wasimaster.wmkeyboard.core.tools.GifItem
import com.wasimaster.wmkeyboard.core.tools.GifSaving
import com.wasimaster.wmkeyboard.core.tools.ToolHttp
import com.wasimaster.wmkeyboard.core.tools.offlinegif.OfflineGifPacks
import com.wasimaster.wmkeyboard.core.tools.offlinegif.OfflineGifPacks.SaveResult
import java.io.File
import java.io.IOException

/**
 * Takes an online GIF from the panel and saves it among the offline GIFs
 * (#1640). Everything here reads files or the network: call it off the main
 * thread.
 */
internal class OfflineGifSaver(
    private val filesDir: File,
    private val cacheDir: File,
    private val collections: GifCollections,
    /** What the pack is called when the first GIF makes it. */
    private val packName: () -> String,
) {

    /**
     * Saves [shown], a GIF as the panel has it. [stillWanted] is asked once
     * more when the file is here, before anything is kept. Never throws.
     */
    fun save(
        shown: GifItem,
        onProgress: ((Long, Long) -> Unit)? = null,
        stillWanted: () -> Boolean = { true },
    ): SaveResult {
        if (OfflineGifPacks.savedFile(shown) != null) return SaveResult.ALREADY_SAVED
        val copy = fileOf(shown)
        // A favourite shown from its copy has that file's address. What is
        // stored with the saved GIF is the provider's.
        val item = credited(if (copy != null) collections.provided(shown) else shown) ?: return SaveResult.FAILED
        if (copy != null) return OfflineGifPacks.saveGif(filesDir, item, copy, packName())
        if (!InternetPermission.granted) return SaveResult.FAILED
        // The download and the copy made of it are on the phone together for a moment.
        val room = OfflineGifPacks.roomForGif(filesDir) / 2
        if (room == 0L) return SaveResult.NO_SPACE
        // A file of its own, not the media cache's: a send of the same GIF
        // could be writing that one, and it would be taken half done.
        var download: File? = null
        return try {
            download = File.createTempFile("offline_", ".part", File(cacheDir, "media").apply { mkdirs() })
            ToolHttp.download(
                item.fullUrl,
                download,
                maxBytes = room,
                onProgress = onProgress,
                source = NetSource.MEDIA_IMAGES,
            )
            if (stillWanted()) OfflineGifPacks.saveGif(filesDir, item, download, packName()) else SaveResult.FAILED
        } catch (_: IOException) {
            SaveResult.FAILED
        } catch (_: RuntimeException) {
            SaveResult.FAILED
        } finally {
            download?.delete()
        }
    }

    /** The file behind [shown] when the panel already shows it from the phone. */
    private fun fileOf(shown: GifItem): File? =
        shown.fullUrl.takeIf { it.startsWith(FILE_URL) }?.let { File(it.removePrefix(FILE_URL)) }?.takeIf { it.isFile }

    /**
     * [item] with the credit its licence asks to be kept, or null when it may
     * not be saved or its credit cannot be had. A favourite from before
     * results carried one knows only its page, so Commons is asked for the rest.
     */
    private fun credited(item: GifItem): GifItem? {
        val credit = item.credit
        if (credit == null || !GifSaving.allowed(item)) return null
        if (credit.author.isNotBlank() || credit.license.isNotBlank()) return item
        if (!InternetPermission.granted) return null
        val found = runCatching { CommonsClient.credit(item.id) }.getOrNull() ?: return null
        return item.copy(credit = found).takeIf { GifSaving.allowed(it) }
    }

    private companion object {
        const val FILE_URL = "file://"
    }
}
