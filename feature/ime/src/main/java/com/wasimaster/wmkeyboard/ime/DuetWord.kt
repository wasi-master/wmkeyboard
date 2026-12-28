package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.gesture.GesturePoint
import com.wasimaster.wmkeyboard.core.gesture.GlideKeyMap
import com.wasimaster.wmkeyboard.core.gesture.GlideToken
import com.wasimaster.wmkeyboard.core.gesture.KeyCenter
import com.wasimaster.wmkeyboard.core.prediction.TouchPoint
import com.wasimaster.wmkeyboard.ime.ui.GLIDE_SLIP_REACH_WIDTHS

/**
 * The two-thumb loop's signals to the service, each sent as a preview with no
 * stroke and this as its key width: the last finger lifted (#638), or the
 * first one landed while none was down (#674).
 */
internal const val DUET_PING_ALL_UP = 0f
internal const val DUET_PING_DOWN = -1f

/**
 * The same for the bars around the keys, the strip and the tools' row: a
 * finger landed on one, or lifted off it (#743). Sent per bar, not per finger.
 */
internal const val DUET_PING_BAR_DOWN = -2f
internal const val DUET_PING_BAR_UP = -3f

/**
 * A glide's own signals on the same channel (#1386): the stroke ran into the
 * delete key and dropped the last word it had chained across the spacebar,
 * or the word it was drawing. No stroke rides with either.
 */
internal const val GLIDE_PING_DROP_WORD = -4f
internal const val GLIDE_PING_DROP_SEGMENT = -5f

/**
 * Whether a lifted stroke is too small to be a swipe: fewer samples than the
 * two-thumb loop's own commit floor, or a path shorter than half a key, which
 * the decoder already reads as a tap at its first point. A quick tap that
 * rolled past the swipe start distance comes out like this (#738), and it
 * types its key's letter instead of being lost.
 */
internal fun isTapSizedStroke(points: List<GesturePoint>, keyWidthPx: Float): Boolean {
    if (points.size < DUET_STROKE_MIN_POINTS) return true
    if (keyWidthPx <= 0f) return false
    var length = 0f
    for (i in 1 until points.size) {
        val dx = points[i].x - points[i - 1].x
        val dy = points[i].y - points[i - 1].y
        length += kotlin.math.sqrt(dx * dx + dy * dy)
        if (length >= keyWidthPx * DUET_STROKE_MIN_KEYS) return false
    }
    return true
}

/**
 * Whether a stroke never got further from where it landed than a tap skids
 * ([GLIDE_SLIP_REACH_WIDTHS], a key and a quarter). Only asked of one the
 * decoder found no word in (#1808): the shortest real words are as short.
 */
internal fun isSkidSizedStroke(points: List<GesturePoint>, keyWidthPx: Float): Boolean {
    val down = points.firstOrNull() ?: return false
    val reach = keyWidthPx * GLIDE_SLIP_REACH_WIDTHS
    return points.all { kotlin.math.hypot(it.x - down.x, it.y - down.y) < reach }
}

/** The two-thumb loop's commit floor: a stroke with fewer samples never decodes as one (#738). */
internal const val DUET_STROKE_MIN_POINTS = 4

/** Shorter than this many key widths, a stroke is a tap to the decoder too (`DuetBeam.prepareSwipe`). */
private const val DUET_STROKE_MIN_KEYS = 0.5f

/**
 * Whether letters typed before a swipe that finished them (#595) are a word of
 * their own after all (#1291): [head] is a word as typed, and the reading of
 * the letters and the swipe together, [merged], has given those letters up. A
 * tapped "I" and a swiped "play" were read as "upset", the "I" taken for the
 * "u" beside it. A reading that keeps the letters ("a" and "bout" as "about")
 * is the swipe finishing them, as #595 asks, and stays one word.
 *
 * The caller still has to find the swipe a word on its own before splitting.
 */
internal fun typedHeadStandsAlone(head: String?, merged: String?, isWord: (String) -> Boolean): Boolean =
    !head.isNullOrEmpty() && merged != null && !merged.startsWith(head, ignoreCase = true) && isWord(head)

/**
 * The word a two-thumb word that ended on [shown], the start of a word or the
 * letters under the gestures, goes in as when only words may: [shown] itself
 * when it is one, else the first of the strip's [offered] that carries it on,
 * else the first that is a word at all. Null when none is. A single letter
 * counts as unfinished, since most lists hold every letter.
 */
internal fun wholeWordFor(shown: String, offered: List<String>, isWord: (String) -> Boolean): String? {
    if (shown.length > 1 && isWord(shown)) return shown
    val words = offered.filter { it.length > 1 && it.all(Char::isLetter) && isWord(it) }
    return words.firstOrNull { it.startsWith(shown, ignoreCase = true) } ?: words.firstOrNull()
}

