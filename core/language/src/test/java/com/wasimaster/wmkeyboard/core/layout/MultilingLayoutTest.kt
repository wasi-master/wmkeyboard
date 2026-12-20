package com.wasimaster.wmkeyboard.core.layout

import com.wasimaster.wmkeyboard.core.settings.TextEditAction
import com.wasimaster.wmkeyboard.language.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Reading a layout made in Multiling O Keyboard.
 *
 * The fixtures are hand-written in the three shapes the app shares layouts in,
 * not copied from anybody's published layout. A folder of real ones (pasted
 * DIY layouts, `OK_Layout_Begin` blocks, settings exports) is swept only when
 * `MULTILING_CORPUS` points at it.
 */
class MultilingLayoutTest {

    // ---- fixtures ----

    private fun converted(text: String, name: String = "pasted.txt"): ConvertedLayout =
        checkNotNull(MultilingLayouts.convert(text, name)) { "did not convert" }

    private fun ConvertedLayout.page(layer: String): LayerSpec = checkNotNull(layout.layers[layer]) { "no $layer page" }
    private fun ConvertedLayout.letters(): LayerSpec = page(LayoutLayer.LETTERS.key)
    private fun ConvertedLayout.keys(): List<Key> = letters().rows.flatten()
    private fun ConvertedLayout.key(label: String): Key = keys().first { it.label == label }

    /** A DIY layout: the whole keyboard, bottom row included. */
    private val diy = """
        {
        "title":"Pad",
        "onScreen":{
        "main":[
        "[4D:a[LEFT]b c][XK:eèé]q[MT:xyz]",
        "[SHIFT]w[MC:th:Th][DEL]",
        "[TOOL][ALTGR:,][SPACE][][SYM:.][ENTER]"
        ],
        "shifted":[
        "[4D:A[LEFT]B C][XK:EÈÉ]Q[MT:XYZ]",
        "[SHIFT]W[MC:TH:TH][DEL]",
        "[TOOL][ALTGR:,][SPACE][][SYM:.][ENTER]"
        ],
        "sym":[
        "1234",
        "[SHIFT]@#[DEL]",
        "[SYM][SPACE][ENTER]"
        ],
        "altGr":[
        "ñß",
        "[ALTGR][SPACE][ENTER]"
        ]
        }
        }
    """.trimIndent()

    /** A DIY+ layout: digits and three letter rows, then the same shifted, then symbols. */
    private val diyPlus = """
        OK_Layout_Begin
        Name:Plus
        1234567890
        qwertyuiop
        asdfghjkl
        zxcvbnm
        !@#${'$'}%^&*()



        []()<>
        +-=/
        ~`|\
        ?!;:
        ñáéíóú



        OK_Layout_End
    """.trimIndent()

    // ---- recognising it ----

    @Test
    fun `all three wrappers are recognised and nothing else is`() {
        assertTrue(MultilingLayouts.looksLikeMultiling(diy))
        assertTrue(MultilingLayouts.looksLikeMultiling(diyPlus))
        assertTrue(MultilingLayouts.looksLikeMultiling(settingsExport()))
        // A link with the JSON percent-encoded in it.
        assertTrue(MultilingLayouts.looksLikeMultiling("http://x/le.html?%7B%22title%22:%22a%22,%22onScreen%22:%7B%7D%7D"))
        // The formats the other readers take.
        assertFalse(MultilingLayouts.looksLikeMultiling("""[[{"label":"a"}]]"""))
        assertFalse(MultilingLayouts.looksLikeMultiling("q w e\n\na s d"))
        // A page that only talks about the markers.
        assertFalse(MultilingLayouts.looksLikeMultiling("Copy from OK_Layout_Begin to OK_Layout_End."))
        assertTrue(MultilingLayouts.convertAll("Copy from OK_Layout_Begin to OK_Layout_End.", "x").isEmpty())
    }

    // ---- DIY ----

