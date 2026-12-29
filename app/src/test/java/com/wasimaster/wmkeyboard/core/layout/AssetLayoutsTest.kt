package com.wasimaster.wmkeyboard.core.layout

import com.wasimaster.wmkeyboard.core.input.composer.CompactPinyin
import com.wasimaster.wmkeyboard.core.input.composer.Kana
import com.wasimaster.wmkeyboard.core.script.ComposerType
import com.wasimaster.wmkeyboard.core.script.IndicSyllable
import com.wasimaster.wmkeyboard.core.script.LanguageRegistry
import com.wasimaster.wmkeyboard.core.script.ScriptId
import com.wasimaster.wmkeyboard.ime.keySpelling
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The guardrail the JSON asset layouts have instead of the compiler the Kotlin
 * [BuiltInLayouts] enjoy: every shipped `.wmlayout.json` under `assets/layouts`
 * must parse as a layout file, need **zero** repairs (a repair means the file is
 * wrong, not just old), be safe to enable, and name a language the registry
 * knows. A typo in one of these files would otherwise ship a broken keyboard for
 * that language and be caught only on a device.
 *
 * The files are read from disk rather than through an [android.content.res.AssetManager]
 * (which needs a device), the same way the emoji-catalog test reaches the
 * shipped catalog.
 */
class AssetLayoutsTest {

    private val layoutFiles: List<File> =
        File("src/main/assets/layouts")
            .listFiles { f -> f.name.endsWith(".${LayoutFile.FILE_EXTENSION}") }
            .orEmpty()
            .sortedBy { it.name }

    @Test
    fun `there are asset layouts to check`() {
        assertTrue("no asset layouts found under assets/layouts", layoutFiles.isNotEmpty())
    }

    @Test
    fun `every asset layout parses and needs no repair`() {
        for (file in layoutFiles) {
            val imported = LayoutFile.decode(file.readText())
            assertNotNull("${file.name} is not a valid layout file", imported)
            assertEquals(
                "${file.name} needed repairs: ${imported!!.repairNotes}",
                emptyList<LayoutMessage>(),
                imported.repairNotes,
            )
        }
    }

    @Test
    fun `every asset layout is safe to enable`() {
        for (file in layoutFiles) {
            val layout = LayoutFile.decode(file.readText())!!.layout
            assertTrue(
                "${file.name} (${layout.id}) cannot be enabled: " +
                    validateLayout(layout).filter { it.severity == LayoutSeverity.BLOCKING },
                layout.canBeEnabled(),
            )
        }
    }

    /**
     * Only the T9 keypads and the handwriting pads carry the field, so every other file gets the
     * default. Pinned because flipping that default would opt 1,259 layouts out of
     * the tablet grid in one edit, and nothing else would notice.
     */
    @Test
    fun `every asset layout opts in to tablet expansion`() {
        for (file in layoutFiles) {
            val layout = LayoutFile.decode(file.readText())!!.layout
            // The T9 keypads opt out, as builtin_t9 does: widening a keypad
            // with Tab, caps lock and a mirrored shift makes it neither.
            if (layout.layers.values.any { layer -> layer.rows.flatten().any { it.isAmbiguous() } }) continue
            // The handwriting pads opt out too (d9ebd3087): the letters page is
            // a drawing surface over one row of punctuation, not a key grid.
            if (layout.handwriting) continue
            assertTrue("${file.name} opted out of tablet expansion", layout.tabletExpand)
        }
    }

    @Test
    fun `every asset layout names a known language`() {
        for (file in layoutFiles) {
            val layout = LayoutFile.decode(file.readText())!!.layout
            assertTrue(
                "${file.name} has a blank langId",
                layout.langId.isNotBlank(),
            )
            assertTrue(
                "${file.name} names langId '${layout.langId}', which the registry does not know",
                LanguageRegistry.byId(layout.langId) !== LanguageRegistry.GENERIC,
            )
        }
    }

    /**
     * The Languages screen shows the layouts on a language's list, so one on no
     * list can't be turned on (Unexpected Keyboard's QWERTY shipped that way),
     * and the layout's own language picks the dictionary, so the two have to
     * agree.
     */
    @Test
    fun `every asset layout is listed under its own language`() {
        val listedUnder = LanguageRegistry.all
            .flatMap { lang -> lang.layoutIds.map { id -> id to lang.id } }
            .groupBy({ it.first }, { it.second })
        val offenders = layoutFiles
            .map { LayoutFile.decode(it.readText())!!.layout }
            .filter { listedUnder[it.id] != listOf(it.langId) }
            .map { "${it.id}: ${it.langId}, listed under ${listedUnder[it.id].orEmpty()}" }
        assertEquals(emptyList<String>(), offenders)
    }

