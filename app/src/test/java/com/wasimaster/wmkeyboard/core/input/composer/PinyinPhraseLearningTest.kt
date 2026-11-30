package com.wasimaster.wmkeyboard.core.input.composer

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Phrases learned from picks made one after another ([PinyinLearning]): in one
 * buffer, on what a pick left of it, and in the next buffer, and everything
 * that has to end a run. In the fixture the word a test picks is never the
 * decoder's own choice (几番 outranks 机翻, 妈 outranks 马), except where the
 * test is about the decoder needing no help.
 */
class PinyinPhraseLearningTest {

    private val store get() = checkNotNull(CjkLearning.store)

    private fun learned(reading: String, phrase: String) = store.countFor("pinyin", reading, phrase)

    @Before
    fun setUp() {
        reset()
        PinyinSyllables.valid = setOf("qing", "xiao", "shuo", "ji", "fan", "qi", "ren", "ma", "meng", "ta")
        CjkDictionaries.pinyin = ConversionDictionary.parse(
            sequenceOf(
                "qingxiaoshuo\t轻小说\t800", "jifan\t几番\t900", "jifan\t机翻\t10", "jiqiren\t机器人\t800",
                "ma\t妈\t900", "ma\t马\t10", "meng\t梦\t900", "meng\t猛\t10",
                "ta\t他\t950", "ta\t她\t940", "shuo\t说\t900",
            ),
        )
        CjkLearning.store = CjkUserHistory(null)
    }

    @After
    fun reset() {
        PinyinLearning.interrupt()
        CjkLearning.store = null
        CjkLearning.enabled = true
        CjkContext.before = ""
        CjkConfig.jianpin = false
        CjkConfig.fuzzyPinyin = false
        CjkConfig.doublePinyin = DoublePinyinScheme.OFF
        CjkConfig.traditionalOutput = false
        CjkConfig.pinyinShortcuts = true
        HanVariant.s2t = HanPhraseTable.EMPTY
        HanLevels.table = HanLevels.EMPTY
        CjkDictionaries.pinyin = ConversionDictionary.EMPTY
        CjkDictionaries.pinyinNgrams = CjkNgrams.EMPTY
        PinyinSyllables.valid = emptySet()
        Jianpin.index = Jianpin.EMPTY
        CjkConfig.jianpin = true
    }

    /** Picks [word] from [buffer] the way the keyboard does, and returns what stays composing. */
    private fun pick(buffer: String, word: String): String {
        val rest = pickUnwritten(buffer, word)
        CjkContext.committed(word)
        return rest
    }

    /** [pick] in a place with no Chinese context of its own, a keyboard-owned field. */
    private fun pickUnwritten(buffer: String, word: String): String {
        val list = PinyinComposer.candidates(buffer, 128)
        val index = list.indexOf(word)
        assertTrue("$word is not among $list", index >= 0)
        val consumed = PinyinComposer.consumedForIndex(buffer, index)
        PinyinComposer.learnChoice(buffer, index)
        return PinyinComposer.remainderAfterCommit(buffer.substring(consumed))
    }

    @Test
    fun `two characters picked from one Double Pinyin buffer become a phrase`() {
        CjkConfig.doublePinyin = DoublePinyinScheme.XIAOHE
        assertEquals("梦梦", PinyinComposer.candidates("mgmg", 128).first())
        val rest = pick("mgmg", "猛")
        assertEquals("mg", rest)
        assertEquals("", pick(rest, "猛"))
        assertEquals(1, learned("mengmeng", "猛猛"))
        CjkContext.before = ""
        assertEquals("猛猛", PinyinComposer.candidates("mgmg", 128).first())
    }

    @Test
    fun `a pick carries on when more is typed onto what the last one left`() {
        val rest = pick("qingxiaoshuoji", "轻小说")
        assertEquals("ji", rest)
        pick(rest + "fan", "机翻")
        assertEquals(1, learned("qingxiaoshuojifan", "轻小说机翻"))
    }

    @Test
    fun `a new buffer straight after the last pick carries on`() {
        pick("qingxiaoshuo", "轻小说")
        pick("jifan", "机翻")
        assertEquals(1, learned("qingxiaoshuojifan", "轻小说机翻"))
        CjkContext.before = ""
        assertEquals("轻小说机翻", PinyinComposer.candidates("qingxiaoshuojifan", 128).first())
    }

    @Test
    fun `a mark, a Latin word or another place in the text ends the run`() {
        for (between in listOf("轻小说，", "轻小说 ", "轻小说ok", "", "别处")) {
            CjkLearning.store = CjkUserHistory(null)
            CjkContext.before = ""
            pick("qingxiaoshuo", "轻小说")
            // What the keyboard reads back when the next buffer starts.
            CjkContext.fromField(between)
            pick("jifan", "机翻")
            assertEquals(between, 0, learned("qingxiaoshuojifan", "轻小说机翻"))
        }
    }

    @Test
    fun `the keyboard can end a run the text does not show an end of`() {
        // The caret went away and came back, or something was typed and
        // deleted again: the text before the caret is what it was.
        pick("qingxiaoshuo", "轻小说")
        assertTrue(PinyinLearning.running)
        PinyinLearning.interrupt()
        assertFalse(PinyinLearning.running)
        pick("jifan", "机翻")
        assertEquals(0, learned("qingxiaoshuojifan", "轻小说机翻"))
        // Inside one buffer too.
        val rest = pick("mamama", "马")
        PinyinLearning.interrupt()
        val last = pick(rest, "马")
        pick(last, "马")
        assertEquals(0, learned("mamama", "马马马"))
        assertEquals(1, learned("mama", "马马"))
    }