    @Test
    fun `a DIY layout keeps its title and its frame`() {
        val converted = converted(diy)
        assertEquals("Pad", converted.layout.name)
        assertEquals(ForeignSource.MULTILING, converted.source)
        val letters = converted.letters()
        assertEquals(3, letters.rows.size)
        assertTrue("the file's own bottom row stays as it was", letters.bottomRowAsLaidOut)
        assertEquals(
            listOf(KeyAction.Symbols, KeyAction.Text, KeyAction.Space, KeyAction.Text, KeyAction.Enter),
            letters.rows.last().map { it.action },
        )
    }

    @Test
    fun `an empty bracket after a key widens it`() {
        val space = converted(diy).keys().first { it.action == KeyAction.Space }
        assertEquals(2f, space.width)
    }

    @Test
    fun `a 4D key types its tap and swipes to the rest`() {
        val key = converted(diy).key("a")
        assertEquals(KeyAction.Edit(TextEditAction.LEFT), key.flickActions[FlickDirection.LEFT]?.action)
        assertEquals("b", key.flick[FlickDirection.UP])
        // A space is an empty arm, and the arm after it still lands right.
        assertNull(key.flick[FlickDirection.RIGHT])
        assertEquals("c", key.flick[FlickDirection.DOWN])
    }

    @Test
    fun `an XK key holds its other letters`() {
        assertEquals(listOf("è", "é"), converted(diy).key("e").longPress)
    }

    @Test
    fun `a multi-tap key cycles its letters`() {
        val key = converted(diy).key("xyz")
        assertEquals("x", key.output)
        assertEquals(listOf("y", "z"), key.multitap)
    }

    @Test
    fun `MC types its text under its own label`() {
        val key = converted(diy).key("Th")
        assertEquals("th", key.output)
    }

    @Test
    fun `the shifted page becomes shift labels only where it is not plain capitals`() {
        val converted = converted(diy)
        // q over Q is what shift does anyway.
        assertNull(converted.key("q").shiftLabel)
        // TH is what shift makes of th as well.
        assertNull(converted.key("Th").shiftLabel)
    }

    @Test
    fun `the page keys type on a tap and open their page on a swipe`() {
        val converted = converted(diy)
        val comma = converted.key(",")
        assertEquals(KeyAction.LayerSwitch("altgr"), comma.flickActions[FlickDirection.UP]?.action)
        assertEquals(KeyAction.LayerSwitch("altgr"), comma.actionAlternates.single().action)
        val period = converted.key(".")
        assertEquals(KeyAction.Symbols, period.flickActions[FlickDirection.DOWN]?.action)
    }

    @Test
    fun `the tool key is the symbols key when the letters have no other`() {
        assertEquals(KeyAction.Symbols, converted(diy).letters().rows.last().first().action)
    }

    @Test
    fun `the symbols and AltGr pages come across`() {
        val converted = converted(diy)
        val symbols = converted.page(LayoutLayer.SYMBOLS.key)
        // [SYM] on the symbols page goes back to the letters.
        assertTrue(symbols.rows.flatten().any { it.action == KeyAction.Letters })
        // [SHIFT] there is the way to the second symbols page.
        assertTrue(symbols.rows.flatten().any { it.action == KeyAction.Symbols })
        val altGr = converted.page("altgr")
        assertEquals(listOf("ñ", "ß"), altGr.rows.first().map { it.label })
        // [ALTGR] on its own page goes back too.
        assertTrue(altGr.rows.flatten().any { it.action == KeyAction.Letters })
    }

    @Test
    fun `a percent-encoded DIY layout reads the same`() {
        val encoded = diy.replace("\n", "%0A").replace("\"", "%22").replace("{", "%7B")
        assertEquals(converted(diy).keys().map { it.label }, converted(encoded).keys().map { it.label })
    }

    // ---- DIY+ ----

