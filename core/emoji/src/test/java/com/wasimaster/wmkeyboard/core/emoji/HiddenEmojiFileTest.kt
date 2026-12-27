package com.wasimaster.wmkeyboard.core.emoji

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class HiddenEmojiFileTest {

    @get:Rule val folder = TemporaryFolder()

    private val catalog = listOf("😀", "🫩", "🪾", "❤️")
    private var missing = setOf("🫩", "🪾")

    /** How many emoji the font was asked about, one number a call. */
    private val asked = ArrayList<Int>()

    private fun resolve(file: File?, emojis: List<String> = catalog, fonts: List<String> = listOf("build 1")): Set<String> =
        HiddenEmojiFile.resolve(file, HiddenEmojiFile.key(emojis, fonts), emojis) { asks ->
            asked += asks.size
            asks.filterTo(HashSet()) { it in missing }
        }

    @Test fun aSecondStartAsksOnlyAboutTheMissing() {
        val file = File(folder.root, "hidden")
        assertEquals(missing, resolve(file))
        assertEquals(missing, resolve(file))
        assertEquals(listOf(4, 2), asked)
    }

    /** Android updates its emoji font by itself, with nothing in the key moving. */
    @Test fun oneThatDrawsNowIsAFullSweepAndANewFile() {
        val file = File(folder.root, "hidden")
        resolve(file)
        missing = setOf("🪾")
        assertEquals(missing, resolve(file))
        assertEquals(missing, resolve(file))
        assertEquals(listOf(4, 2, 4, 1), asked)
    }

    @Test fun nothingMissingIsRememberedToo() {
        val file = File(folder.root, "hidden")
        missing = emptySet()
        resolve(file)
        assertEquals(emptySet<String>(), resolve(file))
        assertEquals(listOf(4, 0), asked)
    }

    @Test fun anotherCatalogOrFontIsAskedAnew() {
        val file = File(folder.root, "hidden")
        resolve(file)
        resolve(file, emojis = catalog.dropLast(1))
        resolve(file, emojis = catalog.dropLast(1), fonts = listOf("build 2"))
        assertEquals(listOf(4, 3, 3), asked)
        assertNotEquals(HiddenEmojiFile.key(listOf("a", "b"), listOf("c")), HiddenEmojiFile.key(listOf("ab"), listOf("c")))
    }

    @Test fun noFileOrABrokenOneIsJustASweep() {
        assertEquals(missing, resolve(null))
        val file = File(folder.root, "hidden").apply { writeText("rubbish\n😀") }
        assertEquals(missing, resolve(file))
        // A folder where the file should be: neither readable nor writable as one.
        assertEquals(missing, resolve(File(folder.root, "dir").apply { mkdirs(); File(this, "x").writeText("") }))
        assertEquals(listOf(4, 4, 4), asked)
    }
}
