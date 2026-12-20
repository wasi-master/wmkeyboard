package com.wasimaster.wmkeyboard.core.layout

import com.wasimaster.wmkeyboard.core.settings.TextEditAction
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.language.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Reading an Unexpected Keyboard (and CleverKeys) layout.
 *
 * The fixtures are hand-written in the published format, not copied from
 * either project's layouts. A folder of real ones (the project's
 * `srcs/layouts`, its community repository) is swept only when
 * `UNEXPECTED_LAYOUTS` points at it.
 */
class UnexpectedLayoutTest {

    // ---- fixtures ----

    private fun converted(text: String, name: String = "pasted.xml"): ConvertedLayout =
        checkNotNull(UnexpectedLayouts.convert(text, name)) { "did not convert" }

    private fun ConvertedLayout.letters(): LayerSpec = checkNotNull(layout.layers[LayoutLayer.LETTERS.key])
    private fun ConvertedLayout.keys(): List<Key> = letters().rows.flatten()
    private fun ConvertedLayout.key(label: String): Key = keys().first { it.label == label }

    /** [key] alone on a first row, so the frame added to the last row leaves it first. */
    private fun single(key: String): Key =
        converted("""<keyboard><row>$key</row><row><key c="z"/></row></keyboard>""").keys().first()

    private val qwerty = """
        <?xml version="1.0" encoding="utf-8"?>
        <!-- A comment with a <key c="x"/> in it, which is not a key. -->
        <keyboard name="Mine (US)" script="latin">
          <row>
            <key c="q" ne="1" se="loc esc"/>
            <key c="w" nw="~" ne="2" sw="@"/>
            <key c="e" ne="3"/>
            <key c="r"/><key c="t"/><key c="y"/><key c="u"/><key c="i"/><key c="o"/><key c="p"/>
          </row>
          <row>
            <key shift="0.5" c="a" ne="`"/>
            <key c="s"/><key c="d"/><key c="f"/><key c="g"/><key c="h"/><key c="j"/><key c="k"/>
            <key c="l" ne="|" sw="\\"/>
          </row>
          <row>
            <key width="1.5" c="shift" ne="loc capslock"/>
            <key c="z"/><key c="x"/><key c="c"/><key c="v"/><key c="b"/><key c="n" ne=":" sw=";"/>
            <key c="m" ne="&quot;" sw="'"/>
            <key width="1.5" c="backspace" ne="delete"/>
          </row>
          <modmap>
            <shift a="i" b="İ"/>
          </modmap>
        </keyboard>
    """.trimIndent()

    // ---- recognising it ----

    @Test
    fun `a layout is recognised and the other formats are not`() {
        assertTrue(UnexpectedLayouts.looksLikeUnexpected(qwerty))
        assertFalse(UnexpectedLayouts.looksLikeUnexpected("""[[{"label":"a"}]]"""))
        assertFalse(UnexpectedLayouts.looksLikeUnexpected("name: x\nrows:\n  - letters: abc"))
        // AnySoftKeyboard's preferences are XML with neither element.
        assertFalse(UnexpectedLayouts.looksLikeUnexpected("""<map><pref><value auto_caps="true"/></pref></map>"""))
        // A bottom row on its own is not a layout.
        assertNull(UnexpectedLayouts.convert("""<row><key c="space"/></row>""", "x"))
    }

    @Test
    fun `a doctype is refused`() {
        val text = "<!DOCTYPE keyboard [<!ENTITY x \"y\">]>\n" + qwerty.substringAfter("-->")
        assertNull(UnexpectedLayouts.convert(text, "x"))
    }

    // ---- the grid ----

    @Test
    fun `the name comes from the file and the frame is added`() {
        val converted = converted(qwerty)
        assertEquals("Mine (US)", converted.layout.name)
        assertEquals(ForeignSource.UNEXPECTED, converted.source)
        val rows = converted.letters().rows
        assertEquals("three letter rows and this keyboard's bottom row", 4, rows.size)
        assertTrue(rows.last().any { it.action == KeyAction.Space })
        // The file placed its own shift and delete, so neither is added twice.
        assertEquals(1, rows.flatten().count { it.action == KeyAction.Shift })
        assertEquals(1, rows.flatten().count { it.action == KeyAction.Delete })
        assertFalse(converted.letters().bottomRowAsLaidOut)
    }

