package com.wasimaster.wmkeyboard.core.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/** The clipboard's ABC, space and enter row under the shipped panel and under one the user laid out. */
class ClipboardKeyRowTest {

    private val shipped = BuiltInPanelLayouts.CLIPBOARD

    private fun actions(row: List<Key>) = row.map { it.action }
    private val keys = listOf(KeyAction.Letters, KeyAction.Space, KeyAction.Enter)

    @Test
    fun `the row goes under the shipped panel`() {
        val grid = BuiltInPanelLayouts.withClipboardKeyRow(shipped).grid
        assertEquals(shipped.grid.rows, grid.rows.dropLast(1))
        assertEquals(keys, actions(grid.rows.last()))
        assertEquals(listOf(0.8f, 1.6f, 3f, 1f), grid.rowHeights)
    }

    @Test
    fun `a row made lower keeps the keys`() {
        val mine = shipped.copy(grid = shipped.grid.copy(rowHeights = listOf(0.75f, 1.6f, 3f)))
        val grid = BuiltInPanelLayouts.withClipboardKeyRow(mine).grid
        assertEquals(keys, actions(grid.rows.last()))
        assertEquals(listOf(0.75f, 1.6f, 3f, 1f), grid.rowHeights)
    }

    @Test
    fun `the row is as wide as the panel it goes under, and no key reaches into it`() {
        val list = Key("", action = KeyAction.Field(PanelFieldKind.CLIPBOARD_LIST), width = 4f, rowSpan = 2)
        val mine = PanelLayoutSpec(PanelKind.CLIPBOARD, LayerSpec(rows = listOf(listOf(list, Key("a")))))
        val grid = BuiltInPanelLayouts.withClipboardKeyRow(mine).grid
        assertEquals(5.0, grid.rows.last().sumOf { it.width.toDouble() }, 0.001)
        assertEquals(1, grid.rows.first().first().rowSpan)
        assertEquals(null, grid.rowHeights)
    }

    @Test
    fun `a panel with keys of its own is left alone`() {
        val old = BuiltInPanelLayouts.clipboard(bottomRow = true)
        assertSame(old, BuiltInPanelLayouts.withClipboardKeyRow(old))
    }
}
