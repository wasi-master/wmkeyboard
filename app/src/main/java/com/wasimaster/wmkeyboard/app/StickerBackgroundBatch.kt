package com.wasimaster.wmkeyboard.app

import android.content.Context
import android.graphics.Bitmap
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.core.util.safeQuantityString
import com.wasimaster.wmkeyboard.core.util.safeString
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.core.mlkit.MlKitInit
import com.wasimaster.wmkeyboard.core.notify.BackgroundTasks
import com.wasimaster.wmkeyboard.core.stickers.ColorKey
import com.wasimaster.wmkeyboard.core.stickers.CustomSticker
import com.wasimaster.wmkeyboard.core.stickers.StickerBackgroundRemoval
import com.wasimaster.wmkeyboard.core.stickers.StickerBackgroundRemoval.Method
import com.wasimaster.wmkeyboard.core.stickers.StickerBackgroundRemoval.Outcome
import com.wasimaster.wmkeyboard.core.stickers.StickerImage
import com.wasimaster.wmkeyboard.core.stickers.StickerPackStore
import com.wasimaster.wmkeyboard.core.stickers.SubjectCutout
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** The background task one pack's background removal runs under. */
internal fun stickerBackgroundTaskKey(packId: String) = "stickers/background/$packId"

/** Side of the preview the dialog keys live, in pixels: enough to judge an edge, cheap to redo per slider step. */
private const val PREVIEW_PX = 320

/** How long the threshold has to rest before the preview is keyed again. */
private const val PREVIEW_SETTLE_MS = 60L

private const val PERCENT = 100f

/** Which colour the batch takes away. */
private enum class BatchColor { EDGE, WHITE, BLACK, OTHER }

private enum class BatchMethod { COLOR, SUBJECT }

/**
 * Asks how to remove the background from [stickers], then starts it as a
 * background task: a pack can be a couple of hundred stickers, and the
 * subject finder takes a moment each, so leaving the screen must not stop it.
 *
 * By colour is the default because it is the one meant for this: a pack
 * imported from somewhere with every sticker on the same flat white. The
 * first still sticker is keyed live under the controls, so the threshold can
 * be set by eye before a hundred stickers are changed with it.
 */
