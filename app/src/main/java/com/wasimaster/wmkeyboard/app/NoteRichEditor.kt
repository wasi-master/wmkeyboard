package com.wasimaster.wmkeyboard.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.notes.NoteAttachments
import com.wasimaster.wmkeyboard.core.notes.NoteChecklist
import com.wasimaster.wmkeyboard.core.notes.rich.NoteDraft
import com.wasimaster.wmkeyboard.core.notes.rich.NoteFold
import com.wasimaster.wmkeyboard.core.notes.rich.NoteMark
import com.wasimaster.wmkeyboard.core.notes.rich.NoteMarkup
import com.wasimaster.wmkeyboard.core.notes.rich.NoteOutline
import com.wasimaster.wmkeyboard.core.notes.rich.NoteRichEdits
import com.wasimaster.wmkeyboard.core.notes.rich.NoteTable
import com.wasimaster.wmkeyboard.core.settings.NoteStickyHeadings
import com.wasimaster.wmkeyboard.core.text.TextStack
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.ime.ui.FOLD_ARROW_ROOM
import com.wasimaster.wmkeyboard.ime.ui.NoteFoldState
import com.wasimaster.wmkeyboard.ime.ui.NoteFoldView
import com.wasimaster.wmkeyboard.ime.ui.NoteFolding
import com.wasimaster.wmkeyboard.ime.ui.NoteInPage
import com.wasimaster.wmkeyboard.ime.ui.NoteRichStyle
import com.wasimaster.wmkeyboard.ime.ui.NoteShape
import com.wasimaster.wmkeyboard.ime.ui.NoteSpots
import com.wasimaster.wmkeyboard.ime.ui.NoteStickyBar
import com.wasimaster.wmkeyboard.ime.ui.NoteStickyHeading
import com.wasimaster.wmkeyboard.ime.ui.NoteTextPlaces
import com.wasimaster.wmkeyboard.ime.ui.noteStickies
import com.wasimaster.wmkeyboard.ime.ui.rememberNoteSpot
import com.wasimaster.wmkeyboard.ime.ui.scrollToNoteLine
import kotlinx.coroutines.launch

/**
 * The note as rich text in the app (#1586), the default editor: what is
 * written shows as it will read, bold as bold, lists with bullets and boxes,
 * pictures as pictures, tables as tables.
 *
 * The note is still its Markdown. The text between pictures and tables is
 * one real text field per run of lines, drawn by [NoteRichStyle] with the
 * markers hidden (the same drawing as the keyboard's editor), so the system
 * keyboard, selection and copy and paste all work as in any field; a row of
 * pictures and a table are blocks of their own between those fields. Every
 * change is a change to the Markdown, so the note saves, syncs and searches
 * as it always has.
 *
 * A heading's section can be folded (#1588): its blocks are not drawn, and a
 * field draws its text without the folded lines, with their offsets mapped
 * ([com.wasimaster.wmkeyboard.core.notes.rich.NoteFold]). The field still
 * holds all of it, and a caret that gets into folded text opens it.
 */

/** One stretch of a note: text lines, a row of pictures, or a table, with where it sits in the body. */
internal data class NoteSegment(val kind: Kind, val start: Int, val end: Int, val text: String, val firstLine: Int) {
    enum class Kind { TEXT, IMAGES, TABLE }
}

/** [body] cut into [NoteSegment]s, in order; joined with line breaks they are the body again. [read] is its own. */
internal fun noteSegments(body: String, read: NoteMarkup.Read = NoteMarkup.read(body)): List<NoteSegment> {
    val out = ArrayList<NoteSegment>()
    var i = 0
    while (i < read.lines.size) {
        val line = read.lines[i]
        val kind = when (line.kind) {
            NoteMarkup.LineKind.IMAGES -> NoteSegment.Kind.IMAGES
            NoteMarkup.LineKind.TABLE -> NoteSegment.Kind.TABLE
            else -> NoteSegment.Kind.TEXT
        }
        var j = i
        if (kind != NoteSegment.Kind.IMAGES) {
            while (j + 1 < read.lines.size && segmentKind(read.lines[j + 1].kind) == kind) j++
        }
        val start = line.start
        val end = read.lines[j].end
        out += NoteSegment(kind, start, end, body.substring(start, end), i)
        i = j + 1
    }
    return out
}

