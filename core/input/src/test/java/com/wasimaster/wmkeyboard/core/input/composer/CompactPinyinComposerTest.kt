package com.wasimaster.wmkeyboard.core.input.composer

import com.wasimaster.wmkeyboard.core.layout.BuiltInLayouts
import com.wasimaster.wmkeyboard.core.layout.LayoutLayer
import com.wasimaster.wmkeyboard.core.script.ComposerType
import com.wasimaster.wmkeyboard.core.script.LanguageRegistry
import com.wasimaster.wmkeyboard.core.script.ScriptId
import com.wasimaster.wmkeyboard.core.script.ScriptRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Uses the production Rust lattice and real conversion/learning facades. */
class CompactPinyinComposerTest {
    private val composer = CompactPinyinComposer

    @Before fun prepare() {
        CjkLearning.store = null
        CjkLearning.enabled = true
        CjkConfig.jianpin = true
        CjkConfig.fuzzyPinyin = false
        CjkConfig.doublePinyin = DoublePinyinScheme.OFF
        CjkConfig.doublePinyinRawLetters = false
        CjkConfig.traditionalOutput = false
        CjkDictionaries.pinyinNgrams = CjkNgrams.EMPTY
        PinyinSyllables.valid = setOf("ni", "hao", "zhong", "guo", "xi", "an", "xian", "nin", "ne", "e", "shi", "jie")
        T9Pinyin.index = T9Pinyin.buildIndex(PinyinSyllables.valid)
        Jianpin.index = Jianpin.build(PinyinSyllables.valid)
        CjkDictionaries.pinyin = ConversionDictionary.parse(sequenceOf(
            "ni\t你\t1000", "ni\t尼\t10", "hao\t好\t1000", "nihao\t你好\t2000",
            "zhong\t中\t1000", "guo\t国\t1000", "zhongguo\t中国\t2000",
            "xian\t先\t1000", "xian\t西安\t1000", "xi\t西\t1000", "an\t安\t1000",
            "nine\t你呢\t1000", "nin\t您\t1000", "e\t饿\t1000", "nine\t您饿\t1000", "ne\t呢\t1000",
            "shi\t世\t1000", "jie\t界\t1000", "shijie\t世界\t1000", "nihaoshijie\t你好世界\t3000",
        ))
    }

    @After fun reset() {
        CjkContext.clear()
        CjkLearning.store = null
        CjkLearning.enabled = true
        CjkDictionaries.pinyin = ConversionDictionary.EMPTY
        CjkDictionaries.pinyinNgrams = CjkNgrams.EMPTY
        PinyinSyllables.valid = emptySet()
        T9Pinyin.index = emptyMap()
        Jianpin.index = Jianpin.EMPTY
        CjkConfig.jianpin = true
        CjkConfig.doublePinyin = DoublePinyinScheme.OFF
        CjkConfig.doublePinyinRawLetters = false
    }

    private fun taps(reading: String): String = CompactPinyin.encode(reading)

    @Test fun lockedDoublePinyinKeepsSentenceAndTwoSyllableCandidatesInTheStrip() {
        CjkConfig.doublePinyin = DoublePinyinScheme.XIAOHE
        val opening = (0x4E00..0x4E0B).map { it.toChar().toString() }
        val middle = (0x4E10..0x4E17).map { it.toChar().toString() }
        val ending = (0x4E20..0x4E27).map { it.toChar().toString() }
        CjkDictionaries.pinyin = ConversionDictionary.parse(
            opening.asSequence().map { "ni\t$it\t1000" } +
                middle.asSequence().map { "hao\t$it\t1000" } +
                ending.asSequence().map { "shi\t$it\t1000" },
        )
        for (layout in listOf(BuiltInLayouts.PINYIN_13, BuiltInLayouts.COMPACT_PINYIN)) {
            val groups = layout.layers.getValue("letters").rows.flatten().mapNotNull { it.letters }
            val raw = CompactPinyin.encode("nihcui", groups)
            val buffer = checkNotNull(composer.pickReading(raw, "ni"))
            val prefixEnd = buffer.length - 2
            val strip = composer.candidates(buffer)
            val spans = strip.indices.map { composer.consumedForIndex(buffer, it) }
            val sentences = spans.count { it == buffer.length }
            val phrases = spans.count { it == prefixEnd }
            assertTrue(strip.size > 12)
            assertEquals(strip, composer.candidates(buffer, 100).take(32))
            assertEquals(buffer.length, spans.first())
            assertTrue("${layout.id}: $sentences full sentences", sentences > 4)
            assertTrue("${layout.id}: $phrases two-syllable prefixes", phrases > 4)
            val fullyLocked = checkNotNull(composer.pickReading(checkNotNull(composer.pickReading(buffer, "hao")), "shi"))
            assertTrue(composer.fullCandidatesForRime(fullyLocked).size > 4)
        }
    }

