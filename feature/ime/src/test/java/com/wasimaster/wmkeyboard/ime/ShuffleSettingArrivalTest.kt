package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.settings.DigitShuffle
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.LayoutBehaviorSettings
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * The first field after the keyboard starts opens before the settings are
 * read. The order the digits are drawn in was picked as it opened and at no
 * other time, so a PIN typed there was in plain order with the shuffle on.
 */
@RunWith(RobolectricTestRunner::class)
class ShuffleSettingArrivalTest {

    private class Keyboard : WMKeyboardService() {
        init { attachBaseContext(RuntimeEnvironment.getApplication()) }
    }

    private val service = Keyboard()

    /** The seed drawn once [settings] arrive over a keyboard with the seed [drawn]. */
    private fun seedAfter(settings: KeyboardSettings, drawn: Int): Int {
        seedState(service, glideReadyState(settings = settings).copy(digitShuffleSeed = drawn))
        WMKeyboardService::class.java.getDeclaredMethod("followShuffleSetting", KeyboardSettings::class.java)
            .apply { isAccessible = true }
            .invoke(service, settings)
        val field = WMKeyboardService::class.java.getDeclaredField("_uiState").apply { isAccessible = true }
        return ((field.get(service) as StateFlow<*>).value as KeyboardUiState).digitShuffleSeed
    }

    @Test
    fun `the digits are shuffled once the settings say so`() {
        assertNotEquals(0, seedAfter(KeyboardSettings(numpadDigitShuffle = DigitShuffle.EACH_OPEN), drawn = 0))
    }

    @Test
    fun `so are the keys of a password field`() {
        val settings = KeyboardSettings(layoutBehavior = LayoutBehaviorSettings(passwordShuffle = DigitShuffle.EACH_DIGIT))
        assertNotEquals(0, seedAfter(settings, drawn = 0))
    }

    @Test
    fun `an order already drawn is kept`() {
        assertEquals(7, seedAfter(KeyboardSettings(numpadDigitShuffle = DigitShuffle.EACH_OPEN), drawn = 7))
    }

    @Test
    fun `the keys go back as laid out with both shuffles off`() {
        assertEquals(0, seedAfter(KeyboardSettings(), drawn = 7))
        assertEquals(0, seedAfter(KeyboardSettings(), drawn = 0))
    }
}