    @Test
    fun `corner swipes become flick arms and are held too`() {
        val w = converted(qwerty).key("w")
        assertEquals("~", w.flick[FlickDirection.UP_LEFT])
        assertEquals("2", w.flick[FlickDirection.UP_RIGHT])
        assertEquals("@", w.flick[FlickDirection.DOWN_LEFT])
        assertEquals(listOf("~", "2", "@"), w.longPress)
        assertTrue("the arms are drawn on the face, so no corner hint", w.hideHint)
    }

    @Test
    fun `escapes and entities are read`() {
        val converted = converted(qwerty)
        assertEquals("\\", converted.key("l").flick[FlickDirection.DOWN_LEFT])
        assertEquals("\"", converted.key("m").flick[FlickDirection.UP_RIGHT])
        // A bare colon does not parse as a key value there, so it is text.
        assertEquals(":", converted.key("n").flick[FlickDirection.UP_RIGHT])
    }

    @Test
    fun `a loc slot is skipped without a note and the backspace swipe is kept`() {
        val converted = converted(qwerty)
        assertNull(converted.key("q").flick[FlickDirection.DOWN_RIGHT])
        // #769: backspace takes flick arms, so ne="delete" is forward delete on its flick, not a loss.
        assertTrue(converted.notes.isEmpty())
        val backspace = converted.keys().first { it.action == KeyAction.Delete }
        assertEquals(KeyAction.ForwardDelete, backspace.flickActions[FlickDirection.UP_RIGHT]?.action)
    }

    @Test
    fun `the shift modmap becomes a shift label`() {
        assertEquals("İ", converted(qwerty).key("i").shiftLabel)
    }

    @Test
    fun `a row that starts with a gap stays left-aligned`() {
        val home = converted(qwerty).letters().rows[1]
        assertEquals(KeyAction.None, home.first().action)
        assertEquals(KeyAction.None, home.last().action)
        assertEquals(home.first().width, home.last().width)
        assertEquals("a", home[1].label)
    }

    @Test
    fun `the numbered swipe names point the same way as the compass ones`() {
        val key = single("""<key key0="o" key1="1" key2="2" key3="3" key4="4" key5="5" key6="6" key7="7" key8="8"/>""")
        assertEquals(
            mapOf(
                FlickDirection.UP_LEFT to "1", FlickDirection.UP_RIGHT to "2",
                FlickDirection.DOWN_LEFT to "3", FlickDirection.DOWN_RIGHT to "4",
                FlickDirection.LEFT to "5", FlickDirection.RIGHT to "6",
                FlickDirection.UP to "7", FlickDirection.DOWN to "8",
            ),
            key.flick,
        )
    }

    @Test
    fun `a file with its own bottom row keeps it`() {
        val converted = converted(
            """
            <keyboard bottom_row="false">
              <row><key c="a"/><key c="b"/><key c="backspace"/></row>
              <row><key c="switch_numeric"/><key width="3" c="space" w="cursor_left"/><key c="enter"/></row>
            </keyboard>
            """.trimIndent(),
        )
        val letters = converted.letters()
        assertTrue(letters.bottomRowAsLaidOut)
        assertEquals(
            listOf(KeyAction.Symbols, KeyAction.Space, KeyAction.Enter),
            letters.rows.last().map { it.action },
        )
    }

    @Test
    fun `an embedded number row becomes the layout's own`() {
        val converted = converted(
            """
            <keyboard embedded_number_row="true">
              <row><key c="1"/><key c="2"/><key c="3"/></row>
              <row><key c="a"/><key c="b"/><key c="c"/></row>
            </keyboard>
            """.trimIndent(),
        )
        assertEquals(listOf("1", "2", "3"), converted.letters().numberRow?.map { it.label })
        assertTrue(converted.keys().none { it.label == "1" })
    }

