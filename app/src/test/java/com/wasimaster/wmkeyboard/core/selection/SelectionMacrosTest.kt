package com.wasimaster.wmkeyboard.core.selection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The selection macro engine.
 *
 * Two halves, and the first is the one that matters: what a selection is read
 * as. Reading a filename as a link or an invoice total as a phone number puts
 * a chip on the keyboard that dials somebody, so the "ordinary text raises
 * nothing" cases below are the point of this file rather than filler.
 */
class SelectionMacrosTest {

    private val bd = listOf("+880 1XXX-XXXXXX")

    // ---- detection ----

    @Test
    fun `plain phone number is a phone number`() {
        assertEquals(SelectionKind.PHONE, SelectionMacros.detect("01712345678"))
        assertEquals(SelectionKind.PHONE, SelectionMacros.detect("+8801712345678"))
        assertEquals(SelectionKind.PHONE, SelectionMacros.detect("(555) 123-4567"))
    }

    @Test
    fun `address is an address`() {
        assertEquals(SelectionKind.EMAIL, SelectionMacros.detect("example@gmail.com"))
        assertEquals(SelectionKind.EMAIL, SelectionMacros.detect("first.last+tag@sub.example.co.uk"))
    }

    @Test
    fun `link is a link, with or without its scheme`() {
        assertEquals(SelectionKind.URL, SelectionMacros.detect("https://example.com"))
        assertEquals(SelectionKind.URL, SelectionMacros.detect("www.example.com/page?a=1"))
        assertEquals(SelectionKind.URL, SelectionMacros.detect("example.com/page"))
    }

    @Test
    fun `ordinary text raises nothing`() {
        val text = listOf(
            "Hello there",
            "the meeting is at 3",
            // Dates and money have the digits but not the shape.
            "12/04/2025",
            "1,234.56",
            // A filename ending that is also a top-level domain somewhere.
            "report.txt",
            "notes.zip",
            // A sentence that merely contains a number is the sentence.
            "call me on 01712345678 tomorrow",
            // An address inside prose is prose.
            "write to example@gmail.com about it",
            "",
            "   ",
        )
        for (selection in text) {
            assertEquals(selection, SelectionKind.TEXT, SelectionMacros.detect(selection))
        }
    }

    @Test
    fun `several lines are never one entity`() {
        assertEquals(SelectionKind.TEXT, SelectionMacros.detect("01712345678\n01812345678"))
    }

    @Test
    fun `a mask narrows what counts as a number`() {
        assertEquals(SelectionKind.PHONE, SelectionMacros.detect("01712345678", bd))
        // Right length, wrong country: eleven digits that no Bangladeshi
        // number starts with.
        assertEquals(SelectionKind.TEXT, SelectionMacros.detect("+15551234567", bd))
        // The same run with no mask set passes on shape alone.
        assertEquals(SelectionKind.PHONE, SelectionMacros.detect("+15551234567"))
    }

    // ---- the row ----

    @Test
    fun `each kind offers its own actions`() {
        val all = SelectionMacros.configurable.toSet()
        val phone = SelectionMacros.offer(SelectionKind.PHONE, all)
        assertTrue(SelectionMacro.CALL in phone)
        assertTrue(SelectionMacro.WHATSAPP in phone)
        assertTrue(SelectionMacro.ADD_CONTACT in phone)
        assertTrue(SelectionMacro.QR !in phone)
        assertTrue(SelectionMacro.FANCY !in phone)

        // Select all leads every row, and each kind's own lead comes next.
        val url = SelectionMacros.offer(SelectionKind.URL, all)
        assertEquals(listOf(SelectionMacro.SELECT_ALL, SelectionMacro.OPEN), url.take(2))
        assertTrue(SelectionMacro.QR in url)
        assertTrue(SelectionMacro.CALL !in url)
        assertTrue(SelectionMacro.ADD_CONTACT !in url)

        val email = SelectionMacros.offer(SelectionKind.EMAIL, all)
        assertEquals(listOf(SelectionMacro.SELECT_ALL, SelectionMacro.EMAIL), email.take(2))
        assertTrue(SelectionMacro.ADD_CONTACT in email)

        val text = SelectionMacros.offer(SelectionKind.TEXT, all)
        assertEquals(
            listOf(SelectionMacro.SELECT_ALL, SelectionMacro.COPY, SelectionMacro.CUT),
            text.take(3),
        )
        assertTrue(SelectionMacro.CALL !in text)
    }

    @Test
    fun `undo is first whenever there is one, and absent otherwise`() {
        val all = SelectionMacros.configurable.toSet()
        assertTrue(SelectionMacro.UNDO !in SelectionMacros.offer(SelectionKind.TEXT, all))
        val order = listOf(SelectionMacro.COPY, SelectionMacro.UNDO, SelectionMacro.SELECT_ALL)
        val row = SelectionMacros.offer(SelectionKind.TEXT, all, MacroGates(undoAvailable = true), order)
        assertEquals(SelectionMacro.UNDO, row.first())
        assertEquals(SelectionMacro.COPY, row[1])
    }

    @Test
    fun `the user's order is followed, the rest appended, stale and ladder members ignored`() {
        val all = SelectionMacros.configurable.toSet()
        val order = listOf(SelectionMacro.SHARE, SelectionMacro.CASE_CAMEL, SelectionMacro.COPY)
        val row = SelectionMacros.offer(SelectionKind.TEXT, all, MacroGates(), order)
        assertEquals(listOf(SelectionMacro.SHARE, SelectionMacro.COPY, SelectionMacro.SELECT_ALL), row.take(3))
        assertTrue(SelectionMacro.CASE_CAMEL !in row)
        assertTrue(SelectionMacro.CUT in row)
    }

    @Test
    fun `gates take their chips away`() {
        val all = SelectionMacros.configurable.toSet()
        val plain = SelectionMacros.offer(SelectionKind.TEXT, all)
        for (gated in listOf(
            SelectionMacro.PASTE, SelectionMacro.LINES_SORT, SelectionMacro.GRAMMAR_FIX, SelectionMacro.AI,
            SelectionMacro.TO_BANGLA, SelectionMacro.TO_BANGLISH, SelectionMacro.DIGITS_LATIN, SelectionMacro.COLOUR,
            SelectionMacro.MAP, SelectionMacro.CALENDAR, SelectionMacro.TIME_ZONES, SelectionMacro.CHAT_BOLD,
            SelectionMacro.JSON_FORMAT, SelectionMacro.BASE64_DECODE, SelectionMacro.URL_DECODE,
            SelectionMacro.EDIT_WORD,
        )) {
            assertTrue(gated.name, gated !in plain)
        }
        val open = MacroGates(
            clipboardHasText = true, grammarAvailable = true, aiAvailable = true, bengaliLoaded = true,
            chatSyntax = ChatSyntax.forPackage("com.whatsapp"),
            content = ContentFlags(multiLine = true, hasLatin = true, hasForeignDigits = true, base64 = true, urlEncoded = true),
        )
        val row = SelectionMacros.offer(SelectionKind.TEXT, all, open)
        for (on in listOf(
            SelectionMacro.PASTE, SelectionMacro.LINES_SORT, SelectionMacro.LINES_BULLET, SelectionMacro.GRAMMAR_FIX,
            SelectionMacro.AI, SelectionMacro.TO_BANGLA, SelectionMacro.DIGITS_LATIN, SelectionMacro.CHAT_BOLD,
            SelectionMacro.CHAT_MONO, SelectionMacro.BASE64_DECODE, SelectionMacro.URL_DECODE,
        )) {
            assertTrue(on.name, on in row)
        }
        // A multi-line selection has no "next" and nothing Bengali to romanise.
        assertTrue(SelectionMacro.FIND !in row)
        assertTrue(SelectionMacro.TO_BANGLISH !in row)
        // Threema has no monospace, so that chip alone stays off.
        val threema = open.copy(chatSyntax = ChatSyntax.forPackage("ch.threema.app"))
        assertTrue(SelectionMacro.CHAT_MONO !in SelectionMacros.offer(SelectionKind.TEXT, all, threema))
        assertTrue(SelectionMacro.CHAT_BOLD in SelectionMacros.offer(SelectionKind.TEXT, all, threema))
    }