    @Test
    fun `a pause in learning ends the run and teaches nothing`() {
        pick("qingxiaoshuo", "轻小说")
        CjkLearning.enabled = false
        assertFalse(PinyinLearning.running)
        pick("jifan", "机翻")
        assertEquals(0, learned("jifan", "机翻"))
        CjkLearning.enabled = true
        pick("jiqiren", "机器人")
        assertEquals(0, learned("jifanjiqiren", "机翻机器人"))
        assertEquals(0, learned("qingxiaoshuojifan", "轻小说机翻"))
        // Paused with nothing picked meanwhile.
        pick("ma", "马")
        CjkLearning.enabled = false
        CjkLearning.enabled = true
        pick("ma", "马")
        assertEquals(0, learned("mama", "马马"))
    }

    @Test
    fun `another history does not finish a phrase begun in this one`() {
        pick("qingxiaoshuo", "轻小说")
        CjkLearning.store = CjkUserHistory(null)
        pick("jifan", "机翻")
        assertEquals(1, learned("jifan", "机翻"))
        assertEquals(0, learned("qingxiaoshuojifan", "轻小说机翻"))
    }

    @Test
    fun `a phrase the decoder has first already is left out`() {
        assertEquals("轻小说机器人", PinyinComposer.candidates("qingxiaoshuojiqiren", 128).first())
        pick("qingxiaoshuo", "轻小说")
        pick("jiqiren", "机器人")
        assertEquals(0, learned("qingxiaoshuojiqiren", "轻小说机器人"))
        // The pair still is learned.
        assertEquals(listOf("机器人" to 1), store.followersOf("pinyin", "轻小说"))
    }

    @Test
    fun `a close rival is learned although the picks alone would flip it`() {
        assertEquals("他说", PinyinComposer.candidates("tashuo", 128).first())
        pick(pick("tashuo", "她"), "说")
        assertEquals(1, learned("tashuo", "她说"))
    }

    @Test
    fun `known word pairs do not hide a phrase the decoder gets wrong`() {
        CjkDictionaries.pinyinNgrams = CjkNgrams.parse(
            sequenceOf("轻小说\t1000", "几番\t100000", "机翻\t5", "轻小说\t机翻\t1"),
        )
        assertEquals("轻小说几番", PinyinComposer.candidates("qingxiaoshuojifan", 128).first())
        pick("qingxiaoshuo", "轻小说")
        pick("jifan", "机翻")
        assertEquals(1, learned("qingxiaoshuojifan", "轻小说机翻"))
    }

    @Test
    fun `two words may make six characters, three only four`() {
        pick("jiqiren", "机器人")
        pick("jiqiren", "机器人")
        // Six characters, but the decoder has it first; what matters here is
        // that a third word starts again rather than making nine.
        pick("jifan", "机翻")
        assertEquals(0, learned("jiqirenjiqirenjifan", "机器人机器人机翻"))
        pick("ma", "马")
        assertEquals(1, learned("jifanma", "机翻马"))
        pick("ma", "马")
        assertEquals(1, learned("jifanmama", "机翻马马"))
        // Five characters in four words.
        pick("ma", "马")
        assertEquals(0, learned("jifanmamama", "机翻马马马"))
    }

    @Test
    fun `single characters go up to six`() {
        var rest = "ma".repeat(6)
        while (rest.isNotEmpty()) rest = pick(rest, "马")
        assertEquals(1, learned("ma".repeat(6), "马".repeat(6)))
        PinyinLearning.interrupt()
        CjkLearning.store = CjkUserHistory(null)
        rest = "ma".repeat(7)
        while (rest.isNotEmpty()) rest = pick(rest, "马")
        for (n in 2..7) assertEquals(0, learned("ma".repeat(n), "马".repeat(n)))
    }

    @Test
    fun `a buffer's own phrase is kept beside the longer one`() {
        pick("ta", "她")
        pick(pick("mama", "马"), "马")
        assertEquals(1, learned("mama", "马马"))
        assertEquals(1, learned("tamama", "她马马"))
    }

    @Test
    fun `a field with no context of its own joins only its own buffer`() {
        pickUnwritten(pickUnwritten("mama", "马"), "马")
        assertEquals(1, learned("mama", "马马"))
        pickUnwritten("ma", "马")
        assertEquals(0, learned("mamama", "马马马"))
    }

    @Test
    fun `Traditional output joins what was written and learns what was found`() {
        HanVariant.s2t = HanPhraseTable.parse(sequenceOf("轻\t輕", "说\t說", "机\t機"))
        CjkConfig.traditionalOutput = true
        pick("qingxiaoshuo", "輕小說")
        pick("jifan", "機翻")
        assertEquals(1, learned("qingxiaoshuojifan", "轻小说机翻"))
    }

    @Test
    fun `a number row slip and a stroke filter are not part of the phrase`() {
        // 8 is under the i: the keys are read as letters before the decoder is asked.
        pick("q8ngxiaoshuo", "轻小说")
        pick("j8fan", "机翻")
        assertEquals(1, learned("qingxiaoshuojifan", "轻小说机翻"))
        CjkDictionaries.stroke = CodeTableDictionary.parse(
            sequenceOf("551\t马\t10", "531\t妈\t10"),
            CodeTableDictionary.STROKE_CODE,
        )
        PinyinLearning.interrupt()
        CjkContext.before = ""
        val rest = pick("mama`zz", "马")
        assertEquals("ma", rest)
        assertEquals("", pick("$rest`zz", "马"))
        assertEquals(1, learned("mama", "马马"))
        CjkDictionaries.stroke = CodeTableDictionary.EMPTY
    }
}
