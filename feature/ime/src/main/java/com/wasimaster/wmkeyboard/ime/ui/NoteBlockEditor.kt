package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.core.notes.NoteAttachments
import com.wasimaster.wmkeyboard.core.notes.rich.NoteFold
import com.wasimaster.wmkeyboard.core.notes.rich.NoteMarkup
import com.wasimaster.wmkeyboard.core.notes.rich.NoteOutline
import com.wasimaster.wmkeyboard.core.settings.NoteStickyHeadings
import com.wasimaster.wmkeyboard.core.settings.NotesSettings
import com.wasimaster.wmkeyboard.core.ui.fieldCaret
import com.wasimaster.wmkeyboard.core.ui.rememberCaretBlink
import com.wasimaster.wmkeyboard.ime.CaptureSelectionAction
import com.wasimaster.wmkeyboard.ime.CaretText
import com.wasimaster.wmkeyboard.ime.NoteBlock
import com.wasimaster.wmkeyboard.ime.NoteBlockList
import com.wasimaster.wmkeyboard.ime.NoteBlocks
import com.wasimaster.wmkeyboard.ime.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * The keyboard's editor for a long note (#1588).
 *
 * [NoteRichField] and [ClipEditText] lay the whole note out as one text, and
 * read all of it again, on every key: past some 20,000 characters a key
 * press took longer than a frame. Here the note is cut into blocks
 * ([NoteBlocks]: a line each, a code block or a table whole) and drawn in a
 * lazy list, so only the blocks on screen are laid out, and a key lays out
 * again only the block it typed in. The text is still the note's: the
 * service edits it whole, every offset here is one of the note's, and the
 * blocks are only how it is drawn.
 *
 * The caret, a tap, a double tap, a hold that stretches word by word and a
 * drag from either end of a selection all work across blocks. The overlay's
 * handles are drawn when the selection is inside one block; one that spans
 * blocks has the bar only (Cut, Copy, Paste, Select all), as the overlay
 * draws handles in one text.
 */

/** Whether the note with [noteId] is edited as blocks: once long in a visit, it stays so until the editor closes. */
@Composable
internal fun rememberLongNote(noteId: Long, body: String): Boolean {
    val long = remember(noteId) { booleanArrayOf(false) }
    if (body.length > NoteBlocks.LONG_NOTE) long[0] = true
    return long[0]
}

/**
 * [count] of [body], the words under the editor. A long note is counted
 * after a pause in typing and off the main thread, so a key never waits on
 * a count of the whole note.
 */
@Composable
internal fun rememberNoteWords(body: String, count: (String) -> Int): Int {
    if (body.length <= NoteBlocks.LONG_NOTE) return remember(body) { count(body) }
    val words = remember { mutableIntStateOf(count(body)) }
    val latestCount by rememberUpdatedState(count)
    LaunchedEffect(body) {
        delay(WORDS_PAUSE_MS)
        words.intValue = withContext(Dispatchers.Default) { latestCount(body) }
    }
    return words.intValue
}

private const val WORDS_PAUSE_MS = 400L

/**
 * A long note's body in the keyboard's editor, rich ([rich]) or as its
 * Markdown, with the keys ([focused]) or without them, when a tap gives it
 * them ([onFocusAt], with the note's offset under the finger). A tap on a
 * task's box ticks it ([onTaskToggle], with the note's line).
 */
