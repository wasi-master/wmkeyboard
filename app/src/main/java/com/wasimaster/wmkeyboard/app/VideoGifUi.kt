package com.wasimaster.wmkeyboard.app

import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.core.media.AnimatedWebpEncoder
import com.wasimaster.wmkeyboard.core.media.videogif.VideoGifFormat
import com.wasimaster.wmkeyboard.core.media.videogif.VideoGifLimits
import com.wasimaster.wmkeyboard.core.media.videogif.VideoGifPlan
import com.wasimaster.wmkeyboard.core.media.videogif.VideoInfo
import com.wasimaster.wmkeyboard.core.media.videogif.VideoPart
import com.wasimaster.wmkeyboard.core.notify.BackgroundTasks
import com.wasimaster.wmkeyboard.core.notify.TaskState
import com.wasimaster.wmkeyboard.core.ui.WmSlider
import java.text.NumberFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Makes a GIF from each of [videos], one after another (#1652): the part to
 * use and a name, then how far along it is, then how it ended. The Offline
 * GIF packs screen shows this for videos picked there, and
 * [VideoGifShareActivity] for a shared one. [lent] is for a shared one too:
 * whether it may still be read ([VideoGifs.start]). With it, this cannot be
 * hidden while the GIF is being made. [onClose] runs after the last.
 */
@Composable
internal fun VideoGifFlow(videos: List<Uri>, lent: (() -> Boolean)? = null, onClose: () -> Unit) {
    var at by rememberSaveable { mutableIntStateOf(0) }
    val video = videos.getOrNull(at) ?: return
    key(at) {
        VideoGifDialog(video, last = at == videos.lastIndex, lent = lent) {
            if (at < videos.lastIndex) at++ else onClose()
        }
    }
}

@Composable
private fun VideoGifDialog(uri: Uri, last: Boolean, lent: (() -> Boolean)?, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Between the tap and the answer. The job can already be running by then,
    // and must not be taken for someone else's.
    var starting by remember { mutableStateOf(false) }
    var started by rememberSaveable { mutableStateOf(false) }
    var lost by remember { mutableStateOf(false) }
    var result by rememberSaveable { mutableStateOf<String?>(null) }
    val task = rememberTaskState(VideoGifs.TASK)
    val ended = result
    when {
        ended != null -> VideoGifMessage(ended, onClose)
        started -> {
            LaunchedEffect(Unit) {
                // Straight from the flow. What this last drew can be from before the job began.
                val end = BackgroundTasks.all.map { it[VideoGifs.TASK] }.first { it !is TaskState.Running }
                if (end is TaskState.Ended) {
                    result = end.message
                    BackgroundTasks.dismiss(VideoGifs.TASK)
                } else {
                    // Cancelled, so there is nothing to say.
                    onClose()
                }
            }
            WorkingDialog(
                title = stringResource(R.string.video_gif_task_title),
                note = stringResource(
                    when {
                        lent != null -> R.string.video_gif_working_shared
                        last -> R.string.video_gif_working
                        else -> R.string.video_gif_working_more
                    },
                ),
                running = task as? TaskState.Running,
                cancelLabel = stringResource(CommonR.string.common_cancel),
                closeLabel = stringResource(R.string.video_gif_hide),
                // Closing this would leave out any videos still to come, and
                // take a shared video away from the job.
                onClose = onClose.takeIf { last && lent == null },
            )
        }
        lost -> VideoGifMessage(stringResource(R.string.video_gif_error_unreadable), onClose)
        task is TaskState.Running && !starting -> WorkingDialog(
            title = stringResource(R.string.video_gif_busy_title),
            note = stringResource(R.string.video_gif_busy),
            running = task,
            cancelLabel = stringResource(R.string.video_gif_cancel_other),
            closeLabel = stringResource(CommonR.string.common_close),
            onClose = onClose,
        )
        // One from before that nobody saw the end of. This video comes after it.
        task is TaskState.Ended && !starting -> VideoGifMessage(task.message) { BackgroundTasks.dismiss(VideoGifs.TASK) }
        else -> PrepareDialog(
            uri = uri,
            enabled = !starting,
            onMake = { plan, name ->
                starting = true
                // Opened and handed to the job in one go, so nothing can come between and leave it open.
                scope.launch(Dispatchers.IO) {
                    val start = VideoGifs.start(context, uri, plan, name, lent)
                    withContext(Dispatchers.Main) {
                        when (start) {
                            VideoGifs.Start.STARTED -> started = true
                            VideoGifs.Start.UNREADABLE -> lost = true
                            // Another one began first, and this now shows that one.
                            VideoGifs.Start.BUSY -> Unit
                        }
                        starting = false
                    }
                }
            },
            onClose = onClose,
        )
    }
}

/** How a GIF ended. Also for one that nobody was watching, on the Offline GIF packs screen. */
@Composable
internal fun VideoGifMessage(message: String, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        text = { Text(message) },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(CommonR.string.common_ok)) } },
    )
}

