package com.wasimaster.wmkeyboard.ime.ui

import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.Window
import android.view.WindowInsets
import android.view.WindowManager
import androidx.annotation.RequiresApi

/**
 * Takes back the room a phone keeps under the keyboard for the system's
 * keyboard bar after that bar has gone (#1360, #1816).
 *
 * In AOSP the bar is drawn over the bottom of the keyboard's window and
 * nothing in the window moves for it: a keyboard pads itself by the insets it
 * is handed. A Moto G86 Power on Android 16 keeps the whole input area above
 * the bar instead: in its reports the bar sits below the board's own
 * background while the navigation bar inset is zero, and with the bar hidden
 * a see-through band of exactly its 90px is left there, the app showing
 * through. That band is outside anything the keyboard draws in, and so out of
 * reach of the bottom padding.
 *
 * So while the keyboard wants the bar gone and the window says it is, the
 * bottom margins and paddings between the input area and the window's edge are
 * taken out, before every frame in case the phone puts them back. Whatever is
 * still held there some other way, up to the bar's own height, is made up by
 * moving the window's content down by it. On a window laid out as AOSP lays it
 * out there is nothing to take and this does nothing.
 *
 * How tall the bar was comes from the window's caption bar, which is how
 * AOSP reports it. The Motorola phones of #1816 (an edge 70 fusion plus on
 * Android 17 as well) report no caption bar at all, hidden or shown, and 0.6.9
 * stopped right there without a word in Diagnostics. There the bar's own view,
 * which the keyboard took away itself (see [KeyboardBarFrameGuard]), says how
 * tall it was.
 *
 * And where the room is not in the window at all, the window ending above the
 * screen's bottom edge by up to the bar's height, the window is asked to stop
 * fitting itself above the navigation bar, which is the only thing that
 * could have put it there. All of it is given back when the bar is wanted
 * again.
 *
 * Left alone while the navigation bar has an inset of its own that the
 * keyboard was not handed: that room is the bar's, and somebody else is
 * keeping it.
 */
