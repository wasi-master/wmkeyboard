package com.wasimaster.wmkeyboard.core.settings

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class HandwritingDrawSettingsTest {
    private fun repository() = SettingsRepository(RuntimeEnvironment.getApplication())

    @Test
    fun `drawing on the screen is off until asked for, and the choice is kept`() = runBlocking {
        val repository = repository()
        assertFalse(repository.settings.first().handwritingBehavior.drawOnScreen)
        repository.setHandwritingDrawOnScreen(true)
        assertTrue(repository.settings.first().handwritingBehavior.drawOnScreen)
    }
}