    @Test
    fun `a CleverKeys language seeds the language`() {
        val text = """<keyboard language="de"><row><key c="a"/><key c="b"/></row></keyboard>"""
        assertEquals("de", converted(text).guessedLangId)
        // The caller's binding wins over the file's.
        assertEquals("fr", UnexpectedLayouts.convert(text, "x", languageTag = "fr")?.guessedLangId)
    }

    // ---- key values ----

    @Test
    fun `named keys become actions`() {
        assertEquals(KeyAction.Symbols, single("""<key c="switch_numeric"/>""").action)
        assertEquals(KeyAction.ForwardDelete, single("""<key c="delete"/>""").action)
        assertEquals(KeyAction.Edit(TextEditAction.COPY), single("""<key c="copy"/>""").action)
        assertEquals(KeyAction.SendKey(131 + 4), single("""<key c="f5"/>""").action)
        assertEquals("F5", single("""<key c="f5"/>""").label)
    }

    @Test
    fun `a legend with a quoted string types the string`() {
        val key = single("""<key c="http:'https://'"/>""")
        assertEquals("http", key.label)
        assertEquals("https://", key.output)
    }

    @Test
    fun `a key event and a shortcut macro become key presses`() {
        val play = single("""<key c="⏯:keyevent:85"/>""")
        assertEquals(KeyAction.SendKey(85), play.action)
        assertEquals("⏯", play.label)
        val undo = single("""<key c="Cz:ctrl,z"/>""")
        assertEquals(KeyAction.SendKey(54, 0x1000), undo.action)
        assertEquals("Cz", undo.label)
    }

    @Test
    fun `a macro of text is one run of text`() {
        assertEquals("th", single("""<key c="TH:t,h"/>""").output)
    }

    @Test
    fun `an accent key is a dead key`() {
        val key = single("""<key c="accent_aigu"/>""")
        assertEquals("\u0301", key.output)
        assertEquals("´", key.label)
    }

    @Test
    fun `the old escapes are read`() {
        assertEquals("?", single("""<key c="\?"/>""").label)
        assertEquals("#", single("""<key c="\#"/>""").label)
    }

    @Test
    fun `a named key with no equivalent is removed and named`() {
        val converted = converted("""<keyboard><row><key c="a" ne="compose"/><key c="b"/></row></keyboard>""")
        assertTrue(converted.key("a").flickActions.isEmpty())
        assertTrue(converted.notes.any { it.pluralsRes == R.plurals.core_lang_foreign_labels_dropped })
    }

    @Test
    fun `a key with swipes and no tap is a swipe-only key`() {
        val key = single("""<key nw="esc" ne="1" se="2"/>""")
        assertEquals(KeyAction.Text, key.action)
        assertEquals("", key.label)
        assertTrue(key.isSwipeOnly())
        assertEquals(mapOf(FlickDirection.UP_RIGHT to "1", FlickDirection.DOWN_RIGHT to "2"), key.flick)
        assertEquals(KeyAction.SendKey(111), key.flickActions.getValue(FlickDirection.UP_LEFT).action)
    }

    // ---- a user's own layout ----

    /**
     * `resources/unexpected/qwerty_phone_2026.xml` is a user's own layout,
     * shared so the import could be fixed: swipes on nearly every key, Esc,
     * Ctrl, Alt, Fn and the space bar included, and a bottom row of its own.
     * Before the fix its Esc and space bar lost their text swipes and its
     * accent swipes drew bare combining marks.
     */
    private val phone: ConvertedLayout by lazy {
        val text = checkNotNull(javaClass.classLoader?.getResourceAsStream("unexpected/qwerty_phone_2026.xml")) {
            "missing fixture"
        }.bufferedReader().readText()
        converted(text, "qwerty_phone_2026.xml")
    }

    private fun ConvertedLayout.keyDoing(action: KeyAction): Key = keys().first { it.action == action }

    /** Every arm [key] has, text and action alike, by direction, as the keyboard reads them. */
    private fun arms(key: Key): Map<FlickDirection, Any> = FlickDirection.entries.mapNotNull { d ->
        when (val arm = key.flickArm(d)) {
            null -> null
            is FlickArm.Text -> d to arm.text
            is FlickArm.Action -> d to arm.alternate.action
        }
    }.toMap()

