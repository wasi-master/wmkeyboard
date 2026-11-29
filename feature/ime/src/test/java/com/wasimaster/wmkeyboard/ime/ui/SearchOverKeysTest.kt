package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The height of a search over its keys (#1637): the bar every panel over the
 * keys has (#615), on top of the height the search had without one.
 */
class SearchOverKeysTest {

    private val keys = 228.dp
    private val strip = 44.dp
    private val toolbar = 48.dp
    private val bar = ClipPanelBarHeight
    private val header = FullBleedHeaderHeight

    /** A search on a screen this tall, sized as [toolPanelHeight] sizes one that stands in for the toolbar. */
    private inner class Search(val screen: Dp, compact: Dp, val floor: Dp = header) {
        val hidden = toolbar
        val typing = compact + hidden - strip
        private val upFit = { wanted: Dp, least: Dp -> fitToolPanelHeight(wanted, least, screen, around = keys + strip) }
        private val downFit = { wanted: Dp, least: Dp ->
            fitToolPanelHeight(wanted + keys, least + keys, screen, around = 0.dp)
        }
        val before = upFit(typing, floor)
        val fit = overKeysFit(typing, floor, putDown = 0.dp, upFit)

        fun up(overKeys: Dp = 0.dp): Dp = size(fit, overKeys, before)

        /** The same search with its keys down, which the strip goes with. */
        fun down(overKeys: Dp = 0.dp): SearchKeysDownFit {
            val wanted = typing + strip
            val over = overKeysFit(wanted, floor, putDown = keys, downFit)
            return searchKeysDownFit(
                kept = size(over, overKeys, downFit(wanted, floor)),
                base = downFit(hidden, hidden),
                maxPanel = downFit(hidden + 400.dp, hidden),
            )
        }

        fun windowUp(overKeys: Dp) = up(overKeys) + strip + keys
    }

    private val emoji = 120.dp
    private val kaomoji = 128.dp

    private fun size(fit: OverKeysFit, extra: Dp, plain: Dp): Dp =
        PanelOverKeysSize(
            height = if (fit.growable) fit.base + extra.coerceAtMost(fit.maxExtra) else fit.base - bar,
            bar = if (fit.growable) ({}) else null,
            probe = Modifier,
        ).orPlain(plain).height

    @Test
    fun `upright, the bar goes on top and the results keep their height`() {
        for (compact in listOf(emoji, kaomoji)) {
            val search = Search(800.dp, compact)
            assertTrue(search.fit.growable)
            assertEquals(search.before + bar, search.up())
        }
        assertEquals(124.dp, Search(800.dp, emoji).before)
        assertEquals(132.dp, Search(800.dp, kaomoji).before)
    }

    @Test
    fun `the height over the keys is added, up to what the screen has`() {
        val search = Search(800.dp, emoji)
        assertEquals(search.before + bar + 60.dp, search.up(60.dp))
        // 80% of the screen, less the keys and their strip.
        assertEquals(368f, search.up(400.dp).value, 0.01f)
    }

    @Test
    fun `on every screen it is no shorter than it was, and never takes the keys' room`() {
        for (height in 240..1400) {
            for (compact in listOf(emoji, kaomoji)) {
                val search = Search(height.dp, compact)
                for (extra in listOf(0.dp, 60.dp, 400.dp)) {
                    val now = search.up(extra)
                    // With a bar, its band comes on top of all the height there was.
                    val results = if (search.fit.growable) now - bar else now
                    assertTrue("$height", results.value >= search.before.value - 0.01f)
                    if (search.fit.growable) {
                        assertTrue("$height", (now + strip + keys).value <= height * 0.8f + 0.01f)
                    } else {
                        assertEquals("$height", search.before.value, now.value, 0.01f)
                    }
                }
            }
        }
    }

    @Test
    fun `sideways it keeps its floor and has no bar`() {
        val sideways = Search(393.dp, emoji)
        assertFalse(sideways.fit.growable)
        assertEquals(header, sideways.up(400.dp))
    }

    @Test
    fun `a screen with room for the search but not the bar keeps the height it had`() {
        // 80% of 503dp less the keys and the strip: 130.4dp, for a search of 124dp.
        val search = Search(503.dp, emoji)
        assertFalse(search.fit.growable)
        // Without its band, the panel's own size comes out shorter than that.
        assertTrue(search.fit.base - bar < search.before)
        assertEquals(search.before, search.up())
    }

    @Test
    fun `a size with a bar is used as it is, and one without gives way`() {
        val with = PanelOverKeysSize(140.dp, {}, Modifier)
        assertSame(with, with.orPlain(124.dp))
        val without = PanelOverKeysSize(114.dp, null, Modifier).orPlain(124.dp)
        assertEquals(124.dp, without.height)
        assertNull(without.bar)
    }

    @Test
    fun `a search under the toolbar keeps its fixed height wherever there is no bar`() {
        for (wanted in listOf(132.dp, EmojiMixSearchHeight)) {
            for (height in 240..1400) {
                val around = keys + strip + toolbar
                val sized = { most: Dp, least: Dp -> fitToolPanelHeight(most, least, height.dp, around) }
                val fit = overKeysFit(wanted, floor = wanted, putDown = 0.dp, sized)
                val now = size(fit, 0.dp, sized(wanted, wanted))
                assertEquals("$height", if (fit.growable) wanted + bar else wanted, now)
                if (fit.growable) assertTrue("$height", (now + around).value <= height * 0.8f + 0.01f)
            }
        }
    }

    @Test
    fun `putting the keys down keeps the keyboard's height, band and height over the keys too`() {
        for (extra in listOf(0.dp, 60.dp, 150.dp, 400.dp)) {
            for (compact in listOf(emoji, kaomoji)) {
                val search = Search(800.dp, compact)
                val down = search.down(extra)
                assertEquals(search.windowUp(extra).value, down.height(down.extra(0.dp)).value, 0.01f)
            }
        }
    }

    @Test
    fun `with the keys down the panel height decides once it is the taller of the two`() {
        val down = Search(800.dp, emoji).down(overKeys = 60.dp)
        // The compact search, the band and the 60dp, over the keyboard's own height.
        assertEquals(196f, down.least.value, 0.01f)
        assertEquals(down.kept, down.height(down.extra(100.dp)))
        assertEquals(down.base + 300.dp, down.height(down.extra(300.dp)))
        assertTrue(down.draggable)
    }

    @Test
    fun `the height over the keys never makes a drag save a taller panel height`() {
        val least = Search(800.dp, emoji).down(overKeys = 60.dp).least.value.toInt()
        // Pulled down as far as it goes, with a panel height that is shorter still.
        assertNull(searchHeightToKeep(landed = least, setting = 0, least = least))
    }

    @Test
    fun `with no room over the search there is nothing to drag with the keys down`() {
        // The height over the keys already fills what the screen allows.
        val down = Search(800.dp, emoji).down(overKeys = 400.dp)
        assertFalse(down.draggable)
        assertEquals(640f, down.height(down.extra(0.dp)).value, 0.01f)
    }

    @Test
    fun `an emoji mix search shows more rows as it gets taller, never under two`() {
        // What is left of its own height: the picker's two rows, as before.
        val picker = 88.dp
        assertEquals(2, mixSearchRows(picker))
        assertEquals(2, mixSearchRows(0.dp))
        assertEquals(2, mixSearchRows(picker + 39.dp))
        assertEquals(3, mixSearchRows(picker + 40.dp))
        assertEquals(205.dp, EmojiMixSearchHeight)
    }
}
