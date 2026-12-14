package com.wasimaster.wmkeyboard.ime.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.ChevronRight
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.ExpandMore
import com.wasimaster.wmkeyboard.core.notes.rich.NoteFold
import com.wasimaster.wmkeyboard.core.notes.rich.NoteMarkup
import com.wasimaster.wmkeyboard.core.notes.rich.NoteOutline
import com.wasimaster.wmkeyboard.core.settings.NoteStickyHeadings
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.core.util.safeString
import com.wasimaster.wmkeyboard.ime.NotesLogic
import com.wasimaster.wmkeyboard.ime.R
import java.util.TreeMap
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/*
 * A note's folded sections and the heading kept above a long one (#1588), for
 * the keyboard's editor and read view and the app's. Both are only ways of
 * looking at the note: its text is never changed by either.
 */

/**
 * Which headings of one note are folded, as lines of its text. The text is
 * handed in each time, and the folds follow their headings through its edits
 * ([NoteOutline.carry]). They are kept between visits by the headings they
 * belong to, on this phone only and outside the note, so nothing about them
 * is synced, backed up with it or handed to WM Notes.
 */
@Stable
class NoteFoldState internal constructor(private val store: SharedPreferences?, noteId: Long) {

    /** The note's id, 0 until a new one is saved: its folds are kept from then on. */
    var noteId: Long = noteId

    // Not snapshot state: both follow the text they are asked about, and only
    // a fold changed by hand ([version]) has anything new to draw.
    private var text: String? = null
    private var folded: Set<Int> = emptySet()
    private var version by mutableIntStateOf(0)

    /**
     * The folded headings of [source], the whole of the note. [lines] are its
     * lines when the caller has them already (the long note's editor reads
     * them by block); left out, they are read here when needed.
     */
    fun of(source: String, lines: List<NoteMarkup.Line>? = null): Set<Int> {
        // Read for the recomposition it asks for.
        if (version < 0) return emptySet()
        return follow(source, lines)
    }

    /** Folds the heading on [line], or opens it. */
    fun toggle(source: String, line: Int) {
        val now = follow(source)
        change(if (line in now) now - line else now + line)
    }

    /** Opens whatever hides [line]. */
    fun show(source: String, line: Int) {
        val now = follow(source)
        if (now.isEmpty()) return
        val hiding = NoteOutline.hiding(NoteMarkup.lines(source), now, line)
        if (hiding.isNotEmpty()) change(now - hiding)
    }

    /** Folds every heading with something under it, or opens them all. */
    fun setAll(source: String, fold: Boolean) {
        follow(source)
        change(if (fold) NoteOutline.sections(NoteMarkup.lines(source)).mapTo(HashSet()) { it.line } else emptySet())
    }

    private fun follow(source: String, lines: List<NoteMarkup.Line>? = null): Set<Int> {
        val last = text
        if (last == null) {
            val keys = store?.safeString(noteId.toString(), null)?.split(',')?.toSet().orEmpty()
            folded = NoteOutline.foldedBy(source, if (keys.isEmpty()) emptyList() else lines ?: NoteMarkup.lines(source), keys)
        } else if (last != source) {
            folded = NoteOutline.carry(last, source, folded, lines)
        }
        text = source
        return folded
    }

    private fun change(next: Set<Int>) {
        if (next == folded) return
        folded = next
        version++
        keep()
    }

    /** Keeps the folds for the next visit. */
    internal fun keep() {
        val source = text ?: return
        val prefs = store?.takeIf { noteId != 0L } ?: return
        val name = noteId.toString()
        val keys = if (folded.isEmpty()) emptySet() else NoteOutline.foldKeys(source, NoteMarkup.lines(source), folded)
        val value = keys.sorted().joinToString(",").ifEmpty { null }
        if (prefs.getString(name, null) == value) return
        prefs.edit().putString(name, value).apply()
    }
}

/** The folds of the note with [noteId], as they were left; 0 is a new note. */
@Composable
fun rememberNoteFolds(noteId: Long): NoteFoldState {
    val context = LocalContext.current
    val state = remember(noteId) {
        val store = runCatching { context.getSharedPreferences(FOLD_STORE, Context.MODE_PRIVATE) }.getOrNull()
        NoteFoldState(store, noteId)
    }
    // A heading edited while folded is another heading to find next time.
    DisposableEffect(state) { onDispose { state.keep() } }
    return state
}

