package com.wasimaster.wmkeyboard.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The list of every new setting (#1673): which one it marks as open and
 * which as seen, and which way the walk goes after a pick from it.
 */
class NewSettingsListTest {

    @Test
    fun `the open one is marked open even when it has been seen`() {
        val marks = newSettingMarks(count = 4, at = 1) { it == 1 || it == 2 }
        assertEquals(
            listOf(NewSettingMark.NOT_SEEN, NewSettingMark.OPEN, NewSettingMark.SEEN, NewSettingMark.NOT_SEEN),
            marks,
        )
    }

    @Test
    fun `before the bar has opened one nothing is open`() {
        val marks = newSettingMarks(count = 3, at = -1) { it == 0 }
        assertEquals(listOf(NewSettingMark.SEEN, NewSettingMark.NOT_SEEN, NewSettingMark.NOT_SEEN), marks)
    }

    @Test
    fun `an empty walk lists nothing`() {
        assertTrue(newSettingMarks(count = 0, at = -1) { true }.isEmpty())
    }

    @Test
    fun `a pick behind the open one walks back, anything else walks on`() {
        assertFalse(newSettingJumpForward(at = 8, to = 3))
        assertTrue(newSettingJumpForward(at = 8, to = 8))
        assertTrue(newSettingJumpForward(at = 8, to = 120))
        assertTrue(newSettingJumpForward(at = -1, to = 0))
    }
}
