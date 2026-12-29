package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.settings.ShakeSensitivity
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos

/**
 * Issue #2024: what counts as a shake and what is only a bump. Readings come
 * every 20 ms, as they do on a phone, and z is up.
 */
class ShakeReadingTest {

    private val step = 20L
    private val earth = 9.81f

    /** The shakes in [forMs] of readings, with [pushG] the force besides gravity at each moment. */
    private fun shakes(
        sensitivity: ShakeSensitivity = ShakeSensitivity.MEDIUM,
        forMs: Long = 3_000L,
        stepMs: Long = step,
        pushG: (Long) -> Triple<Float, Float, Float>,
    ): Int {
        val reading = ShakeReading(cooldownMs = 1_500L)
        reading.sensitivity = sensitivity
        var count = 0
        // Half a second of holding still first, as before any shake.
        for (t in 0L until 500L + forMs step stepMs) {
            val (x, y, z) = if (t < 500L) Triple(0f, 0f, 0f) else pushG(t - 500L)
            if (reading.add(x * earth, y * earth, (z + 1f) * earth, t)) count++
        }
        return count
    }

    /** A shake [hz] times a second, [peakG] hard, for [times] there-and-backs, along x. */
    private fun shake(hz: Float, peakG: Float, times: Float): (Long) -> Triple<Float, Float, Float> = { t ->
        val turns = hz * t / 1_000f
        val push = if (turns > times) 0f else peakG * cos(2 * PI * turns).toFloat()
        Triple(push, 0f, 0f)
    }

    @Test
    fun `a phone put down on a desk is no shake, however hard`() {
        for (sensitivity in ShakeSensitivity.entries) {
            for (hard in listOf(3f, 6f, 12f)) {
                // One knock that lasts three readings, then two bounces.
                val knock = shakes(sensitivity) { t ->
                    val z = when (t) {
                        0L, 20L, 40L -> hard
                        160L, 180L -> hard * 0.6f
                        300L -> hard * 0.4f
                        else -> 0f
                    }
                    Triple(0f, 0f, z)
                }
                assertEquals("$sensitivity at $hard g", 0, knock)
            }
        }
    }

    @Test
    fun `the ringing after a knock is no shake`() {
        val ringing = shakes(ShakeSensitivity.HIGH) { t ->
            val left = 6f - t / 15f
            Triple(0f, 0f, if (left <= 0f) 0f else if (t / step % 2 == 0L) left else -left)
        }
        assertEquals(0, ringing)
    }

    @Test
    fun `one end of the phone landing after the other is no shake`() {
        val landing = shakes(ShakeSensitivity.HIGH) { t ->
            when (t) {
                0L -> Triple(0f, 1f, 5f)
                100L -> Triple(0f, -2f, 5f)
                else -> Triple(0f, 0f, 0f)
            }
        }
        assertEquals(0, landing)
    }

    @Test
    fun `a firm there and back is one shake`() {
        for (hz in listOf(2f, 3f, 4f, 6f)) {
            assertEquals("$hz a second", 1, shakes(pushG = shake(hz, peakG = 3.5f, times = 1.2f)))
        }
    }

    @Test
    fun `a long shake runs once until the phone has had time to settle`() {
        assertEquals(1, shakes(forMs = 1_200L, pushG = shake(4f, peakG = 3.5f, times = 4f)))
        assertEquals(2, shakes(forMs = 2_400L, pushG = shake(4f, peakG = 3.5f, times = 9f)))
    }

    @Test
    fun `a shake up and down counts like one sideways`() {
        val sideways = shake(4f, peakG = 2.6f, times = 2f)
        assertEquals(1, shakes(pushG = sideways))
        assertEquals(1, shakes { t -> sideways(t).let { (x, _, _) -> Triple(0f, 0f, x) } })
    }

    @Test
    fun `sensitivity says how hard`() {
        val light = shake(4f, peakG = 1.9f, times = 3f)
        assertEquals(1, shakes(ShakeSensitivity.HIGH, pushG = light))
        assertEquals(0, shakes(ShakeSensitivity.MEDIUM, pushG = light))
        val firm = shake(4f, peakG = 3f, times = 3f)
        assertEquals(1, shakes(ShakeSensitivity.MEDIUM, pushG = firm))
        assertEquals(0, shakes(ShakeSensitivity.LOW, pushG = firm))
        val hard = shake(4f, peakG = 4.5f, times = 3f)
        assertEquals(1, shakes(ShakeSensitivity.LOW, pushG = hard))
    }

    @Test
    fun `turning the phone over or shaking it slowly is no shake`() {
        for (sensitivity in ShakeSensitivity.entries) {
            assertEquals(0, shakes(sensitivity) { t -> if (t < 400L) Triple(0f, 0f, 0f) else Triple(0f, 1f, -1f) })
            assertEquals(0, shakes(sensitivity, pushG = shake(1f, peakG = 0.8f, times = 3f)))
        }
    }
}