    @Test
    fun `BEKL adds historical Bulgarian letters and symbol holds`() {
        val layout = LayoutFile.decode(
            layoutFiles.first { it.name == "bg_bekl.${LayoutFile.FILE_EXTENSION}" }.readText(),
        )!!.layout
        assertEquals("bg", layout.langId)
        assertEquals("asset_bg_bekl", layout.id)
        val rows = layout.layers.getValue("letters").rows
        assertEquals(listOf(11, 11, 11, 6), rows.map { it.size })
        assertEquals("ѣ", rows[2][4].label)
        assertTrue("ѭ" in rows[2][2].longPress)
        assertTrue("ѫ" in rows[2][3].longPress)
        assertTrue("ѝ" in rows[0][2].longPress)
        assertTrue("@" in rows[1][0].longPress)
        assertTrue("€" in rows[1][2].longPress)
        assertTrue(AssetLayouts.BG_BEKL_ID in LanguageRegistry.byId("bg").layoutIds)
    }

    @Test
    fun `the japanese flick layout carries flick arms and a kana-variant key`() {
        val file = layoutFiles.first { it.name == "ja_flick.${LayoutFile.FILE_EXTENSION}" }
        val keys = LayoutFile.decode(file.readText())!!.layout
            .layers.values.flatMap { it.rows.flatten() }
        // The あ key flicks to the other vowels of its row.
        val a = keys.first { it.label == "あ" }
        assertEquals("い", a.flick[FlickDirection.LEFT])
        assertEquals("う", a.flick[FlickDirection.UP])
        assertEquals("お", a.flick[FlickDirection.DOWN])
        // Tapping it again steps through the row too, the keitai way.
        assertEquals(listOf("い", "う", "え", "お"), a.multitap.take(4))
        // A flick types its arm alone, with no cycle left to step.
        assertTrue(a.flickKey(FlickDirection.LEFT)!!.multitap.isEmpty())
        // The 小゛゜ key cycles small/dakuten forms.
        assertTrue(
            "the flick pad has no kana-variant key",
            keys.any { it.action == KeyAction.KanaVariant },
        )
    }

    @Test
    fun `japanese godan has its vowels down one side and every letter on a key or arm`() {
        val file = layoutFiles.first { it.name == "ja_godan.${LayoutFile.FILE_EXTENSION}" }
        val layout = LayoutFile.decode(file.readText())!!.layout
        val rows = layout.layers.values.flatMap { it.rows }
        val keys = rows.flatten()
        assertEquals(ComposerType.ROMAJI, layout.composer)
        assertEquals(
            listOf("a", "i", "u", "e", "o"),
            rows.map { row -> row.first { it.action == KeyAction.Text }.label },
        )
        val reachable = keys.filter { it.action == KeyAction.Text }
            .flatMap { listOf(it.label) + it.flick.values }
            .filter { it.length == 1 }
            .map { it[0] }
            .toSet()
        assertEquals(emptyList<Char>(), ('a'..'z').filterNot { it in reachable })
        // Dakuten by its own consonant, small kana by the x prefix, or the key.
        assertEquals("g", keys.first { it.label == "k" }.flick[FlickDirection.RIGHT])
        assertEquals("x", keys.first { it.label == "y" }.flick[FlickDirection.UP])
        assertTrue(keys.any { it.action == KeyAction.KanaVariant })
    }

    @Test
    fun `japanese 50 keys has a key per kana and holds every marked form`() {
        val file = layoutFiles.first { it.name == "ja_50keys.${LayoutFile.FILE_EXTENSION}" }
        val layout = LayoutFile.decode(file.readText())!!.layout
        val rows = layout.layers.values.flatMap { it.rows }
        val keys = rows.flatten()
        assertEquals(ComposerType.ROMAJI, layout.composer)
        val gojuon = "あいうえおかきくけこさしすせそたちつてとなにぬねのはひふへほまみむめもやゆよらりるれろわをん"
        val faces = keys.map { it.label }.toSet()
        assertEquals(emptyList<Char>(), gojuon.filterNot { it.toString() in faces }.toList())
        for (kana in gojuon) {
            val held = keys.first { it.label == kana.toString() }.longPress
            assertEquals(
                "$kana is missing a form on hold",
                emptyList<Char>(),
                Kana.markedForms(kana).filterNot { it.toString() in held }.toList(),
            )
        }
        assertTrue(keys.any { it.action == KeyAction.KanaVariant })
        // The widened り, み, れ and め stand in for the empty slots of the や
        // column, so every column stays lined up only if the rows stay level.
        assertEquals(1, rows.map { row -> row.sumOf { it.width.toDouble() } }.distinct().size)
    }

    @Test
    fun `godan and 50 keys are offered on the japanese screen`() {
        val offered = LanguageRegistry.byId("ja").layoutIds
        assertTrue(AssetLayouts.JA_GODAN_ID in offered)
        assertTrue(AssetLayouts.JA_50KEYS_ID in offered)
    }

    @Test
    fun `the english flick layout reaches every letter from nine keys`() {
        // Issue #410: a MessagEase-style 3×3 board. The centre letters plus the
        // flick arms cover the alphabet; o carries all eight corners and edges.
        val file = layoutFiles.first { it.name == "en_flick.${LayoutFile.FILE_EXTENSION}" }
        val keys = LayoutFile.decode(file.readText())!!.layout
            .layers.values.flatMap { it.rows.flatten() }
        val o = keys.first { it.label == "o" }
        assertEquals(FlickDirection.entries.toSet(), o.flick.keys)
        assertEquals("q", o.flick[FlickDirection.UP_LEFT])
        val reachable = keys.filter { it.action == KeyAction.Text }
            .flatMap { listOf(it.output ?: it.label) + it.flick.values }
            .flatMap { it.toList() }
            .toSet()
        assertEquals(emptyList<Char>(), ('a'..'z').filterNot { it in reachable })
    }