@RequiresApi(Build.VERSION_CODES.R)
class KeyboardBarRoom(
    /** The navigation bar inset the keyboard's own view was last handed, in px. */
    private val handedNavigationBar: () -> Int,
    /** The height of the bar's own view while it is in the window but not drawn, else 0. */
    private val hiddenBarHeight: () -> Int,
    /** The keyboard's window, whose layout attributes can still keep it above the bar. */
    private val window: () -> Window?,
    private val log: (String) -> Unit,
) {
    /** A bottom margin or padding taken out of [view], to be given back. */
    private class Taken(val view: View, val padding: Boolean, val px: Int)

    private var decor: ViewGroup? = null
    private val taken = mutableListOf<Taken>()
    private var moved: View? = null

    /** The window's fit-insets types before they were changed, or null while they are as the platform set them. */
    private var fitTypesBefore: Int? = null

    /** Times the room was taken out again, so a phone that fights for it wins the margins, not the frame rate. */
    private var retakes = 0
    private var lastLogged: String? = null

    /** Lines about the window's shape written since the last request, so a phone that moves it every frame is not logged every frame. */
    private var shapesLogged = 0
    private var lastShape: String? = null

    private val onPreDraw = ViewTreeObserver.OnPreDrawListener { !takeBack() }
    private val at = IntArray(2)

    /** Called with the keyboard window's decor view whenever the keyboard asks the bar to show or go. */
    fun update(decorView: View?, hide: Boolean) {
        val next = decorView as? ViewGroup
        decor?.viewTreeObserver?.removeOnPreDrawListener(onPreDraw)
        if (next !== decor) {
            taken.clear()
            moved = null
        }
        decor = next
        retakes = 0
        shapesLogged = 0
        lastShape = null
        if (next == null) return
        if (hide) next.viewTreeObserver.addOnPreDrawListener(onPreDraw) else giveBack()
    }

    /** Takes the room out; true when the window has to be laid out again before it is drawn. */
    private fun takeBack(): Boolean {
        val root = decor ?: return false
        val insets = root.rootWindowInsets ?: return false
        val caption = insets.getInsetsIgnoringVisibility(WindowInsets.Type.captionBar()).bottom
        val captionGone = caption > 0 && !insets.isVisible(WindowInsets.Type.captionBar())
        // No caption bar reported at all (#1816): the bar's own view, hidden
        // by the keyboard, is the only measure of it.
        val frame = hiddenBarHeight()
        val bar = if (captionGone) caption else frame
        val navigation = insets.getInsets(WindowInsets.Type.navigationBars()).bottom
        if (bar <= 0 || (navigation > 0 && handedNavigationBar() == 0)) {
            giveBack()
            return false
        }
        val input = root.findViewById<View>(android.R.id.inputArea) ?: return false
        if (input.visibility != View.VISIBLE || input.height == 0) return false
        val inputBottom = bottomInRoot(root, input) ?: return false
        logShape(root, inputBottom, bar, caption, frame)
        if (retakes < MAX_RETAKES && takeReserved(root, input)) {
            retakes++
            return true
        }
        moveDown(root, inputBottom, bar)
        reachScreenBottom(root, bar)
        return false
    }

    /** Where [input]'s bottom edge is in [root], or null when it is not under it. */
    private fun bottomInRoot(root: ViewGroup, input: View): Int? {
        var bottom = input.height
        var view: View = input
        while (true) {
            bottom += view.top
            val parent = view.parent as? ViewGroup ?: return null
            if (parent === root) return bottom
            view = parent
        }
    }

    /** The view right under [root] that holds [input]. */
    private fun outermost(root: ViewGroup, input: View): View? {
        var view: View = input
        while (true) {
            val parent = view.parent as? ViewGroup ?: return null
            if (parent === root) return view
            view = parent
        }
    }

    /**
     * One Diagnostics line on what the window looks like with the bar gone,
     * so a report says at once where the room went: inside the window, below
     * it, or nowhere.
     */
    private fun logShape(root: ViewGroup, inputBottom: Int, bar: Int, caption: Int, frame: Int) {
        if (shapesLogged >= MAX_SHAPE_LINES) return
        root.getLocationOnScreen(at)
        val screen = screenHeight(root)
        val line = "bar ${bar}px (caption $caption, view $frame), window ${at[1]}..${at[1] + root.height}px " +
            "of a ${screen}px screen, keyboard ends at ${inputBottom}px"
        if (line == lastShape) return
        lastShape = line
        shapesLogged++
        report(line)
    }

    private fun screenHeight(root: View): Int =
        root.context.getSystemService(WindowManager::class.java)?.maximumWindowMetrics?.bounds?.height() ?: 0

    /** Zeroes every bottom margin and padding from [input] out to [root]; true when there was one. */
    private fun takeReserved(root: ViewGroup, input: View): Boolean {
        var found = false
        var view: View = input
        while (view !== root) {
            val margins = view.layoutParams as? ViewGroup.MarginLayoutParams
            if (margins != null && margins.bottomMargin > 0) {
                remember(Taken(view, padding = false, px = margins.bottomMargin))
                margins.bottomMargin = 0
                view.layoutParams = margins
                found = true
            }
            val parent = view.parent as? ViewGroup ?: break
            if (parent.paddingBottom > 0) {
                remember(Taken(parent, padding = true, px = parent.paddingBottom))
                parent.setPadding(parent.paddingLeft, parent.paddingTop, parent.paddingRight, 0)
                found = true
            }
            view = parent
        }
        return found
    }

    private fun remember(room: Taken) {
        taken.removeAll { it.view === room.view && it.padding == room.padding }
        taken += room
        report("${room.px}px of ${if (room.padding) "padding" else "margin"} of ${room.view.javaClass.simpleName} taken back")
    }

    /** Moves the window's content down over a gap of up to [bar] px that no margin or padding explains. */
    private fun moveDown(root: ViewGroup, inputBottom: Int, bar: Int) {
        val input = root.findViewById<View>(android.R.id.inputArea) ?: return
        val view = outermost(root, input) ?: return
        // What is already moved counts as moved: the layout knows nothing of it.
        val gap = root.height - inputBottom
        // A taller gap is not the bar's: a window between two layouts.
        val shift = if (gap in 1..bar) gap.toFloat() else 0f
        if (view.translationY == shift) return
        if (shift == 0f && moved !== view) return
        view.translationY = shift
        moved = view
        // The app's insets are read off where the input area stands.
        root.requestLayout()
        report("window ${root.height}px, keyboard ended at ${inputBottom}px, moved down by ${shift.toInt()}px")
    }

    /**
     * The window itself ends above the screen's bottom edge by no more than
     * the bar's height: the room is outside it, where nothing in it can
     * reach. The platform lays the keyboard's window out over the navigation
     * bar ([WindowManager.LayoutParams.setFitInsetsSides] leaves the bottom
     * out), so a window held above it is one fitted to the navigation bar,
     * and it is asked not to be.
     */
    private fun reachScreenBottom(root: ViewGroup, bar: Int) {
        if (fitTypesBefore != null) return
        val screen = screenHeight(root)
        if (screen <= 0) return
        root.getLocationOnScreen(at)
        val short = screen - (at[1] + root.height)
        if (short !in 1..bar) return
        val win = window() ?: return
        val attributes = win.attributes
        val types = attributes.fitInsetsTypes
        val wanted = types and WindowInsets.Type.navigationBars().inv()
        if (wanted == types) {
            report("window ends ${short}px above the screen's bottom edge, not fitted to the navigation bar")
            return
        }
        fitTypesBefore = types
        attributes.fitInsetsTypes = wanted
        win.attributes = attributes
        report("window ended ${short}px above the screen's bottom edge; asked for the whole height")
    }

    private fun giveBack() {
        moved?.translationY = 0f
        moved = null
        fitTypesBefore?.let { types ->
            fitTypesBefore = null
            window()?.let { win ->
                val attributes = win.attributes
                attributes.fitInsetsTypes = types
                win.attributes = attributes
            }
        }
        if (taken.isEmpty()) return
        for (room in taken) {
            val view = room.view
            if (room.padding) {
                view.setPadding(view.paddingLeft, view.paddingTop, view.paddingRight, room.px)
            } else {
                val margins = view.layoutParams as? ViewGroup.MarginLayoutParams ?: continue
                margins.bottomMargin = room.px
                view.layoutParams = margins
            }
        }
        taken.clear()
        // The window works its own margins out again from the insets.
        decor?.requestApplyInsets()
    }

    private fun report(line: String) {
        if (line == lastLogged) return
        lastLogged = line
        log(line)
    }

    private companion object {
        /** Enough for a phone that puts its margin back with each insets dispatch of one showing. */
        const val MAX_RETAKES = 12

        /** Shape lines per request: the first layout, the one after the room is taken, and a spare. */
        const val MAX_SHAPE_LINES = 3
    }
}
