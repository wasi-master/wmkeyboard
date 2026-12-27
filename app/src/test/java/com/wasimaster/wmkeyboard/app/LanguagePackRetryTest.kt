package com.wasimaster.wmkeyboard.app

import com.wasimaster.wmkeyboard.app.LanguagePackRetry.Failure
import com.wasimaster.wmkeyboard.app.LanguagePackRetry.Kind
import com.wasimaster.wmkeyboard.app.LanguagePackRetry.after
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LanguagePackRetryTest {

    private fun Failure.heldFor(ms: Long, version: Int = 53, tag: String = "bn") = holdsBack(version, tag, atMs + ms)

    @Test fun eachFailureInARowWaitsLonger() {
        val first = after(null, 53, "bn", Kind.NETWORK, NOW)
        assertTrue(first.heldFor(HOUR - 1))
        assertFalse(first.heldFor(HOUR))
        val second = after(first, 53, "bn", Kind.NETWORK, NOW + HOUR)
        assertTrue(second.heldFor(6 * HOUR - 1))
        assertFalse(second.heldFor(6 * HOUR))
        var later = after(second, 53, "bn", Kind.NETWORK, NOW)
        repeat(5) { later = after(later, 53, "bn", Kind.NETWORK, NOW) }
        assertTrue(later.heldFor(24 * HOUR - 1))
        assertFalse("never for longer than a day", later.heldFor(24 * HOUR))
    }

    @Test fun aRefusalWaitsADayAtOnce() {
        val refused = after(null, 53, "bn", Kind.REFUSED, NOW)
        assertTrue(refused.heldFor(24 * HOUR - 1))
        assertFalse(refused.heldFor(24 * HOUR))
    }

    @Test fun anotherVersionOrLanguageIsTriedAtOnce() {
        val refused = after(null, 53, "bn", Kind.REFUSED, NOW)
        assertFalse(refused.heldFor(1, version = 54))
        assertFalse(refused.heldFor(1, tag = "de"))
        val network = after(null, 53, "bn", Kind.NETWORK, NOW)
        assertEquals("a new count for the new version", 1, after(network, 54, "bn", Kind.NETWORK, NOW).times)
    }

    @Test fun aClockSetBackDoesNotHoldItForLong() {
        assertFalse(after(null, 53, "bn", Kind.REFUSED, NOW).heldFor(-HOUR))
    }

    @Test fun survivesTheProcess() {
        val failure = Failure(53, "zh-rTW", NOW, Kind.REFUSED, 3)
        assertEquals(failure, Failure.decode(failure.encode()))
        assertNull(Failure.decode("nonsense"))
        assertNull(Failure.decode("53|bn|x|NETWORK|1"))
    }

    private companion object {
        const val NOW = 1_790_035_200_000L
        const val HOUR = 60L * 60 * 1000
    }
}
