package com.wasimaster.wmkeyboard.core.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.os.Bundle
import android.os.Parcelable
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.annotation.RequiresApi

/**
 * Reads the text on screen when the user asks the AI about it (#697),
 * taps a word to look it up (#765), has the screen translated (#1592),
 * opens the AI reply tool to answer the chat on screen, or turned on **Use
 * the chat on screen** for AI suggestions.
 *
 * An input method sees its own field and nothing else, and the floating AI
 * button's whole point is a question about everything else: the article, the
 * chat, the error dialog. Window content is only handed to an accessibility
 * service, so this is one, with exactly that one power and nothing else:
 *
 *  * it reads nothing on its own. The service is idle until [ScreenReader.read],
 *    [ScreenReader.textAt] or [ScreenReader.readPieces] is called: [ScreenReader.read] only from
 *    the floating button's Ask AI, [ScreenReader.textAt] only from its Look up, once the user has
 *    tapped a word, and [ScreenReader.readPieces] only from its Translate the screen and from
 *    the keyboard's AI reply tool, as its panel opens and when its Read the chat is pressed,
 *    and from AI suggestions with **Use the chat on screen** on: as a field opens, when it
 *    is empty again after a message went, and at most every 20 seconds while typing;
 *  * what [ScreenReader.read] reads is the visible text of the app in front, once, handed
 *    to the AI chat as the message's attachment, where the user sees it
 *    before anything is sent. What [ScreenReader.textAt] reads is the one piece of text
 *    under the finger, with where its characters are, for the Look up card. What
 *    [ScreenReader.readPieces] reads is the visible text with where each piece of it
 *    is, once per press, for the user's own Translate list to translate, or for the
 *    reply tool to sort into the messages of the chat, which the panel shows before
 *    anything is sent, or for AI suggestions to send the last of those messages with
 *    their request, which the user agreed to by turning that row on;
 *  * it performs no actions, injects no input and keeps no copy.
 *
 * It runs in the app's main process, beside the keyboard, so [ScreenReader.read] is a plain
 * in-process call through [current]. Separate from [TouchPassthroughService]
 * on purpose: that one promises it cannot read the screen, and turning on
 * TalkBack gestures must never be the same switch as letting the AI see.
 */
class ScreenContextService : AccessibilityService() {

    private val part = ScreenReader(this)

    override fun onServiceConnected() {
        super.onServiceConnected()
        current = part
    }

    override fun onDestroy() {
        if (current === part) current = null
        super.onDestroy()
    }

    /** Events are not used; the tree is read on demand in [ScreenReader.read]. */
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    /** What [ScreenReader.read] found: whose screen, and the text on it. */
    data class Screen(val packageName: String, val text: String)

    /**
     * What [ScreenReader.textAt] found. [text] is a window of the tapped text and
     * [offset] the tapped character in it (-1 when it could not be placed).
     * [rects] are screen boxes, four ints each, of the characters from
     * [rectsFrom] in [text] on; [bounds] is the text's own box.
     */
    class Tap(
        val packageName: String,
        val text: String,
        val offset: Int,
        val rects: IntArray?,
        val rectsFrom: Int,
        val bounds: IntArray,
    )

    companion object {
        /** The most text one read hands over; a long page is cut, not refused. */
        const val MAX_CHARS = 12_000

        /** Characters [ScreenReader.textAt] keeps on each side of the tap. */
        internal const val TAP_WINDOW = 400

        /** Character boxes kept on each side of the tap, for marking the word. */
        internal const val TAP_RECTS = 24

        /** Characters measured per request, and at most in all. */
        internal const val BOX_SLICE = 500
        internal const val MAX_MEASURED = 10_000

        /** Nodes a read or a tap looks through before it gives up. */
        internal const val MAX_NODES = 4_000

        /**
         * A text this long, or one with line breaks, is measured by
         * [ScreenReader.readPieces] for the part of it that shows.
         */
        internal const val LONG_TEXT = 240

        /** A description on a node this small, in dp, and about as tall as wide, is an icon's. */
        internal const val ICON_DP = 72

        /**
         * Looks for the app's window right after the service widened itself,
         * while the platform may still be building the window list it asked for.
         */
        internal const val ROOT_TRIES = 6
        internal const val ROOT_WAIT_MS = 50L

        /**
         * The connected reader, from this service or the combined
         * [WMAccessibilityService], or null while neither is on.
         */
        @Volatile
        var current: ScreenReader? = null
            internal set

        /**
         * Whether the user has turned the service on in Settings › Accessibility,
         * this one or the combined one standing in for it. Read from the secure
         * setting rather than [current], which is only set once the system has
         * bound it.
         */
        fun isEnabled(context: Context): Boolean = AccessibilityEntries.isOn(context, ScreenContextService::class.java)
    }
}

