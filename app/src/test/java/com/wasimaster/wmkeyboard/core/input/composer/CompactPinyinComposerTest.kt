package com.wasimaster.wmkeyboard.core.input.composer

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Pinyin on keys of two letters. [keys] presses a spelling key by key, so
 * every letter in it is as undecided as it is on the board.
 */
class CompactPinyinComposerTest {

    private val composer = CompactPinyinComposer

    private fun keys(spelling: String) = CompactPinyin.taps(spelling)

    private fun cands(buffer: String) = composer.candidates(buffer, 128)

    private fun consumed(buffer: String, word: String) = composer.consumedForIndex(buffer, cands(buffer).indexOf(word))

    @Before
    fun setUp() {
        reset()
        PinyinSyllables.valid = setOf(
            "ni", "bi", "bu", "nu", "hao", "hai", "gao", "xi", "zi", "zhi", "xian", "an", "a", "wo", "men", "zhong",
            "guo", "ge", "ren", "min", "ma",
        )
        Jianpin.index = Jianpin.build(PinyinSyllables.valid)
        CjkDictionaries.pinyin = ConversionDictionary.parse(
            sequenceOf(
                "ni\t你\t990", "bu\t不\t995", "hao\t好\t980", "gao\t高\t900", "nihao\t你好\t950",
                "xian\t先\t900", "xian\t西安\t700", "xi\t西\t800", "zi\t字\t850", "zhi\t只\t900", "an\t安\t800",
                "a\t啊\t700", "ai\t爱\t900", "wo\t我\t996", "men\t们\t900", "women\t我们\t980",
                "zhong\t中\t980", "guo\t国\t900", "zhongguo\t中国\t990", "ge\t个\t990", "ren\t人\t950", "min\t民\t800",
                "zhongguorenmin\t中国人民\t800", "ma\t妈\t900", "ma\t马\t10",
            ),
        )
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
        CjkConfig.fuzzyPinyinPairs = PinyinFuzzy.ALL_PAIRS
        CjkConfig.doublePinyin = DoublePinyinScheme.OFF
        CjkConfig.customDoublePinyin = ""
        CjkConfig.doublePinyinBackspace = false
        CjkConfig.traditionalOutput = false
        HanVariant.s2t = HanPhraseTable.EMPTY
        HanLevels.table = HanLevels.EMPTY
        CjkDictionaries.pinyin = ConversionDictionary.EMPTY
        CjkDictionaries.pinyinNgrams = CjkNgrams.EMPTY
        PinyinSyllables.valid = emptySet()
        Jianpin.index = Jianpin.EMPTY
    }

    @Test
    fun `the presses convert with the letters undecided`() {
        val b = keys("nihao")
        assertEquals("你好", cands(b).first())
        assertEquals(5, consumed(b, "你好"))
        assertEquals("ni'hao", composer.composeBuffer(b))
        assertEquals("nihao", composer.typedReading(b))
        // The same two keys are also bu, so its characters are there to pick.
        assertEquals(2, consumed(b, "不"))
        assertEquals(2, consumed(b, "你"))
        // What a pick leaves converts on its own.
        assertEquals(listOf("好", "高"), cands(b.substring(2)))
    }

    @Test
    fun `the first twelve are the start of the whole list`() {
        val b = keys("nihao")
        assertEquals(composer.candidates(b, 128).take(12), composer.candidates(b, 12))
        assertEquals(composer.candidates(b, 12), composer.candidates(b))
    }

    @Test
    fun `a letter picked from a key's popup is only that letter`() {
        assertEquals(listOf("不", "你"), cands(keys("ni")))
        assertEquals(listOf("你"), cands("n" + keys("i")))
        assertEquals(listOf("不"), cands(keys("n") + "u"))
        assertEquals(listOf("你"), cands("ni"))
        assertEquals("你好", cands("NIHAO").first())
    }

