package com.wasimaster.wmkeyboard.core.input.rime

import com.wasimaster.wmkeyboard.core.input.composer.CjkConfig
import com.wasimaster.wmkeyboard.core.input.composer.CjkContext
import com.wasimaster.wmkeyboard.core.input.composer.CjkDictionaries
import com.wasimaster.wmkeyboard.core.input.composer.CjkLearning
import com.wasimaster.wmkeyboard.core.input.composer.CjkNgrams
import com.wasimaster.wmkeyboard.core.input.composer.CjkUserHistory
import com.wasimaster.wmkeyboard.core.input.composer.CompactPinyin
import com.wasimaster.wmkeyboard.core.input.composer.CompactPinyinComposer
import com.wasimaster.wmkeyboard.core.input.composer.ConversionDictionary
import com.wasimaster.wmkeyboard.core.input.composer.DoublePinyin
import com.wasimaster.wmkeyboard.core.input.composer.DoublePinyinScheme
import com.wasimaster.wmkeyboard.core.input.composer.PinyinCorrection
import com.wasimaster.wmkeyboard.core.input.composer.PinyinSyllables
import com.wasimaster.wmkeyboard.core.layout.BuiltInLayouts
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Stage4CompactRimeVerificationTest {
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
