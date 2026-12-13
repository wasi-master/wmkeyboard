package com.wasimaster.wmkeyboard.ime.ui

import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.WindowInsets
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
 * Left alone while the navigation bar has an inset of its own that the
 * keyboard was not handed: that room is the bar's, and somebody else is
 * keeping it.
 */
@RequiresApi(Build.VERSION_CODES.R)
class KeyboardBarRoom(
    /** The navigation bar inset the keyboard's own view was last handed, in px. */
    private val handedNavigationBar: () -> Int,
    private val log: (String) -> Unit,
) {
    /** A bottom margin or padding taken out of [view], to be given back. */
    private class Taken(val view: View, val padding: Boolean, val px: Int)

    private var decor: ViewGroup? = null
    private val taken = mutableListOf<Taken>()
    private var moved: View? = null

    /** Times the room was taken out again, so a phone that fights for it wins the margins, not the frame rate. */
    private var retakes = 0
    private var lastLogged: String? = null

    private val onPreDraw = ViewTreeObserver.OnPreDrawListener { !takeBack() }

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
        if (next == null) return
        if (hide) next.viewTreeObserver.addOnPreDrawListener(onPreDraw) else giveBack()
    }

    /** Takes the room out; true when the window has to be laid out again before it is drawn. */
    private fun takeBack(): Boolean {
        val root = decor ?: return false
        val insets = root.rootWindowInsets ?: return false
        val bar = insets.getInsetsIgnoringVisibility(WindowInsets.Type.captionBar()).bottom
        val navigation = insets.getInsets(WindowInsets.Type.navigationBars()).bottom
        val barGone = bar > 0 && !insets.isVisible(WindowInsets.Type.captionBar())
        if (!barGone || (navigation > 0 && handedNavigationBar() == 0)) {
            giveBack()
            return false
        }
        val input = root.findViewById<View>(android.R.id.inputArea) ?: return false
        if (input.visibility != View.VISIBLE || input.height == 0) return false
        if (retakes < MAX_RETAKES && takeReserved(root, input)) {
            retakes++
            return true
        }
        moveDown(root, input, bar)
        return false
    }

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
    private fun moveDown(root: ViewGroup, input: View, bar: Int) {
        var bottom = input.height
        var view: View = input
        while (true) {
            bottom += view.top
            val parent = view.parent as? ViewGroup ?: return
            if (parent === root) break
            view = parent
        }
        val gap = root.height - bottom
        // A taller gap is not the bar's: a window between two layouts.
        val shift = if (gap in 1..bar) gap.toFloat() else 0f
        if (view.translationY == shift) return
        if (shift == 0f && moved !== view) return
        view.translationY = shift
        moved = view
        // The app's insets are read off where the input area stands.
        root.requestLayout()
        report("window ${root.height}px, keyboard ended at ${bottom}px, moved down by ${shift.toInt()}px")
    }

    private fun giveBack() {
        moved?.translationY = 0f
        moved = null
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
    }
}