    @Test fun rememberedPhraseIsAvailableOnlyAfterTypingItsReading() {
        CjkConfig.doublePinyin = DoublePinyinScheme.XIAOHE
        PinyinSyllables.valid = setOf("lan", "zhou", "zi")
        CjkDictionaries.pinyin = ConversionDictionary.parse(sequenceOf(
            "lan\t岚\t900", "zhou\t舟\t900", "zi\t子\t900",
            "lanzhouzi\t兰州字\t900",
        ))
        val buffer = taps("ljvzzi")
        CjkContext.fromField("岚舟子。岚", remember = true)
        assertTrue("岚舟子" in composer.candidates(buffer, 64))
        assertTrue(composer.predictions("岚", 6).isEmpty())
        CjkDictionaries.pinyinNgrams = CjkNgrams.parse(sequenceOf("岚\t100", "风\t100", "岚\t风\t50"))
        val predictions = composer.predictions("岚", 6)
        assertTrue("风" in predictions)
        CjkContext.clear()
        assertEquals(predictions, composer.predictions("岚", 6))
    }

    @Test fun contextModelIncludesExactAlternateReadingsOnlyWhenEnabled() {
        CjkContext.fromField("上文")
        CjkConfig.doublePinyin = DoublePinyinScheme.XIAOHE
        PinyinSyllables.valid = setOf("er", "re", "zhe")
        CjkDictionaries.pinyin = ConversionDictionary.parse(sequenceOf(
            "erzhe\t\u4e8c\u8005\t90000",
            "erzhe\t\u5c14\u8005\t400",
            "rezhe\t\u70ed\u8005\t900",
        ))
        val buffer = taps("erve")
        val request = checkNotNull(composer.neuralCandidates(
            buffer, PinyinReranker.Options(includeAlternateReadings = false),
        ))
        assertEquals(listOf("\u4e8c\u8005", "\u5c14\u8005"), request.texts)
        val withAlternates = checkNotNull(composer.neuralCandidates(buffer, PinyinReranker.Options()))
        assertTrue("\u70ed\u8005" in withAlternates.texts)
        assertTrue("\u70ed\u8005" in composer.candidates(buffer))
        val readings = composer.readings(buffer)
        try {
            PinyinReranker.accept(request, floatArrayOf(-8f, -1f))
            assertEquals("\u5c14\u8005", composer.candidates(buffer).first())
            assertEquals("erzhe", composer.candidatePreview(buffer, 0))
            assertEquals(readings, composer.readings(buffer))
            PinyinReranker.clear()
            val scores = withAlternates.texts.map { if (it == "\u70ed\u8005") -1f else -8f }.toFloatArray()
            PinyinReranker.accept(withAlternates, scores)
            val alternateIndex = composer.candidates(buffer).indexOf("\u70ed\u8005")
            assertTrue(alternateIndex >= 0)
            assertEquals("rezhe", composer.candidatePreview(buffer, alternateIndex))
        } finally {
            PinyinReranker.clear()
        }
    }

    @Test fun `a rare reading does not borrow a common reading's whole phrase frequency`() {
        CjkConfig.doublePinyin = DoublePinyinScheme.XIAOHE
        PinyinSyllables.valid = setOf("man", "hua", "wo", "kan", "kuai", "de", "hui", "ji")
        CjkDictionaries.pinyin = ConversionDictionary.parse(sequenceOf(
            "man\t漫\t800", "hua\t画\t800", "manhua\t漫画\t800", "wo\t我\t900", "de\t的\t900",
            "kan\t看\t800", "kuai\t会\t500", "hui\t会\t800", "ji\t计\t800", "ji\t机\t800",
            "jihui\t机会\t800", "kuaiji\t会计\t800",
        ))
        CjkDictionaries.pinyinNgrams = CjkNgrams.parse(sequenceOf(
            "漫画\t1000", "我\t100000", "会\t10000", "看\t10000", "的\t100000", "机会\t30000", "会计\t300",
            "漫画\t我\t30", "我\t会\t600", "我\t看\t100", "会\t的\t900", "看\t的\t900",
        ))
        val buffer = taps("mjhxwokjde")
        assertEquals("漫画我看的", composer.candidates(buffer).first())
        assertEquals(buffer.length, composer.consumedForIndex(buffer, 0))
        assertEquals("会计", composer.candidates(taps("kkji")).first())
        assertTrue("会" in composer.candidates("kk", 128))
    }

