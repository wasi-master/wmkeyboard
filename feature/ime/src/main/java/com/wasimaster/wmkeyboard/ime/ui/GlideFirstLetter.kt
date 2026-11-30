package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import com.wasimaster.wmkeyboard.core.gesture.GesturePoint
import com.wasimaster.wmkeyboard.core.input.composer.VietnameseTelexComposer
import com.wasimaster.wmkeyboard.core.input.composer.VietnameseVniComposer
import com.wasimaster.wmkeyboard.core.layout.FlickDirection
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.canHoldAlternates
import com.wasimaster.wmkeyboard.core.layout.flickKey
import com.wasimaster.wmkeyboard.core.layout.hasFlicks
import com.wasimaster.wmkeyboard.core.layout.holdIsSpokenFor
import com.wasimaster.wmkeyboard.core.settings.GlidePauseLetters
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import kotlin.math.abs
import kotlin.math.hypot

/*
 * A word's first letter picked off its key before the glide starts (#1519).
 *
 * A pause mid-glide offers a key's extra letters (GlideLetterPick.kt), but
 * nothing is a glide until the finger moves, so the first key never had a
 * pause to offer them on: holding it still is the key's own press and hold.
 * With the setting on, that hold puts up the same letters instead. Sliding
 * onto one picks it. Lifting there types it alone, as its flick or its popup
 * would; carrying on to another key starts the glide with it, and the word
 * has to begin with it (`GlidePin.leads`).
 *
 * It takes the place of what the hold does on those keys, the popup included,
 * which is why it has a switch of its own rather than coming with the pause.
 * Until the hold is due nothing is consumed, drawn or decided: a finger that
 * moves, a second finger, or a lift gives the touch back, and it is the tap,
 * flick, glide or press and hold it would have been.
 *
 * Kept out of KeyboardScreen.kt, whose glide loop is near ART's method-size
 * limit; [chooseFirstLetter] follows the finger for that loop until it has
 * lifted, gone or begun a glide.
 */

/**
 * One touch's hold on its first key. Lives on [RestGate], which the grid's
 * loop and every key already share, so neither needed another parameter.
 *
 * Plain fields but for [padUp]: the rest is written and read from pointer
 * handlers and their jobs, on the main thread, and nothing draws from it.
 */
@Stable
internal class FirstLetterHold {

    /** Whether a hold here may pick a letter at all; see [holdsFirstLetter]. */
    var on = false

    /** The letters are up, and the held key's own cross stands down for them. */
    var padUp by mutableStateOf(false)

    /** The finger is down on a key with letters to offer, and the hold is not due yet. */
    var waiting = false
        private set

    /** When the hold is due: when the key's own press and hold would be. */
    var dueAt = 0L
        private set

    /** The held key, and which of its letters it offers. */
    var key: Key? = null
        private set
    var source = GlidePauseLetters.FLICKS
        private set

    /** Where the finger is, and the finger: its id, or [NO_FINGER] while the hold is the key's. */
    var x = 0f
        private set
    var y = 0f
        private set
    var finger = NO_FINGER
        private set

    /** This touch's glide began out of the letters, with [letter] or without one. */
    var went = false

    /** The letter picked, or null for the held key's own. */
    var letter: PauseLetter? = null

    private var downX = 0f
    private var downY = 0f

    /**
     * A touch landed on [key], null where its hold is not this one's to take.
     * [holdMs] is the press and hold delay. Nothing waits unless the setting
     * is on here ([on]), the key's hold is free ([holdIsFree]) and it has
     * letters to offer.
     */
    fun land(id: Long, x: Float, y: Float, t: Long, key: Key?, source: GlidePauseLetters, holdMs: Long) {
        went = false
        letter = null
        waiting = on && key != null && key.holdIsFree() && pauseLettersOf(key, source).isNotEmpty()
        finger = if (waiting) id else NO_FINGER
        this.key = key
        this.source = source
        this.x = x
        this.y = y
        downX = x
        downY = y
        dueAt = t + holdMs
    }

    /**
     * One event before the hold is due: the finger is at [x], [y]. Lifted,
     * joined by another finger or taken by another gesture it is not [alone],
     * and then, or past [radiusPx] from where it landed, the hold goes back to
     * the key.
     */
    fun follow(x: Float, y: Float, alone: Boolean, radiusPx: Float) {
        if (!waiting) return
        if (!alone || hypot(x - downX, y - downY) > radiusPx) {
            letGo()
            return
        }
        this.x = x
        this.y = y
    }

    /** Gives the hold back to the key, if it has not come due. */
    fun letGo() {
        if (!waiting) return
        waiting = false
        finger = NO_FINGER
    }

    /**
     * Whether the hold has come due at [now], which ends the wait. Its finger
     * stays taken, so the key's own long press, due at the same moment, does
     * nothing whichever of the two gets there first ([takes]).
     */
    fun due(now: Long): Boolean {
        if (!waiting || now < dueAt) return false
        waiting = false
        return true
    }

    /** Whether [id]'s press and hold is this one's, so the key's does nothing. */
    fun takes(id: Long): Boolean = id == finger

