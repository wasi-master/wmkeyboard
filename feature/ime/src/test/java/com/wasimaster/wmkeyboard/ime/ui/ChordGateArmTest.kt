package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.ui.input.pointer.PointerId
import com.wasimaster.wmkeyboard.core.layout.ChordTrigger
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.layout.KeyAlternate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration

/**
 * `?123` going out to a flick arm while it could be a chord's trigger (#875):
 * one of the two runs, never both.
 */
@RunWith(RobolectricTestRunner::class)
class ChordGateArmTest {

    private val trigger = PointerId(1)
    private val partner = Key("a")

    private fun gate(ran: MutableList<KeyAlternate>) = ChordGate().apply {
        chords = mapOf("a" to KeyAlternate(KeyAction.LanguageSwitch))
        run = { ran += it }
    }

    @Test
    fun `an arm taken before any chord lets the partner type its own letter`() {
        val ran = mutableListOf<KeyAlternate>()
        val gate = gate(ran)
        gate.triggerDown(trigger)
        ShadowSystemClock.advanceBy(Duration.ofMillis(CHORD_MIN_HOLD_MS + 10))
        gate.showLabels(trigger)
        assertFalse(gate.armTaken(trigger))
        assertNull(gate.labels.value)
        assertFalse(gate.tap(partner))
        assertFalse(gate.triggerUp(trigger))
        assertEquals(emptyList<KeyAlternate>(), ran)
    }

    @Test
    fun `shift is a trigger only with a chord of its own, and runs that one`() {
        val shift = Key("⇧", action = KeyAction.Shift)
        val ran = mutableListOf<KeyAlternate>()
        val gate = gate(ran)
        // Nothing bound under it: a press like any other.
        assertNull(gate.triggerOf(shift))
        val emoji = KeyAlternate(KeyAction.Emoji)
        gate.chords = mapOf("a" to KeyAlternate(KeyAction.LanguageSwitch), "shift+a" to emoji)
        assertEquals(ChordTrigger.SHIFT, gate.triggerOf(shift))
        gate.triggerDown(trigger, ChordTrigger.SHIFT)
        // One held key at a time.
        assertNull(gate.triggerOf(Key("?123", action = KeyAction.Symbols)))
        ShadowSystemClock.advanceBy(Duration.ofMillis(CHORD_MIN_HOLD_MS + 10))
        assertFalse(gate.tap(Key("b")))
        assertTrue(gate.tap(Key("A")))
        assertTrue(gate.triggerUp(trigger))
        assertEquals(listOf(emoji), ran)
    }

    @Test
    fun `under shift a key answers to what it types with shift, after its own character`() {
        val ran = mutableListOf<KeyAlternate>()
        val gate = gate(ran)
        val emoji = KeyAlternate(KeyAction.Emoji)
        val one = Key("1", shiftLabel = "!")
        gate.chords = mapOf("!" to KeyAlternate(KeyAction.LanguageSwitch), "shift+!" to emoji)
        gate.triggerDown(trigger, ChordTrigger.SHIFT)
        ShadowSystemClock.advanceBy(Duration.ofMillis(CHORD_MIN_HOLD_MS + 10))
        gate.showLabels(trigger)
        assertEquals(emoji, gate.labelOf(one))
        assertTrue(gate.tap(one))
        gate.triggerUp(trigger)
        // ?123 shows the plain characters, so only those name a key there.
        gate.triggerDown(trigger, ChordTrigger.SYMBOLS)
        ShadowSystemClock.advanceBy(Duration.ofMillis(CHORD_MIN_HOLD_MS + 10))
        assertFalse(gate.tap(one))
        assertEquals(listOf(emoji), ran)
    }

    @Test
    fun `the symbols key is the more key on a symbol page`() {
        val key = Key("=", action = KeyAction.Symbols)
        val gate = gate(mutableListOf())
        assertEquals(ChordTrigger.SYMBOLS, gate.triggerOf(key))
        gate.symbolsPage = true
        assertEquals(ChordTrigger.MORE_SYMBOLS, gate.triggerOf(key))
    }

    @Test
    fun `a chord that already ran keeps the press`() {
        val ran = mutableListOf<KeyAlternate>()
        val gate = gate(ran)
        gate.triggerDown(trigger)
        ShadowSystemClock.advanceBy(Duration.ofMillis(CHORD_MIN_HOLD_MS + 10))
        assertTrue(gate.tap(partner))
        assertTrue(gate.armTaken(trigger))
        assertTrue(gate.triggerUp(trigger))
        assertEquals(1, ran.size)
    }
}