    @Test
    fun `to bangla needs latin without bengali, to banglish needs bengali`() {
        val all = SelectionMacros.configurable.toSet()
        val latin = ContentFlags(hasLatin = true)
        val mixed = ContentFlags(hasLatin = true, hasBengali = true)
        assertTrue(SelectionMacro.TO_BANGLA in SelectionMacros.offer(SelectionKind.TEXT, all, MacroGates(bengaliLoaded = true, content = latin)))
        assertTrue(SelectionMacro.TO_BANGLA !in SelectionMacros.offer(SelectionKind.TEXT, all, MacroGates(bengaliLoaded = false, content = latin)))
        assertTrue(SelectionMacro.TO_BANGLA !in SelectionMacros.offer(SelectionKind.TEXT, all, MacroGates(bengaliLoaded = true, content = mixed)))
        assertTrue(SelectionMacro.TO_BANGLISH in SelectionMacros.offer(SelectionKind.TEXT, all, MacroGates(content = mixed)))
    }

    @Test
    fun `fix spacing waits for its downloads and for Korean text`() {
        val all = SelectionMacros.configurable.toSet()
        val korean = SelectionMacros.detectContent("나는학교에간다")
        assertTrue(korean.hasHangul)
        assertTrue(SelectionMacro.KOREAN_SPACING in SelectionMacros.offer(SelectionKind.TEXT, all, MacroGates(koreanSpacing = true, content = korean)))
        assertTrue(SelectionMacro.KOREAN_SPACING !in SelectionMacros.offer(SelectionKind.TEXT, all, MacroGates(content = korean)))
        assertTrue(SelectionMacro.KOREAN_SPACING !in SelectionMacros.offer(SelectionKind.TEXT, all, MacroGates(koreanSpacing = true, content = SelectionMacros.detectContent("hello"))))
    }

    @Test
    fun `the hindi pair is for someone typing hindi phonetically, both ways`() {
        val all = SelectionMacros.configurable.toSet()
        val latin = ContentFlags(hasLatin = true)
        val devanagari = ContentFlags(hasDevanagari = true)
        val mixed = ContentFlags(hasLatin = true, hasDevanagari = true)
        fun offer(loaded: Boolean, content: ContentFlags) =
            SelectionMacros.offer(SelectionKind.TEXT, all, MacroGates(hindiLoaded = loaded, content = content))
        assertTrue(SelectionMacro.TO_HINDI in offer(true, latin))
        assertTrue(SelectionMacro.TO_HINDI !in offer(false, latin))
        assertTrue(SelectionMacro.TO_HINDI !in offer(true, mixed))
        assertTrue(SelectionMacro.TO_HINGLISH in offer(true, devanagari))
        assertTrue(SelectionMacro.TO_HINGLISH in offer(true, mixed))
        // Devanagari is Marathi and Nepali too: no Hindi, no offer to read it as Hindi.
        assertTrue(SelectionMacro.TO_HINGLISH !in offer(false, devanagari))
        // Loading Hindi says nothing about Bengali, and the other way round.
        assertTrue(SelectionMacro.TO_BANGLA !in offer(true, latin))
    }

    @Test
    fun `zawgyi is offered on burmese and nowhere else`() {
        val all = SelectionMacros.configurable.toSet()
        fun offer(content: ContentFlags) = SelectionMacros.offer(SelectionKind.TEXT, all, MacroGates(content = content))
        assertTrue(SelectionMacro.ZAWGYI in offer(ContentFlags(hasMyanmar = true)))
        assertTrue(SelectionMacro.ZAWGYI in offer(ContentFlags(hasLatin = true, hasMyanmar = true)))
        assertTrue(SelectionMacro.ZAWGYI !in offer(ContentFlags(hasLatin = true)))
        assertTrue(SelectionMacro.ZAWGYI !in offer(ContentFlags(hasBengali = true)))
        assertTrue(SelectionMacro.ZAWGYI in SelectionMacros.defaultMacros)
        assertEquals(MacroCategory.CONVERT, SelectionMacro.ZAWGYI.category)
        // Either encoding is Myanmar letters; the digits alone are not.
        assertTrue(SelectionMacros.detectContent("\u1019\u103C\u1014\u103A\u1019\u102C").hasMyanmar)
        assertTrue(SelectionMacros.detectContent("\u103B\u1019\u1014\u1039\u1019\u102C").hasMyanmar)
        assertFalse(SelectionMacros.detectContent("\u1042\u1040\u1042\u1046").hasMyanmar)
        assertTrue(SelectionMacros.detectContent("\u1042\u1040\u1042\u1046").hasForeignDigits)
        assertFalse(SelectionMacros.detectContent("আমি ভালো").hasMyanmar)
    }

    @Test
    fun `translate ships on, just before the AI chip`() {
        // #434: the Translate tool is how a selection in a language the user
        // cannot read gets read, and it must not be mistaken for the AI's own.
        assertTrue(SelectionMacro.TRANSLATE in SelectionMacros.defaultMacros)
        val order = SelectionMacros.defaultOrder
        assertEquals(order.indexOf(SelectionMacro.AI) - 1, order.indexOf(SelectionMacro.TRANSLATE))
        assertTrue(SelectionMacro.SEARCH !in SelectionMacros.defaultMacros)
    }

