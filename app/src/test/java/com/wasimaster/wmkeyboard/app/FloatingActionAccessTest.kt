package com.wasimaster.wmkeyboard.app

import com.wasimaster.wmkeyboard.core.settings.DeviceControl
import com.wasimaster.wmkeyboard.core.settings.FloatingAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Which access the floating button's page asks for as an action is picked. */
class FloatingActionAccessTest {
    private val ringer = FloatingAction.Device(DeviceControl.RINGER)

    @Test
    fun translateAsksForScreenReadingOnlyWhileItIsOff() {
        val translate = FloatingAction.TranslateScreen
        assertEquals(
            SpecialAccess.SCREEN_CONTENT,
            accessToAskFor(translate, screenReading = false, doNotDisturb = true),
        )
        assertNull(accessToAskFor(translate, screenReading = true, doNotDisturb = false))
    }

    @Test
    fun ringerAsksForDoNotDisturbOnlyWithoutIt() {
        assertEquals(
            SpecialAccess.DO_NOT_DISTURB,
            accessToAskFor(ringer, screenReading = true, doNotDisturb = false),
        )
        assertNull(accessToAskFor(ringer, screenReading = false, doNotDisturb = true))
    }

    @Test
    fun otherPicksAskForNothing() {
        val controls = DeviceControl.entries.filter { it != DeviceControl.RINGER }.map { FloatingAction.Device(it) }
        val others = listOf<FloatingAction?>(FloatingAction.Keyboard, FloatingAction.Menu, FloatingAction.None, null) +
            controls
        for (action in others) {
            assertNull("$action", accessToAskFor(action, screenReading = false, doNotDisturb = false))
        }
    }
}