    companion object {
        const val NO_FINGER = Long.MIN_VALUE
    }
}

/**
 * [FirstLetterHold.due], asked on every turn of the glide loop: with [event],
 * or null when a timer ran out, at [now]. Asked on events too, because a
 * finger that trembles on the glass sends them faster than a timer already
 * overdue can fire. The event that finds the hold due is consumed, which is
 * what tells the key its press is over.
 */
internal fun FirstLetterHold.dueOn(event: PointerEvent?, radiusPx: Float, now: Long): Boolean {
    if (!waiting) return false
    if (event == null) return due(now)
    val change = event.changes.firstOrNull { it.id.value == finger }
    if (change == null) {
        letGo()
        return false
    }
    val alone = change.pressed && !change.isConsumed && event.changes.none { it.id != change.id && it.pressed }
    follow(change.position.x, change.position.y, alone, radiusPx)
    return due(change.uptimeMillis).also { if (it) change.consume() }
}

/**
 * Whether nothing but the key's popup is behind a press and hold on this key.
 * A hold that repeats the key or runs an action keeps doing that. A key with
 * flick arms runs no hold action, so only its repeat counts.
 */
internal fun Key.holdIsFree(): Boolean = !holdIsSpokenFor() && (hasFlicks() || canHoldAlternates())

/**
 * The key that typing [letter] alone presses: the flick arm it came from, so
 * Shift, the arm's own shifted form and everything else about a flick apply.
 * Null for a letter from the popup, which is typed as a pick from it is.
 */
internal fun FirstLetterHold.armOf(letter: PauseLetter): Key? =
    if (source == GlidePauseLetters.FLICKS) key?.flickKey(letter.direction) else null

/**
 * Whether holding a key may pick the word's first letter in the field [state]
 * is for: the setting and the pause it belongs to are both on, and a swipe
 * here is typed as the letters it spells. The field half is the service's
 * `glideAllowed`: the grid's loop runs wherever the layout can be glided, and
 * a lift in a password box is refused only there, so a hold has to ask first.
 *
 * Not under two-thumb typing, which reads its strokes another way, nor where
 * keys are converted or transliterated (Pinyin, Double Pinyin, kana, Avro): a
 * letter picked there says nothing about the reading. Telex and VNI glide
 * whole words, so they do have it.
 */
internal fun holdsFirstLetter(state: KeyboardUiState): Boolean {
    val gesture = state.settings.gesture
    if (!gesture.pauseLetters || !gesture.holdFirstLetter || gesture.twoThumbGlide) return false
    val composer = state.composer
    val vietnamese = composer === VietnameseTelexComposer || composer === VietnameseVniComposer
    if (composer.isConversion || composer.isTransliterating && !vietnamese) return false
    if (state.typingTestActive) return state.settings.typingTest.glide
    val box = state.captureTarget()
    return box?.takesWords ?: state.allowsGestureTyping
}

/**
 * [LocalRestGate] for the grid drawing [state], told whether a hold may pick a
 * letter there. Called where the grid read the local, so `KeyRows` is no
 * larger for it. Never while a screen reader explores by touch: there a
 * double tap and hold is how a key's popup is opened and read out.
 */
@Composable
internal fun gridRestGate(state: KeyboardUiState): RestGate {
    val gate = LocalRestGate.current
    val on = holdsFirstLetter(state) && !LocalTouchExploration.current
    SideEffect { gate.firstLetter.on = on }
    return gate
}

/** How far past the edge of its cell a finger may drift and still be on the letter it picked, in cells. */
private const val ON_LETTER_SLACK = 0.25f

/** How far above where the finger stopped a lift types nothing, in cells; only off the top of the grid. */
private const val OFF_TOP_CELLS = 1.5f + ON_LETTER_SLACK

/** The time between a led stroke's first samples, which stand where the finger was held. */
private const val START_STEP_MS = 10L

/**
 * Where a finger goes once a hold has put [letters] up, on cells [cellW] by
 * [cellH] around [anchorX], [anchorY]. Pure: fed points, it says how the touch
 * [end]s.
 *
 * As mid-glide, the first letter the finger lands on is the pick. It stays
 * the pick, since the way on to the next key can cross another letter or the
 * held key itself. Unlike mid-glide the finger may stop there and lift, so a
 * pick is not a glide yet. It becomes one when the finger is off that letter
 * by more than [ON_LETTER_SLACK] and off the held key, with the keys beneath
 * it. That can be inside the pad: "ša" goes to the key beside the one held.
 * With no pick, leaving the pad is an ordinary glide off the held key.
 *
 * Off the top of the keys nothing starts, and a lift there types nothing. On
 * the top row the pad's upper cells are over that edge, so there a lift types
 * nothing only past them.
 */
