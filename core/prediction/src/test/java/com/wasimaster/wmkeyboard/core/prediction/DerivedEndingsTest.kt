package com.wasimaster.wmkeyboard.core.prediction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The word-making endings left off before a space, English and German (#679). */
class DerivedEndingsTest {

    private val english = mapOf(
        "happy" to 3_000, "happiness" to 900, "govern" to 400, "government" to 2_500,
        "create" to 1_500, "creation" to 700, "fame" to 500, "famous" to 1_200,
        "beauty" to 900, "beautiful" to 2_000, "big" to 4_000, "biggest" to 800,
        "soft" to 900, "soften" to 100, "real" to 3_000, "realize" to 700,
        "hope" to 2_000, "hopeful" to 300, "hop" to 200, "active" to 900, "act" to 1_500,
        "friend" to 3_000, "kind" to 2_000, "kindness" to 300, "hero" to 600, "heroic" to 120,
        "nation" to 900, "national" to 1_800, "al" to 400,
    )

    private fun join(stem: String, ending: String): String? =
        Inflections.withEnding(stem, ending) { english[it] ?: 0 }

    @Test
    fun `the ending goes on as English spells the two`() {
        assertEquals("happiness", join("happy", "ness"))
        assertEquals("government", join("govern", "ment"))
        assertEquals("creation", join("create", "ion"))
        assertEquals("famous", join("fame", "ous"))
        assertEquals("beautiful", join("beauty", "ful"))
        assertEquals("biggest", join("big", "est"))
        assertEquals("soften", join("soft", "en"))
        assertEquals("realize", join("real", "ize"))
        assertEquals("hopeful", join("hope", "ful"))
        assertEquals("kindness", join("kind", "ness"))
        assertEquals("heroic", join("hero", "ic"))
        assertEquals("national", join("nation", "al"))
    }

    @Test
    fun `nothing joins that the list does not hold`() {
        assertNull(join("hop", "ful"))
        assertNull(join("friend", "ness"))
    }

    @Test
    fun `endings that are words of their own are not taken`() {
        for (word in listOf("able", "less", "or", "ate", "ant", "ice", "ship", "hood", "er")) {
            assertTrue(word, word !in Inflections.JOINED_ENDINGS)
        }
    }

    private val german = mapOf(
        "frei" to 3_000, "freiheit" to 1_200, "zeit" to 5_000, "zeitung" to 1_500,
        "freund" to 2_000, "freundlich" to 800, "möglich" to 3_000, "möglichkeit" to 1_400,
        "haus" to 4_000, "bar" to 900, "hausbar" to 2,
    )

    private fun joinDe(stem: String, ending: String): String? =
        GermanEndings.withEnding(stem, ending) { german[it] ?: 0 }

    @Test
    fun `German endings join onto the word as they stand`() {
        assertEquals("freiheit", joinDe("frei", "heit"))
        assertEquals("zeitung", joinDe("zeit", "ung"))
        assertEquals("freundlich", joinDe("freund", "lich"))
        assertEquals("möglichkeit", joinDe("möglich", "keit"))
    }

    @Test
    fun `German words that look like endings stay words`() {
        assertNull(joinDe("haus", "bar"))
        assertNull(joinDe("haus", "ung"))
    }
}
