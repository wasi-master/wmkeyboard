package com.wasimaster.wmkeyboard.ime.ui

import com.wasimaster.wmkeyboard.core.text.StemMatch
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import com.wasimaster.wmkeyboard.core.selection.ColourCodes
import com.wasimaster.wmkeyboard.core.tools.CodeSniff
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.OpenInNew
import com.wasimaster.wmkeyboard.core.icons.symbols.filled.PushPin
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Add
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.CloudUpload
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.WorkOutline
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Inventory2
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.LibraryAdd
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.PlaylistAdd
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.StickyNote2
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.StopCircle
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.CheckCircle
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Checklist
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Close
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.ContentCut
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.DragHandle
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.DriveFileRenameOutline
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.RadioButtonUnchecked
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Reorder
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.ContentPaste
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.SwapVert
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.VerticalAlignTop
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Delete
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Info
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.AutoAwesome
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.DeleteSweep
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.ContentCopy
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.History
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Block
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Sell
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.QrCode2
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.FormatQuote
import com.wasimaster.wmkeyboard.core.settings.isSupportedTool
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.MenuBook
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Search
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Folder
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.ArrowBack
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Edit
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.GridView
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.PushPin
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.ViewAgenda
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.ExpandLess
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Visibility
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.ExpandMore
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.UnfoldLess
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.UnfoldMore
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.KeyboardArrowUp
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import com.wasimaster.wmkeyboard.core.ui.pluralStringResource
import com.wasimaster.wmkeyboard.core.ui.stringResource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.layout.onSizeChanged
import kotlin.math.roundToInt
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.core.clipboard.ClipDetects
import com.wasimaster.wmkeyboard.ime.NoteClips
import com.wasimaster.wmkeyboard.ime.isNote
import com.wasimaster.wmkeyboard.ime.noteId
import com.wasimaster.wmkeyboard.core.clipboard.ClipEntities
import com.wasimaster.wmkeyboard.core.clipboard.ClipEntity
import com.wasimaster.wmkeyboard.core.clipboard.ClipEntityKind
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.shape.CircleShape
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Password
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Phone
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Link
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Mail
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Place
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Tag
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.SelectAll
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Share
import com.wasimaster.wmkeyboard.core.clipboard.ClipItem
import com.wasimaster.wmkeyboard.core.clipboard.ClipKind
import com.wasimaster.wmkeyboard.core.clipboard.ClipLinks
import com.wasimaster.wmkeyboard.core.clipboard.PhoneFormats
import com.wasimaster.wmkeyboard.core.clipboard.clipEditable
import com.wasimaster.wmkeyboard.core.clipboard.clipPreviewText
import com.wasimaster.wmkeyboard.core.clipboard.clipQueryMatcher
import com.wasimaster.wmkeyboard.core.transliteration.Zawgyi
import com.wasimaster.wmkeyboard.core.clipboard.expiresAt
import com.wasimaster.wmkeyboard.core.clipboard.orderKey
import com.wasimaster.wmkeyboard.core.clipboard.shelfAmong
import com.wasimaster.wmkeyboard.core.clipboard.shownName
import com.wasimaster.wmkeyboard.core.clipboard.takesCaption
import com.wasimaster.wmkeyboard.core.layout.PanelFieldKind
import com.wasimaster.wmkeyboard.core.settings.ClipCardShortcut
import com.wasimaster.wmkeyboard.core.settings.ClipHoldAction
import com.wasimaster.wmkeyboard.core.settings.ClipHeaderItem
import com.wasimaster.wmkeyboard.core.settings.ClipGridColumnsRange
import com.wasimaster.wmkeyboard.core.settings.ClipSwipePin
import com.wasimaster.wmkeyboard.core.settings.ClipTimeLabel
import com.wasimaster.wmkeyboard.core.notes.NoteLinks
import com.wasimaster.wmkeyboard.core.settings.ClipboardSettings
import com.wasimaster.wmkeyboard.core.settings.ClipboardView
import com.wasimaster.wmkeyboard.core.settings.SensitiveClipHandling
import com.wasimaster.wmkeyboard.ime.ClipCombineDraft
import com.wasimaster.wmkeyboard.ime.AiChatAction
import com.wasimaster.wmkeyboard.ime.floating.rememberFloatingAppIcon
import com.wasimaster.wmkeyboard.ime.ClipCombineField
import com.wasimaster.wmkeyboard.ime.ClipEdit
import com.wasimaster.wmkeyboard.ime.ClipLeftOut
import com.wasimaster.wmkeyboard.ime.ClipUndo
import com.wasimaster.wmkeyboard.ime.FocusRegion
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import com.wasimaster.wmkeyboard.ime.NotePassageHit
import com.wasimaster.wmkeyboard.ime.NotesLogic
import com.wasimaster.wmkeyboard.ime.PanelMode
import com.wasimaster.wmkeyboard.core.theme.FrostSurface
import com.wasimaster.wmkeyboard.ime.R
import com.wasimaster.wmkeyboard.ime.lock.ToolLock
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelHeaderRow
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelMetrics
import com.wasimaster.wmkeyboard.ime.ui.kit.panelHeaderField
import com.wasimaster.wmkeyboard.ime.clipOcrAvailable
import com.wasimaster.wmkeyboard.core.tools.PhotoTranslate
import com.wasimaster.wmkeyboard.core.ui.DisabledReason
import com.wasimaster.wmkeyboard.core.ui.fieldCaret
import com.wasimaster.wmkeyboard.core.ui.rememberCaretBlink

/**
 * The clipboard panel's components, each in the cell its panel layout gives it
 * (issue #63): the search pill, the grid / list switch, the strip of fragments
 * lifted out of the clips, and the history itself — plus the clip editor,
 * which stands in for all of them while it is open.
 */

/**
 * The panel's own actions that reach the service through [ToolHoldCallbacks]
 * rather than as parameters of their own, because `KeyboardScreen`'s caller
 * sits against the JVM's 64K method-size ceiling.
 */
data class ClipboardPanelActions(
    /** Open this clip in the editor; the keys type into it until it closes. */
    val onEdit: (ClipItem) -> Unit = {},
    /** Save the editor's draft over its clip, and close it. */
    val onEditSave: () -> Unit = {},
    /** Close the editor, leaving the clip as it was. */
    val onEditCancel: () -> Unit = {},
    /** Flip the history between the two-column grid and the one-per-row list. */
    val onViewToggle: () -> Unit = {},
    /** The Undo bar's button: put back the clips just deleted (#327). */
    val onUndoDelete: () -> Unit = {},
    /** The Undo bar swiped away: the delete is final now, not at the timeout (#371). */
    val onUndoDismiss: () -> Unit = {},
    /** Keep it, for a copy "Never save it" left out of the history (#2027). */
    val onLeftOutKeep: () -> Unit = {},
    /** The ✕ on that line. */
    val onLeftOutDismiss: () -> Unit = {},
    /** The clear button's question answered Delete: every unpinned clip goes (#371). */
    val onClearUnpinned: () -> Unit = {},
    /** A link clip's Open link: the address in the browser (#371). */
    val onOpenLink: (ClipItem) -> Unit = {},
    /** Compose email on a clip with an address in it: the mail app, writing to it (gap list item 26). */
    val onComposeEmail: (String) -> Unit = {},
    /** An image clip's View: the picture full screen (#371). */
    val onViewImage: (ClipItem) -> Unit = {},
    /** "Remind me" for a deadline or a birthday in a pinned clip (#1293): the calendar, filled in. */
    val onRemind: (com.wasimaster.wmkeyboard.core.notes.assist.NoteReminder) -> Unit = {},
    /** An image clip's Share: Android's share sheet (#1178). */
    val onShareImage: (ClipItem) -> Unit = {},
    /** An image clip's Extract text: the OCR panel, reading the picture (#371). */
    val onExtractText: (ClipItem) -> Unit = {},
    /** An image clip's Translate: the camera's confirm step, translating the picture (#807). */
    val onTranslateImage: (ClipItem) -> Unit = {},
    /** The height bar let go: how many dp taller than the keyboard the panel opens (#414). */
    val onPanelHeight: (Int) -> Unit = {},
    /** The header's keyboard button: stack the panel over the live keys, or back (#414). */
    val onKeysToggle: () -> Unit = {},
    /** The selection bar's Combine: open the rule for these clips, in the order picked (#612). */
    val onCombine: (List<Long>) -> Unit = {},
    /** Which of Combine's boxes the keys type into. */
    val onCombineFocus: (ClipCombineField) -> Unit = {},
    /** One of Combine's ready-made joiners. */
    val onCombineJoiner: (String) -> Unit = {},
    /** Join the clips by the rule into a new clip. */
    val onCombineSave: () -> Unit = {},
    /** The clip editor's Tags button, or the tags editor's Edit: save, and open the other on the same clip (#612). */
    val onEditSwitch: () -> Unit = {},
    /** Leave Combine. */
    val onCombineCancel: () -> Unit = {},
    /** The selection bar's Delete: every picked clip, with one Undo (#612). */
    val onDeleteMany: (List<Long>) -> Unit = {},
    /** A clip dragged to this place in its group, in the Reorder view (#612). */
    val onMove: (ClipItem, Int) -> Unit = { _, _ -> },
    /** The `.*` button beside the search: regular expressions on or off (#612). */
    val onRegexToggle: () -> Unit = {},
    /** The fragments strip folded away (true) or brought back (#612). */
    val onEntityStripHidden: (Boolean) -> Unit = {},
    /** A clip dropped between two others in the Reorder view, newer one first (#612). */
    val onPlace: (ClipItem, Long?, Long?) -> Unit = { _, _, _ -> },
    /** Combine's switch that deletes the clips it joins (#612). */
    val onCombineDeleteToggle: () -> Unit = {},
    /** Combine's ▾ Keep this combination: its whole rule kept in Combine's own list (#612). */
    val onCombineKeep: () -> Unit = {},
    /** A kept Combine rule picked: every box of it put back (#612). */
    val onCombineRuleUse: (com.wasimaster.wmkeyboard.core.settings.ClipCombineRule) -> Unit = {},
    /** A kept Combine rule's ✕ (#612). */
    val onCombineRuleRemove: (com.wasimaster.wmkeyboard.core.settings.ClipCombineRule) -> Unit = {},
    /** The selection bar's Tidy: the copy rules run over these clips (#612). */
    val onTidy: (List<Long>) -> Unit = {},
    /** The selection bar's Zawgyi: these clips' Burmese between Zawgyi and Unicode. */
    val onZawgyi: (List<Long>) -> Unit = {},
    /** The selection bar's Share (#1494): the picked text and pictures to the share sheet in one go. */
    val onShareMany: (List<Long>) -> Unit = {},
    /** The selection bar's Insert (#1494): the picked pictures into the field, one after another. */
    val onInsertImages: (List<Long>) -> Unit = {},
    /** The same button with text among the picked clips: the texts in one paste, then the pictures. */
    val onInsertPicked: (List<Long>) -> Unit = {},
    /** The hold popup's Tags: the editor opens on this clip's tags (#612). */
    val onTags: (ClipItem) -> Unit = {},
    /** The hold popup's Name: the editor opens on what this clip is called. */
    val onName: (ClipItem) -> Unit = {},
    /** A tag already in the history, pressed under the tags editor (#612). */
    val onTagAdd: (String) -> Unit = {},
    /** A text clip's QR code: the QR tool, on the clip's text (#766). */
    val onQr: (ClipItem) -> Unit = {},
    /** Paste next (#1178): what the paste keys and the app's Paste give next, the history left as it is. */
    val onPasteNext: (ClipItem) -> Unit = {},
    /** Collect copies here (#1312): new copies go into this clip until it is pressed again. */
    val onCollect: (ClipItem) -> Unit = {},
    /** Send to board (#1201): this clip onto the shared board; null where there is no board. */
    val onSendToBoard: ((ClipItem) -> Unit)? = null,
    /** Send to other profile (#1556): this clip to the keyboard in the work profile or private space; null with none. */
    val onSendToProfile: ((ClipItem) -> Unit)? = null,
    /** The clipboard switcher's pick (#1542): the clipboard the panel shows, "" for the main one. */
    val onShelfPick: (String) -> Unit = {},
    /** Move to clipboard (#1542): these clips into that clipboard, "" for the main one. */
    val onMoveToShelf: (List<Long>, String) -> Unit = { _, _ -> },
    /** The switcher's Manage clipboards (#1542): the settings rows that add, rename and delete them. */
    val onShelfManage: () -> Unit = {},
    /** A text clip searched for (#914): on Wikipedia when true, else the web search tool. */
    val onSearch: (ClipItem, Boolean) -> Unit = { _, _ -> },
    /** A note's passage the search found (#1104), tapped: typed into the field, as the note has it. */
    val onNotePassage: (NotePassageHit) -> Unit = {},
    /** A note's passage held: the Notes panel, editing the note it is from at the match (#1099). */
    val onNotePassageOpen: (NotePassageHit) -> Unit = {},
    /** The `.*` menu's Whole clip (#612): a pattern must match a clip's whole text. */
    val onRegexWhole: () -> Unit = {},
    /** The `.*` menu's Save: this pattern kept for the search and Combine (#612). */
    val onPatternSave: (String) -> Unit = {},
    /** A kept pattern's ✕ in the `.*` menu (#612). */
    val onPatternRemove: (String) -> Unit = {},
    /** A kept pattern picked: into Combine's pattern box, or the search (#612). */
    val onPatternUse: (String) -> Unit = {},
    /** Move to top, from a clip's hold (#970): first in its group, nothing pasted. */
    val onMoveTop: (ClipItem) -> Unit = {},
    /** A clip's whole text kept on its card (true), or its preview again (#612). */
    val onExpand: (ClipItem, Boolean) -> Unit = { _, _ -> },
    /** A clip's tags dragged into a new order on its card (#612). */
    val onTagsReorder: (ClipItem, List<String>) -> Unit = { _, _ -> },
    /** The tag chips dragged into a new order, in the filter row or under the tags editor (#612). */
    val onTagOrder: (List<String>) -> Unit = {},
    val onFilterOrder: (List<String>) -> Unit = {},
    /** The filter button in the search pill (#612): the filter row open, or shut. */
    val onFiltersOpen: (Boolean) -> Unit = {},
    /**
     * The + beside the search (#1900): the editor, empty, for a clip typed or
     * pasted in, which is saved pinned.
     */
    val onNew: () -> Unit = {},
    /** The shared board (#1201): its view's state and actions; empty where there is no board, as in the floating box. */
    val board: com.wasimaster.wmkeyboard.ime.board.ClipBoardCallbacks = com.wasimaster.wmkeyboard.ime.board.ClipBoardCallbacks(),
)

/**
 * What a press and hold on a copy's chip on the suggestion strip does (#612):
 * deletes that copy. Provided by the service around the whole keyboard, so it
 * reaches the strip without one more parameter through `KeyboardScreen`.
 */
val LocalClipChipDelete = androidx.compose.runtime.staticCompositionLocalOf<((ClipItem) -> Unit)?> { null }

/**
 * The rest of what a copy's chip on the strip can do (#612, #1312): collect
 * the next copies into it, from its hold, and take back a delete made from
 * its hold, from the Undo chip that takes its place. Provided by the service
 * beside [LocalClipChipDelete], for the same reason.
 */
@Immutable
class ClipStripActions(
    val onCollect: (ClipItem) -> Unit,
    val onUndo: () -> Unit,
    /** A copy's chip on a tool field's strip (#612): its text typed into the field. */
    val onFieldPaste: (ClipItem) -> Unit,
    /** The ✕ of the copies on a tool field's strip: the row, then the chip, put away. */
    val onDismiss: () -> Unit,
    /** Whether new copies go into the clip with this id (#612): its Collect button reads Stop collecting. */
    val collecting: (Long) -> Boolean = { false },
    /** Pins or unpins the copy, from the chip's button or its hold (#612). */
    val onPin: (ClipItem) -> Unit = {},
    /** What a held copy chip offers (#612), read as it is held. */
    val holdButtons: () -> Set<com.wasimaster.wmkeyboard.core.settings.ClipChipHoldButton> = {
        setOf(com.wasimaster.wmkeyboard.core.settings.ClipChipHoldButton.DELETE, com.wasimaster.wmkeyboard.core.settings.ClipChipHoldButton.COLLECT)
    },
    /** The held chip's buttons say their names (#612). */
    val holdLabels: () -> Boolean = { true },
    /** Whether a held clip offers Save to Notes, and Add to the to-do list: their tools are on (#1997). */
    val notesOn: () -> Boolean = { false },
    val todoOn: () -> Boolean = { false },
    /** A clip in the history, text or picture, as a new note. */
    val onSaveNote: (ClipItem) -> Unit = {},
    /** A text clip's lines as tasks. */
    val onAddTodo: (ClipItem) -> Unit = {},
)

val LocalClipStripActions = androidx.compose.runtime.staticCompositionLocalOf<ClipStripActions?> { null }

/**
 * The held clip's popup that is up, if one is (#612), for Back: it closes the
 * popup first, then the search, then the clipboard. A popup in the panel is
 * not focusable, so Back reaches the service rather than the popup.
 */
object ClipHoldPopups {
    private var dismiss by mutableStateOf<(() -> Unit)?>(null)

    val open: Boolean get() = dismiss != null

    fun close() {
        val going = dismiss ?: return
        dismiss = null
        going()
    }

    internal fun shown(onDismiss: () -> Unit) {
        dismiss = onDismiss
    }

    internal fun gone(onDismiss: () -> Unit) {
        if (dismiss === onDismiss) dismiss = null
    }
}

/**
 * The places the history has been taken to (#612): where Show in history
 * went, and the clips tagged or edited. The ← and → over the history walk
 * them, the way a browser's buttons walk its pages; a new place goes at the
 * end. For one visit: closing the clipboard forgets them ([clear]).
 */
internal object ClipTrail {
    val points = androidx.compose.runtime.mutableStateListOf<Long>()

    /** Where the walk is: an index into [points], or past its end after a clip was changed. */
    var at by mutableIntStateOf(0)

    /** A clip changed during a search, to go to when the search closes; null for none. */
    var pendingJump: Long? = null

    val canBack: Boolean get() = at > 0 && points.isNotEmpty()
    val canForward: Boolean get() = at < points.size - 1

    /** [id] as the newest place; [here] puts the walk on it, else just past it. */
    fun push(id: Long, here: Boolean) {
        points.remove(id)
        points += id
        while (points.size > CLIP_TRAIL_MAX) points.removeAt(0)
        at = if (here) points.size - 1 else points.size
    }

    /**
     * Forgets the walk and any clip waiting to be gone to (#612): the
     * clipboard opens at the top, with an empty trail, every time.
     */
    fun clear() {
        points.clear()
        at = 0
        pendingJump = null
    }

    /** One place back or forward, skipping clips no longer in [live]; null when there is none. */
    fun step(back: Boolean, live: Set<Long>): Long? {
        var next = if (back) at - 1 else at + 1
        while (next in points.indices) {
            val id = points[next]
            if (id in live) {
                at = next
                return id
            }
            next += if (back) -1 else 1
        }
        return null
    }

    private const val CLIP_TRAIL_MAX = 50
}

/**
 * What each clip's edit time, tags and name were, to see which a save just
 * changed (#612). Kept outside the panel, which the editor takes the place of
 * while it is open.
 */
private object ClipChangeWatch {
    var seen: Map<Long, List<Any?>>? = null
}

/** Each card's last drawn height by clip, so a deleted clip's place keeps its size (#1354). */
internal class ClipHeights {
    val px = HashMap<Long, Int>()
}

/**
 * Which clips the history shows (#612), on top of the search and the tabs.
 * Picked from the row under the search's filter button; [ALL] is the panel as
 * it always was.
 */
internal enum class ClipFilter {
    ALL, PINNED, UNPINNED, TEXT, LINKS, IMAGES, FILES,

    /**
     * The user's notes, drawn as clips (#612); no clip is one. Only offered
     * while the clipboard looks in the notes and there are some.
     */
    NOTES,

    /**
     * Clips whose text is another's but for case and spacing (#612):
     * `GitHub` and `github`. Drawn side by side; see [duplicateGroups].
     */
    DUPLICATES,
    ;

    fun matches(item: ClipItem): Boolean = when (this) {
        ALL, DUPLICATES -> true
        PINNED -> item.pinned
        UNPINNED -> !item.pinned
        TEXT -> item.kind == ClipKind.TEXT || item.kind == ClipKind.HTML
        LINKS -> item.kind == ClipKind.LINK
        IMAGES -> item.kind == ClipKind.IMAGE
        FILES -> item.kind.isUriBacked
        NOTES -> item.isNote
    }
}

/**
 * What two clips' texts are compared by in the duplicates filter (#612): the
 * text in lower case with its runs of spaces and line breaks made one space.
 * A link is compared by the page it opens (#1312, [sameLinkKey]), so the
 * same video copied with and without its share tracker counts once.
 */
internal fun duplicateKey(item: ClipItem): String? {
    val text = item.text.takeIf { item.kind.isTextual && !item.sensitive && it.isNotBlank() } ?: return null
    if (item.kind == ClipKind.LINK) sameLinkKey(text, ClipDuplicateTrackers)?.let { return it }
    return text.trim().lowercase().replace(DuplicateSpace, " ")
}

private val DuplicateSpace = Regex("\\s+")

/**
 * The user's own tracker names (Copy rules, #665), which [duplicateKey] takes
 * off a link before it compares, as the copy rules do. Set by the clipboard
 * panel from its settings; a list the panel reads, not state of its own.
 */
@Volatile
internal var ClipDuplicateTrackers: List<String> = emptyList()

/**
 * The page [text] opens, when it is one link (#1312): its trackers off (the
 * built-in ones and [extra]), no scheme, the host without `www.`, `m.` or
 * `mobile.`, no trailing slash, and a YouTube video under one address
 * whichever way it was shared (`youtu.be/x`, `/shorts/x`, `/watch?v=x&t=9`).
 * Null for anything that is not a single link.
 */
internal fun sameLinkKey(text: String, extra: Collection<String>): String? {
    val trimmed = text.trim()
    if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) return null
    val url = com.wasimaster.wmkeyboard.core.selection.SelectionMacros.stripTrackers(trimmed, extra) ?: trimmed
    val schemeless = url.substringAfter("://", url)
    val hostEnd = schemeless.indexOfFirst { it == '/' || it == '?' || it == '#' }.let { if (it < 0) schemeless.length else it }
    var host = schemeless.substring(0, hostEnd).substringAfterLast('@').lowercase()
    for (prefix in SameLinkHostPrefixes) host = host.removePrefix(prefix)
    if (host.isEmpty() || '.' !in host) return null
    var rest = schemeless.substring(hostEnd)
    val fragment = rest.substringAfter('#', "").let { if (it.isEmpty()) "" else "#$it" }
    rest = rest.substringBefore('#')
    val path = rest.substringBefore('?').trimEnd('/')
    val query = rest.substringAfter('?', "")
    youtubeId(host, path, query)?.let { return "link:youtube.com/watch?v=$it" }
    return "link:$host$path" + (if (query.isEmpty()) "" else "?$query") + fragment
}

private val SameLinkHostPrefixes = listOf("www.", "m.", "mobile.")

/** The video a YouTube link opens, or null for any other link. */
private fun youtubeId(host: String, path: String, query: String): String? = when {
    host == "youtu.be" -> path.removePrefix("/").substringBefore('/').takeIf { it.isNotEmpty() }
    host != "youtube.com" && host != "music.youtube.com" -> null
    path.startsWith("/shorts/") || path.startsWith("/live/") || path.startsWith("/embed/") ->
        path.substringAfter('/', "").substringAfter('/').substringBefore('/').takeIf { it.isNotEmpty() }
    path == "/watch" -> query.split('&').firstOrNull { it.startsWith("v=") }?.removePrefix("v=")?.takeIf { it.isNotEmpty() }
    else -> null
}

/**
 * [items] that share a [duplicateKey] with another, each group together in
 * the place its first clip had, newest group first.
 */
internal fun duplicateGroups(items: List<ClipItem>): List<ClipItem> {
    val groups = LinkedHashMap<String, MutableList<ClipItem>>()
    for (item in items) duplicateKey(item)?.let { groups.getOrPut(it) { ArrayList() } += item }
    return groups.values.filter { it.size > 1 }.flatten()
}

/**
 * The filter and order the panel was last left with (#612), so the next
 * search opens the way the last one was set up. For as long as the keyboard
 * runs; a filter is a moment's tool, not a setting.
 */
private object ClipPanelMemory {
    /** The kind row (#1187: all of it, combined or not); never the tags (#1084). */
    var filters: ClipFilters = ClipFilters()
    var oldest: Boolean = false

    /** The search's From notes section folded to its label (#612), until it is pressed again. */
    val notesFolded = mutableStateOf(false)
}

/**
 * The clips Combine made while the clipboard is open (#1354), newest first,
 * told by the service as it makes each one and forgotten when the panel
 * closes. While they head the history, the grid gives them rows of their own
 * ([ClipboardHistory]): one new clip at the top used to move every card
 * after it a place, and the packed grid then put most of them in another
 * column.
 */
internal object ClipCombined {
    val made = androidx.compose.runtime.mutableStateListOf<Long>()

    fun add(id: Long) {
        made.remove(id)
        made.add(0, id)
    }

    fun clear() {
        if (made.isNotEmpty()) made.clear()
    }
}

/**
 * Where the panel opens, asked for from outside it: on a tag, for the
 * scanner's history button (#1820), or on a clip, for the Show in history
 * button of a chip with a line from it (#1099). Read once by the next panel
 * to open, and only by one that opens right after, so a plain open is plain.
 */
internal object ClipOpenOn {
    class Place(val tag: String? = null, val clip: Long? = null)

    private var place: Place? = null
    private var askedAt = 0L

    fun ask(place: Place) {
        this.place = place
        askedAt = android.os.SystemClock.elapsedRealtime()
    }

    fun take(): Place? {
        val asked = place?.takeIf { android.os.SystemClock.elapsedRealtime() - askedAt < ASK_LASTS_MS }
        place = null
        return asked
    }

    private const val ASK_LASTS_MS = 2_000L
}

/** The filters that show [clip]: none, or the folder it is filed in when pinned clips are in folders (#768). */
private fun filtersFor(clip: ClipItem, pinnedFolders: Boolean): ClipFilters =
    ClipFilters(tags = if (pinnedFolders && clip.pinned) clip.tags.take(1) else emptyList())

/** The space under each item of the history grid; see the grid's own note. */
private val ClipItemGap = 6.dp

/**
 * [now] with an empty slot kept for every clip [previous] showed that has
 * since left the history for good (#612): not in [now], and not among the
 * [live] clips either, which only a delete does (a clip a pin moved to the
 * other tab is still live). Each sits after the clip it followed.
 *
 * The history is a staggered grid, which remembers each clip's column by its
 * place in the list. Taking one clip out moved every clip after it up a
 * place, into a column remembered for another, and scrolling back up then
 * laid them out again in a new order. With the slot kept, no place changes;
 * the slots go when the panel closes or the view is changed on purpose.
 */
internal fun withDeletedSlots(previous: List<ClipItem>, now: List<ClipItem>, live: Set<Long>): List<ClipItem> {
    if (previous.isEmpty()) return now
    val nowIds = now.mapTo(HashSet()) { it.id }
    if (previous.none { it.id !in nowIds && it.id !in live }) return now
    val out = now.toMutableList()
    for ((index, item) in previous.withIndex()) {
        if (item.id in nowIds || item.id in live) continue
        var at = 0
        for (before in index - 1 downTo 0) {
            val found = out.indexOfFirst { it.id == previous[before].id }
            if (found >= 0) {
                at = found + 1
                break
            }
        }
        out.add(at, item)
    }
    return out
}

/** What [withDeletedSlots] compares against: the grid as last composed, for one view of the history. */
private class ClipGridMemory {
    var drawn: List<ClipItem> = emptyList()
}

/**
 * Every tag the clips in [items] carry (#612), each once whatever its case:
 * those in [order], the order the user dragged the chips into, first, then
 * the rest, the most used first.
 */
internal fun clipTagsIn(items: List<ClipItem>, order: List<String> = emptyList()): List<String> {
    val counts = LinkedHashMap<String, Pair<String, Int>>()
    for (item in items) for (tag in item.tags) {
        val key = tag.lowercase()
        val seen = counts[key]
        counts[key] = (seen?.first ?: tag) to ((seen?.second ?: 0) + 1)
    }
    val byUse = counts.values.sortedByDescending { it.second }.map { it.first }
    if (order.isEmpty()) return byUse
    val place = order.withIndex().associate { (index, tag) -> tag.lowercase() to index }
    return byUse.sortedBy { place[it.lowercase()] ?: Int.MAX_VALUE }
}

/**
 * [offered] for the tags editor's strip (#612): the tags that start with
 * what is typed of the tag at the caret first, then the ones that hold it,
 * then the rest, each group in the order it came in.
 */
internal fun clipTagsForTyping(offered: List<String>, draft: String, caret: Int): List<String> {
    val typed = draft.substring(0, caret.coerceIn(0, draft.length)).substringAfterLast(',').substringAfterLast('\n')
        .trim().trimStart('#').lowercase()
    if (typed.isEmpty()) return offered
    val (starts, rest) = offered.partition { it.lowercase().startsWith(typed) }
    val (holds, others) = rest.partition { typed in it.lowercase() }
    return starts + holds + others
}

/**
 * The tag a search for `#chi` asks about (#612), `chi`, lowercased: the query
 * is one word after a `#`. Null for any other query, and for a pattern search,
 * where `#` is a pattern's.
 */
internal fun clipTagQuery(query: String, regex: Boolean): String? {
    val trimmed = query.trim()
    if (regex || trimmed.length < 2 || trimmed[0] != '#') return null
    val tag = trimmed.substring(1)
    return if (tag.any { it.isWhitespace() || it == '#' }) null else tag.lowercase()
}

/**
 * [draft], the tags editor's list, with [tag] picked from the chips under it
 * at [caret] (#612): it takes the place of what is typed of the tag at the
 * caret, so `chi` becomes `chip`, not `chi, chip`. With a tag after the
 * caret, as in `ne⌶chips`, the picked one goes in front of it, `new, ⌶chips`,
 * rather than at the end. The caret lands after the picked tag's comma, where
 * the next tag starts, and the other tags are left as they were. Null when
 * the list holds [tag] already outside the tag at the caret.
 */
internal fun clipTagInsert(draft: String, caret: Int, tag: String): com.wasimaster.wmkeyboard.ime.CaretText? {
    val at = caret.coerceIn(0, draft.length)
    val separators = charArrayOf(',', '\n')
    val start = if (at == 0) 0 else draft.lastIndexOfAny(separators, at - 1) + 1
    val end = draft.indexOfAny(separators, at).let { if (it < 0) draft.length else it }
    val head = draft.substring(0, start)
    val after = draft.substring(at, end)
    val tail = if (after.isBlank()) draft.substring(end).trimStart(',', ' ') else after.trimStart() + draft.substring(end)
    val others = com.wasimaster.wmkeyboard.core.clipboard.parseClipTags(head + "," + draft.substring(end))
    if (others.any { it.equals(tag, ignoreCase = true) }) return null
    val placed = head + (if (start > 0) " " else "") + tag + ", "
    return com.wasimaster.wmkeyboard.ime.CaretText(placed + tail, placed.length)
}

/**
 * [clipTags] and then every tag of [notes] none of them already is, any case
 * (#1104), so the filter row reaches the notes' passages by their tags too.
 */