    @Test
    fun `the lists agree with each other`() {
        assertEquals(SelectionMacros.configurable.toSet() - SelectionMacros.ladderOnly, SelectionMacros.defaultOrder.toSet())
        assertEquals(SelectionMacros.defaultOrder.size, SelectionMacros.defaultOrder.distinct().size)
        assertEquals(SelectionMacro.entries.toSet() - SelectionMacros.fixedCaseMacros.toSet(), SelectionMacros.configurable.toSet())
        assertTrue(SelectionMacros.defaultMacros.all { it in SelectionMacros.configurable })
        val unsafe = SelectionMacro.entries.filter { !it.directBootSafe }.toSet()
        assertEquals(
            SelectionMacro.entries.filter { it.leavesApp }.toSet() + SelectionMacro.PASTE + SelectionMacro.READ_ALOUD +
                // The notes file is behind the lock too (5d175e9f5), and so are the snippets.
                SelectionMacro.SAVE_NOTE +
                SelectionMacro.SNIPPET +
                // So is the personal dictionary, and the rest read files from storage.
                SelectionMacro.EDIT_WORD +
                SelectionMacro.KOREAN_SPACING +
                SelectionMacro.ADD_NIKUD +
                SelectionMacro.ADD_TASHKEEL +
                SelectionMacro.ADD_FURIGANA +
                SelectionMacro.RESTORE_YO +
                // vidyut-lipi's library is a download into storage too.
                SelectionMacro.CONVERT_SCRIPT,
            unsafe,
        )
        assertEquals(
            SelectionMacros.fixedCaseMacros + SelectionMacro.CASE_CAMEL,
            SelectionMacros.caseLadder(setOf(SelectionMacro.CASE_CAMEL, SelectionMacro.COPY)),
        )
    }

    @Test
    fun `ordinary text raises no content flags`() {
        for (text in listOf("Hello there", "12/04/2025", "report.txt", "Password", "50% off", "the meeting is at 3")) {
            val latin = text.any { it in 'a'..'z' || it in 'A'..'Z' }
            assertEquals(text, ContentFlags(hasLatin = latin), SelectionMacros.detectContent(text))
        }
    }

    @Test
    fun `content flags read what is there`() {
        assertTrue(SelectionMacros.detectContent("ami valo asi").hasLatin)
        assertTrue(SelectionMacros.detectContent("আমি ভালো").hasBengali)
        assertTrue(SelectionMacros.detectContent("कैसे हो").hasDevanagari)
        assertFalse(SelectionMacros.detectContent("আমি ভালো").hasDevanagari)
        // Its digits and the danda are not words, and the digits still count as foreign.
        assertFalse(SelectionMacros.detectContent("२०२४ ।").hasDevanagari)
        assertTrue(SelectionMacros.detectContent("२०२४").hasForeignDigits)
        assertTrue(SelectionMacros.detectContent("০১৭").hasForeignDigits)
        assertTrue(SelectionMacros.detectContent("a\nb").multiLine)
        assertFalse(SelectionMacros.detectContent("a\n\n").multiLine)
        assertEquals(ColourForm.HEX, SelectionMacros.detectContent("#336699").colour?.form)
        assertEquals(JsonReformat.Shape.MINIFIED, SelectionMacros.detectContent("""{"a":1}""").jsonShape)
        assertTrue(SelectionMacros.detectContent("SGVsbG8gd29ybGQ=").base64)
        assertTrue(SelectionMacros.detectContent("a%20b").urlEncoded)
        // Dates and places only when asked for.
        assertNull(SelectionMacros.detectContent("14 Sep 2026").dateTime)
        assertNull(SelectionMacros.detectContent("12 Baker Street").place)
        val options = DetectOptions(dateTime = true, place = true, nowMillis = 0L)
        assertTrue(SelectionMacros.detectContent("14 Sep 2026", options).dateTime?.hasDate == true)
        assertTrue(SelectionMacros.detectContent("12 Baker Street", options).place is Place.Address)
        assertNull(SelectionMacros.detectContent("14 Sep 2026", options).place)
        // A long paragraph with everything on stays cheap and quiet.
        val paragraph = "lorem ipsum dolor sit amet ".repeat(150)
        val flags = SelectionMacros.detectContent(paragraph, options)
        assertEquals(ContentFlags(hasLatin = true), flags)
    }

    @Test
    fun `select all leads every row after undo, and ships on`() {
        for (kind in SelectionKind.entries) {
            assertEquals(kind.name, listOf(SelectionMacro.UNDO, SelectionMacro.SELECT_ALL), SelectionMacros.macrosFor(kind).take(2))
        }
        assertEquals(listOf(SelectionMacro.UNDO, SelectionMacro.SELECT_ALL), SelectionMacros.configurable.take(2))
        assertTrue(SelectionMacro.SELECT_ALL in SelectionMacros.defaultMacros)
        assertTrue(SelectionMacro.UNDO in SelectionMacros.defaultMacros)
    }

    @Test
    fun `select all is dropped once the whole field is selected`() {
        val all = SelectionMacros.configurable.toSet()
        for (kind in SelectionKind.entries) {
            val partial = SelectionMacros.offer(kind, all)
            // Nothing else on the row moves: only the chips with nothing to take,
            // and the line moves, since the whole text has nowhere to go.
            val gone = setOf(SelectionMacro.SELECT_ALL, SelectionMacro.FIND, SelectionMacro.LINES_UP, SelectionMacro.LINES_DOWN)
            assertEquals(kind.name, partial - gone, SelectionMacros.offer(kind, all, MacroGates(wholeField = true)))
        }
    }

    @Test
    fun `a macro the user switched off is never offered`() {
        val offered = SelectionMacros.offer(
            SelectionKind.PHONE,
            SelectionMacros.defaultMacros - SelectionMacro.WHATSAPP,
        )
        assertTrue(SelectionMacro.WHATSAPP !in offered)
        assertTrue(SelectionMacro.CALL in offered)
    }

    @Test
    fun `missing apps and tools take their chips away`() {
        val all = SelectionMacros.configurable.toSet()
        val phone = SelectionMacros.offer(SelectionKind.PHONE, all, MacroGates(whatsAppInstalled = false))
        assertTrue(SelectionMacro.WHATSAPP !in phone)
        val url = SelectionMacros.offer(SelectionKind.URL, all, MacroGates(qrAvailable = false))
        assertTrue(SelectionMacro.QR !in url)
    }

    @Test
    fun `format is dropped when it would do nothing`() {
        val all = SelectionMacros.configurable.toSet()
        assertTrue(SelectionMacro.FORMAT !in SelectionMacros.offer(SelectionKind.URL, all, MacroGates(formattable = false)))
        assertTrue(SelectionMacro.FORMAT in SelectionMacros.offer(SelectionKind.URL, all))
    }

    @Test
    fun `fancy is offered on plain text and on no entity`() {
        val all = SelectionMacros.configurable.toSet()
        assertTrue(SelectionMacro.FANCY in SelectionMacros.offer(SelectionKind.TEXT, all))
        // A styled link is not a link and a styled number cannot be dialled.
        for (kind in listOf(SelectionKind.PHONE, SelectionKind.EMAIL, SelectionKind.URL)) {
            assertTrue(kind.name, SelectionMacro.FANCY !in SelectionMacros.offer(kind, all))
        }
    }

