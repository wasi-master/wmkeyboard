package com.wasimaster.wmkeyboard.core.media.videogif

/**
 * Picks the frames of a video that a GIF shows.
 *
 * The GIF is [slots] equal turns of [slotUs], the first starting at
 * [startUs]. Each turn shows the frame that is on screen halfway through it.
 * So frames that come faster than the turns are dropped, and one that stays
 * up (a screen recording sends nothing while nothing moves) is stored once
 * and shown for as many turns as it lasts. Counting turns from the start
 * also means that rounding cannot add up: the GIF runs as long as the part
 * of the video does, to within half a turn.
 *
 * How long a frame stays up is only known when the next one arrives, so one
 * frame is always kept back. Frames from before [startUs] can be added too,
 * which is how a part that starts between two of them opens on the right one.
 *
 * [show] gets each frame that is picked and how many turns it has, and
 * [release] gets every frame that is done with, shown or not. A frame is not
 * released if [show] throws, because then the decoder that owns it is closed.
 */
class FramePicker<T : Any>(
    private val startUs: Long,
    private val slotUs: Long,
    private val slots: Int,
    private val show: (frame: T, turns: Int) -> Unit,
    private val release: (T) -> Unit,
) {
    private var held: T? = null

    /** How many turns have a frame. */
    var given: Int = 0
        private set

    /** Whether every turn has its frame, so no more of the video is needed. */
    val full: Boolean get() = given >= slots

    /** Takes the next [frame], which is shown from [timeUs]. Frames come in the order they are shown. */
    fun add(frame: T, timeUs: Long) {
        val before = held
        held = frame
        if (before != null) {
            give(before, turnsBefore(timeUs) - given)
            release(before)
        }
    }

    /**
     * There are no more frames. The last one gets the turns that are left or,
     * unless [toTheEnd], one more at most. False when there never was a frame.
     */
    fun finish(toTheEnd: Boolean): Boolean {
        val last = held ?: return false
        held = null
        val left = slots - given
        give(last, if (toTheEnd) left else minOf(left, 1))
        release(last)
        return true
    }

    private fun give(frame: T, turns: Int) {
        if (turns <= 0) return
        show(frame, turns)
        given += turns
    }

    /** How many turns have their middle before [timeUs]. */
    private fun turnsBefore(timeUs: Long): Int {
        val sinceFirstMiddle = timeUs - startUs - slotUs / 2
        return (-Math.floorDiv(-sinceFirstMiddle, slotUs)).coerceIn(0L, slots.toLong()).toInt()
    }
}
