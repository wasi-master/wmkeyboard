package com.wasimaster.wmkeyboard.ime.lock

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.ime.PanelMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The keyboard's tools the app lock can stand in front of (#1811), and the id
 * each one is stored under in
 * [com.wasimaster.wmkeyboard.core.settings.AppLockSettings.lockedTargets].
 *
 * Every tool with a panel, except the ones that are the keyboard itself in
 * another shape (emoji, the number pad, handwriting, voice typing and the
 * like): a check in front of those would stand in front of typing.
 */
object LockableTools {
    private const val PREFIX = "tool_"

    private val never = setOf(
        ToolbarTool.EMOJI,
        ToolbarTool.SYMBOLS,
        ToolbarTool.NUMPAD,
        ToolbarTool.HANDWRITING,
        ToolbarTool.VOICE,
        ToolbarTool.TEXT_EDIT,
        ToolbarTool.TRACKPAD,
        ToolbarTool.MODES,
    )

    /** Tools that open another tool's content, and which: locking the one locks them all. */
    private val ways = mapOf(
        ToolbarTool.CLIPBOARD_SEARCH to ToolbarTool.CLIPBOARD,
        ToolbarTool.RECENT_COPIES to ToolbarTool.CLIPBOARD,
        ToolbarTool.QUICK_NOTE to ToolbarTool.NOTES,
        ToolbarTool.IMAGE_SEARCH to ToolbarTool.WEB_SEARCH,
    )

    private val byPanel: Map<PanelMode, ToolbarTool> = buildMap {
        for (panel in PanelMode.entries) {
            val tool = ToolbarTool.entries.firstOrNull { it.name == panel.name } ?: continue
            if (tool !in never) put(panel, ways[tool] ?: tool)
        }
        // The vault's notes are notes.
        put(PanelMode.NOTES_VAULT, ToolbarTool.NOTES)
    }

    /** Every tool that can be locked, in the order the tools are declared. */
    val all: List<ToolbarTool> = byPanel.values.toSet().let { tools -> ToolbarTool.entries.filter { it in tools } }

    private val lockable = all.toSet()

    /** The tool whose lock stands in front of [tool], or null for one that cannot be locked. */
    fun lockOf(tool: ToolbarTool): ToolbarTool? = ways[tool] ?: tool.takeIf { it in lockable }

    /** The tool whose lock stands in front of [panel], or null for a panel of no lockable tool. */
    fun lockOf(panel: PanelMode): ToolbarTool? = byPanel[panel]

    fun idOf(tool: ToolbarTool): String = PREFIX + tool.name

    fun isToolId(id: String): Boolean = id.startsWith(PREFIX)

    /** The tools [ids] names. An id of another kind, or of a tool this build does not know, is passed over. */
    fun fromIds(ids: Set<String>): Set<ToolbarTool> = all.filterTo(LinkedHashSet()) { idOf(it) in ids }
}

/** Where a locked tool was asked for, and so what opens it once the check is passed. */
enum class ToolLockRoute {
    /** In the keyboard, which goes away for the check and comes back. */
    PANEL,

    /** In its floating box, which needs no keyboard. */
    BOX,

    /** Full screen in the app's own window. */
    SCREEN,
}

/**
 * One locked tool waiting for the check. [run] is the tool to run again after
 * it (the clipboard's search, the row of recent copies), [panel] the panel to
 * open where no tool was run. [from] is the app it was asked for in.
 */
data class ToolLockRequest(
    val tool: ToolbarTool,
    val route: ToolLockRoute,
    val run: ToolbarTool? = null,
    val panel: PanelMode? = null,
    val from: String? = null,
)

/**
 * What is locked, what has been unlocked, and for how long (#1811).
 *
 * One passed check opens every locked tool until the keyboard closes. The
 * check itself closes the keyboard, since it takes the focus, so a grant
 * outlives that one hide: it waits [RETURN_MS] for the keyboard to come back.
 * A tool on the app's own screen has a pass of its own, for as long as that
 * screen is in view.
 *
 * Main thread only, apart from [closed]. Takes the [clock] so its rules can
 * be tested without a phone.
 */
class ToolLockGate(private val clock: () -> Long) {
    private class Return(val request: ToolLockRequest, val by: Long)

    private val _closed = MutableStateFlow<Set<ToolbarTool>>(emptySet())

    /** The tools that are locked right now: none of their content may be on screen. */
    val closed: StateFlow<Set<ToolbarTool>> = _closed.asStateFlow()

    private var locked: Set<ToolbarTool> = emptySet()
    private var granted = false

    /** The keyboard is up. */
    private var up = false

    /** The tool a check is, or is about to be, up for. */
    var asked: ToolLockRequest? = null
        private set

    /** A check passed, the keyboard on its way back. */
    private var returning: Return? = null