    @Test fun `a repeated er key keeps its literal word ahead of a fuzzy splice`() {
        val fuzzy = CjkConfig.fuzzyPinyin
        val pairs = CjkConfig.fuzzyPinyinPairs
        val context = CjkContext.before
        try {
            CjkConfig.doublePinyin = DoublePinyinScheme.XIAOHE
            CjkConfig.doublePinyinRawLetters = true
            CjkConfig.fuzzyPinyin = true
            CjkConfig.fuzzyPinyinPairs = setOf("r-l")
            CjkContext.before = "分析"
            PinyinSyllables.valid = setOf("er", "re", "le", "zhe")
            CjkDictionaries.pinyin = ConversionDictionary.parse(sequenceOf(
                "er\t而\t800", "le\t了\t900", "zhe\t这\t800", "erzhe\t二者\t386",
            ))
            CjkDictionaries.pinyinNgrams = CjkNgrams.parse(sequenceOf(
                "分析\t1000", "了\t200000", "而\t14000", "这\t70000", "二者\t72",
                "分析\t了\t80", "了\t这\t760", "而\t这\t171",
            ))
            CjkLearning.store = CjkUserHistory(null).also { history -> repeat(28) { history.learn("pinyin", "le", "了") } }
            val buffer = taps("erve")
            val candidates = composer.candidates(buffer, 128)
            assertEquals("二者", candidates.first())
            assertEquals("erve", composer.candidatePreview(buffer, 0))
            assertTrue("了这" in candidates)
            CjkConfig.doublePinyinRawLetters = false
            assertEquals("erzhe", composer.candidatePreview(buffer, 0))
        } finally {
            CjkConfig.fuzzyPinyin = fuzzy
            CjkConfig.fuzzyPinyinPairs = pairs
            CjkContext.before = context
        }
    }

    @Test fun `an opening word can survive ambiguous taps until its common continuation`() {
        CjkConfig.doublePinyin = DoublePinyinScheme.XIAOHE
        PinyinSyllables.valid = setOf("wu", "qi", "yi")
        val competitors = "其期起气器七齐奇妻欺".toList()
        CjkDictionaries.pinyin = ConversionDictionary.parse((
            listOf("wu\t无\t700", "yiyi\t意义\t800") + competitors.map { "qi\t$it\t900" }
        ).asSequence())
        CjkDictionaries.pinyinNgrams = CjkNgrams.parse((
            listOf("无\t1000", "意义\t900") + competitors.map { "$it\t10000" } +
            listOf("其\t意义\t1", "无\t意义\t300")
        ).asSequence())

        val buffer = taps("wuyiyi")
        assertEquals("无意义", composer.candidates(buffer).first())
        assertEquals(buffer.length, composer.consumedForIndex(buffer, 0))
    }

    @Test fun `raw double pinyin displays the physical letters for the leading or selected reading`() {
        CjkConfig.doublePinyin = DoublePinyinScheme.XIAOHE
        CjkConfig.doublePinyinRawLetters = true
        val buffer = taps("nihc")
        composer.candidates(buffer)
        assertEquals("nihc", composer.candidatePreview(buffer, 0))
        val selected = composer.pickReading(buffer, "ni")!!
        assertTrue(composer.composeBuffer(selected).startsWith("ni"))
        assertEquals(0, composer.moveReadingIndex(selected, selected.length - 2, -1))
    }

    @Test fun `reading picks constrain successive syllables and backspace undoes one pick`() {
        val original = taps("nihao")
        assertTrue("ni" in composer.readings(original))
        val first = composer.pickReading(original, "ni")!!
        assertTrue("hao" in composer.readings(first))
        assertEquals("你好", composer.candidates(first).first())
        val second = composer.pickReading(first, "hao")!!
        assertTrue(composer.readings(second).isEmpty())
        assertEquals("你好", composer.candidates(second).first())
        assertEquals("nihao", composer.composeBuffer(second))
        assertEquals(first, composer.backspaceBuffer(second))
        assertNull(composer.pickReading(original, "invalid"))
    }

