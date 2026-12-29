package com.wasimaster.wmkeyboard.core.script

import com.wasimaster.wmkeyboard.core.layout.BuiltInLayouts
import com.wasimaster.wmkeyboard.core.layout.LayoutLayer
import com.wasimaster.wmkeyboard.core.layout.compile
import org.junit.Assert.assertEquals
import org.junit.Test

/** Issue #2026: which quotes a language's `"` key offers first. */
class GuillemetsTest {

    private val shared = BuiltInLayouts.QWERTY.compile(LayoutLayer.SYMBOLS).rows.flatten()
        .first { it.label == "\"" }.longPress

    @Test
    fun `persian and its neighbours get guillemets first`() {
        for (id in listOf("fa", "ckb", "azb", "glk", "mzn")) {
            assertEquals(id, listOf("«", "»", "“", "”", "„"), LanguageRegistry.byId(id).quoteHolds(shared))
        }
    }

    @Test
    fun `other languages keep the shared order`() {
        for (id in listOf("en", "ur", "ar", "ru")) {
            assertEquals(id, shared, LanguageRegistry.byId(id).quoteHolds(shared))
        }
    }

    @Test
    fun `a layout's own list is left alone`() {
        val own = listOf("”", "«")
        assertEquals(own, LanguageRegistry.byId("fa").quoteHolds(own))
    }
}