    @Test
    fun `the case ladder is never on the bar itself`() {
        for (macro in SelectionMacros.fixedCaseMacros) {
            assertTrue(macro !in SelectionMacros.configurable)
            for (kind in SelectionKind.entries) {
                assertTrue(macro !in SelectionMacros.macrosFor(kind))
            }
        }
        for (macro in SelectionMacros.ladderOnly) {
            assertTrue(macro in SelectionMacros.configurable)
            for (kind in SelectionKind.entries) {
                assertTrue(macro !in SelectionMacros.macrosFor(kind))
            }
        }
    }

    @Test
    fun `the code cases ride the case ladder`() {
        assertEquals("helloWorld", SelectionMacros.applyCase("Hello World", SelectionMacro.CASE_CAMEL))
        assertEquals("HELLO_WORLD", SelectionMacros.applyCase("hello world", SelectionMacro.CASE_CONSTANT))
        assertNull(SelectionMacros.applyCase("helloWorld", SelectionMacro.CASE_CAMEL))
    }

    // ---- formatting ----

    @Test
    fun `a number is rewritten in the user's own mask`() {
        assertEquals("+880 1712-345678", SelectionMacros.formatPhone("01712345678", bd))
        assertEquals("+880 1712-345678", SelectionMacros.formatPhone("+8801712345678", bd))
        assertEquals("+880 1712-345678", SelectionMacros.formatPhone("01712 345678", bd))
    }

    @Test
    fun `with no mask a number falls back to its digits`() {
        assertEquals("+8801712345678", SelectionMacros.formatPhone("+880 1712 345678", emptyList()))
        assertEquals("01712345678", SelectionMacros.formatPhone("01712-345678", emptyList()))
    }

    @Test
    fun `format returns null when it would change nothing`() {
        assertNull(SelectionMacros.format("+880 1712-345678", SelectionKind.PHONE, bd))
        assertNull(SelectionMacros.format("https://example.com/a", SelectionKind.URL))
        assertNull(SelectionMacros.format("example@gmail.com", SelectionKind.EMAIL))
        // Plain text is the case ladder's business, never this.
        assertNull(SelectionMacros.format("Hello", SelectionKind.TEXT))
    }

    @Test
    fun `a link loses its trackers and keeps everything else`() {
        assertEquals(
            "https://example.com/a?id=7#top",
            SelectionMacros.formatUrl("https://example.com/a?utm_source=x&id=7&fbclid=abc#top"),
        )
        assertEquals(
            "https://example.com/a",
            SelectionMacros.formatUrl("https://example.com/a?utm_campaign=spring"),
        )
        // A bare domain gains the scheme it was missing and nothing else.
        assertEquals("https://example.com/a", SelectionMacros.formatUrl("example.com/a"))
    }

    @Test
    fun `remove trackers cleans links inside text, long links and the user's own names`() {
        assertEquals(
            "see https://x.com/a?id=1, and www.y.org/b.",
            SelectionMacros.stripTrackersInText("see https://x.com/a?id=1&utm_source=n, and www.y.org/b?fbclid=2."),
        )
        assertNull(SelectionMacros.stripTrackersInText("what? https://x.com/a?id=1"))
        assertTrue(SelectionMacros.detectContent("read this https://x.com/a?gclid=9 now").hasTrackers)

        val long = "https://shop.example/p?id=7&" + (1..40).joinToString("&") { "utm_x$it=value$it" }
        assertTrue(long.length > 320)
        assertEquals(SelectionKind.URL, SelectionMacros.detect(long))
        assertEquals("https://shop.example/p?id=7", SelectionMacros.stripTrackers(long))

        assertEquals("https://x.com/a?id=1", SelectionMacros.stripTrackers("https://x.com/a?id=1&abc_k=2&zz=3", listOf("abc_*", "ZZ")))
        assertNull(SelectionMacros.stripTrackers("https://x.com/a?id=1", listOf("*")))
    }

    @Test
    fun `the user's own names skip the sites written after them (#1470)`() {
        val own = listOf("s !wordpress.com !example.org", "ref_*")
        assertEquals("https://blog.net/a/", SelectionMacros.stripTrackers("https://blog.net/a/?s=x", own))
        assertNull(SelectionMacros.stripTrackers("https://www.example.org/?s=lamp", own))
        assertNull(SelectionMacros.stripTrackers("https://news.wordpress.com/?s=lamp", own))
        assertEquals(
            "https://example.org/?s=lamp",
            SelectionMacros.stripTrackers("https://example.org/?s=lamp&ref_id=2", own),
        )
        // A line of sites alone leaves those sites' links as they are.
        val alone = listOf("!example.com")
        assertNull(SelectionMacros.stripTrackers("https://shop.example.com/p?utm_source=n", alone))
        assertEquals("https://x.com/a", SelectionMacros.stripTrackers("https://x.com/a?utm_source=n", alone))
    }

    @Test
    fun `an own name with at-signs goes only on those sites (#1470)`() {
        val own = listOf("s @example.org !blog.example.org", "ref_*")
        assertEquals("https://www.example.org/a", SelectionMacros.stripTrackers("https://www.example.org/a?s=x", own))
        assertNull(SelectionMacros.stripTrackers("https://blog.example.org/?s=lamp", own))
        assertNull(SelectionMacros.stripTrackers("https://other.net/?s=lamp", own))
        // Only its own line is limited: the other names and the built-in list go everywhere.
        assertEquals(
            "https://other.net/?s=lamp",
            SelectionMacros.stripTrackers("https://other.net/?s=lamp&ref_id=2&utm_source=n", own),
        )
        // A line of sites alone limits the whole cleaning to them.
        val alone = listOf("@example.com", "@example.org")
        assertEquals("https://shop.example.com/p", SelectionMacros.stripTrackers("https://shop.example.com/p?utm_source=n", alone))
        assertEquals("https://example.org/p", SelectionMacros.stripTrackers("https://example.org/p?utm_source=n", alone))
        assertNull(SelectionMacros.stripTrackers("https://x.com/a?utm_source=n", alone))
    }

    @Test
    fun `the own names editor keeps a name's sites on its line (#1470)`() {
        assertEquals(
            listOf("s !wordpress.com !example.org", "utm_x", "zz", "!example.com"),
            LinkCleaning.parseExtra("s !wordpress.com  !example.org\n?utm_x=1 &zz\n!example.com\n\n!"),
        )
        assertEquals(
            listOf("s @example.org !blog.example.org", "@example.com"),
            LinkCleaning.parseExtra("s @example.org !blog.example.org\n@example.com\n@"),
        )
    }

