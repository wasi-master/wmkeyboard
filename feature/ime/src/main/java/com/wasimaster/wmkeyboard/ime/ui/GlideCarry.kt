package com.wasimaster.wmkeyboard.ime.ui

import com.wasimaster.wmkeyboard.core.gesture.GesturePoint
import com.wasimaster.wmkeyboard.core.gesture.KeyCenter
import com.wasimaster.wmkeyboard.ime.PinnedKeys
import kotlin.math.hypot

/**
 * Picking a word and gliding on without lifting (#1639, off by default): what
 * the ambiguity picker's finger has decided, and where the next word starts.
 *
 * Without it a picker ends the stroke: the finger chooses, and lifts (#96).
 * With it, sliding onto a word and back down to the keys picks that word, and
 * the same finger can draw another. To the service the pick is a lift, sent
 * the moment it is made, so the word is spaced, learned and undone exactly as
 * one picked by lifting, and whatever comes next is a stroke of its own. It is
 * not chained the way a spacebar crossing chains words: those are read
 * together at the lift, teach no shape, and all go if the stroke is cancelled.
 *
 * **Which word.** Not the last one the finger touched. Coming back down from
 * a second row passes over the first, and going up to the second does too.
 * So a word entered from below or from the side is the choice at once, and
 * one entered through its top edge, on the way down, only once the finger has
 * stayed on it for [SETTLE_MS]. The pick is made when the finger is clear
 * below every word, so moving along the row, or between rows, picks nothing.
 * Sliding up past all of them lets the choice go. Straight down from where
 * the stroke stopped never touches a word, so it is the cancel it always was.
 *
 * **Where the next word starts.** At a stop on a letter. The trip there is
 * dropped whole, so nothing it passes can be read as a letter, and whichever
 * engine reads the word gets an ordinary stroke. A spacebar crossing can
 * leave its walk in the word because that walk climbs straight off a bar
 * everybody can see; this one can start anywhere and go any way, so there is
 * nothing to tell it from letters. A turn could mark the start too, except
 * that the second letter is often straight on from the walk. The stop that
 * ends the drag down does not count, since nearly every pick has one: the
 * first stop within a key of the pick is skipped, and any later one counts.
 *
 * Holds no Compose state and no geometry but what it is told, so every rule
 * above is tested with made-up points and times. Lives on [GlidePickerState],
 * which the pointer loop already has, and is reset at each touch.
 */
internal class GlideCarry {

    private enum class Phase {
        /** Nothing to do with a pick: an ordinary stroke, or the word after one being drawn. */
        OFF,

        /** The words are up, and one can be carried on from. */
        CHOOSING,

        /** A word has been picked and the next has not started. */
        WALKING,

        /** The finger stopped on the next word's first letter and has not left it. */
        READY,
    }

    private var phase = Phase.OFF

    /** A word has been picked off this touch, so what it draws now did not start at its down. */
    var carried = false
        private set

    /** The words are up and one can be carried on from. */
    val choosing: Boolean
        get() = phase == Phase.CHOOSING

    /**
     * The finger has a word, or is settling on one: a move away from the
     * words is a pick on its way, not the stroke carrying on (#1726).
     */
    val holding: Boolean
        get() = phase == Phase.CHOOSING && (chosen != NONE || passing != NONE)

    /** Between a pick and the next word: samples belong to no word, and a lift types nothing. */
    val waiting: Boolean
        get() = phase == Phase.WALKING || phase == Phase.READY

    private var chosen = NONE

    /** The word entered on the way down, and when: the choice only if the finger stays. */
    private var passing = NONE
    private var passingSince = 0L

    /** The finger went up past the words, which lets go of the one it had. */
    private var letGo = false
    private var lastY = 0f

    /** Where the finger has been resting since the pick. */
    private val still = GlideDwell()

    /** This rest has been answered: nothing starts until the finger moves on. */
    private var spent = false
    private var firstRest = false
    private var pickX = 0f
    private var pickY = 0f
    private var tailPx = 0f

    val restX: Float
        get() = still.stillX
    val restY: Float
        get() = still.stillY

    /** The next word's first sample: where the finger stopped, as it was told so. */
    var start = GesturePoint(0f, 0f)
        private set

    /** A new touch. */
    fun reset() {
        phase = Phase.OFF
        carried = false
    }

    /** The words went away without a pick, and the stroke goes on drawing the same word (#1726). */
    fun dismissed() {
        if (phase == Phase.CHOOSING) phase = Phase.OFF
    }

    /** The picker opened under a finger at [anchorY]; not [on] leaves it to the lift alone. */
    fun opened(anchorY: Float, on: Boolean) {
        phase = if (on) Phase.CHOOSING else Phase.OFF
        chosen = NONE
        passing = NONE
        letGo = false
        lastY = anchorY
    }