@Composable
internal fun NoteBlockBody(
    noteId: Long,
    source: String,
    focused: Boolean,
    rich: Boolean,
    settings: NotesSettings,
    placeholder: String,
    textColor: Color,
    placeholderColor: Color,
    dimColor: Color,
    accent: Color,
    codeBackground: Color,
    onFocusAt: (Int?) -> Unit,
    onTaskToggle: (Int) -> Unit,
) {
    val kept = remember(noteId) { arrayOfNulls<NoteBlockList>(1) }
    val list = remember(noteId, source) { NoteBlocks.of(source, kept[0]).also { kept[0] = it } }
    val look = rememberNoteBlockLook(noteId, list, rich, focused, settings)
    val handle = LocalCaptureCaret.current
    val session = remember { NoteBlockSession() }
    val haptic = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    var caretBar by remember(source) { mutableStateOf(false) }
    val toApp = focused && handle.toApp
    val selecting = focused && handle.hasSelection && handle.selectionEnd <= source.length
    val caretShown = focused && !selecting && !toApp
    val caret = handle.at.coerceIn(0, source.length)
    val lit = rememberCaretBlink(caret to source, LocalKbTheme.current.reduceMotion, caretShown)
    SideEffect {
        session.source = source
        session.handle = handle
        session.haptic = haptic
        session.setCaretBar = { caretBar = it }
        session.onFocusAt = onFocusAt
        session.onTaskToggle = onTaskToggle
        session.onFold = { line -> look.toggle(line, handle.takeIf { focused }) }
    }
    val marks = NoteBlockMarks(
        focused = focused,
        toApp = toApp,
        caret = if (caretShown) caret else -1,
        at = caret,
        caretBlock = if (focused) list.blocks[list.indexAt(caret)].id else -1L,
        selectionStart = if (selecting) handle.selectionStart else -1,
        selectionEnd = if (selecting) handle.selectionEnd else -1,
        crossing = selecting && list.indexAt(handle.selectionStart) != list.indexAt(handle.selectionEnd),
        caretBar = focused && caretBar && !selecting,
    )
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val switchShown = focused && handle.onFocusSwitch != null
        val switchRoom = if (switchShown) LocalKbTheme.current.fieldButtonDp.dp + 4.dp else 0.dp
        val arrowRoom = if (look.hasArrows) FOLD_ARROW_ROOM else 0.dp
        val density = LocalDensity.current
        val widthSp = with(density) { ((maxWidth - switchRoom - arrowRoom) * 0.98f).toSp() }
        val rowLook = remember(rich, textColor, dimColor, accent, codeBackground, widthSp, arrowRoom, lit) {
            NoteBlockRowLook(rich, textColor, dimColor, accent, codeBackground, widthSp, arrowRoom, lit)
        }
        Box(
            Modifier
                .fillMaxSize()
                .then(if (switchShown) Modifier.padding(end = switchRoom) else Modifier)
                .then(if (toApp) Modifier.alpha(FieldToAppAlpha) else Modifier),
        ) {
            NoteBlockColumn(look, session, listState, rowLook, marks, source.length)
            if (source.isEmpty()) {
                Text(
                    text = if (toApp) stringResource(R.string.ime_capture_focus_app_hint) else placeholder,
                    color = placeholderColor,
                    fontSize = NOTE_BLOCK_FONT,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
            if (focused && look.stickies.isNotEmpty()) NoteBlockSticky(look, listState, session)
        }
        if (focused) FieldFocusSwitch(handle, Modifier.align(Alignment.TopEnd))
    }
    if (focused) {
        val covered = if (look.stickies.isEmpty()) 0.dp else NOTE_STICKY_HEIGHT
        // A selection the keys stretch into another block (Shift and an arrow,
        // Select line) is followed by its moving end, as the caret is. Not
        // Select all, which would jump to the note's end.
        val follows = caretShown || (selecting && !toApp && handle.selectionEnd - handle.selectionStart < source.length)
        KeepBlockCaretInView(listState, session, look.shown, caret, source, covered, active = follows)
        BlockFoldFollowsCaret(source, handle, look)
    }
}

/** Where the caret and the selection are, in the note's offsets, for the rows to find theirs in. */
private data class NoteBlockMarks(
    val focused: Boolean,
    val toApp: Boolean,
    /** The caret to draw, or -1. */
    val caret: Int,
    /** Where the caret is, drawn or not, and its block. */
    val at: Int,
    val caretBlock: Long,
    /** The selection, or -1 for both. */
    val selectionStart: Int,
    val selectionEnd: Int,
    /** Whether the selection spans more than one block. */
    val crossing: Boolean,
    /** Paste and Select all offered at the caret (#434). */
    val caretBar: Boolean,
)

/** How every row is drawn. */
@Stable
private class NoteBlockRowLook(
    val rich: Boolean,
    val textColor: Color,
    val dimColor: Color,
    val accent: Color,
    val codeBackground: Color,
    val widthSp: TextUnit,
    val arrowRoom: Dp,
    val lit: State<Boolean>,
)

/** What a row hands the selection overlay: a span in its own offsets, and the bar's actions. */
private data class NoteBlockPublish(
    val start: Int,
    val end: Int,
    val actions: List<SelectionBarAction>,
    val dismissOnOutsideTap: Boolean,
)

@Composable
private fun NoteBlockColumn(
    look: NoteBlockLook,
    session: NoteBlockSession,
    listState: LazyListState,
    rowLook: NoteBlockRowLook,
    marks: NoteBlockMarks,
    length: Int,
) {
    val shown = look.shown
    val actions = rememberNoteBlockActions(session, wholeSelected = marks.selectionEnd - marks.selectionStart == length)
    // A selection over blocks has its bar on the caret's block, or the first one of it in view.
    val barBlock by remember(marks, shown) {
        derivedStateOf<Long?> {
            if (!marks.crossing) return@derivedStateOf null
            val visible = listState.layoutInfo.visibleItemsInfo
            if (visible.any { it.key == marks.caretBlock }) return@derivedStateOf marks.caretBlock
            visible.firstNotNullOfOrNull { item ->
                shown.getOrNull(item.index)?.takeIf { it.end >= marks.selectionStart && it.start <= marks.selectionEnd }?.id
            }
        }
    }
    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
        items(shown, key = { it.id }, contentType = { if (it.lineCount == 1) 0 else 1 }) { block ->
            val publish = publishFor(block, marks, barBlock, actions)
            val from = if (marks.selectionStart >= 0) (marks.selectionStart - block.start).coerceIn(0, block.text.length) else 0
            val to = if (marks.selectionStart >= 0) (marks.selectionEnd - block.start).coerceIn(0, block.text.length) else 0
            NoteBlockRow(
                block = block,
                session = session,
                look = rowLook,
                arrow = look.arrow(block),
                caret = if (marks.caret in block.start..block.end) marks.caret - block.start else -1,
                selectionFrom = from,
                selectionTo = to,
                publish = publish,
                focused = marks.focused,
            )
        }
        item(key = END_KEY) { NoteBlockEnd(session, marks.focused) }
    }
}

