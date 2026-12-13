package com.wasimaster.wmkeyboard.core.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Test

/** Where the `;` key of the two Khipro layouts sits (issue #1794). */
class KhiproSemicolonTest {

    private val khipros = listOf(BuiltInLayouts.KHIPRO, BuiltInLayouts.KHIPRO_DARK)

    /** The settings a fresh install draws the bottom row with. */
    private val shippedRules = BottomRowRules(globeInOnePlace = true, swapCommaAndGlobe = true)

    private fun LayoutSpec.bottom(): List<Key> = layer(LayoutLayer.LETTERS)!!.rows.last()

    private fun LayoutSpec.drawn(rules: BottomRowRules): List<String> =
        compile(LayoutLayer.LETTERS).arrangedBy(rules).layout.rows.last().map { it.label }

    @Test
    fun `the shipped place is the shipped layout itself`() {
        khipros.forEach { assertSame(it, it.withKhiproSemicolon(KhiproSemicolon.RIGHT_OF_SPACE)) }
    }

    @Test
    fun `the key moves to the left of the spacebar`() {
        khipros.forEach {
            val row = it.withKhiproSemicolon(KhiproSemicolon.LEFT_OF_SPACE).bottom()
            assertEquals(listOf("?123", ",", "🌐", ";", " ", ".", "⏎"), row.map { key -> key.label })
        }
    }

    @Test
    fun `the key trades places with the dari`() {
        khipros.forEach {
            val row = it.withKhiproSemicolon(KhiproSemicolon.SWAPPED_WITH_DARI).bottom()
            assertEquals(listOf("?123", ",", "🌐", " ", ".", ";", "⏎"), row.map { key -> key.label })
        }
    }

    @Test
    fun `only the order of the bottom row changes`() {
        for (khipro in khipros) {
            for (placement in KhiproSemicolon.entries) {
                val moved = khipro.withKhiproSemicolon(placement)
                assertEquals(khipro.bottom().toSet(), moved.bottom().toSet())
                assertEquals(
                    khipro.layer(LayoutLayer.LETTERS)!!.rows.dropLast(1),
                    moved.layer(LayoutLayer.LETTERS)!!.rows.dropLast(1),
                )
                assertEquals(khipro.copy(layers = moved.layers), moved)
            }
        }
    }

    @Test
    fun `the same question gets the same object`() {
        val first = BuiltInLayouts.KHIPRO.withKhiproSemicolon(KhiproSemicolon.LEFT_OF_SPACE)
        assertSame(first, BuiltInLayouts.KHIPRO.withKhiproSemicolon(KhiproSemicolon.LEFT_OF_SPACE))
        // Asked of a layout already moved, it leaves the layout as it is.
        assertSame(first, first.withKhiproSemicolon(KhiproSemicolon.SWAPPED_WITH_DARI))
    }

    @Test
    fun `an edit of the user's own keeps its keys`() {
        val renamed = BuiltInLayouts.KHIPRO.copy(name = "Mine")
        // Moved away and back: the same keys as shipped, and still the user's.
        val same = BuiltInLayouts.KHIPRO.copy()
        for (edit in listOf(renamed, same)) {
            val resolved = resolveLayout(listOf(edit), BuiltInLayouts.KHIPRO_ID)
            assertSame(edit, resolved.withKhiproSemicolon(KhiproSemicolon.LEFT_OF_SPACE))
        }
    }

    @Test
    fun `no other layout moves anything`() {
        BuiltInLayouts.all.filterNot { it in khipros }.forEach {
            assertSame(it, it.withKhiproSemicolon(KhiproSemicolon.LEFT_OF_SPACE))
            assertSame(it, it.withKhiproSemicolon(KhiproSemicolon.SWAPPED_WITH_DARI))
        }
    }

    /** The globe key keeps its slot, and the moved key its seat by the spacebar. */
    @Test
    fun `the bottom row settings leave the key beside the spacebar`() {
        val left = BuiltInLayouts.KHIPRO.withKhiproSemicolon(KhiproSemicolon.LEFT_OF_SPACE)
        assertEquals(listOf("?123", "🌐", ",", ";", " ", ".", "⏎"), left.drawn(shippedRules))
        assertEquals(
            listOf("?123", ",", "🌐", ";", " ", ".", "⏎"),
            left.drawn(BottomRowRules(globeInOnePlace = true)),
        )
        assertEquals(
            listOf("?123", ",", ";", " ", ".", "⏎"),
            left.drawn(BottomRowRules(hideGlobe = true, globeInOnePlace = true, swapCommaAndGlobe = true)),
        )
        val swapped = BuiltInLayouts.KHIPRO.withKhiproSemicolon(KhiproSemicolon.SWAPPED_WITH_DARI)
        assertEquals(listOf("?123", "🌐", ",", " ", ".", ";", "⏎"), swapped.drawn(shippedRules))
    }

    @Test
    fun `the row still has one of each key it needs`() {
        for (placement in KhiproSemicolon.entries) {
            val row = BuiltInLayouts.KHIPRO_DARK.withKhiproSemicolon(placement).bottom()
            assertNotNull(row.singleOrNull { it.action == KeyAction.Space })
            assertNotNull(row.singleOrNull { it.role == KeyRole.Period })
            assertNotNull(row.singleOrNull { it.label == ";" })
        }
    }
}
