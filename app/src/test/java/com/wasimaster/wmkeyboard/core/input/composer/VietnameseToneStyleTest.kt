package com.wasimaster.wmkeyboard.core.input.composer

import com.wasimaster.wmkeyboard.core.text.VietnameseTones
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The two ways Vietnamese writes the tone of an open oa, oe or uy: hoà and
 * hòa. Typed on both boards, gone back into, and taken apart by backspace.
 */
class VietnameseToneStyleTest {

    @After
    fun tearDown() {
        VietnameseConfig.oldToneStyle = false
        VietnameseConfig.resumedToneStyle = null
        VietnameseConfig.strictTones = false
    }

    /** Keys on Telex, keys on VNI, the new spelling, the old one. */
    private val differing = listOf(
        listOf("hoaf", "hoa2", "hoà", "hòa"),
        listOf("khoer", "khoe3", "khoẻ", "khỏe"),
        listOf("thuys", "thuy1", "thuý", "thúy"),
        listOf("nguyj", "nguy5", "nguỵ", "ngụy"),
        listOf("uyr", "uy3", "uỷ", "ủy"),
        listOf("ddoas", "d9oa1", "đoá", "đóa"),
        listOf("Hoaf", "Hoa2", "Hoà", "Hòa"),
        listOf("HOAF", "HOA2", "HOÀ", "HÒA"),
        // The tone key may come before the last vowel.
        listOf("hofa", "ho2a", "hoà", "hòa"),
    )

    /** Written alike in both styles, with their Telex keys. */
    private val shared = listOf(
        "hoanf" to "hoàn", "hoacwj" to "hoặc", "ngoaif" to "ngoài", "thuowr" to "thuở", "quys" to "quý",
        "quaf" to "quà", "khuyur" to "khuỷu", "gias" to "giá", "giuwx" to "giữ", "mias" to "mía", "cuar" to "của",
        "muaf" to "mùa", "ddaoj" to "đạo", "huyeenf" to "huyền", "quyeets" to "quyết", "toans" to "toán",
        "xoong" to "xoong", "hoaif" to "hoài", "loeos" to "loéo",
    )

    @Test
    fun `an open oa oe or uy takes its tone where the style says`() {
        for (old in listOf(false, true)) {
            VietnameseConfig.oldToneStyle = old
            for ((telex, vni, new, oldStyle) in differing) {
                val expected = if (old) oldStyle else new
                assertEquals(telex, expected, VietnameseTelexComposer.composeBuffer(telex))
                assertEquals(vni, expected, VietnameseVniComposer.composeBuffer(vni))
            }
        }
    }

    @Test
    fun `nothing else is written differently`() {
        for ((keys, _) in shared) {
            VietnameseConfig.oldToneStyle = false
            val new = VietnameseTelexComposer.composeBuffer(keys)
            VietnameseConfig.oldToneStyle = true
            assertEquals(keys, new, VietnameseTelexComposer.composeBuffer(keys))
        }
        VietnameseConfig.oldToneStyle = true
        assertEquals("ngoài", VietnameseTelexComposer.composeBuffer("ngoaif"))
        assertEquals("quý", VietnameseTelexComposer.composeBuffer("quys"))
        assertEquals("huyền", VietnameseTelexComposer.composeBuffer("huyeenf"))
    }

    @Test
    fun `the tone moves as the word closes and opens again`() {
        VietnameseConfig.oldToneStyle = true
        assertEquals("hòa", VietnameseTelexComposer.composeBuffer("hoaf"))
        assertEquals("hoàn", VietnameseTelexComposer.composeBuffer("hoafn"))
        // One backspace takes the n, and the tone goes back to the o.
        for ((composer, buffer) in listOf(VietnameseTelexComposer to "hoanf", VietnameseVniComposer to "hoan2")) {
            assertEquals("hòa", composer.composeBuffer(composer.backspaceBuffer(buffer)))
            // The next takes the a, and the tone stays with the o.
            assertEquals(
                "hò",
                composer.composeBuffer(composer.backspaceBuffer(composer.backspaceBuffer(buffer))),
            )
        }
        VietnameseConfig.oldToneStyle = false
        assertEquals(
            "hoà",
            VietnameseTelexComposer.composeBuffer(VietnameseTelexComposer.backspaceBuffer("hoanf")),
        )
    }