private fun segmentKind(kind: NoteMarkup.LineKind): NoteSegment.Kind = when (kind) {
    NoteMarkup.LineKind.IMAGES -> NoteSegment.Kind.IMAGES
    NoteMarkup.LineKind.TABLE -> NoteSegment.Kind.TABLE
    else -> NoteSegment.Kind.TEXT
}

/**
 * The rich editor's state between its fields and its toolbar: which field
 * has the caret and where, the formats waiting for the next letters, and
 * the undo history of the whole body.
 *
 * [fits] is asked before any edit that changes the body, with its length
 * before and after. False refuses the edit, and has told the user why: the
 * fields then still show the text the note has (#1588).
 */
@Stable
internal class NoteRichController(val fits: (Int, Int) -> Boolean = { _, _ -> true }) {
    /** The text segment that last had the caret, by index. */
    var focused by mutableStateOf<Int?>(null)

    /** Each text segment's field value, so its caret and selection survive a recomposition. */
    val values = mutableStateMapOf<Int, TextFieldValue>()

    /** Formats picked with nothing selected, for the next letters typed. */
    var pending by mutableStateOf<List<NoteMark>>(emptyList())

    private val undoSteps = TextStack<Unit>()
    private val redoSteps = TextStack<Unit>()
    private var lastStepAt = 0L
    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set

    /** The segment a toolbar action last wrote to, until its caret has been shown. */
    internal var wrote: Int? = null

    /** A focus request per segment, for moving the caret into a field from the toolbar. */
    val requesters = HashMap<Int, FocusRequester>()

    fun requester(index: Int): FocusRequester = requesters.getOrPut(index) { FocusRequester() }

    // The last body and the last field's text read. One letter asks about the
    // text before it and the text after it several times over, and a long
    // note's read is slow. Kept here, so it goes when the editor does.
    private var bodyRead: NoteMarkup.Read? = null
    private var bodySegments: List<NoteSegment> = emptyList()
    private var fieldRead: NoteMarkup.Read? = null

    /** [noteSegments] of [body]. */
    fun segments(body: String): List<NoteSegment> {
        if (bodyRead?.source != body) {
            val read = read(body)
            bodySegments = noteSegments(body, read)
            bodyRead = read
        }
        return bodySegments
    }

    /** [NoteMarkup.read] of the body or of one field's text. */
    fun read(text: String): NoteMarkup.Read =
        bodyRead?.takeIf { it.source == text }
            ?: fieldRead?.takeIf { it.source == text }
            ?: NoteMarkup.read(text).also { fieldRead = it }

    /**
     * [before] remembered for Undo. Typing a few seconds apart is one step,
     * as in any editor; [force] (a format, an insert, a move) is always its own.
     */
    fun record(before: String, force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (force || undoSteps.isEmpty() || now - lastStepAt > STEP_MS) {
            undoSteps.push(before, Unit)
            if (undoSteps.size > MAX_STEPS) undoSteps.dropOldest()
        }
        lastStepAt = if (force) 0L else now
        redoSteps.clear()
        canUndo = true
        canRedo = false
    }

    fun undo(current: String): String? {
        val previous = undoSteps.pop()?.first ?: return null
        redoSteps.push(current, Unit)
        lastStepAt = 0L
        values.clear()
        canUndo = undoSteps.isNotEmpty()
        canRedo = true
        return previous
    }

    fun redo(current: String): String? {
        val next = redoSteps.pop()?.first ?: return null
        undoSteps.push(current, Unit)
        lastStepAt = 0L
        values.clear()
        canUndo = true
        canRedo = redoSteps.isNotEmpty()
        return next
    }