/**
 * The part of [word] a swipe from [start] to [end] drew, for the hand model
 * to measure it against (#741): the run of two or more letters whose first
 * key is nearest where the swipe began and whose last is nearest where it
 * ended. The decoder places each swipe in the word but keeps no record of
 * where, and this is enough for the hand model, which drops any letter the
 * finger came nowhere near. Null when the word has a letter off [keys] or
 * is too short to hold a swipe.
 *
 * [start] and [end] are in pixels, as the stroke was drawn; [keys] holds its
 * centres in key widths, so [keyWidthPx] brings the two to one scale.
 */
internal fun duetSwipeSpan(word: String, start: GesturePoint, end: GesturePoint, keys: GlideKeyMap, keyWidthPx: Float): String? {
    val letters = word.lowercase().codePoints().toArray()
    if (letters.size < 2) return null
    val at = IntArray(letters.size)
    for (i in letters.indices) {
        at[i] = keys.keyIndex(letters[i])
        if (at[i] < 0) return null
    }
    fun distance(i: Int, p: GesturePoint): Float {
        val dx = keys.keyX[at[i]] - p.x / keyWidthPx
        val dy = keys.keyY[at[i]] - p.y / keyWidthPx
        return dx * dx + dy * dy
    }
    var best = Float.MAX_VALUE
    var from = 0
    var to = 1
    for (i in 0 until letters.size - 1) {
        val head = distance(i, start)
        for (j in i + 1 until letters.size) {
            val cost = head + distance(j, end)
            if (cost < best) {
                best = cost
                from = i
                to = j
            }
        }
    }
    return String(letters, from, to - from + 1)
}

/**
 * The gestures behind a word built from more than one of them: taps and
 * swipes from both thumbs (issue #638), or typed letters a swipe finished
 * (#595). The composing buffer holds the word they were last read as; this
 * holds what the user actually did, so every new tap or swipe re-reads the
 * whole word rather than appending to a guess.
 *
 * Main thread only, like the composing buffer it shadows.
 */
internal class DuetWord {

    private val tokens = ArrayList<GlideToken>()

    /** What each tap typed, parallel to [tokens]; null for a swipe. */
    private val letters = ArrayList<String?>()

    /** The grid the swipes were drawn on, from the latest one. */
    var keys: List<KeyCenter> = emptyList()
        private set
    var keyWidthPx: Float = 0f
        private set

    /** True once a swipe is part of the word: before that, it is ordinary typing. */
    val active: Boolean get() = tokens.any { it is GlideToken.Swipe }

    val isEmpty: Boolean get() = tokens.isEmpty()

    /** An immutable copy of the gestures, for a decode off the main thread. */
    fun snapshot(): List<GlideToken> = ArrayList(tokens)

    /** The one swipe, when the word is exactly one swipe and nothing else. */
    fun loneSwipe(): List<GesturePoint>? =
        (tokens.singleOrNull() as? GlideToken.Swipe)?.points

    /**
     * Starts the word from letters already typed: one tap each, where the
     * finger landed, or the key's centre where nobody knows. False, and
     * nothing kept, when a letter is not on [grid] at all (a symbol, a letter
     * from another layer); the caller then falls back to ordinary glide.
     *
     * [touches] are in key widths, the touch model's units, and are trusted
     * only when there is one per character.
     */
    fun seed(typed: CharSequence, touches: List<TouchPoint?>?, grid: List<KeyCenter>, keyWidth: Float): Boolean {
        clear()
        if (keyWidth <= 0f) return false
        var at = 0
        while (at < typed.length) {
            val cp = Character.codePointAt(typed, at)
            val text = String(Character.toChars(cp))
            val touch = touches?.takeIf { it.size == typed.length }?.getOrNull(at)
            val tap = tapFor(cp, touch, grid, keyWidth)
            if (tap == null) {
                clear()
                return false
            }
            tokens.add(tap)
            letters.add(text)
            at += Character.charCount(cp)
        }
        keys = grid
        keyWidthPx = keyWidth
        return true
    }

    /** Adds a tap typing [text] at [touch] (key widths, with its down time). False when it cannot be placed. */
    fun addTap(text: String, touch: TouchPoint?): Boolean {
        val cp = text.codePointAt(0)
        val tap = tapFor(cp, touch, keys, keyWidthPx) ?: return false
        tokens.add(tap)
        letters.add(text)
        return true
    }

