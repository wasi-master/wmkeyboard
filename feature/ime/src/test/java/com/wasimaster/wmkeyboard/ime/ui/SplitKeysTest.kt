package com.wasimaster.wmkeyboard.ime.ui

import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.layout.Layouts
import com.wasimaster.wmkeyboard.core.settings.SplitCut
import com.wasimaster.wmkeyboard.core.settings.SplitHalfWidthRange
import com.wasimaster.wmkeyboard.core.settings.SplitHalvesSettings
import org.junit.Assert.assertEquals
import org.junit.Test

class SplitKeysTest {

    private fun labels(keys: List<Key>) = keys.joinToString(" ") { key ->
        if (key.action == KeyAction.Space) "SPACE" else key.label
    }

    @Test
    fun `even ten-key row splits five and five`() {
        val (left, right) = splitKeys(Layouts.QWERTY.rows[0])
        assertEquals("q w e r t", labels(left))
        assertEquals("y u i o p", labels(right))
    }

    @Test
    fun `nine-key home row ties go right`() {
        val (left, right) = splitKeys(Layouts.QWERTY.rows[1])
        assertEquals("a s d f g", labels(left))
        assertEquals("h j k l", labels(right))
    }

    @Test
    fun `modifier row keeps v on the left`() {
        val (left, right) = splitKeys(Layouts.QWERTY.rows[2])
        assertEquals("⇧ z x c v", labels(left))
        assertEquals("b n m ⌫", labels(right))
    }

    private fun row(labels: String) = labels.split(" ").map { Key(it) }

    /** Eleven letters have their middle past y and h, which the right hand types. */
    @Test
    fun `a nordic row is cut at the middle unless told otherwise`() {
        val (left, right) = splitKeys(row("q w e r t y u i o p å"))
        assertEquals("q w e r t y", labels(left))
        assertEquals("u i o p å", labels(right))
    }

    @Test
    fun `a long row can be cut where the hands part`() {
        fun cut(labels: String) = splitKeys(row(labels), SplitCut.HANDS).let { (l, r) -> labels(l) to labels(r) }
        assertEquals("q w e r t" to "y u i o p å", cut("q w e r t y u i o p å"))
        assertEquals("a s d f g" to "h j k l ø æ", cut("a s d f g h j k l ø æ"))
        assertEquals("q w e r t" to "y u ı o p ğ ü", cut("q w e r t y u ı o p ğ ü"))
        assertEquals("й ц у к е" to "н г ш щ з х", cut("й ц у к е н г ш щ з х"))
        assertEquals("1 2 3 4 5" to "6 7 8 9 0", cut("1 2 3 4 5 6 7 8 9 0"))
    }

    @Test
    fun `the hands rule leaves qwerty as it is`() {
        for (row in Layouts.QWERTY.rows) assertEquals(splitKeys(row), splitKeys(row, SplitCut.HANDS))
    }

    /** A tablet board puts Tab, caps lock and a backtick before the letters; they are not letters. */
    @Test
    fun `the hands rule counts letters and not keys`() {
        val tab = Key("⇥", action = KeyAction.SendKey(61))
        val (left, right) = splitKeys(listOf(tab) + row("q w e r t y u i o p å \\"), SplitCut.HANDS)
        assertEquals("⇥ q w e r t", labels(left))
        assertEquals("y u i o p å \\", labels(right))
        assertEquals("` 1 2 3 4 5", labels(splitKeys(row("` 1 2 3 4 5 6 7 8 9 0"), SplitCut.HANDS).first))
    }

    /** z to m says nothing about the hands, and neither does a row of symbols. */
    @Test
    fun `the hands rule leaves short rows and symbols to the middle`() {
        for (labels in listOf("z x c v b n m", "@ # £ _ & - + ( ) / *")) {
            assertEquals(splitKeys(row(labels)), splitKeys(row(labels), SplitCut.HANDS))
        }
    }

    @Test
    fun `straddling spacebar is divided at the midpoint`() {
        val row = Layouts.QWERTY.rows[3]
        val total = row.map { it.width }.sum()
        val (left, right) = splitKeys(row)
        // Both halves end/start with a space key and weigh exactly half the row.
        assertEquals(KeyAction.Space, left.last().action)
        assertEquals(KeyAction.Space, right.first().action)
        assertEquals("", left.last().label)
        assertEquals(total / 2f, left.map { it.width }.sum(), 0.001f)
        assertEquals(total / 2f, right.map { it.width }.sum(), 0.001f)
    }

