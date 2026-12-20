package com.wasimaster.wmkeyboard.app

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Check
import com.wasimaster.wmkeyboard.core.ui.stringResource

/**
 * Several yes/no choices whose order matters too, as one row of chips
 * (#1918): a tap turns one on or off, and a press held and then dragged
 * moves it to another place, the way the clipboard's tags move. Everything
 * shows at once with nothing to open: the order used to be a setting of its
 * own behind a dialog, apart from the switches.
 *
 * [options] are in their order, on or off. While a chip is dragged it
 * follows the finger, and a line in the accent colour marks the side of the
 * chip it will land beside; let go and [onReorder] gets the new order. With
 * TalkBack each chip offers Move earlier and Move later instead. [default]
 * and [defaultOrder] draw the restore icon while either differs.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun <T> ReorderChipsSetting(
    @StringRes title: Int,
    subtitle: String? = null,
    info: String? = null,
    options: List<Pair<T, String>>,
    selected: Set<T>,
    icon: ImageVector? = SettingsRowIcons[title],
    default: Set<T>? = null,
    defaultOrder: List<T>? = null,
    onChange: (Set<T>) -> Unit,
    onReorder: (List<T>) -> Unit,
) {
    val name = stringResource(title)
    val order = options.map { it.first }
    val changed = (default != null && selected != default) || (defaultOrder != null && order != defaultOrder)
    HighlightableRow(name, title, info = info) {
        IconedRow(
            icon = icon,
            subtitle = subtitle,
            header = {
                ReflowingText(name, style = MaterialTheme.typography.bodyLarge)
                RowExtras(stack = false) {
                    if (info != null) InfoButton(name, info)
                    SettingLinkButton(name)
                    ResetSetting(name, changed, possible = default != null || defaultOrder != null) {
                        default?.let(onChange)
                        defaultOrder?.let(onReorder)
                    }
                }
                Spacer(Modifier.weight(1f))
            },
        ) {
            DragToggleChips(options, selected, onChange, onReorder)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> DragToggleChips(
    options: List<Pair<T, String>>,
    selected: Set<T>,
    onChange: (Set<T>) -> Unit,
    onReorder: (List<T>) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val order = options.map { it.first }
    val latestOrder by rememberUpdatedState(order)
    val latestSelected by rememberUpdatedState(selected)
    val latestChange by rememberUpdatedState(onChange)
    val latestReorder by rememberUpdatedState(onReorder)
    // Where each chip sits in the row, by option, as last laid out.
    val places = remember { HashMap<T, Rect>() }
    var dragging by remember { mutableStateOf<T?>(null) }
    var shift by remember { mutableStateOf(Offset.Zero) }
    val accent = MaterialTheme.colorScheme.primary
    val earlier = stringResource(R.string.layout_editor_popup_move_earlier)
    val later = stringResource(R.string.layout_editor_popup_move_later)

    fun move(from: Int, to: Int) {
        val now = latestOrder
        if (from !in now.indices || to !in now.indices || from == to) return
        latestReorder(now.toMutableList().apply { add(to, removeAt(from)) })
    }

    // Where the lifted chip would land: the place of the chip under its middle,
    // or of the nearest one, in the order as it stands.
    fun landing(lifted: T, by: Offset): Int? {
        val own = places[lifted] ?: return null
        val middle = own.center + by
        val others = places.filterKeys { it != lifted && it in latestOrder }
        if (others.isEmpty()) return null
        val under = others.entries.firstOrNull { it.value.contains(middle) }?.key
            ?: others.entries.minByOrNull { (it.value.center - middle).getDistanceSquared() }?.key
        return under?.let { latestOrder.indexOf(it) }?.takeIf { it >= 0 }
    }

    val lifted = dragging
    val to = lifted?.let { landing(it, shift) }
    val from = lifted?.let { order.indexOf(it) } ?: -1
    // The chip the line goes beside, and whether at its start.
    val mark: Pair<T, Boolean>? = if (lifted != null && to != null && to != from) order[to] to (to < from) else null

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(top = 8.dp),
    ) {
        for ((index, entry) in options.withIndex()) {
            val (option, label) = entry
            val on = option in selected
            val up = dragging == option
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .zIndex(if (up) 1f else 0f)
                    // Not while it is lifted, when its place is the finger's.
                    .onGloballyPositioned { if (dragging != option) places[option] = it.boundsInParent() }
                    .semantics(mergeDescendants = true) {
                        role = Role.Checkbox
                        toggleableState = ToggleableState(on)
                        onClick {
                            latestChange(if (on) latestSelected - option else latestSelected + option)
                            true
                        }
                        customActions = buildList {
                            if (index > 0) add(CustomAccessibilityAction(earlier) { move(index, index - 1); true })
                            if (index < options.lastIndex) add(CustomAccessibilityAction(later) { move(index, index + 1); true })
                        }
                    }
                    .pointerInput(option) {
                        val slop = viewConfiguration.touchSlop
                        val holdMs = viewConfiguration.longPressTimeoutMillis
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            var held = true
                            var tapped = false
                            withTimeoutOrNull(holdMs) {
                                var done = false
                                while (!done) {
                                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                                    when {
                                        change == null || change.isConsumed -> {
                                            held = false
                                            done = true
                                        }
                                        change.changedToUp() -> {
                                            held = false
                                            tapped = true
                                            change.consume()
                                            done = true
                                        }
                                        (change.position - down.position).getDistance() > slop -> {
                                            held = false
                                            done = true
                                        }
                                    }
                                }
                            }
                            if (tapped) {
                                val now = latestSelected
                                latestChange(if (option in now) now - option else now + option)
                            }
                            if (!held) return@awaitEachGesture
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            dragging = option
                            shift = Offset.Zero
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                change.consume()
                                if (!change.pressed) break
                                shift = change.position - down.position
                            }
                            val target = landing(option, shift)
                            val start = latestOrder.indexOf(option)
                            dragging = null
                            shift = Offset.Zero
                            if (target != null && start >= 0) move(start, target)
                        }
                    }
                    // After the touch, so the finger's position is the row's and not
                    // the moving chip's own.
                    .graphicsLayer {
                        if (up) {
                            translationX = shift.x
                            translationY = shift.y
                            scaleX = 1.06f
                            scaleY = 1.06f
                        }
                    }
                    .minimumInteractiveComponentSize()
                    .drawWithContent {
                        drawContent()
                        val at = mark
                        if (at != null && at.first == option) {
                            val gap = 4.dp.toPx()
                            val x = if (at.second) -gap else size.width + gap
                            drawLine(
                                accent,
                                Offset(x, size.height * 0.2f),
                                Offset(x, size.height * 0.8f),
                                strokeWidth = 2.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                        }
                    },
            ) {
                ToggleChipFace(label, on)
            }
        }
    }
}

/** A chip's face, the Material filter chip's: filled with a tick while on, outlined while off. */
@Composable
private fun ToggleChipFace(label: String, on: Boolean) {
    val shape = RoundedCornerShape(8.dp)
    val colors = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .height(32.dp)
            .clip(shape)
            .background(if (on) colors.secondaryContainer else Color.Transparent)
            .border(1.dp, if (on) Color.Transparent else colors.outline, shape)
            .padding(start = if (on) 8.dp else 16.dp, end = 16.dp),
    ) {
        if (on) {
            Icon(
                Icons.Outlined.Check,
                contentDescription = null,
                tint = colors.onSecondaryContainer,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = if (on) colors.onSecondaryContainer else colors.onSurfaceVariant,
            maxLines = 1,
        )
    }
}
