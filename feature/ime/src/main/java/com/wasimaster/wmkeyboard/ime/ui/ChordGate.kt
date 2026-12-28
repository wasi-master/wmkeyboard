package com.wasimaster.wmkeyboard.ime.ui

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wasimaster.wmkeyboard.core.layout.ChordTrigger
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.layout.KeyAlternate
import com.wasimaster.wmkeyboard.core.layout.SymbolChord
import com.wasimaster.wmkeyboard.core.layout.chordsUnder

/**
 * How long `?123` has to have been down before a tap on another key is a chord
 * with it (issue #754). A typist who taps `?123` and rolls straight onto the
 * next key lands that finger a few dozen milliseconds in; a held `?123` waiting
 * for its partner has been down far longer.
 */
internal const val CHORD_MIN_HOLD_MS = 120L

/**
 * How long `?123` is held still before the bound keys show their chords. Past
 * a tap, so tapping `?123` to switch layer flashes nothing over the letters.
 */
internal const val CHORD_LABEL_DELAY_MS = 250L

/**
 * What a tap on [key] runs while `?123` is held (issue #754), or null when it
 * types as it always did: no trigger down, the trigger down too briefly to be
 * held ([CHORD_MIN_HOLD_MS]), or no chord on that key ([chordOn]).
 */
internal fun resolveSymbolChord(
    triggerHeld: Boolean,
    heldMs: Long,
    key: Key,
    chords: Map<String, KeyAlternate>,
    shifted: Boolean = false,
): KeyAlternate? {
    if (!triggerHeld || heldMs < CHORD_MIN_HOLD_MS) return null
    return chordOn(key, chords, shifted)
}

/**
 * The one of [chords] a tap on [key] names. [shifted] when it is Shift that is
 * held: a chord named by the character the key types with Shift, the `!` its
 * face shows by then, counts as well, after the key's own.
 */
private fun chordOn(key: Key, chords: Map<String, KeyAlternate>, shifted: Boolean): KeyAlternate? =
    SymbolChord.tokenOf(key)?.let(chords::get)
        ?: if (shifted) SymbolChord.shiftedTokenOf(key)?.let(chords::get) else null

/**
 * The `?123` chords as they happen (issue #754): one finger holds `?123` while
 * another taps a key. Each key handles only its own pointers, so neither key
 * sees the other finger; this is where they meet. `?123`'s handler writes the
 * trigger, the tapped key asks [tap] before it types, and the grid hands in the
 * chords in force and how to run one. Shift, `ABC` and `=\<` can be held for a
 * chord as well (#1917), once one is bound under them.
 *
 * Plain fields rather than state, like [AlternatesGate]: written and read from
 * pointer handlers on the main thread. Only [labels] is drawn.
 */
internal class ChordGate {
    /** Chords in force, by [SymbolChord.idOf]; empty when chords are off. Written by the grid. */
    var chords: Map<String, KeyAlternate> = emptyMap()
        set(value) {
            if (field == value) return
            field = value
            under = ChordTrigger.entries.associateWith { value.chordsUnder(it) }
        }

    /** [chords] by the key they are held on, then the key they tap. */
    private var under: Map<ChordTrigger, Map<String, KeyAlternate>> = emptyMap()

    /** The first symbol page is showing, where the `?123` key is `=\<`. Written by the grid. */
    var symbolsPage = false

    /** Runs a chord's binding. Written by the grid, which has the sinks a key's action goes to. */
    var run: (KeyAlternate) -> Unit = {}

    private var trigger: PointerId? = null

    /** The chords of the key held now. */
    private var held: Map<String, KeyAlternate> = emptyMap()

    /** Shift is the key held now, or the last one that was. */
    private var shifted = false
    private var triggerDownAt = 0L

    /** A chord ran during this hold, so letting go of `?123` switches no layer. */
    private var fired = false

    /**
     * Another finger landed while `?123` was down: its pending hold (alternates,
     * the number pad) is off for this press, as a chord is under way.
     */
    var partnerLanded = false
        private set

    /** The chord each bound key shows on its face while `?123` is held still, or null. */
    val labels = mutableStateOf<Map<String, KeyAlternate>?>(null)

