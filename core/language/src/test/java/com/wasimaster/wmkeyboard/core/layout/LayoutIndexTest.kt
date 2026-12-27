package com.wasimaster.wmkeyboard.core.layout

import java.io.File
import java.nio.ByteBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The packed index answers what a list of parsed entries would. */
class LayoutIndexTest {

    private fun index(vararg lines: String) = LayoutIndex.of(lines.joinToString("\n", postfix = "\n"))

    @Test
    fun `an entry is read back whole`() {
        val entry = index("asset_km\tខ្មែរ 🌐\tkm\tkhmer_angkor\t1.3\t1").entry("asset_km")!!
        assertEquals("ខ្មែរ 🌐", entry.name)
        assertEquals("km", entry.langId)
        assertEquals(KeymanBinding("khmer_angkor", "1.3"), entry.keyman)
        assertTrue(entry.desktop)
    }

    @Test
    fun `lines in any order are listed by id`() {
        // By file name `a-b` comes before `a`; by id it comes after.
        val index = index("asset_a-b\tAB\ten\t\t\t", "asset_a_c\tAC\ten\t\t\t", "asset_a\tA\ten\t\t\t")
        val ids = listOf("asset_a", "asset_a-b", "asset_a_c")
        assertEquals(ids, index.entries().map { it.id })
        for (id in ids) assertEquals(id, index.entry(id)?.id)
        assertEquals("a line's place is its rank", ids, ids.shuffled().sortedBy(index::find))
    }

    @Test
    fun `ids that are not listed are not found`() {
        val index = index("asset_a\tA\ten\t\t\t", "asset_ab\tAB\ten\t\t\t")
        for (id in listOf("", "asset_", "asset_a\t", "asset_abc", "asset_ü", "আ", "zzz", "builtin_qwerty")) {
            assertEquals(id, -1, index.find(id))
            assertNull(id, index.entry(id))
        }
        assertEquals(-1, LayoutIndex.EMPTY.find("asset_a"))
    }

    @Test
    fun `broken lines are skipped and the last line needs no newline`() {
        val index = LayoutIndex.of("\n\tno id\ten\nasset_x\ttwo fields\nasset_a\tA\ten\nasset_b\tB\tbn")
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
        // In generateLayoutIndex's order, which has to be the ids' own: the file is searched as it lies.
        val ids = folder.list().orEmpty().filter { it.endsWith(".wmlayout.json") }
            .sortedBy { it.removeSuffix(".wmlayout.json") }
            .map { "asset_" + it.removeSuffix(".wmlayout.json") }
        assertTrue("only ${ids.size} layouts found", ids.size > 4_000)
        // What lets an id be compared with a String byte by byte.
        assertEquals(emptyList<String>(), ids.filterNot { id -> id.all { it.code in 0x21..0x7E } })
        assertEquals(ids.sorted().distinct(), ids)
        val index = LayoutIndex.ofBuilt(ByteBuffer.wrap(ids.joinToString("") { "$it\t\t\n" }.encodeToByteArray()))
        assertEquals(ids, index.entries().map { it.id })
        assertEquals(ids, ids.shuffled().sortedBy(index::find))
        for (id in ids) {
            assertEquals(id, index.entry(id)?.id)
            for (miss in listOf("$id!", id.dropLast(1) + "\u007F", "$id\u0000")) assertEquals(miss, -1, index.find(miss))
        }
    }
}
