package com.wasimaster.wmkeyboard.core.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The split gap's one choice, out of the two switches it is stored as. */
class SplitGapTest {
    @Test
    fun `a gap set before there was a choice stays as it was`() {
        assertEquals(SplitGap.SEE_THROUGH, SplitGap.of(seeThrough = true, overApp = null))
        assertEquals(SplitGap.SOLID, SplitGap.of(seeThrough = false, overApp = null))
    }

    @Test
    fun `a gap nobody set is left to the default`() {
        assertNull(SplitGap.of(seeThrough = null, overApp = null))
    }

    @Test
    fun `only a see-through board lies over the app`() {
        assertEquals(SplitGap.OVER_APP, SplitGap.of(seeThrough = true, overApp = true))
        assertEquals(SplitGap.SOLID, SplitGap.of(seeThrough = false, overApp = true))
    }
}