    @Test
    fun `the t9 pinyin layout maps letter groups to keypad digits`() {
        val file = layoutFiles.first { it.name == "zh_pinyin_t9.${LayoutFile.FILE_EXTENSION}" }
        val keys = LayoutFile.decode(file.readText())!!.layout
            .layers.values.flatMap { it.rows.flatten() }
        // The pad types digits; the letters are only the label. 6=MNO, 4=GHI, 2=ABC
        // is what makes 64 → ni and 426 → hao.
        assertEquals("6", keys.first { it.label == "MNO" }.output)
        assertEquals("4", keys.first { it.label == "GHI" }.output)
        assertEquals("2", keys.first { it.label == "ABC" }.output)
        assertEquals("9", keys.first { it.label == "WXYZ" }.output)
        // 分词 types the apostrophe the segmenter treats as a forced boundary.
        assertEquals("'", keys.first { it.label == "分词" }.output)
        // Every letter group 2-9 is present exactly once.
        val digits = keys.mapNotNull { it.output }.filter { it.length == 1 && it[0].isDigit() }
        assertEquals(listOf("2", "3", "4", "5", "6", "7", "8", "9"), digits.sorted())
        // The left column lists syllables while typing and punctuation otherwise
        // (#635), three rows tall like a 九宫格 pad's.
        val column = keys.single { it.action == KeyAction.ReadingColumn }
        assertEquals(3, column.rowSpan)
        assertTrue("，" in column.longPress && "。" in column.longPress)
    }

    @Test
    fun `the 14-key pinyin layout puts QWERTY's letters two to a key`() {
        val board = LayoutFile.decode(
            layoutFiles.first { it.name == "zh_pinyin_14key.${LayoutFile.FILE_EXTENSION}" }.readText(),
        )!!.layout
        assertEquals(AssetLayouts.ZH_PINYIN_14KEY_ID, board.id)
        assertEquals(ComposerType.COMPACT_PINYIN, board.composer)
        assertTrue(board.id in LanguageRegistry.byId("zh").layoutIds)
        assertFalse(board.tabletExpand)
        val keys = board.layers.values.flatMap { it.rows.flatten() }
        // The same keys the composer reads, in the same order.
        val letters = keys.filter { it.label.isNotEmpty() && it.label.all { c -> c in 'A'..'Z' } && it.action == KeyAction.Text }
        assertEquals(CompactPinyin.GROUPS, letters.map { it.label.lowercase() })
        for (key in letters) {
            val set = key.label.lowercase()
            // A tap types the first letter, and any other is on the hold.
            assertEquals(set.take(1), key.output)
            if (set.length == 1) continue
            assertEquals(set, key.letters)
            assertEquals(key, key.withLetters(set))
            assertTrue(key.label, set.all { it.toString() in key.longPress })
            assertFalse("${key.label}'s corner shows one of its letters", key.longPress.first() in set)
        }
        // Every digit can be held for, as on the Pinyin layout's top row.
        assertEquals(('0'..'9').toList(), letters.flatMap { it.longPress }.filter { it[0].isDigit() }.map { it[0] }.sorted())
        assertEquals("'", keys.single { it.label == "'词" }.output)
        assertTrue(keys.none { it.action == KeyAction.Shift })
        val column = keys.single { it.action == KeyAction.ReadingColumn }
        assertEquals(3, column.rowSpan)
        // The rows line up, with the column in the first three of them.
        val widths = board.layers.values.single().rows.map { row -> row.sumOf { it.width.toDouble() } }
        assertEquals(widths[0], widths[1] + column.width, 0.001)
        assertEquals(widths[0], widths[2] + column.width, 0.001)
        assertEquals(widths[0], widths[3], 0.001)
    }

    @Test
    fun `clearflow pinyin has every pinyin letter on the clearflow grid`() {
        fun layout(name: String) = LayoutFile.decode(
            layoutFiles.first { it.name == "$name.${LayoutFile.FILE_EXTENSION}" }.readText(),
        )!!.layout
        fun letters(spec: LayoutSpec) =
            spec.layers.values.flatMap { it.rows.flatten() }.map { it.label }.filter { it.length == 1 && it[0] in 'a'..'z' }
        val board = layout("zh_pinyin_clearflow")
        assertEquals(ComposerType.PINYIN, board.composer)
        assertEquals(('a'..'z').map { it.toString() }, letters(board).sorted())
        // The same letters as ClearFlow, on the same keys.
        assertEquals(letters(layout("en_clearflow")), letters(board))
        val keys = board.layers.values.flatMap { it.rows.flatten() }
        val separator = keys.single { it.label == "'词" }
        assertEquals("'", separator.output)
        assertEquals(2, separator.rowSpan)
        assertTrue(keys.none { it.action == KeyAction.Shift })
        assertTrue(AssetLayouts.ZH_PINYIN_CLEARFLOW_ID in LanguageRegistry.byId("zh").layoutIds)
    }

