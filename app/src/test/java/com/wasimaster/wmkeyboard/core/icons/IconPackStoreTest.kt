package com.wasimaster.wmkeyboard.core.icons

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** What [IconPackStore] makes of a list of packs it did not write itself. */
class IconPackStoreTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun manifest(dir: File, vararg packs: Pair<String, List<String>>) {
        val rows = packs.joinToString(",") { (id, slots) ->
            """{"id":"$id","name":"Pack","slots":[${slots.joinToString(",") { "\"$it\"" }}]}"""
        }
        File(dir, "packs.json").writeText("""{"packs":[$rows]}""")
    }

    @Test
    fun `a pack whose id is a path is dropped, and nothing outside is touched`() {
        val dir = temp.newFolder("iconpacks")
        val outside = temp.newFolder("outside")
        val keep = File(outside, "settings.json").apply { writeText("{}") }
        for (id in listOf("../outside", "..", ".", "", "a/../../outside", outside.absolutePath, "packs.json")) {
            manifest(dir, id to emptyList())
            val packs = IconPackStore(dir).packs()
            assertTrue("$id deleted a file outside", keep.isFile)
            assertEquals(id, "{}", keep.readText())
            assertTrue(id, packs.isEmpty())
            // The row is not in the saved list either.
            assertTrue(id, "Pack" !in File(dir, "packs.json").readText())
        }
    }

    @Test
    fun `a slot that is a path is dropped, and the pack's own icons stay`() {
        val dir = temp.newFolder("iconpacks")
        val keep = File(temp.newFolder("outside"), "icon.svg").apply { writeText("<svg/>") }
        val mine = File(dir, "mine").apply { mkdirs() }
        File(mine, "key.shift.svg").writeText("<svg/>")
        manifest(dir, "mine" to listOf("../../outside/icon", "key.shift"))

        val store = IconPackStore(dir)
        assertEquals(listOf("key.shift"), store.packs().single().slots)
        assertTrue(File(mine, "key.shift.svg").isFile)
        store.deletePack("mine")
        assertEquals("<svg/>", keep.readText())
    }
}