/** How far the GIF being made is. An endless bar until its first frame. */
@Composable
internal fun VideoGifProgress(running: TaskState.Running?, modifier: Modifier = Modifier) {
    if (running == null || running.total <= 0 || running.done <= 0) {
        LinearProgressIndicator(modifier = modifier.fillMaxWidth())
    } else {
        LinearProgressIndicator(
            progress = { running.done.toFloat() / running.total },
            modifier = modifier.fillMaxWidth(),
        )
    }
}

/** The GIF being made, with a button that stops it. [onClose] null keeps this open until it ends. */
@Composable
private fun WorkingDialog(
    title: String,
    note: String,
    running: TaskState.Running?,
    cancelLabel: String,
    closeLabel: String,
    onClose: (() -> Unit)?,
) {
    AlertDialog(
        onDismissRequest = { onClose?.invoke() },
        properties = DialogProperties(dismissOnBackPress = onClose != null, dismissOnClickOutside = false),
        title = { Text(title) },
        text = {
            Column {
                Text(note)
                VideoGifProgress(running, Modifier.padding(top = 12.dp))
            }
        },
        confirmButton = {
            if (onClose != null) TextButton(onClick = onClose) { Text(closeLabel) }
        },
        dismissButton = {
            TextButton(onClick = { BackgroundTasks.cancel(VideoGifs.TASK) }) { Text(cancelLabel) }
        },
    )
}

/** Reads the video, then asks which part to use. */
@Composable
private fun PrepareDialog(
    uri: Uri,
    enabled: Boolean,
    onMake: (VideoGifPlan, String) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val look by produceState<VideoGifs.Found?>(null, uri) {
        value = withContext(Dispatchers.IO) { VideoGifs.look(context, uri) }
    }
    when (val found = look) {
        null -> AlertDialog(
            onDismissRequest = onClose,
            title = { Text(stringResource(R.string.video_gif_reading)) },
            text = { VideoGifProgress(running = null) },
            confirmButton = {},
            dismissButton = { TextButton(onClick = onClose) { Text(stringResource(CommonR.string.common_cancel)) } },
        )
        is VideoGifs.Found.Refused -> VideoGifMessage(stringResource(VideoGifs.messageOf(found.reason)), onClose)
        is VideoGifs.Found.Video -> PartDialog(
            uri = uri,
            video = found,
            enabled = enabled,
            onMake = onMake,
            onClose = onClose,
        )
    }
}