    /**
     * A custom layout can hand us a row the shipped ones never do. The cut
     * search indexes from 1, so an empty row used to throw out of the whole
     * keyboard in split mode — a deleted row taking typing down with it.
     */
    @Test
    fun `an empty row splits without throwing`() {
        val (left, right) = splitKeys(emptyList())
        assertEquals(emptyList<Key>(), left)
        assertEquals(emptyList<Key>(), right)
    }

    @Test
    fun `a one key row keeps its key on the left`() {
        val row = listOf(Key("a"))
        val (left, right) = splitKeys(row)
        assertEquals(row, left)
        assertEquals(emptyList<Key>(), right)
    }

    @Test
    fun `every layout row splits into non-empty halves preserving total width`() {
        val layouts = listOf(Layouts.QWERTY, Layouts.PROBHAT, Layouts.JATIYA, Layouts.SYMBOLS, Layouts.SYMBOLS_SHIFTED)
        for (layout in layouts) {
            for (row in layout.rows) {
                val (left, right) = splitKeys(row)
                assertEquals(true, left.isNotEmpty())
                assertEquals(true, right.isNotEmpty())
                assertEquals(
                    row.map { it.width }.sum(),
                    (left + right).map { it.width }.sum(),
                    0.001f,
                )
            }
        }
    }

    @Test
    fun `a kept spacebar swallows the gap and nothing else moves`() {
        val row = Layouts.QWERTY.rows[3]
        val bridged = bridgeSpaceAcrossGap(row, 1.2f)!!
        assertEquals(row.size, bridged.size)
        for (i in row.indices) {
            val grow = if (row[i].action == KeyAction.Space) 1.2f else 0f
            assertEquals(row[i].width + grow, bridged[i].width, 0.001f)
            assertEquals(row[i].label, bridged[i].label)
        }
    }

    @Test
    fun `a spacebar ending the left half bridges the gap`() {
        val row = listOf(Key("a"), Key(" ", action = KeyAction.Space), Key("b"), Key("c"))
        val bridged = bridgeSpaceAcrossGap(row, 1f)!!
        assertEquals(2f, bridged[1].width, 0.001f)
    }

    @Test
    fun `a row with no spacebar at the cut is left to split`() {
        assertEquals(null, bridgeSpaceAcrossGap(Layouts.QWERTY.rows[0], 1f))
        assertEquals(null, bridgeSpaceAcrossGap(listOf(Key("a")), 1f))
    }

    @Test
    fun `halves at full width give nothing up`() {
        assertEquals(SplitHalfScales.Full, splitHalfScales(SplitHalvesSettings()))
        val (left, right) = splitKeys(Layouts.QWERTY.rows[1])
        assertEquals(0f, SplitHalfScales.Full.freed(left, right, 0.5f), 0.001f)
    }

    /** #1607: what a narrower half gives up goes to the gap, so the other half stays where it is. */
    @Test
    fun `a narrower half gives its keys' and its pad's room to the gap`() {
        val (left, right) = splitKeys(Layouts.QWERTY.rows[1])
        val scales = splitHalfScales(SplitHalvesSettings(leftWidthPercent = 80, rightWidthPercent = 50))
        // a s d f g and half a key of pad, at 80%; h j k l and the same, at 50%.
        assertEquals(5.5f * 0.2f + 4.5f * 0.5f, scales.freed(left, right, 0.5f), 0.001f)
        val drawn = 5.5f * scales.left + 4.5f * scales.right + scales.freed(left, right, 0.5f)
        assertEquals(10f, drawn, 0.001f)
    }

    @Test
    fun `a half with no keys has no pad to give`() {
        val scales = SplitHalfScales(0.5f, 0.5f)
        assertEquals(1f, scales.freed(emptyList(), listOf(Key("a")), 1f), 0.001f)
    }

    @Test
    fun `a half outside the range is brought back into it`() {
        val scales = splitHalfScales(SplitHalvesSettings(leftWidthPercent = 5, rightWidthPercent = 300))
        assertEquals(SplitHalfWidthRange.first / 100f, scales.left, 0.001f)
        assertEquals(1f, scales.right, 0.001f)
    }
}
