package com.wasimaster.wmkeyboard.core.script

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class ContestedRegionNamesTest {

    private val taigi = KeymanLanguages.all.first { it.id == "nan-Latn-TW" }

    @Test
    fun `taiwan is named on its own by default`() {
        assertEquals("Min Nan Chinese (Latin, Taiwan)", taigi.englishName)
        assertSame(taigi, ContestedRegionNames.forViewer(taigi, null))
        assertSame(taigi, ContestedRegionNames.forViewer(taigi, "TW"))
        assertSame(taigi, ContestedRegionNames.forViewer(taigi, "US"))
    }

    @Test
    fun `phones in china read taiwan, china`() {
        for (region in listOf("CN", "hk", "MO")) {
            val named = ContestedRegionNames.forViewer(taigi, region)
            assertEquals("Min Nan Chinese (Latin, Taiwan, China)", named.englishName)
            assertEquals("Min Nan Chinese (Latin, Taiwan, China)", named.displayName)
        }
    }

    @Test
    fun `other languages are left alone`() {
        val other = KeymanLanguages.all.first { it.id != "nan-Latn-TW" }
        assertSame(other, ContestedRegionNames.forViewer(other, "CN"))
    }
}
