package com.wasimaster.wmkeyboard.core.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test

/** [releaseCompiled] drops the grids of the layouts not kept, and those compile again as they were. */
class ReleaseCompiledTest {

    @Test fun `only the layouts kept stay compiled`() {
        val kept = BuiltInLayouts.QWERTY
        val dropped = BuiltInLayouts.AZERTY
        val keptBefore = kept.compile(LayoutLayer.LETTERS)
        val droppedBefore = dropped.compile(LayoutLayer.LETTERS)
        assertSame(droppedBefore, dropped.compile(LayoutLayer.LETTERS))

        releaseCompiled(setOf(kept.id))

        assertSame(keptBefore, kept.compile(LayoutLayer.LETTERS))
        assertNotSame(droppedBefore, dropped.compile(LayoutLayer.LETTERS))
        assertEquals(droppedBefore, dropped.compile(LayoutLayer.LETTERS))
    }

    @Test fun `a layout's own named layers go with it`() {
        val letters = BuiltInLayouts.QWERTY.layers.getValue(LayoutLayer.LETTERS.key)
        val kept = BuiltInLayouts.QWERTY.copy(id = "test_kept", layers = mapOf("extra" to letters))
        val dropped = kept.copy(id = "test_dropped")
        val keptBefore = assertNotNullGrid(kept.compileNamed("extra"))
        val droppedBefore = assertNotNullGrid(dropped.compileNamed("extra"))

        releaseCompiled(setOf(kept.id))

        assertSame(keptBefore, kept.compileNamed("extra"))
        assertNotSame(droppedBefore, dropped.compileNamed("extra"))
        assertEquals(droppedBefore, dropped.compileNamed("extra"))
    }

    private fun assertNotNullGrid(grid: KeyboardLayout?): KeyboardLayout {
        assertNotNull(grid)
        return grid!!
    }
}