    @Test
    fun `the cantonese romanisations are listed with their own composers`() {
        val ids = LanguageRegistry.byId("yue").layoutIds
        assertEquals(AssetLayouts.YUE_JYUTPING_ID, ids.first())
        for ((name, id, type) in listOf(
            Triple("yue_yale", AssetLayouts.YUE_YALE_ID, ComposerType.YALE),
            Triple("yue_cantonese_pinyin", AssetLayouts.YUE_CANTONESE_PINYIN_ID, ComposerType.CANTONESE_PINYIN),
        )) {
            val layout = LayoutFile.decode(
                layoutFiles.first { it.name == "$name.${LayoutFile.FILE_EXTENSION}" }.readText(),
            )!!.layout
            assertEquals(id, layout.id)
            assertEquals(type, layout.composer)
            assertTrue(id in ids)
        }
    }

    @Test
    fun `the pinyin apostrophe key holds the simplified-traditional switch`() {
        val file = layoutFiles.first { it.name == "zh_pinyin.${LayoutFile.FILE_EXTENSION}" }
        val key = LayoutFile.decode(file.readText())!!.layout
            .layers.values.flatMap { it.rows.flatten() }
            .first { it.label == "'词" }
        // #962: a hold and release flips the script, so the switch comes
        // before the backtick, and the tap still types the boundary mark.
        assertEquals("'", key.output)
        assertEquals(listOf(KeyAction.HanScript), key.actionAlternates.map { it.action })
        assertEquals(0, key.actionAlternatesAt)
        assertFalse(KeyAction.HanScript.canRepeatOnHold())
    }

    @Test
    fun `the zhuyin layout carries the full bopomofo alphabet and its tone marks`() {
        val file = layoutFiles.first { it.name == "zh_zhuyin.${LayoutFile.FILE_EXTENSION}" }
        val layout = LayoutFile.decode(file.readText())!!.layout
        val typed = layout.layers.values.flatMap { it.rows.flatten() }
            .filter { it.action == KeyAction.Text }
            .map { it.output ?: it.label }
        // All 37 bopomofo symbols must be reachable, or some syllable becomes
        // untypeable — ㄅ through ㄦ is the contiguous Unicode block.
        val bopomofo = ('ㄅ'..'ㄩ').toSet()
        val missing = bopomofo.filter { it.toString() !in typed }
        assertTrue("bopomofo with no key: $missing", missing.isEmpty())
        // Tones 2/3/4 and the neutral tone; tone 1 is unmarked by design.
        for (tone in listOf("ˊ", "ˇ", "ˋ", "˙")) {
            assertTrue("no key types tone mark $tone", tone in typed)
        }
        // Standard 大千 positions: first key of each symbol row.
        val rows = layout.layers.getValue("letters").rows
        assertEquals("ㄅ", rows[0].first().label)
        assertEquals("ㄆ", rows[1].first().label)
        assertEquals("ㄇ", rows[2].first().label)
        assertEquals("ㄈ", rows[3].first().label)
    }

    @Test
    fun `the cangjie layouts carry all 25 radicals and type their letters`() {
        for (name in listOf("zh_cangjie", "zh_cangjie_quick")) {
            val file = layoutFiles.first { it.name == "$name.${LayoutFile.FILE_EXTENSION}" }
            val keys = LayoutFile.decode(file.readText())!!.layout
                .layers.values.flatMap { it.rows.flatten() }
                .filter { it.action == KeyAction.Text && it.output != null }
            // Cangjie's alphabet is a-y: 25 radicals, no z. A missing one makes
            // every character spelled with it untypeable.
            assertEquals(
                "$name does not cover a-y",
                ('a'..'y').map { it.toString() },
                keys.mapNotNull { it.output }.filter { it.length == 1 }.sorted(),
            )
            // The key shows the radical but types the letter.
            assertEquals("$name: a should be 日", "日", keys.first { it.output == "a" }.label)
            assertEquals("$name: y should be 卜", "卜", keys.first { it.output == "y" }.label)
        }
    }

    @Test
    fun `the wubi layout types a to z and shows each key's stroke zone`() {
        val file = layoutFiles.first { it.name == "zh_wubi.${LayoutFile.FILE_EXTENSION}" }
        val layout = LayoutFile.decode(file.readText())!!.layout
        assertEquals(ComposerType.WUBI, layout.composer)
        assertTrue(layout.id in LanguageRegistry.byId("zh").layoutIds)
        val keys = layout.layers.values.flatMap { it.rows.flatten() }
            .filter { it.action == KeyAction.Text && it.label.length == 1 && it.label[0] in 'a'..'z' }
        assertEquals(('a'..'z').map { it.toString() }, keys.map { it.label }.sorted())
        val zones = mapOf('一' to "gfdsa", '丨' to "hjklm", '丿' to "trewq", '丶' to "yuiop", '乙' to "nbvcx")
        for ((stroke, letters) in zones) {
            for (letter in letters) {
                val key = keys.first { it.label == letter.toString() }
                assertEquals("$letter is in the $stroke zone", stroke, key.hint?.first())
            }
        }
    }