private const val FOLD_STORE = "note_folds"

/**
 * A note's lines and the sections among them, read once for its text and
 * used by everything here. A note with no heading in it, or with both
 * settings off, has none: there is nothing to fold or to keep in view.
 */
class NoteShape private constructor(val source: String, val lines: List<NoteMarkup.Line>) {
    val sections: List<NoteOutline.Section> = NoteOutline.sections(lines)

    companion object {
        fun of(source: String, wanted: Boolean = true): NoteShape =
            NoteShape(source, if (wanted && '#' in source) NoteMarkup.lines(source) else emptyList())

        /** [source] with the [lines] already read from it (#1588): all of them, or none for a shape with nothing in it. */
        fun read(source: String, lines: List<NoteMarkup.Line>): NoteShape = NoteShape(source, lines)
    }
}

/**
 * The folds of a note: the headings with something under them, and the lines
 * the folded ones hide. Off, with the setting, there are none of either.
 */
class NoteFolding private constructor(
    /** The headings an arrow goes on, by line, and whether each is folded. */
    val headings: Map<Int, Boolean>,
    private val hidden: BooleanArray,
) {
    fun hides(line: Int): Boolean = hidden.getOrElse(line) { false }

    /**
     * What an editor draws of [text], the note's lines from [firstLine] on:
     * the text left, and by line of that the headings' arrows.
     */
    fun view(text: String, firstLine: Int = 0): NoteFoldView {
        val fold = NoteFold.of(text) { hides(firstLine + it) }
        if (headings.isEmpty()) return NoteFoldView(fold, emptyMap())
        val arrows = LinkedHashMap<Int, Boolean>()
        for ((shown, line) in fold.lines.withIndex()) headings[firstLine + line]?.let { arrows[shown] = it }
        return NoteFoldView(fold, arrows)
    }

    companion object {
        fun of(shape: NoteShape, folded: Set<Int>, on: Boolean): NoteFolding =
            if (!on || shape.sections.isEmpty()) {
                NoteFolding(emptyMap(), BooleanArray(0))
            } else {
                NoteFolding(
                    shape.sections.associate { it.line to (it.line in folded) },
                    NoteOutline.hidden(shape.lines, folded),
                )
            }
    }
}

/**
 * A note's folds in the read view: which headings have an arrow and what a
 * press on it does, the lines not to draw, and where each block drawn says it
 * is. Lines are those of the text the view is given.
 */
class NoteReadFolds(
    val folding: NoteFolding,
    val spots: NoteSpots?,
    val onToggle: (Int) -> Unit,
)

/** See [NoteFolding.view]. */
class NoteFoldView(val fold: NoteFold, private val arrows: Map<Int, Boolean>) {

    /** Whether the text needs room at its right for the arrows. */
    val hasArrows: Boolean get() = arrows.isNotEmpty()

    /** A heading with an arrow: its line in [NoteFold.source], whether it is folded, and what it says. */
    data class Heading(val line: Int, val folded: Boolean, val words: String)

    /** The headings with arrows in [styled], which is [fold]'s text, for a screen reader. */
    fun headings(styled: NoteRichStyle.Styled): List<Heading> = arrows.mapNotNull { (shown, folded) ->
        val line = styled.read.lines.getOrNull(shown) ?: return@mapNotNull null
        val source = fold.lines.getOrNull(shown) ?: return@mapNotNull null
        Heading(source, folded, NoteMarkup.visible(styled.read, line).text.trim())
    }

