package com.wasimaster.wmkeyboard.core.input.mozc

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** "Neural conversion"'s answers: when rankings see them, and which are let through. */
class MozcNeuralTest {

    @After
    fun unplug() {
        MozcNeural.converter = null
    }

    @Test
    fun `an answer is hidden until it is published, and then kept`() {
        val asked = CountDownLatch(1)
        var prompt: Pair<String, String>? = null
        MozcNeural.converter = MozcNeural.Converter { left, katakana ->
            prompt = left to katakana
            asked.countDown()
            "今日は晴れ"
        }
        val stamp = MozcNeural.stamp

        assertNull(MozcNeural.conversion("明日は雨。", "きょうははれ"))
        assertTrue(asked.await(5, TimeUnit.SECONDS))
        assertEquals("明日は雨。" to "キョウハハレ", prompt)

        // It may have arrived by now, but a ranking still sees none of it.
        assertNull(MozcNeural.conversion("明日は雨。", "きょうははれ"))
        assertEquals(stamp, MozcNeural.stamp)

        assertTrue(published())
        assertEquals(stamp + 1, MozcNeural.stamp)
        assertEquals("今日は晴れ", MozcNeural.conversion("明日は雨。", "きょうははれ"))
    }

    @Test
    fun `taking the model away forgets its answers`() {
        MozcNeural.converter = MozcNeural.Converter { _, _ -> "学校へ行く" }
        MozcNeural.conversion("", "がっこうへいく")
        assertTrue(published())
        assertEquals("学校へ行く", MozcNeural.conversion("", "がっこうへいく"))

        MozcNeural.converter = null
        assertNull(MozcNeural.conversion("", "がっこうへいく"))
        MozcNeural.converter = MozcNeural.Converter { _, _ -> null }
        assertNull(MozcNeural.conversion("", "がっこうへいく"))
    }

    @Test
    fun `a reading still waiting when the model is taken away never reaches it`() {
        val started = CountDownLatch(1)
        val letGo = CountDownLatch(1)
        val asked = CopyOnWriteArrayList<String>()
        MozcNeural.converter = MozcNeural.Converter { _, katakana ->
            asked += katakana
            started.countDown()
            letGo.await(5, TimeUnit.SECONDS)
            "雪が降る"
        }
        // Readings no other test asks for: the worker may still be ending theirs.
        MozcNeural.conversion("", "ゆきがふる")
        assertTrue(started.await(5, TimeUnit.SECONDS))
        MozcNeural.conversion("", "かぜがつよい")

        MozcNeural.converter = null
        letGo.countDown()

        // One worker, in order: once this answer is in, the two before it are settled.
        MozcNeural.converter = MozcNeural.Converter { _, _ -> "明日は雨" }
        MozcNeural.conversion("", "あしたはあめ")
        assertTrue(published())
        assertEquals("明日は雨", MozcNeural.conversion("", "あしたはあめ"))
        assertEquals(listOf("ユキガフル"), asked)
    }

    @Test
    fun `a short reading is left to Mozc`() {
        var asked = false
        MozcNeural.converter = MozcNeural.Converter { _, _ ->
            asked = true
            "愛"
        }
        assertNull(MozcNeural.conversion("", "あい"))
        Thread.sleep(50)
        assertFalse(asked)
        assertFalse(MozcNeural.publish())
    }

    @Test
    fun `only a text that can spell the reading is plausible`() {
        assertTrue(MozcNeural.plausible("今日は晴れ", "きょうははれ"))
        assertTrue(MozcNeural.plausible("カレーを食べる", "かれーをたべる"))
        // Kana the reading does not have, or has in another order.
        assertFalse(MozcNeural.plausible("今日も晴れ", "きょうははれ"))
        assertFalse(MozcNeural.plausible("るはれ", "はれる"))
        assertFalse(MozcNeural.plausible("today", "きょうははれ"))
        assertFalse(MozcNeural.plausible("", "きょうははれ"))
        assertFalse(MozcNeural.plausible("晴".repeat(20), "きょうははれ"))
    }

    /** Publishes once the worker's answer is in, as the keyboard does when [MozcNeural.landed] fires. */
    private fun published(): Boolean {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (System.nanoTime() < deadline) {
            if (MozcNeural.publish()) return true
            Thread.sleep(5)
        }
        return false
    }
}