/** What [ScreenContextService] does, for whichever service hosts it. */
class ScreenReader internal constructor(private val host: AccessibilityService) {

    /**
     * Whether this reader narrows its host between reads (#1462). Only the
     * separate [ScreenContextService]: the combined service's other parts
     * (the split screen wait) need its events and window list all the time.
     */
    private val narrows: Boolean get() = host is ScreenContextService

    private val reachLock = Any()

    /** Reads in flight; the host is widened while this is above zero. */
    private var reads = 0

    /**
     * [block] with the host listening to window changes and keeping the
     * interactive window list, narrowed back to nothing once the last read
     * in flight is done. Chromium browsers (Brave in #1462) size their own
     * accessibility work to what the enabled services listen to, so a
     * service that listened all day kept every tab's engine running for a
     * button pressed now and then.
     */
    private fun <T> widened(block: () -> T): T {
        if (!narrows) return block()
        synchronized(reachLock) { if (reads++ == 0) setReach(wide = true) }
        try {
            return block()
        } finally {
            synchronized(reachLock) { if (--reads == 0) setReach(wide = false) }
        }
    }

    private fun setReach(wide: Boolean) {
        runCatching {
            val info = host.serviceInfo ?: return
            val interactive = AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
            info.eventTypes = if (wide) AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED else 0
            info.flags = if (wide) info.flags or interactive else info.flags and interactive.inv()
            host.serviceInfo = info
        }
    }

    /**
     * The app in front, as its package and its visible text in reading order,
     * or null when there is no app window to read. The keyboard's own window
     * and its floating buttons are skipped: the question is about the app.
     *
     * Every node is a call into the app's process, and in a Chromium browser
     * the first one starts the page's accessibility engine (#1462), so this
     * blocks for as long as the app takes to answer: never call it on the
     * main thread. A page of empty boxes never reaches [ScreenContextService.MAX_CHARS], so the
     * walk also stops at [MAX_NODES].
     */
    fun read(): ScreenContextService.Screen? = widened { readWidened() }

    private fun readWidened(): ScreenContextService.Screen? {
        val root = appRoot() ?: return null
        val packageName = root.packageName?.toString().orEmpty()
        val lines = ArrayList<String>()
        var length = 0
        var visited = 0
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.addLast(root)
        while (stack.isNotEmpty() && length < ScreenContextService.MAX_CHARS && visited < ScreenContextService.MAX_NODES) {
            val node = stack.removeLast()
            visited++
            if (!node.isVisibleToUser) continue
            val text = node.text?.toString()?.trim().orEmpty()
                .ifEmpty { node.contentDescription?.toString()?.trim().orEmpty() }
            // A password field's text is dots at best; never pass it on.
            if (text.isNotEmpty() && !node.isPassword && lines.lastOrNull() != text) {
                lines.add(text)
                length += text.length + 1
            }
            // Children pushed last-first so they pop in screen order.
            for (index in node.childCount - 1 downTo 0) {
                node.getChild(index)?.let { stack.addLast(it) }
            }
        }
        val body = lines.joinToString("\n").take(ScreenContextService.MAX_CHARS)
        return ScreenContextService.Screen(packageName, body)
    }

    /**
     * The root of the app window the user is looking at. The active window is
     * normally it, since neither the keyboard nor the floating buttons take
     * focus; the window list is the fallback for the moments it is not.
     */
    private fun appRoot(): AccessibilityNodeInfo? {
        repeat(ScreenContextService.ROOT_TRIES) { attempt ->
            findAppRoot()?.let { return it }
            // Only a reader that just widened itself waits for the window list.
            if (!narrows || attempt == ScreenContextService.ROOT_TRIES - 1) return null
            Thread.sleep(ScreenContextService.ROOT_WAIT_MS)
        }
        return null
    }

    private fun findAppRoot(): AccessibilityNodeInfo? {
        host.rootInActiveWindow?.takeIf { it.packageName?.toString() != host.packageName }?.let { return it }
        return runCatching {
            host.windows.asSequence()
                .filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
                .mapNotNull { it.root }
                .firstOrNull { it.packageName?.toString() != host.packageName }
        }.getOrNull()
    }

