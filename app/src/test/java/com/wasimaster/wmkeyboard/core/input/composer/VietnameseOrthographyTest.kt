package com.wasimaster.wmkeyboard.core.input.composer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Which letters go together in a Vietnamese syllable. Every word here that
 * must pass is in a Vietnamese dictionary or in everyday use; the tables were
 * checked against each syllable of the downloadable word list, and these are
 * the ones a rule came closest to losing.
 */
class VietnameseOrthographyTest {

    private fun passes(vararg words: String) {
        for (w in words) assertTrue(w, VietnameseOrthography.isSyllable(w))
    }

    private fun fails(vararg words: String) {
        for (w in words) assertFalse(w, VietnameseOrthography.isSyllable(w))
    }

    @Test
    fun `each rhyme takes its own codas`() {
        fails(
            "ônh", "cùnh", "đônh", "ếng", "ing", "đing", "ưnh", "ơng", "ôch", "uyng",
            "hoặch", "đượch", "khuyếch", "tiếnh", "chếc", "trơng", "hợc",
        )
        passes(
            "ông", "cùng", "đông", "anh", "ếch", "bệnh", "tình", "ích", "khoanh", "khoảng", "huỳnh",
            "thuyền", "chuyện", "người", "nước", "kẻng", "xẻng", "hoạch", "được", "khuếch", "huênh",
            "tiếng", "việc", "chuyển", "nguyệt", "khuâng", "khuất", "buýt", "huých", "thắng",
        )
    }

    @Test
    fun `rare, southern and loan words keep their rhymes`() {
        // Southern chưn for chân and nhưn for nhân, the interjections, a bite,
        // the sound of water, oái oăm, and the port of Roòn.
        passes("chưn", "nhưn", "ừm", "hừm", "ngoém", "oạp", "ngoạp", "ngoặp", "oăm", "khoằm", "chuền")
        passes("boong", "xoong", "xoẻng", "moóc", "goòng", "roòn", "huyênh")
        passes("týp", "tuýp", "tuyn", "gen", "séc", "kíp", "tíc")
    }

    @Test
    fun `gi and qu swallow the vowel their rhyme starts with`() {
        passes("giếng", "giêng", "giềng", "giếc", "giết", "giền", "quỳnh", "quýnh", "quýt", "quỵt", "quyn")
        // `êng` and `ynh` are rhymes only there.
        fails("tếng", "lêng", "lýnh", "kỳnh")
    }

    @Test
    fun `an unmarked e may be the ê left off, and a toned one is not`() {
        passes("benh", "kenh", "ech", "chenh")
        fails("bénh", "ẹch")
    }

    @Test
    fun `gh and ngh stand before i, e and ê, and g and ng before the rest`() {
        passes("ghi", "ghim", "ghìm", "ghe", "ghẹ", "ghen", "ghét", "ghế", "ghềnh", "ghẹo", "ghiền")
        passes("gà", "gạo", "góp", "gối", "gỡ", "gù", "gửi", "gừng", "gươm", "gấp", "gắn")
        fails("gha", "ghà", "ghõ", "ghù", "ghừng", "ghập", "gẻ", "gẹo", "gế", "gềnh", "ge")
        passes("nghe", "nghĩ", "nghiêng", "nghỉ", "nghề", "nghiệp", "nghêu", "nghẹt", "nghỵ")
        passes("ngà", "ngủ", "người", "nguyên", "ngoẻo", "nguy", "ngoe", "ngươi", "ngừng")
        fails("ngiêng", "nge", "ngề", "ngỉ", "ngiệp", "nghười", "nghà", "nghững", "nghoẻo", "nghơi")
    }

    @Test
    fun `gi with its vowel swallowed is not a misspelled gh`() {
        // gì, giữ gìn, gỉ sét, gin, lô gích or lô gíc, xe gíp.
        passes("gì", "gìn", "gỉ", "gí", "gi", "gin", "gích", "gíc", "gíp")
        // The whole gi is the onset when another vowel follows it.
        passes("gia", "già", "giúp", "giỏi", "giêng", "giết", "giữ", "giường", "giới", "gien", "giễu")
        // ghim and ghìm with their h left out.
        fails("gim", "gìm")
    }

    @Test
    fun `a stop coda still takes only sắc and nặng`() {
        passes("các", "cạc", "bát", "bạt", "lạch", "lách", "giấc")
        fails("càc", "bảt", "lãch", "gìc")
    }

    /**
     * The start of a word is asked a looser question, and the composer asks
     * it at every key: `ônh` is refused whole and is still the way to nothing
     * worse than itself, so what the keys write does not change with the
     * tables above.
     */
    @Test
    fun `what the keys write is left alone`() {
        for (start in listOf("ônh", "cùnh", "ghà", "ngề", "gìm", "hoặch")) {
            assertTrue(start, VietnameseOrthography.isSyllablePrefix(start))
        }
        val was = VietnameseConfig.strictTones
        try {
            for (strict in listOf(false, true)) {
                VietnameseConfig.strictTones = strict
                assertEquals("ônh", VietnameseTelexComposer.composeBuffer("oonh"))
                assertEquals("cùnh", VietnameseTelexComposer.composeBuffer("cufnh"))
                assertEquals("ghế", VietnameseTelexComposer.composeBuffer("ghees"))
                assertEquals("gế", VietnameseTelexComposer.composeBuffer("gees"))
                assertEquals("ngiêng", VietnameseVniComposer.composeBuffer("ngie6ng"))
                // Not a word's beginning either way, but ư stood there before
                // a w that opens a word was asked what follows it (#467).
                assertEquals("wnh", VietnameseTelexComposer.composeBuffer("wnh"))
                assertEquals("ưng", VietnameseTelexComposer.composeBuffer("wng"))
            }
        } finally {
            VietnameseConfig.strictTones = was
        }
    }
}
