package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.wasimaster.wmkeyboard.core.notes.NoteAttachments
import com.wasimaster.wmkeyboard.core.notes.rich.NoteMarkup
import com.wasimaster.wmkeyboard.core.notes.rich.NoteOutline
import com.wasimaster.wmkeyboard.core.settings.NoteStickyHeadings
import com.wasimaster.wmkeyboard.core.settings.NotesSettings
import com.wasimaster.wmkeyboard.ime.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * The keyboard's note body as rich text (#1586): the draft the keys type into
 * is the note's Markdown itself, drawn by [NoteRichStyle] with its markers
 * hidden, so bold shows bold, a list shows bullets, a task its box, a divider
 * its rule and a row of pictures the pictures. Offsets are the source's, so
 * the shared capture caret, the selection, the handles and the taps all
 * work as they do in [ClipEditText], which this follows line for line.
 *
 * A tap on a task's box ticks it ([onTaskToggle], with the line's index);
 * anywhere else a tap places the caret, as in any field.
 *
 * With sections folded (#1588) what is drawn is [source] without their lines,
 * and the caret's handle is turned into offsets of that text, so all of this
 * works in those and the service goes on working in the note's. A caret that
 * gets into folded text, by an arrow key or a joined line, opens it: nothing
 * is ever typed out of sight.
 */
@Composable
internal fun NoteRichField(
    source: String,
    placeholder: String,
    textColor: Color,
    placeholderColor: Color,
    dimColor: Color,
    accent: Color,
    codeBackground: Color,
    onTaskToggle: (Int) -> Unit,
    look: NoteFieldLook,
    modifier: Modifier = Modifier.fillMaxSize(),
) {
    val noteHandle = LocalCaptureCaret.current
    val view = look.view
    val text = view.fold.text
    val handle = remember(noteHandle, view) {
        if (!view.fold.any) {
            noteHandle
        } else {
            noteHandle.copy(
                at = view.fold.shown(noteHandle.at),
                anchor = view.fold.shown(noteHandle.anchor),
                onCaretTap = { noteHandle.onCaretTap(view.fold.source(it)) },
                onSelect = { anchor, at -> noteHandle.onSelect(view.fold.source(anchor), view.fold.source(at)) },
            )
        }
    }
    FoldFollowsCaret(source, noteHandle, look)
    val caret = handle.at.coerceIn(0, text.length)
    val scroll = rememberScrollState()
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val density = LocalDensity.current
    val context = LocalContext.current
    val fontSize = 14.sp
    val overlay = LocalSelectionOverlay.current
    val owner = remember { SelectionAnchor() }
    val selecting = handle.hasSelection && handle.selectionEnd <= text.length
    val latestHandle by rememberUpdatedState(handle)
    val latestText by rememberUpdatedState(text)
    val latestToggle by rememberUpdatedState(onTaskToggle)
    val latestLook by rememberUpdatedState(look)
    val latestNoteHandle by rememberUpdatedState(noteHandle)
    val haptic = LocalHapticFeedback.current
    val coroutines = rememberCoroutineScope()
    var caretBar by remember(text) { mutableStateOf(false) }
    val setCaretBar by rememberUpdatedState<(Boolean) -> Unit>({ caretBar = it })
    val toApp = handle.toApp
    val switchShown = handle.onFocusSwitch != null
    BoxWithConstraints(modifier = modifier) {
        val fieldHeight = minHeight
        val switchRoom = if (switchShown) LocalKbTheme.current.fieldButtonDp.dp + 4.dp else 0.dp
        val arrowRoom = if (view.hasArrows) FOLD_ARROW_ROOM else 0.dp
        val widthSp = with(density) { ((maxWidth - switchRoom - arrowRoom) * 0.98f).toSp() }
        val styled = remember(text, textColor, dimColor, accent, codeBackground) {
            NoteRichStyle.annotate(text, fontSize, textColor, dimColor, accent, codeBackground) { line -> "$IMAGE_ID${line.start}" }
        }
        val places: () -> NoteLinePlaces? = {
            layout?.takeIf { it.layoutInput.text.text == text }?.let { NoteTextPlaces(view.fold, styled, it) }
        }
        // A row of pictures stands in for its line's text, as wide as the field.
        val pictures = remember(styled, widthSp) {
            styled.read.lines.filter { it.kind == NoteMarkup.LineKind.IMAGES }.associate { line ->
                val urls = NoteMarkup.images(text.substring(line.start, line.end)).map { it.second }
                val height = if (urls.size > 1) ROW_HEIGHT_SP else SINGLE_HEIGHT_SP
                "$IMAGE_ID${line.start}" to InlineTextContent(Placeholder(widthSp, height.sp, PlaceholderVerticalAlign.TextCenter)) {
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
        Box(
            modifier = Modifier
                .then(if (switchShown) Modifier.padding(end = switchRoom) else Modifier)
                .then(if (toApp) Modifier.alpha(FieldToAppAlpha) else Modifier)
                .verticalScroll(scroll),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = fieldHeight)
                    .fieldTextGestures(
                        key = Unit,
                        text = { latestText },
                        layout = { layout },
                        handle = { latestHandle },
                        setCaretBar = { setCaretBar(it) },
                        onHold = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                        belowText = true,
                    ),
            ) {
                Text(
                    text = styled.text,
                    color = textColor,
                    fontSize = fontSize,
                    inlineContent = pictures,
                    onTextLayout = {
                        layout = it
                        overlay?.moved(owner)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned {
                            owner.coordinates = it
                            overlay?.moved(owner)
                        }
                        .selectionHighlight(
                            text,
                            if (selecting) handle.selectionStart else 0,
                            if (selecting) handle.selectionEnd else 0,
                            LocalKbTheme.current.accent.copy(alpha = HighlightAlpha),
                        ) { layout }
                        .drawBehind {
                            val l = layout?.takeIf { it.layoutInput.text.text == text } ?: return@drawBehind
                            with(NoteRichStyle) { drawDecorations(styled, l, textColor, dimColor, accent) }
                            with(view) { drawArrows(styled, l, dimColor, accent) }
                        }
                        // A task's box or a heading's arrow: drawn here, so the tap on
                        // it is taken here, before the field's own gestures see it.
                        .pointerInput(styled, view) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val l = layout?.takeIf { it.layoutInput.text.text == latestText } ?: return@awaitEachGesture
                                val heading = with(view) { arrowAt(styled, l, down.position, size.width) }
                                val task = if (heading == null) NoteRichStyle.taskAt(styled, l, down.position) else null
                                if (heading == null && task == null) return@awaitEachGesture
                                down.consume()
                                val up = waitForUpOrCancellation() ?: return@awaitEachGesture
                                up.consume()
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (heading != null) {
                                    latestLook.toggle(heading, latestNoteHandle)
                                } else if (task != null) {
                                    latestToggle(view.fold.lines.getOrElse(task) { task })
                                }
                            }
                        }
                        .absolutePadding(right = arrowRoom),
                )
                PublishFieldSelection(
                    owner = owner,
                    text = text,
                    active = !toApp,
                    handle = handle,
                    coordinates = { owner.coordinates },
                    layout = { layout?.takeIf { it.layoutInput.text.text == text } },
                    caretBar = caretBar,
                    onCaretBarDismiss = { caretBar = false },
                )
                if (text.isEmpty()) {
                    Text(
                        text = if (toApp) androidx.compose.ui.res.stringResource(R.string.ime_capture_focus_app_hint) else placeholder,
                        color = placeholderColor,
                        fontSize = fontSize,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
                val result = layout?.takeIf { it.layoutInput.text.text == text }
                if (result != null && !selecting && !toApp) {
                    val rect = result.getCursorRect(caret.coerceIn(0, result.layoutInput.text.length))
                    Box(Modifier.offset { IntOffset(rect.left.roundToInt(), rect.top.roundToInt()) }) {
                        RichCaret(color = accent, height = with(density) { rect.height.toDp() }, restartKey = caret to text)
                    }
                    val covered = if (look.stickies.isEmpty()) 0.dp else NOTE_STICKY_HEIGHT
                    LaunchedEffect(rect.top, rect.bottom, scroll.viewportSize, scroll.maxValue) {
                        val viewport = scroll.viewportSize
                        if (viewport <= 0) return@LaunchedEffect
                        val margin = with(density) { 4.dp.toPx() }
                        // Clear of the heading kept in view, too, where there is room for both.
                        val top = with(density) { covered.toPx() }.takeIf { it + rect.height + 2 * margin < viewport } ?: 0f
                        val want = when {
                            rect.top - margin - top < scroll.value -> rect.top - margin - top
                            rect.bottom + margin > scroll.value + viewport -> rect.bottom + margin - viewport
                            else -> return@LaunchedEffect
                        }
                        scroll.scrollTo(want.roundToInt().coerceIn(0, scroll.maxValue))
                    }
                }
                NoteStickyHeading(look.stickies, places, { scroll.value }) { heading ->
                    look.StickyBar(
                        heading,
                        fontSize,
                        onTap = { coroutines.launch { scroll.scrollToNoteLine(places(), heading, 0) } },
                        onFold = {
                            val from = places()
                            look.toggle(heading, noteHandle)
                            coroutines.launch { scroll.scrollToNoteLine(from, heading, 0) }
                        },
                    )
                }
            }
        }
        FieldFocusSwitch(handle, Modifier.align(Alignment.TopEnd))
    }
}

/**
 * How a note's body is drawn around its text (#1588): its folds, and the
 * headings kept in view, from the panel's settings.
 */
@Stable
internal class NoteFieldLook(
    private val shape: NoteShape,
    private val folds: NoteFoldState,
    foldOn: Boolean,
    folded: Set<Int>,
    val stickies: List<NoteOutline.Sticky>,
    private val barInk: Color,
    private val barBackground: Color,
) {
    private val folding = NoteFolding.of(shape, folded, foldOn)

    val view: NoteFoldView = folding.view(shape.source)

    /** Folds or opens [heading]; a caret that would be folded away goes to the heading's end first. */
    fun toggle(heading: Int, caret: CaptureCaretHandle? = null) {
        val section = NoteOutline.sectionAt(shape.lines, heading)
        if (caret != null && section != null && folding.headings[heading] == false) {
            val end = shape.lines[heading].end
            val last = shape.lines[section.lastLine].end
            if (caret.at in end + 1..last || caret.anchor in end + 1..last) caret.onCaretTap(end)
        }
        folds.toggle(shape.source, heading)
    }

    /** Shows the caret's [offset], opening what hides it. */
    fun show(offset: Int) {
        if (!view.fold.hides(offset)) return
        folds.show(shape.source, shape.lines.indexOfLast { it.start <= offset })
    }

    @Composable
    fun StickyBar(heading: Int, fontSize: TextUnit, onTap: () -> Unit, onFold: () -> Unit) = NoteStickyBar(
        shape,
        heading,
        background = barBackground,
        ink = barInk,
        dim = barInk.copy(alpha = 0.7f),
        fontSize = fontSize,
        onTap = onTap,
        onFold = onFold.takeIf { folding.headings[heading] == false },
    )
}

/** [NoteFieldLook] for [source], the body of the note with [noteId], as [settings] ask. */
@Composable
internal fun rememberNoteFieldLook(noteId: Long, source: String, settings: NotesSettings): NoteFieldLook {
    val kb = LocalKbTheme.current
    val folds = rememberNoteFolds(noteId)
    val sticky = settings.stickyHeadings
    val foldOn = settings.foldHeadings
    val shape = remember(source, sticky, foldOn) { NoteShape.of(source, wanted = foldOn || sticky != NoteStickyHeadings.OFF) }
    val stickies = remember(shape, sticky) { noteStickies(shape, sticky) }
    val folded = if (foldOn) folds.of(source) else emptySet()
    return remember(shape, folds, foldOn, folded, stickies, kb) {
        NoteFieldLook(
            shape = shape,
            folds = folds,
            foldOn = foldOn,
            folded = folded,
            stickies = stickies,
            barInk = kb.popupText,
            // Solid, whatever the theme's glass: the note scrolls under it.
            barBackground = kb.popup.copy(alpha = 1f),
        )
    }
}

/**
 * Opens the section a caret gets into. Only a caret or text that moved asks:
 * folding a section moves the caret out of it, and for that frame it is still
 * inside. The editor's first caret is the note's end; when that is folded it
 * goes to the last line that shows instead, so opening a note to edit keeps
 * its folds.
 */
@Composable
private fun FoldFollowsCaret(source: String, handle: CaptureCaretHandle, look: NoteFieldLook) {
    val latest by rememberUpdatedState(look)
    val first = remember { booleanArrayOf(true) }
    LaunchedEffect(source, handle.at) {
        val opening = first[0]
        first[0] = false
        val fold = latest.view.fold
        if (!fold.hides(handle.at)) return@LaunchedEffect
        if (opening && handle.at == source.length) handle.onCaretTap(fold.source(fold.text.length)) else latest.show(handle.at)
    }
}

/** The blinking bar; solid under reduce motion. */
@Composable
private fun RichCaret(color: Color, height: androidx.compose.ui.unit.Dp, restartKey: Any?) {
    val reduceMotion = LocalKbTheme.current.reduceMotion
    var visible by remember { mutableStateOf(true) }
    LaunchedEffect(restartKey, reduceMotion) {
        visible = true
        if (reduceMotion) return@LaunchedEffect
        while (true) {
            delay(CARET_BLINK_MS)
            visible = !visible
        }
    }
    Box(
        Modifier
            .width(1.5.dp)
            .height(height)
            .drawBehind { if (visible) drawRect(color) },
    )
}

private const val IMAGE_ID = "note-picture-"
private const val ROW_HEIGHT_SP = 96
private const val SINGLE_HEIGHT_SP = 132
private const val CARET_BLINK_MS = 500L

/**
 * The body drawn the same way while the title or a tag has the keys: no
 * caret, and a tap hands the body the keys with the caret under the finger,
 * or ticks a task's box.
 */
@Composable
internal fun NoteRichStatic(
    look: NoteFieldLook,
    textColor: Color,
    dimColor: Color,
    accent: Color,
    codeBackground: Color,
    onTap: (Int?) -> Unit,
    onTaskToggle: (Int) -> Unit,
) {
    val view = look.view
    val text = view.fold.text
    val latestLook by rememberUpdatedState(look)
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val styled = remember(text, textColor, dimColor, accent, codeBackground) {
        NoteRichStyle.annotate(text, 14.sp, textColor, dimColor, accent, codeBackground)
    }
    val latestTap by rememberUpdatedState(onTap)
    val latestToggle by rememberUpdatedState(onTaskToggle)
    Box(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .pointerInput(styled, view) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val up = waitForUpOrCancellation() ?: return@awaitEachGesture
                    up.consume()
                    val l = layout?.takeIf { it.layoutInput.text.text == text }
                    val heading = l?.let { with(view) { arrowAt(styled, it, down.position, size.width) } }
                    val task = l?.let { NoteRichStyle.taskAt(styled, it, down.position) }
                    when {
                        heading != null -> latestLook.toggle(heading)
                        task != null -> latestToggle(view.fold.lines.getOrElse(task) { task })
                        else -> latestTap(l?.getOffsetForPosition(down.position)?.let { view.fold.source(it) })
                    }
                }
            },
    ) {
        Text(
            styled.text,
            color = textColor,
            fontSize = 14.sp,
            onTextLayout = { layout = it },
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    val l = layout?.takeIf { it.layoutInput.text.text == text } ?: return@drawBehind
                    with(NoteRichStyle) { drawDecorations(styled, l, textColor, dimColor, accent) }
                    with(view) { drawArrows(styled, l, dimColor, accent) }
                }
                .absolutePadding(right = if (view.hasArrows) FOLD_ARROW_ROOM else 0.dp),
        )
    }
}
