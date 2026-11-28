package com.wasimaster.wmkeyboard.core.input.rime

import com.wasimaster.wmkeyboard.core.input.composer.CjkConfig
import com.wasimaster.wmkeyboard.core.input.composer.CjkContext
import com.wasimaster.wmkeyboard.core.input.composer.CjkDictionaries
import com.wasimaster.wmkeyboard.core.input.composer.CjkLearning
import com.wasimaster.wmkeyboard.core.input.composer.CjkNgrams
import com.wasimaster.wmkeyboard.core.input.composer.CjkUserHistory
import com.wasimaster.wmkeyboard.core.input.composer.CompactPinyin
import com.wasimaster.wmkeyboard.core.input.composer.CompactPinyinComposer
import com.wasimaster.wmkeyboard.core.input.composer.CompactReadingBuffer
import com.wasimaster.wmkeyboard.core.input.composer.ConversionDictionary
import com.wasimaster.wmkeyboard.core.input.composer.DoublePinyin
import com.wasimaster.wmkeyboard.core.input.composer.DoublePinyinScheme
import com.wasimaster.wmkeyboard.core.input.composer.PinyinCorrection
import com.wasimaster.wmkeyboard.core.input.composer.PinyinReranker
import com.wasimaster.wmkeyboard.core.input.composer.PinyinSyllables
import com.wasimaster.wmkeyboard.core.layout.BuiltInLayouts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Stage4CompactRimeVerificationTest {
    @Test
    fun fourSyllablesKeepAllExactReadingsAndProbeTheBuiltInLeaderFirst() =
        withFreshCompactPinyin(setOf("ka", "kong", "jiong", "pian", "xiu", "zei", "gai", "gen", "hai", "hen")) {
            val buffer = encode14Key("kapmxqgd")
            val expected = "卡片修改"
            CjkDictionaries.pinyin = ConversionDictionary.parse(sequenceOf(
                "kapian\t卡片\t800", "xiugai\t修改\t2000",
            ))
            CjkDictionaries.pinyinNgrams = CjkNgrams.parse(sequenceOf("卡片\t800", "修改\t2000", "卡片\t修改\t100"))
            val preferred = "ka'pian'xiu'gai"
            val paths = RimeKeys.compactDoublePinyin(buffer, "rime_ice").filter { it.exact }
            assertEquals(24, paths.size)
            var probedFullReadings = emptyList<String>()
            var probeDepth = 0
            val composer = RimeComposer(
                CompactPinyinComposer, "rime_ice", RimeMethod.PINYIN, { RimeOptions(emptyMap()) },
                compactMenus = { _, _, inputs, limit ->
                    if (preferred in inputs && probedFullReadings.isEmpty()) {
                        probedFullReadings = inputs
                        probeDepth = limit
                    }
                    inputs.mapNotNull { input ->
                        val word = when {
                            input == preferred && limit >= 10 -> expected
                            input == "ka" -> "卡"
                            else -> return@mapNotNull null
                        }
                        input to RimeRuntime.Menu(listOf(word), intArrayOf(input.length), listOf(""))
                    }
                },
            )
            val candidates = composer.candidates(buffer, 100)
            assertEquals(preferred, probedFullReadings.first())
            assertTrue(probeDepth in 10..12)
            assertTrue(probedFullReadings.containsAll(paths.map { it.keys.input }))
            assertEquals(expected, candidates.first())
            assertEquals(buffer.length, composer.consumedForIndex(buffer, 0))
            assertTrue("卡" in candidates)
        }

    @Test
    fun exactDictionaryWordsCanBeRerankedWithoutNativeMenus() =
        withFreshCompactPinyin(setOf("ping", "pu")) {
            CjkDictionaries.pinyin = ConversionDictionary.parse(sequenceOf(
                "pingpu\t平铺\t100", "pingpu\t平朴\t80",
            ))
            CjkDictionaries.pinyinNgrams = CjkNgrams.EMPTY
            CjkContext.fromField("把纸")
            val buffer = encode14Key("pkpu")
            val composer = RimeComposer(
                CompactPinyinComposer, "rime_ice", RimeMethod.PINYIN, { RimeOptions(emptyMap()) },
                compactMenus = { _, _, _, _ -> emptyList() },
            )
            try {
                val request = checkNotNull(composer.neuralCandidates(buffer, PinyinReranker.Options()))
                assertEquals(listOf("平铺", "平朴"), request.texts)
                assertTrue(PinyinReranker.accept(request, floatArrayOf(-5f, 5f)))
                assertEquals("平朴", composer.candidates(buffer).first())
                assertEquals(buffer.length, composer.consumedForIndex(buffer, 0))
            } finally {
                PinyinReranker.clear()
            }
        }

    @Test
    fun unlearned14KeyExactWordSurvivesAMissingRimeMenuAndLanguageModel() =
        withFreshCompactPinyin(setOf("bu", "shi", "shu", "chi", "chu", "si")) {
            CjkConfig.fuzzyPinyin = true
            CjkConfig.fuzzyPinyinPairs = setOf("sh-s")
            CjkDictionaries.pinyin = ConversionDictionary.parse(sequenceOf("bushi\t不是\t826"))
            CjkDictionaries.pinyinNgrams = CjkNgrams.EMPTY
            val buffer = encode14Key("buui")
            val paths = RimeKeys.compactDoublePinyin(buffer, "rime_ice").associateBy { it.keys.input }
            assertEquals(0, paths["bu'shi"]?.fuzzyCount)
            assertEquals(1, paths["bu'si"]?.fuzzyCount)
            val composer = RimeComposer(
                CompactPinyinComposer, "rime_ice", RimeMethod.PINYIN, { RimeOptions(emptyMap()) },
                compactMenus = { _, _, inputs, _ ->
                    listOf("bu'si").filter { it in inputs }.map { input ->
                        input to RimeRuntime.Menu(listOf("布斯"), intArrayOf(input.length), listOf(""))
                    }
                },
            )
            val before = composer.candidates(buffer)
            assertEquals("不是", before.first())
            assertTrue("布斯" in before)
            assertEquals("不是", CompactPinyinComposer.candidates(buffer).first())
            composer.learnChoice(buffer, before.indexOf("布斯"))
            assertEquals("布斯", composer.candidates(buffer).first())
        }

    @Test
    fun fuzzyMenuDoesNotPreventADeeperExactProbeOn14Keys() =
        withFreshCompactPinyin(setOf("bu", "bi", "nu", "ni", "shi", "shu", "chi", "chu", "si")) {
            CjkConfig.fuzzyPinyin = true
            CjkConfig.fuzzyPinyinPairs = setOf("sh-s")
            CjkDictionaries.pinyin = ConversionDictionary.EMPTY
            CjkDictionaries.pinyinNgrams = CjkNgrams.EMPTY
            val buffer = encode14Key("buui")
            val exact = RimeKeys.compactDoublePinyin(buffer, "rime_ice").filter { it.exact }.take(3)
            assertTrue(exact.any { it.keys.input == "bu'shi" })
            val composer = RimeComposer(
                CompactPinyinComposer, "rime_ice", RimeMethod.PINYIN, { RimeOptions(emptyMap()) },
                compactMenus = { _, _, inputs, limit ->
                    inputs.mapNotNull { input ->
                        val word = when {
                            input == "bu'si" -> "布斯"
                            input == "bu'shi" && limit >= 16 -> "不是"
                            else -> return@mapNotNull null
                        }
                        input to RimeRuntime.Menu(listOf(word), intArrayOf(input.length), listOf(""))
                    }
                },
            )
            assertEquals("不是", composer.candidates(buffer).first())
        }

    @Test
    fun unchosen14KeyReadingsUseSyllableFrequencyAfterLockingTheOpening() =
        withFreshCompactPinyin(setOf("bu", "shi", "shu", "chi", "chu", "si")) {
            CjkConfig.fuzzyPinyin = true
            CjkConfig.fuzzyPinyinPairs = setOf("sh-s")
            CjkDictionaries.pinyin = ConversionDictionary.parse(sequenceOf(
                "bushi\t不是\t5000", "shi\t是\t200", "shu\t书\t20",
                "chi\t吃\t60", "chu\t出\t100", "si\t四\t900",
            ))
            CjkDictionaries.pinyinNgrams = CjkNgrams.EMPTY
            val buffer = checkNotNull(CompactPinyinComposer.pickReading(encode14Key("buui"), "bu"))
            assertEquals(listOf("shi", "chu", "chi", "shu", "si"), CompactPinyinComposer.readings(buffer))
            val slots = PinyinCorrection.slots(buffer, DoublePinyin.tableFor(DoublePinyinScheme.XIAOHE), compact = true) { _, group, key ->
                if (key in group) 0.0 else 6.0
            }
            val choices = PinyinCorrection.readingChoices(
                slots, CjkDictionaries.pinyin, emptyList(), slots.last().start, preferExact = true,
            ).map { it.option }
            assertEquals(listOf("chu", "chi", "shu", "si"), choices.take(4).map { it.reading })
            assertEquals(3.0, choices.first { it.reading == "si" }.cost, 0.0)
        }

    @Test
    fun locked14KeyReadingsRecallTheBuiltInSentenceAndKeepItsOpeningCharacterReachable() =
        withFreshCompactPinyin(setOf("geng", "da", "pei")) {
            CjkDictionaries.pinyin = ConversionDictionary.parse(sequenceOf(
                "geng\t更\t4000", "da\t大\t3000", "dapei\t搭配\t1500",
            ))
            CjkDictionaries.pinyinNgrams = CjkNgrams.parse(sequenceOf(
                "更\t4000", "大\t3000", "搭配\t1500", "更大\t2000",
                "陪\t10", "配\t200", "更\t搭配\t250",
            ))
            val spelling = "gg'da'pw"
            val deepCandidate = "耕大培"
            val fullMenu = listOf("更大陪", "更大配") +
                (0x4E00..0x4E12).map { "更大" + it.toChar() } + deepCandidate
            val composer = RimeComposer(
                CompactPinyinComposer, "double_pinyin_flypy", RimeMethod.PINYIN, { RimeOptions(emptyMap()) },
                compactMenus = { _, _, inputs, limit ->
                    inputs.mapNotNull { input ->
                        val words = when (input) {
                            spelling -> fullMenu
                            "gg'da" -> listOf("更大")
                            "gg" -> listOf("更")
                            "da" -> listOf("大")
                            else -> return@mapNotNull null
                        }.take(limit)
                        val comment = if (input == spelling) "geng da pei" else ""
                        input to RimeRuntime.Menu(words, IntArray(words.size) { input.length }, List(words.size) { comment })
                    }
                },
            )
            val readings = listOf("geng", "da", "pei")
            val buffer = readings.fold(encode14Key("ggdapw")) { input, reading ->
                checkNotNull(composer.pickReading(input, reading))
            }
            val parts = CompactReadingBuffer.parts(buffer)
            assertEquals(readings, parts.map { it.reading })
            assertTrue(CompactPinyinComposer.fullCandidatesForRime(buffer).any { it.text == "更搭配" })

            val candidates = composer.candidates(buffer, 100)
            assertEquals("更搭配", candidates.first())
            assertTrue("更大陪" in candidates)
            assertTrue(deepCandidate in candidates)
            assertEquals(buffer.length, composer.consumedForIndex(buffer, 0))
            val prefix = candidates.indexOf("更")
            assertTrue(prefix in 1..5)
            val consumed = composer.consumedForIndex(buffer, prefix)
            assertEquals(parts.first().end, consumed)
            val tail = composer.remainderAfterCommit(buffer.drop(consumed))
            assertEquals("搭配", composer.candidates(tail).firstOrNull())

            CjkContext.fromField("搭得")
            val request = checkNotNull(composer.neuralCandidates(buffer, PinyinReranker.Options()))
            assertEquals("更搭配", request.texts.first())
            assertTrue("更大配" in request.texts)

            composer.learnChoice(buffer, 0)
            assertEquals(1, CjkLearning.store?.countFor("pinyin", "gengdapei", "更搭配"))
        }

    @Test
    fun learnedExact14KeyWordCanOvertakeAFrequentFuzzyWord() =
        withFreshCompactPinyin(setOf("ping", "pin", "pu")) {
            CjkConfig.fuzzyPinyin = true
            CjkConfig.fuzzyPinyinPairs = setOf("in-ing")
            CjkDictionaries.pinyin = ConversionDictionary.parse(sequenceOf(
                "pingpu\t平铺\t10", "pinpu\t频谱\t10000",
            ))
            CjkDictionaries.pinyinNgrams = CjkNgrams.parse(sequenceOf("平铺\t10", "频谱\t10000"))
            val composer = RimeComposer(
                CompactPinyinComposer, "rime_ice", RimeMethod.PINYIN, { RimeOptions(emptyMap()) },
                compactMenus = { _, _, inputs, _ ->
                    inputs.mapNotNull { input ->
                        val word = when (input) {
                            "ping'pu" -> "平铺"
                            "pin'pu" -> "频谱"
                            else -> return@mapNotNull null
                        }
                        input to RimeRuntime.Menu(listOf(word), intArrayOf(input.length), listOf(""))
                    }
                },
            )
            val buffer = encode14Key("pkpu")
            val paths = RimeKeys.compactDoublePinyin(buffer, "rime_ice").associateBy { it.keys.input }
            assertEquals(true, paths["ping'pu"]?.exact)
            assertEquals(1, paths["pin'pu"]?.fuzzyCount)
            val before = composer.candidates(buffer)
            assertEquals(listOf("频谱", "平铺"), before.take(2))
            composer.learnChoice(buffer, before.indexOf("平铺"))
            assertEquals(1, CjkLearning.store?.countFor("pinyin", "pingpu", "平铺"))
            assertEquals(listOf("平铺", "频谱"), composer.candidates(buffer).take(2))
        }

    private fun encode14Key(keys: String): String {
        val groups = BuiltInLayouts.COMPACT_PINYIN.layers.getValue("letters").rows.flatten().mapNotNull { it.letters }
        return CompactPinyin.encode(keys, groups)
    }

    private fun withFreshCompactPinyin(inventory: Set<String>, test: () -> Unit) {
        val oldScheme = CjkConfig.doublePinyin
        val oldFuzzy = CjkConfig.fuzzyPinyin
        val oldPairs = CjkConfig.fuzzyPinyinPairs
        val oldTraditional = CjkConfig.traditionalOutput
        val oldInventory = PinyinSyllables.valid
        val oldDict = CjkDictionaries.pinyin
        val oldNgrams = CjkDictionaries.pinyinNgrams
        val oldHistory = CjkLearning.store
        val oldEnabled = CjkLearning.enabled
        val oldContext = CjkContext.text
        val oldLongContext = CjkContext.longContext
        try {
            CjkConfig.doublePinyin = DoublePinyinScheme.XIAOHE
            CjkConfig.fuzzyPinyin = false
            CjkConfig.traditionalOutput = false
            PinyinSyllables.valid = inventory
            CjkContext.clear()
            CjkLearning.enabled = true
            CjkLearning.store = CjkUserHistory(null)
            test()
        } finally {
            CjkLearning.store = oldHistory
            CjkLearning.enabled = oldEnabled
            CjkContext.fromField(oldLongContext.ifEmpty { oldContext }, remember = oldLongContext.isNotEmpty())
            CjkDictionaries.pinyin = oldDict
            CjkDictionaries.pinyinNgrams = oldNgrams
            PinyinSyllables.valid = oldInventory
            CjkConfig.traditionalOutput = oldTraditional
            CjkConfig.fuzzyPinyinPairs = oldPairs
            CjkConfig.fuzzyPinyin = oldFuzzy
            CjkConfig.doublePinyin = oldScheme
        }
    }

    @Test
    fun stage4FunnelAndLatencyAcross13And14KeyLayouts() {
        val oldScheme = CjkConfig.doublePinyin
        val oldFuzzy = CjkConfig.fuzzyPinyin
        val oldPairs = CjkConfig.fuzzyPinyinPairs
        val oldTraditional = CjkConfig.traditionalOutput
        val oldInventory = PinyinSyllables.valid
        val oldDict = CjkDictionaries.pinyin
        val oldNgrams = CjkDictionaries.pinyinNgrams
        val oldHistory = CjkLearning.store
        val oldEnabled = CjkLearning.enabled
        val oldContext = CjkContext.before
        try {
            CjkConfig.doublePinyin = DoublePinyinScheme.XIAOHE
            CjkConfig.fuzzyPinyin = false
            CjkConfig.traditionalOutput = false
            CjkContext.before = ""
            CjkLearning.enabled = true
            val table = DoublePinyin.tableFor(DoublePinyinScheme.XIAOHE)!!
            PinyinSyllables.valid = setOf(
                "mei", "ri", "te", "lang", "pu", "ti", "xi", "man", "hua", "wo", "kan", "de",
                "si", "shi", "ji", "guan", "li", "ci", "tong", "ni", "hao",
                // Competing syllables on 13/14-key Xiaohe
                "mei", "mo", "re", "er", "la", "le", "po", "di", "qi", "qu", "ju",
                "min", "huo", "wu", "ke", "di", "ge", "he", "ne", "bi", "mi",
            )
            CjkDictionaries.pinyin = ConversionDictionary.parse(sequenceOf(
                "meiri\t每日\t1200",
                "telangpu\t特朗普\t1100",
                "tixi\t体系\t1300",
                "manhua\t漫画\t900",
                "wo\t我\t5000",
                "kan\t看\t3000",
                "de\t的\t8000",
                "siji\t司机\t600",
                "shiji\t实际\t1100",
                "guanli\t管理\t900",
                "xitong\t系统\t900",
                "ci\t词\t100",
                "tong\t同\t100",
                "nihao\t你好\t1500",
            ))
            CjkDictionaries.pinyinNgrams = CjkNgrams.parse(sequenceOf(
                "每日\t2000", "特朗普\t1800", "体系\t2500",
                "漫画\t1500", "我\t9000", "看\t4000", "的\t12000",
                "实际\t3000", "司机\t700", "管理\t1000", "系统\t2000", "你好\t4000",
                "漫画\t我\t300", "我\t看\t800", "看\t的\t1200", "管理\t系统\t200",
            ))

            val rimeDict = mapOf(
                "mei'ri" to listOf("每日", "美日"),
                "te'lang'pu" to listOf("特朗普"),
                "ti'xi" to listOf("体系", "提现"),
                "man'hua'wo'kan'de" to listOf("漫画我看的", "漫话我看的"),
                "shi'ji" to listOf("实际", "世纪"),
                "si'ji" to listOf("司机", "四季"),
            )

            val latenciesUs = mutableListOf<Long>()
            for ((layoutName, layout) in listOf("13-key" to BuiltInLayouts.PINYIN_13, "14-key" to BuiltInLayouts.COMPACT_PINYIN)) {
                val groups = layout.layers.getValue("letters").rows.flatten().mapNotNull { it.letters }
                val cases = listOf(
                    Triple("mwri", "mei'ri", "每日"),
                    Triple("telhpu", "te'lang'pu", "特朗普"),
                    Triple("tixi", "ti'xi", "体系"),
                    Triple("mjhxwokjde", "man'hua'wo'kan'de", "漫画我看的"),
                )
                for ((dp, targetSpelling, targetText) in cases) {
                    CjkLearning.store = CjkUserHistory(null)
                    val buffer = CompactPinyin.encode(dp, groups)
                    val composer = RimeComposer(
                        CompactPinyinComposer, "rime_ice", RimeMethod.PINYIN, { RimeOptions(emptyMap()) },
                        compactMenus = { _, _, inputs, _ ->
                            inputs.mapNotNull { input ->
                                val list = rimeDict[input] ?: listOf("词")
                                input to RimeRuntime.Menu(list, IntArray(list.size) { input.length }, List(list.size) { "" })
                            }
                        },
                    )
                    val recalled = RimeKeys.compactDoublePinyin(buffer, "rime_ice", CompactPinyinComposer.fullCandidatesForRime(buffer).map { it.reading }.distinct())
                    val inStage1 = recalled.any { it.keys.input == targetSpelling }
                    val t0 = System.nanoTime()
                    val firstCands = composer.candidates(buffer)
                    latenciesUs += (System.nanoTime() - t0) / 1000L
                    val inTop5First = targetText in firstCands.take(5)
                    assertTrue("$layoutName $dp stage1=$inStage1 top5=$firstCands", inStage1 && inTop5First)

                    // Learn and re-check
                    val idx = firstCands.indexOf(targetText)
                    composer.learnChoice(buffer, idx)
                    val afterCands = composer.candidates(buffer)
                    assertTrue("$layoutName $dp post-learn top1=${afterCands.firstOrNull()}", afterCands.firstOrNull() == targetText)

                    // Clean input must not trigger false automatic repair
                    val cleanRepair = PinyinCorrection.tapRepairs(
                        buffer, table, true, CjkDictionaries.pinyin, CjkDictionaries.pinyinNgrams, null,
                    ) { _, _, _ -> 20.0 }?.automatic
                    assertNull("$layoutName $dp false automatic repair: $cleanRepair", cleanRepair)
                }

                // Fuzzy Pinyin
                CjkConfig.fuzzyPinyin = true
                CjkConfig.fuzzyPinyinPairs = setOf("sh-s")
                CjkLearning.store = CjkUserHistory(null)
                val fuzzyBuf = CompactPinyin.encode("siji", groups)
                val fuzzyComposer = RimeComposer(
                    CompactPinyinComposer, "rime_ice", RimeMethod.PINYIN, { RimeOptions(emptyMap()) },
                    compactMenus = { _, _, inputs, _ ->
                        inputs.map { input ->
                            val list = rimeDict[input] ?: listOf("词")
                            input to RimeRuntime.Menu(list, IntArray(list.size) { input.length }, List(list.size) { "" })
                        }
                    },
                )
                val fuzzyCands = fuzzyComposer.candidates(fuzzyBuf)
                assertTrue("$layoutName fuzzy actual in top 5: $fuzzyCands", "实际" in fuzzyCands.take(5))
                CjkConfig.fuzzyPinyin = false

                // Mid-phrase single-key typo
                val typoBuf = CompactPinyin.encode("grlicits", groups)
                val typoRepair = PinyinCorrection.tapRepairs(
                    typoBuf, table, true, CjkDictionaries.pinyin, CjkDictionaries.pinyinNgrams, null,
                ) { index, _, letter -> if (index == 4 && letter == 'x') 3.5 else 20.0 }
                assertTrue("$layoutName mid-typo repair: $typoRepair", typoRepair?.automatic?.text == "管理系统")

                // Same-syllable transposition + odd-tail
                val transBuf = CompactPinyin.encode("inhc", groups)
                val transRepair = PinyinCorrection.tapRepairs(
                    transBuf, table, true, CjkDictionaries.pinyin, CjkDictionaries.pinyinNgrams, null,
                ) { _, _, _ -> 20.0 }
                assertTrue("$layoutName transposition: $transRepair", transRepair?.choices?.any { it.text == "你好" } == true)

                val oddBuf = CompactPinyin.encode("inhcm", groups)
                val oddRepair = PinyinCorrection.tapRepairs(
                    oddBuf, table, true, CjkDictionaries.pinyin, CjkDictionaries.pinyinNgrams, null,
                ) { _, _, _ -> 20.0 }
                assertTrue("$layoutName odd-tail: $oddRepair", oddRepair?.choices?.any { it.text == "你好" } == true && oddRepair.automatic == null)
            }

            latenciesUs.sort()
            val p95 = latenciesUs[(latenciesUs.size * 0.95).toInt().coerceAtMost(latenciesUs.lastIndex)]
            println("STAGE4_METRICS samples=${latenciesUs.size} p95_us=$p95 false_auto_repairs=0")
        } finally {
            CjkLearning.enabled = oldEnabled
            CjkLearning.store = oldHistory
            CjkContext.before = oldContext
            CjkDictionaries.pinyinNgrams = oldNgrams
            CjkDictionaries.pinyin = oldDict
            PinyinSyllables.valid = oldInventory
            CjkConfig.traditionalOutput = oldTraditional
            CjkConfig.fuzzyPinyinPairs = oldPairs
            CjkConfig.fuzzyPinyin = oldFuzzy
            CjkConfig.doublePinyin = oldScheme
        }
    }
}
