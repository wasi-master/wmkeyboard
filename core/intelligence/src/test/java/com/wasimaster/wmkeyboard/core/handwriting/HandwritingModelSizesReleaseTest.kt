package com.wasimaster.wmkeyboard.core.handwriting

import com.wasimaster.wmkeyboard.core.util.StartedActivities
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** ML Kit's pack lists go with the idle release; the size worked out from them for a tag does not. */
class HandwritingModelSizesReleaseTest {

    // The lists come from the ML Kit library's assets, which a JVM test has not got, so they are put in place by hand.
    private fun field(name: String) =
        HandwritingModelSizes::class.java.getDeclaredField(name).apply { isAccessible = true }

    @Suppress("UNCHECKED_CAST")
    private val sizes = field("cache").get(HandwritingModelSizes) as MutableMap<String, Long>

    private fun fill() {
        field("manifestCache").set(HandwritingModelSizes, mapOf("pack" to InkPack("pack", "https://example.com/pack", 1, 2, "00")))
        field("mappingCache").set(HandwritingModelSizes, mapOf(TAG to setOf("pack")))
    }

    @After
    fun reset() {
        StartedActivities.releaseIfNoneStarted()
        sizes.remove(TAG)
    }

    @Test
    fun `the lists go each time nothing needs them, and a known size stays`() {
        sizes[TAG] = 2
        repeat(2) {
            fill()
            assertNotNull(field("manifestCache").get(HandwritingModelSizes))
            StartedActivities.releaseIfNoneStarted()
            assertNull(field("manifestCache").get(HandwritingModelSizes))
            assertNull(field("mappingCache").get(HandwritingModelSizes))
            assertEquals(2L, sizes[TAG])
        }
    }

    private companion object {
        const val TAG = "xx-test"
    }
}
