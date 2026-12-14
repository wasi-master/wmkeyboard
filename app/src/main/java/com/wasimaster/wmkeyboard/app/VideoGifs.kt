package com.wasimaster.wmkeyboard.app

import android.content.Context
import android.content.res.AssetFileDescriptor
import android.database.SQLException
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.annotation.StringRes
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.debug.DebugLog
import com.wasimaster.wmkeyboard.core.media.gallery.MediaPrep
import com.wasimaster.wmkeyboard.core.media.videogif.ScratchFile
import com.wasimaster.wmkeyboard.core.media.videogif.VideoFiles
import com.wasimaster.wmkeyboard.core.media.videogif.VideoGifException
import com.wasimaster.wmkeyboard.core.media.videogif.VideoGifException.Reason
import com.wasimaster.wmkeyboard.core.media.videogif.VideoGifLimits
import com.wasimaster.wmkeyboard.core.media.videogif.VideoGifMaker
import com.wasimaster.wmkeyboard.core.media.videogif.VideoGifPlan
import com.wasimaster.wmkeyboard.core.media.videogif.VideoInfo
import com.wasimaster.wmkeyboard.core.notify.BackgroundTasks
import com.wasimaster.wmkeyboard.core.perf.DeviceMemory
import com.wasimaster.wmkeyboard.core.tools.offlinegif.OfflineGifPacks
import com.wasimaster.wmkeyboard.core.util.safeString
import java.io.IOException
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Turns a video that was picked or shared into a GIF in My GIFs (#1652).
 * [VideoGifFlow] is the screen for it.
 *
 * [look] and [still] each open the video and close it again while its screen
 * is up. [start] opens it one last time, and the job reads it through that
 * one open file and closes it at the end. The video is never copied or
 * written to, and its address is not kept.
 *
 * An app that shares a video only lends it while the window it was shared to
 * is there. An open file can still be read after that, so the job stops
 * itself when the window goes ([stopCheck]). Android lets the app use a
 * picked video until the phone restarts, so that one needs no window.
 */
internal object VideoGifs {

    /** The [BackgroundTasks] key. One GIF is made at a time. */
    const val TASK = "video-gif"

    /** Plenty of words to search by. */
    const val MAX_NAME = 80

    private const val TAG = "VideoGif"

    /** The longest side of the picture that shows where the GIF starts. */
    private const val STILL_PX = 480
    private const val US_PER_MS = 1_000L

    /** What [uri] turned out to be. */
    sealed interface Found {
        /** [name] is the file's own, without its extension. */
        class Video(val info: VideoInfo, val name: String) : Found
        class Refused(val reason: Reason) : Found
    }

    enum class Start { STARTED, BUSY, UNREADABLE }

    /** Whether the picked file at [uri] is a video. Asks its provider, so not for the main thread. */
    fun isVideo(context: Context, uri: Uri): Boolean = VideoFiles.isVideo(
        runCatching { context.contentResolver.getType(uri) }.getOrNull(),
        WMFileTypes.displayName(context, uri),
    )

    /** Reads what the video at [uri] is. Blocking. */
    fun look(context: Context, uri: Uri): Found {
        val video = open(context, uri) ?: return Found.Refused(Reason.UNREADABLE)
        return try {
            val info = video.use { VideoGifMaker.inspect(it, DeviceMemory.tight) }
            val file = WMFileTypes.displayName(context, uri).substringAfterLast('/')
            Found.Video(info, file.substringBeforeLast('.').trim().take(MAX_NAME))
        } catch (e: VideoGifException) {
            DebugLog.e(TAG, "a video was refused: ${e.reason}", e)
            Found.Refused(e.reason)
        } catch (e: IOException) {
            DebugLog.e(TAG, "a video could not be read", e)
            Found.Refused(Reason.UNREADABLE)
        }
    }

    /**
     * Opens the video at [uri] and starts making [plan]'s GIF from it, found
     * by the words of [name]. [lent], for a shared video, is whether it may
     * still be read. The job keeps hold of it, so it must not hold a screen.
     * Blocking, but only for the opening.
     */
    fun start(context: Context, uri: Uri, plan: VideoGifPlan, name: String, lent: (() -> Boolean)?): Start {
        val app = context.applicationContext
        val video = open(app, uri) ?: return Start.UNREADABLE
        val started = BackgroundTasks.start(
            app,
            TASK,
            app.getString(R.string.video_gif_task_title),
            app.getString(R.string.video_gif_error_not_saved),
            work = { report -> make(app, video, plan, name, report, lent) },
            release = { video.close() },
        )
        if (started) return Start.STARTED
        runCatching { video.close() }
        return Start.BUSY
    }

    private fun open(context: Context, uri: Uri): AssetFileDescriptor? =
        runCatching { context.contentResolver.openAssetFileDescriptor(uri, "r") }
            .onFailure { DebugLog.e(TAG, "a video could not be opened", it) }
            .getOrNull()

    private suspend fun make(
        app: Context,
        video: AssetFileDescriptor,
        plan: VideoGifPlan,
        name: String,
        report: BackgroundTasks.Progress,
        lent: (() -> Boolean)?,
    ): BackgroundTasks.Outcome {
        val check = stopCheck(currentCoroutineContext(), lent)
        val reason = try {
            val pack = add(app, video, plan, name, report, check)
            return BackgroundTasks.Outcome(app.safeString(R.string.video_gif_done, pack))
        } catch (e: VideoGifException) {
            failed(e.reason, e)
        } catch (e: IOException) {
            failed(Reason.NOT_SAVED, e)
        } catch (e: SQLException) {
            failed(Reason.NOT_SAVED, e)
        } catch (e: OutOfMemoryError) {
            failed(Reason.NO_MEMORY, e)
        } catch (e: UnsatisfiedLinkError) {
            // The keyboard's own library, which holds the GIF encoder, did not load.
            failed(Reason.NOT_SAVED, e)
        }
        return BackgroundTasks.Outcome(app.getString(messageOf(reason)), ok = false)
    }

    /** Stops the work, by throwing, once [job] is cancelled or a shared video is no longer [lent]. */
    fun stopCheck(job: CoroutineContext, lent: (() -> Boolean)?): () -> Unit = {
        if (lent != null && !lent()) throw CancellationException("the window the video was shared to is gone")
        job.ensureActive()
    }

    private fun failed(reason: Reason, error: Throwable): Reason {
        DebugLog.e(TAG, "no GIF was made: $reason", error)
        return reason
    }

    /**
     * Makes the GIF in a file of its own, then adds it whole. Returns the
     * name of the pack. [check] stops it by throwing, until the GIF is about
     * to be listed.
     */
    private fun add(
        app: Context,
        video: AssetFileDescriptor,
        plan: VideoGifPlan,
        name: String,
        report: BackgroundTasks.Progress,
        check: () -> Unit,
    ): String {
        check()
        // The finished file and the copy of it in the pack are on the phone together for a moment.
        if (OfflineGifPacks.roomForGif(app.filesDir) < plan.maxBytes * 2) throw VideoGifException(Reason.NO_SPACE)
        return ScratchFile.create(app.cacheDir).use { scratch ->
            val durationMs = VideoGifMaker.make(video, DeviceMemory.tight, plan, scratch, check) { done, total ->
                report.update(done.toLong(), total.toLong())
            }
            val gif = OfflineGifPacks.NewGif(name, scratch.size, durationMs) { out -> scratch.copyTo(out, check) }
            val packName = app.getString(R.string.offline_gifs_own_pack_name)
            when (val result = OfflineGifPacks.addGif(app.filesDir, OfflineImport.OWN_GIFS_ID, packName, gif)) {
                is OfflineGifPacks.ImportResult.Imported -> result.pack.name
                OfflineGifPacks.ImportResult.NoSpace -> throw VideoGifException(Reason.NO_SPACE)
                OfflineGifPacks.ImportResult.NoPictures,
                OfflineGifPacks.ImportResult.NotAPack,
                is OfflineGifPacks.ImportResult.PreviewsOnly,
                -> throw VideoGifException(Reason.NOT_SAVED)
            }
        }
    }

    /** What to tell the user about [reason]. */
    @StringRes
    fun messageOf(reason: Reason): Int = when (reason) {
        Reason.UNREADABLE -> R.string.video_gif_error_unreadable
        Reason.NO_VIDEO -> R.string.video_gif_error_no_video
        Reason.PROTECTED -> R.string.video_gif_error_protected
        Reason.NO_DECODER -> R.string.video_gif_error_no_decoder
        Reason.TOO_LARGE -> R.string.video_gif_error_too_large
        Reason.NO_SPACE -> R.string.video_gif_error_no_space
        Reason.NO_MEMORY -> R.string.video_gif_error_no_memory
        Reason.NOT_SAVED -> R.string.video_gif_error_not_saved
    }

    /**
     * A small picture of the video at [timeMs], to show where the GIF will
     * start, or null when there is none to be had. Blocking, and it can take
     * a second. The GIF does not use it. Before Android 8.1 the whole frame
     * has to be in memory for this, so a video larger than 1080p gets none.
     */
    fun still(context: Context, uri: Uri, info: VideoInfo, timeMs: Long): Bitmap? = runCatching {
        val retriever = MediaMetadataRetriever()
        try {
            val timeUs = timeMs * US_PER_MS
            val closest = MediaMetadataRetriever.OPTION_CLOSEST
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1 -> {
                    retriever.setDataSource(context, uri)
                    retriever.getScaledFrameAtTime(timeUs, closest, STILL_PX, STILL_PX)
                }
                info.codedPixels > VideoGifLimits.MAX_SOURCE_PIXELS_TIGHT -> null
                else -> {
                    retriever.setDataSource(context, uri)
                    retriever.getFrameAtTime(timeUs, closest)?.let { frame ->
                        val (width, height) = MediaPrep.targetSize(frame.width, frame.height, STILL_PX)
                        Bitmap.createScaledBitmap(frame, width, height, true)
                    }
                }
            }
        } finally {
            // Not `use`: it only became AutoCloseable in API 29.
            retriever.release()
        }
    }.getOrNull()
}