    @Test
    fun `remove trackers unwraps redirects and knows what each site adds`() {
        assertEquals(
            "https://example.com/a?id=1",
            SelectionMacros.stripTrackers(
                "https://www.google.com/url?sa=t&q=https%3A%2F%2Fexample.com%2Fa%3Fid%3D1%26utm_source%3Dx&usg=AOv",
            ),
        )
        assertEquals(
            "https://example.com/p",
            SelectionMacros.stripTrackers("https://l.facebook.com/l.php?u=https%3A%2F%2Fexample.com%2Fp%3Ffbclid%3D9&h=AT0"),
        )
        // A wrapper whose value is not a whole link is left alone.
        assertNull(SelectionMacros.stripTrackers("https://www.google.com/url?q=hello"))

        assertEquals(
            "https://www.amazon.co.uk/dp/B0ABC?th=1",
            SelectionMacros.stripTrackers("https://www.amazon.co.uk/dp/B0ABC/ref=sr_1_3?th=1&qid=17&sr=8-3&pd_rd_w=x"),
        )
        assertEquals("amazon.com/dp/B0ABC", SelectionMacros.stripTrackers("amazon.com/dp/B0ABC/ref=cm_sw_r"))
        assertEquals("https://youtu.be/abc?t=42", SelectionMacros.stripTrackers("https://youtu.be/abc?si=Q&feature=shared&t=42"))
        assertEquals("https://x.com/u/status/1", SelectionMacros.stripTrackers("https://x.com/u/status/1?s=20&t=AbC"))
        assertEquals(
            "https://www.google.com/search?q=cats",
            SelectionMacros.stripTrackers("https://www.google.com/search?q=cats&sca_esv=1&ei=Z&ved=0a"),
        )
        // Names only one site tracks with stay everywhere else.
        assertNull(SelectionMacros.stripTrackers("https://example.com/v?feature=dark&t=42&source=hp"))
        assertNull(SelectionMacros.stripTrackers("https://example.com/a#x?utm_source=y"))

        assertEquals(
            "look: amazon.com/dp/B0ABC.",
            SelectionMacros.stripTrackersInText("look: amazon.com/dp/B0ABC/ref=cm_sw_r."),
        )
    }

    @Test
    fun `by default only trackers come off a product page, its other parameters and path stay`() {
        // Link Cleaner's allow-list is a choice, not the default (it can drop a seller or a size).
        assertEquals(
            "https://www.amazon.com/Lamp-Shade/dp/B0ABCDEFGH?th=1&smid=A1",
            SelectionMacros.stripTrackers("https://www.amazon.com/Lamp-Shade/dp/B0ABCDEFGH/ref=sr_1_3?th=1&smid=A1&tag=x-20&qid=9"),
        )
        assertNull(SelectionMacros.stripTrackers("https://www.walmart.com/ip/Desk-Lamp/123456"))
        assertNull(SelectionMacros.stripTrackers("https://www.youtube.com/watch?v=abc&ab_channel=Z"))
    }

    @Test
    fun `a TikTok share link comes back as just the video, by default (#1470)`() {
        val shared = "https://www.tiktok.com/@someone/video/7123456789012345678?_r=1&u_code=e549&preview_pb=0" +
            "&sharer_language=en&_d=f2877&share_item_id=77094&source=h5_m&timestamp=1795010922&user_id=7170" +
            "&sec_user_id=MS4w&social_share_type=0&utm_source=whatsapp&utm_campaign=client_share&share_iid=7707" +
            "&share_link_id=eeb3&share_app_id=1233&ugbiz_name=MAIN&ug_btm=b2001&sp_root_share_link_id=eeb3" +
            "&link_reflow_popup_iteration_sharer=%7B%22click_empty_to_play%22%3A1%7D&panel_source_v2=share_panel" +
            "&share_enter_from=homepage_hot&item_author_type=2&enable_checksum=1&sp_level=1&sp_root_u=e549&sp_root_d=f2877"
        assertEquals("https://www.tiktok.com/@someone/video/7123456789012345678", SelectionMacros.stripTrackers(shared))
        // Pages with no parameters of their own keep only what opens them.
        assertEquals("https://x.com/u/status/1", SelectionMacros.stripTrackers("https://x.com/u/status/1?lang=en&xyz=1"))
        assertEquals(
            "https://www.instagram.com/p/AbC/?img_index=2",
            SelectionMacros.stripTrackers("https://www.instagram.com/p/AbC/?img_index=2&igsh=x&new=1"),
        )
        assertEquals(
            "https://open.spotify.com/episode/1?t=30",
            SelectionMacros.stripTrackers("https://open.spotify.com/episode/1?si=a&t=30&context=b"),
        )
        // Other cleaners' trackers, generic and per site.
        assertEquals("https://shop.example/p?id=1", SelectionMacros.stripTrackers("https://shop.example/p?id=1&itm_source=hp&elqtrackid=9&ysclid=k"))
        assertEquals("https://www.temu.com/g-1.html", SelectionMacros.stripTrackers("https://www.temu.com/g-1.html?_x_ads_id=1&refer_page_id=2"))
        assertEquals(
            "https://www.amazon.com/s?k=lamp",
            SelectionMacros.stripTrackers("https://www.amazon.com/s?k=lamp&hvadid=1&hvdev=c&adgrpid=2"),
        )
        assertEquals("https://example.com/p", SelectionMacros.stripTrackers("https://www.googleadservices.com/pagead/aclk?sa=L&adurl=https%3A%2F%2Fexample.com%2Fp"))
    }

    @Test
    fun `X loses its share token and its other trackers, on posts and everywhere else (#1606)`() {
        for (host in listOf("x.com", "www.x.com", "mobile.x.com", "twitter.com", "mobile.twitter.com")) {
            assertEquals(
                "https://$host/getpeid/status/2108263437054751157",
                SelectionMacros.stripTrackers("https://$host/getpeid/status/2108263437054751157?a=gZJlQNFNrbPEbeiZ3LI"),
            )
        }
        assertEquals("https://x.com/i/web/status/1", SelectionMacros.stripTrackers("https://x.com/i/web/status/1?s=46&a=Z"))
        assertEquals("https://x.com/u/article/1", SelectionMacros.stripTrackers("https://x.com/u/article/1?a=Z&zz=1"))
        assertEquals("https://x.com/u/status/1/photo/2", SelectionMacros.stripTrackers("https://x.com/u/status/1/photo/2?a=Z"))
        assertEquals("https://x.com/getpeid", SelectionMacros.stripTrackers("https://x.com/getpeid?a=Z&cxt=HH&refsrc=email&twclid=2"))
        assertEquals(
            "https://x.com/search?q=cats&f=live",
            SelectionMacros.stripTrackers("https://x.com/search?q=cats&src=typed_query&f=live"),
        )
        // What a post box is opened with is not a tracker, and `a` is X's only on X.
        assertNull(SelectionMacros.stripTrackers("https://x.com/intent/post?text=hi&url=https%3A%2F%2Fexample.com&via=u"))
        assertNull(SelectionMacros.stripTrackers("https://example.com/status/1?a=1&src=2"))
        assertNull(SelectionMacros.stripTrackers("https://notx.com/u/status/1?a=1"))
        assertEquals(
            "see https://x.com/u/status/1, it's good",
            SelectionMacros.stripTrackersInText("see https://x.com/u/status/1?a=Zq, it's good"),
        )
    }