    @Test
    fun `an apostrophe is a boundary no reading crosses`() {
        assertEquals("先", cands(keys("xian")).first())
        val b = keys("xi") + "'" + keys("an")
        assertEquals("西安", cands(b).first())
        assertFalse("先" in cands(b))
        assertEquals(5, consumed(b, "西安"))
        assertEquals("xi'an", composer.composeBuffer(b))
        // It goes with the syllable after it.
        assertEquals(2, consumed(b, "西"))
        assertEquals("安", cands(b.substring(2)).first())
        assertEquals(3, consumed(b.substring(2), "安"))
    }

    // ---- the column of syllables ----

    @Test
    fun `the column offers each syllable the keys could start with`() {
        // zx ui as bn: xian, then xi and zi, of which zi's 字 is commoner
        // than 西. zhi needs four other keys.
        assertEquals(listOf("xian", "zi", "xi"), composer.readings(keys("xian")))
        assertEquals(emptyList<String>(), composer.readings(""))
        // Nothing to decide where every letter is exact.
        assertEquals(emptyList<String>(), composer.readings("xian"))
        // A popup letter narrows it.
        assertEquals(listOf("xian", "xi"), composer.readings("x" + keys("ian")))
    }

    @Test
    fun `the syllable being shown leads the column`() {
        // bn ui gh as op: the first reading is ni, although bu is commoner.
        assertEquals("ni", composer.readings(keys("nihao")).first())
        assertEquals(setOf("ni", "bi", "bu", "nu"), composer.readings(keys("nihao")).toSet())
    }

    @Test
    fun `picking a syllable settles it and moves the column on`() {
        val b = checkNotNull(composer.pickReading(keys("xian"), "xi"))
        assertEquals(4, b.length)
        assertEquals("西安", cands(b).first())
        assertFalse("先" in cands(b))
        assertEquals(4, consumed(b, "西安"))
        assertEquals("xi'an", composer.composeBuffer(b))
        // The decoder's an, and a, which the first of the two keys spells too.
        assertEquals(listOf("an", "a"), composer.readings(b))
        val both = checkNotNull(composer.pickReading(b, "an"))
        assertEquals(emptyList<String>(), composer.readings(both))
        assertEquals("xi'an", composer.composeBuffer(both))
        // Two picked syllables never run into one.
        assertFalse("先" in cands(both))
        assertNull(composer.pickReading(keys("xian"), "an"))
        assertNull(composer.pickReading(both, "an"))
    }

    @Test
    fun `backspace takes a pick back and then the keys`() {
        val b = keys("xian")
        val xi = checkNotNull(composer.pickReading(b, "xi"))
        val both = checkNotNull(composer.pickReading(xi, "an"))
        assertEquals(xi, composer.backspaceBuffer(both))
        // Keys after the pick go one at a time, and then the pick comes undone.
        assertEquals(xi.dropLast(1), composer.backspaceBuffer(xi))
        assertEquals(b.take(2), composer.backspaceBuffer(xi.take(2)))
        assertEquals(b.take(1), composer.backspaceBuffer(b.take(2)))
        assertEquals("", composer.backspaceBuffer(""))
        // An exact letter that was part of a pick is that letter again.
        val exact = checkNotNull(composer.pickReading("x" + keys("i"), "xi"))
        assertEquals("x" + keys("i"), composer.backspaceBuffer(exact))
    }

    @Test
    fun `backspace inside a picked syllable undoes all of it`() {
        val xi = checkNotNull(composer.pickReading(keys("xian"), "xi"))
        val both = checkNotNull(composer.pickReading(xi, "an"))
        assertEquals(keys("xi") + both.substring(2) to 1, composer.backspaceReading(both, 1))
        assertEquals(keys("xi") + both.substring(2) to 2, composer.backspaceReading(both, 2))
        assertEquals(keys("x") + keys("an") to 1, composer.backspaceReading(keys("xian"), 2))
        assertEquals(both to 0, composer.backspaceReading(both, 0))
    }