    /**
     * One move while [choosing]. [over] is the word the finger is on or
     * [NONE], [overTop] that word's top edge, and [top] and [bottom] the edges
     * of all the words together; [keyPx] is the height they are spaced in.
     * Returns the index of the word this move picked, or [NONE].
     */
    fun choose(over: Int, overTop: Float, top: Float, bottom: Float, keyPx: Float, y: Float, t: Long): Int {
        if (passing != NONE && t - passingSince >= SETTLE_MS) take(passing)
        var picked = NONE
        when {
            over == NONE -> {
                passing = NONE
                if (y < top - keyPx * LET_GO_KEYS) {
                    chosen = NONE
                    letGo = true
                } else if (y > bottom + keyPx * CLEAR_KEYS) {
                    picked = chosen
                }
            }
            over == chosen -> passing = NONE
            over == passing -> Unit
            lastY < overTop && (chosen != NONE || letGo) -> {
                passing = over
                passingSince = t
            }
            else -> take(over)
        }
        lastY = y
        return picked
    }

    private fun take(word: Int) {
        chosen = word
        passing = NONE
        letGo = false
    }

    /**
     * The word was picked with the finger at [x], [y]: the next one has yet to
     * start. A first stop within [tailPx] of here is the end of the drag down.
     */
    fun picked(x: Float, y: Float, t: Long, tailPx: Float) {
        phase = Phase.WALKING
        carried = true
        still.reset(x, y, t)
        spent = false
        firstRest = true
        pickX = x
        pickY = y
        this.tailPx = tailPx
    }

    /**
     * How long to wait for the next event before asking [rested], or null to
     * wait for the event alone. A still finger sends none, which is why the
     * stop is timed rather than looked for on the next move (see [GlideDwell]).
     */
    fun timeout(now: Long, pauseMs: Long): Long? =
        if (phase != Phase.WALKING || spent) null else still.stillSince + pauseMs - now

    /** Whether the finger has stopped for [pauseMs] and not been answered yet. */
    fun rested(now: Long, pauseMs: Long): Boolean =
        phase == Phase.WALKING && !spent && now - still.stillSince >= pauseMs

    /**
     * Answers a stop [rested] found: true when the next word starts at
     * [restX], [restY]. False where that is no letter, or the stop only ended
     * the drag down. Either answer settles this stop, so a timer waiting on
     * it cannot fire again until the finger has moved.
     */
    fun rest(now: Long, onLetter: Boolean): Boolean {
        val tail = firstRest && hypot(restX - pickX, restY - pickY) < tailPx
        firstRest = false
        if (tail || !onLetter) {
            spent = true
            return false
        }
        phase = Phase.READY
        start = GesturePoint(restX, restY, now)
        return true
    }

    /**
     * One move while [waiting]. True when it left the next word's first letter
     * by more than [slopPx], the distance a new touch has to cover before it
     * is a glide: [start] is that word's first sample and this move its next.
     * Until then the finger may rest within [radiusPx] and still be stopped.
     */
    fun move(x: Float, y: Float, t: Long, radiusPx: Float, slopPx: Float): Boolean {
        if (phase == Phase.WALKING) {
            val since = still.stillSince
            still.sample(x, y, t, radiusPx)
            if (still.stillSince != since) spent = false
            return false
        }
        if (phase != Phase.READY || hypot(x - start.x, y - start.y) <= slopPx) return false
        phase = Phase.OFF
        return true
    }

    companion object {
        /** No word. */
        const val NONE = -1

        /** How long the finger stays on a word it came down onto before that word is the choice. */
        const val SETTLE_MS = 150L

        /** How far below every word a pick is made, and how far above them one is let go, in key heights. */
        const val CLEAR_KEYS = 0.25f
        const val LET_GO_KEYS = 0.5f

        private const val MIN_PAUSE_MS = 100L

        /** The longest the stop gets: half the hold's old 1 s ceiling (#1724). */
        private const val MAX_PAUSE_MS = 500L

        /**
         * How long to stop on the next word's first letter: half the picker's
         * own hold, so one slider sets both, and never so short that a finger
         * slowing into a turn has stopped. Nor longer than [MAX_PAUSE_MS]: a
         * hold set long so a slow word is never interrupted is no reason to
         * stand on a letter for seconds.
         */
        fun pauseMs(dwellMs: Long): Long = (dwellMs / 2).coerceIn(MIN_PAUSE_MS, MAX_PAUSE_MS)
    }
}

/**
 * Whether the word drawn after a pick never got going: too few samples, or
 * never a letter away from where it started (see [glideStrokeIsTap]). It types
 * nothing. A touch that small is a tap on its key, but this one was a glide
 * before it and nobody is tapping.
 */
internal fun carriedStrokeIsStub(points: List<GesturePoint>, keyWidthPx: Float): Boolean {
    val first = points.firstOrNull() ?: return true
    var reach = 0f
    for (point in points) reach = maxOf(reach, hypot(point.x - first.x, point.y - first.y))
    return glideStrokeIsTap(reach, points.size, keyWidthPx)
}

/** The grid as the stroke began: letters picked off keys (#1519) belong to the word they were picked in. */
internal fun List<KeyCenter>.withoutPicks(): List<KeyCenter> = (this as? PinnedKeys)?.base ?: this