private const val END_KEY = "end"

/** The bar's actions: on a selection, and at the caret. */
private class NoteBlockActions(val selection: List<SelectionBarAction>, val caret: List<SelectionBarAction>)

@Composable
private fun rememberNoteBlockActions(session: NoteBlockSession, wholeSelected: Boolean): NoteBlockActions {
    val cut = stringResource(CommonR.string.common_cut)
    val copy = stringResource(CommonR.string.common_copy)
    val paste = stringResource(CommonR.string.common_paste)
    val all = stringResource(CommonR.string.common_select_all)
    return remember(session, cut, copy, paste, all, wholeSelected) {
        fun act(action: CaptureSelectionAction) = session.handle.onSelectionAction(action)
        val selection = buildList {
            add(SelectionBarAction(cut) { act(CaptureSelectionAction.CUT) })
            add(SelectionBarAction(copy) { act(CaptureSelectionAction.COPY) })
            add(SelectionBarAction(paste) { act(CaptureSelectionAction.PASTE) })
            if (!wholeSelected) add(SelectionBarAction(all) { act(CaptureSelectionAction.SELECT_ALL) })
        }
        val caret = buildList {
            add(SelectionBarAction(paste) { session.setCaretBar(false); act(CaptureSelectionAction.PASTE) })
            add(SelectionBarAction(all) { session.setCaretBar(false); act(CaptureSelectionAction.SELECT_ALL) })
        }
        NoteBlockActions(selection, caret)
    }
}

/** What [block]'s row hands the overlay, if anything. */
private fun publishFor(block: NoteBlock, marks: NoteBlockMarks, barBlock: Long?, actions: NoteBlockActions): NoteBlockPublish? {
    if (!marks.focused || marks.toApp) return null
    val start = block.start
    fun holds(offset: Int) = offset >= start && offset <= block.end
    return when {
        marks.selectionStart >= 0 && !marks.crossing && holds(marks.selectionStart) ->
            NoteBlockPublish(marks.selectionStart - start, marks.selectionEnd - start, actions.selection, dismissOnOutsideTap = false)
        marks.selectionStart >= 0 && marks.crossing && block.id == barBlock -> {
            val at = when {
                block.id == marks.caretBlock -> marks.at
                holds(marks.selectionStart) -> marks.selectionStart
                else -> start
            }.coerceIn(start, block.end) - start
            NoteBlockPublish(at, at, actions.selection, dismissOnOutsideTap = false)
        }
        marks.caretBar && block.id == marks.caretBlock && marks.caret >= 0 ->
            NoteBlockPublish(marks.caret - start, marks.caret - start, actions.caret, dismissOnOutsideTap = true)
        else -> null
    }
}

/** Where each drawn block is, asked at the time by the gestures that cross blocks. */
private class NoteBlockPlaced {
    var start = 0
    var text = ""
    var coordinates: LayoutCoordinates? = null
    var layout: TextLayoutResult? = null

    fun current(): TextLayoutResult? = layout?.takeIf { it.layoutInput.text.text == text }
}

/** What the rows share: the note, the caret's handle, and every drawn block by id. Plain fields, read at the time. */
@Stable
private class NoteBlockSession {
    val places = HashMap<Long, NoteBlockPlaced>()
    var source = ""
    var handle = CaptureCaretHandle(0, {})
    var haptic: HapticFeedback? = null
    var setCaretBar: (Boolean) -> Unit = {}
    var onFocusAt: (Int?) -> Unit = {}
    var onTaskToggle: (Int) -> Unit = {}
    var onFold: (Int) -> Unit = {}