    @Test
    fun `a DIY+ layout gets the house frame and keeps its digits as the number row`() {
        val converted = converted(diyPlus)
        assertEquals("Plus", converted.layout.name)
        val letters = converted.letters()
        assertEquals("1234567890", letters.numberRow.orEmpty().joinToString("") { it.label })
        // The digits' shifted forms are what the shifted block says.
        assertEquals("!", letters.numberRow.orEmpty().first().shiftLabel)
        // Three letter rows, then the house bottom row with its own ?123 and 🌐.
        assertEquals(4, letters.rows.size)
        assertTrue(letters.rows.flatten().any { it.action == KeyAction.Shift })
        assertTrue(letters.rows.flatten().any { it.action == KeyAction.Delete })
        assertTrue(letters.rows.last().any { it.action == KeyAction.LanguageSwitch })
        assertFalse(letters.bottomRowAsLaidOut)
    }

    @Test
    fun `brackets that are not key names are keys of their own`() {
        val symbols = converted(diyPlus).page(LayoutLayer.SYMBOLS.key)
        val firstOwnRow = symbols.rows.first { row -> row.any { it.label == "(" } }
        assertEquals(listOf("[", "]", "(", ")", "<", ">"), firstOwnRow.map { it.label })
    }

    @Test
    fun `a DIY+ symbols page gets digits, a delete key and a bottom row`() {
        val symbols = converted(diyPlus).page(LayoutLayer.SYMBOLS.key).rows
        assertTrue(symbols.first().all { key -> key.label.all { it.isDigit() } })
        assertTrue(symbols.flatten().any { it.action == KeyAction.Delete })
        assertTrue(symbols.last().any { it.action == KeyAction.Letters })
    }

    @Test
    fun `the AltGr block is a page reached from the comma`() {
        val converted = converted(diyPlus)
        // One row of characters, so it is also the last and carries the page's delete key.
        val altgr = converted.page("altgr").rows.first()
        assertEquals(listOf("ñ", "á", "é", "í", "ó", "ú"), altgr.filter { it.action != KeyAction.Delete }.map { it.label })
        assertTrue(altgr.any { it.action == KeyAction.Delete })
        val comma = converted.letters().rows.last().first { it.label == "," }
        assertEquals(KeyAction.LayerSwitch("altgr"), comma.flickActions[FlickDirection.LEFT]?.action)
    }

    // ---- settings exports ----

    private fun settingsExport(): String {
        val body = "1234567890%0Aqwertz%0Aasdf%0Ayxcv"
        return """
            OK_Settings_Begin
            __V.co0::ff000000::X
            __DIYs.de::Mein%20QWERTZ%0APad::S
            __DIYs..Lde::Mein%20QWERTZ::S
            __Mein QWERTZde::$body::S
            __Padde::${diy.replace("\n", "%0A")}::S
            __Mein QWERTZ.Lde::$body::S
            OK_Settings_End
        """.trimIndent()
    }

    @Test
    fun `a settings export carries every layout with its language`() {
        val all = MultilingLayouts.convertAll(settingsExport(), "backup.txt")
        assertEquals(listOf("Mein QWERTZ", "Pad"), all.map { it.layout.name })
        assertTrue(all.all { it.guessedLangId == "de" })
    }

    // ---- what is dropped ----

    @Test
    fun `a key this keyboard has nothing for is dropped and named`() {
        val converted = converted("""{"title":"x","onScreen":{"main":["a[INFO]b","[DEL][SPACE][ENTER]"]}}""")
        assertTrue(converted.keys().none { it.label.contains("INFO") })
        assertTrue(converted.notes.isNotEmpty())
    }

    @Test
    fun `a swipe on the delete key is kept as its flick arm`() {
        // #769: the delete keys take arms although their hold repeats.
        val converted = converted("""{"title":"x","onScreen":{"main":["a[4D:[DEL][WDEL]]","[SPACE][ENTER]"]}}""")
        val delete = converted.keys().first { it.action == KeyAction.Delete }
        assertTrue(delete.flickActions.isNotEmpty())
        assertTrue(converted.notes.toString(), converted.notes.none { it.pluralsRes == R.plurals.core_lang_foreign_gestures_dropped })
    }

