package com.wasimaster.wmkeyboard.app

import com.wasimaster.wmkeyboard.core.layout.Key
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/** Swap them, on two keys picked with Select several. */
class SwapKeysTest {

    private val rows = listOf(
        listOf(Key("q"), Key("w"), Key("e")),
        listOf(Key("shift", width = 1.5f), Key("z", longPress = listOf("1"))),
    )

    @Test
    fun `two keys of one row go whole`() {
        val bottom = swapKeysIn(rows, KeyRef(1, 0), KeyRef(1, 1))[1]
        assertEquals(listOf(Key("z", longPress = listOf("1")), Key("shift", width = 1.5f)), bottom)
    }

    @Test
    fun `between rows the width stays with the place`() {
        val swapped = swapKeysIn(rows, KeyRef(0, 1), KeyRef(1, 0))
        assertEquals(listOf("q", "shift", "e"), swapped[0].map { it.label })
        assertEquals(1f, swapped[0][1].width)
        assertEquals("w", swapped[1][0].label)
        assertEquals(1.5f, swapped[1][0].width)
    }

    @Test
    fun `a place that is gone swaps nothing`() {
        assertSame(rows, swapKeysIn(rows, KeyRef(0, 1), KeyRef(4, 0)))
    }
}
