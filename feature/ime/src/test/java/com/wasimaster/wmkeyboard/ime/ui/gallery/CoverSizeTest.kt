package com.wasimaster.wmkeyboard.ime.ui.gallery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The part of a thumbnail a cropping cell keeps ([coverSize]). */
class CoverSizeTest {

    @Test fun `a square cell keeps the square middle`() {
        assertEquals(384 to 384, coverSize(512, 384, 270, 270))
        assertEquals(270 to 270, coverSize(270, 600, 271, 271))
        assertEquals(400 to 400, coverSize(400, 400, 270, 270))
    }

    @Test fun `a wide cell keeps a wide strip`() {
        assertEquals(400 to 200, coverSize(400, 600, 300, 150))
        assertEquals(600 to 300, coverSize(900, 300, 300, 150))
    }

    @Test fun `the part is never empty nor larger than the picture`() {
        val sides = listOf(1, 2, 3, 96, 511, 512, 4000)
        for (srcW in sides) for (srcH in sides) for (w in sides) for (h in sides) {
            val (cutW, cutH) = coverSize(srcW, srcH, w, h)
            assertTrue("$srcW x $srcH in $w x $h", cutW in 1..srcW && cutH in 1..srcH)
            assertTrue("one side is whole", cutW == srcW || cutH == srcH)
        }
    }
}
