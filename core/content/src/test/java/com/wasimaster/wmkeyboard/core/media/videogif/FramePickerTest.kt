package com.wasimaster.wmkeyboard.core.media.videogif

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FramePickerTest {

    private val slotUs = 100_000L

    private class Picked(val shown: List<Pair<Int, Int>>, val released: List<Int>, val taken: Int, val any: Boolean)

    /** Adds a frame at each of [times] until the picker is full, as the decoder does, and names each by its place there. */
    private fun pick(times: List<Long>, slots: Int, startUs: Long = 0, toTheEnd: Boolean = true): Picked {
        val shown = ArrayList<Pair<Int, Int>>()
        val released = ArrayList<Int>()
        val picker = FramePicker<Int>(
            startUs, slotUs, slots,
            show = { frame, turns ->
                assertFalse("frame $frame was released before it was shown", frame in released)
                shown += frame to turns
            },
            release = { released += it },
        )
        var taken = 0
        for (time in times) {
            picker.add(taken++, time)
            if (picker.full) break
        }
        val any = picker.finish(toTheEnd)
        assertEquals(shown.sumOf { it.second }, picker.given)
        return Picked(shown, released, taken, any)
    }

    @Test
    fun `a fast video is thinned out evenly`() {
        val picked = pick(List(30) { it * 33_333L }, slots = 10)
        assertEquals(List(10) { 1 + it * 3 to 1 }, picked.shown)
    }

    @Test
    fun `a slow video keeps every frame and its total time`() {
        val picked = pick(List(8) { it * 125_000L }, slots = 10)
        assertEquals(listOf(0 to 1, 1 to 1, 2 to 2, 3 to 1, 4 to 1, 5 to 1, 6 to 2, 7 to 1), picked.shown)
    }

    @Test
    fun `times a little off ten a second still give every frame one turn`() {
        val picked = pick(List(20) { it * slotUs + if (it % 2 == 0) 0 else 1_500 }, slots = 20)
        assertEquals(List(20) { it to 1 }, picked.shown)
    }

    @Test
    fun `a still stretch shows its last change, once, for as long as it lasts`() {
        // A screen recording: three quick frames, then nothing for three seconds.
        val picked = pick(listOf(0, 30_000, 60_000, 3_000_000), slots = 40)
        assertEquals(listOf(1 to 1, 2 to 29, 3 to 10), picked.shown)
    }

    @Test
    fun `a part that starts between frames opens on the one on screen`() {
        val picked = pick(listOf(800_000, 990_000, 1_100_000, 1_200_000, 1_300_000), slots = 2, startUs = 1_000_000)
        assertEquals(listOf(1 to 1, 2 to 1), picked.shown)
        // And no more of the video is read than that takes.
        assertEquals(4, picked.taken)
    }

    @Test
    fun `a video whose picture starts late opens on its first frame`() {
        assertEquals(listOf(0 to 7, 1 to 3), pick(listOf(500_000, 700_000), slots = 10).shown)
    }

    @Test
    fun `a video of unknown length ends with its last frame`() {
        val picked = pick(listOf(0, 100_000, 200_000), slots = 100, toTheEnd = false)
        assertEquals(listOf(0 to 1, 1 to 1, 2 to 1), picked.shown)
    }

    @Test
    fun `a video with no frames says so`() {
        val picked = pick(emptyList(), slots = 10)
        assertFalse(picked.any)
        assertEquals(emptyList<Pair<Int, Int>>(), picked.shown)
    }

    @Test
    fun `every turn is filled and every frame released once, whatever the timing`() {
        val random = Random(1652)
        repeat(500) {
            val slots = 1 + random.nextInt(100)
            val startUs = random.nextLong(0, 5_000_000)
            var time = random.nextLong(-100_000, startUs + 1)
            val times = List(1 + random.nextInt(200)) { time.also { time += random.nextLong(1, 400_000) } }
            val picked = pick(times, slots, startUs)
            assertTrue(picked.any)
            assertEquals(slots, picked.shown.sumOf { it.second })
            assertEquals((0 until picked.taken).toList(), picked.released)
            assertEquals(picked.shown.map { it.first }.distinct().sorted(), picked.shown.map { it.first })
        }
    }
}
