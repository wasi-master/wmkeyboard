package com.wasimaster.wmkeyboard.core.regex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleasableRegexTest {

    private var compiled = 0
    private val digits by releasable {
        compiled++
        Regex("\\d+")
    }

    @Test
    fun `compiled once on first use, and again after a release`() {
        assertEquals(0, compiled)
        val first = digits
        assertSame(first, digits)
        assertEquals(1, compiled)

        ReleasableRegex.releaseAll()
        // One held by a match under way still works.
        assertTrue(first.matches("12"))
        assertNotSame(first, digits)
        assertEquals("12", digits.find("a12b")?.value)
        assertEquals(2, compiled)
    }
}