    /**
     * The 천지인 pad (discussion #372) has to reach every initial consonant
     * through its multi-tap cycles, and spell vowels only from the three
     * strokes `CheonjiinComposer` reads — a key typing a finished vowel would
     * bypass the stroke table.
     */
    @Test
    fun `the cheonjiin pad reaches every consonant and types only strokes for vowels`() {
        val file = layoutFiles.first { it.name == "ko_cheonjiin.${LayoutFile.FILE_EXTENSION}" }
        val layout = LayoutFile.decode(file.readText())!!.layout
        assertEquals("ko", layout.langId)
        assertEquals(ComposerType.CHEONJIIN, layout.composer)
        assertTrue(layout.id in LanguageRegistry.byId("ko").layoutIds)
        val typed = layout.layers.getValue(LayoutLayer.LETTERS.key).rows.flatten()
            .filter { it.action == KeyAction.Text }
            .flatMap { listOf(it.output ?: it.label) + it.multitap }
            .filter { it.length == 1 && it[0].code in 0x3131..0x318E }
            .map { it[0] }
            .toSet()
        assertEquals("ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅇㅈㅉㅊㅋㅌㅍㅎ".toSet(), typed.filter { it.code < 0x314F }.toSet())
        assertEquals(setOf('ㅣ', 'ㆍ', 'ㅡ'), typed.filter { it.code >= 0x314F }.toSet())
    }

    /**
     * The 나랏글 pad (issue #599) types only its ten basic letters, and reaches
     * every other initial through the 획추가 and 쌍자음 keys, so both have to
     * be on it.
     */
    @Test
    fun `the naratgeul pad types the basic letters and carries both letter keys`() {
        val file = layoutFiles.first { it.name == "ko_naratgeul.${LayoutFile.FILE_EXTENSION}" }
        val layout = LayoutFile.decode(file.readText())!!.layout
        assertEquals("ko", layout.langId)
        assertEquals(ComposerType.NARATGEUL, layout.composer)
        assertTrue(layout.id in LanguageRegistry.byId("ko").layoutIds)
        val keys = layout.layers.getValue(LayoutLayer.LETTERS.key).rows.flatten()
        val typed = keys.filter { it.action == KeyAction.Text }
            .flatMap { listOf(it.output ?: it.label) + it.multitap }
            .filter { it.length == 1 && it[0].code in 0x3131..0x318E }
            .toSet()
        assertEquals("ㄱㄴㄹㅁㅅㅇㅏㅓㅗㅜㅣㅡ".map { it.toString() }.toSet(), typed)
        assertTrue(keys.any { it.action == KeyAction.AddStroke })
        assertTrue(keys.any { it.action == KeyAction.DoubleConsonant })
    }

    /**
     * The three-set Korean grids have to emit *conjoining* jamo (U+1100 block):
     * a positional keyboard distinguishes initial ᄀ from final ᆨ, which the
     * compatibility block cannot. A key quietly swapped for its look-alike
     * would type two-set behaviour on a three-set grid.
     */
    @Test
    fun `the three-set korean layouts emit conjoining jamo and group under korean`() {
        for (name in listOf("ko_sebeolsik_390", "ko_sebeolsik_final")) {
            val file = layoutFiles.first { it.name == "$name.${LayoutFile.FILE_EXTENSION}" }
            val layout = LayoutFile.decode(file.readText())!!.layout
            assertEquals("$name: language", "ko", layout.langId)
            assertTrue(
                "$name: listed on the Korean language",
                layout.id in LanguageRegistry.byId("ko").layoutIds,
            )
            val letters = layout.layers.getValue(LayoutLayer.LETTERS.key).rows.flatten()
                .filter { it.action == KeyAction.Text }
                .flatMap { listOfNotNull(it.output ?: it.label, it.shiftLabel) + it.longPress }
                .flatMap { it.toList() }
                .filter { it.code in 0x1100..0x11FF || it.code in 0x3131..0x318E }
            assertTrue("$name: no jamo keys at all", letters.isNotEmpty())
            val compat = letters.filter { it.code in 0x3131..0x318E }
            assertEquals("$name: compatibility jamo on a three-set grid: $compat", emptyList<Char>(), compat)
            assertTrue("$name: has initials", letters.any { it.code in 0x1100..0x1112 })
            assertTrue("$name: has medials", letters.any { it.code in 0x1161..0x1175 })
            assertTrue("$name: has finals", letters.any { it.code in 0x11A8..0x11C2 })
        }
    }

    /**
     * Ho's grid is the one shipped layout of ours written outside the BMP.
     * Every letter key must survive [com.wasimaster.wmkeyboard.ime.keySpelling]
     * — the Char-indexed version dropped all of them — and the language it names
     * must draw with the Warang Citi script, not the Latin fallback.
     */
    @Test
    fun `the ho warang citi layout spells its letters and names its script`() {
        val file = layoutFiles.first { it.name == "hoc_warang_citi.${LayoutFile.FILE_EXTENSION}" }
        val layout = LayoutFile.decode(file.readText())!!.layout
        val language = LanguageRegistry.byId(layout.langId)
        assertEquals(ScriptId.WARANG_CITI, language.script)
        assertTrue(layout.id in language.layoutIds)
        val letterKeys = layout.layers.getValue(LayoutLayer.LETTERS.key).rows.flatten()
            .filter { it.action == KeyAction.Text && it.label.codePointAt(0) in 0x118A0..0x118FF }
        assertTrue("no Warang Citi letter keys", letterKeys.size >= 30)
        for (key in letterKeys) {
            val spelled = keySpelling(key.label)
            assertEquals("${key.label} should spell one letter", 1, spelled?.size)
            assertEquals(Character.toLowerCase(key.label.codePointAt(0)), spelled!!.single())
            key.shiftLabel?.let { shifted ->
                assertEquals("${key.label}: shift is the same letter, capitalised", spelled, keySpelling(shifted))
            }
        }
    }