    /**
     * The note's offset under [position], in [from]'s space: in the drawn
     * block nearest it, so a finger past the top or the bottom of a block
     * still finds the one it is over.
     */
    fun offsetAt(from: LayoutCoordinates, position: Offset): Int? {
        var best: NoteBlockPlaced? = null
        var bestPoint = Offset.Zero
        var bestDistance = Float.MAX_VALUE
        for (placed in places.values) {
            val at = placed.coordinates?.takeIf { it.isAttached } ?: continue
            if (placed.current() == null) continue
            val local = at.localPositionOf(from, position)
            val height = at.size.height.toFloat()
            val distance = when {
                local.y < 0f -> -local.y
                local.y > height -> local.y - height
                else -> 0f
            }
            if (distance < bestDistance) {
                bestDistance = distance
                best = placed
                bestPoint = local
            }
        }
        val placed = best ?: return null
        val layout = placed.current() ?: return null
        val height = layout.size.height.toFloat()
        val point = Offset(bestPoint.x, bestPoint.y.coerceIn(0f, (height - 1f).coerceAtLeast(0f)))
        return placed.start + layout.getOffsetForPosition(point).coerceIn(0, layout.layoutInput.text.length)
    }

    /** The word at [offset] selected, or the caret put there on no word: false then, the cue for Paste at the caret. */
    fun selectWord(offset: Int): Boolean {
        val span = CaretText.wordSpanAt(source, offset)
        if (span == null) handle.onCaretTap(offset) else handle.onSelect(span.first, span.last + 1)
        return span != null
    }
}

/** One block drawn: its text, the caret and the selection where they fall in it, its decorations, and the gestures. */
@Composable
private fun NoteBlockRow(
    block: NoteBlock,
    session: NoteBlockSession,
    look: NoteBlockRowLook,
    arrow: Boolean?,
    caret: Int,
    selectionFrom: Int,
    selectionTo: Int,
    publish: NoteBlockPublish?,
    focused: Boolean,
) {
    val text = block.text
    val placed = remember(session) { NoteBlockPlaced() }
    SideEffect {
        placed.start = block.start
        placed.text = text
    }
    DisposableEffect(session, block.id) {
        session.places[block.id] = placed
        onDispose { if (session.places[block.id] === placed) session.places.remove(block.id) }
    }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val styled = remember(block.body, look) {
        if (!look.rich) {
            null
        } else {
            NoteRichStyle.annotate(text, NOTE_BLOCK_FONT, look.textColor, look.dimColor, look.accent, look.codeBackground) { line ->
                "$PICTURE_ID${line.start}"
            }
        }
    }
    val pictures = rememberBlockPictures(styled, text, look.widthSp)
    val arrows = remember(text, arrow) { arrow?.let { NoteFoldView(NoteFold.of(text) { false }, mapOf(0 to it)) } }
    val overlay = LocalSelectionOverlay.current
    val owner = remember { SelectionAnchor() }
    val gestures = if (focused) Modifier.noteBlockGestures(session, placed) else Modifier.noteBlockTaps(session, placed)
    Box(Modifier.fillMaxWidth().then(gestures)) {
        Text(
            text = styled?.text ?: AnnotatedString(text),
            color = look.textColor,
            fontSize = NOTE_BLOCK_FONT,
            inlineContent = pictures,
            onTextLayout = {
                layout = it
                placed.layout = it
                overlay?.moved(owner)
            },
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned {
                    placed.coordinates = it
                    owner.coordinates = it
                    overlay?.moved(owner)
                }
                .selectionHighlight(text, selectionFrom, selectionTo, look.accent.copy(alpha = HighlightAlpha)) { layout }
                .drawBehind {
                    val l = layout?.takeIf { it.layoutInput.text.text == text } ?: return@drawBehind
                    if (styled != null) with(NoteRichStyle) { drawDecorations(styled, l, look.textColor, look.dimColor, look.accent) }
                    if (styled != null && arrows != null) with(arrows) { drawArrows(styled, l, look.dimColor, look.accent) }
                }
                .fieldCaret(caret, text, look.textColor, look.lit) { layout }
                .then(if (styled != null) Modifier.noteBlockMarks(session, placed, block, styled, arrows) else Modifier)
                .absolutePadding(right = look.arrowRoom),
        )
        PublishSelection(
            owner = owner,
            shown = publish != null,
            start = publish?.start ?: 0,
            end = publish?.end ?: 0,
            coordinates = { owner.coordinates },
            layout = { layout?.takeIf { it.layoutInput.text.text == text } },
            actions = publish?.actions.orEmpty(),
            dismissOnOutsideTap = publish?.dismissOnOutsideTap == true,
            // The moving end becomes the caret, so the strip follows the handle.
            onChange = { s, e, movedStart ->
                val base = placed.start
                if (movedStart) session.handle.onSelect(e + base, s + base) else session.handle.onSelect(s + base, e + base)
            },
            onDismiss = { session.setCaretBar(false) },
        )
    }
}