    @Test
    fun `a pick with a key typed into it is letters again`() {
        val xi = checkNotNull(composer.pickReading(keys("xi"), "xi"))
        // x, a tap, i: no longer the syllable that was picked.
        val b = xi.take(1) + keys("g") + xi.drop(1)
        assertFalse(composer.composeBuffer(b).any { it.category == CharCategory.PRIVATE_USE })
        assertEquals("x", composer.composeBuffer(b).take(1))
    }

    // ---- showing and editing the reading ----

    @Test
    fun `the caret goes between the keys of the reading shown`() {
        val b = keys("nihao")
        // n i ' h a o
        assertEquals(listOf(0, 1, 2, 4, 5, 6), (0..5).map { composer.previewOffset(b, it) })
        assertEquals(listOf(0, 1, 2, 2, 3, 4, 5), (0..6).map { composer.bufferIndex(b, it) })
        val marked = keys("xi") + "'" + keys("an")
        assertEquals(listOf(0, 1, 2, 3, 4, 5), (0..5).map { composer.previewOffset(marked, it) })
    }

    @Test
    fun `nothing readable still shows and commits letters`() {
        CjkDictionaries.pinyin = ConversionDictionary.EMPTY
        PinyinSyllables.valid = emptySet()
        Jianpin.index = Jianpin.EMPTY
        CjkDictionaries.invalidate()
        val b = keys("xian")
        assertEquals(emptyList<String>(), cands(b))
        assertEquals("zuab", composer.composeBuffer(b))
        assertEquals("zuab", composer.typedReading(b))
        assertEquals(4, composer.consumedFor(b, "zuab"))
        assertEquals(listOf(0, 1, 2, 3, 4), (0..4).map { composer.previewOffset(b, it) })
    }

    @Test
    fun `the keyboard sees no letter of its own in a buffer`() {
        assertEquals(keys("n"), composer.bufferKey("b", "bn"))
        assertEquals("n", composer.bufferKey("n", null))
        // Every other composer takes the letter itself.
        assertEquals("b", PinyinComposer.bufferKey("b", "bn"))
        assertFalse(composer.readsLatinLetters)
    }

    @Test
    fun `an unfinished syllable is read on`() {
        // h a, with no syllable ha: hao, hai and gao are on the way.
        val b = keys("niha")
        val at = cands(b).indexOf("你好")
        assertEquals(0, at)
        assertEquals(4, composer.consumedForIndex(b, at))
        assertEquals("ni'ha", composer.composeBuffer(b))
        assertEquals('o', composer.nextReadingLetter(b, at))
        // Spelled out already, so there is no next letter to promise.
        assertNull(composer.nextReadingLetter(keys("nihao"), 0))
    }

    @Test
    fun `a first key alone offers what it starts`() {
        // Jianpin off, and neither q nor w is a syllable.
        assertEquals(listOf("我"), cands(keys("w")).take(1))
        assertEquals("w", composer.composeBuffer(keys("w")))
    }

    @Test
    fun `a learned pick does not change what is already shown`() {
        CjkLearning.store = CjkUserHistory(null)
        val b = keys("ni")
        assertEquals("bu", composer.composeBuffer(b))
        composer.learnChoice(b, cands(b).indexOf("你"))
        CjkContext.before = ""
        assertEquals("你", cands(b).first())
        assertEquals("bu", composer.composeBuffer(b))
        assertTrue(composer.settlePreview(b))
        assertEquals("ni", composer.composeBuffer(b))
        // The other buffers read since are not this one's answer.
        cands(keys("nihao"))
        assertFalse(composer.settlePreview(b))
    }

    // ---- Jianpin and Fuzzy Pinyin ----

    @Test
    fun `initials stand for syllables when Jianpin is on`() {
        assertFalse("我们" in cands(keys("wm")))
        CjkConfig.jianpin = true
        assertTrue("我们" in cands(keys("wm")))
        assertTrue("中国" in cands(keys("zg")))
        assertEquals(3, consumed(keys("zhg"), "中国"))
        assertEquals(4, consumed(keys("zguo"), "中国"))
        // An apostrophe between z and h makes them two syllables, so zh is no
        // longer one initial and 中国 is only the first two of three.
        val split = keys("z") + "'" + keys("hg")
        assertEquals(3, consumed(split, "中国"))
        // A whole syllable still comes first.
        assertEquals("你好", cands(keys("nihao")).first())
    }

