package com.wasimaster.wmkeyboard.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Show switched-off settings draws the rows another setting hides, and so
 * does a page opened from a link or a search. A row the build or the phone
 * cannot have is hidden for good and its body may not even be safe to
 * compose: the Permissions page ended the app in every build but GitHub's
 * (#1608). Such a row says so with `waitsOnSetting`.
 */
class SwitchedOffRowsTest {

    private val appDir = File("src/main/java/com/wasimaster/wmkeyboard/app")

    /** What a condition reads when no setting could ever change the answer. */
    private val fixed = Regex(
        """SDK_INT|ChannelFeatures\.|BuildConfig\.|UpdateChannel\.|OfflineBuild\.|\.shipped\b|\.supported\b|\.indices\b""",
    )

    @Test
    fun `a row hidden by the build or the phone is never drawn greyed`() {
        val missing = appDir.walkTopDown().filter { it.extension == "kt" }.flatMap { file ->
            val text = file.readText()
            Regex("""\bitem\(""").findAll(text).mapNotNull { match ->
                val args = argumentsFrom(text, match.range.last + 1)
                val line = text.take(match.range.first).count { it == '\n' } + 1
                "${file.name}:$line".takeIf {
                    "visible =" in args && fixed.containsMatchIn(args) && "waitsOnSetting =" !in args
                }
            }
        }.toList()
        assertTrue("No waitsOnSetting on: $missing", missing.isEmpty())
    }

    /** Everything from [start] to the parenthesis that closes the call. */
    private fun argumentsFrom(text: String, start: Int): String {
        var depth = 1
        var end = start
        while (end < text.length && depth > 0) {
            if (text[end] == '(') depth++
            if (text[end] == ')') depth--
            end++
        }
        return text.substring(start, (end - 1).coerceAtLeast(start))
    }

    @Test
    fun `a row closing at the foot of a page leaves the page where it was`() {
        assertEquals(3000, heldPageHeight(content = 2900, scrolled = 2000, viewport = 1000, reached = true))
    }

    @Test
    fun `a page that loses most of its rows still shows the last of them`() {
        val viewport = 1000
        val content = 1400
        val height = heldPageHeight(content, scrolled = 6000, viewport = viewport, reached = true)
        assertEquals(1900, height)
        // The offset is cut to the page's end, and rows are in view there.
        assertTrue(height - viewport < content)
    }

    @Test
    fun `a restored page keeps its place until its rows are back`() {
        assertEquals(7000, heldPageHeight(content = 1400, scrolled = 6000, viewport = 1000, reached = false))
    }

    @Test
    fun `a page that has not been scrolled is as tall as its rows`() {
        assertEquals(1400, heldPageHeight(content = 1400, scrolled = 0, viewport = 1000, reached = true))
        assertEquals(1400, heldPageHeight(content = 1400, scrolled = 0, viewport = 0, reached = false))
    }
}