/** A row of pictures stands in for its line's text, as wide as the field, as in [NoteRichField]. */
@Composable
private fun rememberBlockPictures(styled: NoteRichStyle.Styled?, text: String, widthSp: TextUnit): Map<String, InlineTextContent> {
    val context = LocalContext.current
    return remember(styled, widthSp) {
        val lines = styled?.read?.lines?.filter { it.kind == NoteMarkup.LineKind.IMAGES }.orEmpty()
        lines.associate { line ->
            val urls = NoteMarkup.images(text.substring(line.start, line.end)).map { it.second }
            val height = if (urls.size > 1) PICTURE_ROW_SP else PICTURE_SINGLE_SP
            "$PICTURE_ID${line.start}" to InlineTextContent(Placeholder(widthSp, height.sp, PlaceholderVerticalAlign.TextCenter)) {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (url in urls) {
                        AsyncImage(
                            model = NoteAttachments.file(context.filesDir, url) ?: url,
                            imageLoader = rememberMediaImageLoader(),
                            contentDescription = null,
                            contentScale = if (urls.size > 1) ContentScale.Crop else ContentScale.Fit,
                            alignment = Alignment.CenterStart,
                            modifier = Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(6.dp)),
                        )
                    }
                }
            }
        }
    }
}

private val NOTE_BLOCK_FONT = 14.sp
private const val PICTURE_ID = "note-block-picture-"
private const val PICTURE_ROW_SP = 96
private const val PICTURE_SINGLE_SP = 132

/**
 * A task's box or a heading's arrow, drawn on the row: the tap on it is
 * taken here, before the row's own gestures see it.
 */
private fun Modifier.noteBlockMarks(
    session: NoteBlockSession,
    placed: NoteBlockPlaced,
    block: NoteBlock,
    styled: NoteRichStyle.Styled,
    arrows: NoteFoldView?,
): Modifier = pointerInput(styled, arrows, block.firstLine) {
    val firstLine = block.firstLine
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val l = placed.current() ?: return@awaitEachGesture
        val heading = arrows?.let { with(it) { arrowAt(styled, l, down.position, size.width) } }
        val task = if (heading == null) NoteRichStyle.taskAt(styled, l, down.position) else null
        if (heading == null && task == null) return@awaitEachGesture
        down.consume()
        val up = waitForUpOrCancellation() ?: return@awaitEachGesture
        up.consume()
        session.haptic?.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (heading != null) session.onFold(firstLine + heading) else if (task != null) session.onTaskToggle(firstLine + task)
    }
}

/** The body without the keys: a tap gives it them, the caret under the finger. */
private fun Modifier.noteBlockTaps(session: NoteBlockSession, placed: NoteBlockPlaced): Modifier = pointerInput(session, placed) {
    awaitEachGesture {
        val down = awaitFirstDown()
        val up = waitForUpOrCancellation() ?: return@awaitEachGesture
        up.consume()
        val l = placed.current()
        session.onFocusAt(l?.let { placed.start + it.getOffsetForPosition(down.position).coerceIn(0, it.layoutInput.text.length) })
    }
}

/** What a finger on a row turned out to be; see [fieldTextGestures], which this follows. */
private enum class BlockTouch { TAP, HOLD, DRAG_END, GONE }

/** One end of the selection a finger landed on: which, and the middle of its line, in the row's space. */
private class BlockSelectionEnd(val start: Boolean, val lineMiddle: Offset)

/**
 * [fieldTextGestures] for one block of the note: a tap, a double tap, a
 * hold that stretches word by word, and a drag from either end of the
 * selection. Every position is turned into the note's offset through
 * [NoteBlockSession.offsetAt], so a stretch or a drag carries on into the
 * blocks above and below the one it started on.
 */
