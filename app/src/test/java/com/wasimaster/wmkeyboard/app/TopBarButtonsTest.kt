package com.wasimaster.wmkeyboard.app

import org.junit.Assert.assertEquals
import org.junit.Test

/** How many quick buttons the settings top bar draws before its More menu takes the rest (#1690). */
class TopBarButtonsTest {

    @Test
    fun `every button stays in a bar that holds them`() {
        assertEquals(0, topBarButtonsInBar(wanted = 0, slots = 0))
        assertEquals(3, topBarButtonsInBar(wanted = 3, slots = 3))
        assertEquals(3, topBarButtonsInBar(wanted = 3, slots = 7))
    }

    @Test
    fun `one place goes to the menu when they do not fit`() {
        assertEquals(4, topBarButtonsInBar(wanted = 8, slots = 5))
        assertEquals(0, topBarButtonsInBar(wanted = 2, slots = 1))
        assertEquals(0, topBarButtonsInBar(wanted = 2, slots = 0))
    }
}
