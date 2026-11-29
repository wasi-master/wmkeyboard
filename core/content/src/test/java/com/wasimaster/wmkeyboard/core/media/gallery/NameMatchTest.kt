package com.wasimaster.wmkeyboard.core.media.gallery

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** How the gallery's searches match a name, and what they let SQLite leave out first (#1638). */
class NameMatchTest {

    private fun matches(query: String, name: String) = NameMatch(query).matches(name)

    @Test
    fun `every word has to be in the name, in any order and either case`() {
        assertTrue(matches("trip 2023", "2023-05_TRIP.jpg"))
        assertTrue(matches("IMG_1", "img_1234.JPG"))
        assertTrue(matches(" beach  ", "Beach.png"))
        assertFalse(matches("trip 2024", "2023-05_TRIP.jpg"))
    }

    @Test
    fun `words are told apart by any script's space`() {
        assertTrue(matches("旅行　海", "海と旅行.jpg"))
    }

    @Test
    fun `a blank query looks for nothing`() {
        assertTrue(NameMatch("").isEmpty)
        assertTrue(NameMatch(" 　\n").isEmpty)
        assertEquals(emptyList<String>(), NameMatch("  ").likePatterns)
    }

    @Test
    fun `case is ignored outside ASCII too`() {
        assertTrue(matches("москва", "МОСКВА.jpg"))
        assertTrue(matches("МОСКВА", "Москва 2023.jpg"))
        assertTrue(matches("ÜBER", "über.png"))
        assertTrue(matches("ΟΔΟΣ", "οδος.jpg"))
        assertTrue(matches("οδος", "ΟΔΟΣ.jpg"))
        assertTrue(matches("οδοσ", "Οδός.jpg".replace('ό', 'ο')))
    }

    @Test
    fun `the four letters i are one, whatever the language`() {
        for (query in listOf("istanbul", "ISTANBUL", "İstanbul", "ıstanbul")) {
            for (name in listOf("istanbul.jpg", "ISTANBUL.jpg", "İstanbul.jpg", "ıstanbul.jpg")) {
                assertTrue("$query in $name", matches(query, name))
            }
        }
    }

    @Test
    fun `a letter matches itself however it is stored`() {
        // é as one letter, and as an e and an accent, as a Mac writes it.
        assertTrue(matches("café", "Café.jpg"))
        assertTrue(matches("café", "Café.jpg"))
        // Bengali য় and ড় as one letter, and as a letter and a nukta.
        assertTrue(matches("য়", "য়.jpg"))
        assertTrue(matches("য়", "য়.jpg"))
        assertTrue(matches("গাড়ি", "গাড়ি.jpg"))
        // Hangul syllables, and the jamo they are made of.
        assertTrue(matches("한국", "한국.jpg"))
    }

    @Test
    fun `an accent is part of its letter`() {
        assertFalse(matches("cafe", "Café.jpg"))
    }

    @Test
    fun `the wildcards and the escape stand for themselves in a pattern`() {
        assertEquals(listOf("%100\\%%"), NameMatch("100%").likePatterns)
        assertEquals(listOf("%a\\_b%"), NameMatch("a_b").likePatterns)
        assertEquals(listOf("%a\\\\b%"), NameMatch("a\\b").likePatterns)
        assertTrue(matches("100%", "100%.jpg"))
        assertFalse(matches("100%", "1000.jpg"))
        assertFalse(matches("a_b", "acb.jpg"))
    }

    @Test
    fun `a pattern leaves open what SQLite would compare differently`() {
        // i, k and s are also what İ, the kelvin sign and ſ fold to.
        assertEquals(listOf("%mg\\_20%"), NameMatch("IMG_20").likePatterns)
        assertEquals(listOf("%m%ller\\_1%"), NameMatch("Müller_1").likePatterns)
        assertEquals(listOf("%2023%"), NameMatch("москва 2023").likePatterns)
        assertEquals(emptyList<String>(), NameMatch("москва").likePatterns)
        assertEquals(emptyList<String>(), NameMatch("সি").likePatterns)
    }

    @Test
    fun `only the listed ASCII characters are folded to from outside ASCII`() {
        val from = (0x80..Character.MAX_CODE_POINT)
            .filter { Character.isDefined(it) && it !in 0xD800..0xDFFF }
            .flatMap { NameMatch.fold(String(Character.toChars(it))).toList() }
            .filter { it.code < 0x80 }
            .toSet()
        assertEquals(from.sorted().joinToString(""), NameMatch.ALSO_FOLDED_TO.toList().sorted().joinToString(""))
    }

    @Test
    fun `a name that matches passes every pattern`() {
        val names = listOf(
            "IMG_1234.jpg", "img-1234.JPG", "100% \\ done_.png", "İstanbul ſki.jpg", "ISTANBUL SKI.jpg",
            "Kelvin_5.jpg", "Café_2.jpg", "Café_2.jpg", "Москва_2023.jpg", "a;b`c.jpg",
            "গাড়ি_7.jpg", "",
        )
        val queries = listOf(
            "img", "IMG_1", "100%", "\\", "_", "istanbul ski", "kelvin_5", "café_2", "café", "МОСКВА 2023",
            "a;b", "b`c", "গাড়ি_7", ".JPG", "%",
        )
        var matched = 0
        for (query in queries) {
            val match = NameMatch(query)
            for (name in names) {
                if (!match.matches(name)) continue
                matched++
                for (pattern in match.likePatterns) assertTrue("$name LIKE $pattern", like(pattern, name))
            }
        }
        assertTrue("$matched names matched", matched >= queries.size)
    }

    @Test
    fun `the patterns join a query as arguments, after its own`() {
        val (where, args) = NameMatch("a_b 50%").narrowed("(bucket_id=?)" to arrayOf("7"), "_display_name")
        assertEquals("(bucket_id=?) AND (_display_name LIKE ? ESCAPE '\\') AND (_display_name LIKE ? ESCAPE '\\')", where)
        assertArrayEquals(arrayOf("7", "%a\\_b%", "%50\\%%"), args)
        val (plain, none) = NameMatch("москва").narrowed("(1)" to emptyArray(), "_display_name")
        assertEquals("(1)", plain)
        assertEquals(0, none.size)
    }

    /** SQLite's LIKE with this escape: `%` any run, `_` any character, and case ignored for ASCII letters. */
    private fun like(pattern: String, text: String): Boolean {
        val regex = StringBuilder()
        var i = 0
        while (i < pattern.length) {
            val c = pattern[i]
            when {
                c == NameMatch.LIKE_ESCAPE -> regex.append(Regex.escape(pattern[++i].toString()))
                c == '%' -> regex.append("[\\s\\S]*")
                c == '_' -> regex.append("[\\s\\S]")
                else -> regex.append(Regex.escape(c.toString()))
            }
            i++
        }
        return Regex(regex.toString(), RegexOption.IGNORE_CASE).matches(text)
    }
}