    /**
     * The text on screen with where each piece of it is (#1592), the parts
     * inside [area] only, or null when there is no app window to read.
     * [ScreenText] says which pieces those are.
     *
     * The app in front, and with a split screen the one beside it. The same
     * reach and the same limits as [read], and like it never for the main
     * thread; it also stops, with what it has, once [isActive] says no. Left
     * out: password fields with all inside them, what the user has typed into
     * any other field, and text under the keyboard, which [area] ends above.
     */
    fun readPieces(area: ScreenBox, isActive: () -> Boolean = { true }): ScreenPieces? =
        widened { readPiecesWidened(area, isActive) }

    private fun readPiecesWidened(area: ScreenBox, isActive: () -> Boolean): ScreenPieces? {
        val front = appRoot() ?: return null
        val walk = PieceWalk(area, isActive)
        val pieces = ArrayList<ScreenPiece>()
        for (root in listOf(front) + rootsBeside(front)) pieces += ScreenText.pieces(walk.nodes(root))
        val limited = ScreenText.limited(pieces)
        return if (walk.full) ScreenPieces(limited.pieces, cut = true) else limited
    }

    /** The roots of the app windows beside [front]'s, for a split screen. */
    private fun rootsBeside(front: AccessibilityNodeInfo): List<AccessibilityNodeInfo> {
        val windows = appWindows()
        fun boxOf(window: AccessibilityWindowInfo) = Rect().also(window::getBoundsInScreen).toBox()
        val own = windows.firstOrNull { it.id == front.windowId } ?: return emptyList()
        val others = windows.filter { it.id != front.windowId && !it.isPictureInPicture() }
        return ScreenText.beside(boxOf(own), others.map(::boxOf))
            .mapNotNull { others[it].root }
            .filter { it.packageName?.toString() != host.packageName }
    }

    /** The app windows on screen, the top one first, waited for as [appRoot] waits. */
    private fun appWindows(): List<AccessibilityWindowInfo> {
        repeat(ScreenContextService.ROOT_TRIES) { attempt ->
            val found = runCatching { host.windows }.getOrNull().orEmpty()
                .filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
            if (found.isNotEmpty() || !narrows || attempt == ScreenContextService.ROOT_TRIES - 1) return found
            Thread.sleep(ScreenContextService.ROOT_WAIT_MS)
        }
        return emptyList()
    }

