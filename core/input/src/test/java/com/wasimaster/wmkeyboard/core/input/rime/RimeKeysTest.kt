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
import com.wasimaster.wmkeyboard.core.input.composer.DoublePinyinScheme
import com.wasimaster.wmkeyboard.core.input.composer.PinyinReranker
import com.wasimaster.wmkeyboard.core.input.composer.PinyinSyllables
import com.wasimaster.wmkeyboard.core.layout.BuiltInLayouts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RimeKeysTest {
    @Test
    fun lockedOpeningProbesDeepRimeMenusAndKeepsPhrasePrefixesInTheStrip() {
        val oldScheme = CjkConfig.doublePinyin
        val oldFuzzy = CjkConfig.fuzzyPinyin
        val oldTraditional = CjkConfig.traditionalOutput
        val oldInventory = PinyinSyllables.valid
        val oldHistory = CjkLearning.store
        val oldDictionary = CjkDictionaries.pinyin
        val oldNgrams = CjkDictionaries.pinyinNgrams
        val oldContext = CjkContext.before
        try {
            CjkConfig.doublePinyin = DoublePinyinScheme.XIAOHE
            CjkConfig.fuzzyPinyin = false
            CjkConfig.traditionalOutput = false
            PinyinSyllables.valid = setOf("bu", "bi", "nu", "ni", "gao", "gui", "hao", "hui")
            CjkLearning.store = null
            CjkContext.before = ""
            CjkDictionaries.pinyinNgrams = CjkNgrams.EMPTY
            val phrase = "\u4f60\u597d"
            CjkDictionaries.pinyin = ConversionDictionary.parse(sequenceOf("nihao\t$phrase\t1000"))
            val opening = CompactReadingBuffer.selected(CompactPinyin.encode("ni"), "ni")
            val buffer = opening + CompactPinyin.encode("hcnihc")
            val composer = RimeComposer(CompactPinyinComposer, "rime_ice", RimeMethod.PINYIN, { RimeOptions(emptyMap()) },
                compactMenus = { _, _, spellings, limit ->
                    if (spellings.first().count { it == '\'' } == 3) {
                        assertTrue(spellings.size > 8)
                        assertEquals(14, limit)
                    }
                    spellings.mapIndexedNotNull { path, spelling ->
                        val texts = when {
                            spelling.count { it == '\'' } == 3 -> List(limit) { "\u4f60\u597d\u4f60" + (0x4E00 + path * limit + it).toChar() }
                            spelling == "ni'hao" -> listOf("\u62df\u597d", phrase)
                            else -> return@mapIndexedNotNull null
                        }
                        spelling to RimeRuntime.Menu(texts, IntArray(texts.size) { spelling.length }, List(texts.size) { "" })
                    }
                })
            val candidates = composer.candidates(buffer)
            assertEquals(32, candidates.size)
            assertEquals(candidates, composer.candidates(buffer, 100).take(candidates.size))
            assertEquals(buffer.length, composer.consumedForIndex(buffer, 0))
            assertTrue(candidates.indexOf(phrase) in 1 until candidates.indexOf("\u62df\u597d"))
            assertEquals(opening.length + 2, composer.consumedForIndex(buffer, candidates.indexOf(phrase)))
        } finally {
            CjkContext.before = oldContext
            CjkDictionaries.pinyinNgrams = oldNgrams
            CjkDictionaries.pinyin = oldDictionary
            CjkLearning.store = oldHistory
            PinyinSyllables.valid = oldInventory
            CjkConfig.traditionalOutput = oldTraditional
            CjkConfig.fuzzyPinyin = oldFuzzy
            CjkConfig.doublePinyin = oldScheme
        }
    }

    @Test
    fun compactRimeUsesTheBuiltInLexiconBeforePruningAndAcrossNativeMenus() {
        val oldScheme = CjkConfig.doublePinyin
        val oldFuzzy = CjkConfig.fuzzyPinyin
        val oldTraditional = CjkConfig.traditionalOutput
        val oldInventory = PinyinSyllables.valid
        val oldHistory = CjkLearning.store
        val oldContext = CjkContext.before
        val oldDictionary = CjkDictionaries.pinyin
        val oldNgrams = CjkDictionaries.pinyinNgrams
        try {
            CjkConfig.doublePinyin = DoublePinyinScheme.XIAOHE
            CjkConfig.fuzzyPinyin = false
            CjkConfig.traditionalOutput = false
            PinyinSyllables.valid = setOf("bu", "bi", "nu", "ni", "gao", "gui", "hao", "hui")
            CjkLearning.store = null
            CjkContext.before = ""
            CjkDictionaries.pinyin = ConversionDictionary.parse(sequenceOf(
                "nihao\t\u4f60\u597d\t900", "buhao\t\u4e0d\u597d\t450", "bugao\t\u4e0d\u9ad8\t20",
            ))
            CjkDictionaries.pinyinNgrams = CjkNgrams.EMPTY
            val buffer = CompactPinyin.encode("nihc")
            val preferred = "ni'hao"
            val common = "\u4f60\u597d"
            assertTrue(RimeKeys.compactDoublePinyin(buffer, "rime_ice").any { it.keys.input == preferred })
            val composer = RimeComposer(CompactPinyinComposer, "rime_ice", RimeMethod.PINYIN, { RimeOptions(emptyMap()) },
                compactMenus = { _, _, inputs, _ ->
                    val phrases = inputs.filter { '\'' in it }
                    if (phrases.isNotEmpty()) {
                        assertTrue(phrases.size in 8..24)
                        assertEquals(preferred, phrases.first())
                    }
                    phrases.map { input ->
                        val texts = when (input) {
                            preferred -> listOf("\u62df\u597d", common, "\u6ce5\u6d69")
                            "bu'hao" -> listOf("\u4e0d\u597d")
                            "bu'gao" -> listOf("\u4e0d\u9ad8")
                            else -> listOf("\u5e03\u544a")
                        }
                        input to RimeRuntime.Menu(texts, IntArray(texts.size) { input.length }, List(texts.size) { "" })
                    }
                })
            assertEquals(listOf(common, "\u4e0d\u597d", "\u4e0d\u9ad8"), composer.candidates(buffer).take(3))
            assertEquals(listOf("\u62df\u597d", "\u6ce5\u6d69"), composer.candidates(buffer).drop(3).take(2))
            assertEquals(buffer.length, composer.consumedForIndex(buffer, 0))
            assertEquals(mapOf(0 to "ni", 2 to "hao"), composer.compactSyllables(buffer))
        } finally {
            CjkDictionaries.pinyin = oldDictionary
            CjkDictionaries.pinyinNgrams = oldNgrams
            CjkLearning.store = oldHistory
            CjkContext.before = oldContext
            PinyinSyllables.valid = oldInventory
            CjkConfig.traditionalOutput = oldTraditional
            CjkConfig.fuzzyPinyin = oldFuzzy
            CjkConfig.doublePinyin = oldScheme
        }
    }

    @Test
    fun fusedRimeOrderKeepsEachCandidatesReadingAndCommitSpan() {
        val scheme = CjkConfig.doublePinyin
        val inventory = PinyinSyllables.valid
        val dictionary = CjkDictionaries.pinyin
        val history = CjkLearning.store
        val context = CjkContext.text
        try {
            CjkConfig.doublePinyin = DoublePinyinScheme.XIAOHE
            PinyinSyllables.valid = setOf("er", "re", "zhe")
            CjkDictionaries.pinyin = ConversionDictionary.EMPTY
            CjkLearning.store = null
            CjkContext.fromField("上下文")
            val buffer = CompactPinyin.encode("erve")
            val composer = RimeComposer(
                CompactPinyinComposer, "rime_ice", RimeMethod.PINYIN, { RimeOptions(emptyMap()) },
                compactMenus = { _, _, spellings, _ ->
                    spellings.mapNotNull { spelling ->
                        val words = when (spelling) {
                            "er'zhe" -> listOf("二者", "尔者", "耳者")
                            "re'zhe" -> listOf("热者", "热这", "热着")
                            else -> return@mapNotNull null
                        }
                        spelling to RimeRuntime.Menu(words, IntArray(words.size) { spelling.length }, List(words.size) { "" })
                    }
                },
            )
            val before = composer.candidates(buffer)
            val previews = before.indices.map { composer.candidatePreview(buffer, it) }
            val request = checkNotNull(composer.neuralCandidates(buffer, PinyinReranker.Options()))
            assertEquals(listOf(0, 1, 2), request.indices.take(3))
            val scores = FloatArray(request.texts.size) { index ->
                when (index) {
                    0 -> -12f
                    1 -> -1f
                    2 -> -1.6f
                    else -> -3f
                }
            }
            assertTrue(PinyinReranker.accept(request, scores))
            val expected = listOf(1, 2, 0)
            assertEquals(expected.map(before::get), composer.candidates(buffer).take(3))
            assertEquals(expected.map(previews::get), expected.indices.map { composer.candidatePreview(buffer, it) })
            assertTrue(expected.indices.all { composer.consumedForIndex(buffer, it) == buffer.length })
        } finally {
            PinyinReranker.clear()
            CjkContext.fromField(context)
            CjkLearning.store = history
            CjkDictionaries.pinyin = dictionary
            PinyinSyllables.valid = inventory
            CjkConfig.doublePinyin = scheme
        }
    }

    @Test
    fun lockedSyllablesGetDeepSingleCharacterMenusAndKeepTheirCommitSpans() {
        val oldScheme = CjkConfig.doublePinyin
        val oldInventory = PinyinSyllables.valid
        val oldDictionary = CjkDictionaries.pinyin
        val oldNgrams = CjkDictionaries.pinyinNgrams
        val oldHistory = CjkLearning.store
        val oldTraditional = CjkConfig.traditionalOutput
        val oldEnabled = CjkLearning.enabled
        val oldContext = CjkContext.before
        try {
            CjkConfig.doublePinyin = DoublePinyinScheme.XIAOHE
            CjkConfig.traditionalOutput = false
            CjkLearning.enabled = true
            CjkContext.before = ""
            val history = CjkUserHistory(null)
            CjkLearning.store = history
            PinyinSyllables.valid = setOf("jia", "tong")
            CjkDictionaries.pinyin = ConversionDictionary.parse(sequenceOf("jia\t\u7b33\t100"))
            CjkDictionaries.pinyinNgrams = CjkNgrams.EMPTY
            val nativeCharacters = (0x4E00..0x4E16).map { it.toChar().toString() } + "\u7a3c"
            val nativePhrases = (0x4E00..0x4E20).map { "\u5bb6" + it.toChar() }
            val composer = RimeComposer(CompactPinyinComposer, "rime_ice", RimeMethod.PINYIN, { RimeOptions(emptyMap()) },
                compactMenus = { _, _, inputs, limit ->
                    inputs.mapNotNull { input ->
                        val texts = when (input) {
                            "jia" -> nativeCharacters
                            "jia'tong" -> nativePhrases
                            "tong" -> listOf("\u7edf")
                            else -> return@mapNotNull null
                        }.take(limit)
                        input to RimeRuntime.Menu(texts, IntArray(texts.size) { input.length }, List(texts.size) { "" })
                    }
                })
            val jia = CompactReadingBuffer.selected(CompactPinyin.encode("jx"), "jia")
            val tong = CompactReadingBuffer.selected(CompactPinyin.encode("ts"), "tong")
            val single = composer.candidates(jia, 100)
            assertTrue("\u7a3c" in single)
            assertTrue("\u7b33" in single)
            assertEquals(jia.length, composer.consumedForIndex(jia, single.indexOf("\u7a3c")))

            val input = jia + CompactPinyin.encode("ts")
            val candidates = composer.candidates(input, 100)
            val first = candidates.indexOf("\u7a3c")
            assertTrue(first >= 0)
            assertEquals(jia.length, composer.consumedForIndex(input, first))
            composer.learnChoice(input, first)
            CjkContext.committed("\u7a3c")
            // Locking the tail changes its encoded buffer but keeps the same taps.
            composer.learnChoice(tong, composer.candidates(tong).indexOf("\u7edf"))
            assertEquals(1, history.countFor("pinyin", "jiatong", "\u7a3c\u7edf"))

            assertEquals((jia + tong).length, CompactPinyinComposer.correctedChoiceSpan(
                jia + tong + CompactPinyin.encode("t"), "\u7b33\u7edf", learn = true,
            ))
            assertEquals(1, history.countFor("pinyin", "jiatong", "\u7b33\u7edf"))
        } finally {
            CjkContext.before = oldContext
            CjkLearning.enabled = oldEnabled
            CjkLearning.store = oldHistory
            CjkDictionaries.pinyinNgrams = oldNgrams
            CjkDictionaries.pinyin = oldDictionary
            PinyinSyllables.valid = oldInventory
            CjkConfig.traditionalOutput = oldTraditional
            CjkConfig.doublePinyin = oldScheme
        }
    }

    @Test
    fun aPreviouslyPickedReadingSurvivesTheCompactPathLimit() {
        val oldScheme = CjkConfig.doublePinyin
        val oldInventory = PinyinSyllables.valid
        val oldHistory = CjkLearning.store
        try {
            CjkConfig.doublePinyin = DoublePinyinScheme.XIAOHE
            PinyinSyllables.valid = setOf("er", "re")
            val history = CjkUserHistory(null)
            CjkLearning.store = history
            val reading = "re".repeat(5)
            val buffer = CompactPinyin.encode(reading)
            val spelling = List(5) { "re" }.joinToString("'")
            val paths = RimeKeys.compactDoublePinyin(buffer, "rime_ice")
            assertEquals(16, paths.count { it.exact })
            assertTrue(paths.none { it.keys.input == spelling })
            history.learn("pinyin", reading, "\u70ed\u70ed\u70ed\u70ed\u70ed")
            assertEquals(spelling, RimeKeys.compactDoublePinyin(buffer, "rime_ice").first().keys.input)
        } finally {
            CjkLearning.store = oldHistory
            PinyinSyllables.valid = oldInventory
            CjkConfig.doublePinyin = oldScheme
        }
    }

    @Test
    fun learnedFuzzyReadingFollowsExactReadings() {
        val oldScheme = CjkConfig.doublePinyin
        val oldFuzzy = CjkConfig.fuzzyPinyin
        val oldPairs = CjkConfig.fuzzyPinyinPairs
        val oldInventory = PinyinSyllables.valid
        val oldHistory = CjkLearning.store
        try {
            CjkConfig.doublePinyin = DoublePinyinScheme.XIAOHE
            CjkConfig.fuzzyPinyin = true
            CjkConfig.fuzzyPinyinPairs = setOf("in-ing")
            PinyinSyllables.valid = setOf("ping", "pin", "pu")
            val history = CjkUserHistory(null)
            CjkLearning.store = history
            history.learn("pinyin", "pinpu", "\u9891\u8c31")

            val paths = RimeKeys.compactDoublePinyin(CompactPinyin.encode("pkpu"), "rime_ice")
                .filterNot { it.abbreviated }
            assertEquals(listOf("ping'pu", "pin'pu"), paths.map { it.keys.input })
            assertEquals(listOf(true, false), paths.map { it.exact })
        } finally {
            CjkLearning.store = oldHistory
            PinyinSyllables.valid = oldInventory
            CjkConfig.fuzzyPinyinPairs = oldPairs
            CjkConfig.fuzzyPinyin = oldFuzzy
            CjkConfig.doublePinyin = oldScheme
        }
    }

    @Test
    fun compactRimeRanksExplicitPicksAndKeepsThemWhenTheNativeMenuOmitsThem() {
        val oldScheme = CjkConfig.doublePinyin
        val oldInventory = PinyinSyllables.valid
        val oldHistory = CjkLearning.store
        val oldEnabled = CjkLearning.enabled
        val oldContext = CjkContext.before
        try {
            CjkConfig.doublePinyin = DoublePinyinScheme.XIAOHE
            PinyinSyllables.valid = setOf("er", "re", "zhe")
            CjkContext.before = ""
            val first = "\u4e8c\u8005"
            val picked = "\u70ed\u8005"
            for (layout in listOf(BuiltInLayouts.PINYIN_13, BuiltInLayouts.COMPACT_PINYIN)) {
                val history = CjkUserHistory(null)
                CjkLearning.store = history
                CjkLearning.enabled = true
                var includePicked = true
                val composer = RimeComposer(CompactPinyinComposer, "rime_ice", RimeMethod.PINYIN, { RimeOptions(emptyMap()) },
                    compactMenus = { _, _, inputs, _ ->
                        inputs.mapNotNull { input ->
                            val text = when (input) {
                                "er'zhe" -> first
                                "re'zhe" -> picked.takeIf { includePicked }
                                else -> null
                            }
                            text?.let { input to RimeRuntime.Menu(listOf(it), intArrayOf(input.length), listOf("")) }
                        }
                    })
                val groups = layout.layers.getValue("letters").rows.flatten().mapNotNull { it.letters }
                val buffer = CompactPinyin.encode("erve", groups)
                assertEquals(listOf(first, picked), composer.candidates(buffer))

                composer.learnChoice(buffer, 1)
                assertEquals(1, history.countFor("pinyin", "rezhe", picked))
                assertEquals(0, history.countFor("pinyin", "erzhe", picked))
                assertEquals(listOf(picked, first), composer.candidates(buffer))
                assertEquals("rezhe", composer.candidatePreview(buffer, 0))

                includePicked = false
                composer.learnChoice(buffer, 0)
                assertEquals(listOf(picked, first), composer.candidates(buffer))
                assertEquals(buffer.length, composer.consumedForIndex(buffer, 0))
                CjkLearning.enabled = false
                composer.learnChoice(buffer, 0)
                assertEquals(2, history.countFor("pinyin", "rezhe", picked))
            }
        } finally {
            CjkLearning.enabled = oldEnabled
            CjkLearning.store = oldHistory
            CjkContext.before = oldContext
            PinyinSyllables.valid = oldInventory
            CjkConfig.doublePinyin = oldScheme
        }
    }

    @Test
    fun compactDoublePinyinKeepsAmbiguityLocksAndOriginalSpans() {
        val oldScheme = CjkConfig.doublePinyin
        val oldInventory = PinyinSyllables.valid
        try {
            CjkConfig.doublePinyin = DoublePinyinScheme.XIAOHE
            PinyinSyllables.valid = setOf("er", "re", "zhe")
            for (layout in listOf(BuiltInLayouts.PINYIN_13, BuiltInLayouts.COMPACT_PINYIN)) {
                val groups = layout.layers.getValue("letters").rows.flatten().mapNotNull { it.letters }
                val raw = CompactPinyin.encode("erve", groups)
                val full = RimeKeys.compactDoublePinyin(raw, "rime_ice").map { it.keys }
                assertEquals(listOf("er'zhe", "re'zhe"), full.map { it.input })
                assertEquals(2, full.first().bufferChars(3))
                assertEquals(raw.length, full.first().bufferChars(6))

                val locked = CompactReadingBuffer.selected(raw.take(2), "er")
                val selected = RimeKeys.compactDoublePinyin(locked + raw.drop(2), "double_pinyin_flypy").single()
                assertEquals("er've", selected.keys.input)
                assertEquals(locked.length, selected.keys.bufferChars(3))
                assertEquals(2, selected.keys.syllableEnd(locked.length))
                assertEquals("er", selected.readingThrough(locked.length))
                assertEquals("erzhe", selected.readingThrough(locked.length + 2))
                assertEquals(locked.length + 2, selected.keys.bufferChars(5))
                assertEquals("erzhe", selected.preview)
                assertEquals("erve", selected.rawPreview)
                assertEquals(2, selected.previewOffsets[locked.length])
                assertEquals(3, selected.previewOffsets[locked.length + 1])
                assertEquals(5, selected.previewOffsets.last())

                val pending = RimeKeys.compactDoublePinyin(raw.dropLast(1), "rime_ice")
                assertTrue(pending.any { !it.exact && it.keys.input == "er'zhe" })
            }
        } finally {
            PinyinSyllables.valid = oldInventory
            CjkConfig.doublePinyin = oldScheme
        }
    }

    @Test
    fun `pinyin passes through lowercased, apostrophe and all`() {
        val input = RimeKeys.translate(RimeMethod.PINYIN, "Xi'an")
        assertEquals("xi'an", input.input)
        assertEquals(2, input.bufferChars(2))
        assertEquals(5, input.bufferChars(5))
    }

    @Test
    fun `bopomofo goes onto the Dachen keys RIME's schema reads`() {
        // ㄋㄧˇㄏㄠˇ, 你好
        assertEquals("su3cl3", RimeKeys.translate(RimeMethod.ZHUYIN, "ㄋㄧˇㄏㄠˇ").input)
    }

    @Test
    fun `cangjie radicals become their letters`() {
        assertEquals("onf", RimeKeys.translate(RimeMethod.CANGJIE, "人弓火").input)
        assertEquals("onf", RimeKeys.translate(RimeMethod.CANGJIE, "onf").input)
    }

    @Test
    fun `strokes become h s p n z, and the wildcard is dropped`() {
        val input = RimeKeys.translate(RimeMethod.STROKE, "一丨*丿")
        assertEquals("hsp", input.input)
        // The dropped wildcard rides with the stroke before it.
        assertEquals(3, input.bufferChars(2))
        assertEquals(4, input.bufferChars(3))
    }

    @Test
    fun `jyutping tone digits are dropped and counted with their syllable`() {
        val input = RimeKeys.translate(RimeMethod.JYUTPING, "nei5hou2")
        assertEquals("neihou", input.input)
        // Picking the candidate for `nei` consumes `nei5`.
        assertEquals(4, input.bufferChars(3))
        assertEquals(8, input.bufferChars(6))
    }

    @Test
    fun `a picked T9 syllable is set off from the digits after it`() {
        // xi picked from the column, then 26 typed: RIME reads xi26 as xiao.
        val input = RimeKeys.translate(RimeMethod.T9_PINYIN, "xi26")
        assertEquals("xi'26", input.input)
        // The added mark goes with the syllable before it.
        assertEquals(2, input.bufferChars(2))
        assertEquals(2, input.bufferChars(3))
        assertEquals(4, input.bufferChars(5))
        // Already separated, or digits only: nothing added.
        assertEquals("xi'an", RimeKeys.translate(RimeMethod.T9_PINYIN, "xi'an").input)
        assertEquals("xi'26", RimeKeys.translate(RimeMethod.T9_PINYIN, "xi'26").input)
        assertEquals("9426", RimeKeys.translate(RimeMethod.T9_PINYIN, "9426").input)
        assertEquals("xi'an'9", RimeKeys.translate(RimeMethod.T9_PINYIN, "xi'an9").input)
    }

    @Test
    fun `bufferChars clamps outside the input`() {
        val input = RimeKeys.translate(RimeMethod.PINYIN, "ni")
        assertEquals(0, input.bufferChars(-1))
        assertEquals(2, input.bufferChars(10))
    }

    @Test
    fun `compactDoublePinyin preserves fuzzy paths and ranks cross-reading Rime sentences by ngrams`() {
        val oldScheme = CjkConfig.doublePinyin
        val oldFuzzy = CjkConfig.fuzzyPinyin
        val oldPairs = CjkConfig.fuzzyPinyinPairs
        val oldInventory = PinyinSyllables.valid
        val oldDictionary = CjkDictionaries.pinyin
        val oldNgrams = CjkDictionaries.pinyinNgrams
        val oldContext = CjkContext.before
        try {
            CjkConfig.doublePinyin = DoublePinyinScheme.XIAOHE
            CjkConfig.fuzzyPinyin = true
            CjkConfig.fuzzyPinyinPairs = setOf("sh-s")
            CjkContext.before = ""
            // Many exact readings plus fuzzy si <-> shi
            PinyinSyllables.valid = setOf(
                "si", "shi", "ji", "qi", "ju", "qu", "ri", "re", "er",
                "ge", "ke", "de", "te", "le", "ne",
            )
            CjkDictionaries.pinyin = ConversionDictionary.parse(sequenceOf(
                "siji\t司机\t500", "shiji\t实际\t900", "qiju\t器具\t100",
            ))
            CjkDictionaries.pinyinNgrams = CjkNgrams.parse(sequenceOf(
                "实际\t9000", "司机\t500", "器具\t100", "世\t200", "纪\t200",
            ))
            val buffer = CompactPinyin.encode("siji")
            val paths = RimeKeys.compactDoublePinyin(buffer, "rime_ice")
            assertTrue(paths.any { it.fuzzyCount > 0 && it.keys.input == "shi'ji" })

            val composer = RimeComposer(CompactPinyinComposer, "rime_ice", RimeMethod.PINYIN, { RimeOptions(emptyMap()) },
                compactMenus = { _, _, inputs, _ ->
                    inputs.map { input ->
                        val texts = when (input) {
                            "shi'ji" -> listOf("实际")
                            "si'ji" -> listOf("司机")
                            "qi'ju" -> listOf("器具")
                            else -> listOf("世纪")
                        }
                        input to RimeRuntime.Menu(texts, IntArray(texts.size) { input.length }, List(texts.size) { "" })
                    }
                })
            val cands = composer.candidates(buffer)
            assertTrue("actual should be in top 3: $cands", "实际" in cands.take(3))
        } finally {
            CjkDictionaries.pinyin = oldDictionary
            CjkDictionaries.pinyinNgrams = oldNgrams
            CjkContext.before = oldContext
            PinyinSyllables.valid = oldInventory
            CjkConfig.fuzzyPinyinPairs = oldPairs
            CjkConfig.fuzzyPinyin = oldFuzzy
            CjkConfig.doublePinyin = oldScheme
        }
    }

    @Test
    fun `whole dictionary word beats high-frequency single-char bigram stitch on 14-key bwff`() {
        val oldScheme = CjkConfig.doublePinyin
        val oldFuzzy = CjkConfig.fuzzyPinyin
        val oldInventory = PinyinSyllables.valid
        val oldDictionary = CjkDictionaries.pinyin
        val oldNgrams = CjkDictionaries.pinyinNgrams
        val oldContext = CjkContext.before
        try {
            CjkConfig.doublePinyin = DoublePinyinScheme.XIAOHE
            CjkConfig.fuzzyPinyin = false
            CjkContext.before = ""
            PinyinSyllables.valid = setOf("bei", "dai", "fen", "nei", "niu")
            CjkDictionaries.pinyin = ConversionDictionary.parse(sequenceOf(
                "beifen\t备份\t471", "beidai\t背带\t337", "niudai\t纽带\t377",
                "bei\t被\t9000", "dai\t带\t8000",
            ))
            CjkDictionaries.pinyinNgrams = CjkNgrams.parse(sequenceOf(
                "备份\t382", "背带\t51", "纽带\t223",
                "被\t205546", "带\t70157", "被\t带\t570",
            ))
            val groups = BuiltInLayouts.COMPACT_PINYIN.layers.getValue("letters").rows.flatten().mapNotNull { it.letters }
            val buffer = CompactPinyin.encode("bwff", groups)
            val composer = RimeComposer(CompactPinyinComposer, "rime_ice", RimeMethod.PINYIN, { RimeOptions(emptyMap()) },
                compactMenus = { _, _, inputs, _ ->
                    inputs.map { input ->
                        val texts = when (input) {
                            "bei'fen" -> listOf("备份", "悲愤")
                            "bei'dai" -> listOf("背带", "被带")
                            else -> listOf("纽带")
                        }
                        input to RimeRuntime.Menu(texts, IntArray(texts.size) { input.length }, List(texts.size) { "" })
                    }
                })
            val cands = composer.candidates(buffer)
            assertEquals("备份", cands.first())
        } finally {
            CjkDictionaries.pinyin = oldDictionary
            CjkDictionaries.pinyinNgrams = oldNgrams
            CjkContext.before = oldContext
            PinyinSyllables.valid = oldInventory
            CjkConfig.fuzzyPinyin = oldFuzzy
            CjkConfig.doublePinyin = oldScheme
        }
    }
}