private fun Modifier.noteBlockGestures(session: NoteBlockSession, placed: NoteBlockPlaced): Modifier = pointerInput(session, placed) {
    val slop = viewConfiguration.touchSlop
    val holdMs = viewConfiguration.longPressTimeoutMillis
    val doubleMs = viewConfiguration.doubleTapTimeoutMillis
    val reach = BlockHandleReach.toPx()
    val drop = BlockHandleDrop.toPx()
    val doubleSlop = BlockDoubleTapSlop.toPx()
    var lastUp = 0L
    var lastAt = Offset.Zero
    awaitEachGesture {
        val down = awaitFirstDown()
        fun offsetAt(position: Offset): Int? = placed.coordinates?.takeIf { it.isAttached }?.let { session.offsetAt(it, position) }
        val held = session.handle
        val grabbed = if (held.hasSelection) selectionEndOn(placed, held, down.position, reach, drop) else null
        var outcome = BlockTouch.HOLD
        var upTime = 0L
        withTimeoutOrNull(holdMs) {
            var done = false
            while (!done) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id }
                when {
                    change == null -> { outcome = BlockTouch.GONE; done = true }
                    change.changedToUp() -> {
                        outcome = if (change.isConsumed) BlockTouch.GONE else BlockTouch.TAP
                        upTime = change.uptimeMillis
                        if (!change.isConsumed) change.consume()
                        done = true
                    }
                    change.isConsumed -> { outcome = BlockTouch.GONE; done = true }
                    (change.position - down.position).getDistance() > slop -> {
                        outcome = if (grabbed != null) BlockTouch.DRAG_END else BlockTouch.GONE
                        if (grabbed != null) change.consume()
                        done = true
                    }
                }
            }
        }
        when (outcome) {
            BlockTouch.GONE -> Unit
            BlockTouch.TAP -> {
                val offset = offsetAt(down.position) ?: return@awaitEachGesture
                val double = down.uptimeMillis - lastUp <= doubleMs && (down.position - lastAt).getDistance() <= doubleSlop
                if (double) {
                    lastUp = 0L
                    session.setCaretBar(!session.selectWord(offset))
                    return@awaitEachGesture
                }
                lastUp = upTime
                lastAt = down.position
                session.setCaretBar(false)
                session.handle.onCaretTap(offset)
            }
            BlockTouch.DRAG_END -> {
                val end = grabbed ?: return@awaitEachGesture
                // Where the finger is from the middle of the end's line, so the
                // end follows the finger and not the point under it.
                val grab = down.position - end.lineMiddle
                val fixed = if (end.start) held.selectionEnd else held.selectionStart
                var last = -1
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    change.consume()
                    if (!change.pressed) break
                    val offset = offsetAt(change.position - grab) ?: continue
                    val length = session.source.length
                    // An end never crosses the other: one character stays selected.
                    val moved = if (end.start) offset.coerceAtMost(fixed - 1).coerceAtLeast(0) else offset.coerceAtLeast(fixed + 1).coerceAtMost(length)
                    if (moved == last) continue
                    last = moved
                    session.handle.onSelect(fixed, moved)
                }
            }
            BlockTouch.HOLD -> {
                session.haptic?.performHapticFeedback(HapticFeedbackType.LongPress)
                val offset = offsetAt(down.position)
                if (offset == null) {
                    session.handle.onCaretTap(session.source.length)
                    session.setCaretBar(true)
                    return@awaitEachGesture
                }
                val span = CaretText.wordSpanAt(session.source, offset)
                if (span == null) {
                    session.handle.onCaretTap(offset)
                    session.setCaretBar(true)
                    return@awaitEachGesture
                }
                session.setCaretBar(false)
                session.handle.onSelect(span.first, span.last + 1)
                // Still down: the selection stretches a word at a time, over blocks too.
                var last = span.last + 1
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    change.consume()
                    if (!change.pressed) break
                    val at = offsetAt(change.position) ?: continue
                    val word = CaretText.wordSpanAt(session.source, at)
                    val (anchor, caret) = if (at >= span.first) {
                        span.first to maxOf(span.last + 1, word?.let { it.last + 1 } ?: at)
                    } else {
                        (span.last + 1) to (word?.first ?: at)
                    }
                    if (caret == last) continue
                    last = caret
                    session.handle.onSelect(anchor, caret)
                }
            }
        }
    }
}

/** The end of [handle]'s selection that is in this block and under [position], or null; see [fieldTextGestures]. */
private fun selectionEndOn(placed: NoteBlockPlaced, handle: CaptureCaretHandle, position: Offset, reach: Float, drop: Float): BlockSelectionEnd? {
    val layout = placed.current() ?: return null
    val length = layout.layoutInput.text.length
    var best: BlockSelectionEnd? = null
    var bestDistance = Float.MAX_VALUE
    for (start in listOf(true, false)) {
        val local = (if (start) handle.selectionStart else handle.selectionEnd) - placed.start
        if (local < 0 || local > length) continue
        val rect = layout.getCursorRect(local)
        val dx = kotlin.math.abs(position.x - rect.left)
        if (dx > reach || position.y < rect.top || position.y > rect.bottom + drop) continue
        val distance = (position - Offset(rect.left, rect.bottom)).getDistance()
        if (distance < bestDistance) {
            bestDistance = distance
            best = BlockSelectionEnd(start, Offset(rect.left, (rect.top + rect.bottom) / 2f))
        }
    }
    return best
}