@Composable
internal fun StickerBackgroundBatchDialog(
    packId: String,
    stickers: List<CustomSticker>,
    onDismiss: () -> Unit,
    onStarted: () -> Unit,
) {
    val context = LocalContext.current
    val store = remember { StickerPackStore.get(context) }
    val startTask = rememberTaskStarter()
    val subjectSupported = SubjectCutout.supported

    var method by remember { mutableStateOf(BatchMethod.COLOR) }
    var choice by remember { mutableStateOf(BatchColor.EDGE) }
    var custom by remember { mutableIntStateOf(AndroidColor.WHITE) }
    var tolerance by remember { mutableFloatStateOf(ColorKey.DEFAULT_TOLERANCE) }
    var edgesOnly by remember { mutableStateOf(true) }
    var picking by remember { mutableStateOf(false) }

    val stills = stickers.filter { !it.animated }
    val sample by produceState<Bitmap?>(null, stills.firstOrNull()?.id) {
        val first = stills.firstOrNull() ?: return@produceState
        value = withContext(Dispatchers.IO) {
            runCatching { store.fileFor(packId, first)?.readBytes() }.getOrNull()
                ?.let { StickerImage.decodeForEditing(it, PREVIEW_PX) }
        }
    }
    DisposableEffect(sample) {
        val held = sample
        onDispose { held?.recycle() }
    }
    val sampleEdge = remember(sample) { sample?.let { ColorKey.edgeColor(it) } }
    val color: Int? = when (choice) {
        BatchColor.EDGE -> null
        BatchColor.WHITE -> AndroidColor.WHITE
        BatchColor.BLACK -> AndroidColor.BLACK
        BatchColor.OTHER -> custom
    }
    val previewColor = color ?: sampleEdge

    var preview by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(sample, method, previewColor, tolerance, edgesOnly) {
        val picture = sample
        if (picture == null || method != BatchMethod.COLOR) {
            preview = null
            return@LaunchedEffect
        }
        delay(PREVIEW_SETTLE_MS)
        preview = withContext(Dispatchers.Default) {
            if (previewColor == null) return@withContext picture.asImageBitmap()
            val keep = ColorKey.mask(picture, ColorKey.Spec(previewColor, tolerance, edgesOnly))
            val out = Bitmap.createBitmap(picture.width, picture.height, Bitmap.Config.ARGB_8888)
            android.graphics.Canvas(out).apply {
                drawBitmap(picture, 0f, 0f, null)
                drawBitmap(
                    keep,
                    0f,
                    0f,
                    android.graphics.Paint().apply {
                        xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN)
                    },
                )
            }
            keep.recycle()
            out.asImageBitmap()
        }
    }

    val title = stringResource(R.string.import_stickers_bg_title)
    val failure = stringResource(R.string.import_stickers_bg_error)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (subjectSupported) {
                    ChoiceControl(
                        options = listOf(
                            BatchMethod.COLOR to stringResource(R.string.import_stickers_bg_method_color),
                            BatchMethod.SUBJECT to stringResource(R.string.import_stickers_bg_method_subject),
                        ),
                        selected = method,
                        label = stringResource(R.string.import_stickers_bg_method_label),
                    ) { method = it }
                }
                if (method == BatchMethod.COLOR) {
                    Text(
                        stringResource(R.string.import_stickers_bg_color_caption),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    ChoiceControl(
                        options = listOf(
                            BatchColor.EDGE to stringResource(R.string.import_sticker_editor_key_edge_option),
                            BatchColor.WHITE to stringResource(R.string.import_sticker_editor_border_white_option),
                            BatchColor.BLACK to stringResource(R.string.import_sticker_editor_border_black_option),
                            BatchColor.OTHER to stringResource(R.string.import_sticker_editor_key_other_option),
                        ),
                        selected = choice,
                        label = stringResource(R.string.import_sticker_editor_key_color_label),
                    ) { if (it == BatchColor.OTHER) picking = true else choice = it }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (previewColor != null) {
                            Swatch(previewColor.toLong() and 0xFFFFFFFFL, size = 24.dp)
                            Spacer(Modifier.width(12.dp))
                        }
                        Text(
                            stringResource(
                                if (color == null) {
                                    R.string.import_stickers_bg_edge_hint
                                } else {
                                    R.string.import_stickers_bg_fixed_hint
                                },
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    SliderRow(
                        title = R.string.import_sticker_editor_key_threshold_label,
                        value = tolerance * PERCENT,
                        range = 0f..ColorKey.MAX_TOLERANCE * PERCENT,
                        display = { "${it.roundToInt()}%" },
                        info = stringResource(R.string.import_sticker_editor_key_threshold_info),
                    ) { tolerance = it / PERCENT }
                    SettingsGroup {
                        item {
                            ToggleSetting(
                                title = R.string.import_sticker_editor_key_edges_title,
                                subtitle = stringResource(R.string.import_sticker_editor_key_edges_subtitle),
                                checked = edgesOnly,
                            ) { edgesOnly = it }
                        }
                    }
                    preview?.let { BatchPreview(it) }
                } else {
                    Text(
                        stringResource(R.string.import_stickers_bg_subject_caption),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Text(
                    stringResource(R.string.import_stickers_bg_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = stills.isNotEmpty(),
                onClick = {
                    val chosen = if (method == BatchMethod.SUBJECT) {
                        Method.Subject
                    } else {
                        Method.Colour(color, tolerance, edgesOnly)
                    }
                    val ids = stickers.map { it.id }
                    startTask(stickerBackgroundTaskKey(packId), title, failure) { progress ->
                        removeBackgrounds(context.applicationContext, store, packId, ids, chosen, progress)
                    }
                    onStarted()
                },
            ) { Text(stringResource(R.string.import_stickers_bg_start)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_cancel)) }
        },
    )

    if (picking) {
        ColorPickerDialog(
            title = stringResource(R.string.import_sticker_editor_key_color_label),
            initial = custom.toLong() and 0xFFFFFFFFL,
            supportsAlpha = false,
            showReset = false,
            onPick = {
                custom = it.toInt() or (0xFF shl 24)
                choice = BatchColor.OTHER
                picking = false
            },
            onReset = {},
            onDismiss = { picking = false },
        )
    }
}

/** The first sticker as the key would leave it, over the checkerboard transparency reads against. */
@Composable
private fun BatchPreview(image: ImageBitmap) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.import_stickers_bg_preview_label),
            style = MaterialTheme.typography.labelMedium,
        )
        Spacer(Modifier.size(4.dp))
        Box(
            modifier = Modifier
                .size(160.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFFE0E0E0)),
        ) {
            CheckerboardBackground(Modifier.size(160.dp))
            Image(
                bitmap = image,
                contentDescription = null,
                modifier = Modifier.size(160.dp),
            )
        }
    }
}

