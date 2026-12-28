package com.wasimaster.wmkeyboard.ime

import android.view.inputmethod.CursorAnchorInfo
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * How wide a character and how tall a line are in the field, on screen, for a
 * spacebar cursor drag that moves the caret as far as the finger goes (#1955).
 *
 * No editor can be asked for either. What one reports is where its caret is,
 * so a line is measured off the caret itself, and a character off how far the
 * caret went for how many characters: the first guess is a share of the line,
 * and every step the drag takes makes it better.
 *
 * Main thread only.
 */
class CaretPace {
    /** Whether a drag is measuring now; both sizes read 0 while none is. */
    private var running = false
    private var charWidth = 0f
    private var lineHeight = 0f
    private var lastIndex = -1
    private var lastX = 0f
    private var lastTop = 0f

    /** A character's width in px, or 0 while the field has said nothing. */
    val charPx: Float get() = if (running) charWidth else 0f

    /** A line's height in px, or 0 while the field has said nothing. */
    val linePx: Float get() = if (running) lineHeight else 0f

    fun start() {
        running = true
        lastIndex = -1
    }

    fun stop() {
        running = false
    }

    /** The field said where its caret is. */
    fun onReport(info: CursorAnchorInfo) {
        if (!running) return
        val at = caretAnchorOf(info) ?: return
        onCaret(info.selectionStart, at.x, at.top, at.bottom)
    }

    /** The caret is before character [index], [top] to [bottom] at [x] on screen. */
    internal fun onCaret(index: Int, x: Float, top: Float, bottom: Float) {
        val height = bottom - top
        if (!running || height <= 0f) return
        // Another field, or its text another size: what was measured is not its.
        if (abs(height - lineHeight) > height * SizeChanged) {
            lineHeight = height
            charWidth = height * CharOfLine
        }
        if (lastIndex >= 0 && index != lastIndex) {
            val down = abs(top - lastTop)
            val across = abs(x - lastX)
            if (down < height / 2f) {
                val each = across / abs(index - lastIndex)
                // Past two lines' height it is a tab or a jump, not a letter.
                if (each > height * NarrowestOfLine && each < height * 2f) {
                    charWidth += (each - charWidth) * Learn
                }
            } else {
                // The gap between lines counts too, which the caret leaves out.
                val pitch = down / (down / height).roundToInt().coerceAtLeast(1)
                if (pitch < height * WidestPitch) lineHeight = pitch
            }
        }
        lastIndex = index
        lastX = x
        lastTop = top
    }

    private companion object {
        /** An average letter against the caret's height. */
        const val CharOfLine = 0.42f
        const val NarrowestOfLine = 0.08f
        const val SizeChanged = 0.6f
        const val WidestPitch = 1.6f

        /** How much of each new reading is taken: one wide letter does not set the pace. */
        const val Learn = 0.3f
    }
}