    @Test
    fun `the old style holds with only real syllables toned`() {
        VietnameseConfig.oldToneStyle = true
        VietnameseConfig.strictTones = true
        assertEquals("hòa", VietnameseTelexComposer.composeBuffer("hoaf"))
        assertEquals("thủy", VietnameseVniComposer.composeBuffer("thuy3"))
        assertEquals("foas", VietnameseTelexComposer.composeBuffer("foas"))
    }

    @Test
    fun `a word is gone back into in the style it is written in`() {
        for (old in listOf(false, true)) {
            VietnameseConfig.oldToneStyle = old
            for ((_, _, new, oldStyle) in differing) {
                for (word in listOf(new, oldStyle)) {
                    for (composer in listOf(VietnameseTelexComposer, VietnameseVniComposer)) {
                        val keys = composer.resumeBuffer(word)
                        assertTrue("no keys for $word", keys != null)
                        // What the service does with the word it resumed.
                        VietnameseConfig.resumedToneStyle = VietnameseTones.isOldStyle(word)
                        assertEquals(word, composer.composeBuffer(keys!!))
                        VietnameseConfig.resumedToneStyle = null
                    }
                }
            }
        }
    }

    @Test
    fun `a resumed word keeps its style while it is edited`() {
        VietnameseConfig.oldToneStyle = false
        val keys = VietnameseTelexComposer.resumeBuffer("hòa")!!
        VietnameseConfig.resumedToneStyle = VietnameseTones.isOldStyle("hòa")
        assertEquals("hỏa", VietnameseTelexComposer.composeBuffer(keys + "r"))
        assertEquals("hoàn", VietnameseTelexComposer.composeBuffer(keys + "n"))
        assertEquals("hò", VietnameseTelexComposer.composeBuffer(VietnameseTelexComposer.backspaceBuffer(keys)))
        VietnameseConfig.resumedToneStyle = null
        assertEquals("hoà", VietnameseTelexComposer.composeBuffer("hoaf"))
    }

    @Test
    fun `a word no style writes is still not gone back into`() {
        for (old in listOf(false, true)) {
            VietnameseConfig.oldToneStyle = old
            // A tone on the wrong vowel of a rhyme the styles agree on.
            for (word in listOf("hòan", "ngòai", "qúy", "muà")) {
                assertNull(word, VietnameseTelexComposer.resumeBuffer(word))
                assertNull(word, VietnameseVniComposer.resumeBuffer(word))
            }
        }
    }

    @Test
    fun `text is moved from one style to the other and back`() {
        for ((_, _, new, old) in differing) {
            assertEquals(old, VietnameseTones.place(new, old = true))
            assertEquals(new, VietnameseTones.place(old, old = false))
            assertEquals(new, VietnameseTones.place(new, old = false))
            assertEquals(old, VietnameseTones.other(new))
            assertEquals(new, VietnameseTones.other(old))
        }
        assertEquals("hòa bình, khỏe mạnh", VietnameseTones.place("hoà bình, khoẻ mạnh", old = true))
        for ((_, word) in shared) {
            assertSame(word, VietnameseTones.place(word, old = true))
            assertNull(word, VietnameseTones.other(word))
        }
        // No Vietnamese syllable: a name, a wrong onset, a stray tone.
        for (word in listOf("Zoé", "kòa", "qúy", "ghòa", "hoa", "thuy", "òá", "", "à", "Noël")) {
            assertNull(word, VietnameseTones.other(word))
            assertSame(word, VietnameseTones.place(word, old = true))
            assertSame(word, VietnameseTones.place(word, old = false))
        }
    }

    @Test
    fun `every spelling in the table is one the composer writes`() {
        for (old in listOf(false, true)) {
            VietnameseConfig.oldToneStyle = old
            for ((new, oldStyle) in VietnameseTones.PAIRS) {
                val word = if (old) oldStyle else new
                val keys = VietnameseTelexComposer.resumeBuffer(word)
                assertEquals(word, keys?.let(VietnameseTelexComposer::composeBuffer))
            }
        }
    }
}