    // ---- swipes, labels and named keys ----

    /** A DIY layout of [row] over a frame of its own, so nothing is added to it. */
    private fun oneRow(row: String, shifted: String? = null): ConvertedLayout {
        val frame = "[SHIFT][DEL][SPACE][][ENTER]"
        val up = shifted?.let { ""","shifted":["$it","$frame"]""" }.orEmpty()
        return converted("""{"title":"x","onScreen":{"main":["$row","$frame"]$up}}""")
    }

    private fun ConvertedLayout.armed(action: KeyAction): Key =
        keys().first { it.action == action && (it.flick.isNotEmpty() || it.flickActions.isNotEmpty()) }

    @Test
    fun `a swipe key whose tap is a named key keeps the swipes that type`() {
        // #789: Enter, the space bar and the rest read text arms as well.
        val converted = oneRow("a[4D:[ENTER]?!][4D:[SPACE],]")
        val enter = converted.armed(KeyAction.Enter)
        assertEquals("?", enter.flick[FlickDirection.LEFT])
        assertEquals("!", enter.flick[FlickDirection.UP])
        assertEquals("?", enter.flickKey(FlickDirection.LEFT)?.label)
        assertEquals(",", converted.armed(KeyAction.Space).flick[FlickDirection.LEFT])
        assertTrue(converted.notes.toString(), converted.notes.none { it.pluralsRes == R.plurals.core_lang_foreign_gestures_dropped })
    }

    @Test
    fun `an MC swipe or hold draws its label and types its text`() {
        val key = oneRow("[4D:a[MC:[U+00A0]:NBSP]][XK:o[MC:oh:O-h]]").keys()
        val a = key.first { it.label == "a" }
        assertEquals("\u00A0", a.flick[FlickDirection.LEFT])
        assertEquals("NBSP", a.labelOf("\u00A0"))
        val o = key.first { it.label == "o" }
        assertEquals(listOf("oh"), o.longPress)
        assertEquals("O-h", o.labelOf("oh"))
    }

    @Test
    fun `an MC label left blank draws the text`() {
        assertEquals("ab", oneRow("x[MC:ab: ]").keys().first { it.output == "ab" || it.label == "ab" }.label)
    }

    @Test
    fun `the word delete is this keyboard's word delete`() {
        val converted = oneRow("a[WDEL][|←Del]")
        val words = converted.keys().filter { it.action == KeyAction.Edit(TextEditAction.DELETE_WORD) }
        assertEquals(2, words.size)
        // Exact, so nothing is counted as the nearest thing.
        assertTrue(converted.notes.toString(), converted.notes.none { it.pluralsRes == R.plurals.core_lang_foreign_keys_approximated })
    }

    @Test
    fun `a shortcut with a named key is that key pressed with its modifiers`() {
        val keys = oneRow("a[MC:[CTRL][LEFT]][MC:[SHIFT][TAB]:back][MC:[ALT][F4]]").keys()
        val ctrlLeft = keys.first { it.action == KeyAction.SendKey(21, 0x1000) }
        assertEquals("Ctrl+←", ctrlLeft.label)
        assertEquals("back", keys.first { it.action == KeyAction.SendKey(61, 0x1) }.label)
        assertTrue(keys.any { it.action == KeyAction.SendKey(134, 0x2) })
    }

    @Test
    fun `a run of editing keys is one key running each in turn`() {
        val keys = oneRow("a[MC:[HOME][PGUP]:top]").keys()
        val run = keys.first { it.action is KeyAction.EditSequence }
        assertEquals(KeyAction.EditSequence(listOf(TextEditAction.HOME, TextEditAction.PAGE_UP)), run.action)
        assertEquals("top", run.label)
    }