    @Test
    fun `known pages keep only what opens them and products are cut to their number`() {
        val known = LinkCleaning(rewrites = setOf(LinkRewrite.KNOWN_PAGES))
        assertEquals(
            "https://www.amazon.com/dp/B0ABCDEFGH",
            SelectionMacros.stripTrackers("https://www.amazon.com/Lamp-Shade/dp/B0ABCDEFGH/ref=sr_1_3?th=1&smid=A1&tag=x-20", known),
        )
        assertEquals("https://www.amazon.de/dp/B0ABCDEFGH", SelectionMacros.stripTrackers("https://www.amazon.de/gp/product/B0ABCDEFGH?psc=1", known))
        assertEquals("https://www.walmart.com/ip/123456", SelectionMacros.stripTrackers("https://www.walmart.com/ip/Desk-Lamp/123456?classType=VARIANT", known))
        assertEquals("https://www.bestbuy.com/site/6505727.p", SelectionMacros.stripTrackers("https://www.bestbuy.com/site/some-tv-65/6505727.p?skuId=6505727", known))
        assertEquals("https://www.ebay.com/itm/1234567?var=55", SelectionMacros.stripTrackers("https://www.ebay.com/itm/Old-Lamp/1234567?var=55&mkevt=1&abc=2", known))
        assertEquals("https://www.etsy.com/uk/listing/987", SelectionMacros.stripTrackers("https://www.etsy.com/uk/listing/987/handmade-mug?ls=r", known))
        assertEquals(
            "https://www.youtube.com/watch?v=abc&t=42",
            SelectionMacros.stripTrackers("https://www.youtube.com/watch?v=abc&ab_channel=Z&t=42", known),
        )
        assertEquals("https://x.com/u/status/1", SelectionMacros.stripTrackers("https://x.com/u/status/1?lang=en", known))
        assertEquals(
            "https://play.google.com/store/apps/details?id=com.a",
            SelectionMacros.stripTrackers("https://play.google.com/store/apps/details?id=com.a&hl=en&referrer=utm", known),
        )
        // Pages it does not fully know keep everything but trackers.
        assertNull(SelectionMacros.stripTrackers("https://www.amazon.com/s?k=lamp&rh=n", known))
        assertTrue(SelectionMacros.detectContent("amazon.com/Lamp/dp/B0ABCDEFGH", DetectOptions(links = known)).hasTrackers)
        assertFalse(SelectionMacros.detectContent("amazon.com/Lamp/dp/B0ABCDEFGH").hasTrackers)
    }

    @Test
    fun `strict takes every parameter but the ones that name the page`() {
        val strict = LinkCleaning(rewrites = setOf(LinkRewrite.STRICT))
        assertEquals("https://shop.example/a?id=7", SelectionMacros.stripTrackers("https://shop.example/a?id=7&colour=red&x=1", strict))
        assertEquals("https://example.com/s?q=cats#r", SelectionMacros.stripTrackers("https://example.com/s?q=cats&lang2=x#r", strict))
        assertEquals(
            "https://www.webtoons.com/en/x/viewer?title_no=1&episode_no=2",
            SelectionMacros.stripTrackers("https://www.webtoons.com/en/x/viewer?title_no=1&episode_no=2&webtoon-platform-redirect=true", strict),
        )
    }

    @Test
    fun `more redirect wrappers unwrap, Base64 and relative ones too`() {
        assertEquals("https://example.com/a?b=1", SelectionMacros.stripTrackers("https://href.li/?https://example.com/a?b=1"))
        assertEquals("https://example.com/p", SelectionMacros.stripTrackers("https://cts.businesswire.com/ct/CT?id=1&url=https%3A%2F%2Fexample.com%2Fp"))
        // aHR0cHM6Ly9leGFtcGxlLmNvbS9w is https://example.com/p
        assertEquals("https://example.com/p", SelectionMacros.stripTrackers("https://www.bing.com/ck/a?!&&p=1&u=a1aHR0cHM6Ly9leGFtcGxlLmNvbS9w&ntb=1"))
        assertEquals(
            "https://www.youtube.com/watch?v=abc",
            SelectionMacros.stripTrackers("https://www.youtube.com/attribution_link?a=x&u=%2Fwatch%3Fv%3Dabc%26feature%3Dshare"),
        )
        // A scheme-less link whose query holds another link reads its own host.
        assertEquals("example.com/a", SelectionMacros.stripTrackers("example.com/a?utm_source=https://other.com"))
    }

    @Test
    fun `link rewrites are each the user's choice`() {
        fun clean(url: String, vararg on: LinkRewrite) = SelectionMacros.stripTrackers(url, LinkCleaning(rewrites = on.toSet()))
        assertEquals("https://youtu.be/dQw4w9WgXcQ?t=42", clean("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=42&si=Q", LinkRewrite.YOUTUBE_SHORT))
        assertEquals("youtu.be/dQw4w9WgXcQ", clean("m.youtube.com/shorts/dQw4w9WgXcQ?feature=share", LinkRewrite.YOUTUBE_SHORT))
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", clean("https://www.youtube.com/shorts/dQw4w9WgXcQ", LinkRewrite.YOUTUBE_SHORTS_AS_VIDEOS))
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", clean("https://music.youtube.com/watch?v=dQw4w9WgXcQ&si=Q", LinkRewrite.YOUTUBE_MUSIC_AS_YOUTUBE))
        // Music stays music unless asked, even when shortening.
        assertEquals("https://music.youtube.com/watch?v=dQw4w9WgXcQ", clean("https://music.youtube.com/watch?v=dQw4w9WgXcQ&si=Q", LinkRewrite.YOUTUBE_SHORT))
        assertEquals("https://fixupx.com/u/status/1", clean("https://x.com/u/status/1?s=20", LinkRewrite.TWITTER_EMBEDS))
        assertEquals("https://fxtwitter.com/u/status/1", clean("https://twitter.com/u/status/1", LinkRewrite.TWITTER_EMBEDS))
        assertNull(clean("https://x.com/", LinkRewrite.TWITTER_EMBEDS))
        assertEquals(
            "https://fxbsky.app/profile/a.bsky.social/post/3k",
            clean("https://bsky.app/profile/a.bsky.social/post/3k", LinkRewrite.BLUESKY_EMBEDS),
        )
        assertEquals(
            "https://ru.wikipedia.org/wiki/Москва",
            clean("https://ru.wikipedia.org/wiki/%D0%9C%D0%BE%D1%81%D0%BA%D0%B2%D0%B0", LinkRewrite.READABLE),
        )
        // ASCII escapes, spaces and invisible marks stay encoded.
        assertNull(clean("https://example.com/a%20b%2Fc?q=x%26y", LinkRewrite.READABLE))
        assertNull(clean("https://example.com/%E2%80%AEevil", LinkRewrite.READABLE))
        assertEquals(
            "see https://fixupx.com/u/status/1 now",
            SelectionMacros.stripTrackersInText("see https://x.com/u/status/1 now", LinkCleaning(rewrites = setOf(LinkRewrite.TWITTER_EMBEDS))),
        )
        assertEquals(setOf(LinkRewrite.STRICT, LinkRewrite.READABLE), LinkRewrite.decode(LinkRewrite.encode(setOf(LinkRewrite.READABLE, LinkRewrite.STRICT)) + ",GONE"))
    }