    private fun AccessibilityWindowInfo.isPictureInPicture(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && isInPictureInPictureMode

    private fun Rect.toBox() = ScreenBox(left, top, right, bottom)

    /** One [readPieces]: the walk over its windows, and what they may use between them. */
    private inner class PieceWalk(private val area: ScreenBox, private val isActive: () -> Boolean) {
        private var visited = 0
        private var chars = 0
        private var measured = 0
        private val iconPx = ScreenContextService.ICON_DP * host.resources.displayMetrics.density

        /** The limits stopped the walk before the screen's end. */
        var full = false
            private set

        private inner class Step(val node: AccessibilityNodeInfo, val parent: Int, val owner: Int)

        /** [root]'s window's text, in reading order. */
        fun nodes(root: AccessibilityNodeInfo): List<ScreenNode> {
            val out = ArrayList<ScreenNode>()
            val stack = ArrayDeque<Step>()
            stack.addLast(Step(root, -1, -1))
            while (stack.isNotEmpty()) {
                // Texts repeated on the way down are dropped later, so twice what is kept may be read.
                full = full || visited >= ScreenContextService.MAX_NODES || chars >= 2 * ScreenContextService.MAX_CHARS
                if (full || !isActive()) break
                val step = stack.removeLast()
                val node = step.node
                val id = visited++
                if (!node.isVisibleToUser || node.isPassword) continue
                val owner = if (take(node, step, out)) out.lastIndex else step.owner
                for (index in node.childCount - 1 downTo 0) {
                    node.getChild(index)?.let { stack.addLast(Step(it, id, owner)) }
                }
            }
            return out
        }

        /** Adds [Step.node]'s text to [out], if it has any; true when that is one node, which can own others. */
        private fun take(node: AccessibilityNodeInfo, step: Step, out: MutableList<ScreenNode>): Boolean {
            // A field's hint is the app's text; what is typed into it is the user's own.
            if (node.isEditable && !showsHint(node)) return false
            val box = Rect().also(node::getBoundsInScreen).toBox().within(area)
            if (box.area == 0L) return false
            val shown = node.text?.toString().orEmpty()
            val described = shown.isBlank()
            if (described && (node.childCount > 0 || isIcon(node, box))) return false
            val text = ScreenText.clean(if (described) node.contentDescription ?: "" else shown)
            if (!ScreenText.translatable(text)) return false
            if (!described && (shown.length >= ScreenContextService.LONG_TEXT || '\n' in shown)) {
                val parts = visibleParts(node, shown)
                if (parts != null) {
                    parts.forEach { out += ScreenNode(it.text, it.box, step.parent, step.owner, lineHeight = it.lineHeight) }
                    chars += parts.sumOf { it.text.length }
                    return false
                }
            }
            val kept = ScreenText.capped(text)
            out += ScreenNode(kept, box, step.parent, step.owner, described)
            chars += kept.length
            return true
        }

        private fun showsHint(node: AccessibilityNodeInfo): Boolean =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && node.isShowingHintText

        private fun isIcon(node: AccessibilityNodeInfo, box: ScreenBox): Boolean {
            if (node.className?.toString().orEmpty().substringAfterLast('.').startsWith("Image")) return true
            return box.width < iconPx && box.height < iconPx && box.width < box.height * 2
        }

        /**
         * The paragraphs of [text] that show, or null when the app does not
         * say where its characters are, and the whole text stands for them.
         * Asked for a slice at a time, until the part in sight has been seen.
         */
        private fun visibleParts(node: AccessibilityNodeInfo, text: String): List<ScreenPiece>? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
            if (AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_KEY !in node.availableExtraData) return null
            val boxes = ArrayList<ScreenBox?>()
            var seen = false
            while (boxes.size < text.length && measured < ScreenContextService.MAX_MEASURED && isActive()) {
                val count = minOf(ScreenContextService.BOX_SLICE, text.length - boxes.size)
                val slice = boxSlice(node, boxes.size, count) ?: return null
                measured += count
                val found = slice.map { parcel ->
                    (parcel as? RectF)?.let { ScreenBox(it.left.toInt(), it.top.toInt(), it.right.toInt(), it.bottom.toInt()) }
                }
                val here = found.any { it != null && it.within(area).area > 0L }
                // Fewer than asked for: the rest would no longer line up with the text.
                boxes += found
                if (found.size < count || (seen && !here)) break
                seen = seen || here
            }
            if (seen) return ScreenText.paragraphs(text, boxes, area)
            // Not found in what may be measured: a short text is taken whole,
            // but the start of a long one is not what is on screen.
            return if (text.length <= ScreenText.MAX_PIECE_CHARS) null else emptyList()
        }
    }

    /**
     * The text under a tap at ([x], [y]) on screen (#765): the smallest
     * visible piece of text whose box holds the point, cut to a window round
     * the tapped character. Null when no text is there.
     *
     * Where the app reports its characters' boxes (a plain text view does;
     * Compose and web pages often do not), [Tap.offset] is the character
     * under the finger, or the nearest on its line, and [Tap.rects] the boxes
     * round it for the card to mark the word. Without them the offset is -1
     * and the card lets the user pick the word from the text.
     */
    fun textAt(x: Int, y: Int): ScreenContextService.Tap? = widened { textAtWidened(x, y) }

    private fun textAtWidened(x: Int, y: Int): ScreenContextService.Tap? {
        val root = appRoot() ?: return null
        val node = nodeAt(root, x, y) ?: return null
        val full = node.text?.toString() ?: node.contentDescription?.toString() ?: return null
        if (full.isBlank()) return null
        val bounds = Rect().also(node::getBoundsInScreen)
        val boxes = if (node.text != null) characterBoxes(node, full.length, x, y) else null
        val offset = boxes?.let { indexAt(it, x, y) } ?: -1
        val start = if (offset >= 0) (offset - ScreenContextService.TAP_WINDOW).coerceAtLeast(0) else 0
        val end = if (offset >= 0) (offset + ScreenContextService.TAP_WINDOW).coerceAtMost(full.length) else full.length.coerceAtMost(ScreenContextService.TAP_WINDOW * 2)
        var rects: IntArray? = null
        var rectsFrom = 0
        if (boxes != null && offset >= 0) {
            val from = (offset - ScreenContextService.TAP_RECTS).coerceAtLeast(0)
            val until = (offset + ScreenContextService.TAP_RECTS).coerceAtMost(full.length)
            rectsFrom = from - start
            rects = IntArray((until - from) * 4)
            for (index in from until until) {
                val box = boxes.getOrNull(index) ?: continue
                val at = (index - from) * 4
                rects[at] = box.left.toInt()
                rects[at + 1] = box.top.toInt()
                rects[at + 2] = box.right.toInt()
                rects[at + 3] = box.bottom.toInt()
            }
        }
        return ScreenContextService.Tap(
            packageName = root.packageName?.toString().orEmpty(),
            text = full.substring(start, end),
            offset = if (offset >= 0) offset - start else -1,
            rects = rects,
            rectsFrom = rectsFrom,
            bounds = intArrayOf(bounds.left, bounds.top, bounds.right, bounds.bottom),
        )
    }

