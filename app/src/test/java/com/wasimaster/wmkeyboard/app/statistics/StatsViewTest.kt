package com.wasimaster.wmkeyboard.app.statistics

import com.wasimaster.wmkeyboard.core.tools.TypingStats
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The Statistics screen for every device, this one, or one other (#1625). */
class StatsViewTest {

    @get:Rule val temp = TemporaryFolder()

    private fun write(path: String, text: String) {
        File(temp.root, path).apply { parentFile!!.mkdirs() }.writeText(text)
    }

    private fun read(view: String) = StatsView.read(temp.root, view, "This phone")

    @Test
    fun `one device's counts alone need no list`() {
        write(TypingStats.FILE_PATH, """{"totalChars":10,"totalWords":2}""")
        val read = read(StatsView.THIS_DEVICE)
        assertTrue(read.choices.isEmpty())
        assertEquals(StatsView.ALL, read.view)
        assertEquals(10L, read.totals.chars)
    }

    @Test
    fun `each view shows its own figures and all of them add up`() {
        write(TypingStats.FILE_PATH, """{"days":{"20000":{"chars":10,"words":2}},"totalChars":10,"totalWords":2}""")
        write(
            TypingStats.DEVICES_FILE_PATH,
            """{"aaaaaaaa":{"totalChars":30,"totalWords":6,"deviceName":" Tablet "},
                "bbbbbbbb":{"days":{"20005":{"chars":5,"words":1}},"totalChars":5,"totalWords":1}}""",
        )
        assertEquals(45L, read(StatsView.ALL).totals.chars)
        assertEquals(10L, read(StatsView.THIS_DEVICE).totals.chars)
        assertEquals(30L, read("aaaaaaaa").totals.chars)
        assertEquals(listOf(20005), read("bbbbbbbb").entries.map { it.epochDay })

        val choices = read(StatsView.ALL).choices
        assertEquals(listOf(StatsView.ALL, StatsView.THIS_DEVICE, "bbbbbbbb", "aaaaaaaa"), choices.map { it.view })
        assertEquals(listOf(null, "This phone", null, "Tablet"), choices.map { it.name })
        assertEquals(listOf(9L, 2L, 1L, 6L), choices.map { it.words })
        assertEquals(listOf<Int?>(20005, 20000, 20005, null), choices.map { it.lastDay })
    }

    @Test
    fun `a device that is gone falls back to all of them`() {
        write(TypingStats.DEVICES_FILE_PATH, """{"aaaaaaaa":{"totalChars":30}}""")
        val read = read("bbbbbbbb")
        assertEquals(StatsView.ALL, read.view)
        assertEquals(30L, read.totals.chars)
    }
}
