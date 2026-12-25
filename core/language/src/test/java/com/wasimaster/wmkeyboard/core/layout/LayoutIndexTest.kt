package com.wasimaster.wmkeyboard.core.layout

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The packed index answers what a list of parsed entries would. */
class LayoutIndexTest {

    private fun index(vararg lines: String) = LayoutIndex(lines.joinToString("\n", postfix = "\n").encodeToByteArray())

    @Test
    fun `an entry is read back whole`() {
        val entry = index("asset_km\tខ្មែរ 🌐\tkm\tkhmer_angkor\t1.3\t1").entry("asset_km")!!
        assertEquals("ខ្មែរ 🌐", entry.name)
        assertEquals("km", entry.langId)
        assertEquals(KeymanBinding("khmer_angkor", "1.3"), entry.keyman)
        assertTrue(entry.desktop)
    }

    @Test
    fun `file order is kept and lookups do not depend on it`() {
        // By file name `a-b` comes before `a`; by id it comes after.
        val index = index("asset_a-b\tAB\ten\t\t\t", "asset_a\tA\ten\t\t\t", "asset_a_c\tAC\ten\t\t\t")
        val ids = listOf("asset_a-b", "asset_a", "asset_a_c")
        assertEquals(ids, index.entries().map { it.id })
        ids.forEachIndexed { at, id ->
            assertEquals(id, index.entry(id)?.id)
            assertEquals(at, index.positionOf(id))
        }
    }

    @Test
    fun `ids that are not listed are not found`() {
        val index = index("asset_a\tA\ten\t\t\t", "asset_ab\tAB\ten\t\t\t")
        for (id in listOf("", "asset_", "asset_a\t", "asset_abc", "asset_ü", "আ", "zzz", "builtin_qwerty")) {
            assertEquals(id, -1, index.find(id))
            assertEquals(id, -1, index.positionOf(id))
            assertNull(id, index.entry(id))
        }
        assertEquals(-1, LayoutIndex(ByteArray(0)).find("asset_a"))
    }

    @Test
    fun `broken lines are skipped and the last line needs no newline`() {
        val index = LayoutIndex("\n\tno id\ten\nasset_x\ttwo fields\nasset_a\tA\ten\nasset_b\tB\tbn".encodeToByteArray())
        assertEquals(listOf("asset_a", "asset_b"), index.entries().map { it.id })
        assertEquals(-1, index.find("asset_x"))
        assertEquals("bn", index.entry("asset_b")?.langId)
    }

    @Test
    fun `a repeated id answers with its last line`() {
        val index = index("asset_a\tFirst\ten\t\t\t", "asset_b\tB\ten\t\t\t", "asset_a\tLast\ten\t\t\t")
        assertEquals("Last", index.entry("asset_a")?.name)
    }

    @Test
    fun `every shipped layout is found at its own place`() {
        // Gradle runs this module's tests from its own directory; the layouts are the app's.
        val folder = listOf("../../app/src/main/assets/layouts", "src/main/assets/layouts").map(::File).first { it.isDirectory }
        val ids = folder.list().orEmpty().filter { it.endsWith(".wmlayout.json") }.sorted()
            .map { "asset_" + it.removeSuffix(".wmlayout.json") }
        assertTrue("only ${ids.size} layouts found", ids.size > 4_000)
        // What lets an id be compared with a String byte by byte.
        assertEquals(emptyList<String>(), ids.filterNot { id -> id.all { it.code in 0x21..0x7E } })
        val index = LayoutIndex(ids.joinToString("") { "$it\t\t\n" }.encodeToByteArray())
        assertEquals(ids, index.entries().map { it.id })
        ids.forEachIndexed { at, id -> assertEquals(id, at, index.positionOf(id)) }
    }
}
