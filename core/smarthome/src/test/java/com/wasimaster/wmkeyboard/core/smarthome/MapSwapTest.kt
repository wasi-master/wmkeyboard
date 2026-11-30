package com.wasimaster.wmkeyboard.core.smarthome

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

class MapSwapTest {

    @Test
    fun `the map ends up holding exactly what it was given`() {
        val map = ConcurrentHashMap(mapOf("kept" to 1, "gone" to 2))
        map.replaceWith(mapOf("kept" to 3, "new" to 4))
        assertEquals(mapOf("kept" to 3, "new" to 4), map.toMap())
        map.replaceWith(emptyMap())
        assertEquals(emptyMap<String, Int>(), map.toMap())
    }

    @Test
    fun `a key that stays is there for a reader all along`() {
        val map = ConcurrentHashMap(mapOf("kept" to 0))
        val missed = AtomicBoolean()
        val done = AtomicBoolean()
        val reader = thread { while (!done.get()) if (map["kept"] == null) missed.set(true) }
        repeat(SWAPS) { map.replaceWith(mapOf("kept" to it, "other$it" to it)) }
        done.set(true)
        reader.join()
        assertFalse(missed.get())
    }

    private companion object {
        const val SWAPS = 20_000
    }
}