    /** The arrows of the headings in [styled], which is [fold]'s text: down while open, to the side while folded. */
    fun DrawScope.drawArrows(styled: NoteRichStyle.Styled, layout: TextLayoutResult, dim: Color, accent: Color) {
        val x = size.width - FOLD_ARROW_ROOM.toPx() / 2
        val arm = 4.dp.toPx()
        for ((shown, folded) in arrows) {
            val line = styled.read.lines.getOrNull(shown) ?: continue
            val visual = layout.getLineForOffset(line.start.coerceAtMost(layout.layoutInput.text.length))
            val y = (layout.getLineTop(visual) + layout.getLineBottom(visual)) / 2
            val path = Path().apply {
                if (folded) {
                    moveTo(x - arm / 2, y - arm)
                    lineTo(x + arm / 2, y)
                    lineTo(x - arm / 2, y + arm)
                } else {
                    moveTo(x - arm, y - arm / 2)
                    lineTo(x, y + arm / 2)
                    lineTo(x + arm, y - arm / 2)
                }
            }
            drawPath(
                path,
                if (folded) accent else dim,
                style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
    }

    /** The heading whose arrow is under [position] in a field [width] wide, as a line of [NoteFold.source]; null for none. */
    fun Density.arrowAt(styled: NoteRichStyle.Styled, layout: TextLayoutResult, position: Offset, width: Int): Int? {
        if (arrows.isEmpty() || position.x < width - FOLD_ARROW_ROOM.toPx()) return null
        for (shown in arrows.keys) {
            val line = styled.read.lines.getOrNull(shown) ?: continue
            val visual = layout.getLineForOffset(line.start.coerceAtMost(layout.layoutInput.text.length))
            if (position.y in layout.getLineTop(visual)..layout.getLineBottom(visual)) return fold.lines.getOrNull(shown)
        }
        return null
    }
}

/** What the text of an editor with folds leaves free at its right, for the arrows. */
val FOLD_ARROW_ROOM = 28.dp

/** The arrow that folds or opens a heading's section, where the heading is drawn as a row: the read view and the bar. */
@Composable
internal fun NoteFoldButton(folded: Boolean, tint: Color, onToggle: () -> Unit) {
    Box(
        Modifier.size(FOLD_ARROW_ROOM).clip(CircleShape).clickable(onClick = onToggle),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (folded) Icons.Outlined.ChevronRight else Icons.Outlined.ExpandMore,
            contentDescription = stringResource(if (folded) R.string.ime_notes_unfold_desc else R.string.ime_notes_fold_desc),
            tint = tint,
            modifier = Modifier.size(18.dp),
        )
    }
}

// ---- the heading kept in view ----

/**
 * Where a note's lines are drawn, in pixels down from its top: what
 * [NoteStickyHeading] asks to know which heading to keep in view. The lines
 * are the note's own, the folded ones included.
 */
interface NoteLinePlaces {
    /** The line drawn at [y]; null when nothing is laid out there. */
    fun lineAt(y: Float): Int?

    /** Where the last line drawn up to and with [line] ends; null when none is. */
    fun bottomOf(line: Int): Float?

    /** Where [line] starts; null when it is not drawn. */
    fun topOf(line: Int): Float?
}

/** The places in one laid out text: [fold]'s, whose first line is the note's [firstLine]. */
class NoteTextPlaces(
    private val fold: NoteFold,
    private val styled: NoteRichStyle.Styled,
    private val layout: TextLayoutResult,
    private val firstLine: Int = 0,
) : NoteLinePlaces {

    private fun visual(offset: Int): Int = layout.getLineForOffset(offset.coerceIn(0, layout.layoutInput.text.length))

    override fun lineAt(y: Float): Int? {
        val offset = layout.getLineStart(layout.getLineForVerticalPosition(y))
        return fold.lines.getOrNull(styled.read.lineAt(offset))?.let { firstLine + it }
    }

    override fun bottomOf(line: Int): Float? {
        val shown = fold.lines.binarySearch(line - firstLine).let { if (it >= 0) it else -it - 2 }
        return styled.read.lines.getOrNull(shown)?.let { layout.getLineBottom(visual(it.end)) }
    }

    override fun topOf(line: Int): Float? {
        val shown = fold.lines.binarySearch(line - firstLine)
        return styled.read.lines.getOrNull(shown)?.let { layout.getLineTop(visual(it.start)) }
    }
}

/**
 * The places in a column of blocks, each one a [rememberNoteSpot]: the read
 * view's, and the app editor's runs of text, pictures and tables. Asked for
 * at the time, from where each block is, so nothing is kept to go stale.
 */
@Stable
class NoteSpots : NoteLinePlaces {

    internal class Spot {
        var at: LayoutCoordinates? = null
        var inner: (() -> NoteLinePlaces?)? = null

        val top: Float? get() = at?.takeIf { it.isAttached }?.positionInParent()?.y
        val height: Float get() = at?.size?.height?.toFloat() ?: 0f
    }