private val BlockHandleReach: Dp = 22.dp
private val BlockHandleDrop: Dp = 40.dp
private val BlockDoubleTapSlop: Dp = 40.dp

/** The room under the last block: a tap puts the caret at the note's end, a hold offers Paste there. */
@Composable
private fun NoteBlockEnd(session: NoteBlockSession, focused: Boolean) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(48.dp)
            .pointerInput(session, focused) {
                detectTapGestures(
                    onLongPress = {
                        if (focused) {
                            session.haptic?.performHapticFeedback(HapticFeedbackType.LongPress)
                            session.handle.onCaretTap(session.source.length)
                            session.setCaretBar(true)
                        }
                    },
                    onTap = {
                        if (focused) {
                            session.setCaretBar(false)
                            session.handle.onCaretTap(session.source.length)
                        } else {
                            session.onFocusAt(session.source.length)
                        }
                    },
                )
            },
    )
}

/**
 * A long note's folds and the headings kept in view, from the panel's
 * settings, as [NoteFieldLook] has them for a short one, read from the
 * blocks' lines rather than the whole note's.
 */
@Stable
private class NoteBlockLook(
    val list: NoteBlockList,
    private val shape: NoteShape,
    private val folds: NoteFoldState,
    private val folding: NoteFolding,
    val stickies: List<NoteOutline.Sticky>,
    private val barInk: Color,
    private val barBackground: Color,
) {
    private val anyFolded: Boolean = folding.headings.values.any { it }

    /** The blocks drawn: those of folded sections left out. */
    val shown: List<NoteBlock> = if (anyFolded) list.blocks.filterNot { folding.hides(it.firstLine) } else list.blocks

    val hasArrows: Boolean get() = folding.headings.isNotEmpty()

    /** Whether [block] is a heading with an arrow, and folded; null for no arrow. */
    fun arrow(block: NoteBlock): Boolean? = if (block.lineCount == 1) folding.headings[block.firstLine] else null

    fun hides(line: Int): Boolean = anyFolded && folding.hides(line)

    /** The last line that shows, or null when every one is folded away. */
    fun lastShownLine(): Int? {
        var k = list.lineCount - 1
        while (k >= 0 && hides(k)) k--
        return k.takeIf { it >= 0 }
    }

    /** The index among [shown] of the block that holds [line]. */
    fun shownIndexOfLine(line: Int): Int = if (shown.isEmpty()) 0 else NoteBlocks.indexOfLine(shown, line)

    /** Folds or opens [heading]; a caret that would be folded away goes to the heading's end first. */
    fun toggle(heading: Int, caret: CaptureCaretHandle?) {
        val section = NoteOutline.sectionAt(shape.lines, heading)
        if (caret != null && section != null && folding.headings[heading] == false) {
            val end = shape.lines[heading].end
            val last = shape.lines[section.lastLine].end
            if (caret.at in end + 1..last || caret.anchor in end + 1..last) caret.onCaretTap(end)
        }
        folds.toggle(shape.source, heading)
    }

    /** Opens what hides [line]. */
    fun show(line: Int) = folds.show(shape.source, line)

    @Composable
    fun StickyBar(heading: Int, onTap: () -> Unit, onFold: () -> Unit) = NoteStickyBar(
        shape,
        heading,
        background = barBackground,
        ink = barInk,
        dim = barInk.copy(alpha = 0.7f),
        fontSize = NOTE_BLOCK_FONT,
        onTap = onTap,
        onFold = onFold.takeIf { folding.headings[heading] == false },
    )
}

@Composable
private fun rememberNoteBlockLook(noteId: Long, list: NoteBlockList, rich: Boolean, focused: Boolean, settings: NotesSettings): NoteBlockLook {
    val kb = LocalKbTheme.current
    val folds = rememberNoteFolds(noteId)
    // As in the short note's editor: folds and kept headings are the rich view's, and a heading is kept in view only while typing.
    val sticky = if (rich && focused) settings.stickyHeadings else NoteStickyHeadings.OFF
    val foldOn = rich && settings.foldHeadings
    val wanted = foldOn || sticky != NoteStickyHeadings.OFF
    val shape = remember(list, wanted) { NoteShape.read(list.source, if (wanted && '#' in list.source) list.lines else emptyList()) }
    val stickies = remember(shape, sticky) { noteStickies(shape, sticky) }
    val folded = if (foldOn) folds.of(list.source, shape.lines) else emptySet()
    return remember(list, shape, folds, foldOn, folded, stickies, kb) {
        NoteBlockLook(
            list = list,
            shape = shape,
            folds = folds,
            folding = NoteFolding.of(shape, folded, foldOn),
            stickies = stickies,
            barInk = kb.popupText,
            // Solid, whatever the theme's glass: the note scrolls under it.
            barBackground = kb.popup.copy(alpha = 1f),
        )
    }
}

