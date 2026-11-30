package com.wasimaster.wmkeyboard.core.input.composer

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Words of the user's own dictionary typed by their pinyin
 * ([PinyinPersonalWords]): how each is read, that nothing about them is
 * learned, and that they go when they are removed. The frequencies are the
 * pinyin pack's own.
 */
class PinyinPersonalWordsTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val store get() = checkNotNull(CjkLearning.store)

    @Before
    fun setUp() {
        reset()
        PinyinSyllables.valid = setOf(
            "chong", "zhong", "qing", "yin", "hang", "xing", "heng", "jia", "le", "yue", "lao", "mi",
            "zhang", "chang", "da", "li", "ming", "hao", "wo", "shi", "he", "tao", "lin", "ni",
        )
        T9Pinyin.index = T9Pinyin.buildIndex(PinyinSyllables.valid)
        CjkDictionaries.pinyin = ConversionDictionary.parse(
            sequenceOf(
                "chong\t重\t702", "zhong\t重\t753", "qing\t庆\t600", "yin\t银\t650", "yin\t音\t700",
                "hang\t行\t668", "heng\t行\t345", "xing\t行\t807", "jia\t家\t850",
                "lao\t乐\t189", "le\t乐\t716", "yue\t乐\t684", "mi\t迷\t600",
                "chang\t长\t685", "zhang\t长\t773", "zhang\t张\t780", "da\t大\t900",
                "li\t李\t760", "li\t里\t890", "ming\t明\t780", "hao\t浩\t500", "hao\t好\t900",
                "wo\t我\t950", "shi\t是\t980", "he\t和\t900", "tao\t桃\t500", "lin\t邻\t500", "ni\t你\t950",
                "chongqing\t重庆\t640", "yinhang\t银行\t660", "yinyue\t音乐\t680", "zhangda\t长大\t600",
                "liming\t黎明\t520", "nihao\t你好\t700",
            ),
        )
        CjkLearning.store = CjkUserHistory(null)
    }

    @After
    fun reset() {
        CjkDictionaries.pinyin = ConversionDictionary.EMPTY
        PinyinPersonalWords.update(emptyList())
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
        HanVariant.twVariants = HanPhraseTable.EMPTY
        HanVariant.region = HanVariant.HanRegion.GENERIC
        HanLevels.table = HanLevels.EMPTY
        CjkDictionaries.pinyinNgrams = CjkNgrams.EMPTY
        PinyinSyllables.valid = emptySet()
        T9Pinyin.index = emptyMap()
        Jianpin.index = Jianpin.EMPTY
        CjkConfig.jianpin = true
    }

    /** The readings [word] is offered under, whole. */
    private fun readingsOf(word: String): Set<String> =
        PinyinPersonalWords.readings.filterValues { word in it }.keys

    private fun offered(buffer: String, composer: Composer = PinyinComposer) = composer.candidates(buffer, 128)

    private fun pick(buffer: String, word: String, composer: Composer = PinyinComposer) {
        val index = offered(buffer, composer).indexOf(word)
        assertTrue("$word is not offered for $buffer", index >= 0)
        composer.learnChoice(buffer, index)
        CjkContext.committed(word)
    }

    @Test
    fun `a word of the table's own is left to it`() {
        PinyinPersonalWords.update(listOf("重庆", "银行", "音乐"))
        assertEquals(emptyMap<String, Map<String, Int>>(), PinyinPersonalWords.readings)
        assertEquals("重庆", offered("chongqing").first())
        assertEquals("银行", offered("yinhang").first())
        assertEquals("音乐", offered("yinyue").first())
    }

    @Test
    fun `the words inside a word decide how its characters are read`() {
        PinyinPersonalWords.update(listOf("重庆银行家", "音乐迷"))
        // 重庆 + 银行 + 家, though 重 alone is zhong and 行 alone is xing.
        assertEquals(8, PinyinPersonalWords.readings["chongqingyinhangjia"]?.get("重庆银行家"))
        // 音乐 + 迷, though 乐 alone is le.
        assertEquals(8, PinyinPersonalWords.readings["yinyuemi"]?.get("音乐迷"))
        assertEquals("重庆银行家", offered("chongqingyinhangjia").first())
        assertEquals("音乐迷", offered("yinyuemi").first())
    }

    @Test
    fun `a reading the words speak against is still there, behind`() {
        // A name read zhang chang da, which looks like 张 + 长大 (zhangda).
        PinyinPersonalWords.update(listOf("张长大"))
        assertEquals(8, PinyinPersonalWords.readings["zhangzhangda"]?.get("张长大"))
        assertEquals(1, PinyinPersonalWords.readings["zhangchangda"]?.get("张长大"))
        assertTrue("张长大" in offered("zhangchangda"))
    }

    @Test
    fun `characters on their own bring their common readings and not their rare ones`() {
        PinyinPersonalWords.update(listOf("乐桃", "行桃"))
        // lao is 527 below le, and heng 462 below xing.
        assertEquals(setOf("letao", "yuetao"), readingsOf("乐桃"))
        assertEquals(setOf("xingtao", "hangtao"), readingsOf("行桃"))
        assertTrue("乐桃" in offered("yuetao"))
        assertTrue("乐桃" in offered("letao"))
    }

    @Test
    fun `no more than six readings are kept, the likeliest ones`() {
        // Two each, so 32 together.
        PinyinPersonalWords.update(listOf("乐重行长乐"))
        val readings = readingsOf("乐重行长乐")
        assertEquals(6, readings.size)
        assertTrue("lezhongxingzhangle" in readings)
        // The cheapest differences: 乐 by 32 points, either one or both, then 重 by 51.
        assertTrue("yuezhongxingzhangle" in readings)
        assertTrue("lezhongxingzhangyue" in readings)
        assertTrue("lechongxingzhangle" in readings)
        assertTrue("yuezhongxingzhangyue" in readings)
        // Then one 乐 and 重, 83, before 长 alone, 88.
        assertTrue("yuechongxingzhangle" in readings || "lechongxingzhangyue" in readings)
        assertFalse("lezhongxingchangle" in readings)
    }

    @Test
    fun `a word with a character nothing reads is left out`() {
        PinyinPersonalWords.update(listOf("李犇", "李浩"))
        assertEquals(emptySet<String>(), readingsOf("李犇"))
        assertEquals(setOf("lihao"), readingsOf("李浩"))
        assertFalse(PinyinPersonalWords.holds("李犇"))
    }

    @Test
    fun `only Chinese words of two to ten characters are taken`() {
        assertTrue(PinyinPersonalWords.accepts("李浩"))
        assertTrue(PinyinPersonalWords.accepts("李".repeat(10)))
        assertFalse(PinyinPersonalWords.accepts("李"))
        assertFalse(PinyinPersonalWords.accepts("李".repeat(11)))
        assertFalse(PinyinPersonalWords.accepts("李hao"))
        assertFalse(PinyinPersonalWords.accepts("さくら"))
        assertFalse(PinyinPersonalWords.accepts("hao"))
        assertFalse(PinyinPersonalWords.accepts(""))
        // One character past the 16-bit range counts once.
        assertFalse(PinyinPersonalWords.accepts("𠮷"))
    }

    @Test
    fun `without the table there is nothing, and it is read when the table comes`() {
        val table = CjkDictionaries.pinyin
        CjkDictionaries.pinyin = ConversionDictionary.EMPTY
        PinyinPersonalWords.update(listOf("李明浩"))
        assertEquals(emptySet<String>(), readingsOf("李明浩"))
        CjkDictionaries.pinyin = table
        PinyinPersonalWords.update(listOf("李明浩"))
        assertEquals(setOf("liminghao"), readingsOf("李明浩"))
    }

    @Test
    fun `a removed word is gone at once`() {
        assertFalse("李明浩" in offered("liminghao"))
        PinyinPersonalWords.update(listOf("李明浩"))
        assertEquals("李明浩", offered("liminghao").first())
        assertEquals(9, PinyinComposer.consumedForIndex("liminghao", 0))
        PinyinPersonalWords.update(emptyList())
        assertFalse("李明浩" in offered("liminghao"))
    }

    @Test
    fun `picking one teaches nothing, so it still goes when it is removed`() {
        val file = folder.newFile("history.json").also { it.delete() }
        val history = CjkUserHistory(file)
        CjkLearning.store = history
        PinyinPersonalWords.update(listOf("李明浩"))
        repeat(3) {
            CjkContext.before = ""
            pick("liminghao", "李明浩")
        }
        assertFalse(history.dirty)
        assertTrue(history.isEmptyFor("pinyin"))
        history.save()
        assertFalse(file.exists())
        PinyinPersonalWords.update(emptyList())
        assertFalse("李明浩" in offered("liminghao"))
    }

    @Test
    fun `a sentence with one in it teaches nothing either`() {
        PinyinPersonalWords.update(listOf("李明浩"))
        val sentence = offered("woshiliminghao").first()
        assertEquals("我是李明浩", sentence)
        pick("woshiliminghao", sentence)
        assertFalse(store.dirty)
        PinyinPersonalWords.update(emptyList())
        assertFalse(offered("woshiliminghao").any { "李明浩" in it && it != "我是李明浩" })
        assertEquals(0, store.countFor("pinyin", "woshiliminghao", "我是李明浩"))
    }

    @Test
    fun `a phrase that spells one out is not learned, and the picks in it are`() {
        PinyinPersonalWords.update(listOf("明浩"))
        pick("minghao", "明")
        pick("hao", "浩")
        assertEquals(0, store.countFor("pinyin", "minghao", "明浩"))
        assertEquals(1, store.countFor("pinyin", "ming", "明"))
        assertEquals(1, store.countFor("pinyin", "hao", "浩"))
    }

    @Test
    fun `one breaks a run, so the words around it are not joined`() {
        PinyinPersonalWords.update(listOf("明浩"))
        pick("hao", "浩")
        pick("minghao", "明浩")
        assertFalse(PinyinLearning.running)
        assertEquals(1, store.countFor("pinyin", "hao", "浩"))
        assertEquals(0, store.countFor("pinyin", "haominghao", "浩明浩"))
    }

    @Test
    fun `a conversion made elsewhere is not learned as one`() {
        PinyinPersonalWords.update(listOf("李明浩"))
        CjkDictionaries.pinyin = ConversionDictionary.EMPTY
        PinyinComposer.learnConversion("liminghao", "李明浩")
        assertFalse(store.dirty)
    }

    @Test
    fun `the user's own pick for the same keys leads it`() {
        PinyinPersonalWords.update(listOf("李明"))
        val before = offered("liming")
        assertTrue(before.indexOf("李明") >= 0 && before.indexOf("黎明") >= 0)
        pick("liming", "黎明")
        CjkContext.before = ""
        assertEquals("黎明", offered("liming").first())
        assertTrue("李明" in offered("liming"))
    }

    @Test
    fun `moving one up works and leaves nothing behind when it is removed`() {
        PinyinPersonalWords.update(listOf("李明"))
        // Down first, where 黎明 leads.
        val down = offered("liming").indexOf("李明")
        repeat(3) { PinyinComposer.adjustChoice("liming", offered("liming").indexOf("李明"), CandidateAdjustment.DEMOTE) }
        assertTrue(offered("liming").indexOf("李明") >= down)
        assertEquals("黎明", offered("liming").first())
        repeat(6) { PinyinComposer.adjustChoice("liming", offered("liming").indexOf("李明"), CandidateAdjustment.PROMOTE) }
        assertEquals("李明", offered("liming").first())
        assertEquals(0, store.countFor("pinyin", "liming", "李明"))
        PinyinPersonalWords.update(emptyList())
        assertFalse("李明" in offered("liming"))
    }

    @Test
    fun `one told never to show stays away`() {
        PinyinPersonalWords.update(listOf("李明浩"))
        PinyinComposer.adjustChoice("liminghao", offered("liminghao").indexOf("李明浩"), CandidateAdjustment.BLOCK)
        assertFalse("李明浩" in offered("liminghao"))
    }

    @Test
    fun `Double Pinyin and abbreviations reach them`() {
        PinyinPersonalWords.update(listOf("李明浩"))
        CjkConfig.doublePinyin = DoublePinyinScheme.XIAOHE
        // Xiaohe: li is l + i, ming is m + k, hao is h + c.
        assertEquals("李明浩", offered("limkhc").first())
        assertEquals(6, PinyinComposer.consumedForIndex("limkhc", 0))
        CjkConfig.doublePinyin = DoublePinyinScheme.OFF
        Jianpin.index = Jianpin.build(PinyinSyllables.valid)
        CjkConfig.jianpin = true
        assertTrue("李明浩" in offered("lmh"))
        assertTrue("李明浩" in offered("limingh"))
    }

    @Test
    fun `the 9-key pad offers one and learns nothing of it`() {
        // li 54, ming 6464, hao 426.
        assertFalse("李明浩" in offered("546464426", T9PinyinComposer))
        PinyinPersonalWords.update(listOf("李明浩"))
        val list = offered("546464426", T9PinyinComposer)
        assertEquals("李明浩", list.first())
        assertEquals(9, T9PinyinComposer.consumedForIndex("546464426", 0))
        assertEquals("li'ming'hao", T9PinyinComposer.composeBuffer("546464426"))
        pick("546464426", "李明浩", T9PinyinComposer)
        T9PinyinComposer.adjustChoice("546464426", 0, CandidateAdjustment.PROMOTE)
        assertTrue(store.isEmptyFor("pinyin_t9"))
        PinyinPersonalWords.update(emptyList())
        assertFalse("李明浩" in offered("546464426", T9PinyinComposer))
    }

    @Test
    fun `the 9-key pad's other answers are what they were`() {
        val before = offered("54", T9PinyinComposer)
        T9PinyinComposer.adjustChoice("54", before.indexOf("李"), CandidateAdjustment.BLOCK)
        val blocked = offered("54", T9PinyinComposer)
        assertFalse("李" in blocked)
        PinyinPersonalWords.update(listOf("李明浩"))
        assertEquals(blocked, offered("54", T9PinyinComposer))
    }

    @Test
    fun `a word longer than the table's longest is typed whole`() {
        assertEquals(6, PinyinPersonalWords.maxWordUnits)
        PinyinPersonalWords.update(listOf("重庆银行音乐家", "李浩"))
        assertEquals(7, PinyinPersonalWords.maxWordUnits)
        assertEquals("重庆银行音乐家", offered("chongqingyinhangyinyuejia").first())
        assertTrue(PinyinPersonalWords.readings["chongqingyinhangyinyuejia"].orEmpty().containsKey("重庆银行音乐家"))
        PinyinPersonalWords.update(emptyList())
        assertEquals(6, PinyinPersonalWords.maxWordUnits)
    }

    @Test
    fun `a Simplified word comes out in Traditional when that is on`() {
        traditional()
        PinyinPersonalWords.update(listOf("银行家"))
        assertTrue("銀行家" in offered("yinhangjia"))
    }

    @Test
    fun `a Traditional word is read by its Simplified characters and kept as written`() {
        // Off, nothing says what 鄰 and 銀 are.
        PinyinPersonalWords.update(listOf("鄰里", "銀行家"))
        assertEquals(emptySet<String>(), readingsOf("鄰里"))
        traditional()
        PinyinPersonalWords.update(listOf("鄰里", "銀行家", "銀行"))
        // Converting it again would have made it 鄰裏.
        assertEquals("鄰裏", HanVariant.toTraditional("鄰里"))
        assertEquals("鄰里", offered("linli").first())
        assertEquals(8, PinyinPersonalWords.readings["yinhangjia"]?.get("銀行家"))
        // Shown already, as the Traditional form of the table's 银行.
        assertEquals(emptySet<String>(), readingsOf("銀行"))
    }

    @Test
    fun `a word in Taiwan's character forms is read too`() {
        traditional()
        HanVariant.twVariants = HanPhraseTable.of(mapOf("裏" to "裡"))
        HanVariant.region = HanVariant.HanRegion.TAIWAN
        PinyinPersonalWords.update(listOf("李裡"))
        assertEquals(setOf("lili"), readingsOf("李裡"))
        assertTrue("李裡" in offered("lili"))
    }

    private fun traditional() {
        CjkConfig.traditionalOutput = true
        HanVariant.s2t = HanPhraseTable.of(mapOf("银" to "銀", "邻" to "鄰", "里" to "裏", "长" to "長"))
    }

    @Test
    fun `the decoder's copy is made once and again when the words change`() {
        PinyinPersonalWords.update(listOf("李明浩"))
        val first = CjkLearning.userData("pinyin")
        assertTrue(first != null && first === CjkLearning.userData("pinyin"))
        val apart = PinyinPersonalWords.apart(null)
        assertTrue(apart != null && apart === PinyinPersonalWords.apart(null))
        // The same words again change nothing.
        val generation = CjkDictionaries.generation
        PinyinPersonalWords.update(listOf("李明浩"))
        assertEquals(generation, CjkDictionaries.generation)
        assertTrue(first === CjkLearning.userData("pinyin"))
        PinyinPersonalWords.update(listOf("李浩"))
        assertNotEquals(generation, CjkDictionaries.generation)
        assertFalse(first === CjkLearning.userData("pinyin"))
        PinyinPersonalWords.update(emptyList())
        assertNull(CjkLearning.userData("pinyin"))
        assertNull(PinyinPersonalWords.apart(null))
    }

    @Test
    fun `other reading spaces never see them`() {
        PinyinPersonalWords.update(listOf("李明浩"))
        assertNull(CjkLearning.userData("zhuyin"))
        assertNull(CjkLearning.userData("jyutping"))
    }
}
