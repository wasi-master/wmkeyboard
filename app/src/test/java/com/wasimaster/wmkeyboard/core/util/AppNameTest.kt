package com.wasimaster.wmkeyboard.core.util

import android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
import android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED
import android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED
import com.wasimaster.wmkeyboard.core.share.ShareTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The entries other apps list under this app's name come in pairs, one per
 * name ([AppName]). Nothing at compile time ties them to the manifest: a twin
 * that is missing makes the switch throw, and one that is on from the start
 * puts the same entry in the share sheet twice.
 */
class AppNameTest {

    private val manifest = File("src/main/AndroidManifest.xml").readText()
        .replace(Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL), "")

    private val aliases: Map<String, Pair<String, String>> =
        Regex("""<activity-alias\s([^>]*)>(.*?)</activity-alias>""", RegexOption.DOT_MATCHES_ALL)
            .findAll(manifest)
            .associate { attribute(it.groupValues[1], "name") to (it.groupValues[1] to it.groupValues[2]) }

    private fun attribute(attributes: String, name: String): String =
        Regex("""android:$name="([^"]*)"""").find(attributes)?.groupValues?.get(1).orEmpty()

    @Test
    fun `each entry and its short twin open the same thing`() {
        for (entry in AppName.Entry.entries) {
            val full = aliases.getValue(entry.fullAlias)
            val short = aliases.getValue(entry.shortAlias)
            assertEquals(attribute(full.first, "targetActivity"), attribute(short.first, "targetActivity"))
            val withoutLabel = Regex("""\s*android:label="[^"]*"""")
            assertEquals(
                "$entry answers different intents under its two names",
                full.second.replace(withoutLabel, ""),
                short.second.replace(withoutLabel, ""),
            )
            assertEquals("true", attribute(short.first, "exported"))
        }
    }

    @Test
    fun `the manifest agrees on what starts on`() {
        for (entry in AppName.Entry.entries) {
            val on = attribute(aliases.getValue(entry.fullAlias).first, "enabled") != "false"
            assertEquals("${entry.fullAlias} in the manifest", on, entry.manifestHas(entry.fullAlias))
            assertEquals("false", attribute(aliases.getValue(entry.shortAlias).first, "enabled"))
            assertFalse(entry.manifestHas(entry.shortAlias))
        }
    }

    @Test
    fun `a state says what it did when it was written`() {
        for (inManifest in listOf(true, false)) {
            for (on in listOf(true, false)) {
                assertEquals(on, AppName.enabled(AppName.stateFor(on, inManifest), inManifest))
            }
        }
        assertEquals(COMPONENT_ENABLED_STATE_DEFAULT, AppName.stateFor(on = true, inManifest = true))
        assertEquals(COMPONENT_ENABLED_STATE_DISABLED, AppName.stateFor(on = false, inManifest = true))
        assertEquals(COMPONENT_ENABLED_STATE_ENABLED, AppName.stateFor(on = true, inManifest = false))
        // Switched on by hand where the manifest has it on already, as earlier versions wrote it.
        assertTrue(AppName.enabled(COMPONENT_ENABLED_STATE_ENABLED, inManifest = true))
    }

    @Test
    fun `a pinned share target keeps its key under either name`() {
        val full = ShareTarget("com.wasimaster.wmkeyboard", AppName.Entry.SEND.fullAlias, "Send with WM Keyboard")
        val short = ShareTarget("com.wasimaster.wmkeyboard", AppName.Entry.SEND.shortAlias, "Send with WMK")
        assertEquals(full.key, short.key)
        assertEquals("com.example/com.example.Share", ShareTarget("com.example", "com.example.Share", "Share").key)
    }

    @Test
    fun `the short name is the one in the manifest's strings`() {
        val strings = File("src/main/res/values/strings.xml").readText()
        assertTrue(Regex("""<string name="app_name_short"[^>]*>${AppName.SHORT}</string>""").containsMatchIn(strings))
    }
}
