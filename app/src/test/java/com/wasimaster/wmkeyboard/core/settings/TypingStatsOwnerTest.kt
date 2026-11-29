package com.wasimaster.wmkeyboard.core.settings

import com.wasimaster.wmkeyboard.core.tools.TypingStats
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Counts Android copied here from another phone are still that phone's (#1625). */
class TypingStatsOwnerTest {

    @get:Rule val temp = TemporaryFolder()

    private val old = "aaaaaaaa"
    private val new = "bbbbbbbb"

    private val ownFile get() = File(temp.root, TypingStats.FILE_PATH)
    private val othersFile get() = File(temp.root, TypingStats.DEVICES_FILE_PATH)

    private fun write(file: File, text: String) {
        file.parentFile!!.mkdirs()
        file.writeText(text)
    }

    private fun others(): JsonObject = Json.parseToJsonElement(othersFile.readText()).jsonObject

    @Test
    fun `counts with no note are this phone's own`() {
        write(ownFile, """{"totalChars":100}""")
        assertFalse(TypingStatsOwner.settle(temp.root, old, "Old phone"))
        assertFalse(TypingStatsOwner.settle(temp.root, old, "Old phone, renamed"))
        assertTrue(ownFile.exists())
        assertFalse(othersFile.exists())
    }

    @Test
    fun `counts copied from another phone move under its name, once`() {
        write(ownFile, """{"totalChars":100}""")
        TypingStatsOwner.settle(temp.root, old, "Old phone")

        assertTrue(TypingStatsOwner.settle(temp.root, new, "New phone"))
        assertFalse(ownFile.exists())
        assertEquals("""{"totalChars":100,"deviceName":"Old phone"}""", others()[old].toString())

        // What is typed here from now on is this phone's.
        write(ownFile, """{"totalChars":7}""")
        assertFalse(TypingStatsOwner.settle(temp.root, new, "New phone"))
        assertEquals("""{"totalChars":7}""", ownFile.readText())
        assertEquals(setOf(old), others().keys)
    }

    @Test
    fun `a newer copy that sync already brought is kept, not added to`() {
        write(ownFile, """{"totalChars":100}""")
        TypingStatsOwner.settle(temp.root, old, "Old phone")
        write(othersFile, """{"$old":{"totalChars":150},"cccccccc":{"totalChars":5}}""")
        assertTrue(TypingStatsOwner.settle(temp.root, new, "New phone"))
        assertEquals("""{"totalChars":150}""", others()[old].toString())
        assertEquals(setOf(old, "cccccccc"), others().keys)
    }

    @Test
    fun `nothing typed yet leaves nothing to move`() {
        TypingStatsOwner.settle(temp.root, old, "Old phone")
        assertFalse(TypingStatsOwner.settle(temp.root, new, "New phone"))
        assertFalse(othersFile.exists())
    }
}
