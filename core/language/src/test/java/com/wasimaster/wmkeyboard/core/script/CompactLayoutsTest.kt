package com.wasimaster.wmkeyboard.core.script

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Compact QWERTY is on every language's shelf it was generated for (issue
 * #332). A shipped layout no language lists is on no Languages screen.
 */
class CompactLayoutsTest {

    @Test
    fun `every compact board is listed under its language`() {
        for ((langId, ids) in CompactLayouts.extraLayoutIds) {
            val language = LanguageRegistry.byId(langId)
            assertNotSame("$langId is not a registered language", LanguageRegistry.GENERIC, language)
            for (id in ids) assertTrue("$id is missing from $langId", id in language.layoutIds)
        }
    }

    @Test
    fun `a compact board is under one language only`() {
        for (id in CompactLayouts.extraLayoutIds.values.flatten()) {
            assertEquals(id, 1, LanguageRegistry.all.count { id in it.layoutIds })
        }
    }

    @Test
    fun `english keeps its built-in board and gets no second one`() {
        assertTrue("en" !in CompactLayouts.extraLayoutIds)
        assertTrue("builtin_compact" in LanguageRegistry.byId("en").layoutIds)
    }
}