    @Test fun `double pinyin reading picks retain original two taps`() {
        CjkConfig.doublePinyin = DoublePinyinScheme.XIAOHE
        val original = taps("nihc")
        val first = composer.pickReading(original, "ni")!!
        assertTrue("hao" in composer.readings(first))
        val selected = composer.pickReading(first, "hao")!!
        assertEquals("你好", composer.candidates(selected).first())
        assertEquals(first, composer.backspaceBuffer(selected))
        val single = composer.pickReading(taps("ni"), "ni")!!
        assertEquals(taps("ni"), composer.backspaceBuffer(single))
    }

    @Test fun `candidate preview follows each ranked reading`() {
        val buffer = taps("ni")
        val candidates = composer.candidates(buffer, 128)
        assertEquals("ni", composer.candidatePreview(buffer, candidates.indexOf("你")))
        assertEquals("nin", composer.candidatePreview(buffer, candidates.indexOf("您")))
        assertEquals(composer.candidatePreview(buffer, 0), composer.composeBuffer(buffer))
    }

    @Test fun `Xiaohe pairs use two keys and never jianpin words`() {
        CjkConfig.doublePinyin = DoublePinyinScheme.XIAOHE
        PinyinSyllables.valid = setOf("mian", "ma", "ni", "hao")
        CjkDictionaries.pinyin = ConversionDictionary.parse(sequenceOf(
            "mian\t面\t1000", "mama\t妈妈\t10000", "nihao\t你好\t1000",
        ))
        assertTrue("\u9762" in composer.candidates(taps("m")))
        assertEquals("m", composer.composeBuffer(taps("m")))
        assertEquals("面", composer.candidates(taps("mm")).first())
        assertFalse("妈妈" in composer.candidates(taps("mm")))
        assertEquals("你好", composer.candidates(taps("nihc")).first())
        assertEquals(2, composer.consumedFor(taps("mm"), "面"))
        assertTrue("\u9762" in composer.candidates(composer.backspaceBuffer(taps("mm"))))
        assertEquals("面", composer.candidates(taps("mm'")).first())
        CjkConfig.doublePinyin = DoublePinyinScheme.OFF
        assertTrue("妈妈" in composer.candidates(taps("mm")))
    }

    @Test fun `Chinese single characters and phrases use the common dictionary`() {
        assertTrue("你" in composer.candidates(taps("ni")))
        assertEquals("你好", composer.candidates(taps("nihao")).first())
        assertEquals("中国", composer.candidates(taps("zhongguo")).first())
        assertEquals("你好世界", composer.candidates(taps("nihaoshijie")).first())
        assertTrue("你好" in composer.candidates(taps("niha")))
        assertNull(composer.missingPack)
    }

    @Test fun `jianpin accepts ambiguous initial keys and mixed full syllables`() {
        assertTrue("你好" in composer.candidates(taps("nh")))
        assertTrue("中国" in composer.candidates(taps("zg")))
        assertTrue("中国" in composer.candidates(taps("zhg")))
        assertTrue("你好" in composer.candidates(taps("nih")))
        CjkConfig.jianpin = false
        assertFalse("你好" in composer.candidates(taps("nh")))
    }

    @Test fun `both cross syllable segmentations reach the real decoder`() {
        val xian = composer.candidates(taps("xian"), 128)
        assertTrue("先" in xian)
        assertTrue("西安" in xian)
        val nine = composer.candidates(taps("nine"), 128)
        assertTrue("你呢" in nine)
        assertTrue("您饿" in nine)
        assertFalse("先" in composer.candidates(taps("xi'an"), 128))
    }

    @Test fun `prefix commit and backspace count keys rather than decoded letters`() {
        val buffer = taps("nihao")
        val choices = composer.candidates(buffer, 128)
        val index = choices.indexOf("你")
        assertTrue(index >= 0)
        assertEquals(2, composer.consumedForIndex(buffer, index))
        assertEquals(2, composer.consumedFor(buffer, "你"))
        assertTrue("好" in composer.candidates(buffer.substring(2)))
        assertEquals(taps("niha"), composer.backspaceBuffer(buffer))
        assertEquals("", composer.backspaceBuffer(taps("n")))
        assertEquals("", composer.backspaceBuffer(""))
    }

