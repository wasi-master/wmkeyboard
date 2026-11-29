package com.wasimaster.wmkeyboard.app

import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.LayerSpec
import com.wasimaster.wmkeyboard.core.layout.LayoutLayer
import com.wasimaster.wmkeyboard.core.layout.LayoutSpec
import com.wasimaster.wmkeyboard.core.script.LanguageRegistry
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every layout that is on has to be on a language's page, or nothing there can turn it off. */
class LanguageShelfTest {

    private fun layout(id: String, lang: String, secondary: Boolean = false) = LayoutSpec(
        id = id,
        name = id,
        langId = lang,
        secondary = secondary,
        layers = mapOf(LayoutLayer.LETTERS.key to LayerSpec(listOf(listOf(Key("a"))))),
    )

    private fun shelf(lang: String, vararg custom: LayoutSpec): List<String> =
        shelfLayoutIds(LanguageRegistry.byId(lang), KeyboardSettings(customLayouts = custom.toList()), emptyList())

    @Test
    fun `an edit made before an update moved its layout is on its own language's page`() {
        val edit = layout("asset_sam_sd_columns", "sd")
        assertTrue(edit.id !in LanguageRegistry.byId("sd").layoutIds)
        assertEquals(1, shelf("sd", edit).count { it == edit.id })
    }

    @Test
    fun `an edit in a language an update took away is on the page of the one that replaced it`() {
        val edit = layout("asset_gb_osa_latn_osage", "osa-Latn")
        assertEquals(1, shelf("osa", edit).count { it == edit.id })
        // A copy under an id of its own reaches the page only through its language.
        val copy = layout("custom_osage", "osa-Latn")
        assertEquals(1, shelf("osa", copy).count { it == copy.id })
    }

    @Test
    fun `an edit in its layout's own language is listed once`() {
        val edit = layout("asset_sam_sd_sindhi", "sd")
        assertEquals(LanguageRegistry.byId("sd").layoutIds, shelf("sd", edit))
    }

    @Test
    fun `a secondary layout is on no page`() {
        val pad = layout("custom_pad", "sd", secondary = true)
        assertTrue(pad.id !in shelf("sd", pad))
    }
}