    @Test
    fun `trackers after the hash come off only when asked (#1470)`() {
        val on = LinkCleaning(rewrites = setOf(LinkRewrite.FRAGMENT_TRACKERS))
        val page = "https://www.mercadolibre.com.mx/microfono/p/MLM15161567"
        val shared = "$page#reco_item_pos=2&reco_backend=machinalis&reco_backend_type=function&reco_client=home" +
            "&reco_id=25e5f982-4a90&c_id=/home/navigation-recommendations/element&c_element_order=3&c_uid=3b680aeb"
        assertNull(SelectionMacros.stripTrackers(shared))
        assertEquals(page, SelectionMacros.stripTrackers(shared, on))
        assertEquals("see $page, ok", SelectionMacros.stripTrackersInText("see $shared, ok", on))
        assertFalse(SelectionMacros.detectContent(shared).hasTrackers)
        assertTrue(SelectionMacros.detectContent(shared, DetectOptions(links = on)).hasTrackers)
        // The offer and its variant are not trackers, and stay in order.
        assertEquals(
            "https://produto.mercadolivre.com.br/MLB-1#searchVariation=MLB9&wid=MLB3261807123",
            SelectionMacros.stripTrackers(
                "https://produto.mercadolivre.com.br/MLB-1#polycard_client=search&searchVariation=MLB9&wid=MLB3261807123" +
                    "&position=20&search_layout=grid&tracking_id=a8b42ab2-fdd2-4bec-8406-b3bcc19fc4d6",
                on,
            ),
        )
        // Names every site is tracked with, beside a query that is cleaned as ever.
        assertEquals(
            "https://example.com/a?id=7#tab=2",
            SelectionMacros.stripTrackers("https://example.com/a?id=7&fbclid=1#utm_source=x&tab=2&UTM_Medium=y", on),
        )
        // One site's names stay on every other, and what it takes from a query stays after the #.
        assertNull(SelectionMacros.stripTrackers("https://example.com/a#reco_id=1&position=3", on))
        assertNull(SelectionMacros.stripTrackers("https://medium.com/a#source=hp", on))
        assertNull(SelectionMacros.stripTrackers("https://x.com/u/status/1#lang=en", on))
    }

    @Test
    fun `the user's own names come off after the hash too, and strict never reaches it (#1470)`() {
        val on = LinkCleaning(listOf("abc_*", "ZZ", "token"), setOf(LinkRewrite.FRAGMENT_TRACKERS))
        assertEquals("https://example.com/a#tab=2", SelectionMacros.stripTrackers("https://example.com/a#abc_k=1&tab=2&zz=3", on))
        assertNull(SelectionMacros.stripTrackers("https://example.com/a#zz=3&abc_k=1", on.copy(rewrites = emptySet())))
        // A name that could be a secret is left even when it is on the user's list.
        assertNull(SelectionMacros.stripTrackers("https://example.com/a#token=1&zz=3", on))
        val strict = LinkCleaning(rewrites = setOf(LinkRewrite.STRICT, LinkRewrite.FRAGMENT_TRACKERS))
        assertEquals("https://example.com/a#tab=2", SelectionMacros.stripTrackers("https://example.com/a?colour=red#tab=2", strict))
    }

    @Test
    fun `sections, app pages, text links and keys after the hash are never changed (#1470)`() {
        // Every name is the user's own here, which is as greedy as it gets.
        val greedy = LinkCleaning(('a'..'z').map { "$it*" } + "_*", setOf(LinkRewrite.FRAGMENT_TRACKERS))
        for (
        link in listOf(
            "https://example.com/a#top",
            "https://example.com/a#utm_source",
            "https://example.com/a#utm_source=",
            "https://example.com/a#",
            "https://example.com/a#/inbox?utm_source=x",
            "https://example.com/a#!/page&utm_source=x",
            "https://example.com/a#!utm_source=x",
            "https://example.com/a#:~:text=utm_source=x",
            "https://example.com/a#part=1:~:text=hello&utm_source=x",
            "https://example.com/a#x?utm_source=y",
            "https://example.com/a#top&utm_source=x",
            "https://example.com/a#utm_source=x&&utm_medium=y",
            "https://send.vis.ee/download/7aa7ae1e1b9f6e35/#4Dz1hKfEXtdZ9XBYwqzUsw",
            "https://mega.nz/file/AbCdEfGh#1234abcdEFGHijklMNOPqrstUVWXyz_-12345678901",
            "https://mega.nz/#!AbCdEfGh!1234abcdEFGHijklMNOP",
            "https://privatebin.net/?926bdda997f89847#7GRBqvdzhWiXSTfYgdqW4xcfmC4CDeM9v5bSkZgb7oeX",
            "https://send.bitwarden.com/#s4Y8cQ1HkUuZ/AbCdEfGhIjKlMnOpQrStUv",
            "https://vault.bitwarden.com/#/send/s4Y8cQ1HkUuZ/AbCdEfGhIjKl",
            "https://cryptpad.fr/pad/#/2/pad/edit/AbCdEfGhIjKlMnOpQrSt/",
            "https://example.com/d#AbCdEfGhIjKlMnOpQrStUg==",
            "https://example.com/d#AbCdEfGhIjKlMnOpQrStUvg=",
        )
        ) {
            assertNull(link, SelectionMacros.stripTrackers(link, greedy))
        }
        // A secret, or a value long enough to be one, beside a tracker keeps the whole of it.
        val on = LinkCleaning(rewrites = setOf(LinkRewrite.FRAGMENT_TRACKERS))
        for (
        link in listOf(
            "https://example.com/cb#access_token=abc&utm_source=x",
            "https://example.com/cb#utm_source=x&code=123",
            "https://example.com/f#key=abc&utm_source=x",
            "https://excalidraw.com/#room=0123456789abcdef0123,AbCdEfGhIjKlMnOpQrStUv&utm_source=x",
            "https://example.com/f#doc=0123456789abcdefg&utm_source=x",
        )
        ) {
            assertNull(link, SelectionMacros.stripTrackers(link, on))
        }
    }

    @Test
    fun `remove trackers keeps the link's own shape and only offers itself when there is something to take`() {
        assertEquals(
            "example.com/watch?v=abc#t",
            SelectionMacros.stripTrackers("example.com/watch?v=abc&si=XyZ&UTM_Source=share#t"),
        )
        assertEquals("https://shop.example/p", SelectionMacros.stripTrackers("https://shop.example/p?mtm_campaign=a&hsa_ad=1"))
        assertNull(SelectionMacros.stripTrackers("https://example.com/a?id=7&ref=home"))
        assertNull(SelectionMacros.stripTrackers("https://example.com/a"))
        assertNull(SelectionMacros.stripTrackers("https://example.com/a?"))

        assertTrue(SelectionMacros.detectContent("https://x.com/a?fbclid=1").hasTrackers)
        assertTrue(!SelectionMacros.detectContent("https://x.com/a?id=1").hasTrackers)

        val all = SelectionMacros.configurable.toSet()
        val tracked = MacroGates(content = ContentFlags(hasTrackers = true))
        assertTrue(SelectionMacro.STRIP_TRACKERS in SelectionMacros.offer(SelectionKind.URL, all, tracked))
        assertTrue(SelectionMacro.STRIP_TRACKERS !in SelectionMacros.offer(SelectionKind.URL, all))
        // A link inside a sentence is text, and is cleaned where it stands (#665).
        assertTrue(SelectionMacro.STRIP_TRACKERS in SelectionMacros.offer(SelectionKind.TEXT, all, tracked))
    }

