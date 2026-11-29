package com.wasimaster.wmkeyboard.core.script

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The flick grids are on their languages' shelves (issue #1409). A shipped
 * layout no language lists is on no Languages screen, which is how the
 * English and Bangla flick boards went unreachable before this map existed.
 */
class GridLayoutsTest {

    @Test
    fun `every grid layout is listed under its language`() {
        for ((langId, ids) in GridLayouts.extraLayoutIds) {
            val language = LanguageRegistry.byId(langId)
            assertNotSame("$langId is not a registered language", LanguageRegistry.GENERIC, language)
            for (id in ids) assertTrue("$id is missing from $langId", id in language.layoutIds)
        }
    }

    @Test
    fun `portuguese has the thumb-key board the issue asked for`() {
        assertTrue("asset_pt_thumbkey" in LanguageRegistry.byId("pt").layoutIds)
    }

    /** It was under Inuktitut, but has few of its finals and no q or ng syllables. */
    @Test
    fun `the syllabics grid is under Cree`() {
        assertEquals("cr-Cans", LanguageRegistry.languageOf("asset_iu_thumbkey").id)
        assertTrue("asset_iu_thumbkey" !in LanguageRegistry.byId("iu").layoutIds)
    }

    /** They were all under English, or for Catalan and Estonian also under Spanish and Finnish. */
    @Test
    fun `a grid for two languages is under the one whose letters it adds`() {
        val grids = mapOf(
            "it" to "asset_en_it_thumbkey",
            "ca" to "asset_es_ca_thumbkey",
            "et" to "asset_fi_et_messagease",
            "eo" to "asset_en_eo_thumbkey",
        )
        for ((langId, id) in grids) {
            assertEquals(id, listOf(langId), LanguageRegistry.all.filter { id in it.layoutIds }.map { it.id })
            assertEquals(id, langId, LanguageRegistry.languageOf(id).id)
        }
    }
}