    /** A field's change, tidied the way the keyboard's editor tidies one ([NoteRichEdits.settle]). */
    fun settle(old: TextFieldValue, new: TextFieldValue): TextFieldValue {
        if (old.text == new.text) {
            // The caret moved by itself: a waiting format was for where it was.
            if (old.selection != new.selection && pending.isNotEmpty()) pending = emptyList()
            return new
        }
        val settled = NoteRichEdits.settle(
            NoteDraft(old.text, old.selection.min, old.selection.max),
            NoteDraft(new.text, new.selection.min, new.selection.max),
            pending,
            ::read,
        )
        if (settled.usedPending) pending = emptyList()
        val d = settled.draft
        return if (d.text == new.text && d.start == new.selection.min && d.end == new.selection.max) {
            new
        } else {
            TextFieldValue(d.text, TextRange(d.start, d.end))
        }
    }

    /**
     * [op] on the focused text segment's text and selection, as a new body;
     * with no text segment, on a new one at the end. Null when nothing
     * changed, or the note has no room for the change.
     */
    fun apply(body: String, op: (NoteDraft) -> NoteDraft): String? {
        val segments = segments(body)
        val index = focused?.takeIf { segments.getOrNull(it)?.kind == NoteSegment.Kind.TEXT }
            ?: segments.indexOfLast { it.kind == NoteSegment.Kind.TEXT }.takeIf { it >= 0 }
        if (index == null) {
            val out = op(NoteDraft("", 0)).clamped()
            if (out.text.isEmpty()) return null
            val next = if (body.isEmpty()) out.text else body + "\n" + out.text
            return next.takeIf { fits(body.length, it.length) }
        }
        val seg = segments[index]
        val stored = values[index]?.takeIf { it.text == seg.text }
        val draft = stored?.let { NoteDraft(it.text, it.selection.min, it.selection.max) } ?: NoteDraft(seg.text, seg.text.length)
        val out = op(draft).clamped()
        if (out.text == draft.text && out.start == draft.start && out.end == draft.end) return null
        if (!fits(body.length, body.length - seg.text.length + out.text.length)) return null
        values[index] = TextFieldValue(out.text, TextRange(out.start, out.end))
        wrote = index
        return body.substring(0, seg.start) + out.text + body.substring(seg.end)
    }

    /** The focused text segment's text and selection, for the toolbar's on and off states. */
    fun focusedDraft(body: String): NoteDraft? {
        val index = focused ?: return null
        val seg = segments(body).getOrNull(index)?.takeIf { it.kind == NoteSegment.Kind.TEXT } ?: return null
        val v = values[index]?.takeIf { it.text == seg.text } ?: return NoteDraft(seg.text, seg.text.length)
        return NoteDraft(v.text, v.selection.min, v.selection.max)
    }

    private companion object {
        const val STEP_MS = 1_500L
        const val MAX_STEPS = 200
    }
}

/** The styled text in a field: the source itself, so offsets need no mapping, or with folds the source without them. */
private class RichTransformation(private val styled: NoteRichStyle.Styled, private val fold: NoteFold) : VisualTransformation, OffsetMapping {
    override fun filter(text: AnnotatedString): TransformedText = when {
        fold.source != text.text || styled.text.text != fold.text -> TransformedText(text, OffsetMapping.Identity)
        fold.any -> TransformedText(styled.text, this)
        else -> TransformedText(styled.text, OffsetMapping.Identity)
    }

    override fun originalToTransformed(offset: Int): Int = fold.shown(offset)

    override fun transformedToOriginal(offset: Int): Int = fold.source(offset)

    override fun equals(other: Any?): Boolean =
        other is RichTransformation && other.styled === styled && (other.fold === fold || !fold.any && !other.fold.any)

    override fun hashCode(): Int = System.identityHashCode(styled)
}

/**
 * The note's body as rich text. [onBody] hears every change as the whole new
 * Markdown. [folds] are the note's, drawn with [foldOn], and [sticky] says
 * which headings stay in view over what is under them.
 */
