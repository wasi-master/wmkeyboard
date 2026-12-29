package com.wasimaster.wmkeyboard.docshots

import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performTouchInput
import org.robolectric.Shadows.shadowOf
import java.time.Duration
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * The fingers behind [HELP_GLIDE]: strokes over several keys, two fingers at
 * once, and swipes that lift.
 *
 * A glide is sent as one burst of touch samples, so the keyboard cannot answer
 * half way through it. The Compose clock stamps the touches and the looper's
 * clock times the keyboard's own waits, and the two are not in step here: a
 * reading that lands in the middle of a stroke makes the finger look as if it
 * had been resting for a long time, and the stroke ends where the reading came.
 */

/** Touch samples of a stroke, this far apart. */
private const val GLIDE_SAMPLE_MS = 8L

/**
 * The key described or labelled as [label]. The description is asked first: a
 * letter alone in the field, or on the strip, has the same text as its key.
 */
private fun KbSteps.glideNode(label: String): SemanticsNodeInteraction {
    val part = label.length > 1
    val described = rule.onAllNodesWithContentDescription(label, substring = part, ignoreCase = true)
    return if (described.fetchSemanticsNodes().isNotEmpty()) {
        described.onFirst()
    } else {
        rule.onAllNodesWithText(label, substring = part, ignoreCase = true).onFirst()
    }
}

/** A stroke's letter as its key is named: a space is the spacebar, `^` Shift, `<` Delete. */
private fun glideName(stop: Char): String = when (stop) {
    ' ' -> "Space"
    '^' -> "Shift"
    '<' -> "Delete"
    ',' -> "Comma"
    else -> stop.toString()
}

/** Where the keys of [path] are, measured from the corner of [from]. */
private fun KbSteps.glideStops(path: String, from: SemanticsNodeInteraction): List<Offset> {
    val corner = from.fetchSemanticsNode().boundsInRoot.topLeft
    return path.map { glideNode(glideName(it)).fetchSemanticsNode().boundsInRoot.center - corner }
}

/** The looper's own clock on by [millis]: the keyboard's coroutines, and nothing drawn. */
private fun glideLooper(millis: Long) =
    shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis))

/** Lets the word be read, which is real work on another thread, without ageing the trail. */
private fun KbSteps.glideRead() {
    repeat(25) {
        glideLooper(10)
        Thread.sleep(30)
    }
    rule.mainClock.advanceTimeBy(32)
}

/**
 * One finger over the keys of [path] ([glideName]), a key's width in
 * [perKeyMillis]. With [loop] it goes round the last key once. Lifted, the word
 * is read and [rest] more passes; not lifted, nothing waits afterwards and the
 * picture is of the finger still down.
 */
internal fun KbSteps.glideStroke(
    path: String,
    lift: Boolean = true,
    perKeyMillis: Long = 110,
    loop: Boolean = false,
    rest: Long = 400,
) {
    // The dictionary loads on a thread of its own.
    pause(800)
    val first = glideNode(glideName(path.first()))
    val stops = glideStops(path, first)
    val width = glideNode("g").fetchSemanticsNode().boundsInRoot.width
    val stride = width * GLIDE_SAMPLE_MS / perKeyMillis
    val walk = ArrayList<Offset>()
    for (i in 1 until stops.size) {
        val from = stops[i - 1]
        val to = stops[i]
        val pieces = ((to - from).getDistance() / stride).toInt().coerceAtLeast(1)
        for (piece in 1..pieces) walk += from + (to - from) * (piece.toFloat() / pieces)
    }
    if (loop) {
        val centre = stops.last()
        val radius = width * 0.35f
        for (step in 0..36) {
            val angle = 2 * PI * step / 36
            walk += centre + Offset(radius * cos(angle).toFloat(), radius * sin(angle).toFloat())
        }
        walk += centre
    }
    if (lift) {
        first.performTouchInput { down(stops.first()) }
    } else {
        // The harness's own glide of one letter: a finger down, and no wait ends the shot.
        glide(path.take(1), lift = false)
    }
    first.performTouchInput { walk.forEach { moveTo(it, delayMillis = GLIDE_SAMPLE_MS) } }
    if (lift) {
        first.performTouchInput { up() }
        glideRead()
        hold(rest)
    } else {
        glideRead()
        // One more sample, for a reading of the whole stroke.
        first.performTouchInput { moveBy(Offset(1f, 0f), delayMillis = 48) }
        glideRead()
    }
}