internal fun withNoteTags(clipTags: List<String>, notes: List<com.wasimaster.wmkeyboard.core.notes.Note>): List<String> {
    val seen = clipTags.mapTo(HashSet()) { it.lowercase() }
    val out = clipTags.toMutableList()
    for (note in notes) for (tag in note.tags) if (seen.add(tag.lowercase())) out += tag
    return out
}

/** A folder of pinned clips (#768): a tag, and how many pinned clips carry it. */
@Immutable
internal data class ClipFolder(val name: String, val count: Int)

/**
 * The folders the pinned clips in [items] are filed in (#768): one per tag,
 * each once whatever its case, in alphabetical order so a folder keeps its
 * place as clips come and go.
 */
internal fun pinnedClipFolders(items: List<ClipItem>): List<ClipFolder> {
    val counts = LinkedHashMap<String, ClipFolder>()
    for (item in items) {
        if (!item.pinned) continue
        for (tag in item.tags.distinctBy { it.lowercase() }) {
            val key = tag.lowercase()
            val seen = counts[key]
            counts[key] = ClipFolder(seen?.name ?: tag, (seen?.count ?: 0) + 1)
        }
    }
    return counts.values.sortedBy { it.name.lowercase() }
}

/** [items] without the pinned clips that are filed in a folder (#768). */
internal fun withoutFiledPins(items: List<ClipItem>): List<ClipItem> =
    items.filterNot { it.pinned && it.tags.isNotEmpty() }

/**
 * [items] oldest first instead of newest, inside each run of pinned or
 * unpinned clips, so the pinned ones stay where the settings put them.
 */
internal fun oldestFirst(items: List<ClipItem>): List<ClipItem> {
    val out = ArrayList<ClipItem>(items.size)
    var start = 0
    while (start < items.size) {
        var end = start
        while (end < items.size && items[end].pinned == items[start].pinned) end++
        items.subList(start, end).sortedBy { it.timestamp }.let(out::addAll)
        start = end
    }
    return out
}

/**
 * Each clip's number by id when the history is split into tabs (#612): each
 * tab counts its own clips from 1, so the first pinned clip is 1 and so is the
 * first unpinned one.
 */
internal fun clipNumbersPerTab(items: List<ClipItem>): Map<Long, Int> =
    clipNumbers(items.filter { it.pinned }) + clipNumbers(items.filter { !it.pinned })

/** The history's two tabs, when [ClipboardSettings.pinnedTabs] is on (#371). */
internal enum class ClipTab { UNPINNED, PINNED }

/** Everything the clipboard components call back into the service with. */
@Immutable
internal class ClipboardFieldCallbacks(
    val onItem: (ClipItem) -> Unit,
    val onSticker: (ClipItem) -> Unit,
    val onPin: (ClipItem) -> Unit,
    val onDelete: (ClipItem) -> Unit,
    val onSearchToggle: () -> Unit,
    val onEntity: (ClipEntity) -> Unit,
    val actions: ClipboardPanelActions,
)

/** The derived views of the history the three cells share. */
@Stable
internal class ClipboardPanelSession(
    val shownItems: List<ClipItem>,
    val entities: List<ClipEntity>,
    /** The search pill is only offered once there is history to filter and the feature is on. */
    val showSearch: Boolean,
    val query: String,
    val gridState: LazyStaggeredGridState,
    /** One clip per row rather than two columns of cards. */
    val list: Boolean,
    /**
     * Each clip's number, by id, when numbering is on — its place in the whole
     * history, not in [shownItems], so a search never renumbers what it finds.
     * Empty when numbering is off.
     */
    val numbers: Map<Long, Int>,
    /**
     * The unpinned / pinned tabs are drawn and [shownItems] is one of them
     * (#371): the setting is on, there is history, and no search is running,
     * since a search looks through both.
     */
    val tabbed: Boolean,
    /** The open tab. Kept while the panel is, so a pin does not throw the user back. */
    val tab: MutableState<ClipTab>,
    val pinnedCount: Int,
    val unpinnedCount: Int,
    /** The bin beside the search pill (#371): the setting is on and something is unpinned. */
    val showClear: Boolean,
    /**
     * The bin's question is up. Its own state rather than a field of this
     * session, which is rebuilt whenever the history moves: a clip copied
     * meanwhile must not take the question away.
     */
    val clearAsking: MutableState<Boolean>,
    /** Image clips offer Extract text: the OCR tool is on in a build that has it. */
    val ocr: Boolean,
    /**
     * Each clip's own fragments, by id (#472), for the Extract action and,
     * with [entityIcons], the icons on the cards. Empty with detection off.
     */
    val perClip: Map<Long, List<ClipEntity>> = emptyMap(),
    /** The cards count their fragments in icons; the chip strip stands down unless it was kept (#1848). */
    val entityIcons: Boolean = false,
    /** A pinned clip's delete asks first (#636). */
    val confirmPinned: Boolean = false,
    /**
     * The pinned clip whose delete is being asked about, or null. Kept apart
     * from the session for the reason [clearAsking] is.
     */
    val deleteAsking: MutableState<ClipItem?> = mutableStateOf(null),
    /**
     * Which clips the history shows (#612), the chips combined (#1187). Kept
     * for the panel's visit, like [tab]. Read [active] for what is in force.
     */
    val filters: MutableState<ClipFilters> = mutableStateOf(ClipFilters()),
    /** [filters] without a tag no clip or note carries any more: what the history and the chips go by. */
    val active: ClipFilters = filters.value,
    /** The history oldest first (#612). */
    val oldest: MutableState<Boolean> = mutableStateOf(false),
    /** The filter row is open under the search, from the last press of its button (#612). */
    val filtersOpen: Boolean = false,
    /** The `.*` menu of kept patterns is open (#612). */
    val patternsOpen: MutableState<Boolean> = mutableStateOf(false),
    /**
     * The clips picked for Combine or Delete, in the order picked (#612), or
     * null while the panel is not picking: a tap pastes as always.
     */
    val selection: MutableState<List<Long>?> = mutableStateOf(null),
    /** The history is the Reorder view, a list to drag clips around in (#612). */
    val reordering: MutableState<Boolean> = mutableStateOf(false),
    /**
     * The clip just pinned or unpinned while the tabs are on (#612), which
     * sent it to the other tab: its notice is up, with an Undo.
     */
    val pinNotice: MutableState<ClipItem?> = mutableStateOf(null),
    /** The fragments strip is folded away and has something to show: its button is beside the search. */
    val showFragments: Boolean = false,
    /** How many fragments the folded strip holds, for its button. */
    val hiddenFragments: Int = 0,
    /** The `.*` button beside the search, lit while the search reads patterns (#612). */
    val regex: Boolean = false,
    /**
     * The search page's own grid (#612). It shared [gridState] with the
     * history, and the two pages cross over for a moment: two grids laying
     * out from one state left a hole beside the first results and threw the
     * clips sideways.
     */
    val searchGridState: LazyStaggeredGridState = gridState,
    /** A clip the history should scroll to once the search closes (#612), or null. */
    val jumpTo: MutableState<Long?> = mutableStateOf(null),
    /** The selection bar offers Tidy: there are copy rules, or plain letters is on (#612). */
    val tidy: Boolean = false,
    /** Pinned clips stay among the others (#612): nothing groups them, and Reorder moves across. */
    val pinsInPlace: Boolean = false,
    /** Every tag in the history, for the filter row's chips (#612). */
    val tags: List<String> = emptyList(),
    /**
     * What the grid draws: [shownItems] with an empty slot where each clip
     * deleted during this visit was (#612); see [withDeletedSlots].
     */
    val gridItems: List<ClipItem> = shownItems,
    /** The ids in [gridItems] that are empty slots. */
    val emptySlots: Set<Long> = emptySet(),
    /**
     * The folders over the pinned clips (#768), whose clips [shownItems] leaves
     * out. Empty with the setting off, inside a folder, or with none to show.
     */
    val folders: List<ClipFolder> = emptyList(),
    /** The pinned clips are a folder's (#768): its name and a way back are over them. */
    val inFolder: Boolean = false,
    /**
     * The passages of the user's notes the search found (#1104), listed over
     * the clips it found. Empty outside a search, with the setting off, or
     * under a kind filter notes are not.
     */
    val notePassages: List<NotePassageHit> = emptyList(),
    /** "Remind me" for the deadlines and birthdays in pinned clips (#1293), with the notes assistant on. */
    val reminders: List<com.wasimaster.wmkeyboard.core.notes.assist.NoteReminder> = emptyList(),
    /** Each card's height as last drawn, for the place a deleted clip keeps (#1354). */
    private val heights: ClipHeights = ClipHeights(),
    /** The clipboard the panel shows (#1542): a named one's id, or "" for the main one. */
    val shelf: String = "",
    /**
     * Every clipboard as (id, name), the main one first (#1542); empty while
     * the user has no named clipboard, so nothing about them is drawn.
     */
    val shelfChoices: List<Pair<String, String>> = emptyList(),
    /** How many clips each clipboard holds, by id, for the switcher. */
    val shelfCounts: Map<String, Int> = emptyMap(),
    /** The ids [com.wasimaster.wmkeyboard.core.clipboard.shelfAmong] reads a clip's clipboard against. */
    val shelfIds: Set<String> = emptySet(),
    /** The switcher's menu is open. */
    val shelvesOpen: MutableState<Boolean> = mutableStateOf(false),
    /** The open clipboard is a named one with nothing in it yet. */
    val shelfEmpty: Boolean = false,
    /**
     * A search through every clipboard, split by clipboard (#1542): each
     * one's run in [shownItems], empty when the results are not split.
     */
    val shelfSections: List<ClipShelfSection> = emptyList(),
    /** The clipboards whose section is folded, for this visit. */
    val shelfCollapsed: MutableState<Set<String>> = mutableStateOf(emptySet()),
    /** The Notes chip is in the filter row (#612): the clipboard looks in the notes, and there are some. */
    val notesOffered: Boolean = false,
    /** The + beside the search (#1900): the setting is on. */
    val showAdd: Boolean = false,
) {
    /** The name [shelf] or another clipboard goes by, for a clip's card; null when there is no second clipboard. */
    fun shelfName(id: String): String? = shelfChoices.firstOrNull { it.first == id }?.second

    /** [id]'s card's last drawn height in pixels, or 0 for one never drawn. */
    fun heightOf(id: Long): Int = heights.px[id] ?: 0

    fun drawnAt(id: Long, px: Int) {
        heights.px[id] = px
    }

    /** The question is on screen: asked, and there is still something to delete. */
    val confirmingClear: Boolean get() = showClear && clearAsking.value

    /** Something in the filter row is set, so the row stays up and the button stays lit. */
    val filtered: Boolean get() = !active.isEmpty || oldest.value
}

/**
 * The clipboard's history alone, for the floating box (#1265): the list the
 * panel's layout puts in its history cell, with its tabs, picking and undo,
 * and none of the layout's keys. The keyboard's own search does not filter
 * it; the box shows the whole history.
 */
@Composable
internal fun ClipboardBoxHistory(state: KeyboardUiState, callbacks: ClipboardFieldCallbacks) {
    val session = rememberClipboardPanelSession(state)
    ClipboardListField(state, session, callbacks)
}

@Composable
internal fun rememberClipboardPanelSession(state: KeyboardUiState): ClipboardPanelSession {
    // Named clipboards (#1542): the panel shows the open one, and a search
    // looks through all of them when the setting says so. Without a named
    // clipboard every clip is the main one's, and this is the whole history.
    val named = state.settings.clipboard.clipboards
    val shelfIds = remember(named) { named.mapTo(HashSet()) { it.id } }
    val openShelf = state.settings.clipboard.activeClipboard.takeIf { it in shelfIds }.orEmpty()
    val everyShelf = named.isEmpty() || (state.clipboardSearchActive && state.settings.clipboard.searchAllClipboards)
    val clipItems = if (everyShelf) {
        state.clipboardItems
    } else {
        remember(state.clipboardItems, shelfIds, openShelf) {
            state.clipboardItems.filter { it.shelfAmong(shelfIds) == openShelf }
        }
    }
    val mainShelfName = stringResource(R.string.ime_clip_shelf_main)
    val shelfChoices = remember(named, mainShelfName) { clipShelfChoices(named, mainShelfName) }
    val shelfCounts = if (named.isEmpty()) {
        emptyMap()
    } else {
        remember(state.clipboardItems, shelfIds) { state.clipboardItems.groupingBy { it.shelfAmong(shelfIds) }.eachCount() }
    }
    val shelvesOpen = remember { mutableStateOf(false) }
    val shelfEmpty = named.isNotEmpty() && !everyShelf && clipItems.isEmpty()
    val showSearch = state.settings.clipboard.search && clipItems.isNotEmpty()
    val query = state.clipboardQuery.trim()
    val asked = remember { ClipOpenOn.take() }
    val askedClip = remember { asked?.clip?.let { id -> state.clipboardItems.firstOrNull { it.id == id } } }
    val tab = remember { mutableStateOf(if (askedClip?.pinned == true) ClipTab.PINNED else ClipTab.UNPINNED) }
    val pinsInPlace = state.settings.clipboard.pinnedInPlace
    val tabbed = state.settings.clipboard.pinnedTabs && !state.clipboardSearchActive &&
        !pinsInPlace && clipItems.isNotEmpty()
    val pinnedCount = clipItems.count { it.pinned }
    val unpinnedCount = clipItems.size - pinnedCount
    val inTab = if (tabbed) {
        val pinned = tab.value == ClipTab.PINNED
        clipItems.filter { it.pinned == pinned }
    } else {
        clipItems
    }
    val regexSearch = state.settings.clipboard.searchRegex
    // Match the whole clip (#612): a pattern must match all of a clip's text.
    val regexWhole = state.settings.clipboard.regexWhole
    val matcher = remember(query, regexSearch, regexWhole) { clipQueryMatcher(query, regexSearch, regexWhole) }
    // Then the clips holding another form of the query's words.
    val clipLanguage = state.language.localeTag
    val stemMatcher = remember(query, regexSearch, clipLanguage) {
        com.wasimaster.wmkeyboard.core.clipboard.clipStemMatcher(query, regexSearch, clipLanguage)
    }
    val filters = remember {
        mutableStateOf(
            when {
                askedClip != null -> filtersFor(askedClip, state.settings.clipboard.pinnedFolders)
                asked?.tag != null -> ClipFilters(tags = listOf(asked.tag))
                else -> ClipPanelMemory.filters
            },
        )
    }
    val oldest = remember { mutableStateOf(askedClip == null && ClipPanelMemory.oldest) }
    val tagOrder = state.settings.clipboard.tagOrder
    val clipTags = remember(clipItems, tagOrder) { clipTagsIn(clipItems, tagOrder) }
    // The search looks inside the notes too (#1104), so their tags join the
    // clips' in the filter row: a note tagged Quotes is a chip like a clip's.
    // Not while the Notes tool is locked and no check has been passed (#1811).
    val lockedTools by ToolLock.closed.collectAsState()
    val notesOffered = state.settings.clipboard.searchNotes && state.clipboardNotes.isNotEmpty() &&
        ToolbarTool.NOTES !in lockedTools
    val notesSearched = state.clipboardSearchActive && notesOffered
    // The Notes chip lists whole notes, in a search or out of one (#612).
    val notesListed = notesOffered && filters.value.listsNotes
    val allTags = if (notesSearched || notesListed) {
        remember(clipTags, state.clipboardNotes) { withNoteTags(clipTags, state.clipboardNotes) }
    } else {
        clipTags
    }
    // A tag no clip carries any more filters nothing in, and has no chip to undo it.
    // Nor does Notes once there are none, or the clipboard no longer looks in them.
    val active = filters.value.keepingTags(allTags).let { if (notesOffered) it else it.withoutNotes() }
    // The tags are not kept with the kinds and the order: a tag narrows the
    // history for this visit, and reopening on a few clips reads as the rest
    // being gone (#1084).
    androidx.compose.runtime.SideEffect {
        ClipPanelMemory.filters = filters.value.withoutTags()
        ClipPanelMemory.oldest = oldest.value
    }
    val jumpTo = remember { mutableStateOf(askedClip?.id) }
    // Combine's own rows (#1354) last for the panel's visit.
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { ClipCombined.clear() } }
    val patternsOpen = remember { mutableStateOf(false) }
    val selection = remember { mutableStateOf<List<Long>?>(null) }
    val reordering = remember { mutableStateOf(false) }
    val pinNotice = remember { mutableStateOf<ClipItem?>(null) }
    // Pinned folders (#768): where the pinned clips are drawn, outside a
    // search, each tag they carry is a folder, and its clips are in there
    // rather than among the rest. A folder is opened by the tag filter. With
    // the pinned clips kept in place (no tabs, only filters) the folders head
    // the whole history instead, and the clips filed in them leave its flow.
    val pinnedPage = !tabbed || tab.value == ClipTab.PINNED
    val foldersOn = state.settings.clipboard.pinnedFolders && !state.clipboardSearchActive && pinnedPage
    val folders = if (foldersOn && !active.hasTag) {
        remember(clipItems) { pinnedClipFolders(clipItems) }
    } else {
        emptyList()
    }
    val inFolder = foldersOn && active.singleTag != null
    // Every chip set at once (#1187): see [ClipFilters] for how they combine.
    val filtered = active.apply(if (folders.isNotEmpty()) withoutFiledPins(inTab) else inTab)
    // A search lists what it finds newest first, pinned or not (#612): with
    // the pinned clips lifted to the top, the first result of an empty
    // search was the oldest pinned clip rather than the last copy.
    val searching = state.clipboardSearchActive
    val ordered = if (searching && !pinsInPlace && !active.duplicates) {
        remember(filtered) { filtered.sortedByDescending { it.orderKey } }
    } else {
        filtered
    }
    // Then the clips only search by meaning found, best first; only from
    // [ordered], so the tab, tag and kind filters still hold.
    val meaningIds = state.meaning.clips.forQuery(query)
    val found = if (query.isEmpty()) ordered else StemMatch.literalFirst(ordered, matcher, stemMatcher)
    val matched = when {
        query.isEmpty() -> ordered
        meaningIds.isEmpty() -> found
        else -> com.wasimaster.wmkeyboard.ime.semantic.MeaningHits.append(found, ordered, meaningIds) { it.id.toString() }
    }
    val unsectioned = if (oldest.value) {
        remember(matched, searching) { if (searching) matched.reversed() else oldestFirst(matched) }
    } else {
        matched
    }
    // A search through every clipboard (#1542) lists what it found clipboard
    // by clipboard, the open one first, each under a heading that folds it.
    val shelfCollapsed = remember { mutableStateOf<Set<String>>(emptySet()) }
    // Not with notes in the list, which are in none of them.
    val crossShelf = named.isNotEmpty() && searching && state.settings.clipboard.searchAllClipboards && !notesListed
    val sectioned = if (crossShelf) {
        remember(unsectioned, shelfChoices, shelfIds, openShelf, shelfCollapsed.value) {
            clipShelfSections(unsectioned, shelfChoices, shelfIds, openShelf, shelfCollapsed.value)
        }
    } else {
        null
    }
    val shownClips = sectioned?.first ?: unsectioned
    val shelfSections = sectioned?.second.orEmpty()
    // The notes' passages that hold the query (#1104), under the same regex
    // switch and tag filters as the clips. A kind filter other than text
    // leaves them out: a note is never a link, a picture or a pin.
    val notesShown = notesSearched && query.isNotEmpty() && active.admitsNotes
    val notePassages = if (notesShown) {
        remember(state.clipboardNotes, query, regexSearch, active.tags, active.notTags) {
            NotesLogic.clipboardPassages(
                state.clipboardNotes, query, regexSearch,
                tags = active.tags,
                withoutTags = active.notTags,
            )
        }
    } else {
        emptyList()
    }
    // The notes themselves under the Notes chip (#612), each as a clip, after
    // any clips. A search keeps the ones it finds by their title, tags or
    // start, and the ones it found a passage in.
    val noteClips = if (notesListed) {
        remember(state.clipboardNotes) { NoteClips.of(state.clipboardNotes) }
    } else {
        emptyList()
    }
    val shownNotes = if (noteClips.isEmpty()) {
        emptyList()
    } else {
        remember(noteClips, active, query, matcher, stemMatcher, notePassages, pinsInPlace, searching, oldest.value) {
            val inside = NoteClips.sorted(noteClips.filter(active::admitsNoteClip), pinsInPlace || searching, oldest.value)
            if (query.isEmpty()) {
                inside
            } else {
                val hits = StemMatch.literalFirst(inside, matcher, stemMatcher)
                val hitIds = hits.mapTo(HashSet()) { it.id }
                val inPassages = notePassages.mapTo(HashSet()) { it.noteId }
                hits + inside.filter { it.id !in hitIds && it.noteId in inPassages }
            }
        }
    }
    val shownItems = if (shownNotes.isEmpty()) shownClips else remember(shownClips, shownNotes) { shownClips + shownNotes }
    // A slot kept for each clip deleted in this view of the history (#612).
    // A new view, by a filter, a tag, a tab, the search or the order, starts
    // from the clips as they are.
    val gridMemory = remember(active, tab.value, query, oldest.value, searching, tabbed, folders.isEmpty()) { ClipGridMemory() }
    val live = remember(state.clipboardItems) { state.clipboardItems.mapTo(HashSet()) { it.id } }
    // In rows (#1354) a delete reflows only the clips after it, so nothing
    // above moves and no slot is needed; the slots are for the packed grid,
    // and only when asked for: by default a deleted card goes and the clips
    // after it slide up into its place.
    val inRows = state.settings.clipboard.gridRows && state.settings.clipboard.view != ClipboardView.LIST
    val keepPlaces = state.settings.clipboard.keepDeletedPlaces && !inRows &&
        state.settings.clipboard.view == ClipboardView.GRID && shelfSections.isEmpty()
    // A note that has gone leaves no slot: it was deleted elsewhere.
    val gridItems = if (keepPlaces) withDeletedSlots(gridMemory.drawn.filterNot { it.isNote }, shownItems, live) else shownItems
    androidx.compose.runtime.SideEffect { gridMemory.drawn = gridItems }
    val emptySlots = if (gridItems === shownItems) emptySet() else gridItems.mapNotNullTo(HashSet()) { it.id.takeIf { id -> !it.isNote && id !in live } }
    // A picked clip that has gone, by a delete or its timer, is no longer picked.
    val picked = selection.value
    LaunchedEffect(picked, state.clipboardItems) {
        if (picked != null) {
            val ids = state.clipboardItems.mapTo(HashSet()) { it.id }
            val kept = picked.filter { it in ids }
            if (kept.size != picked.size) selection.value = kept
        }
    }
    val showClear = state.settings.clipboard.clearButton && unpinnedCount > 0
    val showAdd = state.settings.clipboard.addButton
    val clearAsking = remember { mutableStateOf(false) }
    // A question left standing while there was nothing to clear would pop
    // back up, unasked, with the next copy.
    LaunchedEffect(showClear) { if (!showClear) clearAsking.value = false }
    val confirmPinned = state.settings.clipboard.confirmPinnedDelete
    val deleteAsking = remember { mutableStateOf<ClipItem?>(null) }
    // The clip asked about went some other way, or lost its pin: nothing left to ask.
    val deleting = deleteAsking.value
    LaunchedEffect(deleting, state.clipboardItems, confirmPinned) {
        if (deleting != null && (!confirmPinned || state.clipboardItems.none { it.id == deleting.id && it.pinned })) {
            deleteAsking.value = null
        }
    }
    val ocr = clipOcrAvailable(state.settings)
    // Scanning every clip with three regexes is not free, so it happens once
    // per history change rather than on every recomposition.
    val phoneFormats = state.settings.clipboard.phoneFormats
    val phoneMasks = remember(phoneFormats) { PhoneFormats.parseAll(phoneFormats) }
    // The user's own detects (#612), compiled once a change rather than per clip.
    val userDetects = state.settings.clipboard.detects
    val detects = remember(userDetects) { ClipDetects.compileAll(userDetects) }
    // Which endings are links, too (#612): what is found changes with it.
    val fileEndings = state.settings.clipboard.fileEndingLinks
    val detect = state.settings.clipboard.detectEntities
    val entityIcons = detect && state.settings.clipboard.entityIcons
    // The icons stand in for the chips unless both were asked for (#1848).
    val allEntities = if (detect && (!entityIcons || state.settings.clipboard.entityIconsKeepChips)) {
        clipParts("strip", clipItems, emptyList(), detects, userDetects, listOf(clipItems, phoneMasks, fileEndings)) {
            ClipEntities.entitiesIn(clipItems, phoneMasks, it)
        }
    } else {
        emptyList()
    }
    // Folded away by its ✕ (#612): the strip goes, and a button beside the
    // search counts what it holds and brings it back.
    val stripHidden = state.settings.clipboard.entityStripHidden
    val hiddenFragments = if (stripHidden) allEntities.size else 0
    val perClip = if (detect) {
        clipParts("cards", clipItems, emptyMap(), detects, userDetects, listOf(clipItems, phoneMasks, fileEndings)) {
            ClipEntities.byClip(clipItems, phoneMasks, it)
        }
    } else {
        emptyMap()
    }
    // The listed notes' parts, read the way a passage's are, and off the main
    // thread as that is.
    val noteParts by produceState(emptyMap<Long, List<ClipEntity>>(), noteClips, phoneMasks, detects, detect, fileEndings) {
        value = if (!detect || noteClips.isEmpty()) {
            emptyMap()
        } else {
            withContext(Dispatchers.Default) {
                noteClips.associate { note -> note.id to NoteLinks.parts(note.text, phoneMasks, detects).filter { it.value != note.text } }
            }
        }
    }
    val perItem = if (noteParts.isEmpty()) perClip else remember(perClip, noteParts) { perClip + noteParts }
    // While searching the panel is only a couple of rows tall — the keys have
    // taken the rest — so the fragment strip stands down rather than eating one.
    val entities = if (state.clipboardSearchActive || stripHidden) {
        emptyList()
    } else {
        allEntities.filter { query.isEmpty() || it.value.contains(query, ignoreCase = true) }
    }
    // The notes assistant's reminders for pinned clips (#1293): rules only, so no model is needed.
    val assist = state.settings.notes.assist
    val reminders = if (assist.on(assist.reminders) && !state.clipboardSearchActive) {
        remember(clipItems) {
            com.wasimaster.wmkeyboard.core.notes.assist.NoteReminders.forTexts(
                clipItems
                    .filter { it.pinned && !it.sensitive && it.kind.isTextual && it.text.isNotBlank() }
                    .map { it.text to it.timestamp },
                System.currentTimeMillis(),
                limit = CLIP_REMINDERS_MAX,
            )
        }
    } else {
        emptyList()
    }
    val gridState = rememberLazyStaggeredGridState()
    val searchGridState = rememberLazyStaggeredGridState()
    val heights = remember { ClipHeights() }
    // Results start from the top (#612): when the clipboard opens, a filter
    // or the order changes, the search opens or its words change. The grid
    // keeps its place by the first clip it shows, so a new list used to
    // open wherever that clip had landed in it. Not on the way to a clip
    // Show in history is taking the history to.
    LaunchedEffect(active, oldest.value, tab.value, searching) {
        if (jumpTo.value == null) gridState.scrollToItem(0)
    }
    // Not when the editor, the tags or Combine opened from the search hand it
    // back (#612): they take the query away while they are open and give it
    // back on the way out, and that is the same search, scrolled where it was.
    val searchTopFor = remember { arrayOfNulls<List<Any?>>(1) }
    LaunchedEffect(query, active, oldest.value, searching) {
        val key = listOf(query, active, oldest.value)
        if (searching && searchTopFor[0] != key) {
            searchTopFor[0] = key
            searchGridState.scrollToItem(0)
        }
    }
    // The walk and a clip waiting to be gone to last one visit (#612).
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { ClipTrail.clear() }
    }
    // The clips tagged, named or edited go on the trail (#612), and one changed
    // during a search is where the history goes when the search closes.
    val changes = ClipChangeWatch
    LaunchedEffect(state.clipboardItems) {
        val now = state.clipboardItems.associate { it.id to listOf(it.editedAt, it.tags, it.name, it.caption) }
        val before = changes.seen
        changes.seen = now
        if (before == null) return@LaunchedEffect
        for ((id, mark) in now) {
            val was = before[id] ?: continue
            if (was != mark) {
                ClipTrail.push(id, here = false)
                // Only a change made from a search goes to its clip when the
                // search closes (#612). One made from the history leaves it
                // where it was: it used to scroll the history to that clip the
                // next time the clipboard opened, as if it had been copied again.
                val fromSearch = state.clipboardSearchActive ||
                    state.clipEdit?.returnQuery != null || state.clipCombine?.returnQuery != null
                if (fromSearch) ClipTrail.pendingJump = id
            }
        }
    }
    LaunchedEffect(searching) {
        // A search closed for good, not handed to an editor, starts from the top next time.
        if (!searching && state.clipEdit == null && state.clipCombine == null) searchTopFor[0] = null
        if (!searching) {
            ClipTrail.pendingJump?.let { id ->
                ClipTrail.pendingJump = null
                if (state.clipboardItems.any { it.id == id }) jumpTo.value = id
            }
        }
    }
    val tidy = state.settings.clipboard.copyRules.any { it.enabled } || state.settings.clipboard.plainLetters
    val list = state.settings.clipboard.view == ClipboardView.LIST
    val showNumbers = state.settings.clipboard.showNumbers
    // With the tabs on, each tab counts its own clips (#612).
    val perTab = state.settings.clipboard.pinnedTabs
    val numbers = remember(clipItems, showNumbers, perTab) {
        when {
            !showNumbers -> emptyMap()
            perTab -> clipNumbersPerTab(clipItems)
            else -> clipNumbers(clipItems)
        }
    }
    return remember(
        shownItems, entities, showSearch, query, gridState, list, numbers,
        tabbed, pinnedCount, unpinnedCount, showClear, ocr, perItem, entityIcons, confirmPinned, notesOffered,
        hiddenFragments, regexSearch, tidy, pinsInPlace, allTags, gridItems, folders, inFolder, notePassages, active, reminders,
        openShelf, shelfChoices, shelfCounts, shelfIds, shelfEmpty, shelfSections, showAdd,
    ) {
        ClipboardPanelSession(
            shownItems, entities, showSearch, query, gridState, list, numbers,
            tabbed, tab, pinnedCount, unpinnedCount, showClear, clearAsking, ocr, perItem, entityIcons,
            confirmPinned = confirmPinned,
            deleteAsking = deleteAsking,
            filters = filters,
            active = active,
            oldest = oldest,
            filtersOpen = state.settings.clipboard.filtersOpen,
            patternsOpen = patternsOpen,
            selection = selection,
            reordering = reordering,
            pinNotice = pinNotice,
            showFragments = hiddenFragments > 0,
            hiddenFragments = hiddenFragments,
            regex = regexSearch,
            searchGridState = searchGridState,
            jumpTo = jumpTo,
            tidy = tidy,
            pinsInPlace = pinsInPlace,
            tags = allTags,
            gridItems = gridItems,
            emptySlots = emptySlots,
            folders = folders,
            inFolder = inFolder,
            notePassages = notePassages,
            reminders = reminders,
            heights = heights,
            shelf = openShelf,
            shelfChoices = shelfChoices,
            shelfCounts = shelfCounts,
            shelfIds = shelfIds,
            shelvesOpen = shelvesOpen,
            shelfEmpty = shelfEmpty,
            shelfSections = shelfSections,
            shelfCollapsed = shelfCollapsed,
            notesOffered = notesOffered,
            showAdd = showAdd,
        )
    }
}

