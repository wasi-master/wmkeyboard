package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.core.emoji.Kaomoji
import com.wasimaster.wmkeyboard.core.emoji.KaomojiKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The widths of the kaomoji grid, on keys and compact. */
class KaomojiFitTest {

    private val short = Kaomoji(1, "(^_^)")
    private val long = Kaomoji(2, "┻━┻ ︵ヽ(`Д´)ﾉ︵ ┻━┻")
    private val tiny = Kaomoji(3, ":)", kind = KaomojiKind.EMOTICON)

    /** Ten dp a character, which is near enough for a count. */
    private fun fit(compact: Boolean) = KaomojiFit(compact) { (it.length * 10).dp }

    private fun wide(fit: KaomojiFit, face: Kaomoji, columns: Int = 30): Dp = fit.column * fit.span(face, columns)

    @Test
    fun `on keys the kind alone sets the width`() {
        val fit = fit(compact = false)
        assertEquals(fit.span(short, 5), fit.span(long, 5))
        assertEquals(1, fit.span(tiny, 5))
    }

    @Test
    fun `compact gives a face the width it needs and little more`() {
        val fit = fit(compact = true)
        assertTrue(wide(fit, short) >= 50.dp)
        assertTrue(wide(fit, short) < wide(fit(compact = false), short))
        assertTrue(wide(fit, long) >= (long.text.length * 10).dp)
    }

    @Test
    fun `a tiny face keeps room for a finger`() {
        assertTrue(wide(fit(compact = true), tiny) >= 44.dp)
    }

    @Test
    fun `a face wider than the grid takes the whole row`() {
        assertEquals(6, fit(compact = true).span(long, 6))
    }

    @Test
    fun `on an emoji grid the emoji's column counts`() {
        assertEquals(2, fit(compact = true).span(short, 8, column = 48.dp))
    }

    @Test
    fun `a face is measured once`() {
        var measured = 0
        val fit = KaomojiFit(compact = true) {
            measured++
            50.dp
        }
        repeat(3) { fit.span(short, 30) }
        assertEquals(1, measured)
    }
}