    @Test
    fun `the polish qwerty layout prioritises polish diacritics on long-press`() {
        val file = layoutFiles.first { it.name == "pl_qwerty.${LayoutFile.FILE_EXTENSION}" }
        val keys = LayoutFile.decode(file.readText())!!.layout
            .layers.getValue(LayoutLayer.LETTERS.key).rows.flatten()
            .associateBy { it.label }

        assertEquals("ą", keys["a"]?.longPress?.firstOrNull())
        assertEquals("ć", keys["c"]?.longPress?.firstOrNull())
        assertEquals("ę", keys["e"]?.longPress?.firstOrNull())
        assertEquals("ł", keys["l"]?.longPress?.firstOrNull())
        assertEquals("ń", keys["n"]?.longPress?.firstOrNull())
        assertEquals("ó", keys["o"]?.longPress?.firstOrNull())
        assertEquals("ś", keys["s"]?.longPress?.firstOrNull())
        assertEquals("ż", keys["z"]?.longPress?.firstOrNull())
        assertTrue("z should also offer ź", keys["z"]?.longPress?.contains("ź") == true)
        assertTrue("u should not offer ó", keys["u"]?.longPress?.contains("ó") != true)
    }

    /**
     * #407: Persian is uncased, so shift carried nothing and the harakat were
     * nowhere on the layout. It now carries the ISIRI 9147 shift plane.
     */
    @Test
    fun `the persian layout puts the harakat and shadda on shift`() {
        val file = layoutFiles.first { it.name == "fa_standard.${LayoutFile.FILE_EXTENSION}" }
        val shifted = LayoutFile.decode(file.readText())!!.layout
            .layers.getValue(LayoutLayer.LETTERS.key).rows.flatten()
            .mapNotNull { it.shiftLabel }
            .toSet()
        for (mark in listOf("ْ", "ٌ", "ٍ", "ً", "ُ", "ِ", "َ", "ّ", "ٔ", "ٰ")) {
            assertTrue("shift should reach U+%04X".format(mark[0].code), mark in shifted)
        }
    }

    /** The letter rows of [name], as their labels, skipping shift, delete and the bottom row. */
    private fun letterRows(name: String): List<String> {
        val file = layoutFiles.first { it.name == "$name.${LayoutFile.FILE_EXTENSION}" }
        val rows = LayoutFile.decode(file.readText())!!.layout
            .layers.getValue(LayoutLayer.LETTERS.key).rows
        return rows.dropLast(1).map { row -> row.filter { it.action == KeyAction.Text }.joinToString(" ") { it.label } }
    }

    private fun holds(name: String): Map<String, List<String>> {
        val file = layoutFiles.first { it.name == "$name.${LayoutFile.FILE_EXTENSION}" }
        return LayoutFile.decode(file.readText())!!.layout
            .layers.getValue(LayoutLayer.LETTERS.key).rows.flatten()
            // The first key wearing a label: Ergo-L has a `.` among its letters
            // and the bottom row's own full stop, and the letter row's is the
            // one its spec describes.
            .groupBy { it.label }
            .mapValues { (_, keys) -> keys.first().longPress }
    }

    /** Gap K7 of the 2026-11-13 comparison: the layouts AnySoftKeyboard ships that WM did not. */
    @Test
    fun `ergo-l, adnw, koy and rulemak follow their specs`() {
        assertEquals(
            listOf("q c o p w j m d ' y", "a s e n f l r t i u", "z x - v b . h g , k"),
            letterRows("fr_ergol"),
        )
        assertEquals(
            listOf("k u ü . ä v g c l j f", "h i e a o d t r n s ß", "x y ö , q b p w m z"),
            letterRows("de_adnw"),
        )
        assertEquals(
            listOf("k . o , y v g c l ß z", "h a e i u d t r n s f", "x q ä ü ö b p w m j"),
            letterRows("de_koy"),
        )
        assertEquals(
            listOf("я ж ф п г й л у ы ю ш", "а р с т д ч н е и о ь", "з х ц в б к м щ э"),
            letterRows("ru_rulemak"),
        )
        // Rulemak's AltGr ъ and the usual ё stay a hold away.
        assertEquals("ъ", holds("ru_rulemak")["ь"]?.firstOrNull())
        assertEquals("ё", holds("ru_rulemak")["е"]?.firstOrNull())
        // Ergo-L's shifted punctuation is the first hold on its keys.
        assertEquals("?", holds("fr_ergol")["-"]?.firstOrNull())
        assertEquals(":", holds("fr_ergol")["."]?.firstOrNull())
        assertEquals(";", holds("fr_ergol")[","]?.firstOrNull())
    }

