package com.wasimaster.wmkeyboard.ime.pointer

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The band the mouse pointer needs, there or on its way. */
class PointerRoomTest {

    private var band = 0
    private var ahead = 0
    private val room = PointerRoom(minPx = 96f, band = { band }, ahead = { ahead })

    @Test
    fun `a window that does not grow is judged by its band alone`() {
        for (px in listOf(0, 95)) {
            band = px
            assertFalse("$px px", room.enough())
        }
        band = 96
        assertTrue(room.enough())
        assertTrue(room.here())
    }

    @Test
    fun `a window about to grow is offered before the band is there`() {
        ahead = 1500
        assertTrue(room.enough())
        assertFalse(room.here())
        // The key preview's band is no place for a pointer either.
        band = 340
        assertFalse(room.here())
        band = 1480
        assertTrue(room.here())
    }

    @Test
    fun `growing into too little room is not offered`() {
        ahead = 90
        assertFalse(room.enough())
    }
}