    @Test fun `preview and enter never expose internal key symbols`() {
        assertEquals("nihao", composer.composeBuffer(taps("nihao")))
        assertEquals("nihao", composer.typedReading(taps("nihao")))
        CjkDictionaries.pinyin = ConversionDictionary.EMPTY
        assertTrue(composer.candidates(taps("ni")).isEmpty())
        assertEquals("bu", composer.composeBuffer(taps("ni")))
        assertNotNull(composer.missingPack)
    }

    @Test fun `explicit popup letters constrain only their own position`() {
        val buffer = composer.bufferKey("n", null) + composer.bufferKey("u", "ui")
        assertEquals("n", buffer.take(1))
        assertTrue("你" in composer.candidates(buffer))
        assertEquals("ni", composer.bufferKey("ni", "bn"))
    }

    @Test fun `user choices are shared with ordinary Pinyin and invalidate ranking`() {
        val history = CjkUserHistory(null)
        CjkLearning.store = history
        val buffer = taps("ni")
        val index = composer.candidates(buffer, 128).indexOf("尼")
        assertTrue(index >= 0)
        composer.learnChoice(buffer, index)
        assertEquals(1, history.countFor("pinyin", "ni", "尼"))
        assertEquals("尼", composer.candidates(buffer).first())
        assertEquals("尼", PinyinComposer.candidates("ni").first())
        CjkLearning.enabled = false
        composer.learnChoice(buffer, composer.candidates(buffer).indexOf("尼"))
        assertEquals(1, history.countFor("pinyin", "ni", "尼"))
    }

    @Test fun `candidate menu uses existing Pinyin history`() {
        CjkLearning.store = CjkUserHistory(null)
        val buffer = taps("ni")
        val index = composer.candidates(buffer).indexOf("尼")
        composer.adjustChoice(buffer, index, CandidateAdjustment.BLOCK)
        assertFalse("尼" in composer.candidates(buffer))
        assertFalse("尼" in PinyinComposer.candidates("ni"))
    }

    @Test fun `ordinary Pinyin T9 and English Compact retain their composer`() {
        val han = ScriptRegistry[ScriptId.HAN]
        assertSame(PinyinComposer, composerFor(han, ComposerType.PINYIN))
        assertSame(T9PinyinComposer, composerFor(han, ComposerType.T9_PINYIN))
        assertSame(NoComposer, BuiltInLayouts.COMPACT.resolvedComposer())
        assertTrue("你好" in PinyinComposer.candidates("nihao"))
        assertTrue("你好" in T9PinyinComposer.candidates(T9Pinyin.encode("nihao")))
        assertEquals("q", NoComposer.bufferKey("q", "qw"))
    }

    @Test fun `Chinese layout reuses all keys and is offered by the language picker`() {
        val layout = BuiltInLayouts.COMPACT_PINYIN
        assertSame(CompactPinyinComposer, layout.resolvedComposer())
        val originalRows = BuiltInLayouts.COMPACT.layers.getValue(LayoutLayer.LETTERS.key).rows
        val changedRows = layout.layers.getValue(LayoutLayer.LETTERS.key).rows
        fun normalize(rows: List<List<com.wasimaster.wmkeyboard.core.layout.Key>>) = rows.map { row ->
            row.map { key ->
                val baseLabel = when (key.role) {
                    com.wasimaster.wmkeyboard.core.layout.KeyRole.Comma -> ","
                    com.wasimaster.wmkeyboard.core.layout.KeyRole.Period -> "."
                    else -> key.label
                }
                key.copy(label = baseLabel, width = 1f, hint = null, longPress = emptyList())
            }
        }
        assertEquals(normalize(originalRows), normalize(changedRows))
        assertEquals(listOf(10f, 9f, 10f, 10f), changedRows.map { row -> row.sumOf { it.width.toDouble() }.toFloat() })
        assertEquals("12", changedRows[0][0].hint)
        assertEquals("@#", changedRows[1][0].hint)
        assertEquals(1f, changedRows[1].last().width)
        assertEquals(1.5f, changedRows[2].first().width)
        assertEquals(BuiltInLayouts.COMPACT.tabletExpand, layout.tabletExpand)
        assertEquals("zh", layout.langId)
        assertTrue(layout.id in LanguageRegistry.byId("zh").layoutIds)
        val rows = layout.layers.getValue(LayoutLayer.LETTERS.key).rows
        assertEquals(listOf(5, 5, 4), rows.take(3).map { row -> row.count { it.letters != null || it.output in listOf("l", "m") } })
    }
}
