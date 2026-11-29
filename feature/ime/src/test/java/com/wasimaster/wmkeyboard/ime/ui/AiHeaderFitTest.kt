package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelHeaderSizes
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelMetrics
import kotlin.math.ceil
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * How the AI header shares its width (#1634). The chips' widths, in dp, are
 * their names in Roboto Medium at 12 sp with 0.5 sp between letters, and 20 dp
 * of padding.
 */
class AiHeaderFitTest {

    private class Labels(val name: String, val modes: List<Double>, val result: List<Double>)

    private val english = Labels("English", listOf(64.4, 47.0), listOf(66.4, 53.9))
    private val vietnameseLarge = Labels("Vietnamese, font scale 2", listOf(147.0, 149.9), listOf(120.8, 79.2))
    private val labels = listOf(
        english,
        Labels("English, font scale 2", listOf(108.9, 73.9), listOf(112.9, 87.8)),
        Labels("Vietnamese", listOf(83.5, 84.9), listOf(70.4, 49.6)),
        vietnameseLarge,
        Labels("Greek", listOf(80.1, 79.1), listOf(110.8, 77.2)),
        Labels("Ukrainian", listOf(44.0, 44.0), listOf(76.3, 76.8)),
        Labels("Zulu", listOf(58.4, 66.1), listOf(125.2, 47.8)),
    )

    /** One header, in px at [density]. */
    private inner class Header(keyboard: Int, val labels: Labels, val chat: Boolean, val density: Double = 3.0) {
        val sizes = PanelHeaderSizes.forWidth(keyboard.dp)
        fun px(dp: Dp) = (dp.value * density).roundToInt()
        val gap = px(sizes.aiChipGap)
        val cut = px(AiChipCut)
        val modes = labels.modes.map { ceil(it * density).toInt() }
        val result = labels.result.map { ceil(it * density).toInt() }
        val selected = if (chat) 1 else 0
        val switch = AiChips(modes.sum() + gap, modes[selected] + gap + cut, gap + cut, cut, alwaysShrinks = true)
        val chips = AiChips(result.sum() + gap, result.max() + gap + cut, gap + cut, cut, alwaysShrinks = false)

        /** What settings, and Retry beside it, leave after the back button. */
        val room = px(keyboard.dp) - 2 * px(PanelMetrics.HeaderInset) - px(PanelMetrics.HeaderControl) - px(sizes.lead) -
            px(PanelMetrics.HeaderControl) - gap -
            if (chat) px(sizes.crowdedGap) else px(36.dp) + px(sizes.crowdedGap) + gap
        val split = aiHeaderSplit(
            room,
            switch,
            chips.takeIf { !chat },
            others = if (chat) px(sizes.aiChatControls) else 0,
            floor = px(PanelMetrics.TabMinWidth),
        )
        val where = "${labels.name} at $keyboard dp, density $density, chat $chat"
        fun dp(px: Int) = px / density
    }

    private fun everyHeader(chat: Boolean, check: (Header) -> Unit) {
        for (label in labels) for (keyboard in 272..420) for (density in listOf(1.0, 2.0, 2.625, 3.0, 3.5)) {
            check(Header(keyboard, label, chat, density))
        }
    }

    /** A pair of chips in [view] shows one whole, or cuts it, and cuts the other, from either end. */
    private fun assertLooksCut(where: String, pair: List<Int>, chips: AiChips, view: Int, gap: Int, cut: Int) {
        val drawn = pair.map { minOf(it, chips.chipMax(view)) }
        val content = drawn.sum() + gap
        if (content <= view) return assertEquals("$where: names cut short in a row that isn't cut", pair, drawn)
        for ((near, far) in listOf(drawn[0] to drawn[1], drawn[1] to drawn[0])) {
            if (near > view) {
                assertTrue("$where: $view of $near", view >= cut && near - view >= cut)
            } else {
                val shows = view - near - gap
                assertTrue("$where: $shows of $far", shows >= cut && far - shows >= cut)
            }
        }
    }

    @Test
    fun `nothing in the header takes settings' or Retry's room`() {
        for (chat in listOf(false, true)) everyHeader(chat) {
            val (first, other) = it.split
            assertTrue("${it.where}: $first and $other in ${it.room}", first > 0 && other > 0 && first + other <= it.room)
        }
    }

    @Test
    fun `Replace and Insert are whole or visibly cut`() {
        everyHeader(chat = false) {
            assertLooksCut(it.where, it.result, it.chips, it.split.second, it.gap, it.cut)
        }
    }

    @Test
    fun `on a phone Replace is whole in English and Insert shows some of its name`() {
        for (keyboard in listOf(340, 345, 350, 360)) {
            val header = Header(keyboard, english, chat = false)
            assertEquals(header.where, header.switch.full, header.split.first)
            assertEquals(Constraints.Infinity, header.chips.chipMax(header.split.second))
            assertTrue(header.where, header.split.second >= header.result[0] + header.gap + header.cut)
        }
        val wide = Header(411, english, chat = false)
        assertEquals(wide.switch.full to wide.chips.full, wide.split)
    }

    @Test
    fun `the mode in use is in view and the other one can be tapped`() {
        for (chat in listOf(false, true)) everyHeader(chat) {
            val view = it.split.first
            if (view == it.switch.full) return@everyHeader
            val selected = minOf(it.modes[it.selected], it.switch.chipMax(view), view)
            assertTrue("${it.where}: ${it.dp(selected)} dp of it", it.dp(selected) >= 44.0 - 0.5)
            assertTrue("${it.where}: ${view - selected} px beside it", view - selected - it.gap >= it.cut)
        }
    }

    @Test
    fun `the chat's controls keep their width`() {
        everyHeader(chat = true) {
            assertTrue(it.where, it.split.second >= it.px(it.sizes.aiChatControls))
        }
    }

    @Test
    fun `a name that is cut short is the mode switch's, or loses a quarter at most`() {
        everyHeader(chat = false) {
            val max = it.chips.chipMax(it.split.second)
            assertTrue(it.where, max >= it.result.max() * 3 / 4)
        }
        // Too long for a 360 dp phone beside the chat's controls, so it is cut short.
        val large = Header(360, vietnameseLarge, chat = true)
        assertTrue(large.switch.chipMax(large.split.first) < large.modes[1])
    }

    @Test
    fun `the tool's name takes what it needs of what there is`() {
        val title = AiChips(full = 100, least = 44, edge = 0, cut = 0, alwaysShrinks = true)
        assertEquals(100 to 200, aiHeaderSplit(300, title, result = null, others = 0, floor = 44))
        assertEquals(80 to 0, aiHeaderSplit(80, title, result = null, others = 0, floor = 44))
    }

    @Test
    fun `the ring scrolls to all of a chip, or to its start if it is too wide`() {
        assertEquals(0, aiChipScroll(0, second = 70, max = 30))
        // All the way, so the second chip ends where the view does.
        assertEquals(30, aiChipScroll(1, second = 70, max = 30))
        // Only as far as it starts: the view is narrower than the chip.
        assertEquals(70, aiChipScroll(1, second = 70, max = 90))
    }

    @Test
    fun `a ringed chip that fits is all in view`() {
        everyHeader(chat = false) {
            val view = it.split.second
            val drawn = it.result.map { chip -> minOf(chip, it.chips.chipMax(view)) }
            val max = (drawn.sum() + it.gap - view).coerceAtLeast(0)
            val second = drawn[0] + it.gap
            val starts = listOf(0, second)
            for (index in 0..1) {
                val at = starts[index] - aiChipScroll(index, second, max)
                assertTrue(it.where, at >= 0)
                if (drawn[index] <= view) assertTrue(it.where, at + drawn[index] <= view) else assertEquals(it.where, 0, at)
            }
        }
    }
}