    private val spots = TreeMap<Int, Spot>()

    internal fun add(line: Int, spot: Spot) {
        spots[line] = spot
    }

    internal fun remove(line: Int, spot: Spot) {
        if (spots[line] === spot) spots.remove(line)
    }

    override fun lineAt(y: Float): Int? {
        for ((line, spot) in spots.descendingMap()) {
            val top = spot.top ?: continue
            if (top <= y) return spot.inner?.invoke()?.lineAt(y - top) ?: line
        }
        return null
    }

    override fun bottomOf(line: Int): Float? {
        for ((_, spot) in spots.headMap(line, true).descendingMap()) {
            val top = spot.top ?: continue
            return top + (spot.inner?.invoke()?.bottomOf(line) ?: spot.height)
        }
        return null
    }

    override fun topOf(line: Int): Float? {
        val (first, spot) = spots.floorEntry(line) ?: return null
        val top = spot.top ?: return null
        return spot.inner?.invoke()?.topOf(line)?.let { top + it } ?: top.takeIf { first == line }
    }
}

/**
 * Says where the block that starts at the note's [line] is, to [spots], while
 * it is drawn; [inner] knows the lines inside it when it has more than one.
 * Nothing without [spots].
 */
@Composable
fun rememberNoteSpot(spots: NoteSpots?, line: Int, inner: (() -> NoteLinePlaces?)? = null): Modifier {
    if (spots == null) return Modifier
    val spot = remember { NoteSpots.Spot() }
    SideEffect { spot.inner = inner }
    DisposableEffect(spots, line) {
        spots.add(line, spot)
        onDispose { spots.remove(line, spot) }
    }
    return remember(spot) { Modifier.onPlaced { spot.at = it } }
}

/**
 * Where a note starts in the page it scrolls in: [page] is the page's own
 * coordinates, inside its scroll, and [note] the note's.
 */
@Stable
class NoteInPage {
    var page: LayoutCoordinates? = null
    var note: LayoutCoordinates? = null