internal class FirstLetterChoice(
    private val letters: List<PauseLetter>,
    private val anchorX: Float,
    private val anchorY: Float,
    private val cellW: Float,
    private val cellH: Float,
) {

    /** How the touch ended. */
    enum class End {
        /** It was cancelled: nothing is typed. */
        NOTHING,

        /** It lifted: [letter] is typed alone, or the held key when there is none. */
        TYPES,

        /** It went on, and is a glide from here. */
        GLIDES,
    }

    var end: End? = null
        private set

    /** The letter picked. */
    var letter: PauseLetter? = null
        private set

    /**
     * The way from the pick, or from the held key with none, to where the
     * finger is now. Its first point is the last one on the letter, the bend
     * after it is where the word goes on, and what is between is cut as the
     * walk out of a mid-glide pick is ([cutPickExits]).
     */
    val walk = ArrayList<GesturePoint>()

    private val directions = letters.map { it.direction }

    /** One move. True when it picked a letter. */
    fun move(x: Float, y: Float, t: Long): Boolean {
        val point = GesturePoint(x, y, t)
        val here = pauseLetterAt(directions, x - anchorX, y - anchorY, cellW, cellH)
        val picked = letter
        if (picked == null) {
            val landed = letters.getOrNull(here)
            if (landed != null || onHeldKey(x, y)) walk.clear()
            if (landed != null || !onHeldKey(x, y)) walk.add(point)
            letter = landed
            if (here == PAD_LEFT && y >= 0f) end = End.GLIDES
            return landed != null
        }
        if (letters.getOrNull(here) === picked) walk.clear()
        walk.add(point)
        if (y >= 0f && !onHeldKey(x, y) && !onLetter(picked, x, y)) end = End.GLIDES
        return false
    }

    /** The finger lifted at [x], [y], which may be on past its last move. */
    fun lift(x: Float, y: Float) {
        if (letter == null) {
            letter = letters.getOrNull(pauseLetterAt(directions, x - anchorX, y - anchorY, cellW, cellH))
        }
        end = if (y < minOf(0f, anchorY - cellH * OFF_TOP_CELLS)) End.NOTHING else End.TYPES
    }

    /** Another finger landed, another gesture took this one, or the touch was lost. */
    fun cancel() {
        end = End.NOTHING
    }

    /**
     * The first samples of the stroke [walk] goes on with: where the finger
     * was held, as it left. Not from when it landed, or the hold would count
     * as drawing time, and beside it no later pause would look like one. One
     * short of [COMMIT_MIN_POINTS], which a lift counts after the walk is cut:
     * cut to a single point, it still leaves enough to be sent.
     */
    fun start(): List<GesturePoint> {
        val left = walk.first().t
        return List(COMMIT_MIN_POINTS - 1) { i ->
            GesturePoint(anchorX, anchorY, left - (COMMIT_MIN_POINTS - 1 - i) * START_STEP_MS)
        }
    }

    private fun onHeldKey(x: Float, y: Float): Boolean =
        abs(x - anchorX) < cellW / 2f && abs(y - anchorY) < cellH / 2f

    private fun onLetter(letter: PauseLetter, x: Float, y: Float): Boolean {
        val at = FlickDirection.gridOrder.indexOf(letter.direction)
        val across = (x - anchorX) / cellW - (at % 3 - 1)
        val down = (y - anchorY) / cellH - (at / 3 - 1)
        return abs(across) <= 0.5f + ON_LETTER_SLACK && abs(down) <= 0.5f + ON_LETTER_SLACK
    }
}

/**
 * The hold came due: puts the key's letters up on [pad], over its [cell], and
 * follows the finger until it has lifted, been cancelled or gone on. Null, and
 * nothing shown, when the key went from under the finger meanwhile.
 *
 * Every event is consumed, so no other gesture and not the key itself reads
 * any of it. Whatever ends it, this loop being cancelled included, takes the
 * letters down.
 */
internal suspend fun AwaitPointerEventScope.chooseFirstLetter(
    hold: FirstLetterHold,
    pad: GlideLetterPadState,
    cell: Rect?,
    swipes: FingerSwipeGate,
    tick: () -> Unit,
): FirstLetterChoice? {
    if (cell == null || !pad.offersAt(hold.dueAt, hold.source) { hold.key }) return null
    if (!pad.open(hold.x, hold.y, cell.width, cell.height, starts = true)) return null
    val choice = FirstLetterChoice(pad.letters, pad.anchorX, pad.anchorY, pad.cellW, pad.cellH)
    try {
        hold.padUp = true
        tick()
        while (choice.end == null) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id.value == hold.finger }
            // A touch the system took away arrives as a lift already consumed.
            val lost = change == null || change.isConsumed || swipes.claimed ||
                event.changes.any { it.id.value != hold.finger && it.pressed }
            change?.consume()
            when {
                lost || change == null -> choice.cancel()
                !change.pressed -> choice.lift(change.position.x, change.position.y)
                choice.move(change.position.x, change.position.y, change.uptimeMillis) -> {
                    choice.letter?.let(pad::keepOnly)
                    tick()
                }
            }
        }
    } finally {
        pad.close()
        hold.padUp = false
    }
    hold.letter = choice.letter
    hold.went = choice.end == FirstLetterChoice.End.GLIDES
    return choice
}