    @Test
    fun `selecting to the end of the line and deleting it is delete line`() {
        val key = oneRow("a[4D:[DEL][WDEL] [FDEL] [MC:[SHIFT][HOME][WDEL]:|«][MC:[SHIFT][END][WDEL]:»|]]").armed(KeyAction.Delete)
        assertEquals(KeyAction.Edit(TextEditAction.DELETE_WORD), key.flickActions[FlickDirection.LEFT]?.action)
        assertEquals(KeyAction.ForwardDelete, key.flickActions[FlickDirection.RIGHT]?.action)
        assertEquals(KeyAction.Edit(TextEditAction.DELETE_LINE), key.flickActions[FlickDirection.UP_LEFT]?.action)
        assertEquals("|«", key.flickActions[FlickDirection.UP_LEFT]?.label)
        assertEquals(KeyAction.Edit(TextEditAction.DELETE_LINE_FORWARD), key.flickActions[FlickDirection.UP_RIGHT]?.action)
    }

    @Test
    fun `the shifted page gives a named key's swipes their shifted forms`() {
        val enter = oneRow("a[4D:[ENTER]?]", shifted = "A[4D:[ENTER]¿]").armed(KeyAction.Enter)
        assertEquals("¿", enter.flickShift[FlickDirection.LEFT])
    }

    @Test
    fun `a shifted MC key draws its label and types its text`() {
        val key = oneRow("[MC:ch]", shifted = "[MC:Ch:CH]").keys().first { it.label == "ch" }
        assertEquals("CH", key.shiftLabel)
        assertEquals("Ch", key.shiftText)
    }

    @Test
    fun `a shifted hold list that is not the capitals of the plain one is kept`() {
        val converted = oneRow("[XK:sš][XK:eé]", shifted = "[XK:Sẞ][XK:EÉ]")
        assertEquals(listOf("ẞ"), converted.key("s").shiftLongPress)
        // É is what Shift makes of é anyway.
        assertTrue(converted.key("e").shiftLongPress.isEmpty())
    }

    @Test
    fun `a DIY+ layout with no row of digits is read in blocks of three`() {
        val text = """
            OK_Layout_Begin
            Name:Three
            qwe[4D:o öó]
            asd
            zxc
            QWE[4D:OÖ Ó]
            ASD
            ZXC
            1234
            !?#
            OK_Layout_End
        """.trimIndent()
        val converted = converted(text)
        val letters = converted.letters()
        assertNull(letters.numberRow)
        // Three letter rows and the house bottom row, with no capitals among them.
        assertEquals(4, letters.rows.size)
        assertTrue(converted.keys().none { it.label == "Q" })
        assertEquals("ö", converted.key("o").flick[FlickDirection.UP])
        val symbols = converted.page(LayoutLayer.SYMBOLS.key).rows.flatten()
        assertTrue(symbols.any { it.label == "!" })
    }

    // ---- real files ----

    @Test
    fun `every layout in a real corpus converts and repairs cleanly`() {
        // Takes a folder of text files from `MULTILING_CORPUS` and skips
        // silently when it is unset, the way the FUTO and Keys Cafe sweeps do.
        val folder = System.getenv("MULTILING_CORPUS")?.let(::File) ?: return
        val files = folder.walkTopDown().filter { it.isFile && it.length() < 1_000_000 }.toList()
        var layouts = 0
        val failures = mutableListOf<String>()
        for (file in files) {
            val text = runCatching { file.readText() }.getOrNull() ?: continue
            if (!MultilingLayouts.looksLikeMultiling(text)) continue
            val all = MultilingLayouts.convertAll(text, file.name)
            if (all.isEmpty()) failures += file.name
            for (converted in all) {
                layouts++
                // Already repaired, so a second pass must find nothing to do.
                val again = converted.layout.repair()
                if (again.repairNotes.isNotEmpty() || !converted.layout.copy(langId = "en").canBeEnabled()) {
                    failures += "${file.name}: ${converted.layout.name}"
                }
            }
        }
        println("Multiling corpus: $layouts layouts from ${files.size} files")
        assertTrue("failed: $failures", failures.isEmpty())
    }
}