    /** How far down the page the note starts, in pixels. */
    fun top(): Int {
        val from = page?.takeIf { it.isAttached } ?: return 0
        val to = note?.takeIf { it.isAttached } ?: return 0
        return from.localPositionOf(to, Offset.Zero).y.roundToInt()
    }
}

/** The lines of the note each heading stays in view over, for the [setting]. */
fun noteStickies(shape: NoteShape, setting: NoteStickyHeadings): List<NoteOutline.Sticky> =
    if (setting == NoteStickyHeadings.OFF || shape.sections.isEmpty()) {
        emptyList()
    } else {
        NoteOutline.stickies(shape.source, shape.lines, listsOnly = setting == NoteStickyHeadings.LISTS)
    }

/**
 * The heading of what is at the top of the screen, held there while its lines
 * scroll under it and pushed off by their end. Goes in the same box as the
 * note, after it: it is the note's own space it is placed in, by [scrolled],
 * how far the note's top has gone above the screen's. That is read as it is
 * placed, so the bar is never a frame behind the scroll.
 */
@Composable
fun NoteStickyHeading(
    stickies: List<NoteOutline.Sticky>,
    places: () -> NoteLinePlaces?,
    scrolled: () -> Int,
    bar: @Composable (heading: Int) -> Unit,
) {
    if (stickies.isEmpty()) return
    val latestPlaces by rememberUpdatedState(places)
    val latestScrolled by rememberUpdatedState(scrolled)
    val current by remember(stickies) {
        derivedStateOf {
            val y = latestScrolled()
            val line = if (y > 0) latestPlaces()?.lineAt(y.toFloat()) else null
            if (line == null) null else stickies.firstOrNull { line >= it.from && line <= it.to }
        }
    }
    val sticky = current ?: return
    Box(
        Modifier
            .offset {
                val y = latestScrolled()
                val end = latestPlaces()?.bottomOf(sticky.to)?.roundToInt() ?: Int.MAX_VALUE
                IntOffset(0, minOf(y, end - NOTE_STICKY_HEIGHT.roundToPx()))
            }
            .fillMaxWidth()
            .height(NOTE_STICKY_HEIGHT),
    ) {
        bar(sticky.heading)
    }
}

/** How tall the heading kept in view is, for a caret that has to stay clear of it. */
val NOTE_STICKY_HEIGHT = 30.dp

/**
 * [NoteStickyHeading]'s bar: the heading's words on one line, a tap to go
 * back to it, and the arrow that folds its section when [onFold] is there.
 */
@Composable
fun NoteStickyBar(
    shape: NoteShape,
    heading: Int,
    background: Color,
    ink: Color,
    dim: Color,
    fontSize: TextUnit,
    onTap: () -> Unit,
    onFold: (() -> Unit)?,
) {
    val words = remember(shape, heading) {
        val line = shape.lines.getOrNull(heading)
        if (line == null) "" else NoteMarkup.readInline(shape.source.substring(line.contentStart, line.end)).text.trim()
    }
    Row(
        Modifier
            .fillMaxWidth()
            .height(NOTE_STICKY_HEIGHT)
            .background(background)
            .drawBehind {
                val y = size.height - 0.5.dp.toPx()
                drawLine(dim.copy(alpha = dim.alpha * 0.4f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
            }
            .clickable(onClick = onTap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            words,
            color = ink,
            fontSize = fontSize,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(end = 4.dp),
        )
        if (onFold != null) NoteFoldButton(folded = false, tint = dim, onToggle = onFold)
    }
}

/**
 * A read view's folds and the heading kept in view, round its [content]:
 * [shown] is the part of [source] it reads, [lineShift] lines down. The
 * folds are the note's own [state], the same ones its editor has. [inPage]
 * has the page's place already; [scrolled] is how far the note's top is
 * above the screen's.
 */
@Composable
fun NoteReadSections(
    state: NoteFoldState,
    source: String,
    shown: String,
    lineShift: Int,
    foldOn: Boolean,
    sticky: NoteStickyHeadings,
    scroll: ScrollState?,
    scrolled: () -> Int,
    inPage: NoteInPage,
    barBackground: Color,
    barInk: Color,
    content: @Composable (NoteReadFolds?) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val shape = remember(shown, sticky, foldOn) { NoteShape.of(shown, wanted = foldOn || sticky != NoteStickyHeadings.OFF) }
    if (shape.sections.isEmpty()) {
        content(null)
        return
    }
    val stickies = remember(shape, sticky, scroll) { if (scroll == null) emptyList() else noteStickies(shape, sticky) }
    // Opened at a passage (#1099), it is never read from behind a fold.
    LaunchedEffect(state, lineShift) {
        if (lineShift > 0) for (k in 0..NotesLogic.LINES_BEFORE_PASSAGE) state.show(source, lineShift + k)
    }
    val folded = if (foldOn) state.of(source) else emptySet()
    val folding = remember(shape, foldOn, folded, lineShift) {
        NoteFolding.of(shape, if (lineShift == 0) folded else folded.mapTo(HashSet()) { it - lineShift }, foldOn)
    }
    val spots = remember { NoteSpots() }
    val folds = remember(folding, stickies, source, lineShift) {
        NoteReadFolds(folding, spots.takeIf { stickies.isNotEmpty() }) { line -> state.toggle(source, line + lineShift) }
    }
    Box(Modifier.fillMaxWidth().onPlaced { inPage.note = it }) {
        content(folds)
        NoteStickyHeading(stickies, { spots }, scrolled) { heading ->
            NoteStickyBar(
                shape,
                heading,
                background = barBackground,
                ink = barInk,
                dim = barInk.copy(alpha = 0.7f),
                fontSize = 13.sp,
                onTap = { scope.launch { scroll?.scrollToNoteLine(spots, heading, inPage.top()) } },
                onFold = if (folding.headings[heading] == false) {
                    {
                        scope.launch { scroll?.scrollToNoteLine(spots, heading, inPage.top()) }
                        state.toggle(source, heading + lineShift)
                    }
                } else {
                    null
                },
            )
        }
    }
}

/** Scrolls [line] of the note in [places] to the top of the screen, the note's own top being [top] down the scroll. */
suspend fun ScrollState.scrollToNoteLine(places: NoteLinePlaces?, line: Int, top: Int) {
    val y = places?.topOf(line) ?: return
    animateScrollTo((top + y.roundToInt()).coerceIn(0, maxValue))
}
