package com.wasimaster.wmkeyboard.core.input.composer

import com.wasimaster.wmkeyboard.core.layout.LayoutFile
import com.wasimaster.wmkeyboard.core.layout.LayoutLayer
import com.wasimaster.wmkeyboard.core.layout.compile
import com.wasimaster.wmkeyboard.ime.DoublePinyinSwipes
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The codes a Double Pinyin swipe can spell ([DoublePinyinGlide]), and what they are tied to ([DoublePinyinSwipes]). */
class DoublePinyinGlideTest {

    private val syllables = setOf("ni", "hao", "xi", "an", "xian", "ming", "zhong", "guo")
    private val xiaohe = DoublePinyin.tableFor(DoublePinyinScheme.XIAOHE)!!
    private val microsoft = DoublePinyin.tableFor(DoublePinyinScheme.MICROSOFT)!!

    private val dict = ConversionDictionary.parse(
        sequenceOf(
            "nihao\t你好\t990",
            "nihao\t拟好\t120",
            "xian\t西安\t700",
            "xian\t现\t800",
            "ming\t明\t900",
            "zhongguo\t中国\t950",
            "hao\t好吗\t10",
        ),
    )

    private val compact = DoublePinyinSwipes.Plan(DoublePinyinScheme.XIAOHE, "", CompactPinyin.GROUPS)

    @Before
    fun setUp() {
        PinyinSyllables.valid = syllables
        CjkDictionaries.pinyin = dict
    }

    @After
    fun tearDown() {
        PinyinSyllables.valid = emptySet()
        CjkDictionaries.pinyin = ConversionDictionary.EMPTY
        CjkConfig.customDoublePinyin = ""
    }

    private fun spell(table: DoublePinyin.Table, keyOf: (Char) -> Char? = { it }): Map<String, Int> =
        DoublePinyinGlide.spellings(dict, syllables, table, keyOf).toMap()

    @Test
    fun `a word is two keys for each of its characters`() {
        val codes = spell(xiaohe)
        // Xiaohe: ao is c, zh is v, ong is s and uo is o. The commonest word counts.
        assertEquals(990, codes["nihc"])
        assertEquals(950, codes["vsgo"])
        // One reading is 西安's two syllables and 现's one. A syllable with no
        // initial is its vowel and its final's key, so an is aj. ian is m.
        assertEquals(700, codes["xiaj"])
        assertEquals(800, codes["xm"])
        // No full pinyin, no initials, and no code for a reading its word's length does not fit.
        assertTrue(listOf("nihao", "nh", "zg", "hc").none { it in codes })
        assertTrue(codes.keys.all { it.length % 2 == 0 })
    }

    @Test
    fun `one scheme's codes are not another's`() {
        val codes = spell(microsoft)
        // Microsoft: ao is k, and zhong is the same two keys as in Xiaohe.
        assertEquals(990, codes["nihk"])
        assertEquals(950, codes["vsgo"])
        assertNull(codes["nihc"])
    }

    @Test
    fun `a code the board cannot draw is left out`() {
        // ing is k in Xiaohe and y in Microsoft. A custom scheme may put it
        // on the semicolon, as some do, and that is no letter key.
        assertEquals(900, spell(xiaohe)["mk"])
        assertEquals(900, spell(microsoft)["my"])
        val semicolon = microsoft.copy(finals = microsoft.finals - 'y' + (';' to listOf("ing")))
        assertTrue(spell(semicolon).keys.none { it.startsWith("m") })
        assertTrue(spell(xiaohe) { if (it == 'v') null else it }.keys.none { 'v' in it })
    }

    @Test
    fun `a board with shared keys names each by its first letter`() {
        val codes = spell(xiaohe, compact::keyOf)
        // n is on bn, i on ui, h on gh and c on cv.
        assertEquals(990, codes["bugc"])
        // v is on cv, s on as, g on gh and o on op.
        assertEquals(950, codes["cago"])
        // m has its own key, and k is on jk.
        assertEquals(900, codes["mj"])
    }

    @Test
    fun `a swipe adds what taps on the same keys would`() {
        assertEquals(CompactPinyin.taps("nihc"), compact.presses("bugc"))
        assertEquals(CompactPinyin.taps("mk"), compact.presses("mj"))
        val qwerty = DoublePinyinSwipes.Plan(DoublePinyinScheme.XIAOHE, "", emptyList())
        assertEquals("nihc", qwerty.presses("nihc"))
        assertEquals('v', qwerty.keyOf('v'))
    }

    @Test
    fun `the shipped 14-key board has the composer's keys`() {
        val file = File("src/main/assets/layouts/zh_pinyin_14key.wmlayout.json")
        val letters = LayoutFile.decode(file.readText())!!.layout.compile(LayoutLayer.LETTERS)
        assertEquals(CompactPinyin.GROUPS.toSet(), DoublePinyinSwipes.groupsOf(letters).toSet())
    }

    @Test
    fun `a swipe only follows whole syllables`() {
        assertTrue(DoublePinyinGlide.endsWhole(""))
        assertFalse(DoublePinyinGlide.endsWhole("n"))
        assertTrue(DoublePinyinGlide.endsWhole("ni"))
        // An apostrophe is no key of a pair.
        assertTrue(DoublePinyinGlide.endsWhole("n'i"))
        assertFalse(DoublePinyinGlide.endsWhole("ni'h"))
        assertTrue(DoublePinyinGlide.endsWhole(CompactPinyin.taps("nihc")))
    }

    @Test
    fun `codes are read only with what they were built from`() {
        val swipes = DoublePinyinSwipes.build(compact, dict, syllables, xiaohe)
        assertTrue(swipes.fits(compact))
        assertFalse(swipes.fits(compact.copy(scheme = DoublePinyinScheme.MICROSOFT)))
        assertFalse(swipes.fits(compact.copy(groups = emptyList())))

        PinyinSyllables.valid = syllables + "wo"
        assertFalse(swipes.fits(compact))
        PinyinSyllables.valid = syllables
        assertTrue(swipes.fits(compact))

        CjkDictionaries.pinyin = ConversionDictionary.parse(sequenceOf("hao\t好\t990"))
        assertFalse(swipes.fits(compact))
    }
}