    @Test
    fun `edit word is offered on one word of text only, and not before the first unlock`() {
        val all = SelectionMacros.configurable.toSet()
        val word = MacroGates(oneWord = true)
        assertTrue(SelectionMacro.EDIT_WORD in SelectionMacros.offer(SelectionKind.TEXT, all, word))
        assertTrue(SelectionMacro.EDIT_WORD !in SelectionMacros.offer(SelectionKind.TEXT, all))
        // A link or an address is not a dictionary word, whatever the gate says.
        for (kind in listOf(SelectionKind.URL, SelectionKind.EMAIL, SelectionKind.PHONE)) {
            assertTrue(kind.name, SelectionMacro.EDIT_WORD !in SelectionMacros.offer(kind, all, word))
        }
        assertTrue(SelectionMacro.EDIT_WORD in SelectionMacros.defaultMacros)
        // The personal dictionary is behind the lock.
        assertTrue(!SelectionMacro.EDIT_WORD.directBootSafe)
    }

    @Test
    fun `an address is lower-cased`() {
        assertEquals("example@gmail.com", SelectionMacros.format("Example@Gmail.COM", SelectionKind.EMAIL))
    }

    // ---- the case ladder ----

    @Test
    fun `upper and lower are exactly that`() {
        assertEquals("HELLO THERE", SelectionMacros.applyCase("Hello there", SelectionMacro.CASE_UPPER))
        assertEquals("hello there", SelectionMacros.applyCase("Hello There", SelectionMacro.CASE_LOWER))
    }

    @Test
    fun `upper case keeps a sharp s and lower case brings it back (#715)`() {
        assertEquals("GROẞBUCHSTABEN", SelectionMacros.applyCase("Großbuchstaben", SelectionMacro.CASE_UPPER))
        assertEquals("großbuchstaben", SelectionMacros.applyCase("GROẞBUCHSTABEN", SelectionMacro.CASE_LOWER))
        assertEquals("Großbuchstaben", SelectionMacros.applyCase("GROẞBUCHSTABEN", SelectionMacro.CASE_TITLE))
    }

    @Test
    fun `title case capitalises each word and sentence case only the first`() {
        assertEquals(
            "The Quick Brown Fox",
            SelectionMacros.applyCase("the quick brown fox", SelectionMacro.CASE_TITLE),
        )
        assertEquals(
            "The QUICK brown fox. It ran.",
            SelectionMacros.applyCase("the QUICK brown fox. it ran.", SelectionMacro.CASE_SENTENCE),
        )
    }

    @Test
    fun `an apostrophe stays inside its word`() {
        assertEquals("Don't Stop", SelectionMacros.applyCase("don't stop", SelectionMacro.CASE_TITLE))
    }

    @Test
    fun `an acronym in mixed text survives, and a shouted selection does not`() {
        assertEquals(
            "The NASA Launch",
            SelectionMacros.applyCase("the NASA launch", SelectionMacro.CASE_TITLE),
        )
        // Every word capitals means the user is fixing shouting, not protecting
        // acronyms, so Title case has to have somewhere to go.
        assertEquals(
            "Hello There",
            SelectionMacros.applyCase("HELLO THERE", SelectionMacro.CASE_TITLE),
        )
        assertEquals(
            "Hello there",
            SelectionMacros.applyCase("HELLO THERE", SelectionMacro.CASE_SENTENCE),
        )
    }

    @Test
    fun `a case that changes nothing reports nothing`() {
        assertNull(SelectionMacros.applyCase("HELLO", SelectionMacro.CASE_UPPER))
        assertNull(SelectionMacros.applyCase("hello", SelectionMacro.CASE_LOWER))
    }

    // ---- dialling ----

    @Test
    fun `dialling adds the country code the mask names`() {
        assertEquals("8801712345678", SelectionMacros.dialDigits("01712345678", bd))
        assertEquals("15551234567", SelectionMacros.dialDigits("+1 555-123-4567", bd))
        // No mask, no country: whatever digits were selected.
        assertEquals("01712345678", SelectionMacros.dialDigits("01712-345678", emptyList()))
    }

    @Test
    fun `a link is made openable`() {
        assertEquals("https://example.com", SelectionMacros.openableUrl("example.com"))
        assertEquals("http://example.com", SelectionMacros.openableUrl("http://example.com"))
    }

    // ---- the over-cap row (#525) ----

    @Test
    fun `every text-free macro acts through the editor, so none of them needs the text`() {
        // The service publishes an offer with no text at all past the length
        // cap, so a macro that lands on that row and then reads `offer.text`
        // would act on "". Anything added to the set has to be handled by
        // `onSelectionMacro` through onTextEdit/deleteSelection, never by
        // reading the selection.
        assertEquals(
            setOf(
                SelectionMacro.SELECT_ALL,
                SelectionMacro.COPY,
                SelectionMacro.CUT,
                SelectionMacro.PASTE,
                SelectionMacro.DELETE,
            ),
            SelectionMacros.textFreeMacros,
        )
    }

    @Test
    fun `the over-cap row is the text-free macros the user has on, in their order`() {
        val allowed = SelectionMacros.defaultMacros.intersect(SelectionMacros.textFreeMacros)
        val row = SelectionMacros.offer(
            SelectionKind.TEXT,
            allowed,
            MacroGates(clipboardHasText = true),
        )
        assertEquals(
            listOf(
                SelectionMacro.SELECT_ALL,
                SelectionMacro.COPY,
                SelectionMacro.CUT,
                SelectionMacro.PASTE,
                SelectionMacro.DELETE,
            ),
            row,
        )
    }

    @Test
    fun `the over-cap row still answers its own gates`() {
        val allowed = SelectionMacros.defaultMacros.intersect(SelectionMacros.textFreeMacros)
        // Nothing to paste, and the selection already spans the field: both
        // chips would do nothing, so neither is drawn.
        val row = SelectionMacros.offer(
            SelectionKind.TEXT,
            allowed,
            MacroGates(wholeField = true, clipboardHasText = false),
        )
        assertFalse(SelectionMacro.PASTE in row)
        assertFalse(SelectionMacro.SELECT_ALL in row)
        assertTrue(SelectionMacro.COPY in row)
    }

    @Test
    fun `a user who turned the text-free macros off gets no over-cap row`() {
        val allowed = setOf(SelectionMacro.SHARE, SelectionMacro.FORMAT)
            .intersect(SelectionMacros.textFreeMacros)
        assertTrue(
            SelectionMacros.offer(SelectionKind.TEXT, allowed, MacroGates(clipboardHasText = true)).isEmpty(),
        )
    }
}