/** Which part of the video to use, and what to call the GIF. Says what is left out before anything is made. */
@Composable
private fun PartDialog(
    uri: Uri,
    video: VideoGifs.Found.Video,
    enabled: Boolean,
    onMake: (VideoGifPlan, String) -> Unit,
    onClose: () -> Unit,
) {
    var startMs by rememberSaveable { mutableLongStateOf(0L) }
    var wantedMs by rememberSaveable { mutableLongStateOf(VideoGifLimits.MAX_LENGTH_MS) }
    var name by rememberSaveable { mutableStateOf(video.name) }
    var format by rememberSaveable { mutableStateOf(VideoGifFormat.GIF) }
    val part = VideoPart(video.info.durationMs, startMs, wantedMs)
    val plan = VideoGifPlan.of(video.info, part).copy(format = format)
    AlertDialog(
        onDismissRequest = { if (enabled) onClose() },
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(stringResource(R.string.video_gif_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StartPicture(uri, video.info, part.startMs)
                PartSliders(
                    part = part,
                    onStart = { startMs = part.startingAt(it).startMs },
                    onLength = { wantedMs = part.lasting(it).wantedMs },
                )
                Text(partText(part), style = MaterialTheme.typography.bodyMedium)
                Text(
                    stringResource(
                        R.string.video_gif_result,
                        plan.width,
                        plan.height,
                        MS_PER_SECOND / VideoGifLimits.FRAME_MS,
                        formatBytes(plan.maxBytes),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FormatChoice(format) { format = it }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(VideoGifs.MAX_NAME) },
                    label = { Text(stringResource(R.string.video_gif_name_label)) },
                    supportingText = { Text(stringResource(R.string.video_gif_name_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onMake(plan, name) }, enabled = enabled) {
                Text(stringResource(R.string.video_gif_make))
            }
        },
        dismissButton = {
            TextButton(onClick = onClose, enabled = enabled) { Text(stringResource(CommonR.string.common_cancel)) }
        },
    )
}

/**
 * GIF or animated WebP (Telegram 15337). Only offered where libwebp's
 * animation encoder loaded, which is every build unless its library failed.
 */
@Composable
private fun FormatChoice(format: VideoGifFormat, onFormat: (VideoGifFormat) -> Unit) {
    if (!AnimatedWebpEncoder.available) return
    Column {
        Text(stringResource(R.string.video_gif_format), style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = format == VideoGifFormat.GIF,
                onClick = { onFormat(VideoGifFormat.GIF) },
                label = { Text(stringResource(R.string.video_gif_format_gif)) },
            )
            FilterChip(
                selected = format == VideoGifFormat.WEBP,
                onClick = { onFormat(VideoGifFormat.WEBP) },
                label = { Text(stringResource(R.string.video_gif_format_webp)) },
            )
        }
        Text(
            stringResource(if (format == VideoGifFormat.WEBP) R.string.video_gif_format_webp_note else R.string.video_gif_format_gif_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Where the part starts and how long it is, each only when there is a choice. */
@Composable
private fun PartSliders(part: VideoPart, onStart: (Long) -> Unit, onLength: (Long) -> Unit) {
    Column {
        if (part.lastStartMs > 0) {
            Text(stringResource(R.string.video_gif_start, timeText(part.startMs)), style = MaterialTheme.typography.labelLarge)
            WmSlider(
                value = part.startMs.toFloat(),
                onValueChange = { onStart(it.toLong()) },
                valueRange = 0f..part.lastStartMs.toFloat(),
            )
            // In a long video the slider alone jumps by seconds at a time.
            Row {
                TextButton(onClick = { onStart(part.startMs - NUDGE_MS) }, enabled = part.startMs > 0) {
                    Text(stringResource(R.string.video_gif_earlier, secondsText(NUDGE_MS)))
                }
                TextButton(onClick = { onStart(part.startMs + NUDGE_MS) }, enabled = part.startMs < part.lastStartMs) {
                    Text(stringResource(R.string.video_gif_later, secondsText(NUDGE_MS)))
                }
            }
        }
        if (part.longestMs > VideoGifLimits.MIN_LENGTH_MS) {
            Text(stringResource(R.string.video_gif_length, secondsText(part.lengthMs)), style = MaterialTheme.typography.labelLarge)
            WmSlider(
                value = part.lengthMs.toFloat(),
                onValueChange = { onLength(it.toLong()) },
                valueRange = VideoGifLimits.MIN_LENGTH_MS.toFloat()..part.longestMs.toFloat(),
            )
        }
    }
}

@Composable
private fun partText(part: VideoPart): String = when {
    part.whole -> stringResource(R.string.video_gif_used_whole)
    part.totalMs <= 0 -> stringResource(R.string.video_gif_used_unknown, secondsText(part.lengthMs))
    else -> stringResource(
        R.string.video_gif_used_part,
        timeText(part.startMs),
        timeText(part.endMs),
        timeText(part.totalMs),
    )
}

/** The frame the GIF starts with, once one can be had. Waits for the slider to rest first. */
@Composable
private fun StartPicture(uri: Uri, info: VideoInfo, timeMs: Long) {
    val context = LocalContext.current
    // One at a time: each has a decoder of its own, and a cancel cannot interrupt one.
    val oneAtATime = remember { Mutex() }
    val picture by produceState<ImageBitmap?>(null, uri, timeMs) {
        if (value != null) delay(STILL_DELAY_MS)
        val still = oneAtATime.withLock {
            withContext(Dispatchers.IO) { VideoGifs.still(context, uri, info, timeMs) }
        }
        if (still != null) value = still.asImageBitmap()
    }
    picture?.let {
        Image(
            bitmap = it,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 160.dp),
        )
    }
}

/** `1:05.3`: minutes, seconds and tenths. */
private fun timeText(ms: Long): String {
    val seconds = ms / MS_PER_SECOND
    return "%d:%02d.%d".format(seconds / 60, seconds % 60, ms % MS_PER_SECOND / 100)
}

private fun secondsText(ms: Long): String =
    NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }.format(ms / MS_PER_SECOND.toDouble())

private const val MS_PER_SECOND = 1000
private const val NUDGE_MS = 500L
private const val STILL_DELAY_MS = 300L