@Composable
internal fun NoteRichBody(
    body: String,
    controller: NoteRichController,
    folds: NoteFoldState,
    foldOn: Boolean,
    sticky: NoteStickyHeadings,
    onBody: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scroll = LocalScreenScroll.current
    val page = LocalScreenPagePlace.current
    val scope = rememberCoroutineScope()
    val inPage = remember { NoteInPage() }
    val shape = remember(body, foldOn, sticky) { NoteShape.of(body, wanted = foldOn || sticky != NoteStickyHeadings.OFF) }
    val folded = if (foldOn) folds.of(body) else emptySet()
    val folding = remember(shape, folded, foldOn) { NoteFolding.of(shape, folded, foldOn) }
    val stickies = remember(shape, sticky, scroll) { if (scroll == null) emptyList() else noteStickies(shape, sticky) }
    val spots = remember { NoteSpots() }
    val toggle: (Int) -> Unit = { heading ->
        if (folding.headings[heading] == false) controller.leaveSection(shape, heading)
        folds.toggle(body, heading)
    }
    // What a toolbar action put in the note is shown, wherever it went.
    LaunchedEffect(body) {
        val index = controller.wrote ?: return@LaunchedEffect
        controller.wrote = null
        val at = controller.values[index]?.selection?.end ?: return@LaunchedEffect
        controller.segments(body).getOrNull(index)?.let { folds.show(body, noteLineAt(body, it.start + at)) }
    }
    Box(modifier.fillMaxWidth().onPlaced { inPage.note = it }) {
        NoteRichSegments(body, controller, folding, folds, spots.takeIf { stickies.isNotEmpty() }, toggle, onBody)
        NoteStickyHeading(
            stickies,
            { spots },
            {
                inPage.page = page?.at
                (scroll?.value ?: 0) - inPage.top()
            },
        ) { heading ->
            NoteStickyBar(
                shape,
                heading,
                background = MaterialTheme.colorScheme.background,
                ink = MaterialTheme.colorScheme.onSurface,
                dim = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 16.sp,
                onTap = { scope.launch { scroll?.scrollToNoteLine(spots, heading, inPage.top()) } },
                onFold = if (folding.headings[heading] == false) {
                    {
                        scope.launch { scroll?.scrollToNoteLine(spots, heading, inPage.top()) }
                        toggle(heading)
                    }
                } else {
                    null
                },
            )
        }
    }
}

/** The line of [body] that [offset] is on. */
private fun noteLineAt(body: String, offset: Int): Int = body.take(offset).count { it == '\n' }

/**
 * Moves every caret in the section under [heading] out of it, before it is
 * folded: to the heading's end, or away with its field when that one goes too.
 */
private fun NoteRichController.leaveSection(shape: NoteShape, heading: Int) {
    val section = NoteOutline.sectionAt(shape.lines, heading) ?: return
    val end = shape.lines[heading].end
    val last = shape.lines[section.lastLine].end
    val segments = segments(shape.source)
    for ((index, value) in values.toMap()) {
        val seg = segments.getOrNull(index) ?: continue
        if (seg.start + value.selection.max <= end || seg.start + value.selection.min > last) continue
        if (end in seg.start..seg.end) {
            values[index] = value.copy(selection = TextRange(end - seg.start))
        } else {
            values.remove(index)
            if (focused == index) focused = null
        }
    }
}

