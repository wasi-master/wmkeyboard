package com.wasimaster.wmkeyboard.ime.ui.clock

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wasimaster.wmkeyboard.core.clock.DigitBoxes
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.ime.R
import com.wasimaster.wmkeyboard.ime.ui.LocalKbTheme
import com.wasimaster.wmkeyboard.ime.ui.ToolPanelChip
import com.wasimaster.wmkeyboard.ime.ui.chipShape
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * An hour and a minute, picked on drums that spin and snap like a phone's own
 * time picker, with a tick under the finger at every step. In 12-hour mode a
 * third drum carries AM and PM. [onChange] gets the 24-hour hour.
 *
 * A tap on the number in the middle of a drum types it instead (#1571): the
 * drums give way to the same time in boxes with number keys beside them, on
 * the one tapped, until the keys' tick brings the drums back.
 */
@Composable
internal fun TimeWheel(
    hour: Int,
    minute: Int,
    hour24: Boolean,
    amLabel: String,
    pmLabel: String,
    hourDescription: String,
    minuteDescription: String,
    onChange: (hour: Int, minute: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val kb = LocalKbTheme.current
    val current by rememberUpdatedState(hour to minute)
    var typing by remember { mutableStateOf<DigitBoxes?>(null) }
    val boxes = typing
    LaunchedEffect(hour, minute) { typing = typing?.holding(DigitBoxes.time(hour, minute, hour24).values) }
    if (boxes != null) {
        val pm = hour >= 12
        DigitEntry(
            boxes = boxes,
            descriptions = listOf(hourDescription, minuteDescription),
            between = { if (it == 0) ":" else "" },
            padFirst = hour24,
            onChange = { next ->
                typing = next
                val h = next.values[0]
                onChange(if (hour24) h else DigitBoxes.hourOf12(h, pm), next.values[1])
            },
            onDone = { typing = null },
            modifier = modifier,
        ) {
            if (!hour24) {
                Column(Modifier.padding(start = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ToolPanelChip(amLabel, selected = !pm) { onChange(hour % 12, minute) }
                    ToolPanelChip(pmLabel, selected = pm) { onChange(hour % 12 + 12, minute) }
                }
            }
        }
        return
    }
    fun type(box: Int) {
        typing = DigitBoxes.time(current.first, current.second, hour24, box)
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        // The band behind the selected row, across every drum.
        Box(
            Modifier
                .fillMaxWidth()
                .height(ITEM_HEIGHT)
                .clip(kb.chipShape())
                .background(kb.accent.copy(alpha = 0.14f)),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (hour24) {
                Drum(
                    count = 24, value = hour, label = ::two, width = 52.dp, description = hourDescription,
                    onTap = { type(0) },
                ) { onChange(it, current.second) }
            } else {
                val h12 = DigitBoxes.hourOn12(hour)
                Drum(
                    count = 12, value = h12 - 1, label = { (it + 1).toString() }, width = 52.dp, description = hourDescription,
                    onTap = { type(0) },
                ) { idx ->
                    val pm = current.first >= 12
                    val h = (idx + 1) % 12 + if (pm) 12 else 0
                    onChange(h, current.second)
                }
            }
            Text(":", color = kb.suggestionText, fontSize = 26.sp, fontWeight = FontWeight.Light)
            Drum(
                count = 60, value = minute, label = ::two, width = 52.dp, description = minuteDescription,
                onTap = { type(1) },
            ) { onChange(current.first, it) }
            if (!hour24) {
                Drum(
                    count = 2, value = if (hour >= 12) 1 else 0, label = { if (it == 0) amLabel else pmLabel },
                    width = 48.dp, cyclic = false, description = "$amLabel/$pmLabel", fontSize = 16,
                ) { idx ->
                    val h = current.first % 12 + if (idx == 1) 12 else 0
                    onChange(h, current.second)
                }
            }
        }
    }
}

/**
 * A length of time on three drums, hours, minutes and seconds, for a timer set
 * by spinning (#1571). A tap on a number types it, as on [TimeWheel].
 */
@Composable
internal fun DurationWheel(ms: Long, onChange: (Long) -> Unit, modifier: Modifier = Modifier) {
    val kb = LocalKbTheme.current
    val seconds = (ms / 1000).coerceIn(0, MAX_SECONDS)
    val parts = listOf((seconds / 3600).toInt(), (seconds / 60 % 60).toInt(), (seconds % 60).toInt())
    val current by rememberUpdatedState(parts)
    fun send(values: List<Int>) = onChange((values[0] * 3600L + values[1] * 60L + values[2]) * 1000L)
    val descriptions = listOf(
        stringResource(R.string.ime_clock_hour_desc),
        stringResource(R.string.ime_clock_minute_desc),
        stringResource(R.string.ime_clock_second_desc),
    )
    var typing by remember { mutableStateOf<DigitBoxes?>(null) }
    val boxes = typing
    // A preset tapped while typing is a new length in the same boxes.
    LaunchedEffect(parts) { typing = typing?.holding(parts) }
    if (boxes != null) {
        DigitEntry(
            boxes = boxes,
            descriptions = descriptions,
            between = { UNITS[it] },
            padFirst = true,
            onChange = { next ->
                typing = next
                send(next.values)
            },
            onDone = { typing = null },
            modifier = modifier,
        )
        return
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(ITEM_HEIGHT)
                .clip(kb.chipShape())
                .background(kb.accent.copy(alpha = 0.14f)),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            for (i in 0..2) {
                Drum(
                    count = if (i == 0) 100 else 60, value = parts[i], label = ::two, width = 46.dp, description = descriptions[i],
                    onTap = { typing = DigitBoxes.duration(current[0], current[1], current[2], box = i) },
                ) { v -> send(current.mapIndexed { j, old -> if (j == i) v else old }) }
                Text(UNITS[i], color = kb.secondaryText, fontSize = 13.sp, modifier = Modifier.padding(end = if (i < 2) 10.dp else 0.dp))
            }
        }
    }
}

/**
 * One drum. Cyclic drums repeat their values a few hundred times either way,
 * which is a loop as far as any thumb can tell. The value is reported when
 * the drum comes to rest, and a value set from outside (a quick chip) spins
 * the drum to it. A tap on a number beside the middle one spins to it, and a
 * tap on the middle one is [onTap]'s.
 */
@Composable
private fun Drum(
    count: Int,
    value: Int,
    label: (Int) -> String,
    width: Dp,
    description: String,
    cyclic: Boolean = true,
    fontSize: Int = 26,
    onTap: (() -> Unit)? = null,
    onValue: (Int) -> Unit,
) {
    val kb = LocalKbTheme.current
    val haptic = LocalHapticFeedback.current
    val total = if (cyclic) count * REPEATS else count
    // The list index of value 0: the middle of the loop, or just past the
    // blank row that lets a plain drum's first value reach the centre.
    val start = if (cyclic) (total / 2) - (total / 2) % count else 1
    fun valueAt(index: Int) = if (cyclic) Math.floorMod(index - start, count) else (index - start).coerceIn(0, count - 1)
    // The list's first visible row sits one above the selected one.
    val state = rememberLazyListState(initialFirstVisibleItemIndex = start + value - 1)
    val fling = rememberSnapFlingBehavior(state)
    val centered by remember {
        derivedStateOf {
            val info = state.layoutInfo
            val mid = (info.viewportStartOffset + info.viewportEndOffset) / 2
            info.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - mid) }?.index ?: (start + value)
        }
    }
    val report by rememberUpdatedState(onValue)
    LaunchedEffect(state) {
        snapshotFlow { centered }.distinctUntilChanged().drop(1).collect {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }
    LaunchedEffect(state) {
        snapshotFlow { state.isScrollInProgress }.distinctUntilChanged().collect { moving ->
            if (!moving) {
                report(valueAt(centered))
            }
        }
    }
    LaunchedEffect(value) {
        if (valueAt(centered) != value && !state.isScrollInProgress) {
            val target = centered - valueAt(centered) + value
            state.animateScrollToItem((target - 1).coerceAtLeast(0))
        }
    }
    val leading = if (cyclic) 0 else 1
    val scope = rememberCoroutineScope()
    LazyColumn(
        state = state,
        flingBehavior = fling,
        modifier = Modifier
            .width(width)
            .height(ITEM_HEIGHT * VISIBLE)
            .semantics {
                contentDescription = description
                stateDescription = label(value)
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (!cyclic) item { Box(Modifier.height(ITEM_HEIGHT)) }
        items(total) { i ->
            val distance = abs(i + leading - centered)
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(ITEM_HEIGHT)
                    .clickable(interactionSource = null, indication = null) {
                        if (i + leading == centered) {
                            onTap?.invoke()
                        } else {
                            scope.launch { state.animateScrollToItem((i + leading - 1).coerceAtLeast(0)) }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label(Math.floorMod(i, count)),
                    color = if (distance == 0) kb.suggestionText else kb.secondaryText,
                    style = digits(fontSize.sp, if (distance == 0) FontWeight.Normal else FontWeight.Light),
                    modifier = Modifier.graphicsLayer {
                        val d = distance.coerceAtMost(2)
                        alpha = 1f - d * 0.35f
                        scaleX = 1f - d * 0.12f
                        scaleY = scaleX
                    },
                )
            }
        }
        if (!cyclic) item { Box(Modifier.height(ITEM_HEIGHT)) }
    }
}

private val ITEM_HEIGHT = 36.dp
private const val VISIBLE = 3
private const val REPEATS = 200
private const val MAX_SECONDS = 99L * 3600 + 59 * 60 + 59

/** The units a length is written with, as the timer keypad writes them. */
private val UNITS = listOf("h", "m", "s")