/** Light grey squares, so what the key erased reads as see-through and not as white. */
@Composable
private fun CheckerboardBackground(modifier: Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        val cell = size.width / 16f
        var row = 0
        while (row * cell < size.height) {
            var column = 0
            while (column * cell < size.width) {
                if ((row + column) % 2 == 0) {
                    drawRect(
                        Color(0xFFF5F5F5),
                        topLeft = androidx.compose.ui.geometry.Offset(column * cell, row * cell),
                        size = androidx.compose.ui.geometry.Size(cell, cell),
                    )
                }
                column++
            }
            row++
        }
    }
}

/**
 * The task's work: each sticker in turn, then one sentence on how it went.
 * The subject finder's model is fetched first where it is not on the phone,
 * as the editor would before its first cut-out.
 */
private suspend fun removeBackgrounds(
    context: Context,
    store: StickerPackStore,
    packId: String,
    ids: List<String>,
    method: Method,
    progress: BackgroundTasks.Progress,
): BackgroundTasks.Outcome {
    val res = context.resources
    if (method == Method.Subject) {
        if (SubjectCutout.downloadsFromPlayServices(context)) MlKitInit.ensure(context)
        if (!SubjectCutout.modelReady(context)) {
            val getting = res.getString(R.string.import_sticker_editor_cutout_download_progress)
            val got = SubjectCutout.ensureModel(context) { share ->
                progress.update((share * PERCENT).toLong(), PERCENT.toLong(), getting)
            }
            if (!got) return BackgroundTasks.Outcome(res.getString(R.string.import_sticker_editor_cutout_error), ok = false)
        }
    }
    val counts = IntArray(Outcome.entries.size)
    val total = ids.size
    ids.forEachIndexed { index, id ->
        progress.update(index.toLong(), total.toLong(), res.safeString(R.string.import_stickers_bg_progress, index + 1, total))
        // Read again each time: a sticker deleted or moved meanwhile is skipped, not resurrected.
        val sticker = store.pack(packId)?.stickers?.firstOrNull { it.id == id } ?: return@forEachIndexed
        val outcome = withContext(Dispatchers.Default) {
            StickerBackgroundRemoval.removeFrom(context, store, packId, sticker, method)
        }
        counts[outcome.ordinal]++
    }
    progress.update(total.toLong(), total.toLong())
    val done = counts[Outcome.DONE.ordinal]
    val parts = buildList {
        add(res.safeQuantityString(R.plurals.import_stickers_bg_done, done, done))
        counts[Outcome.ANIMATED.ordinal].takeIf { it > 0 }?.let {
            add(res.safeQuantityString(R.plurals.import_stickers_bg_skipped_animated, it, it))
        }
        counts[Outcome.NOTHING_FOUND.ordinal].takeIf { it > 0 }?.let {
            add(res.safeQuantityString(R.plurals.import_stickers_bg_skipped_none, it, it))
        }
        counts[Outcome.FAILED.ordinal].takeIf { it > 0 }?.let {
            add(res.safeQuantityString(R.plurals.import_stickers_bg_failed, it, it))
        }
    }
    return BackgroundTasks.Outcome(parts.joinToString(" "), ok = counts[Outcome.FAILED.ordinal] == 0)
}