/**
 * The finger already down stays where it is until the keyboard asks about it.
 * The looper's clock goes past the wait, and a sample makes it look.
 */
internal fun KbSteps.glideRest() {
    glideLooper(4000)
    glideNode("g").performTouchInput { moveBy(Offset(1f, 0f)) }
    glideRead()
    hold(600L)
}

/**
 * Nothing waits from here on, the wait that ends every shot included: for a
 * state that a few hundred milliseconds would end with no finger down.
 */
internal fun KbSteps.glideFreeze() {
    KbStepsImpl::class.java.getDeclaredField("frozen").apply { isAccessible = true }.setBoolean(this, true)
}

/** Both thumbs drawing at once, over [left] and [right], and both still down. */
internal fun KbSteps.glideBoth(left: String, right: String) {
    pause(800)
    val first = glideNode(left.take(1))
    val leftStops = glideStops(left, first)
    val rightStops = glideStops(right, first)
    glide(left.take(1), lift = false)
    first.performTouchInput {
        down(1, rightStops.first())
        for (i in 1..GLIDE_BOTH_SAMPLES) {
            val share = i.toFloat() / GLIDE_BOTH_SAMPLES
            updatePointerTo(0, glideAlong(leftStops, share))
            updatePointerTo(1, glideAlong(rightStops, share))
            move(delayMillis = GLIDE_SAMPLE_MS)
        }
    }
    glideRead()
}

private const val GLIDE_BOTH_SAMPLES = 60

/** The point [share] of the way along [stops], each leg taking as long as the next. */
private fun glideAlong(stops: List<Offset>, share: Float): Offset {
    val at = share * (stops.size - 1)
    val leg = at.toInt().coerceAtMost(stops.size - 2)
    return stops[leg] + (stops[leg + 1] - stops[leg]) * (at - leg)
}

/** Taps the letters of [word] with a finger, a tenth of a second each. */
internal fun KbSteps.glideTaps(word: String) {
    for (letter in word) {
        val key = glideNode(letter.toString())
        key.performTouchInput { down(center) }
        hold(40L)
        key.performTouchInput { up() }
        hold(60L)
    }
}

/**
 * One finger on the key called [label], held [holdMillis], then moved [dx] and
 * [dy] px in [millis], left there for [rest] and lifted.
 */
internal fun KbSteps.glideSwipe(
    label: String,
    dx: Float,
    dy: Float = 0f,
    holdMillis: Long = 0,
    millis: Long = 128,
    rest: Long = 0,
    lift: Boolean = true,
    settles: Boolean = true,
) {
    val key = glideNode(label)
    key.performTouchInput { down(center) }
    if (holdMillis > 0) hold(holdMillis)
    val pieces = (millis / GLIDE_SAMPLE_MS).toInt().coerceAtLeast(1)
    key.performTouchInput {
        repeat(pieces) { moveBy(Offset(dx / pieces, dy / pieces), delayMillis = GLIDE_SAMPLE_MS) }
    }
    if (rest > 0) hold(rest)
    if (lift) key.performTouchInput { up() }
    if (settles) settle()
}

/** The finger already down, moved on by [dx] and [dy]; [label] is any key still there. */
internal fun KbSteps.glideNudge(label: String, dx: Float, dy: Float) {
    glideNode(label).performTouchInput { repeat(10) { moveBy(Offset(dx / 10, dy / 10)) } }
    hold(200L)
}