/**
 * What [read] finds in [clips], with the user's own [detects] (#612) run off
 * the main thread: each can take up to its time limit before it is given up
 * on. Until they are done the parts are those found without them, or the last
 * ones found. [keys] is what [read] reads besides the detects, and [empty]
 * its answer for no clips at all; see [builtInParts].
 *
 * The last answer is kept past the panel's closing, under [name] (#612), so
 * opening it again on the same clips and detects has the detects' parts from
 * the first frame: they used to turn up a moment later, and the cards grew
 * under the eye when they did.
 */
@Composable
private fun <T : Any> clipParts(
    name: String,
    clips: List<ClipItem>,
    empty: T,
    detects: List<com.wasimaster.wmkeyboard.core.clipboard.CompiledClipDetect>,
    /** The detects as the settings hold them, which compare by what they are, unlike [detects]. */
    detectsKey: Any,
    keys: List<Any>,
    read: (List<com.wasimaster.wmkeyboard.core.clipboard.CompiledClipDetect>) -> T,
): T {
    val builtIn = builtInParts(clips, empty, keys) { read(emptyList()) }
    if (detects.isEmpty()) return builtIn
    val key = remember(keys, detectsKey) { keys + listOf(detectsKey) }
    @Suppress("UNCHECKED_CAST")
    val kept = remember(key) { ClipPartsMemory.last[name]?.takeIf { it.first == key }?.second as T? }
    val withOwn by produceState(kept, key, detects) {
        if (kept != null) {
            value = kept
            return@produceState
        }
        val found = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { read(detects) }
        ClipPartsMemory.last[name] = key to found
        value = found
    }
    return withOwn ?: builtIn
}

/**
 * What [read] finds in [clips] with nothing of the user's own to run, worked
 * out as the clips are drawn, once per change of [keys].
 *
 * Unless a clip may hold a phone number and the numbering plans are not here
 * yet ([com.wasimaster.wmkeyboard.core.phone.PhoneNumbers.ready]): the first
 * number asked about would read all of them, on the main thread and in the
 * panel's first frame. Then the clips are read on a worker, and the answer is
 * the last one, or [empty], for the moment that takes.
 */
@Composable
internal fun <T : Any> builtInParts(clips: List<ClipItem>, empty: T, keys: List<Any>, read: () -> T): T {
    val atOnce = remember(keys) { if (waitsForPhoneTable(clips)) null else read() }
    val later by produceState<T?>(initialValue = null, keys) {
        if (atOnce == null) value = withContext(Dispatchers.Default) { read() }
    }
    return atOnce ?: later ?: empty
}

/** Whether reading [clips] would have to read the numbering plans first. */
internal fun waitsForPhoneTable(clips: List<ClipItem>): Boolean {
    val phones = com.wasimaster.wmkeyboard.core.phone.PhoneNumbers
    return !phones.ready && clips.any { it.kind.isTextual && !it.sensitive && phones.mayHoldNumber(it.text) }
}

/** [clipParts]' last answers, by name, for the next time the panel opens (#612). */
private object ClipPartsMemory {
    val last = HashMap<String, Pair<List<Any>, Any>>()
}

/** The clipboard component for [kind]; a kind of another panel draws nothing. */
@Composable
internal fun ClipboardField(
    kind: PanelFieldKind,
    state: KeyboardUiState,
    session: ClipboardPanelSession,
    callbacks: ClipboardFieldCallbacks,
) {
    when (kind) {
        PanelFieldKind.CLIPBOARD_SEARCH -> ClipboardSearchFieldCell(state, session, callbacks)
        PanelFieldKind.CLIPBOARD_ENTITIES -> ClipboardEntitiesField(state, session, callbacks)
        PanelFieldKind.CLIPBOARD_LIST -> ClipboardListField(state, session, callbacks)
        PanelFieldKind.CLIPBOARD_VIEW -> ClipboardViewField(state, session, callbacks)
        else -> Unit
    }
}

/**
 * The search pill with the clear button at its end when that is on (#371), or
 * an empty cell while there is nothing to filter or clear. The bin rides the
 * pill's cell rather than a cell of its own, so it turns up in every panel
 * layout the user already has, beside the search bar the way it was asked for.
 */