/** The note's segments down the page, the folded ones left out; each says where it is to [spots]. */
@Composable
private fun NoteRichSegments(
    body: String,
    controller: NoteRichController,
    folding: NoteFolding,
    folds: NoteFoldState,
    spots: NoteSpots?,
    onToggleHeading: (Int) -> Unit,
    onBody: (String) -> Unit,
) {
    val segments = remember(body) { controller.segments(body) }
    val latestBody by rememberUpdatedState(body)
    // False when the note has no room for it, and nothing was changed.
    val change: (Int, String) -> Boolean = { index, text ->
        val current = latestBody
        val seg = controller.segments(current).getOrNull(index)
        if (seg == null || seg.text == text) {
            true
        } else if (!controller.fits(current.length, current.length - seg.text.length + text.length)) {
            false
        } else {
            controller.record(current)
            onBody(current.substring(0, seg.start) + text + current.substring(seg.end))
            true
        }
    }
    // A caret that got into folded text opens it: [text] is segment [index]'s, as it now is.
    val caretAt: (Int, String, Int) -> Unit = { index, text, at ->
        val current = latestBody
        val seg = controller.segments(current).getOrNull(index)
        if (seg != null) {
            val next = if (seg.text == text) current else current.substring(0, seg.start) + text + current.substring(seg.end)
            folds.show(next, noteLineAt(next, seg.start + at))
        }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (segments.isEmpty()) {
            val seg = NoteSegment(NoteSegment.Kind.TEXT, 0, 0, "", 0)
            RichTextSegment(0, seg, folding.view(""), spots, controller, change, caretAt, onToggleHeading)
        }
        for ((index, seg) in segments.withIndex()) {
            // Kept by its place in the note, so a field below a fold keeps its caret as it moves up.
            key(index) {
                val view = remember(seg, folding) { folding.view(seg.text, seg.firstLine) }
                val spot = if (seg.kind == NoteSegment.Kind.TEXT) Modifier else rememberNoteSpot(spots.takeIf { !view.fold.all }, seg.firstLine)
                if (!view.fold.all) {
                    when (seg.kind) {
                        NoteSegment.Kind.TEXT -> RichTextSegment(index, seg, view, spots, controller, change, caretAt, onToggleHeading)
                        NoteSegment.Kind.IMAGES -> Box(spot) { PicturesSegment(seg, body, controller, onBody) }
                        NoteSegment.Kind.TABLE -> Box(spot) { TableSegment(index, seg, change) }
                    }
                }
            }
        }
        // After a picture or a table there is always somewhere to write.
        if (segments.isNotEmpty() && segments.last().kind != NoteSegment.Kind.TEXT) {
            Text(
                stringResource(R.string.notes_rich_write_below),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        if (!controller.fits(body.length, body.length + 1)) return@clickable
                        controller.record(body, force = true)
                        controller.focused = segments.size
                        onBody(body + "\n")
                    }
                    .padding(vertical = 12.dp),
            )
        }
    }
}

/**
 * One run of text lines: a real text field, drawn rich, with [view] saying
 * what of it is folded. [onChange] says whether the note had room for the
 * change; one it did not take leaves the field as it was. [onCaret] hears each
 * move of the caret, with the text it is in; [onToggleHeading], a heading's
 * arrow, by its line in the note.
 */
@Composable
private fun RichTextSegment(
    index: Int,
    seg: NoteSegment,
    view: NoteFoldView,
    spots: NoteSpots?,
    controller: NoteRichController,
    onChange: (Int, String) -> Boolean,
    onCaret: (Int, String, Int) -> Unit,
    onToggleHeading: (Int) -> Unit,
) {
    val ink = MaterialTheme.colorScheme.onSurface
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    val accent = MaterialTheme.colorScheme.primary
    val code = ink.copy(alpha = 0.10f)
    val stored = controller.values[index]
    val value = if (stored != null && stored.text == seg.text) {
        stored
    } else {
        val at = stored?.selection?.end?.coerceIn(0, seg.text.length) ?: seg.text.length
        TextFieldValue(seg.text, TextRange(at))
    }
    val fontSize = 17.sp
    val text = view.fold.text
    val styled = remember(text, ink, dim, accent) { NoteRichStyle.annotate(text, fontSize, ink, dim, accent, code, controller.read(text)) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val latestValue by rememberUpdatedState(value)
    val latestToggleHeading by rememberUpdatedState(onToggleHeading)
    val spot = rememberNoteSpot(spots, seg.firstLine) {
        layout?.takeIf { it.layoutInput.text.text == text }?.let { NoteTextPlaces(view.fold, styled, it, seg.firstLine) }
    }
    val foldLabel = stringResource(R.string.notes_fold_action)
    val unfoldLabel = stringResource(R.string.notes_unfold_action)
    // The arrows are drawn, so a screen reader gets an action for each.
    val foldActions = remember(view, styled, foldLabel, unfoldLabel) {
        view.headings(styled).map { (line, folded, words) ->
            CustomAccessibilityAction((if (folded) unfoldLabel else foldLabel).format(words)) {
                latestToggleHeading(seg.firstLine + line)
                true
            }
        }
    }
    BasicTextField(
        value = value,
        onValueChange = { new ->
            val pending = controller.pending
            val next = controller.settle(latestValue, new)
            val changed = next.text != latestValue.text
            if (changed && !onChange(index, next.text)) {
                // Still waiting: the letters they were for did not go in.
                controller.pending = pending
            } else {
                controller.values[index] = next
                if (changed || next.selection.end != latestValue.selection.end) onCaret(index, next.text, next.selection.end)
            }
        },
        textStyle = TextStyle(color = ink, fontSize = fontSize, lineHeight = 25.sp),
        cursorBrush = SolidColor(accent),
        visualTransformation = RichTransformation(styled, view.fold),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        onTextLayout = { layout = it },
        modifier = spot
            .fillMaxWidth()
            .heightIn(min = 32.dp)
            .semantics { if (foldActions.isNotEmpty()) customActions = foldActions }
            .focusRequester(controller.requester(index))
            .onFocusChanged { if (it.isFocused) controller.focused = index }
            .drawBehind {
                val l = layout?.takeIf { it.layoutInput.text.text == styled.text.text } ?: return@drawBehind
                with(NoteRichStyle) { drawDecorations(styled, l, ink, dim, accent) }
                with(view) { drawArrows(styled, l, dim, accent) }
            }
            // A task's box or a heading's arrow: taken before the field sees
            // the tap, so it ticks or folds rather than putting the caret there.
            .pointerInput(styled, view) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val l = layout?.takeIf { it.layoutInput.text.text == styled.text.text } ?: return@awaitEachGesture
                    val heading = with(view) { arrowAt(styled, l, down.position, size.width) }
                    val line = if (heading == null) NoteRichStyle.taskAt(styled, l, down.position) else null
                    if (heading == null && line == null) return@awaitEachGesture
                    down.consume()
                    val up = waitForUpOrCancellation(pass = PointerEventPass.Initial) ?: return@awaitEachGesture
                    up.consume()
                    if (heading != null) {
                        latestToggleHeading(seg.firstLine + heading)
                    } else if (line != null) {
                        val ticked = NoteChecklist.toggleTask(latestValue.text, view.fold.lines.getOrElse(line) { line })
                            ?: return@awaitEachGesture
                        if (onChange(index, ticked)) controller.values[index] = latestValue.copy(text = ticked)
                    }
                }
            }
            .absolutePadding(right = if (view.hasArrows) FOLD_ARROW_ROOM else 0.dp),
    )
}