    /** Adds a swipe drawn on [grid]. Taps with no clock are placed just before it, in order. */
    fun addSwipe(points: List<GesturePoint>, grid: List<KeyCenter>, keyWidth: Float) {
        if (points.isEmpty()) return
        val start = points.first().t
        val unclocked = tokens.indices.filter { tokens[it] is GlideToken.Tap && tokens[it].tStart == 0L }
        if (start > 0L && unclocked.isNotEmpty()) {
            // Typed before the swipe began, so they come before it, each in
            // its own turn: spaced past where the decoder lets one gesture
            // come before another, and never ahead of the gesture before.
            unclocked.forEachIndexed { order, i ->
                val tap = tokens[i] as GlideToken.Tap
                val spaced = start - (unclocked.size - order) * UNCLOCKED_SPACING_MS
                val t = maxOf(spaced, if (i > 0) tokens[i - 1].tStart + 1 else 1L)
                tokens[i] = GlideToken.Tap(tap.x, tap.y, t, tap.letter)
            }
        }
        tokens.add(GlideToken.Swipe(points))
        letters.add(null)
        keys = grid
        keyWidthPx = keyWidth
    }

    /**
     * The gesture whose finger went down last (#1232): with both thumbs on the
     * keys a tap can begin after a swipe and land first, and the one begun
     * last is the one the user is taking back.
     */
    fun latestStarted(): GlideToken? = latestStartedIndex()?.let { tokens[it] }

    private fun latestStartedIndex(): Int? =
        tokens.indices.maxWithOrNull(compareBy<Int> { tokens[it].tStart }.thenBy { it })

    /** Takes back the gesture begun last. False when there was none. */
    fun removeLatestStarted(): Boolean {
        val at = latestStartedIndex() ?: return false
        tokens.removeAt(at)
        letters.removeAt(at)
        return true
    }

    /** Takes back the latest gesture. False when there was none. */
    fun removeLast(): Boolean {
        if (tokens.isEmpty()) return false
        tokens.removeAt(tokens.lastIndex)
        letters.removeAt(letters.lastIndex)
        return true
    }

    /**
     * The word spelled straight off the keys: each tap's letter, and for each
     * swipe the keys it started and ended on. What a word still being built
     * shows when nothing in the dictionary even starts that way (issue #640),
     * so its gestures stay on screen, and in the buffer, until a later one
     * makes a word of them or a space types what is there.
     */
    fun literal(): String {
        val out = StringBuilder()
        tokens.forEachIndexed { i, token ->
            when (token) {
                is GlideToken.Tap -> out.append(letters[i].orEmpty())
                is GlideToken.Swipe -> {
                    val first = nearestKey(token.points.first())
                    val last = nearestKey(token.points.last())
                    first?.let { out.appendCodePoint(it) }
                    if (last != null && last != first) out.appendCodePoint(last)
                }
            }
        }
        return out.toString()
    }

    private fun nearestKey(point: GesturePoint): Int? =
        keys.minByOrNull { (it.x - point.x) * (it.x - point.x) + (it.y - point.y) * (it.y - point.y) }
            ?.codePoint?.let { Character.toLowerCase(it) }

    /** A separate copy, for a preview to add a stroke still being drawn without touching this one. */
    fun copy(): DuetWord = DuetWord().also { other ->
        other.tokens.addAll(tokens)
        other.letters.addAll(letters)
        other.keys = keys
        other.keyWidthPx = keyWidthPx
    }

    /**
     * Drops the first [count] gestures, the letters of a word that turned out
     * to be one of its own (#747). False, and nothing changed, when there are
     * not more gestures than that.
     */
    fun dropFirst(count: Int): Boolean {
        if (count < 0 || count >= tokens.size) return false
        repeat(count) {
            tokens.removeAt(0)
            letters.removeAt(0)
        }
        return true
    }

    /** Becomes a copy of [other], gestures, grid and all. */
    fun restore(other: DuetWord) {
        clear()
        tokens.addAll(other.tokens)
        letters.addAll(other.letters)
        keys = other.keys
        keyWidthPx = other.keyWidthPx
    }

    /** The letters the taps typed, in order, when no swipe is left in the word. */
    fun typedText(): String? = if (active) null else letters.joinToString("") { it.orEmpty() }

    fun clear() {
        tokens.clear()
        letters.clear()
    }

    private fun tapFor(cp: Int, touch: TouchPoint?, grid: List<KeyCenter>, keyWidth: Float): GlideToken.Tap? {
        val folded = Character.toLowerCase(cp)
        val letter = String(Character.toChars(folded))
        if (touch != null && keyWidth > 0f) {
            return GlideToken.Tap(touch.x * keyWidth, touch.y * keyWidth, touch.t, letter)
        }
        val key = grid.firstOrNull { Character.toLowerCase(it.codePoint) == folded } ?: return null
        return GlideToken.Tap(key.x, key.y, touch?.t ?: 0L, letter)
    }

    private companion object {
        /** Spacing for typed letters with no clock, past the decoder's order slack and limit together. */
        const val UNCLOCKED_SPACING_MS = 400L
    }
}