    @Test
    fun `the user's layout keeps its own grid and row heights`() {
        val letters = phone.letters()
        assertEquals("Qwerty Phone 2026", phone.layout.name)
        assertTrue(letters.bottomRowAsLaidOut)
        assertEquals(6, letters.rows.size)
        assertEquals(listOf(0.75f, 1f, 1f, 1f, 1f, 1.25f), letters.rowHeights)
        // No swipe was dropped: every one either works or is a key named in the notes.
        assertTrue(phone.notes.none { it.pluralsRes == R.plurals.core_lang_foreign_gestures_dropped })
    }

    @Test
    fun `the digit row's function keys are swipes named for what they send`() {
        val one = phone.key("1")
        assertEquals(
            mapOf(
                FlickDirection.UP to KeyAction.SendKey(131),
                FlickDirection.UP_RIGHT to KeyAction.SendKey(141),
                FlickDirection.DOWN to KeyAction.InputMethodPicker,
            ),
            arms(one),
        )
        // ` :f1` hides the legend there; a blank arm here would draw a dot.
        assertEquals("F1", one.flickActions.getValue(FlickDirection.UP).label)
        assertEquals("F11", one.flickActions.getValue(FlickDirection.UP_RIGHT).label)
        assertEquals(mapOf(FlickDirection.UP to KeyAction.SendKey(140)), arms(phone.key("0")) - FlickDirection.DOWN)
        assertEquals(KeyAction.Emoji, arms(phone.key("0"))[FlickDirection.DOWN])
        assertEquals(KeyAction.Symbols, arms(phone.key("7"))[FlickDirection.DOWN])
    }

    @Test
    fun `esc keeps its text swipes`() {
        val esc = phone.keyDoing(KeyAction.SendKey(111))
        assertEquals(mapOf(FlickDirection.UP to "~", FlickDirection.DOWN to "`"), arms(esc))
        assertTrue("an action key's hold is not given its arms", esc.longPress.isEmpty())
    }

    @Test
    fun `the accent key's swipes are dead keys drawn as their accents`() {
        val amp = phone.key("&")
        val expected = mapOf(
            FlickDirection.UP to ("\u0302" to "^"),
            FlickDirection.DOWN to ("\u0308" to "¨"),
            FlickDirection.DOWN_LEFT to ("\u0301" to "´"),
            FlickDirection.DOWN_RIGHT to ("\u0300" to "`"),
            FlickDirection.UP_LEFT to ("\u0303" to "~"),
            FlickDirection.UP_RIGHT to ("\u0304" to "¯"),
        )
        assertEquals(expected.mapValues { it.value.first }, amp.flick)
        for ((mark, label) in expected.values) assertEquals(label, amp.labelOf(mark))
    }

    @Test
    fun `the symbol and letter keys swipe the way they do there`() {
        assertEquals(
            mapOf(
                FlickDirection.UP_LEFT to "\\", FlickDirection.UP_RIGHT to "/",
                FlickDirection.UP to "|", FlickDirection.DOWN to "_",
            ),
            arms(phone.key("-")),
        )
        assertEquals(
            mapOf(
                FlickDirection.UP_LEFT to "‘", FlickDirection.UP_RIGHT to "’",
                FlickDirection.DOWN_LEFT to "“", FlickDirection.DOWN_RIGHT to "”", FlickDirection.UP to "\"",
            ),
            arms(phone.key("'")),
        )
        assertEquals(
            mapOf(
                FlickDirection.UP to "ê", FlickDirection.DOWN to "ë",
                FlickDirection.UP_RIGHT to "é", FlickDirection.DOWN_RIGHT to "è",
            ),
            arms(phone.key("e")),
        )
        assertEquals(mapOf(FlickDirection.UP to KeyAction.SendKey(61)), arms(phone.key("t")))
        assertEquals(
            mapOf(
                FlickDirection.DOWN_RIGHT to "à", FlickDirection.UP to "â",
                FlickDirection.DOWN to KeyAction.Edit(TextEditAction.SELECT_ALL),
            ),
            arms(phone.key("a")),
        )
        assertEquals(
            mapOf(FlickDirection.DOWN_LEFT to ",", FlickDirection.DOWN to ";", FlickDirection.UP to ":"),
            arms(phone.key(".")),
        )
        assertEquals(
            mapOf(
                FlickDirection.LEFT to "«", FlickDirection.RIGHT to "»",
                FlickDirection.UP to "<", FlickDirection.DOWN to ">",
            ),
            arms(phone.key("z")),
        )
        assertEquals(
            mapOf(
                FlickDirection.DOWN_RIGHT to "ç", FlickDirection.UP to "ĉ",
                FlickDirection.DOWN to KeyAction.Edit(TextEditAction.COPY),
            ),
            arms(phone.key("c")),
        )
        assertEquals(
            mapOf(
                FlickDirection.DOWN_LEFT to KeyAction.Edit(TextEditAction.PASTE),
                FlickDirection.DOWN_RIGHT to KeyAction.Edit(TextEditAction.PASTE),
            ),
            arms(phone.key("v")),
        )
        assertEquals(mapOf(FlickDirection.UP_LEFT to "!", FlickDirection.UP_RIGHT to "?"), arms(phone.key("m")))
        // A letter's arms are on its hold too.
        assertEquals(listOf("é", "è", "ê", "ë"), phone.key("e").longPress)
    }