/** A row of pictures: one wide, or several side by side; a tap offers the layout, a move and removal. */
@Composable
private fun PicturesSegment(seg: NoteSegment, body: String, controller: NoteRichController, onBody: (String) -> Unit) {
    val context = LocalContext.current
    val urls = remember(seg.text) { NoteMarkup.images(seg.text).map { it.second } }
    var menuFor by remember { mutableStateOf<Int?>(null) }
    val read = remember(body) { controller.read(body) }
    val line = seg.firstLine
    val neighbourHasPictures = read.lines.getOrNull(line + 1)?.kind == NoteMarkup.LineKind.IMAGES ||
        read.lines.getOrNull(line - 1)?.kind == NoteMarkup.LineKind.IMAGES
    fun change(next: String) {
        if (next == body || !controller.fits(body.length, next.length)) return
        controller.record(body, force = true)
        controller.values.clear()
        onBody(next)
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        urls.forEachIndexed { k, url ->
            Box(Modifier.weight(1f)) {
                AsyncImage(
                    model = NoteAttachments.file(context.filesDir, url) ?: url,
                    contentDescription = null,
                    contentScale = if (urls.size > 1) ContentScale.Crop else ContentScale.Fit,
                    alignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (urls.size > 1) Modifier.aspectRatio(1f) else Modifier.heightIn(min = 80.dp, max = 420.dp))
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { menuFor = k },
                )
                DropdownMenu(expanded = menuFor == k, onDismissRequest = { menuFor = null }) {
                    if (urls.size > 1) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.notes_rich_pictures_stack)) },
                            onClick = { menuFor = null; change(NoteRichEdits.imagesLayout(body, line, sideBySide = false)) },
                        )
                    } else if (neighbourHasPictures) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.notes_rich_pictures_side_by_side)) },
                            onClick = { menuFor = null; change(NoteRichEdits.imagesLayout(body, line, sideBySide = true)) },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.notes_rich_move_up)) },
                        onClick = { menuFor = null; change(NoteRichEdits.moveBlock(NoteDraft(body, seg.start), up = true).text) },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.notes_rich_move_down)) },
                        onClick = { menuFor = null; change(NoteRichEdits.moveBlock(NoteDraft(body, seg.start), up = false).text) },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.notes_rich_picture_remove)) },
                        onClick = { menuFor = null; change(NoteRichEdits.removeImage(body, line, k)) },
                    )
                }
            }
        }
    }
}