    @Test
    fun `initials are read even where the keys between spell a syllable`() {
        CjkConfig.jianpin = true
        // zx gh er m: h or g and then e is ge, which takes fewer initials.
        assertTrue("中国人民" in cands(keys("zgrm")))
        // A picked syllable is no initial.
        val b = checkNotNull(composer.pickReading(keys("a"), "a"))
        assertEquals(listOf("啊"), cands(b))
        assertTrue("安" in cands(keys("a")))
    }

    @Test
    fun `the keyboard shows the strip's reading once it is in`() {
        CjkConfig.jianpin = true
        val b = keys("wm")
        // Initials are left to the strip's pass, so first these are just keys.
        assertEquals("qm", composer.composeBuffer(b))
        assertFalse(composer.settlePreview(b))
        assertEquals("我们", cands(b).first())
        // Nothing changes behind the keyboard's back, only when it asks.
        assertEquals("qm", composer.composeBuffer(b))
        assertTrue(composer.settlePreview(b))
        assertFalse(composer.settlePreview(b))
        assertEquals("w'm", composer.composeBuffer(b))
        assertEquals("wm", composer.typedReading(b))
        assertEquals(listOf(0, 1, 3), (0..2).map { composer.previewOffset(b, it) })
    }

    @Test
    fun `fuzzy pinyin widens what was typed and not what was picked`() {
        assertFalse("只" in cands(keys("zi")))
        CjkConfig.fuzzyPinyin = true
        assertTrue("只" in cands(keys("zi")))
        val picked = checkNotNull(composer.pickReading(keys("zi"), "zi"))
        assertEquals(listOf("字"), cands(picked))
        CjkConfig.fuzzyPinyinPairs = emptySet()
        assertFalse("只" in cands(keys("zi")))
    }

    // ---- Double Pinyin ----

    @Test
    fun `two keys are a syllable of the chosen scheme`() {
        CjkConfig.doublePinyin = DoublePinyinScheme.XIAOHE
        // Xiaohe types ao with c, and Microsoft with k.
        val b = keys("nihc")
        assertEquals("你好", cands(b).first())
        assertEquals(4, consumed(b, "你好"))
        assertEquals(2, consumed(b, "不"))
        assertEquals("nihao", composer.composeBuffer(b))
        assertEquals("nihao", composer.typedReading(b))
        // ni h ao: before each key, and inside the syllables the next letter.
        assertEquals(listOf(0, 1, 2, 3, 5), (0..4).map { composer.previewOffset(b, it) })
        assertFalse("你好" in cands(keys("nihk")))
        CjkConfig.doublePinyin = DoublePinyinScheme.MICROSOFT
        assertEquals("你好", cands(keys("nihk")).first())
        assertFalse("你好" in cands(b))
    }

    @Test
    fun `a key short of a syllable waits for the next one`() {
        CjkConfig.doublePinyin = DoublePinyinScheme.XIAOHE
        val b = keys("nih")
        assertEquals(2, consumed(b, "你"))
        // 不 is commoner than 你, and the waiting key shows its first letter.
        assertEquals("bug", composer.composeBuffer(b))
        assertTrue(cands(b).none { composer.consumedFor(b, it) > 2 })
        // A lone key offers what it starts, and the key that goes on from it.
        val alone = cands(keys("h"))
        assertTrue("好" in alone)
        assertEquals('c', composer.nextReadingLetter(keys("h"), alone.indexOf("好")))
    }

