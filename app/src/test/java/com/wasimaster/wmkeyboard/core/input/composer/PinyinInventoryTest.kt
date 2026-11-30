package com.wasimaster.wmkeyboard.core.input.composer

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test

/** [PinyinSyllables.install]: the syllables and the tables built from them change together, and only when they differ. */
class PinyinInventoryTest {

    private val syllables = setOf("ni", "hao", "xian")

    @Before
    @After
    fun clear() {
        PinyinSyllables.valid = emptySet()
        T9Pinyin.index = emptyMap()
        ZhuyinSyllables.table = emptyMap()
        Jianpin.index = Jianpin.build(emptySet())
    }

    @Test
    fun `the tables are the ones built from the syllables`() {
        PinyinSyllables.install(syllables)
        assertEquals(syllables, PinyinSyllables.valid)
        assertEquals(T9Pinyin.buildIndex(syllables), T9Pinyin.index)
        assertEquals(ZhuyinSyllables.buildTable(syllables), ZhuyinSyllables.table)
        assertNotSame(Jianpin.EMPTY, Jianpin.index)
    }

    @Test
    fun `the same syllables read again keep the set and the tables in use`() {
        PinyinSyllables.install(syllables)
        val set = PinyinSyllables.valid
        val codes = T9Pinyin.index
        PinyinSyllables.install(PinyinSyllables.parse(sequenceOf("ni", "hao", "# a note", "xian")))
        assertSame(set, PinyinSyllables.valid)
        assertSame(codes, T9Pinyin.index)
    }

    @Test
    fun `other syllables replace both`() {
        PinyinSyllables.install(syllables)
        PinyinSyllables.install(setOf("ming"))
        assertEquals(setOf("ming"), PinyinSyllables.valid)
        assertEquals(T9Pinyin.buildIndex(setOf("ming")), T9Pinyin.index)
    }
}
