package com.wasimaster.wmkeyboard.ime.floating

import com.wasimaster.wmkeyboard.core.accessibility.ScreenBox
import kotlin.math.roundToInt

/** How much room a text takes at one size and width, in pixels. */
internal class TextRoom(
    val width: Int,
    val height: Int,
    /** Its widest word: narrower than this, the word would be broken in two. */
    val word: Int,
)

/** Where a translation is drawn and at what size; [cut] when even the smallest size did not fit. */
internal data class PlacedText(val box: ScreenBox, val sizeSp: Int, val cut: Boolean)

/**
 * Fits a translation over the text it stands for (#1592). It keeps the
 * original's size where it can. Where it would come out much smaller, being
 * longer, it first spreads into the empty space round the original, and only
 * then is it drawn smaller, down to [MIN_SP]. What does not fit at that is
 * cut, and the overlay shows the whole of it on a tap.
 *
 * Plain numbers, with the measuring handed in, so it can be tested off a phone.
 */
internal object ScreenTextFit {

    /** The smallest size a translation is drawn at, which grows with the phone's font size. */
    const val MIN_SP = 10

    /** The largest, for text whose own size is only guessed from its box, and for text whose lines were measured. */
    const val MAX_GUESSED_SP = 20
    const val MAX_MEASURED_SP = 32

    /** A line is about this much taller than the letters' own size. */
    private const val LINE_TO_SIZE = 1.25f

    /** How much smaller than the original a translation may be before it takes the space round it. */
    private const val COMFORTABLE = 0.8f

    /** How wide the space it takes may make it, against the original's box. */
    private const val MAX_WIDER = 3

    /**
     * About the size the original is drawn at: its measured line's where the
     * app gave one, else the largest at which the original fills its box. A
     * button's text fills less of its box than that, hence the cap.
     */
    fun originalSp(lineHeight: Int, box: ScreenBox, pxPerSp: Float, measureOriginal: (sizeSp: Int, width: Int) -> TextRoom): Int {
        if (lineHeight > 0 && pxPerSp > 0f) {
            return (lineHeight / LINE_TO_SIZE / pxPerSp).roundToInt().coerceIn(MIN_SP, MAX_MEASURED_SP)
        }
        return largest(box, MAX_GUESSED_SP, measureOriginal) ?: MIN_SP
    }

    /**
     * Where a translation goes: over [box] at up to [wantedSp], else spread
     * into [room]. [measure] lays it out; [fromRight] keeps its right edge
     * where the original's was, for a translation read from the right.
     */
    fun place(
        box: ScreenBox,
        room: ScreenBox,
        wantedSp: Int,
        fromRight: Boolean,
        measure: (sizeSp: Int, width: Int) -> TextRoom,
    ): PlacedText {
        val top = wantedSp.coerceAtLeast(MIN_SP)
        val own = largest(box, top, measure)
        if (own != null && own >= (top * COMFORTABLE).roundToInt()) return PlacedText(box, own, cut = false)
        val wide = largest(room, top, measure)
        if (wide != null && (own == null || wide > own)) {
            return PlacedText(trimmed(box, room, measure(wide, room.width), fromRight), wide, cut = false)
        }
        return if (own != null) PlacedText(box, own, cut = false) else PlacedText(room, MIN_SP, cut = true)
    }

    /**
     * The space a translation over [box] may spread into: sideways and down,
     * half way to the nearest of [others] so two that spread never meet, and
     * never out of [area].
     */
    fun roomAround(box: ScreenBox, others: List<ScreenBox>, area: ScreenBox): ScreenBox {
        var left = area.left
        var right = area.right
        for (other in others) {
            if (other.bottom <= box.top || other.top >= box.bottom) continue
            if (other.left >= box.right) right = minOf(right, box.right + (other.left - box.right) / 2)
            if (other.right <= box.left) left = maxOf(left, box.left - (box.left - other.right) / 2)
        }
        val spare = (box.width * (MAX_WIDER - 1)).coerceAtLeast(0)
        left = maxOf(left, box.left - spare).coerceAtMost(box.left)
        right = minOf(right, box.right + spare).coerceAtLeast(box.right)
        // A line's worth more below, where nothing is.
        var bottom = minOf(area.bottom, box.bottom + box.height)
        for (other in others) {
            if (other.right <= left || other.left >= right) continue
            if (other.top >= box.bottom) bottom = minOf(bottom, box.bottom + (other.top - box.bottom) / 2)
        }
        return ScreenBox(left, box.top, right, bottom.coerceAtLeast(box.bottom))
    }

    /** Whether [text] reads from the right, by its first letter that has a direction: its own language, not the phone's. */
    fun readsFromRight(text: String): Boolean {
        var index = 0
        while (index < text.length) {
            val point = text.codePointAt(index)
            when (Character.getDirectionality(point)) {
                Character.DIRECTIONALITY_LEFT_TO_RIGHT -> return false
                Character.DIRECTIONALITY_RIGHT_TO_LEFT, Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> return true
            }
            index += Character.charCount(point)
        }
        return false
    }

    /** The largest size from [top] down to [MIN_SP] that fits in [box], or null when none does. */
    private fun largest(box: ScreenBox, top: Int, measure: (sizeSp: Int, width: Int) -> TextRoom): Int? {
        fun fits(size: Int): Boolean {
            if (box.width <= 0) return false
            val room = measure(size, box.width)
            return room.height <= box.height && room.word <= box.width
        }
        if (!fits(MIN_SP)) return null
        var low = MIN_SP
        var high = top
        while (low < high) {
            val middle = (low + high + 1) / 2
            if (fits(middle)) low = middle else high = middle - 1
        }
        return low
    }

    /** [room] no wider than [needed] wants, though never less than [box], and as near [box] as it fits. */
    private fun trimmed(box: ScreenBox, room: ScreenBox, needed: TextRoom, fromRight: Boolean): ScreenBox {
        val width = needed.width.coerceIn(box.width, room.width)
        val height = needed.height.coerceIn(box.height, room.height)
        val wanted = if (fromRight) box.right - width else box.left
        val left = wanted.coerceIn(room.left, room.right - width)
        return ScreenBox(left, box.top, left + width, box.top + height)
    }
}
