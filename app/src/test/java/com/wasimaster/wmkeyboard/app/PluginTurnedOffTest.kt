package com.wasimaster.wmkeyboard.app

import com.wasimaster.wmkeyboard.core.plugins.InstalledPlugin
import com.wasimaster.wmkeyboard.core.plugins.PluginStore
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** When a plugin's page may say that the app turned the plugin off. */
class PluginTurnedOffTest {

    private fun plugin(enabled: Boolean, strikes: Int) =
        InstalledPlugin(id = "a", enabled = enabled, abandonedCount = strikes)

    @Test
    fun `two strikes with the switch on turned it off`() {
        assertTrue(pluginTurnedOffByApp(plugin(enabled = false, PluginStore.MAX_ABANDONS), autoDisable = true))
    }

    @Test
    fun `with the switch off only the user turns a plugin off`() {
        assertFalse(pluginTurnedOffByApp(plugin(enabled = false, PluginStore.MAX_ABANDONS), autoDisable = false))
        assertFalse(pluginTurnedOffByApp(plugin(enabled = true, PluginStore.MAX_ABANDONS), autoDisable = false))
    }

    @Test
    fun `a plugin that is on or has fewer strikes was not turned off`() {
        assertFalse(pluginTurnedOffByApp(plugin(enabled = true, PluginStore.MAX_ABANDONS), autoDisable = true))
        assertFalse(pluginTurnedOffByApp(plugin(enabled = false, PluginStore.MAX_ABANDONS - 1), autoDisable = true))
    }

    @Test
    fun `strikes past the limit were counted with the switch off`() {
        assertFalse(pluginTurnedOffByApp(plugin(enabled = false, PluginStore.MAX_ABANDONS + 1), autoDisable = true))
    }
}