/**
 * A table as a grid of small fields, the header row bold, with a menu for rows
 * and columns. [onChange] says whether the note had room for the change.
 */
@Composable
private fun TableSegment(index: Int, seg: NoteSegment, onChange: (Int, String) -> Boolean) {
    val table = remember(seg.text) { NoteRichEdits.table(seg.text) } ?: return
    val ink = MaterialTheme.colorScheme.onSurface
    val line = MaterialTheme.colorScheme.outlineVariant
    var focusedCell by remember { mutableStateOf(0 to 0) }
    var menu by remember { mutableStateOf(false) }
    fun write(rows: List<List<String>>, align: List<String> = table.align) = onChange(index, NoteRichEdits.tableText(NoteTable(rows, align)))
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.notes_rich_table_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Box {
                Text(
                    stringResource(R.string.notes_rich_table_edit),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { menu = true }.padding(horizontal = 8.dp, vertical = 4.dp),
                )
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    val (r, c) = focusedCell
                    DropdownMenuItem(text = { Text(stringResource(R.string.notes_rich_table_add_row)) }, onClick = {
                        menu = false
                        write(table.rows.toMutableList().apply { add((r + 1).coerceAtMost(size), List(table.columns) { "" }) })
                    })
                    DropdownMenuItem(text = { Text(stringResource(R.string.notes_rich_table_add_column)) }, onClick = {
                        menu = false
                        val at = (c + 1).coerceAtMost(table.columns)
                        write(table.rows.map { it.toMutableList().apply { add(at, "") } }, table.align.toMutableList().apply { add(at, "---") })
                    })
                    if (table.rows.size > 2 && r > 0) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.notes_rich_table_remove_row)) }, onClick = {
                            menu = false
                            write(table.rows.toMutableList().apply { removeAt(r) })
                            focusedCell = (r - 1).coerceAtLeast(0) to c
                        })
                    }
                    if (table.columns > 1) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.notes_rich_table_remove_column)) }, onClick = {
                            menu = false
                            write(table.rows.map { it.toMutableList().apply { removeAt(c.coerceAtMost(size - 1)) } }, table.align.toMutableList().apply { removeAt(c.coerceAtMost(size - 1)) })
                            focusedCell = r to (c - 1).coerceAtLeast(0)
                        })
                    }
                    DropdownMenuItem(text = { Text(stringResource(R.string.notes_rich_table_delete)) }, onClick = {
                        menu = false
                        onChange(index, "")
                    })
                }
            }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .drawBehind { drawRect(line, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx())) },
        ) {
            table.rows.forEachIndexed { r, cells ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .drawBehind {
                            if (r > 0) drawLine(line, androidx.compose.ui.geometry.Offset(0f, 0f), androidx.compose.ui.geometry.Offset(size.width, 0f), 1.dp.toPx())
                        },
                ) {
                    cells.forEachIndexed { c, cell ->
                        var draft by remember(seg.text, r, c) { mutableStateOf(cell) }
                        BasicTextField(
                            value = draft,
                            onValueChange = { typed ->
                                val one = typed.replace('\n', ' ')
                                if (write(table.rows.mapIndexed { rr, row -> if (rr == r) row.mapIndexed { cc, v -> if (cc == c) one else v } else row })) {
                                    draft = one
                                }
                            },
                            textStyle = TextStyle(
                                color = ink,
                                fontSize = 15.sp,
                                fontWeight = if (r == 0) FontWeight.SemiBold else FontWeight.Normal,
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .weight(1f)
                                .drawBehind {
                                    if (c > 0) drawLine(line, androidx.compose.ui.geometry.Offset(0f, 0f), androidx.compose.ui.geometry.Offset(0f, size.height), 1.dp.toPx())
                                }
                                .onFocusChanged { if (it.isFocused) focusedCell = r to c }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }
    }
}
