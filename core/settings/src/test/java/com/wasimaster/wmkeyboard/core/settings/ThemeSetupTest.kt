package com.wasimaster.wmkeyboard.core.settings

import com.wasimaster.wmkeyboard.core.theme.ASSET_KEY_ICON_PREFIX
import com.wasimaster.wmkeyboard.core.theme.KeyShapeKind
import com.wasimaster.wmkeyboard.core.theme.ThemeSpec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeSetupTest {

    private val theme = ThemeSpec(id = "t", name = "T", variants = listOf(ThemeSpec(id = "t2", name = "T2")))

    @Test
    fun `stock settings add nothing to a theme`() {
        val setup = ThemeSetup(KeyboardSettings())
        assertEquals(theme, setup.filled(theme))
        assertFalse(setup.addsTo(theme))
    }

    @Test
    fun `what the user changed fills the fields the theme leaves empty, in every look`() {
        val setup = ThemeSetup(
            KeyboardSettings(toolShape = KeyShapeKind.HEXAGON, fontScale = 1.2f, keyFontId = "google:Caveat"),
        )
        val filled = setup.filled(theme.copy(fontScale = 0.9f))
        assertTrue(setup.addsTo(theme))
        assertEquals("the theme's own size stays", 0.9f, filled.fontScale!!, 0f)
        assertEquals("HEXAGON", filled.toolShape)
        assertEquals("google:Caveat", filled.fontId)
        assertEquals(1.2f, filled.variants.single().fontScale!!, 0f)
        assertNull("the height stays a setting", filled.keyHeightDp)
    }

    @Test
    fun `with key borders off the theme leaves without them, in every look`() {
        val setup = ThemeSetup(KeyboardSettings(accessibility = AccessibilitySettings(keyBorders = false)))
        val filled = setup.filled(theme)
        assertEquals(KeyShapeKind.NONE, filled.keyShape)
        assertEquals(KeyShapeKind.NONE, filled.variants.single().keyShape)
        assertTrue(setup.dropsKeyFaces(theme))
        assertFalse(ThemeSetup(KeyboardSettings()).dropsKeyFaces(theme))
    }

    @Test
    fun `a rule sheet cannot bring the borders back`() {
        val sheet = """{ "key": { "background": "#101010" }, "key[output=`a`]": { "background": "#FF0000" } }"""
        val setup = ThemeSetup(KeyboardSettings(accessibility = AccessibilitySettings(keyBorders = false)))
        val filled = setup.filled(theme.copy(ruleSheet = sheet))
        assertNull(filled.ruleSheet)
        assertEquals(KeyShapeKind.NONE, filled.keyShape)
        val bare = theme.copy(keyShape = KeyShapeKind.NONE, ruleSheet = sheet, variants = emptyList())
        assertEquals("a theme with no key shape goes as it is", bare, setup.filled(bare))
        assertFalse(setup.dropsKeyFaces(bare))
    }

    @Test
    fun `a font goes in by name and comes out as an installed one`() {
        val file = byteArrayOf(1, 2, 3)
        val setup = ThemeSetup(
            KeyboardSettings(keyFontId = "installed:font_17"),
            icons = mapOf("tool.gif" to byteArrayOf(9)),
            fonts = mapOf("installed:font_17" to ThemeSetup.Font("Bloxat") { file }),
        )
        val sent = setup.embedInto(setup.filled(theme))
        assertEquals("installed:Bloxat", sent.fontId)
        assertEquals("installed:Bloxat", sent.variants.single().fontId)
        assertEquals(1, sent.assets.keys.count { it.startsWith(ThemeFonts.ASSET_PREFIX) })
        assertTrue("${ASSET_KEY_ICON_PREFIX}tool.gif" in sent.variants.single().assets)

        val added = ArrayList<String>()
        val got = ThemeFonts.install(sent) { name, bytes ->
            added += name
            assertArrayEquals(file, bytes.readBytes())
            "installed:font_99"
        }
        assertEquals(listOf("Bloxat"), added)
        assertEquals("installed:font_99", got.fontId)
        assertEquals("installed:font_99", got.variants.single().fontId)
        assertEquals(setOf("${ASSET_KEY_ICON_PREFIX}tool.gif"), got.assets.keys)
    }

    @Test
    fun `a font that will not load leaves the name behind, and no bytes`() {
        val sent = theme.copy(fontId = "installed:Bad", assets = mapOf("font:Bad" to "AQID"))
        val got = ThemeFonts.install(sent) { _, _ -> null }
        assertEquals("installed:Bad", got.fontId)
        assertTrue(got.assets.isEmpty())
    }

    @Test
    fun `a theme with no font in it is handed back as it is`() {
        assertSame(theme, ThemeFonts.install(theme) { _, _ -> error("nothing to add") })
    }
}