    @Test
    fun `double pinyin picks, exact letters and marks keep the pairs apart`() {
        CjkConfig.doublePinyin = DoublePinyinScheme.XIAOHE
        assertEquals(setOf("ni", "bi", "bu", "nu"), composer.readings(keys("nihc")).toSet())
        val ni = checkNotNull(composer.pickReading(keys("nihc"), "ni"))
        assertFalse("不" in cands(ni))
        assertEquals("你好", cands(ni).first())
        assertEquals(setOf("hao", "gao"), composer.readings(ni).toSet())
        assertEquals(keys("nihc"), composer.backspaceBuffer(ni.take(2)) + keys("hc"))
        // An apostrophe means nothing between two keys, and is not a key.
        assertEquals("你好", cands(keys("n") + "'" + keys("i") + "'" + keys("hc")).first())
        assertEquals(listOf("你"), cands("ni"))
    }

    @Test
    fun `a custom scheme is checked as it is written`() {
        CjkConfig.doublePinyin = DoublePinyinScheme.CUSTOM
        // Nothing written yet: full pinyin.
        assertEquals("你好", cands(keys("nihao")).first())
        CjkConfig.customDoublePinyin = """
            [韵母]
            i=I
            ao=X
        """.trimIndent()
        assertEquals("ao", checkNotNull(CjkConfig.customDoublePinyinTable).finals['x']?.single())
        assertEquals("你好", cands(keys("nihx")).first())
        assertFalse("你好" in cands(keys("nihao")))
    }

    @Test
    fun `a final on a key the board does not have leaves the rest of the scheme`() {
        // Microsoft's own board has ing on the semicolon.
        val table = DoublePinyin.Table(
            initials = mapOf('n' to "n", 'h' to "h"),
            finals = mapOf('i' to listOf("i"), 'k' to listOf("ao"), ';' to listOf("ing")),
        )
        val valid = setOf("ni", "ning", "hao")
        val codes = DoublePinyin.codesOf(table, valid)
        assertEquals(mapOf("ni" to "ni", "hk" to "hao", "n;" to "ning"), codes)
        // No press is a semicolon, so ning is the one syllable left out.
        val typed = codes.filterKeys { code -> code.all { c -> CompactPinyin.GROUPS.any { c in it } } }
        assertEquals(setOf("ni", "hao"), typed.values.toSet())
    }

    @Test
    fun `backspace takes a whole double pinyin syllable when asked to`() {
        CjkConfig.doublePinyin = DoublePinyinScheme.XIAOHE
        assertEquals(keys("nih"), composer.backspaceBuffer(keys("nihc")))
        CjkConfig.doublePinyinBackspace = true
        assertEquals(keys("ni"), composer.backspaceBuffer(keys("nihc")))
        assertEquals(keys("ni"), composer.backspaceBuffer(keys("nih")))
        assertEquals(keys("hc") to 0, composer.backspaceReading(keys("nihc"), 2))
        // A pick comes undone first.
        val ni = checkNotNull(composer.pickReading(keys("ni"), "ni"))
        assertEquals(keys("ni"), composer.backspaceBuffer(ni))
        assertEquals("", composer.backspaceBuffer(keys("ni")))
        // Full pinyin goes a key at a time.
        CjkConfig.doublePinyin = DoublePinyinScheme.OFF
        assertEquals(keys("niha"), composer.backspaceBuffer(keys("nihao")))
    }

    // ---- learning ----

    private fun pick(buffer: String, word: String): String {
        val index = cands(buffer).indexOf(word)
        assertTrue("$word is not in ${cands(buffer)}", index >= 0)
        val consumed = composer.consumedForIndex(buffer, index)
        composer.learnChoice(buffer, index)
        CjkContext.committed(word)
        return buffer.substring(consumed)
    }

    @Test
    fun `a pick is learned by its pinyin and leads on the full keyboard too`() {
        val store = CjkUserHistory(null).also { CjkLearning.store = it }
        assertEquals("妈", cands(keys("ma")).first())
        pick(keys("ma"), "马")
        assertEquals(1, store.countFor("pinyin", "ma", "马"))
        CjkContext.before = ""
        PinyinLearning.interrupt()
        assertEquals("马", cands(keys("ma")).first())
        assertEquals("马", PinyinComposer.candidates("ma").first())
        assertTrue(store.countFor("pinyin_t9", "ma", "马") == 0)
    }