    @Test
    fun `the modifiers, shift and delete keep their swipes`() {
        assertEquals(mapOf(FlickDirection.UP to KeyAction.CapsLock), arms(phone.keyDoing(KeyAction.Shift)))
        assertEquals(mapOf(FlickDirection.UP to KeyAction.ForwardDelete), arms(phone.keyDoing(KeyAction.Delete)))
        assertEquals(
            mapOf(
                FlickDirection.UP to KeyAction.SendKey(82),
                FlickDirection.DOWN to KeyAction.Tool(ToolbarTool.HIDE_KEYBOARD),
            ),
            arms(phone.keyDoing(KeyAction.Mod(ModifierKey.CTRL))),
        )
        assertEquals(
            mapOf(FlickDirection.DOWN to KeyAction.Tool(ToolbarTool.VOICE)),
            arms(phone.keyDoing(KeyAction.Mod(ModifierKey.ALT))),
        )
        assertEquals(
            mapOf(
                FlickDirection.UP to KeyAction.Mod(ModifierKey.META),
                FlickDirection.DOWN to KeyAction.Tool(ToolbarTool.SETTINGS),
            ),
            arms(phone.keyDoing(KeyAction.Fn)),
        )
        assertEquals(mapOf(FlickDirection.UP to KeyAction.EditorAction), arms(phone.keyDoing(KeyAction.Enter)))
    }

    @Test
    fun `the space bar has all eight of its swipes`() {
        val space = phone.keyDoing(KeyAction.Space)
        assertEquals(
            mapOf(
                FlickDirection.UP_LEFT to "\u00A0", FlickDirection.UP_RIGHT to "\u202F",
                FlickDirection.DOWN_RIGHT to "\u200D", FlickDirection.DOWN_LEFT to "\u200C",
                FlickDirection.LEFT to KeyAction.Edit(TextEditAction.LEFT),
                FlickDirection.RIGHT to KeyAction.Edit(TextEditAction.RIGHT),
                FlickDirection.UP to KeyAction.LanguageSwitch,
                FlickDirection.DOWN to KeyAction.LanguageSwitch,
            ),
            arms(space),
        )
        // The invisible characters draw as something.
        assertEquals("⍽", space.labelOf("\u00A0"))
        assertEquals("ZWJ", space.labelOf("\u200D"))
        assertTrue("the space bar's hold stays its own", space.longPress.isEmpty())
    }

    @Test
    fun `the compose key keeps its arrows as a swipe-only key`() {
        val arrows = phone.keys().first { it.isSwipeOnly() }
        assertEquals(
            mapOf(
                FlickDirection.LEFT to KeyAction.SendKey(21), FlickDirection.RIGHT to KeyAction.SendKey(22),
                FlickDirection.UP to KeyAction.SendKey(19), FlickDirection.DOWN to KeyAction.SendKey(20),
            ),
            arms(arrows),
        )
        assertTrue(phone.notes.any { it.pluralsRes == R.plurals.core_lang_foreign_labels_dropped })
    }