    /** The smallest visible, non-password node with text whose box holds the point. */
    private fun nodeAt(root: AccessibilityNodeInfo, x: Int, y: Int): AccessibilityNodeInfo? {
        var best: AccessibilityNodeInfo? = null
        var bestArea = Long.MAX_VALUE
        val box = Rect()
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.addLast(root)
        var visited = 0
        while (stack.isNotEmpty() && visited < ScreenContextService.MAX_NODES) {
            val node = stack.removeLast()
            visited++
            if (!node.isVisibleToUser) continue
            node.getBoundsInScreen(box)
            if (!box.contains(x, y)) continue
            val hasText = !node.isPassword &&
                (!node.text.isNullOrBlank() || !node.contentDescription.isNullOrBlank())
            val area = box.width().toLong() * box.height()
            if (hasText && area <= bestArea) {
                best = node
                bestArea = area
            }
            for (index in 0 until node.childCount) node.getChild(index)?.let { stack.addLast(it) }
        }
        return best
    }

    /**
     * The screen boxes of [node]'s characters, asked for a slice at a time
     * until one holds the point, so a long text is not measured whole. Null
     * when the app does not report them.
     */
    private fun characterBoxes(node: AccessibilityNodeInfo, length: Int, x: Int, y: Int): Array<RectF?>? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        val key = AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_KEY
        if (key !in node.availableExtraData) return null
        val out = arrayOfNulls<RectF>(length)
        var start = 0
        while (start < length && start < ScreenContextService.MAX_MEASURED) {
            val count = minOf(ScreenContextService.BOX_SLICE, length - start)
            val slice = boxSlice(node, start, count) ?: return null
            var hit = false
            slice.forEachIndexed { i, parcel ->
                val box = parcel as? RectF ?: return@forEachIndexed
                out[start + i] = box
                if (box.contains(x.toFloat(), y.toFloat())) hit = true
            }
            if (hit) {
                // The boxes after the tap, for a word that runs on past the slice.
                val next = start + count
                if (next < length) {
                    boxSlice(node, next, minOf(ScreenContextService.TAP_RECTS, length - next))
                        ?.forEachIndexed { i, parcel -> out[next + i] = parcel as? RectF }
                }
                return out
            }
            start += count
        }
        return out
    }

    /** The boxes of [count] of [node]'s characters from [start], or null when the app does not give them. */
    @RequiresApi(Build.VERSION_CODES.O)
    private fun boxSlice(node: AccessibilityNodeInfo, start: Int, count: Int): Array<Parcelable?>? {
        val key = AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_KEY
        val args = Bundle().apply {
            putInt(AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_ARG_START_INDEX, start)
            putInt(AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_ARG_LENGTH, count)
        }
        if (!node.refreshWithExtraData(key, args)) return null
        @Suppress("DEPRECATION", "UNCHECKED_CAST")
        return node.extras.getParcelableArray(key) as Array<Parcelable?>?
    }

    /** The character under the point, else the nearest one on the same line, else null. */
    private fun indexAt(boxes: Array<RectF?>, x: Int, y: Int): Int? {
        val px = x.toFloat()
        val py = y.toFloat()
        boxes.indexOfFirst { it != null && it.contains(px, py) }.takeIf { it >= 0 }?.let { return it }
        var best: Int? = null
        var bestDistance = Float.MAX_VALUE
        boxes.forEachIndexed { index, box ->
            if (box == null || py < box.top || py > box.bottom || box.width() <= 0f) return@forEachIndexed
            val distance = if (px < box.left) box.left - px else px - box.right
            if (distance < bestDistance) {
                bestDistance = distance
                best = index
            }
        }
        return best
    }
}