    /** #1672: nothing moves from the English grids, and ñ is the first hold on n. */
    @Test
    fun `the spanish layouts without the enye key keep english's letters`() {
        val grids = mapOf(
            "es_qwerty_no_enye" to BuiltInLayouts.QWERTY_ID,
            "es_dvorak_no_enye" to BuiltInLayouts.DVORAK_ID,
        )
        for ((name, english) in grids) {
            val rows = BuiltInLayouts.all.first { it.id == english }
                .layers.getValue(LayoutLayer.LETTERS.key).rows.dropLast(1)
                .map { row -> row.filter { it.action == KeyAction.Text }.joinToString(" ") { it.label } }
            assertEquals(name, rows, letterRows(name))
            val held = holds(name)
            assertEquals("ñ", held["n"]?.firstOrNull())
            val accents = mapOf("a" to "á", "e" to "é", "i" to "í", "o" to "ó", "u" to "ú")
            for ((vowel, accent) in accents) assertEquals("$name $vowel", accent, held[vowel]?.getOrNull(1))
            assertEquals("$name u", "ü", held["u"]?.getOrNull(2))
            for (mark in listOf("¡", "¿")) assertTrue("$name $mark", held.values.any { mark in it })
        }
        for (id in listOf(AssetLayouts.ES_QWERTY_NO_ENYE_ID, AssetLayouts.ES_DVORAK_NO_ENYE_ID)) {
            assertTrue("$id should be listed under es", id in LanguageRegistry.byId("es").layoutIds)
        }
    }

    @Test
    fun `the bribri layout puts its vowels first and is grouped under bribri`() {
        val held = holds("bzd_qwerty")
        assertEquals("ë", held["e"]?.firstOrNull())
        assertEquals("ö", held["o"]?.firstOrNull())
        for (vowel in listOf("a", "e", "i", "o", "u")) {
            assertTrue("$vowel should hold its nasal tilde", held[vowel].orEmpty().any { '\u0303' in java.text.Normalizer.normalize(it, java.text.Normalizer.Form.NFD) })
        }
        assertEquals("ꞌ", held["'"]?.firstOrNull())
        assertEquals("bzd", LanguageRegistry.byId("bzd").id)
        assertTrue(AssetLayouts.BZD_QWERTY_ID in LanguageRegistry.byId("bzd").layoutIds)
        for ((lang, id) in listOf(
            "fr" to AssetLayouts.FR_ERGOL_ID,
            "de" to AssetLayouts.DE_ADNW_ID,
            "de" to AssetLayouts.DE_KOY_ID,
            "ru" to AssetLayouts.RU_RULEMAK_ID,
        )) {
            assertTrue("$id should be listed under $lang", id in LanguageRegistry.byId(lang).layoutIds)
        }
    }

    /** SwiftKey's "Arabic (legacy)": 11 + 11 + 9 letters, the held character drawn as each key's hint. */
    @Test
    fun `arabic legacy follows swiftkey's rows`() {
        assertEquals(
            listOf("ض ص ث ق ف غ ع ه خ ح ج", "ش س ي ب ل ا ت ن م ك ة", "؛ ظ ط ذ د ز ر و ◌َ"),
            letterRows("ar_legacy"),
        )
        val held = holds("ar_legacy")
        assertEquals("١", held["ض"]?.firstOrNull())
        assertEquals("$", held["ج"]?.firstOrNull())
        assertEquals("ى", held["ي"]?.firstOrNull())
        assertEquals("أ", held["ا"]?.firstOrNull())
        assertEquals("ؤ", held["و"]?.firstOrNull())
        assertEquals("\u0650", held["◌َ"]?.firstOrNull())
        assertTrue(AssetLayouts.AR_LEGACY_ID in LanguageRegistry.byId("ar").layoutIds)
    }

    /**
     * SignWriting's symbols are spread over four pages and their popups, and the
     * marks among them are drawn on a head or a hand, so a symbol left out would
     * not show. The block has 672 characters.
     */
    @Test
    fun `the SignWriting layout types every character of its block`() {
        val file = layoutFiles.first { it.name == "signwriting.${LayoutFile.FILE_EXTENSION}" }
        val layout = LayoutFile.decode(file.readText())!!.layout
        val typed = layout.layers.values
            .flatMap { it.rows.flatten() }
            .filter { it.action == KeyAction.Text }
            .flatMap { listOf(it.output ?: it.label) + it.longPress }
            .toSet()
        val gaps = (0x1DA8C..0x1DA9A) + 0x1DAA0
        val block = (0x1D800..0x1DAAF) - gaps.toSet()
        assertEquals(672, block.size)
        assertEquals(
            emptyList<String>(),
            block.filter { String(Character.toChars(it)) !in typed }.map { "U+%X".format(it) },
        )
        assertEquals(ScriptId.SIGNWRITING, layout.script().id)
        assertTrue(block.all { layout.script().contains(it) })
        assertTrue(AssetLayouts.SIGNWRITING_ID in LanguageRegistry.byId("signwriting").layoutIds)
    }