    @Test
    fun `picks made one after another become a phrase`() {
        val store = CjkUserHistory(null).also { CjkLearning.store = it }
        assertEquals("妈妈", cands(keys("mama")).first())
        val rest = pick(keys("mama"), "马")
        assertEquals(keys("ma"), rest)
        assertEquals("", pick(rest, "马"))
        assertEquals(1, store.countFor("pinyin", "mama", "马马"))
        CjkContext.before = ""
        assertEquals("马马", cands(keys("mama")).first())
    }

    @Test
    fun `words of the user's own dictionary are offered, also past six characters`() {
        val store = CjkUserHistory(null).also { CjkLearning.store = it }
        val short = keys("guoma")
        val long = keys("wonihaogexirenma")
        // 马 is the rarer ma, so left to itself the decoder writes 妈.
        assertEquals("国妈", cands(short).first())
        assertFalse("我你好个西人马" == cands(long).first())
        PinyinPersonalWords.update(listOf("国马", "我你好个西人马"))
        assertEquals("国马", cands(short).first())
        assertEquals(5, consumed(short, "国马"))
        assertEquals("我你好个西人马", cands(long).first())
        assertEquals(16, consumed(long, "我你好个西人马"))
        // Picking one teaches nothing, so it goes when it leaves the dictionary.
        composer.learnChoice(short, 0)
        assertEquals(0, store.countFor("pinyin", "guoma", "国马"))
        PinyinPersonalWords.update(emptyList())
        assertEquals("国妈", cands(short).first())
    }

    @Test
    fun `nothing is learned while learning is off`() {
        val store = CjkUserHistory(null).also { CjkLearning.store = it }
        CjkLearning.enabled = false
        pick(keys("ma"), "马")
        assertEquals(0, store.countFor("pinyin", "ma", "马"))
    }

    @Test
    fun `the candidate menu moves and hides a word`() {
        CjkLearning.store = CjkUserHistory(null)
        val b = keys("ni")
        assertTrue(composer.adjustsChoices)
        composer.adjustChoice(b, cands(b).indexOf("不"), CandidateAdjustment.BLOCK)
        assertEquals(listOf("你"), cands(b))
    }

    @Test
    fun `traditional output is ranked and learned as the decoder's word`() {
        val store = CjkUserHistory(null).also { CjkLearning.store = it }
        CjkConfig.traditionalOutput = true
        HanVariant.s2t = HanPhraseTable.parse(sequenceOf("马\t馬", "妈\t媽"))
        CjkDictionaries.invalidate()
        val b = keys("ma")
        assertEquals(listOf("媽", "馬"), cands(b))
        assertEquals("ma", composer.composeBuffer(b))
        composer.learnChoice(b, 1)
        assertEquals(1, store.countFor("pinyin", "ma", "马"))
        assertEquals("馬", cands(b).first())
    }

    // ---- limits ----

    @Test
    fun `a very long buffer is read from its front`() {
        val b = keys("nihao".repeat(40))
        val list = cands(b)
        assertTrue(list.isNotEmpty())
        assertTrue(list.indices.all { composer.consumedForIndex(b, it) <= 72 })
        val shown = composer.composeBuffer(b)
        assertEquals(b.length, shown.count { it != '\'' })
        assertFalse(shown.any { it.category == CharCategory.PRIVATE_USE })
        assertEquals(shown.length, composer.previewOffset(b, b.length))
    }

    @Test
    fun `a long run of initials is read a few at a time`() {
        CjkConfig.jianpin = true
        val b = keys("z".repeat(60))
        val list = cands(b)
        assertTrue(list.isNotEmpty())
        assertTrue(list.indices.all { composer.consumedForIndex(b, it) <= 8 })
    }

    @Test
    fun `a digit caught from the number row reads as the key under it`() {
        assertEquals("你好", cands(keys("n") + "8" + keys("hao")).first())
        assertEquals("ni'hao", composer.composeBuffer(keys("n") + "8" + keys("hao")))
    }
}
