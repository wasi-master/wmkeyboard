package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.wasimaster.wmkeyboard.core.clipboard.ClipItem
import com.wasimaster.wmkeyboard.core.clipboard.ClipKind
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Description
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Image
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Link
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Movie
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Notes
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.PlayCircleOutline
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import com.wasimaster.wmkeyboard.ime.R
import com.wasimaster.wmkeyboard.ime.lock.ToolLock
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Paste chips whose time ran out, tucked at the end of the suggestion strip
 * (#1565) instead of gone, while [ClipboardSettings.tuckExpiredChip] is on;
 * with [ClipboardSettings.tuckAfterSeconds] set, new chips tuck sooner, or
 * at once, and only open full size when tapped.
 *
 * Kept by the service, which tucks a chip when its timer fires and takes one
 * out when it is brought back; provided around the keyboard like
 * [LocalClipStripActions], so the strip reaches it without another parameter
 * through `KeyboardScreen`. The list lives in memory only: like the chip it
 * came from, a tucked clip does not outlive the keyboard's process.
 */
@Stable
class TuckedClips(
    /** A tucked clip tapped, or let go on after a slide: it goes back on the strip as the paste chip. */
    val onRestore: (ClipItem) -> Unit,
) {
    /** Newest first, at most [MAX]. */
    val items = mutableStateListOf<ClipItem>()

    /** Puts [clip] on top of the stack, out of wherever it was in it. */
    fun tuck(clip: ClipItem) {
        items.removeAll { it.id == clip.id }
        items.add(0, clip)
        while (items.size > MAX) items.removeAt(items.lastIndex)
    }

    /** Takes [id] off the stack, when it is there. */
    fun remove(id: Long) {
        items.removeAll { it.id == id }
    }

    companion object {
        /** How many tucked clips wait at once; the oldest goes when another comes. */
        const val MAX = 4
    }
}

val LocalTuckedClips = staticCompositionLocalOf<TuckedClips?> { null }

/** What a tucked clip is, for its icon and colour. */
private enum class TuckedKind { TEXT, LINK, VIDEO_LINK, PICTURE, VIDEO, FILE }

private fun tuckedKind(clip: ClipItem): TuckedKind = when (clip.kind) {
    ClipKind.IMAGE -> TuckedKind.PICTURE
    ClipKind.VIDEO -> TuckedKind.VIDEO
    ClipKind.FILE, ClipKind.FOLDER -> TuckedKind.FILE
    ClipKind.LINK -> if (isVideoLink(clip.text)) TuckedKind.VIDEO_LINK else TuckedKind.LINK
    ClipKind.TEXT, ClipKind.HTML -> if (startsAsLink(clip.text)) {
        val text = clip.text.trim()
        when {
            text.any { it.isWhitespace() } -> TuckedKind.TEXT
            isVideoLink(text) -> TuckedKind.VIDEO_LINK
            else -> TuckedKind.LINK
        }
    } else {
        TuckedKind.TEXT
    }
}

/** Whether [text] opens on a web address, past any space in front of it. Nothing is copied to find out. */
private fun startsAsLink(text: String): Boolean {
    val at = text.indexOfFirst { !it.isWhitespace() }
    return at >= 0 && (text.startsWith("http://", at) || text.startsWith("https://", at))
}

/** A link to a video site the user is likely to want told apart from other links. */
private fun isVideoLink(text: String): Boolean {
    val host = text.trim().substringAfter("://").substringBefore('/').substringBefore('?').lowercase()
    return VideoHosts.any { host == it || host.endsWith(".$it") }
}

private val VideoHosts = listOf("youtube.com", "youtu.be", "vimeo.com", "twitch.tv", "dailymotion.com")

private fun TuckedKind.icon(): ImageVector = when (this) {
    TuckedKind.TEXT -> Icons.Outlined.Notes
    TuckedKind.LINK -> Icons.Outlined.Link
    TuckedKind.VIDEO_LINK -> Icons.Outlined.PlayCircleOutline
    TuckedKind.PICTURE -> Icons.Outlined.Image
    TuckedKind.VIDEO -> Icons.Outlined.Movie
    TuckedKind.FILE -> Icons.Outlined.Description
}

/**
 * The colour a kind wears: the theme's own ink for text, its accent for a
 * link, and a fixed hue each for the rest, muted by being drawn over the
 * chip colour, so the kinds stay apart on any theme.
 */
private fun TuckedKind.tint(kb: KbTheme): Color = when (this) {
    TuckedKind.TEXT -> kb.toolbarIcon
    TuckedKind.LINK -> kb.accent
    TuckedKind.VIDEO_LINK -> Color(0xFFE5534B)
    TuckedKind.PICTURE -> Color(0xFF4CAF7A)
    TuckedKind.VIDEO -> Color(0xFFB37FEB)
    TuckedKind.FILE -> Color(0xFFE0A84A)
}

/** The size of one tucked clip's circle, and how much of the one under it each covers. */
private val TuckedSize = 26.dp
private val TuckedOverlap = 12.dp

/** How far a finger slides along an upright stack to go from one clip to the next. */
private val TuckedSlideStep = 16.dp

/**
 * Whether [TuckedClipsStack] has a clip to draw for [state]: the same tests it
 * makes, for the bar deciding whether to fold the strip away under the tools
 * row while the stack is the strip's only content (Telegram).
 */
@Composable
internal fun tuckedClipsShown(state: KeyboardUiState): Boolean {
    val tucked = LocalTuckedClips.current ?: return false
    if (!state.settings.clipboard.tuckExpiredChip || !state.settings.clipboard.suggestRecent) return false
    val locked by ToolLock.closed.collectAsState()
    if (ToolbarTool.CLIPBOARD in locked) return false
    val showing = state.clipboardSuggestion?.id
    return tucked.items.any { clip ->
        clip.id != showing && !clip.sensitive && state.clipboardItems.any { it.id == clip.id }
    }
}

/**
 * The tucked clips (#1565), at the strip's end: a small stack of circles, one
 * per clip, each with its kind's icon and colour, the newest on top at the
 * right. A tap brings back the one under the finger. Slid along, the stack
 * opens the clip under the finger into a pill beside it, showing what it
 * holds, and closes it again as the finger moves on to the next; letting go
 * brings back the one that is open. Nothing is drawn while the stack is empty
 * or the setting is off, and only clips still in the history are offered.
 *
 * Drawn at the end of the toolbar too, while the toolbar holds the strip's
 * row with no panel open (Telegram): at rest the tools take that row, and a
 * stack drawn only on the strip was never seen there, so "Straight away"
 * left a copy with no chip anywhere.
 *
 * With the recent words stacked in the strip (#1942) the circles are stacked
 * too, one over the other from the top down, newest first and in front. The
 * strip is tall enough for them there, and side by side they took a column's
 * width from the words.
 */
@Composable
internal fun TuckedClipsStack(state: KeyboardUiState) {
    val tucked = LocalTuckedClips.current ?: return
    if (!state.settings.clipboard.tuckExpiredChip || !state.settings.clipboard.suggestRecent) return
    // A locked clipboard shows none of its clips here either (#1811).
    val locked by ToolLock.closed.collectAsState()
    if (ToolbarTool.CLIPBOARD in locked) return
    val inHistory = remember(state.clipboardItems) { state.clipboardItems.mapTo(HashSet()) { it.id } }
    val showing = state.clipboardSuggestion?.id
    val clips = tucked.items.filter { it.id in inHistory && it.id != showing && !it.sensitive }
    if (clips.isEmpty()) return
    val kb = LocalKbTheme.current
    val feedback = LocalKeyPressFeedback.current
    // Oldest at the left, newest last: drawn last, so on top, and nearest the edge.
    val drawn = clips.asReversed()
    var open by remember { mutableStateOf<Long?>(null) }
    val drawnNow by rememberUpdatedState(drawn)
    val restore by rememberUpdatedState(tucked.onRestore)
    val stepPx = with(LocalDensity.current) { (TuckedSize - TuckedOverlap).toPx() }
    val sizePx = with(LocalDensity.current) { TuckedSize.toPx() }
    val upright = recentStackOn(state)
    Row(
        modifier = Modifier.padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val opened = drawn.firstOrNull { it.id == open }
        if (opened != null) TuckedPreview(opened, kb)
        if (upright) {
            TuckedColumn(drawn, open, room = stripRoom(state), kb, onOpen = { open = it }, onRestore = restore)
            return@Row
        }
        // One box as wide as the overlapped circles, each set in by a step,
        // so the finger's x names the circle under it by simple division.
        Box(
            modifier = Modifier
                .width(TuckedSize + (TuckedSize - TuckedOverlap) * (drawn.size - 1))
                .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    fun at(x: Float): ClipItem? {
                        val list = drawnNow
                        if (list.isEmpty()) return null
                        // The circles overlap, so the one on top at x is the
                        // last whose left edge x has passed.
                        val index = (x / stepPx).toInt().coerceIn(0, list.lastIndex)
                        return if (x > (list.lastIndex * stepPx) + sizePx) list.last() else list[index]
                    }
                    var current = at(down.position.x)
                    open = current?.id
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        change.consume()
                        if (!change.pressed) {
                            // The service buzzes for the restore itself.
                            current?.let { clip -> restore(clip) }
                            break
                        }
                        val next = at(change.position.x)
                        if (next?.id != current?.id) {
                            current = next
                            open = next?.id
                            feedback()
                        }
                    }
                    open = null
                }
            },
        ) {
            for ((index, clip) in drawn.withIndex()) {
                TuckedCircle(
                    clip, kb, index, isOpen = clip.id == open,
                    modifier = Modifier.offset(x = (TuckedSize - TuckedOverlap) * index),
                ) { restore(clip) }
            }
        }
    }
}