@Composable
private fun ClipboardSearchFieldCell(
    state: KeyboardUiState,
    session: ClipboardPanelSession,
    callbacks: ClipboardFieldCallbacks,
) {
    // What the cell holds, in order: the pill and its `.*` (#612), the bin, and
    // the folded fragments strip's button (#612). Published even when empty,
    // at zero, so a stale count left behind cannot let Tab land on a pill
    // nothing is drawing. Enter on the bin asks, and Enter again, with the
    // question up, deletes.
    val parts = clipSearchCellParts(session)
    PanelFocusTarget(
        panel = PanelMode.CLIPBOARD,
        region = FocusRegion.SEARCH,
        count = parts.size,
        columns = parts.size.coerceAtLeast(1),
        onActivate = { index ->
            when (parts.getOrNull(index)) {
                ClipSearchPart.SHELF -> session.shelvesOpen.value = !session.shelvesOpen.value
                ClipSearchPart.PILL -> callbacks.onSearchToggle()
                ClipSearchPart.REGEX -> callbacks.actions.onRegexToggle()
                ClipSearchPart.PATTERNS -> session.patternsOpen.value = !session.patternsOpen.value
                ClipSearchPart.ADD -> callbacks.actions.onNew()
                ClipSearchPart.CLEAR -> if (session.confirmingClear) {
                    session.clearAsking.value = false
                    callbacks.actions.onClearUnpinned()
                } else {
                    session.clearAsking.value = true
                }
                ClipSearchPart.FRAGMENTS -> callbacks.actions.onEntityStripHidden(false)
                null -> Unit
            }
        },
    )
    if (parts.isEmpty()) return
    val focused = state.focusedIndex(FocusRegion.SEARCH)
    Row(
        modifier = Modifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The switcher (#1542), first, where the panel's title would be.
        if (session.shelfChoices.isNotEmpty()) {
            ClipShelfButton(
                choices = session.shelfChoices,
                open = session.shelf,
                counts = session.shelfCounts,
                menuOpen = session.shelvesOpen,
                focused = focused == parts.indexOf(ClipSearchPart.SHELF),
                onPick = callbacks.actions.onShelfPick,
                onManage = callbacks.actions.onShelfManage,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
        if (session.showSearch) {
            ClipboardSearchField(
                state = state,
                onToggle = callbacks.onSearchToggle,
                filterOn = session.filtersOpen || session.filtered,
                onFilter = { callbacks.actions.onFiltersOpen(!session.filtersOpen) },
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp)
                    .focusRing(focused == parts.indexOf(ClipSearchPart.PILL), LocalKbTheme.current.cardShape()),
            )
            ClipRegexButton(
                on = session.regex,
                focused = focused == parts.indexOf(ClipSearchPart.REGEX),
                onClick = callbacks.actions.onRegexToggle,
                modifier = Modifier.padding(end = 2.dp),
            )
            ClipPatternsButton(
                state = state,
                current = state.clipboardQuery,
                open = session.patternsOpen,
                focused = focused == parts.indexOf(ClipSearchPart.PATTERNS),
                actions = callbacks.actions,
                modifier = Modifier.padding(end = 4.dp),
            )
        } else {
            Spacer(Modifier.weight(1f))
        }
        // How many clips are on show (#612), where the tabs, which count
        // their own, are off.
        if (clipCountShown(state, session)) ClipCountText(session.shownItems.size, Modifier.padding(end = 6.dp))
        if (session.showAdd) {
            ClipboardAddButton(
                focused = focused == parts.indexOf(ClipSearchPart.ADD),
                onClick = callbacks.actions.onNew,
                modifier = Modifier.padding(end = 4.dp),
            )
        }
        if (session.showClear) {
            ClipboardClearButton(
                asking = session.confirmingClear,
                focused = focused == parts.indexOf(ClipSearchPart.CLEAR),
                // A second tap takes the question back down.
                onClick = { session.clearAsking.value = !session.clearAsking.value },
                modifier = Modifier.padding(end = 4.dp),
            )
        }
        if (session.showFragments) {
            ClipFragmentsButton(
                count = session.hiddenFragments,
                focused = focused == parts.indexOf(ClipSearchPart.FRAGMENTS),
                onClick = { callbacks.actions.onEntityStripHidden(false) },
                modifier = Modifier.padding(end = 4.dp),
            )
        }
    }
}

/** Whether the search cell draws how many clips are on show (#612): not with the tabs, which count their own. */
internal fun clipCountShown(state: KeyboardUiState, session: ClipboardPanelSession): Boolean =
    !session.tabbed && state.clipboardItems.isNotEmpty()

/**
 * The room [ClipCountText] takes, its end padding included, for a cell sized
 * to what it holds rather than given a share of the row (#1771). In sp, so it
 * grows with the font size the count is drawn in; a digit of the 12 sp count
 * is under 8 sp wide in any font the keyboard draws it in.
 */
@Composable
internal fun clipCountWidth(count: Int): Dp =
    with(LocalDensity.current) { (count.toString().length * 8).sp.toDp() } + 8.dp

/** What the search cell holds; see [clipSearchCellParts]. */
internal enum class ClipSearchPart { SHELF, PILL, REGEX, PATTERNS, ADD, CLEAR, FRAGMENTS }

/** The search cell's parts, in the order they are drawn and the focus ring walks them. */
internal fun clipSearchCellParts(session: ClipboardPanelSession): List<ClipSearchPart> = buildList {
    if (session.shelfChoices.isNotEmpty()) add(ClipSearchPart.SHELF)
    if (session.showSearch) {
        add(ClipSearchPart.PILL)
        add(ClipSearchPart.REGEX)
        add(ClipSearchPart.PATTERNS)
    }
    if (session.showAdd) add(ClipSearchPart.ADD)
    if (session.showClear) add(ClipSearchPart.CLEAR)
    if (session.showFragments) add(ClipSearchPart.FRAGMENTS)
}

/**
 * The `.*` beside the search (#612): the search reads regular expressions
 * while it is lit. The same switch as the setting, a press closer.
 */
@Composable
internal fun ClipRegexButton(
    on: Boolean,
    focused: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val kb = LocalKbTheme.current
    val shape = kb.cardShape()
    val description = stringResource(if (on) R.string.ime_clipboard_regex_off_desc else R.string.ime_clipboard_regex_on_desc)
    IconHint(description, modifier) {
        Box(
            modifier = Modifier
                .heightIn(max = 36.dp)
                .fillMaxHeight()
                .aspectRatio(1f)
                .clip(shape)
                .frostGlass(kb, shape, FrostSurface.CHIPS)
                .background(if (on) kb.toolCircleActive else kb.chip)
                .chipBorder(kb, shape)
                .focusRing(focused, shape)
                .semantics {
                    role = Role.Switch
                    selected = on
                    contentDescription = description
                }
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                ".*",
                fontSize = 14.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                color = if (on) kb.toolCircleActiveIcon else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
    }
}

/** How many clips are on show (#612): the number alone, read out in words. */
@Composable
private fun ClipCountText(count: Int, modifier: Modifier = Modifier) {
    val description = pluralStringResource(R.plurals.ime_clip_count_desc, count, count)
    Text(
        count.toString(),
        fontSize = 12.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = modifier
            .widthIn(min = 18.dp)
            .clearAndSetSemantics { contentDescription = description },
    )
}

/**
 * A ▾ that opens a menu in a popup, and closes it again (#612). The popup
 * closes itself on any touch outside it, the ▾ included, so the ▾'s own tap
 * came a moment later and opened it again: the menu blinked instead of
 * closing. A tap that comes right after the menu closed itself is that same
 * touch, and leaves it closed.
 */
internal object ClipMenuToggle {
    private var closedAt = 0L

    /** The menu closed itself, by a touch outside it or a pick. */
    fun closed() {
        closedAt = android.os.SystemClock.uptimeMillis()
    }

    fun toggle(open: MutableState<Boolean>) {
        if (!open.value && android.os.SystemClock.uptimeMillis() - closedAt < CLOSED_BY_TOUCH_MS) return
        open.value = !open.value
    }

    private const val CLOSED_BY_TOUCH_MS = 400L
}

/**
 * The ▾ beside the `.*` (#612), Mixplorer's way: a menu with Match the whole
 * clip, the patterns kept for the search and Combine, and Save for the one
 * typed now. [current] is the box the menu fills, the search or Combine's
 * pattern.
 */
@Composable
internal fun ClipPatternsButton(
    state: KeyboardUiState,
    current: String,
    open: MutableState<Boolean>,
    focused: Boolean,
    actions: ClipboardPanelActions,
    modifier: Modifier = Modifier,
    /** Combine's draft, for Combine's own ▾ (#612): its whole rules are kept, not the search's patterns. */
    combine: ClipCombineDraft? = null,
) {
    val kb = LocalKbTheme.current
    val shape = kb.cardShape()
    val description = stringResource(R.string.ime_clip_patterns_desc)
    val whole = state.settings.clipboard.regexWhole
    Box(modifier) {
        IconHint(description) {
            Box(
                modifier = Modifier
                    .heightIn(max = 36.dp)
                    .fillMaxHeight()
                    .width(22.dp)
                    .clip(shape)
                    .frostGlass(kb, shape, FrostSurface.CHIPS)
                    .background(if (whole) kb.toolCircleActive else kb.chip)
                    .chipBorder(kb, shape)
                    .focusRing(focused, shape)
                    .semantics {
                        role = Role.Button
                        contentDescription = description
                    }
                    .clickable { ClipMenuToggle.toggle(open) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Outlined.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = if (whole) kb.toolCircleActiveIcon else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (open.value && combine != null) {
            ClipCombineRulesMenu(
                saved = state.settings.clipboard.savedCombines,
                whole = whole,
                combine = combine,
                actions = actions,
                onDismiss = {
                    ClipMenuToggle.closed()
                    open.value = false
                },
            )
        } else if (open.value) {
            ClipPatternsMenu(
                saved = state.settings.clipboard.savedPatterns,
                whole = whole,
                current = current.trim(),
                actions = actions,
                onDismiss = {
                    ClipMenuToggle.closed()
                    open.value = false
                },
            )
        }
    }
}

/** [ClipPatternsButton]'s menu, in the hold popups' style. */
@Composable
private fun ClipPatternsMenu(
    saved: List<String>,
    whole: Boolean,
    current: String,
    actions: ClipboardPanelActions,
    onDismiss: () -> Unit,
) {
    val kb = LocalKbTheme.current
    ClipPopupRegistration(onDismiss)
    Popup(popupPositionProvider = rememberAboveAnchorPopup(flipBelow = true), onDismissRequest = onDismiss) {
        GlassPopupBackdrop(kb, FrostSurface.MENUS)
        Surface(
            shape = kb.menuShape(),
            color = kb.popupFill(FrostSurface.MENUS),
            border = kb.popupSurfaceBorder(),
            shadowElevation = elevationFor(kb.menuShapeKind, 6.dp),
            modifier = Modifier
                .onScreenSize()
                .padding(horizontal = 8.dp)
                .widthIn(min = 220.dp, max = ClipFullTextMaxWidth)
                .frostGlass(kb, kb.menuShape(), FrostSurface.MENUS),
        ) {
            Column(modifier = Modifier.padding(vertical = 6.dp)) {
                ClipRegexWholeRow(whole, actions.onRegexWhole)
                val canSave = current.isNotEmpty() && current !in saved
                TextButton(
                    onClick = { actions.onPatternSave(current) },
                    enabled = canSave,
                    modifier = Modifier.padding(horizontal = 4.dp),
                ) { Text(stringResource(R.string.ime_clip_pattern_save)) }
                if (saved.isEmpty()) {
                    Text(
                        stringResource(R.string.ime_clip_patterns_none),
                        fontSize = 12.sp,
                        color = kb.popupText.copy(alpha = 0.6f),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 220.dp)) {
                        items(saved, key = { it }) { pattern ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onDismiss()
                                        actions.onPatternUse(pattern)
                                    }
                                    .padding(start = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    pattern,
                                    fontSize = 13.sp,
                                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                    color = kb.popupText,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                ClipTextActionIcon(
                                    Icons.Outlined.Close,
                                    stringResource(R.string.ime_clip_pattern_remove_desc, pattern),
                                    kb.popupText.copy(alpha = 0.7f),
                                ) { actions.onPatternRemove(pattern) }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The ▾ menus' Match the whole clip switch (#612). */
@Composable
private fun ClipRegexWholeRow(whole: Boolean, onClick: () -> Unit) {
    val kb = LocalKbTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                role = Role.Switch
                selected = whole
            }
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.ime_clip_regex_whole), fontSize = 14.sp, color = kb.popupText)
            Text(
                stringResource(R.string.ime_clip_regex_whole_hint),
                fontSize = 11.sp,
                lineHeight = 14.sp,
                color = kb.popupText.copy(alpha = 0.6f),
            )
        }
        androidx.compose.material3.Switch(checked = whole, onCheckedChange = null)
    }
}

/** A joiner as the kept rules list shows it: a new line, a tab and a space drawn as signs. */
private fun visibleJoiner(joiner: String): String =
    joiner.replace("\n", "⏎").replace("\t", "⇥").replace(" ", "␣").ifEmpty { "∅" }

/**
 * Combine's own ▾ menu (#612): Match the whole clip, as beside the search,
 * then whole Combine rules rather than the search's patterns. Keep this
 * combination keeps every box of the rule on screen, and a kept one picked
 * puts all of them back.
 */
@Composable
private fun ClipCombineRulesMenu(
    saved: List<com.wasimaster.wmkeyboard.core.settings.ClipCombineRule>,
    whole: Boolean,
    combine: ClipCombineDraft,
    actions: ClipboardPanelActions,
    onDismiss: () -> Unit,
) {
    val kb = LocalKbTheme.current
    ClipPopupRegistration(onDismiss)
    val current = com.wasimaster.wmkeyboard.core.settings.ClipCombineRule(combine.joiner, combine.base, combine.append.trim(), combine.template)
    Popup(popupPositionProvider = rememberAboveAnchorPopup(flipBelow = true), onDismissRequest = onDismiss) {
        GlassPopupBackdrop(kb, FrostSurface.MENUS)
        Surface(
            shape = kb.menuShape(),
            color = kb.popupFill(FrostSurface.MENUS),
            border = kb.popupSurfaceBorder(),
            shadowElevation = elevationFor(kb.menuShapeKind, 6.dp),
            modifier = Modifier
                .onScreenSize()
                .padding(horizontal = 8.dp)
                .widthIn(min = 220.dp, max = ClipFullTextMaxWidth)
                .frostGlass(kb, kb.menuShape(), FrostSurface.MENUS),
        ) {
            Column(modifier = Modifier.padding(vertical = 6.dp)) {
                ClipRegexWholeRow(whole, actions.onRegexWhole)
                TextButton(
                    onClick = actions.onCombineKeep,
                    enabled = current !in saved,
                    modifier = Modifier.padding(horizontal = 4.dp),
                ) { Text(stringResource(R.string.ime_clip_combine_keep)) }
                if (saved.isEmpty()) {
                    Text(
                        stringResource(R.string.ime_clip_combine_kept_none),
                        fontSize = 12.sp,
                        color = kb.popupText.copy(alpha = 0.6f),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                } else {
                    val between = stringResource(R.string.ime_clip_combine_kept_between)
                    val front = stringResource(R.string.ime_clip_combine_kept_front)
                    val becomes = stringResource(R.string.ime_clip_combine_kept_template)
                    val wholeClips = stringResource(R.string.ime_clip_combine_kept_whole)
                    val remove = stringResource(R.string.ime_clip_combine_kept_remove_desc)
                    LazyColumn(modifier = Modifier.heightIn(max = 260.dp)) {
                        items(saved.size, key = { it }) { index ->
                            val rule = saved[index]
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onDismiss()
                                        actions.onCombineRuleUse(rule)
                                    }
                                    .padding(start = 14.dp, top = 2.dp, bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        rule.append.ifEmpty { wholeClips },
                                        fontSize = 13.sp,
                                        fontFamily = if (rule.append.isEmpty()) null else androidx.compose.ui.text.font.FontFamily.Monospace,
                                        color = kb.popupText,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val detail = buildList {
                                        add("$between ${visibleJoiner(rule.joiner)}")
                                        if (rule.base.isNotEmpty()) add("$front ${rule.base}")
                                        if (rule.template.isNotEmpty()) add("$becomes ${rule.template}")
                                    }.joinToString(" · ")
                                    Text(
                                        detail,
                                        fontSize = 11.sp,
                                        lineHeight = 14.sp,
                                        color = kb.popupText.copy(alpha = 0.6f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                ClipTextActionIcon(
                                    Icons.Outlined.Close,
                                    remove,
                                    kb.popupText.copy(alpha = 0.7f),
                                ) { actions.onCombineRuleRemove(rule) }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Puts a clipboard popup where Back closes it first (#612), for as long as it is up. */
@Composable
internal fun ClipPopupRegistration(onDismiss: () -> Unit) {
    val latest by rememberUpdatedState(onDismiss)
    val handle = remember { { latest() } }
    androidx.compose.runtime.DisposableEffect(handle) {
        ClipHoldPopups.shown(handle)
        onDispose { ClipHoldPopups.gone(handle) }
    }
}

/**
 * The folded fragments strip's way back (#612): the scissors it was captioned
 * with, and how many parts it holds.
 */
@Composable
private fun ClipFragmentsButton(
    count: Int,
    focused: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val kb = LocalKbTheme.current
    val shape = kb.cardShape()
    val description = pluralStringResource(R.plurals.ime_clip_entity_show_desc, count, count)
    IconHint(description, modifier) {
        Box(
            modifier = Modifier
                .heightIn(max = 36.dp)
                .fillMaxHeight()
                .aspectRatio(1f)
                .clip(shape)
                .frostGlass(kb, shape, FrostSurface.CHIPS)
                .background(kb.chip)
                .chipBorder(kb, shape)
                .focusRing(focused, shape)
                .clearAndSetSemantics {
                    role = Role.Button
                    contentDescription = description
                }
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Outlined.ContentCut,
                contentDescription = null,
                modifier = Modifier.size(17.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 2.dp, end = 2.dp)
                    .heightIn(min = 13.dp)
                    .widthIn(min = 13.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .padding(horizontal = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (count > 99) "99+" else count.toString(),
                    fontSize = 8.sp,
                    lineHeight = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}

/**
 * The clear button: a square in the view switch's style, in the error colour
 * while its question is up so the two read as one thing.
 */
@Composable
private fun ClipboardClearButton(
    asking: Boolean,
    focused: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val kb = LocalKbTheme.current
    val shape = kb.cardShape()
    val description = stringResource(R.string.ime_clipboard_clear_desc)
    IconHint(description, modifier) {
        Box(
            modifier = Modifier
                .heightIn(max = 36.dp)
                .fillMaxHeight()
                .aspectRatio(1f)
                .clip(shape)
                .frostGlass(kb, shape, FrostSurface.CHIPS)
                .background(if (asking) MaterialTheme.colorScheme.errorContainer else kb.chip)
                .chipBorder(kb, shape)
                .focusRing(focused, shape)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Outlined.DeleteSweep,
                contentDescription = description,
                modifier = Modifier.size(18.dp),
                tint = if (asking) MaterialTheme.colorScheme.onErrorContainer
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * The + beside the search (#1900): a new clip, typed or pasted into the
 * editor, saved pinned so it stays. A square like the bin beside it.
 */
@Composable
private fun ClipboardAddButton(
    focused: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val kb = LocalKbTheme.current
    val shape = kb.cardShape()
    val description = stringResource(R.string.ime_clipboard_add_desc)
    IconHint(description, modifier) {
        Box(
            modifier = Modifier
                .heightIn(max = 36.dp)
                .fillMaxHeight()
                .aspectRatio(1f)
                .clip(shape)
                .frostGlass(kb, shape, FrostSurface.CHIPS)
                .background(kb.chip)
                .chipBorder(kb, shape)
                .focusRing(focused, shape)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Outlined.Add,
                contentDescription = description,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The fragments strip — codes, numbers, links — or an empty cell when there are none. */
@Composable
private fun ClipboardEntitiesField(
    state: KeyboardUiState,
    session: ClipboardPanelSession,
    callbacks: ClipboardFieldCallbacks,
) {
    val entities = session.entities
    PanelFocusTarget(
        panel = PanelMode.CLIPBOARD,
        region = FocusRegion.CHIPS,
        count = entities.size,
        columns = entities.size.coerceAtLeast(1),
        onActivate = { index -> entities.getOrNull(index)?.let(callbacks.onEntity) },
    )
    val reminders = session.reminders
    if (entities.isEmpty() && reminders.isEmpty()) return
    Row(modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(0.dp)), verticalAlignment = Alignment.CenterVertically) {
        if (reminders.isNotEmpty()) {
            ClipReminderChips(reminders, callbacks.actions.onRemind, Modifier.then(if (entities.isEmpty()) Modifier.weight(1f) else Modifier))
        }
        if (entities.isNotEmpty()) {
            Box(Modifier.weight(1f)) {
                ClipEntityStrip(
                    entities = entities,
                    focused = state.focusedIndex(FocusRegion.CHIPS),
                    onPaste = callbacks.onEntity,
                    onHide = { callbacks.actions.onEntityStripHidden(true) },
                )
            }
        }
    }
}

/**
 * "Remind me" chips for the deadlines and birthdays in pinned clips (#1293),
 * ahead of the fragment chips: a tap opens the calendar on the event, filled
 * in. Solid rather than dashed, since they are not parts to paste.
 */
@Composable
private fun ClipReminderChips(
    reminders: List<com.wasimaster.wmkeyboard.core.notes.assist.NoteReminder>,
    onRemind: (com.wasimaster.wmkeyboard.core.notes.assist.NoteReminder) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()).padding(start = 8.dp, end = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (reminder in reminders) {
            var flags = android.text.format.DateUtils.FORMAT_SHOW_DATE or android.text.format.DateUtils.FORMAT_ABBREV_MONTH
            if (!reminder.allDay) flags = flags or android.text.format.DateUtils.FORMAT_SHOW_TIME
            val whenText = android.text.format.DateUtils.formatDateTime(context, reminder.startMillis, flags)
            ToolPanelChip(
                stringResource(R.string.ime_notes_assist_remind_chip, reminder.title.take(CLIP_REMINDER_TITLE), whenText),
                selected = true,
            ) { onRemind(reminder) }
        }
    }
}

/** Reminders the clipboard offers at once, and how much of each one's line its chip shows. */
private const val CLIP_REMINDERS_MAX = 3
private const val CLIP_REMINDER_TITLE = 28

/**
 * The history, with the Undo bar over its bottom edge after a delete. The bar
 * sits on the history rather than in a cell of its own so it is there however
 * the panel layout is arranged, and in the search panel too, and it outlives
 * the last clip: deleting that one is when the empty placeholder shows.
 */
@Composable
private fun ClipboardListField(
    state: KeyboardUiState,
    session: ClipboardPanelSession,
    callbacks: ClipboardFieldCallbacks,
    /** Drawn by the search page, whose grid keeps its own scroll (#612). */
    searchPage: Boolean = false,
) {
    val selection = session.selection.value
    val reordering = session.reordering.value
    // The panel's header holds the tabs' switch (#1929); the floating box has no header.
    val tabsInHeader = LocalClipHeaderTabs.current
    // Published at zero with the tabs off, for the reason the search pill is.
    PanelFocusTarget(
        panel = PanelMode.CLIPBOARD,
        region = FocusRegion.CATEGORIES,
        count = if (session.tabbed && !tabsInHeader && selection == null && !reordering) ClipTab.entries.size else 0,
        columns = ClipTab.entries.size,
        onActivate = { index -> ClipTab.entries.getOrNull(index)?.let { session.tab.value = it } },
    )
    // Every tap, pin and delete in the history passes through here: a pinned
    // clip's delete asks first wherever it came from (#636), a tap picks
    // rather than pastes while clips are being picked (#612), and a pin that
    // sends a clip to the other tab says so (#612).
    val confirmPinned = session.confirmPinned
    val tabbed = session.tabbed
    val guarded = remember(callbacks, confirmPinned, tabbed) {
        ClipboardFieldCallbacks(
            onItem = { item ->
                val picked = session.selection.value
                if (picked == null) {
                    callbacks.onItem(item)
                } else if (!item.isNote) {
                    // A note is not a clip to pick (#612).
                    session.selection.value = if (item.id in picked) picked - item.id else picked + item.id
                }
            },
            onSticker = callbacks.onSticker,
            onPin = { item ->
                callbacks.onPin(item)
                if (tabbed) session.pinNotice.value = item.copy(pinned = !item.pinned)
            },
            onDelete = { item ->
                if (confirmPinned && item.pinned) {
                    session.clearAsking.value = false
                    session.deleteAsking.value = item
                } else {
                    callbacks.onDelete(item)
                }
            },
            onSearchToggle = callbacks.onSearchToggle,
            onEntity = callbacks.onEntity,
            actions = callbacks.actions,
        )
    }
    val deleteAsked = session.deleteAsking.value
    // Ask AI on the picked clips (#1929): their text, joined as Share joins
    // it, to the AI chat, while the AI tool is usable.
    val askAiTools = LocalSelectionTools.current
    val askAiLabel = stringResource(R.string.ime_ask_ai_label_clips)
    val askAiPicked: (List<Long>) -> Unit = { picked ->
        val byId = state.clipboardItems.associateBy { it.id }
        val text = picked.mapNotNull { id -> byId[id]?.takeIf { it.kind.isTextual && !it.sensitive }?.text }
            .filter { it.isNotBlank() }
            .joinToString("\n\n")
        if (text.isNotEmpty()) askAiTools.onAiChat(AiChatAction.AskAbout(text, askAiLabel, fromSelection = false))
    }
    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            when {
                reordering -> ClipReorderBar(onDone = { session.reordering.value = false })
                selection != null -> ClipSelectionBar(
                    picked = selection,
                    items = state.clipboardItems,
                    onAskAi = askAiPicked.takeIf { askAiTools.askAi }?.let { ask ->
                        {
                            session.selection.value = null
                            ask(selection)
                        }
                    },
                    onCancel = { session.selection.value = null },
                    onSelectAll = {
                        val shown = session.shownItems.filterNot { it.isNote }.map { it.id }
                        session.selection.value = if (selection.containsAll(shown)) {
                            emptyList()
                        } else {
                            selection + (shown - selection.toSet())
                        }
                    },
                    onCombine = {
                        session.selection.value = null
                        callbacks.actions.onCombine(selection)
                    },
                    onDelete = {
                        session.selection.value = null
                        callbacks.actions.onDeleteMany(selection)
                    },
                    onShare = {
                        session.selection.value = null
                        callbacks.actions.onShareMany(selection)
                    },
                    // Only where the field takes pictures at all (#1494): in
                    // any other the insert could only end at the clipboard.
                    onInsertImages = if (state.acceptsRichMedia) {
                        {
                            session.selection.value = null
                            callbacks.actions.onInsertImages(selection)
                        }
                    } else null,
                    onInsertPicked = {
                        session.selection.value = null
                        callbacks.actions.onInsertPicked(selection)
                    },
                    onTidy = if (session.tidy) {
                        {
                            session.selection.value = null
                            callbacks.actions.onTidy(selection)
                        }
                    } else null,
                    onZawgyi = {
                        session.selection.value = null
                        callbacks.actions.onZawgyi(selection)
                    },
                    // Move to clipboard (#1542), once there is a second clipboard.
                    moveTargets = session.shelfChoices,
                    onMoveTo = { id ->
                        session.selection.value = null
                        callbacks.actions.onMoveToShelf(selection, id)
                    },
                )
                // Unless the switch in the header stands in for them (#1929).
                session.tabbed && !tabsInHeader -> Box(
                    modifier = Modifier.swipeTabs(session.tab.value.ordinal, ClipTab.entries.size) {
                        session.tab.value = ClipTab.entries[it]
                    },
                ) {
                    ClipTabRow(
                        selected = session.tab.value,
                        unpinned = session.unpinnedCount,
                        pinned = session.pinnedCount,
                        focused = state.focusedIndex(FocusRegion.CATEGORIES),
                        onSelect = { session.tab.value = it },
                    )
                }
            }
            // The way into the shared board (#1201), only once a place is picked for it.
            var boardShown = false
            if (!reordering && selection == null && !searchPage) {
                val board = callbacks.actions.board
                val boardUi by board.state.collectAsState()
                boardShown = boardUi.configured
                ClipBoardEntryRow(boardUi, board.onAction)
                state.clipLeftOut?.let { left ->
                    ClipLeftOutRow(left, callbacks.actions.onLeftOutKeep, callbacks.actions.onLeftOutDismiss)
                }
            }
            if (!reordering && selection == null) {
                if (session.inFolder) {
                    ClipFolderHeader(session.active.singleTag.orEmpty(), onBack = {
                        session.filters.value = session.active.withOnlyTag(null)
                    })
                } else if (session.folders.isNotEmpty()) {
                    ClipFolderRow(session.folders, onOpen = {
                        session.filters.value = session.active.withOnlyTag(it.name)
                    })
                }
            }
            val filtersShown = !reordering && (session.filtersOpen || session.filtered)
            if (filtersShown) ClipFilterRow(session, state.settings.clipboard.filterOrder, callbacks.actions)
            // These rows keep a gap under them. The history's own scrolls away,
            // so clips ran up against the chips (#1656). The tabs and the
            // search's header end in one already.
            val foldersShown = !reordering && selection == null && (session.inFolder || session.folders.isNotEmpty())
            val gapAbove = if (filtersShown || foldersShown || boardShown) PanelMetrics.RowGap else 0.dp
            // A clip's own swipe (delete, pin) wins on the clip; elsewhere a
            // sideways swipe changes the tab. Not while the clips swipe too
            // (#612): a finger that slipped into the gap between two clips
            // changed the tab instead of deleting, and the tabs themselves
            // still take the swipe.
            val tabs = ClipTab.entries
            val clipsSwipe = state.settings.clipboard.swipeToDelete || state.settings.clipboard.swipePin != ClipSwipePin.OFF
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .swipeTabs(
                        session.tab.value.ordinal,
                        tabs.size,
                        enabled = session.tabbed && selection == null && !reordering && !clipsSwipe,
                    ) { session.tab.value = tabs[it] }
                    .padding(top = gapAbove),
            ) {
                if (reordering) {
                    ClipReorderList(state, session, callbacks.actions.onPlace)
                } else {
                    ClipboardHistory(state, session, guarded, searchPage, gapAbove)
                }
            }
        }
        val clearCount = session.unpinnedCount
        ClipClearQuestion(
            text = when {
                deleteAsked != null -> stringResource(R.string.ime_clip_delete_pinned_question)
                // Not over the search's few rows: the bin that asked is not drawn there.
                session.confirmingClear && !state.clipboardSearchActive ->
                    pluralStringResource(R.plurals.ime_clip_clear_question, clearCount, clearCount)
                else -> null
            },
            reduceMotion = state.settings.reduceMotion,
            onCancel = {
                session.clearAsking.value = false
                session.deleteAsking.value = null
            },
            onDelete = {
                if (deleteAsked != null) {
                    session.deleteAsking.value = null
                    callbacks.onDelete(deleteAsked)
                } else {
                    session.clearAsking.value = false
                    callbacks.actions.onClearUnpinned()
                }
            },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(horizontal = 10.dp, vertical = 8.dp),
        )
        // Not over the Undo bar or the pin's notice, nor while reordering. While
        // picking, only the ↑ (#612): a walk would leave the clips being picked.
        if (!reordering) {
            ClipHistoryFloaters(
                state = state,
                session = session,
                callbacks = guarded,
                grid = if (searchPage) session.searchGridState else session.gridState,
                hidden = state.clipboardUndo != null || session.pinNotice.value != null,
                walk = selection == null,
                // The search's few rows are scrolled past sooner (#612).
                topAfter = if (searchPage) ClipJumpTopAfterSearch else ClipJumpTopAfter,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            )
        }
        ClipPinNotice(
            notice = session.pinNotice,
            reduceMotion = state.settings.reduceMotion,
            onUndo = { item -> callbacks.onPin(item) },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 10.dp, vertical = 8.dp),
        )
        ClipUndoBar(
            undo = state.clipboardUndo,
            reduceMotion = state.settings.reduceMotion,
            onUndo = callbacks.actions.onUndoDelete,
            onDismiss = callbacks.actions.onUndoDismiss,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 10.dp, vertical = 8.dp),
        )
    }
}

/**
 * "Pinned · Undo" for a clip a pin sent to the other tab (#612). Without it a
 * swipe that pinned a clip looked exactly like one that deleted it: the clip
 * left the tab either way. Up for a few seconds, the way the Undo bar is.
 */
@Composable
private fun ClipPinNotice(
    notice: MutableState<ClipItem?>,
    reduceMotion: Boolean,
    onUndo: (ClipItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shown = notice.value
    var lastPinned by remember { mutableStateOf(true) }
    if (shown != null) lastPinned = shown.pinned
    LaunchedEffect(shown) {
        if (shown != null) {
            delay(ClipPinNoticeMs)
            if (notice.value === shown) notice.value = null
        }
    }
    PanelUndoBar(
        text = stringResource(if (lastPinned) R.string.ime_clip_pinned_notice else R.string.ime_clip_unpinned_notice),
        visible = shown != null,
        key = shown,
        reduceMotion = reduceMotion,
        onUndo = {
            val item = notice.value ?: return@PanelUndoBar
            notice.value = null
            onUndo(item)
        },
        onDismiss = { notice.value = null },
        modifier = modifier,
    )
}

/** How long [ClipPinNotice] stays up. */
private const val ClipPinNoticeMs = 4_000L

/**
 * The bar over the history while clips are being picked (#612): how many,
 * Combine (two or more text clips) and Delete, and a ✕ that stops picking.
 */
@Composable
private fun ClipSelectionBar(
    picked: List<Long>,
    items: List<ClipItem>,
    onCancel: () -> Unit,
    /** Every clip on show picked, in the order they stand after what is already picked; or, with all of them picked, none. */
    onSelectAll: () -> Unit,
    onCombine: () -> Unit,
    onDelete: () -> Unit,
    /** Hands the picked text clips and pictures to another app through the share sheet in one go (#1494). */
    onShare: (() -> Unit)? = null,
    /** Puts the picked pictures into the field one after another (#1494); null where the field takes none. */
    onInsertImages: (() -> Unit)? = null,
    /** Pastes the picked text clips into the field as one, then the pictures where it takes them. */
    onInsertPicked: () -> Unit = {},
    /** Runs the copy rules over the picked clips (#612); none without rules. */
    onTidy: (() -> Unit)? = null,
    /** Converts the picked clips between Zawgyi and Unicode; shown while one holds Burmese. */
    onZawgyi: (() -> Unit)? = null,
    /** Every clipboard as (id, name) (#1542); the Move to button is there while it is not empty. */
    moveTargets: List<Pair<String, String>> = emptyList(),
    /** The picked clips into the clipboard with this id. */
    onMoveTo: (String) -> Unit = {},
    /** The picked text clips to the AI chat (#1929); null while the AI tool is off. */
    onAskAi: (() -> Unit)? = null,
) {
    val kb = LocalKbTheme.current
    var moveMenu by remember { mutableStateOf(false) }
    val textual = remember(picked, items) {
        val byId = items.associateBy { it.id }
        picked.count { byId[it]?.kind?.isTextual == true }
    }
    val burmese = remember(picked, items) {
        val byId = items.associateBy { it.id }
        picked.any { id -> byId[id]?.takeIf { it.kind.isTextual && !it.sensitive }?.let { Zawgyi.hasMyanmar(it.text) } == true }
    }
    // What Share and Insert can send (#1494): text that is not marked
    // sensitive, and pictures.
    val shareable = remember(picked, items) {
        val byId = items.associateBy { it.id }
        picked.count { id -> byId[id]?.let { !it.sensitive && (it.kind.isTextual || it.kind == ClipKind.IMAGE) } == true }
    }
    val pictures = remember(picked, items) {
        val byId = items.associateBy { it.id }
        picked.count { id -> byId[id]?.let { !it.sensitive && it.kind == ClipKind.IMAGE } == true }
    }
    // What Ask AI can send (#1929): text that is not marked sensitive.
    val asked = remember(picked, items) {
        val byId = items.associateBy { it.id }
        picked.count { id -> byId[id]?.let { !it.sensitive && it.kind.isTextual && it.text.isNotBlank() } == true }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(ClipTabHeight + 10.dp)
            .padding(start = 2.dp, end = 6.dp, top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val cancel = stringResource(R.string.ime_clip_select_cancel_desc)
        IconHint(cancel) {
            IconButton(onClick = onCancel, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Outlined.Close,
                    contentDescription = cancel,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            pluralStringResource(R.plurals.ime_clip_selected_count, picked.size, picked.size),
            fontSize = 13.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        val selectAll = stringResource(R.string.ime_clip_select_all_desc)
        IconHint(selectAll) {
            IconButton(onClick = onSelectAll, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Outlined.SelectAll,
                    contentDescription = selectAll,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        // The icon buttons sit together after Select all (#612), so Combine
        // and Delete, the words, stay side by side at the end, where the thumb
        // learned them. Share between them took a press meant for Delete.
        if (moveTargets.isNotEmpty()) {
            val move = stringResource(R.string.ime_clip_move_to_clipboard)
            Box {
                IconHint(move) {
                    IconButton(onClick = { moveMenu = true }, enabled = picked.isNotEmpty(), modifier = Modifier.size(36.dp)) {
                        Icon(
                            Icons.Outlined.Inventory2,
                            contentDescription = move,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (moveMenu) {
                    ClipShelfMenu(
                        choices = moveTargets,
                        current = null,
                        counts = emptyMap(),
                        onPick = { id ->
                            moveMenu = false
                            onMoveTo(id)
                        },
                        onManage = null,
                        onDismiss = { moveMenu = false },
                        title = move,
                    )
                }
            }
        }
        val insertPicked = when {
            textual >= 1 -> onInsertPicked
            pictures >= 1 -> onInsertImages
            else -> null
        }
        if (insertPicked != null) {
            val insert = stringResource(if (textual >= 1) R.string.ime_clip_insert_picked_desc else R.string.ime_clip_insert_pictures_desc)
            IconHint(insert) {
                IconButton(onClick = insertPicked, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Outlined.ContentPaste,
                        contentDescription = insert,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (onShare != null) {
            val share = stringResource(R.string.ime_clip_share_desc)
            IconHint(
                share,
                disabledReason = DisabledReason(stringResource(R.string.ime_disabled_clip_share)).takeIf { shareable < 1 },
            ) {
                IconButton(onClick = onShare, enabled = shareable >= 1, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Outlined.Share,
                        contentDescription = share,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (onAskAi != null) {
            val ask = stringResource(R.string.ime_selection_ask_ai)
            IconHint(
                ask,
                disabledReason = DisabledReason(stringResource(R.string.ime_disabled_clip_ask_ai)).takeIf { asked < 1 },
            ) {
                IconButton(onClick = onAskAi, enabled = asked >= 1, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Outlined.AutoAwesome,
                        contentDescription = ask,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        // A greyed-out button says on a hold what it is waiting for: image
        // clips count towards the selection, not towards these two.
        if (onTidy != null) {
            IconHint(
                null,
                disabledReason = DisabledReason(stringResource(R.string.ime_disabled_clip_tidy)).takeIf { textual < 1 },
            ) {
                TextButton(onClick = onTidy, enabled = textual >= 1) {
                    Text(stringResource(R.string.ime_clip_tidy))
                }
            }
        }
        if (onZawgyi != null && burmese) {
            TextButton(onClick = onZawgyi) {
                Text(stringResource(R.string.ime_clip_zawgyi))
            }
        }
        IconHint(
            null,
            disabledReason = DisabledReason(stringResource(R.string.ime_disabled_clip_combine)).takeIf { textual < 2 },
        ) {
            TextButton(onClick = onCombine, enabled = textual >= 2) {
                Text(stringResource(R.string.ime_clip_combine))
            }
        }
        TextButton(onClick = onDelete, enabled = picked.isNotEmpty()) {
            Text(
                stringResource(CommonR.string.common_delete),
                color = if (picked.isNotEmpty()) MaterialTheme.colorScheme.error else kb.popupText.copy(alpha = 0.4f),
            )
        }
    }
}

/**
 * The folders over the pinned clips (#768): one chip per tag, with a folder
 * glyph and how many clips it holds. A press opens it, which is the tag filter
 * set to that tag.
 */
@Composable
private fun ClipFolderRow(folders: List<ClipFolder>, onOpen: (ClipFolder) -> Unit) {
    val kb = LocalKbTheme.current
    val shape = kb.chipShape()
    androidx.compose.foundation.lazy.LazyRow(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp),
        contentPadding = PaddingValues(horizontal = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(folders, key = { "folder-${it.name.lowercase()}" }) { folder ->
            val description = pluralStringResource(R.plurals.ime_clip_folder_open_desc, folder.count, folder.name, folder.count)
            Row(
                modifier = Modifier
                    .height(32.dp)
                    .clip(shape)
                    .frostGlass(kb, shape, FrostSurface.CHIPS)
                    .background(kb.chip)
                    .chipBorder(kb, shape)
                    .clearAndSetSemantics {
                        role = Role.Button
                        contentDescription = description
                    }
                    .clickable { onOpen(folder) }
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Folder, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(6.dp))
                Text(folder.name, fontSize = 12.sp, lineHeight = 14.sp, maxLines = 1, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.width(6.dp))
                Text(
                    folder.count.toString(),
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    maxLines = 1,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** An open folder of pinned clips (#768): a back button and the folder's name. */
@Composable
private fun ClipFolderHeader(name: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 2.dp, end = 8.dp, top = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val back = stringResource(R.string.ime_clip_folder_back_desc)
        IconHint(back) {
            IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = back,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Icon(Icons.Outlined.Folder, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(6.dp))
        Text(
            name,
            fontSize = 13.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * The filter row (#612): newest or oldest first, then which clips. Opened by
 * the filter button in the search pill, and kept up while anything in it is
 * set, so a filtered history always says why it is short. The user's tags have
 * a row of their own under it, since either can be changed without the other
 * and sharing one row meant scrolling past the kinds to reach a tag (#1084).
 *
 * A tap sets a chip alone in its row; a press and hold adds it to what is set
 * (#1187); a tap on one that is set turns it to Not, and another lets it go.
 * See [ClipFilters]. While anything is set, a Clear chip with how many sits at
 * the end of the kind row, outside its scroll, so a combination is never out
 * of sight and is one press from gone. It takes the row's end rather than its
 * start so the chips do not move under the finger while they are being picked.
 */
@Composable
private fun ClipFilterRow(session: ClipboardPanelSession, filterOrder: List<String>, actions: ClipboardPanelActions) {
    val active = session.active
    val addLabel = stringResource(R.string.ime_clip_filter_add_desc)
    val feedback = LocalKeyPressFeedback.current
    val filters = remember(filterOrder) { clipFilterOrder(filterOrder) }
    val offered = filters.filter { it != ClipFilter.NOTES || session.notesOffered }.map { it.name }
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Held and moved, a chip takes a new place here as a tag does (#612).
        DragTagRow(
            tags = offered,
            onMove = { moved -> actions.onFilterOrder(moved + filters.map { it.name }.filter { it !in moved }) },
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 6.dp),
            onTap = { name -> session.filters.value = session.active.tapped(ClipFilter.valueOf(name)) },
            onHold = { name ->
                feedback()
                session.filters.value = session.active.held(ClipFilter.valueOf(name))
            },
            leading = {
                ClipFilterChip(
                    label = stringResource(if (session.oldest.value) R.string.ime_clip_order_oldest else R.string.ime_clip_order_newest),
                    selected = session.oldest.value,
                    icon = Icons.Outlined.SwapVert,
                ) { session.oldest.value = !session.oldest.value }
            },
        ) { key, lifted ->
            val filter = ClipFilter.valueOf(key)
            val chip = active.stateOf(filter)
            val name = stringResource(filter.labelRes)
            ClipFilterChip(
                label = if (chip == ClipChipState.NOT) stringResource(R.string.ime_clip_filter_without, name) else name,
                selected = chip != ClipChipState.OFF || lifted,
                icon = if (chip == ClipChipState.NOT) Icons.Outlined.Block else null,
                onLongClickLabel = addLabel.takeIf { filter != ClipFilter.ALL },
                gestures = false,
            ) { session.filters.value = active.tapped(filter) }
        }
        if (!active.isEmpty) {
            val count = active.count
            ClipFilterChip(
                label = count.toString(),
                selected = false,
                icon = Icons.Outlined.Close,
                description = pluralStringResource(R.plurals.ime_clip_filter_clear_desc, count, count),
                modifier = Modifier.padding(end = 6.dp),
            ) { session.filters.value = ClipFilters() }
        }
    }
    // A search for `#chi` keeps the tags with `chi` in them (#612), the ones
    // starting with it first, so one among many is found without scrolling.
    val tagQuery = clipTagQuery(session.query, session.regex)
    val shownTags = remember(session.tags, tagQuery) {
        if (tagQuery == null) {
            session.tags
        } else {
            session.tags.filter { tagQuery in it.lowercase() }.sortedBy { if (it.lowercase().startsWith(tagQuery)) 0 else 1 }
        }
    }
    if (shownTags.isEmpty()) return
    // The user's tags (#612). A press shows only the clips with the tag, a
    // second shows only the ones without it (#1093), a third lets go. Held,
    // a tag joins the ones set: any of them will do (#1187). Held and moved,
    // it goes to a new place in the row, and keeps it (#612).
    DragTagRow(
        tags = shownTags,
        // Among the ones shown; the rest keep their order after them.
        onMove = { moved ->
            actions.onTagOrder(if (tagQuery == null) moved else moved + session.tags.filter { tag -> moved.none { it.equals(tag, ignoreCase = true) } })
        },
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        contentPadding = PaddingValues(horizontal = 6.dp),
        onTap = { tag -> session.filters.value = session.active.tappedTag(tag) },
        onHold = { tag ->
            feedback()
            session.filters.value = session.active.heldTag(tag)
        },
    ) { tag, lifted ->
        val chip = active.stateOfTag(tag)
        ClipFilterChip(
            label = if (chip == ClipChipState.NOT) stringResource(R.string.ime_clip_filter_without_tag, tag) else "#$tag",
            selected = chip != ClipChipState.OFF || lifted,
            icon = if (chip == ClipChipState.NOT) Icons.Outlined.Block else Icons.Outlined.Sell,
            onLongClickLabel = addLabel,
            gestures = false,
        ) { session.filters.value = active.tappedTag(tag) }
    }
}

/**
 * One chip of [ClipFilterRow], in the tabs' style. [onLongClick], when given,
 * is a press and hold (#1187), with a tick of key feedback so the hold is felt
 * landing; [description] replaces what a screen reader says for [label].
 */
@Composable
private fun ClipFilterChip(
    label: String,
    selected: Boolean,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier,
    description: String? = null,
    onLongClickLabel: String? = null,
    onLongClick: (() -> Unit)? = null,
    /** False where a [DragTagRow] around the chip takes its touches; [onClick] is then only for TalkBack. */
    gestures: Boolean = true,
    onClick: () -> Unit,
) {
    val kb = LocalKbTheme.current
    val shape = kb.chipShape()
    val color = if (selected) kb.toolCircleActiveIcon else MaterialTheme.colorScheme.onSurfaceVariant
    val feedback = LocalKeyPressFeedback.current
    Row(
        modifier = modifier
            .height(28.dp)
            .clip(shape)
            .frostGlass(kb, shape, FrostSurface.CHIPS)
            .background(if (selected) kb.toolCircleActive else kb.chip)
            .chipBorder(kb, shape)
            .then(
                // A description stands in for the label: the Clear chip's bare count says nothing alone.
                if (description != null) {
                    Modifier.clearAndSetSemantics {
                        role = Role.Button
                        contentDescription = description
                    }
                } else {
                    Modifier.semantics {
                        role = Role.Tab
                        this.selected = selected
                    }
                },
            )
            .then(
                if (!gestures) {
                    val click = onClick
                    Modifier.semantics { this.onClick(label = null) { click(); true } }
                } else if (onLongClick != null) {
                    Modifier.combinedClickable(
                        onLongClickLabel = onLongClickLabel,
                        onLongClick = {
                            feedback()
                            onLongClick()
                        },
                        onClick = onClick,
                    )
                } else {
                    Modifier.clickable(onClick = onClick)
                },
            )
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp), tint = color)
            Spacer(Modifier.width(4.dp))
        }
        Text(label, fontSize = 12.sp, lineHeight = 14.sp, maxLines = 1, color = color)
    }
}

/** A filter's caption. */
private val ClipFilter.labelRes: Int
    get() = when (this) {
        ClipFilter.ALL -> R.string.ime_clip_filter_all
        ClipFilter.PINNED -> R.string.ime_clipboard_tab_pinned
        ClipFilter.UNPINNED -> R.string.ime_clipboard_tab_unpinned
        ClipFilter.TEXT -> R.string.ime_clip_type_text
        ClipFilter.LINKS -> R.string.ime_clip_extract_links
        ClipFilter.IMAGES -> R.string.ime_clip_filter_images
        ClipFilter.FILES -> R.string.ime_clip_filter_files
        ClipFilter.NOTES -> R.string.ime_clip_filter_notes
        ClipFilter.DUPLICATES -> R.string.ime_clip_filter_duplicates
    }

/**
 * The tabs' switch is in the full-screen panel's header (#1929), in place of
 * [ClipTabRow]. Not with full screen off, where there is no header to hold it.
 */
internal fun clipTabsInHeader(state: KeyboardUiState): Boolean =
    state.settings.clipboard.fullBleed && ClipHeaderItem.TABS in state.settings.clipboard.headerItems

/**
 * True under a header that draws the tabs' switch ([clipTabsInHeader]), so
 * the history leaves out [ClipTabRow]. Provided by the panel's history page
 * only: the floating clipboard has no header, and keeps its tabs.
 */
internal val LocalClipHeaderTabs = androidx.compose.runtime.staticCompositionLocalOf { false }

/**
 * The Unpinned and Pinned tabs over the history (#371), each with its count,
 * so a pin moving a clip across is visible as a number changing.
 */
@Composable
private fun ClipTabRow(
    selected: ClipTab,
    unpinned: Int,
    pinned: Int,
    focused: Int?,
    onSelect: (ClipTab) -> Unit,
) {
    val kb = LocalKbTheme.current
    val shape = kb.cardShape()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // A margin under the tabs as well: without it a card scrolled up
            // under the row ran straight into the buttons (#414).
            .padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        for ((index, tab) in ClipTab.entries.withIndex()) {
            val on = tab == selected
            val color = if (on) kb.toolCircleActiveIcon else MaterialTheme.colorScheme.onSurfaceVariant
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(ClipTabHeight)
                    .clip(shape)
                    .frostGlass(kb, shape, FrostSurface.CHIPS)
                    .background(if (on) kb.toolCircleActive else kb.chip)
                    .chipBorder(kb, shape)
                    .focusRing(focused == index, shape)
                    .semantics {
                        role = Role.Tab
                        this.selected = on
                    }
                    .clickable { onSelect(tab) }
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    if (tab == ClipTab.PINNED) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = color,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    stringResource(
                        if (tab == ClipTab.PINNED) R.string.ime_clipboard_tab_pinned else R.string.ime_clipboard_tab_unpinned,
                    ),
                    fontSize = 12.sp,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = color,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    (if (tab == ClipTab.PINNED) pinned else unpinned).toString(),
                    fontSize = 11.sp,
                    maxLines = 1,
                    color = color.copy(alpha = 0.75f),
                )
            }
        }
    }
}

/**
 * A delete's question, in the Undo bar's popup style, over the top of the
 * history: the clear button's (#371), where the bin that asked it is, or a
 * pinned clip's (#636). [text] is the question, or null while nothing is
 * being asked.
 */
@Composable
private fun ClipClearQuestion(
    text: String?,
    reduceMotion: Boolean,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // The last question, kept while it slides away so it does not blank out.
    var lastText by remember { mutableStateOf("") }
    if (text != null) lastText = text
    AnimatedVisibility(
        visible = text != null,
        modifier = modifier,
        enter = if (reduceMotion) fadeIn(tween(0)) else slideInVertically(tween(180)) { -it } + fadeIn(tween(180)),
        exit = if (reduceMotion) fadeOut(tween(0)) else slideOutVertically(tween(160)) { -it } + fadeOut(tween(160)),
    ) {
        val kb = LocalKbTheme.current
        Surface(
            shape = kb.menuShape(),
            color = kb.popupFill(FrostSurface.MENUS, onPane = false),
            border = kb.popupSurfaceBorder(),
            shadowElevation = elevationFor(kb.menuShapeKind, 6.dp),
            modifier = Modifier
                .widthIn(max = 420.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            Column(modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 10.dp)) {
                Text(
                    lastText,
                    fontSize = 13.sp,
                    color = kb.popupText,
                    modifier = Modifier.padding(end = 10.dp),
                )
                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onCancel) { Text(stringResource(CommonR.string.common_cancel)) }
                    TextButton(onClick = onDelete) {
                        Text(
                            stringResource(CommonR.string.common_delete),
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
}

/**
 * "The last copy wasn't saved", with Keep it, over the history (#2027): why a
 * copy just made is not the first clip. In the panel's flow rather than over
 * the clips, since it stays until the next copy or its ✕.
 */
@Composable
private fun ClipLeftOutRow(left: ClipLeftOut, onKeep: () -> Unit, onDismiss: () -> Unit) {
    val kb = LocalKbTheme.current
    val shape = kb.cardShape()
    val dismiss = stringResource(R.string.ime_clip_undo_dismiss)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 2.dp)
            .clip(shape)
            .frostGlass(kb, shape, FrostSurface.CARDS)
            .background(kb.chip)
            .chipBorder(kb, shape)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(start = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(if (left.byApp) R.string.ime_clip_left_out_app else R.string.ime_clip_left_out),
            fontSize = 12.sp,
            lineHeight = 15.sp,
            color = kb.suggestionText,
            modifier = Modifier.weight(1f).padding(vertical = 6.dp),
        )
        TextButton(onClick = onKeep) {
            Text(stringResource(R.string.ime_clip_left_out_keep), fontWeight = FontWeight.SemiBold)
        }
        IconHint(dismiss) {
            IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Outlined.Close, contentDescription = dismiss, modifier = Modifier.size(16.dp), tint = kb.secondaryText)
            }
        }
    }
}

/**
 * "Clip deleted · Undo", in the keyboard's popup style: [PanelUndoBar] with
 * the clipboard's words on it.
 */
@Composable
private fun ClipUndoBar(
    undo: ClipUndo?,
    reduceMotion: Boolean,
    onUndo: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var lastCount by remember { mutableIntStateOf(1) }
    if (undo != null) lastCount = undo.items.size
    PanelUndoBar(
        text = pluralStringResource(R.plurals.ime_clip_deleted, lastCount, lastCount),
        visible = undo != null,
        key = undo,
        reduceMotion = reduceMotion,
        onUndo = onUndo,
        onDismiss = onDismiss,
        modifier = modifier,
    )
}

/**
 * "Something happened · Undo", in the keyboard's popup style. A snackbar in
 * all but name: Compose's own needs a Scaffold, and a keyboard panel has none.
 * The clipboard's delete and the Notes panel's trash and archive (#560) draw it.
 *
 * [text] should be what the caller last had to say even once [visible] has
 * gone false, so the bar does not blank out under its exit animation; [key]
 * changing restarts the swipe gesture for a fresh offer.
 */
@Composable
internal fun PanelUndoBar(
    text: String,
    visible: Boolean,
    key: Any?,
    reduceMotion: Boolean,
    onUndo: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // The offer last shown, kept while it slides away, so the swipe below
    // starts afresh for each new offer but not for its own exit animation.
    var shown by remember { mutableStateOf(key) }
    if (visible) shown = key
    val dismissLabel = stringResource(R.string.ime_clip_undo_dismiss)
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = if (reduceMotion) fadeIn(tween(0)) else slideInVertically(tween(180)) { it } + fadeIn(tween(180)),
        exit = if (reduceMotion) fadeOut(tween(0)) else slideOutVertically(tween(160)) { it } + fadeOut(tween(160)),
    ) {
        val kb = LocalKbTheme.current
        // A sideways swipe puts the bar away and ends the Undo there and then
        // (#371), the way a snackbar goes.
        key(shown) {
            SwipeToDeleteCard(onDelete = onDismiss) {
                Surface(
                    shape = kb.menuShape(),
                    color = kb.popupFill(FrostSurface.MENUS, onPane = false),
                    border = kb.popupSurfaceBorder(),
                    shadowElevation = elevationFor(kb.menuShapeKind, 6.dp),
                    modifier = Modifier
                        .widthIn(max = 420.dp)
                        .semantics {
                            liveRegion = LiveRegionMode.Polite
                            customActions = listOf(CustomAccessibilityAction(dismissLabel) { onDismiss(); true })
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = kb.popupText,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Spacer(Modifier.width(12.dp))
                        TextButton(onClick = onUndo) {
                            Text(
                                stringResource(R.string.ime_clip_undo_delete),
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * The history — two columns of cards packed independently, or one clip per
 * row — with the empty and no-match placeholders where the clips would be.
 *
 * Both views are the same lazy grid with a different column count, so the
 * switch keeps the scroll position, the swipe-to-delete and the item
 * animations, and the focus ring moves the way the clips are drawn.
 */
@Composable
private fun ClipboardHistory(
    state: KeyboardUiState,
    session: ClipboardPanelSession,
    callbacks: ClipboardFieldCallbacks,
    searchPage: Boolean = false,
    /** The space over it that stays put; its own, which scrolls away, is less by as much. */
    gapAbove: Dp = 0.dp,
) {
    val shownItems = session.shownItems
    // The grid's own list, with the empty slots of clips just deleted (#612).
    val gridItems = session.gridItems
    val emptySlots = session.emptySlots
    val clipboard = state.settings.clipboard
    // Duplicate links are compared with the user's own trackers off too (#1312).
    ClipDuplicateTrackers = clipboard.extraTrackers
    // Image clips offer Translate while a photo translation server is on (#807).
    val photoTranslate = remember(state.settings) { PhotoTranslate.rows(state.settings).isNotEmpty() }
    val searchTools = remember(state.settings.enabledTools) {
        (isSupportedTool(ToolbarTool.WEB_SEARCH) && ToolbarTool.WEB_SEARCH in state.settings.enabledTools) to
            (isSupportedTool(ToolbarTool.WIKIPEDIA) && ToolbarTool.WIKIPEDIA in state.settings.enabledTools)
    }
    val columns = if (session.list) 1 else clipboard.gridColumns.coerceIn(ClipGridColumnsRange)
    // Clips in rows (#1354): the cards line up row by row in the order they
    // were copied. The packed grid puts each card in its shortest column, so
    // cards of different heights read out of order across a row.
    val inRows = clipboard.gridRows && columns > 1
    // 0 is the view's own: six lines on a card, three in a row, where a list
    // is for scanning many clips.
    val lines = clipboard.previewLines.takeIf { it > 0 } ?: if (session.list) 3 else 6
    // The clock the time labels read. Ticks only while they are shown, and
    // only twice a minute: they count in minutes.
    val timeLabel = clipboard.timeLabel
    // With the swipe off (#344), or the buttons (#414), the hold popup
    // carries the delete instead; without the buttons, the pin as well.
    // Picking clips (#612) takes the swipe and the buttons away for a while:
    // a tap picks, and nothing else should happen to a clip being picked.
    val picked = session.selection.value
    val swipe = clipboard.swipeToDelete && picked == null
    val buttons = clipboard.cardButtons && picked == null
    // Keep formatting off (#612): a link is drawn as the plain text it is.
    val plainLinks = !clipboard.keepRichText
    val lineHeight = (clipboard.lineSpacing / 100f).em
    val now by produceState(System.currentTimeMillis(), timeLabel) {
        if (timeLabel == ClipTimeLabel.OFF) return@produceState
        while (true) {
            delay(ClipTimeTickMs)
            // On a frame, so the clock rests while the window is hidden.
            withFrameNanos { value = System.currentTimeMillis() }
        }
    }
    // The notes' passages a search found (#1104) come first in the ring, one a
    // row; none while their section is folded to its label (#612).
    val found = session.notePassages
    val notesFolded = ClipPanelMemory.notesFolded.value
    val passages = if (notesFolded) emptyList() else found
    // Each passage gets the buttons a clip's card has for the links and the
    // user's detects in it (#612): from the passage the search shows, and from
    // the rest of the list or the heading's section it is in (#1588), never
    // from the whole note. Read off the main thread, as a section can be long;
    // keyed by the passage, so a new search never draws the last one's buttons.
    val partsWanted = if (clipboard.detectEntities) passages else emptyList()
    val passageParts by produceState(
        emptyMap<NotePassageHit, List<ClipEntity>>(), partsWanted, clipboard.phoneFormats, clipboard.detects,
    ) {
        value = if (partsWanted.isEmpty()) {
            emptyMap()
        } else {
            withContext(Dispatchers.Default) {
                val masks = PhoneFormats.parseAll(clipboard.phoneFormats)
                val detects = ClipDetects.compileAll(clipboard.detects)
                // Several passages of one list share its parts.
                val read = HashMap<String, List<ClipEntity>>()
                partsWanted.associateWith { hit ->
                    val text = hit.around ?: hit.text
                    val parts = read.getOrPut(text) { NoteLinks.parts(text, masks, detects) }
                    // A passage that is one link and no more: a press on the card types it already.
                    if (hit.around == null) parts.filter { it.value != text.trim() } else parts
                }
            }
        }
    }
    PanelFocusTarget(
        panel = PanelMode.CLIPBOARD,
        count = passages.size + gridItems.size,
        columns = columns,
        onActivate = { index ->
            if (index < passages.size) {
                callbacks.actions.onNotePassage(passages[index])
            } else {
                gridItems.getOrNull(index - passages.size)?.takeIf { it.id !in emptySlots }?.let(callbacks.onItem)
            }
        },
    )
    if ((state.clipboardItems.isEmpty() || session.shelfEmpty) && shownItems.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                stringResource(
                    when {
                        // A named clipboard says how clips get into it (#1542).
                        session.shelfEmpty -> R.string.ime_clip_shelf_empty
                        // With the history off a copy does not come here.
                        !state.settings.clipboard.history -> R.string.ime_clipboard_history_off
                        else -> R.string.ime_clipboard_empty
                    },
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        return
    }
    if (shownItems.isEmpty() && found.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                when {
                    session.query.isNotEmpty() -> stringResource(R.string.ime_clipboard_no_match, session.query)
                    session.active.listsNotes -> stringResource(R.string.ime_clip_filter_notes_empty)
                    session.tab.value == ClipTab.PINNED -> stringResource(R.string.ime_clipboard_tab_pinned_empty)
                    !state.settings.clipboard.history -> stringResource(R.string.ime_clipboard_history_off)
                    else -> stringResource(R.string.ime_clipboard_tab_unpinned_empty)
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        return
    }
    val focused = state.focusedIndex()
    val gridState = if (searchPage) session.searchGridState else session.gridState
    // Labels the ring skips: the passages' ahead of them, and the clips' after.
    val lead = if (found.isEmpty()) 0 else 1
    val clipsLabel = found.isNotEmpty() && shownItems.isNotEmpty()
    // The clips Combine just made, while they head the history (#1354). As
    // many as fill no whole row share a row of their own, filling it, so
    // every card after them keeps its column: in rows the rest are a whole
    // number of rows further down, and the packed grid starts again under a
    // row that spans it. Each Combine after that joins the row until it is
    // full; the packed grid gives every full row of them a row of its own too.
    val combinedLead = if (columns < 2 || session.shelfSections.isNotEmpty() || ClipCombined.made.isEmpty()) {
        0
    } else {
        var count = 0
        while (count < gridItems.size && gridItems[count].id in ClipCombined.made && gridItems[count].id !in emptySlots) {
            count++
        }
        count
    }
    val looseLead = combinedLead % columns
    val leadTop = if (looseLead > 0) 1 else 0
    // A clip's place in the lazy list: in rows, its row's.
    fun clipItemIndex(clip: Int): Int = when {
        clip < looseLead -> 0
        inRows || clip < combinedLead -> leadTop + (clip - looseLead) / columns
        else -> leadTop + (combinedLead - looseLead) / columns + (clip - combinedLead)
    }
    ScrollFocusIntoView(focused) { index ->
        val at = if (index < passages.size) index else passages.size + clipItemIndex(index - passages.size)
        gridState.animateScrollToItem(at + lead + if (clipsLabel && index >= passages.size) 1 else 0)
    }
    // Show in history (#612): once the search has closed, the history page
    // scrolls to the clip found, and rings it for a moment so it is the one
    // the eye lands on among its neighbours.
    var flashId by remember { mutableStateOf<Long?>(null) }
    val jump = session.jumpTo.value
    if (!searchPage) {
        LaunchedEffect(jump, gridItems) {
            val id = jump ?: return@LaunchedEffect
            val index = gridItems.indexOfFirst { it.id == id }
            if (index < 0) return@LaunchedEffect
            session.jumpTo.value = null
            gridState.scrollToItem(clipItemIndex(index))
            flashId = id
            delay(ClipJumpFlashMs)
            flashId = null
        }
    }
    val duplicates = session.active.duplicates
    val shortcut = clipboard.cardShortcut
    // The listed notes' titles (#612), drawn where a clip's name goes. Never a locked note's.
    val noteTitles = remember(shownItems, state.clipboardNotes) {
        if (shownItems.none { it.isNote }) {
            emptyMap<Long, String>()
        } else {
            state.clipboardNotes.filterNot { it.locked }.associate { it.id to it.title }
        }
    }
    val clipCard: @Composable (Int, ClipItem, Modifier) -> Unit = { index, item, cardModifier ->
        SwipeToDeleteCard(
            onDelete = { callbacks.onDelete(item) },
            // A note is pinned and deleted in the Notes tool, where it can be put back (#612).
            enabled = swipe && !item.isNote,
            // A pinned clip's swipe only asks (#636), so the card comes back.
            keepOnDelete = item.pinned && session.confirmPinned,
            // One way pins and the other deletes, when asked (#414), and
            // which way round is the user's (#612).
            onSwipePin = if (clipboard.swipePin != ClipSwipePin.OFF && !item.isNote) {
                { callbacks.onPin(item) }
            } else null,
            pinLeft = clipboard.swipePin == ClipSwipePin.LEFT,
            modifier = cardModifier,
        ) {
            val number = session.numbers[item.id]
            // A note has no time left to count down (#612).
            val time = if (item.isNote && timeLabel == ClipTimeLabel.EXPIRES) null else clipTimeText(item, timeLabel, clipboard, now)
            val hold = ClipHold(
                holdDelete = !clipboard.swipeToDelete || !clipboard.cardButtons,
                holdPin = !clipboard.cardButtons,
                ocr = session.ocr,
                photoTranslate = photoTranslate,
                webSearch = searchTools.first,
                wikipedia = searchTools.second,
                entities = session.perClip[item.id].orEmpty(),
                icons = session.entityIcons && picked == null,
                iconsRoom = session.entityIcons,
                typeTag = clipboard.typeTags,
                plainLinks = plainLinks,
                lineHeight = lineHeight,
                picked = if (item.isNote) null else picked?.let { item.id in it },
                onPick = { session.selection.value = listOf(item.id) },
                onReorder = { session.reordering.value = true },
                // From a search, and from a filtered history too (#612),
                // whose clip it shows among its neighbours under All.
                onJump = if (searchPage || session.filtered || session.inFolder) {
                    { clipJumpTo(session, item, callbacks, searching = state.clipboardSearchActive) }
                } else null,
                onKeepOnly = if (duplicates) {
                    {
                        val key = duplicateKey(item)
                        val others = shownItems.filter { it.id != item.id && duplicateKey(it) == key }.map { it.id }
                        if (others.isNotEmpty()) callbacks.actions.onDeleteMany(others)
                    }
                } else null,
                shortcut = shortcut,
                imageView = clipboard.imageViewButton,
                // The ones the user turned off leave the row (#970).
                holdActions = clipboard.holdActions.filterNot { it in clipboard.holdHidden },
                holdPaste = clipboard.holdPaste,
                onTagTap = { tag -> session.filters.value = session.active.tappedTag(tag) },
                shelfName = if (session.shelfChoices.isEmpty()) null else {
                    item.shelfAmong(session.shelfIds).takeIf { it != session.shelf }?.let(session::shelfName)
                },
                moveTargets = if (session.shelfChoices.isEmpty()) emptyList() else {
                    val own = item.shelfAmong(session.shelfIds)
                    session.shelfChoices.filter { it.first != own }
                },
                noteTitle = if (item.isNote) noteTitles[item.noteId].orEmpty() else "",
                collecting = item.id == state.clipCollectId,
            )
            val outlined = clipboard.outlinePinned && item.pinned
            // The clip Show in history went to, and a picked one (#612), wear
            // a mark of their own: they wore the pinned clips' outline, and
            // beside a pinned clip there was no telling which was which.
            val marked = item.id == flashId || hold.picked == true
            val ringed = index + passages.size == focused
            val ownButtons = buttons && !item.isNote
            if (session.list) {
                ClipRow(item, number, lines, time, focused = ringed, outlined, marked, ownButtons, hold, callbacks)
            } else {
                ClipCard(
                    item, number, lines, time, focused = ringed, outlined, marked, ownButtons, hold, callbacks,
                    // The buttons' room stays while clips are picked (#1354):
                    // a card that lost its row came back shorter, and the
                    // staggered grid moved every card under it to another
                    // column as the history scrolled.
                    buttonRoom = clipboard.cardButtons && !item.isNote,
                )
            }
        }
    }
    // Staggered, not a fixed grid: each column packs independently, so a tall
    // image sits next to two or three stacked text clips.
    LazyVerticalStaggeredGrid(
        state = gridState,
        columns = StaggeredGridCells.Fixed(columns),
        modifier = Modifier.fillMaxSize(),
        // Room under the last clips for the Undo bar while it is up, so the
        // bottom row can still be scrolled clear of it.
        // The gap under each card is the card's own, not the grid's spacing:
        // the grid spaces every item, and the empty slot a deleted clip keeps
        // is an item too, so each delete left 6 dp more blank space above the
        // clips until they sank out of reach (Telegram 5553).
        contentPadding = PaddingValues(
            start = 6.dp,
            top = mediaGridTop(6.dp, gapAbove),
            end = 6.dp,
            bottom = if (state.clipboardUndo != null) UndoBarClearance else 0.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalItemSpacing = 0.dp,
    ) {
        if (found.isNotEmpty()) {
            item(key = "notes-label", span = StaggeredGridItemSpan.FullLine) {
                // A press folds the passages away (#612), and the clips move up.
                val fold = stringResource(if (notesFolded) R.string.ime_clip_notes_unfold_desc else R.string.ime_clip_notes_fold_desc)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .padding(bottom = ClipItemGap)
                        .clip(LocalKbTheme.current.chipShape())
                        .semantics {
                            role = Role.Button
                            contentDescription = fold
                        }
                        .clickable { ClipPanelMemory.notesFolded.value = !notesFolded }
                        .padding(end = 6.dp),
                ) {
                    ShelfLabel(Icons.Outlined.FormatQuote, stringResource(R.string.ime_clipboard_notes_section) + " · " + found.size)
                    Icon(
                        if (notesFolded) Icons.Outlined.ExpandMore else Icons.Outlined.ExpandLess,
                        contentDescription = null,
                        tint = LocalKbTheme.current.secondaryText,
                        modifier = Modifier.padding(start = 2.dp, top = 2.dp).size(14.dp),
                    )
                }
            }
            itemsIndexed(
                passages,
                key = { index, hit -> "passage-${hit.noteId}-$index" },
                span = { _, _ -> StaggeredGridItemSpan.FullLine },
            ) { index, hit ->
                Box(Modifier.padding(bottom = ClipItemGap)) {
                    val parts = passageParts[hit].orEmpty()
                    val partButtons: (@Composable RowScope.() -> Unit)? = if (parts.isEmpty()) {
                        null
                    } else {
                        { ClipEntityIcons(parts, callbacks) }
                    }
                    NotePassageCard(
                        hit,
                        index,
                        onInsert = callbacks.actions.onNotePassage,
                        onOpen = callbacks.actions.onNotePassageOpen,
                        focused = index == focused,
                        trailing = partButtons,
                    )
                }
            }
            if (clipsLabel) {
                item(key = "clips-label", span = StaggeredGridItemSpan.FullLine) {
                    Box(Modifier.padding(bottom = ClipItemGap)) {
                        ShelfLabel(Icons.Outlined.History, stringResource(R.string.ime_clipboard_clips_section))
                    }
                }
            }
        }
        // The clips from [from] up to [until] in [gridItems]: all of them, or
        // one clipboard's when a search through every clipboard is split
        // into sections (#1542).
        fun clipRange(from: Int, until: Int) = if (inRows) {
            // One lazy item a row, so the row lines up and moves as one.
            val rowCount = (until - from + columns - 1) / columns
            items(rowCount, key = { row -> "row-" + gridItems[from + row * columns].id }, span = { StaggeredGridItemSpan.FullLine }) { row ->
                Row(
                    modifier = if (state.settings.reduceMotion) Modifier else Modifier.animateItem(
                        fadeInSpec = tween(160),
                        placementSpec = spring(
                            stiffness = Spring.StiffnessMediumLow,
                            visibilityThreshold = IntOffset.VisibilityThreshold,
                        ),
                        fadeOutSpec = tween(140),
                    ),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (cell in 0 until columns) {
                        val index = from + row * columns + cell
                        val item = gridItems.getOrNull(index)?.takeIf { index < until }
                        Box(Modifier.weight(1f)) {
                            if (item != null) {
                                androidx.compose.runtime.key(item.id) {
                                    clipCard(index, item, Modifier.padding(bottom = ClipItemGap))
                                }
                            }
                        }
                    }
                }
            }
        } else {
            itemsIndexed(gridItems.subList(from, until), key = { _, item -> item.id }) { local, item ->
                val index = from + local
                // A deleted clip's place (#1354): as tall as its card was, saying
                // Deleted, until the clipboard closes or the view changes, so
                // no clip around it moves.
                if (item.id in emptySlots) {
                    ClipDeletedSlot(session.heightOf(item.id))
                    return@itemsIndexed
                }
                val measured = Modifier.onSizeChanged { session.drawnAt(item.id, it.height) }
                clipCard(
                    index,
                    item,
                    if (state.settings.reduceMotion) {
                        measured.padding(bottom = ClipItemGap)
                    } else {
                        measured.padding(bottom = ClipItemGap).animateItem(
                            fadeInSpec = tween(160),
                            placementSpec = spring(
                                stiffness = Spring.StiffnessMediumLow,
                                visibilityThreshold = IntOffset.VisibilityThreshold,
                            ),
                            fadeOutSpec = tween(140),
                        )
                    },
                )
            }
        }
        // Combine's clips (#1354): [count] of them from [from], sharing one
        // row that spans the grid, each card as wide as the row allows.
        fun combinedRow(from: Int, count: Int) {
            item(key = "combined-" + gridItems[from].id, span = StaggeredGridItemSpan.FullLine) {
                Row(
                    modifier = if (state.settings.reduceMotion) Modifier else Modifier.animateItem(
                        fadeInSpec = tween(160),
                        placementSpec = spring(
                            stiffness = Spring.StiffnessMediumLow,
                            visibilityThreshold = IntOffset.VisibilityThreshold,
                        ),
                        fadeOutSpec = tween(140),
                    ),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (index in from until from + count) {
                        val item = gridItems[index]
                        Box(Modifier.weight(1f)) {
                            androidx.compose.runtime.key(item.id) {
                                clipCard(
                                    index,
                                    item,
                                    Modifier
                                        .onSizeChanged { session.drawnAt(item.id, it.height) }
                                        .padding(bottom = ClipItemGap),
                                )
                            }
                        }
                    }
                }
            }
        }
        val sections = session.shelfSections
        if (sections.isEmpty()) {
            if (looseLead > 0) combinedRow(0, looseLead)
            if (inRows) {
                clipRange(looseLead, gridItems.size)
            } else {
                var at = looseLead
                while (at < combinedLead) {
                    combinedRow(at, columns)
                    at += columns
                }
                clipRange(combinedLead, gridItems.size)
            }
        } else {
            for (section in sections) {
                item(key = "shelf-" + section.id, span = StaggeredGridItemSpan.FullLine) {
                    ClipShelfSectionHeader(
                        section,
                        onToggle = {
                            val folded = session.shelfCollapsed.value
                            session.shelfCollapsed.value = if (section.id in folded) folded - section.id else folded + section.id
                        },
                        modifier = Modifier.padding(bottom = ClipItemGap),
                    )
                }
                if (!section.collapsed) clipRange(section.start, section.start + section.count)
            }
        }
    }
}

/**
XX
 * height with Deleted in it. The grid keeps every clip where it was, and
 * the box says why there is a gap.
 */
@Composable
private fun ClipDeletedSlot(heightPx: Int) {
    val density = LocalDensity.current
    val height = with(density) { heightPx.toDp() }
    if (height < ClipItemGap + 8.dp) {
        Spacer(Modifier.fillMaxWidth().height(0.dp))
        return
    }
    val kb = LocalKbTheme.current
    val shape = kb.cardShape()
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .padding(bottom = ClipItemGap)
            .clip(shape)
            .border(1.dp, ink.copy(alpha = 0.35f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            stringResource(R.string.ime_clip_deleted_slot),
            fontSize = 12.sp,
            color = ink.copy(alpha = 0.8f),
            maxLines = 1,
        )
    }
}

/**
 * The buttons that float over the history's bottom corners (#612): Back to
 * the top at the start, once it has been scrolled down a few clips, and ←
 * and → at the end, which walk the places Show in history went to and the
 * clips tagged or edited ([ClipTrail]).
 */
@Composable
private fun ClipHistoryFloaters(
    state: KeyboardUiState,
    session: ClipboardPanelSession,
    callbacks: ClipboardFieldCallbacks,
    grid: LazyStaggeredGridState,
    hidden: Boolean,
    modifier: Modifier = Modifier,
    /** The ← and → are drawn: not while clips are picked. */
    walk: Boolean = true,
    /** How many items down the ↑ turns up. */
    topAfter: Int = ClipJumpTopAfter,
) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val down by remember(grid, topAfter) { androidx.compose.runtime.derivedStateOf { grid.firstVisibleItemIndex >= topAfter } }
    val trail = walk && ClipTrail.points.isNotEmpty()
    if (hidden || (!down && !trail)) return
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (down) {
            ClipFloatButton(Icons.Outlined.KeyboardArrowUp, stringResource(R.string.ime_clip_jump_top_desc), enabled = true) {
                scope.launch { grid.animateScrollToItem(0) }
            }
        }
        Spacer(Modifier.weight(1f))
        if (trail) {
            val live = remember(state.clipboardItems) { state.clipboardItems.associateBy { it.id } }
            fun go(back: Boolean) {
                val id = ClipTrail.step(back, live.keys) ?: return
                val item = live[id] ?: return
                clipJumpTo(session, item, callbacks, searching = state.clipboardSearchActive, trail = false)
            }
            ClipFloatButton(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.ime_clip_trail_back_desc), enabled = ClipTrail.canBack) { go(back = true) }
            Spacer(Modifier.width(6.dp))
            ClipFloatButton(Icons.AutoMirrored.Outlined.ArrowForward, stringResource(R.string.ime_clip_trail_forward_desc), enabled = ClipTrail.canForward) { go(back = false) }
        }
    }
}

/** One of [ClipHistoryFloaters]' round buttons, in the popups' colours so it stands off the cards. */
@Composable
private fun ClipFloatButton(icon: ImageVector, description: String, enabled: Boolean, onClick: () -> Unit) {
    val kb = LocalKbTheme.current
    IconHint(description) {
        Surface(
            shape = CircleShape,
            color = kb.popupFill(FrostSurface.MENUS, onPane = false),
            border = kb.popupSurfaceBorder(),
            shadowElevation = elevationFor(kb.menuShapeKind, 4.dp),
            modifier = Modifier
                .size(36.dp)
                .alpha(if (enabled) 1f else 0.4f)
                .semantics { contentDescription = description }
                .clickable(enabled = enabled, onClick = onClick),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = kb.popupText, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/** How far down the history is scrolled, in clips, before Back to the top shows. */
private const val ClipJumpTopAfter = 4

/** [ClipJumpTopAfter] for the search's results, a couple of rows tall (#612). */
private const val ClipJumpTopAfterSearch = 2

/**
 * The panel while its search bar is capturing the keys: the pill and a couple
 * of rows of matches, the key rows returning underneath. The layout's own grid
 * stands down until the search is closed. Unchanged from before the panel
 * became a layout.
 */
@Composable
internal fun ClipboardSearchPanel(
    state: KeyboardUiState,
    session: ClipboardPanelSession,
    callbacks: ClipboardFieldCallbacks,
    modifier: Modifier = Modifier,
) {
    PanelFocusTarget(
        panel = PanelMode.CLIPBOARD,
        region = FocusRegion.SEARCH,
        count = 3,
        columns = 3,
        onActivate = { index ->
            when (index) {
                0 -> callbacks.onSearchToggle()
                1 -> callbacks.actions.onRegexToggle()
                else -> session.patternsOpen.value = !session.patternsOpen.value
            }
        },
    )
    // No fragment strip or view switch while searching; publish their regions
    // empty so a stale count cannot let Tab land on something nothing is drawing.
    PanelFocusTarget(
        panel = PanelMode.CLIPBOARD,
        region = FocusRegion.CHIPS,
        count = 0,
        columns = 1,
        onActivate = {},
    )
    PanelFocusTarget(
        panel = PanelMode.CLIPBOARD,
        region = FocusRegion.ACTIONS,
        count = 0,
        columns = 1,
        onActivate = {},
    )
    Column(modifier = modifier) {
        val focused = state.focusedIndex(FocusRegion.SEARCH)
        PanelHeaderRow {
            // The back button stays where the header had it (#612), and
            // closes the search, instead of the panel's back going and a ✕
            // turning up inside the far end of the pill.
            ToolCircle(
                slot = com.wasimaster.wmkeyboard.core.icons.IconSlots.CHROME_PANEL_BACK,
                description = stringResource(R.string.ime_clipboard_search_clear_desc),
                active = false,
                onClick = callbacks.onSearchToggle,
            )
            ClipboardSearchField(
                state = state,
                onToggle = callbacks.onSearchToggle,
                filterOn = session.filtersOpen || session.filtered,
                onFilter = { callbacks.actions.onFiltersOpen(!session.filtersOpen) },
                showClose = false,
                modifier = panelHeaderField()
                    .focusRing(focused == 0, LocalKbTheme.current.cardShape()),
            )
            ClipRegexButton(
                on = session.regex,
                focused = focused == 1,
                onClick = callbacks.actions.onRegexToggle,
            )
            ClipPatternsButton(
                state = state,
                current = state.clipboardQuery,
                open = session.patternsOpen,
                focused = focused == 2,
                actions = callbacks.actions,
                modifier = Modifier.padding(start = 2.dp),
            )
            // How many clips the search and the filter leave (#612), and note passages (#1104).
            ClipCountText(
                session.shownItems.size + session.notePassages.size,
                Modifier.padding(start = PanelMetrics.RowInset, end = PanelMetrics.HeaderInset),
            )
        }
        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            ClipboardListField(state, session, callbacks, searchPage = true)
        }
    }
}

/**
 * Each clip's number by id: its place in [items], counted from 1. The history
 * as the panel orders it, so the numbers read down the page in order, and a
 * filter that hides some clips leaves the rest with the numbers they had.
 */
internal fun clipNumbers(items: List<ClipItem>): Map<Long, Int> =
    items.withIndex().associate { (index, item) -> item.id to index + 1 }

/**
 * The tap, the hold and the focus ring every clip shares, card or row.
 * Composable only because [focusRing] reads the theme.
 */
@Composable
private fun Modifier.clipSurface(
    kb: KbTheme,
    item: ClipItem,
    focused: Boolean,
    outlined: Boolean,
    callbacks: ClipboardFieldCallbacks,
    /** Picked, or the clip Show in history went to (#612): a wash and a thicker ring of another colour. */
    marked: Boolean = false,
    onHold: () -> Unit,
): Modifier {
    val shape = kb.cardShape()
    // The gesture outlives the composition it started in: read the clip and
    // the callbacks as they are now, or a tap pastes a clip's text from before
    // an edit, and picks clips (#612) with the callbacks from before picking.
    val current by rememberUpdatedState(item)
    val currentCallbacks by rememberUpdatedState(callbacks)
    val hold by rememberUpdatedState(onHold)
    return this
        .clip(shape)
        .frostGlass(kb, shape, FrostSurface.CARDS)
        .background(kb.chip)
        .chipBorder(kb, shape)
        // A pinned clip's outline, when that is on (#371): the pin circle's
        // own accent, around the whole clip.
        .then(if (outlined) Modifier.border(PinnedOutlineWidth, MaterialTheme.colorScheme.primary, shape) else Modifier)
        .then(
            if (marked) {
                Modifier
                    .background(MaterialTheme.colorScheme.tertiary.copy(alpha = MarkedWashAlpha))
                    .border(MarkedOutlineWidth, MaterialTheme.colorScheme.tertiary, shape)
            } else {
                Modifier
            },
        )
        .focusRing(focused, shape)
        .pointerInput(item.id) {
            detectTapGestures(
                onTap = { currentCallbacks.onItem(current) },
                onLongPress = { hold() },
            )
        }
}

/**
 * What a clip's press-and-hold popup offers beyond its kind: a Delete when
 * [holdDelete] (the swipe or the bin that would otherwise delete is off), Pin
 * when [holdPin] (the clip has no pin button, #414), and Extract text on a
 * picture when [ocr] (#371). Extract, when the clip holds [entities] (#472),
 * which the card also shows as icons while [icons] is on.
 */
@Immutable
private class ClipHold(
    val holdDelete: Boolean,
    val holdPin: Boolean,
    val ocr: Boolean,
    /** Translate on a picture (#807): a photo translation server is on. */
    val photoTranslate: Boolean = false,
    val entities: List<ClipEntity> = emptyList(),
    val icons: Boolean = false,
    /**
     * The card counts its fragments in icons when no clips are picked: their
     * room stays on the card while [icons] is off for picking (#1354).
     */
    val iconsRoom: Boolean = false,
    /** Whether a rich-text clip wears its "Rich text" tag (#414). */
    val typeTag: Boolean = true,
    /** A link clip is drawn as plain text, with Keep formatting off (#612). */
    val plainLinks: Boolean = false,
    /** The text's line height, from the line spacing setting (#612). */
    val lineHeight: TextUnit = TextUnit.Unspecified,
    /** Whether this clip is picked, while clips are being picked (#612); null while they are not. */
    val picked: Boolean? = null,
    /** The hold popup's Select: start picking, with this clip (#612). */
    val onPick: () -> Unit = {},
    /** The hold popup's Reorder: the history becomes the list to drag clips in (#612). */
    val onReorder: () -> Unit = {},
    /** Show in history: close the search and scroll to this clip (#612); null outside a search. */
    val onJump: (() -> Unit)? = null,
    /** Keep only this: delete the clips the duplicates filter groups with it (#612); null outside it. */
    val onKeepOnly: (() -> Unit)? = null,
    /** The button at the end of the clip's bottom row (#612). */
    val shortcut: ClipCardShortcut = ClipCardShortcut.EDITED_MARK,
    /** A View button on a picture's card (#612). */
    val imageView: Boolean = false,
    /** The order of the hold popup's icons under a text clip (#1094). */
    val holdActions: List<ClipHoldAction> = ClipHoldAction.entries,
    /** The hold popup's Paste button is shown (#1094). */
    val holdPaste: Boolean = true,
    /** The web search and Wikipedia tools are on, for the hold popup's two searches (#914). */
    val webSearch: Boolean = false,
    val wikipedia: Boolean = false,
    /** A tag on the card tapped (#612): the history filtered to it; null where there is no filter. */
    val onTagTap: ((String) -> Unit)? = null,
    /** The clipboard this clip is in, when that is not the open one (#1542): a search through all of them. */
    val shelfName: String? = null,
    /** The clipboards Move to clipboard offers this clip, (id, name), its own left out (#1542); empty for none. */
    val moveTargets: List<Pair<String, String>> = emptyList(),
    /** A listed note's title (#612), for its card; empty for a clip. */
    val noteTitle: String = "",
    /** New copies go into this clip (#1312): its Collect button reads Stop collecting (#612). */
    val collecting: Boolean = false,
)

/**
 * Show in history (#612): the search closes, every filter set with it, and the
 * history page scrolls to [item] on its tab, so the clips copied around it
 * are in view, the way a chat app's Go to message works.
 */
private fun clipJumpTo(
    session: ClipboardPanelSession,
    item: ClipItem,
    callbacks: ClipboardFieldCallbacks,
    searching: Boolean,
    trail: Boolean = true,
) {
    session.filters.value = ClipFilters()
    session.oldest.value = false
    session.tab.value = if (item.pinned) ClipTab.PINNED else ClipTab.UNPINNED
    session.jumpTo.value = item.id
    // A place the ← and → over the history come back to (#612).
    if (trail) ClipTrail.push(item.id, here = true)
    // From a filtered history (#612) there is no search to close: the
    // filters going is what puts the clip back among its neighbours.
    if (searching) callbacks.onSearchToggle()
}

/** How long a clip reached by Show in history keeps its ring. */
private const val ClipJumpFlashMs = 1_600L

/**
 * The press-and-hold popup for a clip, with the actions its kind allows: Edit
 * for text, Open link for a bare address, View and Extract text for a picture
 * (#371), and Pin and Delete when [hold] asks.
 *
 * A text clip opens straight on its whole text (#414): that is what a hold most
 * often wants, and the details that used to come first sit one press away
 * behind the ⓘ there. The actions ride under the text as icons, the shapes
 * every phone user already knows, so a row of worded buttons does not push the
 * text up. Everything else — a picture, a file, a secret — still opens on the
 * details, which for those is the useful half.
 */
@Composable
private fun ClipHoldPopup(
    item: ClipItem,
    hold: ClipHold,
    callbacks: ClipboardFieldCallbacks,
    onDismiss: () -> Unit,
) {
    val textual = item.kind.isTextual && !item.sensitive && item.text.isNotEmpty()
    var fullText by remember { mutableStateOf(textual) }
    var extracting by remember { mutableStateOf(false) }
    // Move to clipboard's list (#1542) in the popup's place.
    var moving by remember { mutableStateOf(false) }
    // Back closes this before the search or the clipboard (#612).
    ClipPopupRegistration(onDismiss)
    // Move to top (#970): first in its group, without pasting it.
    val moveTop: (() -> Unit)? = if (hold.picked == null) {
        { onDismiss(); callbacks.actions.onMoveTop(item) }
    } else null
    val image = item.kind == ClipKind.IMAGE
    // Not a secret's: the panel never shows one's text, and the browser would.
    val link = item.kind.isTextual && !item.sensitive && ClipLinks.asUrl(item.text, wordEndings = true) != null
    // The first address in the clip, the whole clip included (gap list item 26).
    val email = remember(item.text, item.kind, item.sensitive) {
        if (item.kind.isTextual && !item.sensitive) ClipEntities.emailIn(item.text) else null
    }
    // One part is simply that part; more open the picker (#472).
    val extractParts: (() -> Unit)? = when (hold.entities.size) {
        0 -> null
        1 -> { { onDismiss(); callbacks.onEntity(hold.entities.single()) } }
        else -> { { extracting = true } }
    }
    if (extracting) {
        ClipExtractPopup(hold.entities, onPick = { onDismiss(); callbacks.onEntity(it) }, onDismiss = onDismiss)
        return
    }
    if (item.isNote) {
        ClipNoteHoldPopup(item, hold, callbacks, email, extractParts, onDismiss)
        return
    }
    if (moving) {
        ClipShelfMenu(
            choices = hold.moveTargets,
            current = null,
            counts = emptyMap(),
            onPick = { id -> onDismiss(); callbacks.actions.onMoveToShelf(listOf(item.id), id) },
            onManage = null,
            onDismiss = onDismiss,
            title = stringResource(R.string.ime_clip_move_to_clipboard),
        )
        return
    }
    // Move to clipboard (#1542): while there is another clipboard to move it to.
    val moveTo: (() -> Unit)? = if (hold.picked == null && hold.moveTargets.isNotEmpty()) {
        { moving = true }
    } else null
    // Paste next (#1178): text that is not a secret, or a picture while the
    // clipboard is not private, since the private copy holds text alone.
    val pasteNext: (() -> Unit)? = if (
        hold.picked == null && !item.sensitive &&
        (textual || (image && !com.wasimaster.wmkeyboard.ime.KeyboardClipboard.isPrivate))
    ) {
        { onDismiss(); callbacks.actions.onPasteNext(item) }
    } else null
    // Collect copies here (#1312): a text clip that is not a secret.
    val collect: (() -> Unit)? = if (hold.picked == null && textual && !item.sensitive) {
        { onDismiss(); callbacks.actions.onCollect(item) }
    } else null
    // Send to board (#1201): the same clips, while a board is set up.
    val sendToBoard: (() -> Unit)? = callbacks.actions.onSendToBoard
        ?.takeIf { hold.picked == null && textual && !item.sensitive && callbacks.actions.board.state.value.configured }
        ?.let { send -> { onDismiss(); send(item) } }
    // Send to other profile (#1556): a text clip that is not a secret, by hand.
    val sendToProfile: (() -> Unit)? = callbacks.actions.onSendToProfile
        ?.takeIf { hold.picked == null && textual && !item.sensitive }
        ?.let { send -> { onDismiss(); send(item) } }
    // Picking and reordering are for the history as it is drawn; not while a
    // search or a filter has cut it down, or while clips are already picked.
    val onPick: (() -> Unit)? = if (hold.picked == null) {
        { onDismiss(); hold.onPick() }
    } else null
    val onReorder: (() -> Unit)? = if (hold.picked == null) {
        { onDismiss(); hold.onReorder() }
    } else null
    val onName: (() -> Unit)? = if (hold.picked == null) {
        { onDismiss(); callbacks.actions.onName(item) }
    } else null
    val askAi = clipAskAi(item, onDismiss)
    // Into the Notes and To-do tools (#1997), from the history as it is drawn.
    val saves = LocalClipStripActions.current?.takeIf { hold.picked == null && !item.sensitive }
    val saveNote: (() -> Unit)? = saves?.takeIf { it.notesOn() && (textual || image) }
        ?.let { s -> { onDismiss(); s.onSaveNote(item) } }
    val addTodo: (() -> Unit)? = saves?.takeIf { it.todoOn() && textual }
        ?.let { s -> { onDismiss(); s.onAddTodo(item) } }
    if (fullText) {
        ClipFullTextPopup(
            item,
            plainLinks = hold.plainLinks,
            actions = ClipTextActions(
                onInfo = { fullText = false },
                // The whole text on the card from now on, or the preview again (#612).
                onExpand = if (hold.picked == null) {
                    { onDismiss(); callbacks.actions.onExpand(item, !item.expanded) }
                } else null,
                onPasteNext = pasteNext,
                onCollect = collect,
                collecting = hold.collecting,
                onSendToBoard = sendToBoard,
                onSendToProfile = sendToProfile,
                onMoveTo = moveTo,
                onPick = onPick,
                onReorder = onReorder,
                onMoveTop = moveTop,
                onJump = hold.onJump?.let { jump -> { onDismiss(); jump() } },
                onKeepOnly = hold.onKeepOnly?.let { keep -> { onDismiss(); keep() } },
                onTags = if (hold.picked == null) {
                    { onDismiss(); callbacks.actions.onTags(item) }
                } else null,
                onName = onName,
                onQr = if (clipQrable(item) && hold.picked == null) {
                    { onDismiss(); callbacks.actions.onQr(item) }
                } else null,
                onWebSearch = if (hold.webSearch && clipQrable(item) && hold.picked == null) {
                    { onDismiss(); callbacks.actions.onSearch(item, false) }
                } else null,
                onWikipedia = if (hold.wikipedia && clipQrable(item) && hold.picked == null) {
                    { onDismiss(); callbacks.actions.onSearch(item, true) }
                } else null,
                onEdit = if (item.clipEditable) {
                    { onDismiss(); callbacks.actions.onEdit(item) }
                } else null,
                onOpenLink = if (link) {
                    { onDismiss(); callbacks.actions.onOpenLink(item) }
                } else null,
                onComposeEmail = email?.let { address -> { onDismiss(); callbacks.actions.onComposeEmail(address) } },
                onExtractParts = extractParts,
                onTogglePin = if (hold.holdPin) {
                    { onDismiss(); callbacks.onPin(item) }
                } else null,
                onDelete = if (hold.holdDelete) {
                    { onDismiss(); callbacks.onDelete(item) }
                } else null,
                onAskAi = askAi.takeIf { hold.picked == null },
                onSaveNote = saveNote,
                onAddTodo = addTodo,
            ),
            onPaste = if (hold.holdPaste) {
                { onDismiss(); callbacks.onItem(item) }
            } else null,
            onDismiss = onDismiss,
            order = hold.holdActions,
        )
        return
    }
    ClipInfoPopup(
        item,
        onViewText = if (textual) {
            { fullText = true }
        } else null,
        onTogglePin = if (hold.holdPin) {
            { onDismiss(); callbacks.onPin(item) }
        } else null,
        onSendSticker = if (image) {
            { callbacks.onSticker(item); onDismiss() }
        } else null,
        onEdit = if (item.clipEditable || item.takesCaption) {
            { onDismiss(); callbacks.actions.onEdit(item) }
        } else null,
        // A caption longer than the lines a card gives it (#612).
        onExpand = if (item.takesCaption && item.caption.isNotEmpty() && hold.picked == null) {
            { onDismiss(); callbacks.actions.onExpand(item, !item.expanded) }
        } else null,
        onOpenLink = if (link) {
            { onDismiss(); callbacks.actions.onOpenLink(item) }
        } else null,
        onView = if (image) {
            { onDismiss(); callbacks.actions.onViewImage(item) }
        } else null,
        onShare = if (image) {
            { onDismiss(); callbacks.actions.onShareImage(item) }
        } else null,
        onTranslateImage = if (image && hold.photoTranslate) {
            { onDismiss(); callbacks.actions.onTranslateImage(item) }
        } else null,
        onExtractText = if (image && hold.ocr) {
            { onDismiss(); callbacks.actions.onExtractText(item) }
        } else null,
        onExtractParts = extractParts,
        onDelete = if (hold.holdDelete) {
            { onDismiss(); callbacks.onDelete(item) }
        } else null,
        onPick = onPick,
        onReorder = onReorder,
        onMoveTop = moveTop,
        onMoveTo = moveTo,
        onJump = hold.onJump?.let { jump -> { onDismiss(); jump() } },
        onTags = if (hold.picked == null) {
            { onDismiss(); callbacks.actions.onTags(item) }
        } else null,
        onName = onName,
        onPasteNext = pasteNext,
        onSaveNote = saveNote,
        onPaste = { onDismiss(); callbacks.onItem(item) },
        onDismiss = onDismiss,
        // The same order and the same unticked buttons as a text clip's (#612).
        order = hold.holdActions,
    )
}

/**
 * A note's hold popup under the Notes chip (#612): a clip's, with what a note
 * has no use for left out. Its details, pin, tags, place and clipboard are
 * the Notes tool's or not a note's at all, so what stays is what its text can
 * do, and Edit, which opens it in the notes editor.
 */
@Composable
private fun ClipNoteHoldPopup(
    item: ClipItem,
    hold: ClipHold,
    callbacks: ClipboardFieldCallbacks,
    email: String?,
    extractParts: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val act: (() -> Unit) -> (() -> Unit) = { action -> { onDismiss(); action() } }
    ClipFullTextPopup(
        item,
        plainLinks = hold.plainLinks,
        actions = ClipTextActions(
            onInfo = null,
            onEdit = act { callbacks.actions.onEdit(item) },
            onQr = act { callbacks.actions.onQr(item) },
            onWebSearch = if (hold.webSearch) act { callbacks.actions.onSearch(item, false) } else null,
            onWikipedia = if (hold.wikipedia) act { callbacks.actions.onSearch(item, true) } else null,
            onOpenLink = if (ClipLinks.asUrl(item.text, wordEndings = true) != null) act { callbacks.actions.onOpenLink(item) } else null,
            onComposeEmail = email?.let { address -> act { callbacks.actions.onComposeEmail(address) } },
            onExtractParts = extractParts,
            onAskAi = clipAskAi(item, onDismiss),
        ),
        onPaste = if (hold.holdPaste) act { callbacks.onItem(item) } else null,
        onDismiss = onDismiss,
        // Edit is why a note is opened, so it is there even when it is hidden on clips.
        order = if (ClipHoldAction.EDIT in hold.holdActions) hold.holdActions else hold.holdActions + ClipHoldAction.EDIT,
    )
}

/**
 * What [ClipFullTextPopup] can do to its clip besides paste it, each null when
 * the clip or the settings leave it out. [onInfo] is null only for a note
 * (#612), which has no details of a copy: a clip's are always one press away.
 */
@Immutable
private class ClipTextActions(
    val onInfo: (() -> Unit)?,
    /** The clip's whole text on its card, or its preview again (#612). */
    val onExpand: (() -> Unit)? = null,
    /** What pastes next, the history left as it is (#1178). */
    val onPasteNext: (() -> Unit)? = null,
    /** New copies go into this clip (#1312). */
    val onCollect: (() -> Unit)? = null,
    /** They go into it already, so [onCollect] stops that (#612). */
    val collecting: Boolean = false,
    /** Onto the shared board (#1201). */
    val onSendToBoard: (() -> Unit)? = null,
    /** To the keyboard in the other profile (#1556). */
    val onSendToProfile: (() -> Unit)? = null,
    /** Into another clipboard (#1542). */
    val onMoveTo: (() -> Unit)? = null,
    /** Start picking clips, with this one (#612). */
    val onPick: (() -> Unit)? = null,
    /** The Reorder view (#612). */
    val onReorder: (() -> Unit)? = null,
    /** First in its group, nothing pasted (#970). */
    val onMoveTop: (() -> Unit)? = null,
    /** Show in history, from a search (#612). */
    val onJump: (() -> Unit)? = null,
    /** Keep only this one of its duplicates (#612). */
    val onKeepOnly: (() -> Unit)? = null,
    /** The clip's tags, in the editor (#612). */
    val onTags: (() -> Unit)? = null,
    /** What the clip is called, in the editor. */
    val onName: (() -> Unit)? = null,
    /** The clip as a QR code (#766). */
    val onQr: (() -> Unit)? = null,
    /** The clip searched for on the web, or on Wikipedia (#914). */
    val onWebSearch: (() -> Unit)? = null,
    val onWikipedia: (() -> Unit)? = null,
    val onEdit: (() -> Unit)? = null,
    val onOpenLink: (() -> Unit)? = null,
    /** A new email to the first address in the clip (gap list item 26). */
    val onComposeEmail: (() -> Unit)? = null,
    val onExtractParts: (() -> Unit)? = null,
    val onTogglePin: (() -> Unit)? = null,
    val onDelete: (() -> Unit)? = null,
    /** The clip's text to the AI chat (#1929), to ask about it. */
    val onAskAi: (() -> Unit)? = null,
    /** The clip as a new note, and its lines as tasks (#1997). */
    val onSaveNote: (() -> Unit)? = null,
    val onAddTodo: (() -> Unit)? = null,
)

/**
 * A clip's whole text (#414), the first thing a hold on a text clip shows: a
 * card shows a few lines, and the rest of a long clip could only be read by
 * pasting it or by opening the editor. The text scrolls under a fixed ceiling,
 * in the chunks [clipTextChunks] cuts, so a clip the size of a document lays
 * out a screenful at a time rather than whole. Under it, [actions] as a row of
 * icons with Paste at the end, which does what a tap on the clip does. Tapping
 * outside puts it away.
 */
@Composable
private fun ClipFullTextPopup(
    item: ClipItem,
    actions: ClipTextActions,
    /** Null when the user turned the button off (#1094). */
    onPaste: (() -> Unit)?,
    onDismiss: () -> Unit,
    /** Keep formatting off (#612): links are not set apart in the text. */
    plainLinks: Boolean = false,
    /** The order of the icons (#1094). */
    order: List<ClipHoldAction> = ClipHoldAction.entries,
) {
    val kb = LocalKbTheme.current
    val chunks = remember(item.text) { clipTextChunks(item.text) }
    val length = item.text.length
    // Code, Markdown and a LaTeX formula open formatted, with a button for the
    // other view: Markdown's source (coloured), the formula's, or code as the
    // plain text it is.
    val shape = remember(item.text, plainLinks) { if (plainLinks) null else CodeSniff.of(item.text) }
    var formatted by remember(item.id) { mutableStateOf(true) }
    val renderMarkdown = shape == CodeSniff.Markdown && length <= ClipMarkdownRenderMax
    Popup(
        popupPositionProvider = rememberAboveAnchorPopup(flipBelow = true),
        onDismissRequest = onDismiss,
    ) {
        IconHintHost {
            GlassPopupBackdrop(kb, FrostSurface.MENUS)
            Surface(
                shape = kb.menuShape(),
                color = kb.popupFill(FrostSurface.MENUS),
                border = kb.popupSurfaceBorder(),
                shadowElevation = elevationFor(kb.menuShapeKind, 6.dp),
                modifier = Modifier
                    .onScreenSize()
                    .padding(horizontal = 8.dp)
                    .widthIn(max = ClipFullTextMaxWidth)
                    .fillMaxWidth()
                    .frostGlass(kb, kb.menuShape(), FrostSurface.MENUS),
            ) {
                Column(modifier = Modifier.padding(top = if (shape == null) 10.dp else 4.dp)) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val dim = kb.popupText.copy(alpha = 0.6f)
                        val count = pluralStringResource(R.plurals.ime_clip_character_count, length, length)
                        val name = shape?.let {
                            clipShapeName(
                                it,
                                markdown = stringResource(R.string.ime_clip_shape_markdown),
                                code = stringResource(R.string.ime_clip_shape_code),
                                formula = stringResource(R.string.ime_clip_shape_formula),
                            )
                        }
                        Text(
                            if (name == null) count else "$name · $count",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = dim,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        // Code with no language to colour and Markdown too long to
                        // draw have only one view, so no button.
                        val switchable = when (shape) {
                            null -> false
                            CodeSniff.Markdown -> renderMarkdown
                            is CodeSniff.Code, is CodeSniff.Formula -> true
                        }
                        if (switchable) {
                            TextButton(
                                onClick = { formatted = !formatted },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier.height(34.dp),
                            ) {
                                Text(
                                    stringResource(if (formatted) R.string.ime_clip_show_raw else R.string.ime_clip_show_formatted),
                                    fontSize = 12.sp,
                                    color = kb.accent,
                                )
                            }
                        }
                    }
                    ClipNameText(item, Modifier.padding(start = 14.dp, end = 14.dp, top = 2.dp), kb.popupText, maxLines = 2)
                    // The clip's tags (#612), on a line that scrolls sideways.
                    if (item.tags.isNotEmpty()) {
                        ClipTagsLine(item, null, null, Modifier.padding(start = 14.dp, end = 14.dp, top = 2.dp))
                    }
                    val dark = kb.popupText.luminance() > 0.5f
                    LazyColumn(
                        modifier = Modifier
                            // What the icons under it leave, on a short screen (#1456).
                            .weight(1f, fill = false)
                            .fillMaxWidth()
                            .heightIn(max = ClipFullTextMaxHeight),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        if (renderMarkdown && formatted) {
                            // this.item: the lambda's own `item` is the clip.
                            this.item {
                                ChatMarkdown(
                                    item.text,
                                    ChatMarkdownColors(
                                        text = kb.popupText,
                                        dim = kb.popupText.copy(alpha = 0.6f),
                                        codeBackground = kb.popupText.copy(alpha = 0.08f),
                                        link = kb.accent,
                                    ),
                                    fontSize = 13.sp,
                                )
                            }
                            return@LazyColumn
                        }
                        if (shape is CodeSniff.Formula && formatted) {
                            this.item {
                                MathBlock(shape.latex, kb.popupText, rememberMathScope(17.sp), Modifier.padding(vertical = 6.dp))
                            }
                            return@LazyColumn
                        }
                        // Markdown's source, coloured; a formula's; or code, in either view.
                        val language = when {
                            shape == CodeSniff.Markdown -> "markdown"
                            shape is CodeSniff.Code && formatted -> shape.language
                            else -> null
                        }
                        val mono = shape == CodeSniff.Markdown || shape is CodeSniff.Formula ||
                            (shape is CodeSniff.Code && formatted)
                        if (mono) {
                            items(chunks) { chunk ->
                                val shown = remember(chunk, language, dark) { clipCodeText(chunk, language, dark) }
                                Text(
                                    shown,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                    fontFamily = codeFontFamily(),
                                    color = kb.popupText,
                                )
                            }
                            return@LazyColumn
                        }
                        items(chunks) { chunk ->
                            // Links in the accent colour (#472), so an address
                            // stands out of a long clip.
                            val accent = kb.accent
                            val shown = remember(chunk, accent, plainLinks) {
                                if (plainLinks) AnnotatedString(chunk) else withLinksMarked(chunk, accent)
                            }
                            Text(shown, fontSize = 13.sp, lineHeight = 18.sp, color = kb.popupText)
                        }
                    }
                    // The icons at the end, under the thumb, the way Chrome's menu
                    // row sits (#612), with Paste last.
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp, end = 4.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val tint = kb.popupText
                        // More than one line of them rather than squeezing Paste off
                        // a narrow screen when a clip offers every action at once.
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                            PopupIcons {
                                // In the user's order (#1094); one the clip does
                                // not allow is skipped where it stands.
                                for (action in order) {
                                    ClipTextActionButton(action, item, actions, tint)
                                }
                            }
                        }
                        if (onPaste != null) {
                            TextButton(onClick = onPaste) {
                                Text(stringResource(CommonR.string.common_paste), fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** [action]'s icon in [ClipFullTextPopup]'s row, or nothing when [actions] leaves it out. */
@Composable
private fun ClipTextActionButton(action: ClipHoldAction, item: ClipItem, actions: ClipTextActions, tint: Color) {
    when (action) {
        ClipHoldAction.DETAILS -> actions.onInfo?.let {
            ClipTextActionIcon(Icons.Outlined.Info, stringResource(R.string.ime_clip_details_desc), tint, it)
        }
        ClipHoldAction.EXPAND -> actions.onExpand?.let {
            ClipTextActionIcon(
                if (item.expanded) Icons.Outlined.UnfoldLess else Icons.Outlined.UnfoldMore,
                stringResource(if (item.expanded) R.string.ime_clip_collapse else R.string.ime_clip_expand),
                tint,
                it,
            )
        }
        ClipHoldAction.PASTE_NEXT -> actions.onPasteNext?.let {
            ClipTextActionIcon(Icons.Outlined.ContentPaste, stringResource(R.string.ime_clip_paste_next), tint, it)
        }
        ClipHoldAction.COLLECT -> actions.onCollect?.let {
            ClipTextActionIcon(
                if (actions.collecting) Icons.Outlined.StopCircle else Icons.Outlined.LibraryAdd,
                stringResource(if (actions.collecting) R.string.ime_clip_collect_stop else R.string.ime_clip_collect),
                tint,
                it,
            )
        }
        ClipHoldAction.SEND_TO_BOARD -> actions.onSendToBoard?.let {
            ClipTextActionIcon(Icons.Outlined.CloudUpload, stringResource(R.string.ime_clip_send_to_board), tint, it)
        }
        ClipHoldAction.SEND_TO_PROFILE -> actions.onSendToProfile?.let {
            ClipTextActionIcon(Icons.Outlined.WorkOutline, stringResource(R.string.ime_clip_send_to_profile), tint, it)
        }
        ClipHoldAction.MOVE_TO_CLIPBOARD -> actions.onMoveTo?.let {
            ClipTextActionIcon(Icons.Outlined.Inventory2, stringResource(R.string.ime_clip_move_to_clipboard), tint, it)
        }
        ClipHoldAction.SELECT -> actions.onPick?.let {
            ClipTextActionIcon(Icons.Outlined.Checklist, stringResource(R.string.ime_clip_select), tint, it)
        }
        ClipHoldAction.REORDER -> actions.onReorder?.let {
            ClipTextActionIcon(Icons.Outlined.Reorder, stringResource(R.string.ime_clip_reorder), tint, it)
        }
        ClipHoldAction.MOVE_TOP -> actions.onMoveTop?.let {
            ClipTextActionIcon(Icons.Outlined.VerticalAlignTop, stringResource(R.string.ime_clip_move_top), tint, it)
        }
        ClipHoldAction.SHOW_IN_HISTORY -> actions.onJump?.let {
            ClipTextActionIcon(Icons.Outlined.History, stringResource(R.string.ime_clip_show_in_history), tint, it)
        }
        ClipHoldAction.KEEP_ONLY -> actions.onKeepOnly?.let {
            ClipTextActionIcon(Icons.Outlined.ContentCopy, stringResource(R.string.ime_clip_keep_only), tint, it)
        }
        ClipHoldAction.EDIT -> actions.onEdit?.let {
            ClipTextActionIcon(Icons.Outlined.Edit, stringResource(R.string.ime_clip_edit), tint, it)
        }
        ClipHoldAction.TAGS -> actions.onTags?.let {
            ClipTextActionIcon(Icons.Outlined.Sell, stringResource(R.string.ime_clip_tags), tint, it)
        }
        ClipHoldAction.NAME -> actions.onName?.let {
            ClipTextActionIcon(Icons.Outlined.DriveFileRenameOutline, stringResource(R.string.ime_clip_name), tint, it)
        }
        ClipHoldAction.QR -> actions.onQr?.let {
            ClipTextActionIcon(Icons.Outlined.QrCode2, stringResource(R.string.ime_clip_qr), tint, it)
        }
        ClipHoldAction.WEB_SEARCH -> actions.onWebSearch?.let {
            ClipTextActionIcon(Icons.Outlined.Search, stringResource(R.string.ime_clip_search_web), tint, it)
        }
        ClipHoldAction.WIKIPEDIA -> actions.onWikipedia?.let {
            ClipTextActionIcon(Icons.AutoMirrored.Outlined.MenuBook, stringResource(R.string.ime_clip_search_wikipedia), tint, it)
        }
        ClipHoldAction.OPEN_LINK -> actions.onOpenLink?.let {
            ClipTextActionIcon(Icons.AutoMirrored.Outlined.OpenInNew, stringResource(R.string.ime_clip_open_link), tint, it)
        }
        ClipHoldAction.COMPOSE_EMAIL -> actions.onComposeEmail?.let {
            ClipTextActionIcon(Icons.Outlined.Mail, stringResource(R.string.ime_clip_compose_email), tint, it)
        }
        ClipHoldAction.EXTRACT -> actions.onExtractParts?.let {
            ClipTextActionIcon(Icons.Outlined.ContentCut, stringResource(R.string.ime_clip_extract_parts), tint, it)
        }
        ClipHoldAction.PIN -> actions.onTogglePin?.let {
            ClipTextActionIcon(
                if (item.pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                stringResource(if (item.pinned) R.string.ime_clip_unpin else R.string.ime_clip_pin),
                tint,
                it,
            )
        }
        ClipHoldAction.DELETE -> actions.onDelete?.let {
            ClipTextActionIcon(Icons.Outlined.Delete, stringResource(CommonR.string.common_delete), MaterialTheme.colorScheme.error, it)
        }
        ClipHoldAction.ASK_AI -> actions.onAskAi?.let {
            ClipTextActionIcon(Icons.Outlined.AutoAwesome, stringResource(R.string.ime_selection_ask_ai), tint, it)
        }
        ClipHoldAction.SAVE_NOTE -> actions.onSaveNote?.let {
            ClipTextActionIcon(Icons.Outlined.StickyNote2, stringResource(R.string.ime_clip_save_note), tint, it)
        }
        ClipHoldAction.ADD_TODO -> actions.onAddTodo?.let {
            ClipTextActionIcon(Icons.Outlined.PlaylistAdd, stringResource(R.string.ime_clip_add_todo), tint, it)
        }
        // A picture's own, in [ClipInfoPopup]: a text clip has none of them.
        ClipHoldAction.VIEW_IMAGE, ClipHoldAction.SHARE_IMAGE, ClipHoldAction.TRANSLATE_IMAGE,
        ClipHoldAction.EXTRACT_TEXT, ClipHoldAction.SEND_STICKER -> Unit
    }
}

/** One icon in the clip popups' action rows: the glyph says what it does, TalkBack says it in words. */
@Composable
internal fun ClipTextActionIcon(icon: ImageVector, description: String, tint: Color, onClick: () -> Unit) {
    IconHint(description) {
        IconButton(onClick = onClick, modifier = Modifier.size(36.dp)) {
            Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(19.dp))
        }
    }
}

/**
 * Ask AI on a held clip (#1929): its text to the AI chat, named by the clip's
 * name or its first line, while the AI tool is usable. Null for a picture, a
 * file or a secret, and while the AI tool is off or the phone is locked.
 */
@Composable
private fun clipAskAi(item: ClipItem, onDismiss: () -> Unit): (() -> Unit)? {
    val tools = LocalSelectionTools.current
    val name = item.shownName.ifEmpty { item.text.trim().lineSequence().firstOrNull().orEmpty().take(ClipAskNameChars) }
    val label = stringResource(R.string.ime_ask_ai_label_clip, name)
    if (!tools.askAi || !item.kind.isTextual || item.sensitive || item.text.isBlank()) return null
    return { onDismiss(); tools.onAiChat(AiChatAction.AskAbout(item.text, label, fromSelection = false)) }
}

/** How much of a clip's first line names it in the AI chat, when it has no name of its own. */
private const val ClipAskNameChars = 40

/**
 * [text] cut into pieces of at most [max] characters for [ClipFullTextPopup]'s
 * lazy list: at the last line break inside the limit, else the last space,
 * else at the limit itself, one character early rather than between the two
 * halves of a surrogate pair. The break a piece ends on is dropped, since the
 * next piece starts on a line of its own anyway. Empty text is one empty piece.
 */
internal fun clipTextChunks(text: String, max: Int = ClipTextChunkChars): List<String> {
    if (text.length <= max) return listOf(text)
    val out = ArrayList<String>()
    var start = 0
    while (start < text.length) {
        var end = minOf(start + max, text.length)
        var next = end
        if (end < text.length) {
            val newline = text.lastIndexOf('\n', end - 1)
            val space = text.lastIndexOf(' ', end - 1)
            when {
                newline > start -> { end = newline; next = newline + 1 }
                space > start -> { end = space; next = space + 1 }
                Character.isHighSurrogate(text[end - 1]) -> { end--; next = end }
            }
        }
        out += text.substring(start, end)
        start = next
    }
    return out
}

/** [text] with every web address in it set in [color] and underlined. */
internal fun withLinksMarked(text: String, color: Color): AnnotatedString = buildAnnotatedString {
    append(text)
    for (match in WebAddress.findAll(text)) {
        val end = match.range.last + 1 - match.value.takeLastWhile { it in TrailingPunctuation }.length
        addStyle(
            SpanStyle(color = color, textDecoration = TextDecoration.Underline),
            match.range.first,
            end,
        )
    }
}

/** An http(s) address or one starting with www., up to the next space. */
private val WebAddress = Regex("""(?i)\b(?:https?://|www\.)[^\s<>"]+""")

/** What a sentence leaves stuck to the end of an address it ends on. */
private const val TrailingPunctuation = ".,;:!?)]}'\""

/** How much text one item of [ClipFullTextPopup]'s list holds. */
internal const val ClipTextChunkChars = 2_000

/** [ClipFullTextPopup]'s size: most of a phone's width, and a few paragraphs tall. */
private val ClipFullTextMaxWidth = 440.dp

/** The height of a card's pin and delete circles ([ClipActionCircle]), kept while they are away (#1354). */
private val ClipActionHeight = 30.dp
private val ClipFullTextMaxHeight = 320.dp

/**
 * A clip's body by kind; [maxLines] bounds plain text, the one body that can
 * run on. [hold] says how text is set: its line height (#612), and whether a
 * link is drawn as one or as the plain text it is.
 */
@Composable
private fun ClipBody(item: ClipItem, maxLines: Int, hold: ClipHold) {
    when {
        // A masked secret outranks every other body: the point is that its
        // content is not on screen.
        item.sensitive && item.kind.isTextual -> ClipSensitiveBody(item)
        item.kind == ClipKind.IMAGE -> ClipThumbnail(item)
        item.kind == ClipKind.VIDEO -> ClipVideoBody(item)
        item.kind == ClipKind.FILE || item.kind == ClipKind.FOLDER -> ClipFileBody(item)
        // With Keep formatting off a link is plain text too (#612): no colour,
        // no underline, no icon taking the first line's room. A fetched
        // preview is still the link's, since previews were asked for.
        item.kind == ClipKind.LINK && !(hold.plainLinks && item.linkPreview?.let { it.failed || it.isEmpty } != false) ->
            ClipLinkBody(item, maxLines, hold.lineHeight)
        else -> {
            // A clip that is one colour code (#fff, rgb(…), hsl(…), 0xAARRGGBB)
            // wears the colour as a square before the code. parse() turns down
            // anything over 40 characters before reading it, so a long clip
            // costs nothing here.
            val colour = remember(item.text) { ColourCodes.parse(item.text) }
            // Code in monospace, coloured when its language is known, Markdown
            // formatted and a LaTeX formula drawn (#1841); not with Keep formatting off, which asks for
            // every clip as the plain text it is.
            val shape = remember(item.text, hold.plainLinks) {
                if (hold.plainLinks || colour != null) null else CodeSniff.of(item.text)
            }
            if (shape is CodeSniff.Formula) {
                ClipFormulaBody(shape.latex, maxLines, hold.lineHeight, MaterialTheme.colorScheme.onSurface)
                return
            }
            if (shape != null) {
                ClipFormattedBody(item, shape, maxLines, hold)
                return
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (colour != null) ClipColourSwatch(colour.argb, Modifier.padding(end = 6.dp))
                // Cut before layout: a paragraph is measured whole however few lines
                // are drawn, and one clip can be a whole document.
                Text(
                    text = remember(item.text, maxLines) { clipPreviewText(item.text, maxLines) },
                    maxLines = maxLines,
                    overflow = TextOverflow.Ellipsis,
                    fontSize = 13.sp,
                    // Set, not inherited: Material's body line height is nearly twice
                    // this size, which is what spread a three-line clip over five (#612).
                    lineHeight = hold.lineHeight,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

/**
 * A code or Markdown clip's card body: [maxLines] of it, cut before layout
 * like plain text. Code keeps its lines whole and clips them at the card's
 * edge rather than wrapping where the language never would.
 */
@Composable
private fun ClipFormattedBody(item: ClipItem, shape: CodeSniff.Shape, maxLines: Int, hold: ClipHold) {
    val ink = MaterialTheme.colorScheme.onSurface
    val dark = ink.luminance() > 0.5f
    val accent = LocalKbTheme.current.accent
    val text = remember(item.text, maxLines, shape, dark, accent) {
        val preview = clipPreviewText(item.text, maxLines)
        when (shape) {
            CodeSniff.Markdown -> markdownPreview(preview, accent, ink.copy(alpha = 0.6f), ink.copy(alpha = 0.08f), codeFontFamily())
            is CodeSniff.Code -> clipCodeText(preview, shape.language, dark)
            // Drawn by ClipFormulaBody instead.
            is CodeSniff.Formula -> AnnotatedString(preview)
        }
    }
    val code = shape is CodeSniff.Code
    // One line of code (a JSON blob, a command, a query) wraps, or the card
    // would show its first few words; more lines keep their shape.
    val oneLine = remember(item.text) { item.text.trim().indexOf('\n') < 0 }
    Text(
        text = text,
        maxLines = maxLines,
        overflow = if (code && !oneLine) TextOverflow.Clip else TextOverflow.Ellipsis,
        softWrap = !code || oneLine,
        fontSize = if (code) 12.sp else 13.sp,
        fontFamily = if (code) codeFontFamily() else null,
        lineHeight = hold.lineHeight,
        color = ink,
    )
}

/**
 * The colour a colour-code clip names, as a small rounded square. The hairline
 * keeps a colour close to the card's own (white on a light theme, black on a
 * dark one) from vanishing into it.
 */
@Composable
private fun ClipColourSwatch(argb: Int, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(4.dp)
    Box(
        modifier = modifier
            .size(16.dp)
            .clip(shape)
            .background(Color(argb))
            .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f), shape),
    )
}

/**
 * The mark on a clip while clips are being picked (#612): a filled tick on a
 * picked one, an empty ring on the rest, in the clip's top corner.
 */
@Composable
private fun ClipPickMark(picked: Boolean, modifier: Modifier = Modifier) {
    val description = stringResource(if (picked) R.string.ime_clip_picked_desc else R.string.ime_clip_not_picked_desc)
    Box(
        modifier = modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(if (picked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest)
            .clearAndSetSemantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (picked) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = if (picked) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * The pin and delete circles, in that order, with the shortcut between them
 * (#612): the edited mark on a clip that was edited (#576), or the button the
 * user chose, to the right of the pin.
 */
@Composable
private fun ClipActions(item: ClipItem, hold: ClipHold, callbacks: ClipboardFieldCallbacks) {
    ClipActionCircle(
        icon = if (item.pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
        description = stringResource(if (item.pinned) R.string.ime_clip_unpin else R.string.ime_clip_pin),
        tint = if (item.pinned) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.onSurfaceVariant,
    ) { callbacks.onPin(item) }
    if (clipShortcut(item, hold)) ClipShortcutButton(item, hold, callbacks)
    ClipActionCircle(
        icon = Icons.Outlined.Delete,
        description = stringResource(CommonR.string.common_delete),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
    ) { callbacks.onDelete(item) }
}

/** Whether [item] shows a shortcut, by the setting (#612): only where it has something to do. */
private fun clipShortcut(item: ClipItem, hold: ClipHold): Boolean = clipViewShortcut(item, hold) || when (hold.shortcut) {
    ClipCardShortcut.EDITED_MARK -> item.editedAt != null
    ClipCardShortcut.NONE -> false
    ClipCardShortcut.EDIT -> (item.clipEditable || item.takesCaption) && hold.picked == null
    ClipCardShortcut.SELECT -> hold.picked == null && !item.isNote
    ClipCardShortcut.QR -> clipQrable(item) && hold.picked == null
}

/**
 * [clipShortcut] as it reads while no clips are picked: what a card keeps the
 * room of while they are (#1354), when its shortcut steps aside for picking.
 */
private fun clipShortcutUnpicked(item: ClipItem, hold: ClipHold): Boolean =
    (hold.imageView && item.kind == ClipKind.IMAGE) || when (hold.shortcut) {
        ClipCardShortcut.EDITED_MARK -> item.editedAt != null
        ClipCardShortcut.NONE -> false
        ClipCardShortcut.EDIT -> item.clipEditable || item.takesCaption
        ClipCardShortcut.SELECT -> !item.isNote
        ClipCardShortcut.QR -> clipQrable(item)
    }

/** A picture's own shortcut (#612), View, which takes the place of the text clips' one on it. */
private fun clipViewShortcut(item: ClipItem, hold: ClipHold): Boolean =
    hold.imageView && item.kind == ClipKind.IMAGE && hold.picked == null

/** Whether [item] can be shown as a QR code (#766): text the panel shows, so not a secret's. */
private fun clipQrable(item: ClipItem): Boolean = item.kind.isTextual && !item.sensitive && item.text.isNotBlank()

/** The shortcut [clipShortcut] said [item] shows. */
@Composable
private fun ClipShortcutButton(item: ClipItem, hold: ClipHold, callbacks: ClipboardFieldCallbacks) {
    // The glyph alone, the edited mark's size (#612): in a circle it was
    // twice the mark's height, and switching between the two moved the card.
    if (clipViewShortcut(item, hold)) {
        ClipShortcutGlyph(Icons.Outlined.Visibility, stringResource(R.string.ime_clip_view_image)) {
            callbacks.actions.onViewImage(item)
        }
        return
    }
    when (hold.shortcut) {
        ClipCardShortcut.EDIT -> ClipShortcutGlyph(
            Icons.Outlined.Edit,
            stringResource(if (item.takesCaption) R.string.ime_clip_caption else R.string.ime_clip_edit),
        ) {
            callbacks.actions.onEdit(item)
        }
        ClipCardShortcut.SELECT -> ClipShortcutGlyph(Icons.Outlined.Checklist, stringResource(R.string.ime_clip_select)) {
            hold.onPick()
        }
        ClipCardShortcut.QR -> ClipShortcutGlyph(Icons.Outlined.QrCode2, stringResource(R.string.ime_clip_qr)) {
            callbacks.actions.onQr(item)
        }
        else -> ClipEditedMark()
    }
}

/**
 * A card's shortcut button as a bare glyph, the size [ClipEditedMark] is. The
 * touch target is still a finger's: Compose widens a small target's touches
 * to the minimum without making it take more room.
 */
@Composable
private fun ClipShortcutGlyph(icon: ImageVector, description: String, onClick: () -> Unit) {
    IconHint(description) {
        Icon(
            icon,
            contentDescription = description,
            modifier = Modifier
                .size(ClipMarkSize)
                .clip(CircleShape)
                .clickable(onClick = onClick),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The edited mark's glyph, and the shortcut glyphs that share its place. */
private val ClipMarkSize = 15.dp

/**
 * The mark on a clip whose text was edited (#576): the edit glyph alone, with
 * no circle under it, so it does not read as one more button. Nothing happens
 * on a press; when the edit was is in the clip's details.
 */
@Composable
private fun ClipEditedMark() {
    val description = stringResource(R.string.ime_clip_info_edited)
    Icon(
        Icons.Outlined.Edit,
        contentDescription = null,
        modifier = Modifier
            .size(15.dp)
            .clearAndSetSemantics { contentDescription = description },
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * A clip's number, as a small filled tag. Filled with the accent so it reads
 * as a label the keyboard put there and never as part of the clip's text.
 */
@Composable
private fun ClipNumberBadge(number: Int, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.ime_clip_number_desc, number)
    Box(
        modifier = modifier
            .heightIn(min = 20.dp)
            .widthIn(min = 20.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .clearAndSetSemantics { contentDescription = description }
            .padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            number.toString(),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}

/**
 * One history card: body by kind, then the number, the pin, the edited mark
 * (#576) and the delete circle along the bottom. The number rides the row the circles already
 * take, so turning numbering on never makes a card taller. With [buttons] off
 * (#414) the row goes too, on any card it would have left empty.
 */
@Composable
private fun ClipCard(
    item: ClipItem,
    number: Int?,
    lines: Int,
    time: String?,
    focused: Boolean,
    outlined: Boolean,
    marked: Boolean,
    buttons: Boolean,
    hold: ClipHold,
    callbacks: ClipboardFieldCallbacks,
    /** The buttons' row keeps its height while [buttons] are away for picking (#1354). */
    buttonRoom: Boolean = buttons,
) {
    var showInfo by remember { mutableStateOf(false) }
    Box(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                // The whole column, whatever the text: the swipe wrapper is a plain
                // Box and hands its child no minimum width, so a clip of one short
                // word shrank to it and the grid looked broken (#414).
                .fillMaxWidth()
                .clipSurface(LocalKbTheme.current, item, focused, outlined, callbacks, marked) { showInfo = true }
                // An image card insets less: the picture is the content.
                .padding(if (item.kind == ClipKind.IMAGE || item.kind == ClipKind.VIDEO) 5.dp else 10.dp),
        ) {
            if (showInfo) ClipHoldPopup(item, hold, callbacks) { showInfo = false }
            ClipNamedBody(item, lines, hold, gap = 3.dp)
            if (item.tags.isNotEmpty()) ClipTagsLine(item, hold, callbacks, Modifier.padding(top = 4.dp))
            val icons = hold.icons && hold.entities.isNotEmpty()
            val tag = item.kind == ClipKind.HTML && hold.typeTag
            // Per card: one clip may still have a number or a time to show while
            // the next, pinned and unnumbered, has nothing left for the row.
            val shortcut = clipShortcut(item, hold)
            // The app it was copied from, as that app's icon (#970).
            val appIcon = rememberFloatingAppIcon(item.sourcePackage, ClipSourceIconDp)
            // While clips are picked (#1354), what steps aside for the picking
            // keeps its room: the buttons, the icons of the parts found in the
            // clip, and the shortcut. A card that lost any of them came back
            // shorter, with the buttons off too, and the packed grid moved
            // every card under it into another column.
            val picking = hold.picked != null
            val iconsAway = picking && hold.iconsRoom && hold.entities.isNotEmpty()
            val shortcutAway = picking && !shortcut && clipShortcutUnpicked(item, hold)
            val keep = when {
                (!buttons && buttonRoom) || iconsAway -> ClipActionHeight
                shortcutAway -> ClipMarkSize
                else -> null
            }
            val footer = buttons || keep != null || number != null || time != null || tag || icons || shortcut ||
                appIcon != null || hold.shelfName != null
            if (footer) Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (number != null) ClipNumberBadge(number)
                if (appIcon != null) ClipSourceIcon(appIcon, item.sourceApp)
                hold.shelfName?.let { ClipShelfLabel(it, Modifier.weight(1f, fill = false)) }
                if (tag) {
                    Text(
                        stringResource(R.string.ime_clip_type_rich_text),
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
                if (time != null) ClipTimeText(time, Modifier.weight(1f, fill = false))
                Spacer(Modifier.weight(1f))
                if (icons) ClipEntityIcons(hold.entities, callbacks)
                // Without the buttons there is no pin to sit beside; the
                // shortcut, or the mark, stays.
                if (buttons) ClipActions(item, hold, callbacks) else if (shortcut) ClipShortcutButton(item, hold, callbacks)
                // As tall as what it stands in for (#1354).
                if (keep != null) Spacer(Modifier.height(keep))
            }
        }
        hold.picked?.let { ClipPickMark(it, Modifier.align(Alignment.TopEnd).padding(5.dp)) }
    }
}

/**
 * The lines [item]'s card or row shows of its text or its caption: [lines],
 * the preview setting's, or its whole text when the user asked for that from its hold popup (#612).
 * Whole still means up to [CLIP_PREVIEW_CHAR_CAP] characters, cut before
 * layout as every preview is; the hold popup reads on past that. Not for a
 * secret's text, which is masked whatever the clip asks.
 */
private fun clipShownLines(item: ClipItem, lines: Int): Int =
    if (item.expanded && (item.takesCaption || !item.sensitive)) Int.MAX_VALUE else lines

/** The source app's icon, small, at the head of a card's or a row's footer (#970). */
@Composable
private fun ClipSourceIcon(icon: ImageBitmap, label: String?) {
    Image(
        bitmap = icon,
        contentDescription = label,
        modifier = Modifier.size(ClipSourceIconDp.dp),
    )
}

private const val ClipSourceIconDp = 14

/**
 * What was found in one clip, as an icon per kind with a count once there is
 * more than one (#472): the strip's chips folded onto the card they came from.
 * A press opens the parts to pick from; a kind with one part pastes it.
 */
@Composable
private fun ClipEntityIcons(entities: List<ClipEntity>, callbacks: ClipboardFieldCallbacks) {
    var picking by remember { mutableStateOf<List<ClipEntity>?>(null) }
    picking?.let { shown ->
        ClipExtractPopup(shown, onPick = { picking = null; callbacks.onEntity(it) }, onDismiss = { picking = null })
    }
    // One button a kind, and one a detect of the user's (#612), named after it.
    for ((group, ofKind) in entities.groupBy { it.kind to it.label }) {
        val kind = group.first
        val label = group.second ?: stringResource(kind.labelRes)
        Box {
            ClipActionCircle(
                icon = clipEntityIcon(kind),
                description = label,
                tint = MaterialTheme.colorScheme.primary,
            ) {
                if (ofKind.size == 1) callbacks.onEntity(ofKind.single()) else picking = ofKind
            }
            if (ofKind.size > 1) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 4.dp, y = (-4).dp)
                        .heightIn(min = 14.dp)
                        .widthIn(min = 14.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .padding(horizontal = 3.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        ofKind.size.toString(),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
        }
    }
}

/** The icon each kind of fragment wears, here and on the strip's chips. */
internal fun clipEntityIcon(kind: ClipEntityKind): ImageVector = when (kind) {
    ClipEntityKind.OTP -> Icons.Outlined.Password
    ClipEntityKind.PHONE -> Icons.Outlined.Phone
    ClipEntityKind.EMAIL -> Icons.Outlined.Mail
    ClipEntityKind.URL -> Icons.Outlined.Link
    ClipEntityKind.PLACE -> Icons.Outlined.Place
    ClipEntityKind.CUSTOM -> Icons.Outlined.Tag
}

/**
 * The parts found in a clip, in sections by kind (#472): links, phone numbers,
 * codes. A press on one pastes it, or copies it with "Copy picked parts" on.
 */
@Composable
private fun ClipExtractPopup(entities: List<ClipEntity>, onPick: (ClipEntity) -> Unit, onDismiss: () -> Unit) {
    val kb = LocalKbTheme.current
    Popup(
        popupPositionProvider = rememberAboveAnchorPopup(flipBelow = true),
        onDismissRequest = onDismiss,
    ) {
        GlassPopupBackdrop(kb, FrostSurface.MENUS)
        Surface(
            shape = kb.menuShape(),
            color = kb.popupFill(FrostSurface.MENUS),
            border = kb.popupSurfaceBorder(),
            shadowElevation = elevationFor(kb.menuShapeKind, 6.dp),
            modifier = Modifier
                .onScreenSize()
                .padding(horizontal = 8.dp)
                .widthIn(min = 200.dp, max = ClipFullTextMaxWidth)
                .frostGlass(kb, kb.menuShape(), FrostSurface.MENUS),
        ) {
            LazyColumn(
                modifier = Modifier.heightIn(max = ClipFullTextMaxHeight),
                contentPadding = PaddingValues(vertical = 8.dp),
            ) {
                // Links first, then numbers, then codes: the order the request
                // names them in, and the order they are looked at.
                // The user's own detects last, a section each under its name (#612).
                val sections = listOf(
                    ClipEntityKind.URL, ClipEntityKind.EMAIL, ClipEntityKind.PLACE,
                    ClipEntityKind.PHONE, ClipEntityKind.OTP, ClipEntityKind.CUSTOM,
                ).flatMap { kind ->
                    entities.filter { it.kind == kind }.groupBy { it.label }.map { (label, ofLabel) -> Triple(kind, label, ofLabel) }
                }
                for ((kind, label, ofKind) in sections) {
                    item(key = "header-${kind.name}-${label.orEmpty()}") {
                        Text(
                            label ?: stringResource(kind.sectionRes),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = kb.popupText.copy(alpha = 0.6f),
                            modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 2.dp),
                        )
                    }
                    // Where it is written too: a note lists an address each time it has it (#1588).
                    itemsIndexed(ofKind, key = { _, it -> "${it.key}@${it.start}" }) { index, entity ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPick(entity) }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                clipEntityIcon(kind),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = kb.accent,
                            )
                            Spacer(Modifier.width(10.dp))
                            // Counted within its section (#612), as the icon's badge counts them.
                            if (ofKind.size > 1) {
                                Text(
                                    (index + 1).toString(),
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    textAlign = TextAlign.End,
                                    color = kb.popupText.copy(alpha = 0.6f),
                                    modifier = Modifier.widthIn(min = if (ofKind.size > 9) 18.dp else 10.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(
                                entity.display,
                                fontSize = 14.sp,
                                color = kb.popupText,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** A section heading in [ClipExtractPopup]. */
private val ClipEntityKind.sectionRes: Int
    get() = when (this) {
        ClipEntityKind.URL -> R.string.ime_clip_extract_links
        ClipEntityKind.PHONE -> R.string.ime_clip_extract_phones
        ClipEntityKind.EMAIL -> R.string.ime_clip_extract_emails
        ClipEntityKind.OTP -> R.string.ime_clip_extract_codes
        ClipEntityKind.PLACE -> R.string.ime_clip_extract_places
        ClipEntityKind.CUSTOM -> R.string.ime_clip_extract_custom
    }

/**
 * One history row of the list view: the number, the clip across the full
 * width, and the pin and delete circles at the end ([buttons], #414). Text
 * gets three lines rather than a card's six — a list is for scanning many
 * clips — and a picture is a thumbnail at the start of the row rather than the
 * whole row.
 */
@Composable
private fun ClipRow(
    item: ClipItem,
    number: Int?,
    lines: Int,
    time: String?,
    focused: Boolean,
    outlined: Boolean,
    marked: Boolean,
    buttons: Boolean,
    hold: ClipHold,
    callbacks: ClipboardFieldCallbacks,
) {
    var showInfo by remember { mutableStateOf(false) }
    val visual = item.kind == ClipKind.IMAGE || item.kind == ClipKind.VIDEO
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clipSurface(LocalKbTheme.current, item, focused, outlined, callbacks, marked) { showInfo = true }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (showInfo) ClipHoldPopup(item, hold, callbacks) { showInfo = false }
        hold.picked?.let { ClipPickMark(it) }
        if (number != null) ClipNumberBadge(number)
        rememberFloatingAppIcon(item.sourcePackage, ClipSourceIconDp)?.let { ClipSourceIcon(it, item.sourceApp) }
        hold.shelfName?.let { ClipShelfLabel(it) }
        if (visual) {
            // Width-bound, so the picture keeps its own shape at thumbnail
            // size, and height-capped so a portrait shot stays a row.
            Box(
                modifier = Modifier
                    .width(ListThumbnailWidth)
                    .heightIn(max = ListThumbnailMaxHeight)
                    .clip(RoundedCornerShape(8.dp)),
            ) { ClipBody(item, maxLines = lines, hold = hold) }
            Column(modifier = Modifier.weight(1f)) {
                ClipNameText(item, Modifier.padding(bottom = 2.dp))
                ClipCaptionText(item, lines, hold)
                // The picture says what it is; a caption takes the word's place.
                if (item.caption.isEmpty()) Text(
                    stringResource(
                        if (item.kind == ClipKind.IMAGE) R.string.ime_clip_type_image else R.string.ime_clip_type_video,
                    ),
                    fontSize = 11.sp,
                    maxLines = 1,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (time != null) ClipTimeText(time, Modifier.padding(top = 2.dp))
            }
        } else {
            Column(modifier = Modifier.weight(1f)) {
                ClipNamedBody(item, lines, hold, gap = 2.dp)
                if (item.tags.isNotEmpty()) ClipTagsLine(item, hold, callbacks, Modifier.padding(top = 2.dp))
                if (item.kind == ClipKind.HTML && hold.typeTag) {
                    Text(
                        stringResource(R.string.ime_clip_type_rich_text),
                        fontSize = 10.sp,
                        maxLines = 1,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                if (time != null) ClipTimeText(time, Modifier.padding(top = 2.dp))
            }
        }
        val icons = hold.icons && hold.entities.isNotEmpty()
        val shortcut = clipShortcut(item, hold)
        if (buttons || icons || shortcut) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (icons) ClipEntityIcons(hold.entities, callbacks)
                if (buttons) ClipActions(item, hold, callbacks) else if (shortcut) ClipShortcutButton(item, hold, callbacks)
            }
        }
    }
}

/**
 * A card's or a row's name, and [item]'s body [gap] under it. A note has no
 * name: its title goes in that place (#612), and its body starts after it.
 * A screen reader still reads the title and the text as one, the way the
 * card's text had them, and doesn't call the title a clip's name.
 */
@Composable
private fun ClipNamedBody(item: ClipItem, lines: Int, hold: ClipHold, gap: Dp) {
    val face = remember(item, hold.noteTitle) {
        if (hold.noteTitle.isEmpty()) null else NoteClips.face(item, hold.noteTitle)
    }
    if (face == null) {
        ClipNameText(item, Modifier.padding(bottom = gap))
        ClipBody(item, maxLines = clipShownLines(item, lines), hold = hold)
        // A picture's card insets half what a text clip's does, so the caption makes up the rest.
        val side = if (item.kind == ClipKind.IMAGE || item.kind == ClipKind.VIDEO) 5.dp else 0.dp
        ClipCaptionText(item, lines, hold, Modifier.padding(start = side, end = side, top = 5.dp))
        return
    }
    val body = remember(item, face) { item.copy(text = face.body) }
    Column(modifier = Modifier.semantics(mergeDescendants = true) {}) {
        if (face.title.isNotEmpty()) {
            ClipTitleText(face.title, Modifier.padding(bottom = gap), MaterialTheme.colorScheme.onSurface, maxLines = 1)
        }
        ClipBody(body, maxLines = clipShownLines(item, lines), hold = hold)
    }
}

/**
 * What the user wrote under [item], a picture or a file (#612), set as a text
 * clip's words are and cut to the same [lines]; nothing without a caption.
 */
@Composable
private fun ClipCaptionText(item: ClipItem, lines: Int, hold: ClipHold, modifier: Modifier = Modifier) {
    if (item.caption.isEmpty()) return
    val shown = clipShownLines(item, lines)
    Text(
        text = remember(item.caption, shown) { clipPreviewText(item.caption, shown) },
        maxLines = shown,
        overflow = TextOverflow.Ellipsis,
        fontSize = 13.sp,
        lineHeight = hold.lineHeight,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier,
    )
}

/**
 * What the user calls [item], as a title over its body; nothing for a clip
 * with no name, or whose name would show what its mask hides ([shownName]).
 * A screen reader says it is a name, so it is not taken for the clip's text.
 */
@Composable
private fun ClipNameText(
    item: ClipItem,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
    maxLines: Int = 1,
) {
    val name = item.shownName
    if (name.isEmpty()) return
    val description = stringResource(R.string.ime_clip_name_desc, name)
    ClipTitleText(name, modifier.clearAndSetSemantics { contentDescription = description }, color, maxLines)
}

/** A clip's name or a note's title, over its body. */
@Composable
private fun ClipTitleText(title: String, modifier: Modifier, color: Color, maxLines: Int) {
    Text(
        title,
        fontSize = 13.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        color = color,
        modifier = modifier,
    )
}

/**
 * A clip's tags (#612), on one line under its body, each with its `#`, in the
 * accent. The line scrolls sideways when the tags run past the card; a tag
 * held and moved along it goes to a new place in the clip's order, and a tap
 * on one shows the clips with that tag. Static where the clip is only shown.
 */
@Composable
private fun ClipTagsLine(item: ClipItem, hold: ClipHold?, callbacks: ClipboardFieldCallbacks?, modifier: Modifier = Modifier) {
    val accent = LocalKbTheme.current.accent
    val tag: @Composable (String, Boolean) -> Unit = { name, lifted ->
        Text(
            "#$name",
            fontSize = 11.sp,
            lineHeight = 13.sp,
            fontWeight = if (lifted) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            color = accent,
        )
    }
    // Picking clips is all a tap does then.
    if (callbacks == null || hold == null || hold.picked != null) {
        Row(modifier = modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (name in item.tags) tag(name, false)
        }
        return
    }
    DragTagRow(
        tags = item.tags,
        onMove = { callbacks.actions.onTagsReorder(item, it) },
        modifier = modifier,
        spacing = 8.dp,
        onTap = hold.onTagTap,
        tag = tag,
    )
}

/** A clip's time label, in the rich-text tag's small muted type. */
@Composable
private fun ClipTimeText(time: String, modifier: Modifier = Modifier) {
    Text(
        time,
        fontSize = 10.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

/**
 * The time [item] shows under [label] at [now], or null for none: how long ago
 * it was copied, or how long it has left by the same rule the store prunes by
 * ([expiresAt]). A pinned clip, or one history keeps forever, has no time left
 * to show.
 */
@Composable
private fun clipTimeText(item: ClipItem, label: ClipTimeLabel, clipboard: ClipboardSettings, now: Long): String? =
    when (label) {
        ClipTimeLabel.OFF -> null
        ClipTimeLabel.COPIED -> android.text.format.DateUtils.getRelativeTimeSpanString(
            item.timestamp,
            now,
            android.text.format.DateUtils.MINUTE_IN_MILLIS,
            android.text.format.DateUtils.FORMAT_ABBREV_RELATIVE,
        ).toString()
        ClipTimeLabel.EXPIRES -> {
            val sensitiveLeash = if (clipboard.sensitiveHandling == SensitiveClipHandling.SHORT_LIVED) {
                clipboard.sensitiveExpiryMinutes * MinuteMs
            } else {
                0L
            }
            item.expiresAt(clipboard.expiryMinutes * MinuteMs, sensitiveLeash)?.let { at ->
                val minutes = ((at - now).coerceAtLeast(0L) + MinuteMs - 1) / MinuteMs
                when {
                    minutes < 60 -> minutes.coerceAtLeast(1L).toInt().let {
                        pluralStringResource(R.plurals.ime_clip_left_minutes, it, it)
                    }
                    minutes < 48 * 60 -> (minutes / 60).toInt().let {
                        pluralStringResource(R.plurals.ime_clip_left_hours, it, it)
                    }
                    else -> (minutes / (24 * 60)).toInt().let {
                        pluralStringResource(R.plurals.ime_clip_left_days, it, it)
                    }
                }
            }
        }
    }

private const val MinuteMs = 60_000L

/** How often the time labels are brought up to date while the panel is open. */
private const val ClipTimeTickMs = 30_000L

/** The history's bottom padding while the Undo bar covers its last few dp. */
internal val UndoBarClearance = 64.dp

/** How big a picture is drawn in a list row. */
private val ListThumbnailWidth = 96.dp
private val ListThumbnailMaxHeight = 80.dp

/** A pinned clip's outline, when that setting is on: thin, a hairline over the card's own edge. */
private val PinnedOutlineWidth = 1.5.dp

/** A picked clip's, or one Show in history went to (#612): thicker, in another colour, over a wash. */
private val MarkedOutlineWidth = 2.5.dp
private const val MarkedWashAlpha = 0.14f

/** The unpinned / pinned tabs' height. */
private val ClipTabHeight = 32.dp

/**
 * The grid / list switch. Its icon is the view a tap switches *to*, the way a
 * toolbar's view toggle reads, and it stands down with the history: with no
 * clips there is nothing to lay out either way.
 */
@Composable
private fun ClipboardViewField(
    state: KeyboardUiState,
    session: ClipboardPanelSession,
    callbacks: ClipboardFieldCallbacks,
) {
    val shown = state.clipboardItems.isNotEmpty()
    PanelFocusTarget(
        panel = PanelMode.CLIPBOARD,
        region = FocusRegion.ACTIONS,
        count = if (shown) 1 else 0,
        columns = 1,
        onActivate = { callbacks.actions.onViewToggle() },
    )
    if (!shown) return
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        ClipboardViewToggle(
            list = session.list,
            focused = state.focusedIndex(FocusRegion.ACTIONS) == 0,
            onToggle = callbacks.actions.onViewToggle,
        )
    }
}

/** The switch itself, a square in the search pill's own card style. */
@Composable
internal fun ClipboardViewToggle(
    list: Boolean,
    focused: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val kb = LocalKbTheme.current
    val shape = kb.cardShape()
    val description = stringResource(
        if (list) R.string.ime_clipboard_view_grid_desc else R.string.ime_clipboard_view_list_desc,
    )
    IconHint(description, modifier) {
        Box(
            modifier = Modifier
                // Square, and no taller than the pill beside it: a strip row is
                // shorter than 36 dp at small key heights, and the cell wins.
                .heightIn(max = 36.dp)
                .fillMaxHeight()
                .aspectRatio(1f)
                .clip(shape)
                .frostGlass(kb, shape, FrostSurface.CHIPS)
                .background(kb.chip)
                .chipBorder(kb, shape)
                .focusRing(focused, shape)
                .clickable(onClick = onToggle),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (list) Icons.Outlined.GridView else Icons.Outlined.ViewAgenda,
                contentDescription = description,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * The clip editor: a dialog in the panel's place, the keys back beneath it.
 *
 * Not a real text field — an input method has none of its own to raise — so
 * the keys type into the service's draft the way they type into the search
 * pill, and this draws that draft with its caret. Enter is a line break;
 * Save and Cancel are the dialog's own, and Back cancels too.
 */
@Composable
internal fun ClipEditDialog(
    state: KeyboardUiState,
    edit: ClipEdit,
    actions: ClipboardPanelActions,
    modifier: Modifier = Modifier,
) {
    // Nothing else in the panel is on screen, so no other region may keep a
    // ring on a card or a chip that is not drawn.
    for (region in listOf(FocusRegion.SEARCH, FocusRegion.CHIPS, FocusRegion.CATEGORIES, FocusRegion.RESULTS)) {
        PanelFocusTarget(panel = PanelMode.CLIPBOARD, region = region, count = 0, columns = 1, onActivate = {})
    }
    // The other editor for this clip (#612), at the end of the box: tags for
    // any clip, and its text, or a picture's caption, but not a secret's text.
    val clip = state.clipboardItems.firstOrNull { it.id == edit.id }
    // None beside a name, which is one line and done.
    val switchable = clip != null && !edit.name && (!edit.tags || clip.clipEditable || clip.takesCaption)
    val captioned = edit.caption || clip?.takesCaption == true
    // Saving an empty list takes the tags off (#612), and an empty name or
    // caption the name or the caption; an empty clip is never saved.
    val savable = !edit.text || edit.draft.isNotBlank()
    // Cancel, Save and that button, for a physical keyboard, whose Enter is a line break here.
    PanelFocusTarget(
        panel = PanelMode.CLIPBOARD,
        region = FocusRegion.ACTIONS,
        count = if (switchable) 3 else 2,
        columns = if (switchable) 3 else 2,
        onActivate = { index ->
            when (index) {
                0 -> actions.onEditCancel()
                1 -> actions.onEditSave()
                else -> actions.onEditSwitch()
            }
        },
    )
    val focused = state.focusedIndex(FocusRegion.ACTIONS)
    val kb = LocalKbTheme.current
    Box(modifier = modifier.padding(horizontal = 6.dp, vertical = 4.dp)) {
        Surface(
            shape = kb.menuShape(),
            color = kb.popupFill(FrostSurface.MENUS, onPane = false),
            border = kb.popupSurfaceBorder(),
            shadowElevation = elevationFor(kb.menuShapeKind, 4.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            Column(modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Outlined.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = kb.popupText.copy(alpha = 0.7f),
                    )
                    Spacer(Modifier.width(6.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            stringResource(
                                when {
                                    edit.tags -> R.string.ime_clip_tags_title
                                    edit.name -> R.string.ime_clip_name_title
                                    edit.caption -> R.string.ime_clip_caption
                                    edit.fresh -> R.string.ime_clip_new_title
                                    else -> R.string.ime_clip_edit_title
                                },
                            ),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            color = kb.popupText,
                        )
                        // Only once the draft has moved: until then nothing is lost.
                        if (edit.text && edit.rich && edit.draft.trim() != edit.original) {
                            Text(
                                stringResource(R.string.ime_clip_edit_rich_note),
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = kb.popupText.copy(alpha = 0.6f),
                            )
                        }
                    }
                    TextButton(
                        onClick = actions.onEditCancel,
                        modifier = Modifier.focusRing(focused == 0, RoundedCornerShape(18.dp)),
                    ) { Text(stringResource(CommonR.string.common_cancel)) }
                    TextButton(
                        onClick = actions.onEditSave,
                        enabled = savable,
                        modifier = Modifier.focusRing(focused == 1, RoundedCornerShape(18.dp)),
                    ) { Text(stringResource(R.string.ime_clip_edit_save), fontWeight = FontWeight.SemiBold) }
                }
                val fieldShape = RoundedCornerShape(8.dp)
                Row(
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .fillMaxWidth()
                        .weight(1f),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(fieldShape)
                            .frostGlass(kb, fieldShape, FrostSurface.CHIPS)
                            .background(kb.chip)
                            .chipBorder(kb, fieldShape)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        ClipEditText(
                            text = edit.draft,
                            placeholder = stringResource(
                                when {
                                    edit.tags -> R.string.ime_clip_tags_placeholder
                                    edit.name -> R.string.ime_clip_name_placeholder
                                    edit.caption -> R.string.ime_clip_caption_placeholder
                                    else -> R.string.ime_clip_edit_placeholder
                                },
                            ),
                            textColor = MaterialTheme.colorScheme.onSurface,
                            placeholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                // The strip under the box (#612): the tags other clips carry,
                // scrolling, and the switch between the text and the tags at
                // its end, a plain icon. Beside the box it took a column of
                // its own, in a thick frame.
                if (edit.tags || switchable) Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        ClipEditTagStrip(state, edit, actions)
                    }
                    if (switchable) {
                        val name = stringResource(
                            when {
                                !edit.tags -> R.string.ime_clip_edit_save_and_tags_desc
                                captioned -> R.string.ime_clip_edit_save_and_caption_desc
                                else -> R.string.ime_clip_edit_save_and_edit_desc
                            },
                        )
                        IconHint(name) {
                            IconButton(
                                onClick = actions.onEditSwitch,
                                enabled = savable,
                                modifier = Modifier.size(36.dp).focusRing(focused == 2, CircleShape),
                            ) {
                                Icon(
                                    if (edit.tags) Icons.Outlined.Edit else Icons.Outlined.Sell,
                                    contentDescription = name,
                                    tint = kb.popupText.copy(alpha = if (savable) 1f else 0.4f),
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The tags other clips already carry, under the tags editor (#612); nothing for the text's editor. */
@Composable
private fun ClipEditTagStrip(state: KeyboardUiState, edit: ClipEdit, actions: ClipboardPanelActions) {
    // The tags other clips already carry, a press away (#612),
    // so one spelling is used for one group.
    if (edit.tags) {
        val have = remember(edit.draft) {
            com.wasimaster.wmkeyboard.core.clipboard.parseClipTags(edit.draft).map { it.lowercase() }.toSet()
        }
        val order = state.settings.clipboard.tagOrder
        val all = remember(state.clipboardItems, order) { clipTagsIn(state.clipboardItems, order) }
        // The tags that match what is typed of the tag at the
        // caret come first (#612), so the one meant is at hand.
        val caret = LocalCaptureCaret.current.at
        val offered = remember(all, have, edit.draft, caret) {
            clipTagsForTyping(all.filter { it.lowercase() !in have }, edit.draft, caret)
        }
        if (offered.isNotEmpty()) {
            // Held and moved, a tag takes a new place here and in
            // the filter row (#612); the order is the one dragged
            // among every tag, the ones on this clip included.
            DragTagRow(
                tags = offered,
                onMove = { moved ->
                    val rest = all.filter { tag -> moved.none { it.equals(tag, ignoreCase = true) } }
                    actions.onTagOrder(moved + rest)
                },
                modifier = Modifier.padding(end = 6.dp),
                onTap = actions.onTagAdd,
            ) { tag, lifted ->
                ClipFilterChip(label = "#$tag", selected = lifted, icon = Icons.Outlined.Sell, gestures = false) {
                    actions.onTagAdd(tag)
                }
            }
        }
    }
}

/**
 * The draft with its caret, wrapped over as many lines as it takes and
 * scrolled to keep the caret in sight. A tap puts the caret under the finger.
 *
 * The one-line [SearchQueryText] asks the layout for an x; this asks it for
 * the caret's whole rectangle, which is what finds the right line. Both only
 * ever ask a layout of *this* text, never one a frame stale (#252).
 *
 * Shared with the AI panel's chat composer (#280), the keyboard's other
 * free-text field. That one passes a [modifier] that wraps its lines up to a
 * cap, where the clip editor fills the room it is given.
 */
@Composable
internal fun ClipEditText(
    text: String,
    placeholder: String,
    textColor: Color,
    placeholderColor: Color,
    modifier: Modifier = Modifier.fillMaxSize(),
    placeholderLines: Int = 1,
    /**
     * Room over and under the lines, which the focus switch in the corner does
     * not get: it puts a first line shorter than the switch level with it.
     */
    textInset: Dp = 0.dp,
) {
    val handle = LocalCaptureCaret.current
    val caret = handle.at.coerceIn(0, text.length)
    val scroll = rememberScrollState()
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val density = LocalDensity.current
    val fontSize = 14.sp
    // A selection in the draft (#352), as the one-line fields have it.
    val overlay = LocalSelectionOverlay.current
    val owner = remember { SelectionAnchor() }
    val selecting = handle.hasSelection && handle.selectionEnd <= text.length
    val latestHandle by rememberUpdatedState(handle)
    val latestText by rememberUpdatedState(text)
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    // Paste offered at the caret by a long press on no word, or on the empty
    // draft (#434).
    var caretBar by remember(text) { mutableStateOf(false) }
    // The gesture outlives this composition; it writes the bar of the text as it is now.
    val setCaretBar by rememberUpdatedState<(Boolean) -> Unit>({ caretBar = it })
    // The box the text is set in reaches the bottom of the field, not only of
    // the text (#612): a press on the empty part under a short clip, or in an
    // empty one, landed on nothing, so a long press there to paste did
    // nothing at all. There, the caret goes to the end and Paste is offered.
    // The focus switch sent the keys to the app's field (#665): faded, no
    // caret, and a tap on it (the service's caret tap) takes them back.
    val toApp = handle.toApp
    val switchShown = handle.onFocusSwitch != null
    // No caret while a span is selected: the highlight marks where typing lands.
    val caretShown = !selecting && !toApp
    val lit = rememberCaretBlink(caret to text, LocalKbTheme.current.reduceMotion, caretShown)
    BoxWithConstraints(modifier = modifier) {
        val fieldHeight = minHeight
        val switchSide = cornerSwitchSide()
        Box(
            modifier = Modifier
                .then(if (switchShown) Modifier.padding(end = switchSide + FieldSwitchGap) else Modifier)
                .then(if (toApp) Modifier.alpha(FieldToAppAlpha) else Modifier)
                .padding(vertical = textInset)
                .verticalScroll(scroll),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = fieldHeight)
                    // A tap, a double tap, a hold and a drag on either end of a
                    // selection, each the way a real field takes it (#612).
                    .fieldTextGestures(
                        key = Unit,
                        text = { latestText },
                        layout = { layout },
                        handle = { latestHandle },
                        setCaretBar = { setCaretBar(it) },
                        onHold = { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress) },
                        belowText = true,
                        overlay = overlay,
                    ),
            ) {
                Text(
                    text = text,
                    color = textColor,
                    fontSize = fontSize,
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
                        .fieldCaret(if (caretShown) caret else -1, text, textColor, lit) { layout },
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
                        text = if (toApp) stringResource(R.string.ime_capture_focus_app_hint) else placeholder,
                        color = placeholderColor,
                        fontSize = fontSize,
                        maxLines = placeholderLines,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
                val result = layout?.takeIf { it.layoutInput.text.text == text }
                if (caretShown && result != null) {
                    val rect = result.getCursorRect(caret.coerceIn(0, result.layoutInput.text.length))
                    // Keep the caret's line in view: typing at the end of a long
                    // clip, or a newline, would otherwise run off the bottom.
                    LaunchedEffect(rect.top, rect.bottom, scroll.viewportSize, scroll.maxValue) {
                        val viewport = scroll.viewportSize
                        if (viewport <= 0) return@LaunchedEffect
                        val margin = with(density) { 4.dp.toPx() }
                        val want = when {
                            rect.top - margin < scroll.value -> rect.top - margin
                            rect.bottom + margin > scroll.value + viewport -> rect.bottom + margin - viewport
                            else -> return@LaunchedEffect
                        }
                        scroll.scrollTo(want.roundToInt().coerceIn(0, scroll.maxValue))
                    }
                }
            }
        }
        // The focus switch (#665), in the corner the text leaves it.
        FieldFocusSwitch(handle, cornerSwitch(), switchSide)
    }
}

/** Past the focus switch's own size (#1153), the room [ClipEditText] keeps clear down its end for it. */
private val FieldSwitchGap = 4.dp

/** The bar over the Reorder view (#612): what to do, and Done. */
@Composable
private fun ClipReorderBar(onDone: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(ClipTabHeight + 10.dp)
            .padding(start = 12.dp, end = 6.dp, top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Outlined.Reorder,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            stringResource(R.string.ime_clip_reorder_hint),
            fontSize = 12.sp,
            lineHeight = 15.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onDone) {
            Text(stringResource(R.string.ime_clip_reorder_done), fontWeight = FontWeight.SemiBold)
        }
    }
}

/**
 * The Reorder view (#612): the clips as the history shows them — its tab,
 * its filter, newest or oldest first — two lines each, with a picture's
 * thumbnail where it has one. A clip is dragged by its handle at once, or
 * from anywhere on it after a press and hold, and a button sends it to the
 * top. It stays where it is put: the next copy lands under a clip dragged to
 * the top rather than over it. With pinned clips grouped, a clip moves inside
 * its own group; with them kept in place, anywhere.
 *
 * Rows are one fixed height, so where a drag lands is plain arithmetic, and
 * the list itself never moves under the finger: the rows in between step
 * aside, and the move is made once, on the drop, between the clips drawn
 * either side of where it landed.
 */
@Composable
private fun ClipReorderList(
    state: KeyboardUiState,
    session: ClipboardPanelSession,
    onPlace: (ClipItem, Long?, Long?) -> Unit,
) {
    // The history's own focus region stands down: nothing here pastes.
    PanelFocusTarget(panel = PanelMode.CLIPBOARD, count = 0, columns = 1, onActivate = {})
    // Notes are not in this order (#612).
    val items = session.shownItems.filterNot { it.isNote }
    val latest by rememberUpdatedState(items)
    val oldestFirst = session.oldest.value
    val grouped = !session.pinsInPlace
    val density = LocalDensity.current
    val step = with(density) { (ReorderRowHeight + ReorderRowGap).toPx() }
    var dragId by remember { mutableStateOf<Long?>(null) }
    var dragOffset by remember { mutableStateOf(0f) }
    // The rows a clip may cross: its own pinned or unpinned run, or all of them.
    fun bounds(list: List<ClipItem>, at: Int): IntRange {
        if (!grouped) return list.indices
        val pinned = list[at].pinned
        return list.indexOfFirst { it.pinned == pinned }..list.indexOfLast { it.pinned == pinned }
    }
    // The clip at [at] dropped at [to]: placed between its new neighbours,
    // newer first, as the store sorts. Oldest first turns the list over.
    fun place(list: List<ClipItem>, at: Int, to: Int) {
        val item = list[at]
        val others = list.filterIndexed { index, _ -> index != at }
        fun neighbour(index: Int) = others.getOrNull(index)?.takeIf { !grouped || it.pinned == item.pinned }
        val above = neighbour(to - 1)
        val below = neighbour(to)
        if (above == null && below == null) return
        onPlace(item, (if (oldestFirst) below else above)?.id, (if (oldestFirst) above else below)?.id)
    }
    val from = dragId?.let { id -> items.indexOfFirst { it.id == id } } ?: -1
    val target = if (from < 0) -1 else (from + (dragOffset / step).roundToInt()).coerceIn(bounds(items, from))
    val reduceMotion = state.settings.reduceMotion
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(6.dp),
        verticalArrangement = Arrangement.spacedBy(ReorderRowGap),
    ) {
        itemsIndexed(items, key = { _, item -> item.id }) { index, item ->
            val dragging = item.id == dragId
            val shift = when {
                from < 0 || dragging -> 0f
                index in (from + 1)..target -> -step
                index in target until from -> step
                else -> 0f
            }
            val shown by androidx.compose.animation.core.animateFloatAsState(
                targetValue = shift,
                animationSpec = if (reduceMotion) tween(0) else tween(140),
                label = "reorderShift",
            )
            val start = {
                dragId = item.id
                dragOffset = 0f
            }
            val drop = {
                val list = latest
                val at = list.indexOfFirst { it.id == item.id }
                if (at >= 0) {
                    val to = (at + (dragOffset / step).roundToInt()).coerceIn(bounds(list, at))
                    if (to != at) place(list, at, to)
                }
                dragId = null
                dragOffset = 0f
            }
            val cancel = {
                dragId = null
                dragOffset = 0f
            }
            ClipReorderRow(
                item = item,
                modifier = Modifier
                    .zIndex(if (dragging) 1f else 0f)
                    .graphicsLayer { translationY = if (dragging) dragOffset else shown }
                    // A theme may name a concave card shape; it lifts with no shadow (#1327).
                    .then(
                        if (dragging) {
                            Modifier.shadow(elevationFor(LocalKbTheme.current.cardShapeKind, 6.dp), LocalKbTheme.current.cardShape())
                        } else {
                            Modifier
                        },
                    )
                    // The whole row after a hold (#612): a handle alone was a
                    // small target for a finger aiming at one clip of many.
                    .pointerInput(item.id) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { start() },
                            onDragEnd = { drop() },
                            onDragCancel = { cancel() },
                        ) { change, amount ->
                            change.consume()
                            dragOffset += amount.y
                        }
                    },
                handle = Modifier.pointerInput(item.id) {
                    detectDragGestures(
                        onDragStart = { start() },
                        onDragEnd = { drop() },
                        onDragCancel = { cancel() },
                    ) { change, amount ->
                        change.consume()
                        dragOffset += amount.y
                    }
                },
                onTop = {
                    val list = latest
                    val at = list.indexOfFirst { it.id == item.id }
                    if (at >= 0) place(list, at, bounds(list, at).first)
                },
                first = index == bounds(items, index).first,
            )
        }
    }
    // Leaving the panel's visit mid-drag must not leave a row floating.
    LaunchedEffect(session.reordering.value) { if (!session.reordering.value) dragId = null }
}

/** One row of the Reorder view: the handle, the clip on two lines, and To the top. */
@Composable
private fun ClipReorderRow(
    item: ClipItem,
    modifier: Modifier,
    handle: Modifier,
    onTop: () -> Unit,
    first: Boolean,
) {
    val kb = LocalKbTheme.current
    val shape = kb.cardShape()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(ReorderRowHeight)
            .clip(shape)
            .frostGlass(kb, shape, FrostSurface.CHIPS)
            .background(kb.chip)
            .chipBorder(kb, shape),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = handle
                .fillMaxHeight()
                .width(40.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Outlined.DragHandle,
                contentDescription = stringResource(R.string.ime_clip_reorder_handle_desc),
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (item.pinned) {
            Icon(
                Icons.Filled.PushPin,
                contentDescription = stringResource(R.string.ime_clipboard_tab_pinned),
                modifier = Modifier.padding(end = 6.dp).size(13.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
        // The picture itself rather than the word "Image" (#612).
        if (item.kind == ClipKind.IMAGE || item.kind == ClipKind.VIDEO) {
            Box(
                modifier = Modifier
                    .padding(end = 8.dp)
                    .size(ReorderRowHeight - 12.dp)
                    .clip(RoundedCornerShape(6.dp)),
            ) { ClipBody(item, maxLines = 1, hold = ReorderHold) }
        }
        Column(modifier = Modifier.weight(1f)) {
            ClipNameText(item)
            Text(
                text = when {
                    item.sensitive -> "•".repeat(8)
                    item.caption.isNotEmpty() -> remember(item.caption) { clipPreviewText(item.caption, 2).replace('\n', ' ') }
                    item.kind == ClipKind.IMAGE -> stringResource(R.string.ime_clip_type_image)
                    item.kind == ClipKind.VIDEO -> stringResource(R.string.ime_clip_type_video)
                    item.kind.isUriBacked -> item.fileName.orEmpty().ifBlank { item.text }
                    else -> remember(item.text) { clipPreviewText(item.text, 2).replace('\n', ' ') }
                },
                fontSize = 13.sp,
                lineHeight = 16.sp,
                // The row is a fixed height: a name takes one of the two lines.
                maxLines = if (item.shownName.isEmpty()) 2 else 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        // Already first in its group: nowhere higher to send it.
        if (!first) {
            val top = stringResource(R.string.ime_clip_reorder_top_desc)
            IconHint(top) {
                IconButton(onClick = onTop, modifier = Modifier.size(40.dp)) {
                    Icon(
                        Icons.Outlined.VerticalAlignTop,
                        contentDescription = top,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            Spacer(Modifier.width(40.dp))
        }
    }
}

/** How a thumbnail in the Reorder view is drawn: a picture body and nothing else. */
private val ReorderHold = ClipHold(holdDelete = false, holdPin = false, ocr = false)

/** The Reorder view's row height and the gap between rows; together, one step of a drag. */
private val ReorderRowHeight = 60.dp
private val ReorderRowGap = 4.dp

/**
 * Combine (#612): the clips picked in the panel joined into one, by a rule the
 * keys type into the way they type into the clip editor. The clips stay in
 * view at the top with the part each gives marked, so a pattern can be worked
 * out against them. Then the boxes: what goes between the clips, a prefix, a
 * pattern that keeps only the matching part of each clip, and what each match
 * becomes. The result shows under them and can be edited by hand, and
 * Combine adds it to the top of the history, deleting the clips joined when
 * that switch is on. The rule is remembered for the next time.
 */
@Composable
internal fun ClipCombineDialog(
    state: KeyboardUiState,
    combine: ClipCombineDraft,
    actions: ClipboardPanelActions,
    modifier: Modifier = Modifier,
) {
    for (region in listOf(FocusRegion.SEARCH, FocusRegion.CHIPS, FocusRegion.CATEGORIES, FocusRegion.RESULTS)) {
        PanelFocusTarget(panel = PanelMode.CLIPBOARD, region = region, count = 0, columns = 1, onActivate = {})
    }
    PanelFocusTarget(
        panel = PanelMode.CLIPBOARD,
        region = FocusRegion.ACTIONS,
        count = 2,
        columns = 2,
        onActivate = { index -> if (index == 0) actions.onCombineCancel() else actions.onCombineSave() },
    )
    val focused = state.focusedIndex(FocusRegion.ACTIONS)
    val kb = LocalKbTheme.current
    val texts = remember(combine.ids, state.clipboardItems) {
        val byId = state.clipboardItems.associateBy { it.id }
        combine.ids.mapNotNull { id -> byId[id]?.takeIf { it.kind.isTextual }?.text }
    }
    val patternCompiles = remember(combine.append) {
        com.wasimaster.wmkeyboard.core.clipboard.ClipCombine.appendPattern(combine.append) != null
    }
    val badPattern = combine.append.isNotEmpty() && !patternCompiles
    val whole = state.settings.clipboard.regexWhole
    val ruled = remember(texts, combine.joiner, combine.base, combine.append, combine.template, whole) {
        com.wasimaster.wmkeyboard.core.clipboard.ClipCombine.combine(
            texts, combine.joiner, combine.base, combine.append, combine.template, whole,
        )
    }
    val ranges = remember(texts, combine.append, whole) {
        com.wasimaster.wmkeyboard.core.clipboard.ClipCombine.matchedRanges(texts, combine.append, whole)
    }
    val patternsOpen = remember { mutableStateOf(false) }
    val result = combine.result ?: ruled
    Box(modifier = modifier.padding(horizontal = 6.dp, vertical = 4.dp)) {
        Surface(
            shape = kb.menuShape(),
            color = kb.popupFill(FrostSurface.MENUS, onPane = false),
            border = kb.popupSurfaceBorder(),
            shadowElevation = elevationFor(kb.menuShapeKind, 4.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            Column(modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        pluralStringResource(R.plurals.ime_clip_combine_title, texts.size, texts.size),
                        fontSize = 13.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = kb.popupText,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = actions.onCombineCancel,
                        modifier = Modifier.focusRing(focused == 0, RoundedCornerShape(18.dp)),
                    ) { Text(stringResource(CommonR.string.common_cancel)) }
                    TextButton(
                        onClick = actions.onCombineSave,
                        enabled = !result.isNullOrBlank(),
                        modifier = Modifier.focusRing(focused == 1, RoundedCornerShape(18.dp)),
                    ) { Text(stringResource(R.string.ime_clip_combine), fontWeight = FontWeight.SemiBold) }
                }
                // The clips themselves, out of the scrolling part (#612): the
                // pattern is written against them, and they used to be gone
                // from view the moment one was being typed.
                ClipCombineOriginals(texts, ranges, Modifier.padding(end = 6.dp, bottom = 2.dp))
                // Out of the scrolling part too (#1155): whether the clips go
                // is decided before Combine, and at the foot of the boxes it
                // sat below the fold on every phone.
                Box(Modifier.padding(end = 6.dp, bottom = 4.dp)) {
                    ClipCombineDeleteSwitch(combine.deleteOriginals, actions.onCombineDeleteToggle)
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 6.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ClipCombineBox(
                        label = stringResource(R.string.ime_clip_combine_joiner),
                        text = combine.joiner,
                        focused = combine.focused == ClipCombineField.JOINER,
                        showWhitespace = true,
                        onFocus = { actions.onCombineFocus(ClipCombineField.JOINER) },
                    )
                    // The joiners most clips want, a press away from typing them.
                    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(ClipCombineJoiners, key = { it.first }) { (labelRes, joiner) ->
                            ClipFilterChip(
                                label = stringResource(labelRes),
                                selected = combine.joiner == joiner,
                            ) { actions.onCombineJoiner(joiner) }
                        }
                    }
                    ClipCombineBox(
                        label = stringResource(R.string.ime_clip_combine_base),
                        text = combine.base,
                        focused = combine.focused == ClipCombineField.BASE,
                        onFocus = { actions.onCombineFocus(ClipCombineField.BASE) },
                    )
                    ClipCombineBox(
                        label = stringResource(R.string.ime_clip_combine_append),
                        text = combine.append,
                        focused = combine.focused == ClipCombineField.APPEND,
                        monospace = true,
                        onFocus = { actions.onCombineFocus(ClipCombineField.APPEND) },
                        // The kept patterns and Match the whole clip (#612), as beside the search.
                        trailing = {
                            ClipPatternsButton(
                                state = state,
                                current = combine.append,
                                open = patternsOpen,
                                focused = false,
                                actions = actions,
                                modifier = Modifier.height(24.dp),
                                combine = combine,
                            )
                        },
                    )
                    ClipCombineBox(
                        label = stringResource(R.string.ime_clip_combine_template),
                        text = combine.template,
                        focused = combine.focused == ClipCombineField.TEMPLATE,
                        monospace = true,
                        onFocus = { actions.onCombineFocus(ClipCombineField.TEMPLATE) },
                    )
                    // The result scrolls rather than being cut at four lines,
                    // and a press edits it by hand (#612).
                    val editingResult = combine.focused == ClipCombineField.RESULT
                    if (editingResult || (result != null && !badPattern)) {
                        ClipCombineBox(
                            label = stringResource(
                                if (combine.result != null) R.string.ime_clip_combine_result_edited
                                else R.string.ime_clip_combine_result,
                            ),
                            text = result.orEmpty(),
                            focused = editingResult,
                            tall = true,
                            onFocus = { actions.onCombineFocus(ClipCombineField.RESULT) },
                        )
                    } else {
                        Text(
                            stringResource(
                                if (badPattern) R.string.ime_clip_combine_bad_pattern else R.string.ime_clip_combine_no_match,
                            ),
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 2.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * The clips being combined, one or two lines each, with the part each gives
 * marked in the accent (#612) and a clip the pattern misses dimmed. Scrolls
 * under a ceiling, so a dozen clips do not push the boxes off the panel.
 */
@Composable
private fun ClipCombineOriginals(texts: List<String>, ranges: List<IntRange?>, modifier: Modifier = Modifier) {
    val kb = LocalKbTheme.current
    val shape = RoundedCornerShape(8.dp)
    Column(modifier = modifier) {
        Text(
            stringResource(R.string.ime_clip_combine_originals),
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.Medium,
            color = kb.popupText.copy(alpha = 0.7f),
            modifier = Modifier.padding(start = 2.dp, bottom = 2.dp),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = ClipCombineOriginalsMaxHeight)
                .clip(shape)
                .background(kb.chip.copy(alpha = 0.6f))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val accent = kb.accent
            texts.forEachIndexed { index, text ->
                val range = ranges.getOrNull(index)
                val shown = remember(text, range, accent) {
                    val head = clipPreviewText(text, 2)
                    buildAnnotatedString {
                        append(head)
                        if (range != null && range.first < head.length) {
                            addStyle(
                                SpanStyle(background = accent.copy(alpha = 0.28f), fontWeight = FontWeight.Medium),
                                range.first,
                                minOf(range.last + 1, head.length),
                            )
                        }
                    }
                }
                Text(
                    shown,
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = kb.popupText.copy(alpha = if (range == null) 0.45f else 1f),
                )
            }
        }
    }
}

/** How tall [ClipCombineOriginals] grows before it scrolls. */
private val ClipCombineOriginalsMaxHeight = 84.dp

/** Combine's "Delete these clips after combining" (#612), remembered for the next time. */
@Composable
private fun ClipCombineDeleteSwitch(on: Boolean, onToggle: () -> Unit) {
    val kb = LocalKbTheme.current
    val label = stringResource(R.string.ime_clip_combine_delete)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .semantics(mergeDescendants = true) {
                role = Role.Switch
                selected = on
            }
            .clickable(onClick = onToggle)
            .padding(horizontal = 2.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            fontSize = 13.sp,
            lineHeight = 16.sp,
            color = kb.popupText,
            modifier = Modifier.weight(1f),
        )
        androidx.compose.material3.Switch(checked = on, onCheckedChange = null)
    }
}

/** Combine's ready-made joiners: their names, and what each puts between the clips. */
private val ClipCombineJoiners: List<Pair<Int, String>> = listOf(
    R.string.ime_clip_joiner_space to " ",
    R.string.ime_clip_joiner_newline to "\n",
    R.string.ime_clip_joiner_comma to ", ",
    R.string.ime_clip_joiner_semicolon to "; ",
    R.string.ime_clip_joiner_bar to " | ",
)

/**
 * One of Combine's boxes: its label, then the text, with the caret while the
 * keys type into it, or a press to make them. [showWhitespace] draws a space
 * and a line break as marks, so a joiner of one space is not an empty box. A
 * long pattern wraps onto more lines instead of scrolling sideways (#612),
 * up to a ceiling; [tall] gives the result a higher one.
 */
@Composable
private fun ClipCombineBox(
    label: String,
    text: String,
    focused: Boolean,
    onFocus: () -> Unit,
    showWhitespace: Boolean = false,
    monospace: Boolean = false,
    tall: Boolean = false,
    /** Something at the end of the label's line: the pattern box's menu (#612). */
    trailing: (@Composable () -> Unit)? = null,
) {
    val kb = LocalKbTheme.current
    val shape = RoundedCornerShape(8.dp)
    val ceiling = if (tall) 140.dp else 88.dp
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Medium,
                color = kb.popupText.copy(alpha = 0.7f),
                modifier = Modifier.weight(1f).padding(start = 2.dp, bottom = 2.dp),
            )
            trailing?.invoke()
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 36.dp)
                .clip(shape)
                .frostGlass(kb, shape, FrostSurface.CHIPS)
                .background(kb.chip)
                // The accent ring marks the box the keys type into; none while
                // the focus switch has sent them to the app's field (#665).
                .then(
                    if (focused && !LocalCaptureCaret.current.toApp) {
                        Modifier.border(1.5.dp, kb.accent, shape)
                    } else {
                        Modifier.chipBorder(kb, shape)
                    },
                )
                .then(if (focused) Modifier else Modifier.clickable(onClick = onFocus))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (focused) {
                ClipEditText(
                    text = text,
                    placeholder = "",
                    textColor = MaterialTheme.colorScheme.onSurface,
                    placeholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().heightIn(max = ceiling),
                )
            } else {
                Text(
                    if (showWhitespace) text.replace(" ", "␣").replace("\n", "⏎") else text,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontFamily = if (monospace) androidx.compose.ui.text.font.FontFamily.Monospace else null,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .heightIn(max = ceiling)
                        .verticalScroll(rememberScrollState()),
                )
            }
        }
    }
}
