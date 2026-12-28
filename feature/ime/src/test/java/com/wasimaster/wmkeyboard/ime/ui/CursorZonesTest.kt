package com.wasimaster.wmkeyboard.ime.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The zones a spacebar cursor drag can be steered by (#1952). */
class CursorZonesTest {

    private fun CursorZonePad.at(x: Float, y: Float, vertical: Boolean = true, sweptUp: Boolean = true) =
        read(x, y, vertical, sweptUp, scale = 1f)

    @Test
    fun `the middle third is still and each side has its zone`() {
        assertEquals(CursorZone.CENTRE, CursorZonePad.zoneAt(0.4f, 0.6f, vertical = true))
        assertEquals(CursorZone.LEFT, CursorZonePad.zoneAt(0.2f, 0.5f, vertical = true))
        assertEquals(CursorZone.RIGHT, CursorZonePad.zoneAt(0.9f, 0.3f, vertical = true))
        assertEquals(CursorZone.UP, CursorZonePad.zoneAt(0.3f, 0.1f, vertical = true))
        assertEquals(CursorZone.DOWN, CursorZonePad.zoneAt(0.5f, 0.8f, vertical = true))
        // Without lines the height says nothing.
        assertEquals(CursorZone.CENTRE, CursorZonePad.zoneAt(0.5f, 0.95f, vertical = false))
    }

    @Test
    fun `a zone keeps the drag until the finger is back in the middle`() {
        val pad = CursorZonePad()
        pad.at(0.5f, 0.5f)
        assertFalse(pad.moving)
        pad.at(0.1f, 0.5f)
        assertEquals(CursorZone.LEFT, pad.zone)
        val fast = pad.stepMs
        pad.at(0.25f, 0.5f)
        assertTrue(pad.stepMs > fast)
        // Up along the left side is still left; over the top middle it rests.
        pad.at(0.2f, 0.05f)
        assertEquals(CursorZone.LEFT, pad.zone)
        assertTrue(pad.moving)
        pad.at(0.5f, 0.05f)
        assertEquals(CursorZone.LEFT, pad.zone)
        assertFalse(pad.moving)
        pad.at(0.5f, 0.5f)
        pad.at(0.5f, 0.05f)
        assertEquals(CursorZone.UP, pad.zone)
    }

    @Test
    fun `a swipe up that rests in the bottom zone moves nothing until it leaves`() {
        val pad = CursorZonePad()
        pad.at(0.5f, 0.75f)
        pad.at(0.5f, 0.9f)
        assertFalse(pad.moving)
        pad.at(0.5f, 0.5f)
        pad.at(0.5f, 0.8f)
        assertEquals(CursorZone.DOWN, pad.zone)
        assertTrue(pad.moving)
    }

    @Test
    fun `a sideways drag off the spacebar moves at once`() {
        val pad = CursorZonePad()
        pad.at(0.45f, 0.9f, sweptUp = false)
        assertFalse(pad.moving)
        pad.at(0.05f, 0.9f, sweptUp = false)
        assertEquals(CursorZone.LEFT, pad.zone)
        assertTrue(pad.moving)
        // And back the other way along the spacebar.
        pad.at(0.5f, 0.9f, sweptUp = false)
        pad.at(0.8f, 0.95f, sweptUp = false)
        assertEquals(CursorZone.RIGHT, pad.zone)
        // Lines come in once it has been as high as the middle.
        pad.at(0.5f, 0.5f, sweptUp = false)
        pad.at(0.5f, 0.9f, sweptUp = false)
        assertEquals(CursorZone.DOWN, pad.zone)
    }
}
