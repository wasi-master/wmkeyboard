package com.wasimaster.wmkeyboard.ime.ui.files

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wasimaster.wmkeyboard.core.files.FileEntry
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.OpenWith
import com.wasimaster.wmkeyboard.core.ui.pluralStringResource
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.ime.R
import com.wasimaster.wmkeyboard.ime.files.FileManagerUi
import com.wasimaster.wmkeyboard.ime.files.FileView
import com.wasimaster.wmkeyboard.ime.files.folderCrumbs
import com.wasimaster.wmkeyboard.ime.ui.LocalKbTheme
import com.wasimaster.wmkeyboard.ime.ui.maxContrastOn
import kotlin.math.roundToInt

/**
 * The picked files under a finger: where it is, and the folder it is over.
 * Held by the panel, so a drag that starts in one list can end in the other.
 * Positions are in the root's coordinates, which both lists share.
 */
internal class FileDrag {
    /** A list on screen: where it is, how far it has scrolled, and what is drawn at a point of it. */
    class Rows(val grid: LazyGridState, val entryAt: (Offset) -> FileEntry?) {
        var bounds: Rect = Rect.Zero
    }

    /** A folder a drop would move into. [row] is its row's path when the finger is on one, else null for a whole list. */
    data class Target(val folder: String, val label: String, val pane: Int, val row: String?)

    /** By list index; read only while a drag goes on. */
    val rows = HashMap<Int, Rows>()
    val panes = HashMap<Int, Rect>()

    /** What the panel shows, set as it draws. */
    var ui: FileManagerUi = FileManagerUi()

    var at: Offset? by mutableStateOf(null)
        private set
    var target: Target? by mutableStateOf(null)
        private set

    /** Moves the finger to [position], having started in list [from]. */
    fun moveTo(position: Offset, from: Int) {
        at = position
        target = targetAt(position, from)
    }

    fun end() {
        at = null
        target = null
    }

    /** The list under the finger and how far down it the finger is, for scrolling near an edge. */
    fun under(position: Offset): Rows? = rows.values.firstOrNull { it.bounds.contains(position) }

    private fun targetAt(position: Offset, from: Int): Target? {
        for ((pane, list) in rows) {
            if (!list.bounds.contains(position)) continue
            val entry = list.entryAt(position - list.bounds.topLeft) ?: break
            if (entry.isDirectory && entry.path !in ui.selection) return Target(entry.path, entry.name, pane, entry.path)
            break
        }
        // Not on a folder: the whole of the other list is its open folder.
        val pane = panes.entries.firstOrNull { it.key != from && it.value.contains(position) }?.key ?: return null
        val view = ui.panes.getOrNull(pane)?.view as? FileView.Folder ?: return null
        return Target(view.path, folderCrumbs(view, ui.volumes).lastOrNull()?.label.orEmpty(), pane, null)
    }
}

internal val LocalFileDrag = staticCompositionLocalOf { FileDrag() }

/** What the finger carries: how many, or over a folder, where they would go. [origin] is the panel's own place in the root. */
@Composable
internal fun FileDragChip(drag: FileDrag, origin: Offset, modifier: Modifier = Modifier) {
    if (drag.at == null) return
    val kb = LocalKbTheme.current
    val target = drag.target
    val count = drag.ui.selection.size
    val text = if (target != null) {
        stringResource(R.string.ime_files_move_to, target.label)
    } else {
        pluralStringResource(R.plurals.ime_files_selected, count, count)
    }
    val bg = if (target != null) kb.accent else kb.popup
    val fg = if (target != null) maxContrastOn(kb.accent) else kb.popupText
    Row(
        modifier
            .absoluteOffset {
                // Above the finger, which would cover it otherwise.
                val p = (drag.at ?: Offset.Zero) - origin
                IntOffset((p.x - 60.dp.toPx()).roundToInt().coerceAtLeast(0), (p.y - 56.dp.toPx()).roundToInt().coerceAtLeast(0))
            }
            .widthIn(max = 220.dp)
            .clip(RoundedCornerShape(50))
            .background(bg)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.OpenWith, contentDescription = null, tint = fg, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, color = fg, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