/** Which clip of an upright stack of [count] is under [y], counted from the newest at the top. */
internal fun tuckedColumnAt(y: Float, sizePx: Float, stepPx: Float, count: Int): Int {
    // The newest lies over the rest, so all of its circle is its own and each
    // one under it shows only the step it sticks out by.
    if (count <= 1 || y <= sizePx || stepPx <= 0f) return 0
    return ceil((y - sizePx) / stepPx).toInt().coerceIn(0, count - 1)
}

/**
 * The stack upright (#1942), in [room] of strip: [drawn] is oldest first, and
 * the newest is at the top, over the others. A slide up or down walks them a
 * [TuckedSlideStep] at a time wherever it leaves the stack, since what shows of
 * each one is thinner than a finger.
 */
@Composable
private fun TuckedColumn(
    drawn: List<ClipItem>,
    open: Long?,
    room: Dp,
    kb: KbTheme,
    onOpen: (Long?) -> Unit,
    onRestore: (ClipItem) -> Unit,
) {
    val feedback = LocalKeyPressFeedback.current
    val newestFirst = drawn.asReversed()
    val gaps = (drawn.size - 1).coerceAtLeast(1)
    val step = minOf(TuckedSize - TuckedOverlap, ((room - TuckedSize) / gaps).coerceAtLeast(0.dp))
    val clipsNow by rememberUpdatedState(newestFirst)
    val openNow by rememberUpdatedState(onOpen)
    val restoreNow by rememberUpdatedState(onRestore)
    val stepNow by rememberUpdatedState(with(LocalDensity.current) { step.toPx() })
    Box(
        modifier = Modifier
            .width(TuckedSize)
            .height(TuckedSize + step * (drawn.size - 1))
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val from = tuckedColumnAt(down.position.y, TuckedSize.toPx(), stepNow, clipsNow.size)
                    var current = clipsNow.getOrNull(from)
                    openNow(current?.id)
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        change.consume()
                        if (!change.pressed) {
                            current?.let { clip -> restoreNow(clip) }
                            break
                        }
                        val moved = ((change.position.y - down.position.y) / TuckedSlideStep.toPx()).roundToInt()
                        val next = clipsNow.getOrNull((from + moved).coerceIn(0, (clipsNow.size - 1).coerceAtLeast(0)))
                        if (next?.id != current?.id) {
                            current = next
                            openNow(next?.id)
                            feedback()
                        }
                    }
                    openNow(null)
                }
            },
    ) {
        for ((index, clip) in newestFirst.withIndex()) {
            TuckedCircle(
                // The one open comes to the front, so its icon can be seen.
                clip, kb, index = if (clip.id == open) newestFirst.size else newestFirst.size - 1 - index,
                isOpen = clip.id == open,
                modifier = Modifier.offset(y = step * index),
            ) { onRestore(clip) }
        }
    }
}