    @Test
    fun `the fn key opens a page of the keys in their fn forms`() {
        val fn = checkNotNull(phone.layout.layers[LayoutLayer.FN.key]) { "no Fn page" }
        val keys = fn.rows.flatten()
        fun tapping(label: String) = keys.first { it.label == label }
        assertEquals(phone.letters().rows.size, fn.rows.size)
        assertEquals(phone.letters().rowHeights, fn.rowHeights)
        // The digits are the function keys; their swipes are what they were.
        assertEquals(KeyAction.SendKey(131), tapping("F1").action)
        assertEquals(KeyAction.SendKey(131 + 9), tapping("F10").action)
        // Esc is Insert, and the hidden swipe under @ is F11.
        assertTrue(keys.any { it.action == KeyAction.SendKey(124) })
        val at = keys.first { it.label == "@" }
        assertEquals(KeyAction.SendKey(131 + 10), at.flickActions.getValue(FlickDirection.DOWN).action)
        // Letters and symbols take their fn forms, arms included.
        assertEquals("€", tapping("€").output ?: tapping("€").label)
        assertEquals("«", keys.first { it.flick[FlickDirection.LEFT] == "«" }.flick[FlickDirection.LEFT])
        assertTrue(keys.any { it.label == "æ" })
        // The arrows are Page Up, Page Down, Home and End.
        val arrows = keys.first { it.isSwipeOnly() }
        assertEquals(
            mapOf(
                FlickDirection.LEFT to KeyAction.SendKey(122), FlickDirection.RIGHT to KeyAction.SendKey(123),
                FlickDirection.UP to KeyAction.SendKey(92), FlickDirection.DOWN to KeyAction.SendKey(93),
            ),
            arms(arrows),
        )
        // The space bar types a no-break space, and the Fn key is the way back.
        assertTrue(keys.any { it.action == KeyAction.Text && it.output == "\u00A0" || it.label == "\u00A0" })
        assertTrue(keys.any { it.action == KeyAction.Fn })
    }

    @Test
    fun `a file's own fn mapping wins and a layout without an fn key gets no page`() {
        val text = """
            <keyboard bottom_row="false">
              <row><key c="a"/><key c="e"/><key c="backspace"/></row>
              <row><key c="fn"/><key width="3" c="space"/><key c="enter"/></row>
              <modmap><fn a="e" b="ə"/></modmap>
            </keyboard>
        """.trimIndent()
        val fn = checkNotNull(converted(text).layout.layers[LayoutLayer.FN.key])
        val labels = fn.rows.flatten().map { it.label }
        assertTrue("the file's mapping: $labels", "ə" in labels)
        assertTrue("the default one: $labels", "æ" in labels)
        assertNull(converted(qwerty).layout.layers[LayoutLayer.FN.key])
    }

    // ---- the corpus ----

    @Test
    fun `every layout in a real corpus converts and repairs cleanly`() {
        // Takes a folder of XML files from `UNEXPECTED_LAYOUTS` and skips
        // silently when it is unset, the way the other sweeps do.
        val folder = System.getenv("UNEXPECTED_LAYOUTS")?.let(::File) ?: return
        val files = folder.walkTopDown().filter { it.isFile && it.extension == "xml" }.toList()
        var layouts = 0
        val failures = mutableListOf<String>()
        for (file in files) {
            val text = runCatching { file.readText() }.getOrNull() ?: continue
            if (!UnexpectedLayouts.looksLikeUnexpected(text)) continue
            val converted = UnexpectedLayouts.convert(text, file.name)
            if (converted == null) {
                failures += file.name
                continue
            }
            layouts++
            val again = converted.layout.repair()
            if (again.repairNotes.isNotEmpty() || !converted.layout.copy(langId = "en").canBeEnabled()) {
                failures += file.name
            }
        }
        println("Unexpected Keyboard corpus: $layouts layouts from ${files.size} files")
        assertTrue("failed: $failures", failures.isEmpty())
    }
}