    /** The layouts with a page of vowel signs to show after a consonant, by file name. */
    private val consonantBoards: Map<String, LayoutSpec> by lazy {
        layoutFiles
            .associate { it.name.removeSuffix(".${LayoutFile.FILE_EXTENSION}") to LayoutFile.decode(it.readText())!!.layout }
            .filterValues { it.layer(LayoutLayer.LETTERS)?.afterConsonant != null }
    }

    /** Each key of the letters with the key in its seat on the consonant page. */
    private fun consonantSeats(layout: LayoutSpec): List<Pair<Key, Key>> {
        val letters = layout.layer(LayoutLayer.LETTERS)!!
        return letters.rows.flatten().zip(layout.layers.getValue(letters.afterConsonant!!).rows.flatten())
    }

    /**
     * The page of vowel signs a layout names in `afterConsonant` stands in for
     * its letters while the text ends in a consonant, so it has to exist and
     * have a key in every seat the letters have one.
     */
    @Test
    fun `a layout's consonant page has the shape of its letters`() {
        assertEquals(62, consonantBoards.keys.count { it.startsWith("sam_") })
        assertEquals(89, consonantBoards.keys.count { it.startsWith("gb_") })
        for ((name, layout) in consonantBoards) {
            val letters = layout.layer(LayoutLayer.LETTERS)!!
            val page = layout.layers[letters.afterConsonant]
            assertNotNull("$name names a page it does not have", page)
            assertEquals(name, letters.rows.map { it.size }, page!!.rows.map { it.size })
        }
    }

    /**
     * On Gboard's boards only the vowels change, and each stays on its sign's
     * hold, because most of them have no page key to go back to the vowels with.
     */
    @Test
    fun `a Gboard consonant page swaps vowels for signs and nothing else`() {
        for ((name, layout) in consonantBoards.filterKeys { it.startsWith("gb_") }) {
            val turned = consonantSeats(layout).filter { (letter, onPage) -> letter != onPage }
            assertTrue("$name turns only ${turned.size} keys", turned.size >= 9)
            assertEquals("$name has one sign on two keys", turned.size, turned.map { it.second.label }.toSet().size)
            for ((vowel, sign) in turned) {
                assertNotNull("$name: ${vowel.label} turns into no sign", IndicSyllable.slotOf(sign.label.single()))
                assertEquals("$name: the sign of ${vowel.label} holds it", vowel.label, sign.longPress.first())
                assertEquals("$name: ${vowel.label} keeps its width", vowel.width, sign.width)
            }
        }
    }

    /** Gujarati, Kannada and Assamese had no virama on any key or hold, so no conjunct could be typed. */
    @Test
    fun `every Gboard consonant page has a virama`() {
        val without = consonantBoards.filterKeys { it.startsWith("gb_") }.filterValues { layout ->
            consonantSeats(layout).none { (_, key) -> (key.output ?: key.label).singleOrNull()?.let(IndicSyllable::isVirama) == true }
        }
        assertEquals(emptySet<String>(), without.keys)
    }

    /** Gboard's Tamil board after க: the vowel keys read க் கா கி கீ, and each holds its vowel. */
    @Test
    fun `Tamil (Gboard) turns its vowels into signs after a consonant`() {
        val turned = consonantSeats(consonantBoards.getValue("gb_ta_tamil")).filter { (letter, onPage) -> letter != onPage }

        assertEquals(
            "அ ஆ இ ஈ உ ஊ எ ஏ ஐ ஒ ஓ ஔ".split(" "),
            turned.map { (vowel, _) -> vowel.label },
        )
        assertEquals(
            "க் கா கி கீ கு கூ கெ கே கை கொ கோ கௌ".split(" "),
            turned.map { (_, sign) -> IndicSyllable.place(IndicSyllable.trailing("க")!!, sign.label.single()) },
        )
    }

    /** Their first hold on these keys is another mark: Sanskrit's short ॆ and ॊ, Telugu's length mark. */
    @Test
    fun `Sanskrit and Telugu (Gboard) type the right sign for e, o and a`() {
        val sanskrit = consonantSeats(consonantBoards.getValue("gb_sa_sanskrit")).associate { it.first.label to it.second.label }
        assertEquals("े", sanskrit["ए"])
        assertEquals("ो", sanskrit["ओ"])
        val telugu = consonantSeats(consonantBoards.getValue("gb_te_telugu_india")).associate { it.first.label to it.second.label }
        assertEquals("అ", telugu["అ"])
    }

    @Test
    fun `asset layout ids are unique and never shadow a built-in`() {
        val builtInIds = BuiltInLayouts.all.mapTo(HashSet()) { it.id }
        val seen = mutableSetOf<String>()
        for (file in layoutFiles) {
            val id = LayoutFile.decode(file.readText())!!.layout.id
            assertTrue("${file.name} reuses id '$id'", seen.add(id))
            assertTrue(
                "${file.name} id '$id' collides with a built-in layout",
                id !in builtInIds,
            )
        }
    }

    @Test
    fun `Thai layout script has no letter case`() {
        val file = layoutFiles.first { it.name == "th_kedmanee.${LayoutFile.FILE_EXTENSION}" }
        val layout = LayoutFile.decode(file.readText())!!.layout
        assertEquals(ScriptId.THAI, layout.script().id)
        assertFalse(layout.script().hasLetterCase)
    }
}