/** One tucked clip's circle. */
@Composable
private fun TuckedCircle(
    clip: ClipItem,
    kb: KbTheme,
    index: Int,
    isOpen: Boolean,
    modifier: Modifier,
    onRestore: () -> Unit,
) {
    val kind = tuckedKind(clip)
    val tint = kind.tint(kb)
    val label = tuckedLabel(clip, kind)
    val description = stringResource(R.string.ime_tucked_clip_desc, label)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .zIndex(index.toFloat())
            .size(TuckedSize)
            .background(kb.chip, CircleShape)
            .background(tint.copy(alpha = if (isOpen) 0.38f else 0.2f), CircleShape)
            .border(1.dp, kb.board.copy(alpha = 0.6f), CircleShape)
            .semantics {
                contentDescription = description
                onClick {
                    onRestore()
                    true
                }
            },
    ) {
        Icon(kind.icon(), contentDescription = null, tint = tint, modifier = Modifier.size(15.dp))
    }
}

/** What the open clip holds, in a pill left of the stack. */
@Composable
private fun TuckedPreview(clip: ClipItem, kb: KbTheme) {
    val kind = tuckedKind(clip)
    val tint = kind.tint(kb)
    val shape = RoundedCornerShape(50)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .padding(end = 6.dp)
            .widthIn(max = 180.dp)
            .background(kb.chip, shape)
            .background(tint.copy(alpha = 0.14f), shape)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Icon(kind.icon(), contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            tuckedLabel(clip, kind),
            color = kb.clipChipInk(),
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The words a tucked clip is shown by: its text on one line, or what it is when it has none. */
@Composable
private fun tuckedLabel(clip: ClipItem, kind: TuckedKind): String = when (kind) {
    TuckedKind.PICTURE -> stringResource(R.string.ime_tucked_clip_picture)
    TuckedKind.VIDEO, TuckedKind.FILE -> clip.fileName ?: stringResource(R.string.ime_tucked_clip_file)
    else -> tuckedText(clip.text)
}

/**
 * The start of [text] on one line: its runs of spaces and line breaks each
 * made one space. Only as much of it is tidied as that takes, since a clip
 * can be a whole book. Tidying the start of the text gives the start of the
 * whole text tidied: a run cut short is one space either way.
 */
internal fun tuckedText(text: String): String {
    var start = 0
    while (start < text.length && text[start].isWhitespace()) start++
    var end = text.length
    while (end > start && text[end - 1].isWhitespace()) end--
    var size = minOf(TUCKED_TEXT_CHARS * 2, end - start)
    while (true) {
        val line = text.substring(start, start + size).replace(Whitespace, " ")
        if (line.length >= TUCKED_TEXT_CHARS || size == end - start) return line.take(TUCKED_TEXT_CHARS)
        size = minOf(size * 2, end - start)
    }
}

/** How much of a tucked clip's text its preview is given; its width shows less. */
private const val TUCKED_TEXT_CHARS = 80

private val Whitespace = Regex("\\s+")