/** A quick swipe of [dx] from [label] that then goes on for [more], slower, before it lifts. */
internal fun KbSteps.glideSwipeOn(label: String, dx: Float, more: Float) {
    val key = glideNode(label)
    key.performTouchInput {
        down(center)
        repeat(12) { moveBy(Offset(dx / 12, 0f), delayMillis = GLIDE_SAMPLE_MS) }
        repeat(20) { moveBy(Offset(more / 20, 0f), delayMillis = 30) }
    }
    hold(100L)
    key.performTouchInput { up() }
    settle()
}

/** Two fingers down together on [first] and [second], each moved its own way, and lifted. */
internal fun KbSteps.glideFingers(first: String, second: String, dx1: Float, dy1: Float, dx2: Float, dy2: Float) {
    val key = glideNode(first)
    val stops = glideStops(first + second, key)
    key.performTouchInput {
        down(0, stops[0])
        down(1, stops[1])
        repeat(16) {
            updatePointerBy(0, Offset(dx1 / 16, dy1 / 16))
            updatePointerBy(1, Offset(dx2 / 16, dy2 / 16))
            move(delayMillis = GLIDE_SAMPLE_MS)
        }
        up(0)
        up(1)
    }
    settle()
}

/** A tap on the very top of the key [label], where a word over it sits. */
internal fun KbSteps.glideTapTop(label: String) {
    glideNode(label).performTouchInput {
        down(Offset(width / 2f, 4f))
        up()
    }
    settle()
}

/** A tap on the key after the spacebar, which has no name to find it by. */
internal fun KbSteps.glideTapRightOfSpace() {
    glideNode("Space").performTouchInput {
        // On the Unexpected Keyboard layout the spacebar is 4.4 keys wide and the next key 1.1.
        down(Offset(width * 1.125f, height / 2f))
        up()
    }
    hold(100L)
}

/** A finger in from the left edge of the screen by [dx] px, given to the window so its frames see it. */
internal fun KbSteps.glideFromEdge(dx: Float) {
    val host = rule.onAllNodes(hasSetTextAction()).onFirst().fetchSemanticsNode().root as ViewRootForTest
    val window = host.view.rootView
    val y = window.height - 400f
    val start = SystemClock.uptimeMillis()
    fun send(action: Int, x: Float, after: Long) {
        val event = MotionEvent.obtain(start, start + after, action, x, y, 0)
        window.dispatchTouchEvent(event)
        event.recycle()
    }
    send(MotionEvent.ACTION_DOWN, 4f, 0)
    for (step in 1..10) send(MotionEvent.ACTION_MOVE, 4f + dx * step / 10, step * 10L)
    send(MotionEvent.ACTION_UP, 4f + dx, 110)
    settle()
}

/** Puts the cursor after the last character of the field, and tells the keyboard. */
internal fun KbSteps.glideCaretToEnd() {
    val ic = requireNotNull(service.currentInputConnection) { "no field focused" }
    val before = ic.getTextBeforeCursor(4000, 0)?.length ?: 0
    val after = ic.getTextAfterCursor(4000, 0)?.length ?: 0
    val end = before + after
    ic.setSelection(end, end)
    service.onUpdateSelection(before, before, end, end, -1, -1)
    settle()
}

/** Tells the keyboard where the cursor is, with the last [composing] characters still its own. */
internal fun KbSteps.glideCaretReport(composing: Int) {
    val ic = requireNotNull(service.currentInputConnection) { "no field focused" }
    val at = ic.getTextBeforeCursor(4000, 0)?.length ?: 0
    service.onUpdateSelection(at, at, at, at, at - composing, at)
    settle()
}

/** Leaves a bar in the text where the cursor is, whose own blink no picture can count on. */
internal fun KbSteps.glideMarkCaret() {
    settle()
    service.currentInputConnection?.commitText("|", 1)
    settle()
}