    /**
     * Which key a press on [key] would be holding for a chord, or null when it
     * is a press like any other: not one of those keys, none bound under it,
     * or another one held already.
     */
    fun triggerOf(key: Key): ChordTrigger? = when (key.action) {
        KeyAction.Symbols -> if (symbolsPage) ChordTrigger.MORE_SYMBOLS else ChordTrigger.SYMBOLS
        KeyAction.Shift -> ChordTrigger.SHIFT
        KeyAction.Letters -> ChordTrigger.LETTERS
        else -> null
    }?.takeIf { trigger == null && !under[it].isNullOrEmpty() }

    fun isTrigger(id: PointerId): Boolean = trigger == id

    /** `?123`, or the key [kind] names, went down: it may be a chord's trigger, when it has any. */
    fun triggerDown(id: PointerId, kind: ChordTrigger = ChordTrigger.SYMBOLS) {
        val chords = under[kind].orEmpty()
        if (chords.isEmpty()) return
        trigger = id
        held = chords
        shifted = kind == ChordTrigger.SHIFT
        triggerDownAt = SystemClock.uptimeMillis()
        fired = false
        partnerLanded = false
    }

    /** `?123` has been held long enough to show what it would do; nothing if it is no longer down. */
    fun showLabels(id: PointerId) {
        if (trigger != id || fired) return
        labels.value = held
    }

    /**
     * `?123` lifted, or a gesture took it (a layer peek, #108). True when a
     * chord ran during the hold, and the lift is not the tap that switches
     * layer.
     */
    fun triggerUp(id: PointerId): Boolean {
        if (trigger != id) return false
        val ran = fired
        trigger = null
        fired = false
        partnerLanded = false
        labels.value = null
        return ran
    }

    /**
     * `?123` itself went out to one of its flick arms (#875). Before any chord
     * has run, the arm wins: the key stops being a trigger, its faces go, and
     * a partner tapped from here types its own letter. Once a chord has run
     * the press is the chord's, and true says the arm types nothing.
     */
    fun armTaken(id: PointerId): Boolean {
        if (trigger != id) return false
        if (fired) return true
        trigger = null
        partnerLanded = false
        labels.value = null
        return false
    }

    /** The chord to show on [key]'s face, or null. Read in composition: it follows [labels]. */
    fun labelOf(key: Key): KeyAlternate? = labels.value?.let { chordOn(key, it, shifted) }

    /** A finger landed on some other key. */
    fun otherDown() {
        if (trigger != null) partnerLanded = true
    }

    /**
     * A tap on [key] is about to type. True when it was a chord instead, which
     * has run, and the key types nothing.
     */
    fun tap(key: Key): Boolean {
        if (key.action != KeyAction.Text) return false
        val binding = resolveSymbolChord(
            triggerHeld = trigger != null,
            heldMs = SystemClock.uptimeMillis() - triggerDownAt,
            key = key,
            chords = held,
            shifted = shifted,
        ) ?: return false
        fired = true
        // The faces have said what they had to; the action is now running.
        labels.value = null
        run(binding)
        return true
    }
}

/** See [ChordGate]; provided once at the root, beside [LocalRestGate]. */
internal val LocalChordGate = staticCompositionLocalOf { ChordGate() }

/**
 * The chord [key] runs, over its face while `?123` is held still (issue #754).
 * A composable of its own so only it reads the labels: holding `?123`
 * recomposes these and leaves the keys under them alone.
 */
@Composable
internal fun BoxScope.ChordFaceLabel(key: Key, background: Color, text: Color) {
    val binding = LocalChordGate.current.labelOf(key) ?: return
    Box(
        modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(top = 2.dp, start = 2.dp, end = 2.dp)
            .background(background, RoundedCornerShape(4.dp))
            .padding(horizontal = 3.dp),
    ) {
        // An action with an icon has no label: drawn as text alone, a chord to
        // a tool or the next language was an empty bar over the letter.
        AlternateFace(binding, iconSize = ChordIconDp, fontSize = 9.sp, tint = text)
    }
}

/** An icon's size on a chord's label, as tall as the line of text it stands in for. */
private val ChordIconDp = 13.dp