    private var screenTool: ToolbarTool? = null
    private var screenUntil = 0L
    private var cancelledAt: Long? = null

    /** The tools the user locked, or none while the lock is off or could not ask. */
    fun setLocked(tools: Set<ToolbarTool>) {
        locked = tools
        publish()
    }

    /** Whether [tool] may not be shown now. Null is a tool with no lock. */
    fun shut(tool: ToolbarTool?): Boolean {
        if (tool == null || tool !in locked) return false
        val back = returning
        if (granted && (if (back == null) !up else clock() > back.by)) lapse()
        return !granted
    }

    /** [shut] for the app's own tool screen, which has a pass of its own. */
    fun shutOnScreen(tool: ToolbarTool?): Boolean =
        shut(tool) && !(screenTool == tool && clock() <= screenUntil)

    /** A check is wanted for [request]. The last one asked for is the one it opens. */
    fun ask(request: ToolLockRequest) {
        asked = request
    }

    /** The check was passed: the request to act on, if it is still wanted. */
    fun passed(): ToolLockRequest? {
        val request = asked ?: return null
        asked = null
        cancelledAt = null
        if (request.route == ToolLockRoute.SCREEN) {
            screenTool = request.tool
            screenUntil = clock() + RETURN_MS
            return request
        }
        granted = true
        returning = Return(request, clock() + RETURN_MS)
        publish()
        return request
    }

    /** The check was cancelled, failed, or went away unanswered. */
    fun cancelled() {
        if (asked == null) return
        asked = null
        cancelledAt = clock()
    }

    /**
     * Whether a check was just turned down. The field or the screen behind it
     * starts again as it goes, and what opens a tool by itself on that start
     * would put the check straight back up.
     */
    fun justCancelled(): Boolean = cancelledAt?.let { clock() - it <= CANCEL_QUIET_MS } == true

    /** The user asked by hand, so a check turned down a moment ago no longer counts. */
    fun forgetCancel() {
        cancelledAt = null
    }

    /** Whether a passed check is still waiting for the keyboard to come back. */
    fun waiting(): Boolean = returning?.let { clock() <= it.by } == true

    /**
     * The keyboard started on a field of [app]. Returns the tool to open now,
     * if this is the return from a passed check. The check's own password box
     * is a field too, in [self]: not the one being waited for, unless the tool
     * was asked for there.
     */
    fun shown(app: String?, self: String): ToolLockRequest? {
        val back = returning
        if (back != null && clock() <= back.by) {
            up = true
            if (app == self && back.request.from != self) return null
            returning = null
            return back.request.takeIf { it.route == ToolLockRoute.PANEL }
        }
        if (back != null || !up) lapse()
        up = true
        return null
    }

    /** The keyboard closed. */
    fun hidden() {
        up = false
        if (!waiting()) lapse()
    }

    /** The tool screen showing [tool] went out of view. A rotation brings it straight back. */
    fun screenLeft(tool: ToolbarTool) {
        if (tool !in locked) return
        screenTool = tool
        screenUntil = clock() + SCREEN_BACK_MS
    }

    /** The phone was locked: nothing stays open. */
    fun phoneLocked() {
        screenTool = null
        lapse()
    }

    private fun lapse() {
        returning = null
        if (!granted) return
        granted = false
        publish()
    }

    private fun publish() {
        _closed.value = if (granted) emptySet() else locked
    }

    companion object {
        /** How long a passed check waits for the keyboard, or the tool screen, to come back. */
        const val RETURN_MS = 15_000L

        /** How long a tool screen that left may come back without another check. */
        const val SCREEN_BACK_MS = 2_000L

        /** How long after a check was turned down nothing asks again by itself. */
        const val CANCEL_QUIET_MS = 3_000L
    }
}

/**
 * The lock in front of the keyboard's tools (#1811), between the keyboard,
 * which asks and opens, and the check, an activity in `:app` that this module
 * cannot name as a class.
 *
 * Like the rest of the app lock, this is a lock on the user interface: what a
 * tool keeps is stored as it always is.
 */
object ToolLock {
    const val ACTIVITY = "com.wasimaster.wmkeyboard.app.lock.ToolUnlockActivity"

    val gate = ToolLockGate(SystemClock::elapsedRealtime)

    /** See [ToolLockGate.closed]. */
    val closed: StateFlow<Set<ToolbarTool>> get() = gate.closed

    /** The running keyboard, which opens the tool once the check is passed. */
    @Volatile
    var opener: ((ToolLockRequest) -> Unit)? = null

    fun intent(context: Context): Intent = Intent()
        .setClassName(context, ACTIVITY)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)

    /** The check's answer. */
    fun answered(passed: Boolean) {
        if (!passed) return gate.cancelled()
        val request = gate.passed() ?: return
        opener?.invoke(request)
    }
}