/**
 * The heading of what is at the top of the list, held there while its lines
 * scroll under it and pushed off by their end, as [NoteStickyHeading] does
 * for a short note.
 */
@Composable
private fun NoteBlockSticky(look: NoteBlockLook, listState: LazyListState, session: NoteBlockSession) {
    val scope = rememberCoroutineScope()
    val current by remember(look) {
        derivedStateOf<NoteOutline.Sticky?> {
            if (listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0) return@derivedStateOf null
            val block = look.shown.getOrNull(listState.firstVisibleItemIndex) ?: return@derivedStateOf null
            look.stickies.firstOrNull { block.firstLine >= it.from && block.firstLine <= it.to }
        }
    }
    val sticky = current ?: return
    Box(
        Modifier
            .offset {
                val end = look.shownIndexOfLine(sticky.to)
                val item = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == end }
                val bottom = item?.let { it.offset + it.size } ?: Int.MAX_VALUE
                IntOffset(0, minOf(0, bottom - NOTE_STICKY_HEIGHT.roundToPx()))
            }
            .fillMaxWidth()
            .height(NOTE_STICKY_HEIGHT),
    ) {
        look.StickyBar(
            sticky.heading,
            onTap = { scope.launch { listState.animateScrollToItem(look.shownIndexOfLine(sticky.heading)) } },
            onFold = {
                session.onFold(sticky.heading)
                scope.launch { listState.animateScrollToItem(look.shownIndexOfLine(sticky.heading)) }
            },
        )
    }
}

/**
 * Scrolls the list so the caret shows after every key and tap, clear of the
 * heading kept in view ([covered]) where there is room for both.
 */
@Composable
private fun KeepBlockCaretInView(
    listState: LazyListState,
    session: NoteBlockSession,
    shown: List<NoteBlock>,
    caret: Int,
    source: String,
    covered: Dp,
    active: Boolean,
) {
    val density = LocalDensity.current
    val latestShown by rememberUpdatedState(shown)
    LaunchedEffect(caret, source, active) {
        if (!active) return@LaunchedEffect
        // The blocks of this text are laid out by then.
        withFrameNanos { }
        val blocks = latestShown
        if (blocks.isEmpty()) return@LaunchedEffect
        val index = NoteBlocks.indexAt(blocks, caret)
        val block = blocks[index]
        if (caret < block.start || caret > block.end) return@LaunchedEffect
        val margin = with(density) { 4.dp.toPx() }
        val clear = with(density) { covered.toPx() }
        var tries = 0
        while (tries++ < 2) {
            val info = listState.layoutInfo
            val item = info.visibleItemsInfo.firstOrNull { it.index == index }
            if (item == null) {
                listState.scrollToItem(index)
                withFrameNanos { }
                continue
            }
            val viewport = info.viewportEndOffset - info.viewportStartOffset
            if (viewport <= 0) return@LaunchedEffect
            val layout = session.places[block.id]?.current()
            val rect = layout?.getCursorRect((caret - block.start).coerceIn(0, layout.layoutInput.text.length))
            val top = item.offset + (rect?.top ?: 0f)
            val bottom = item.offset + (rect?.bottom ?: item.size.toFloat())
            val room = clear.takeIf { it + (bottom - top) + 2 * margin < viewport } ?: 0f
            val delta = when {
                top - margin - room < 0f -> top - margin - room
                bottom + margin > viewport -> bottom + margin - viewport
                else -> return@LaunchedEffect
            }
            listState.scrollBy(delta)
            return@LaunchedEffect
        }
    }
}

/**
 * Opens the section a caret gets into, as the short note's editor does. The
 * editor's first caret is the note's end; when that is folded it goes to the
 * end of the last line that shows instead, so opening a note keeps its folds.
 */
@Composable
private fun BlockFoldFollowsCaret(source: String, handle: CaptureCaretHandle, look: NoteBlockLook) {
    val latest by rememberUpdatedState(look)
    val first = remember { booleanArrayOf(true) }
    LaunchedEffect(source, handle.at) {
        val opening = first[0]
        first[0] = false
        val now = latest
        if (now.list.source != source) return@LaunchedEffect
        val at = handle.at.coerceIn(0, source.length)
        val line = now.list.lineAt(at)
        if (!now.hides(line)) return@LaunchedEffect
        if (opening && at == source.length) {
            val shown = now.lastShownLine() ?: return@LaunchedEffect
            handle.onCaretTap(now.list.lines[shown].end)
        } else {
            now.show(line)
        }
    }
}
