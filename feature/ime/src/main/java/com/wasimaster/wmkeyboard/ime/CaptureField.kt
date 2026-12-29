package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.text.TextStack

/**
 * The keyboard's own text fields — the ones whose keystrokes never reach the
 * app behind the keyboard — and the caret that edits them.
 *
 * ## Why this file exists
 *
 * A dozen buffers live on the keyboard: the emoji and media and dictionary and
 * clipboard search queries, the AI Custom instruction, a plugin's text box,
 * Find and replace's two fields, Learn from text's speller, the calculator's
 * expression, the converters' amount. Each one was a plain `String` appended to
 * by a hand-written branch repeated in `processTypedText`, `onDelete`,
 * `canDelete`, `backspaceEditsBuffer`, `onSpace`, `onEnter` and
 * `onForwardDelete` — seven ladders that had to agree and did not. None of them
 * had a caret, so typing could only ever land at the end, and none of them
 * could be glided into or suggested for, because glide inserts a word *at* a
 * caret and a suggestion replaces the word *around* one (issue #161).
 *
 * So: [CaptureTarget] names the focused buffer once, [CaretText] does the text
 * arithmetic once, and the service keeps one caret for whichever buffer is
 * focused. The old per-buffer branches become one `captureEdit { }`.
 *
 * The caret can hold a selection (#352): [CaretText.anchor] is the fixed end,
 * [CaretText.caret] the end that moves, and every edit below replaces the
 * selected span first, the way a real field does. The word card's [WordSpell]
 * keeps its own editor with its own anchor, from #204.
 */

/**
 * A keyboard-owned buffer and where the caret stands in it, in UTF-16 units.
 *
 * Immutable, and every operation returns a new one, so a transform can be
 * handed to `captureEdit` and applied without the caller knowing which buffer
 * it is about to land in.
 */
data class CaretText(
    val text: String,
    val caret: Int = text.length,
    /**
     * The fixed end of the selection, or the caret itself when nothing is
     * selected. Either side of [caret]: a handle dragged backwards puts the
     * moving end in front of the fixed one.
     */
    val anchor: Int = caret,
) {

    /** [caret] guaranteed inside [text] and never splitting a surrogate pair. */
    val at: Int get() = clamp(caret)

    /** [anchor], held inside [text] the same way. */
    val anchorAt: Int get() = clamp(anchor)

    /** Where the selection starts and ends; equal when nothing is selected. */
    val selectionStart: Int get() = minOf(at, anchorAt)
    val selectionEnd: Int get() = maxOf(at, anchorAt)
    val hasSelection: Boolean get() = selectionStart != selectionEnd

    /** The selected text, empty when nothing is selected. */
    val selectedText: String get() = text.substring(selectionStart, selectionEnd)

    /**
     * The selected span taken out, the caret where it began. What every edit
     * does first when there is a selection, and what Cut leaves behind.
     */
    fun withoutSelection(): CaretText {
        if (!hasSelection) return collapsed()
        val start = selectionStart
        return CaretText(text.substring(0, start) + text.substring(selectionEnd), start)
    }

    /** The same caret with nothing selected. */
    fun collapsed(): CaretText = CaretText(text, at)

    /** [start] to [end] selected, the caret at [end]. */
    fun selected(start: Int, end: Int): CaretText = CaretText(text, clamp(end), clamp(start))

    /**
     * The selected span run through [recase], with the new span selected; null
     * when there is no selection or nothing about it changes.
     */
    fun recased(recase: (String) -> String): CaretText? {
        if (!hasSelection) return null
        val next = recase(selectedText)
        if (next == selectedText) return null
        val start = selectionStart
        val updated = text.substring(0, start) + next + text.substring(selectionEnd)
        return CaretText(updated, start + next.length, start)
    }

    /**
     * The word Shift re-cases with nothing selected (#612), as in the app's
     * own field: one the caret is at the end of when [atEnd], one it is inside
     * when [inside]. Null for a word that only starts at the caret, and where
     * there is none. [inWord] says what a word is made of.
     */
    fun wordToRecase(atEnd: Boolean, inside: Boolean, inWord: (Char) -> Boolean): IntRange? {
        if (hasSelection) return null
        val head = text.substring(0, at).takeLastWhile(inWord)
        val tail = text.substring(at).takeWhile(inWord)
        if (head.isEmpty() || !(if (tail.isEmpty()) atEnd else inside)) return null
        return at - head.length until at + tail.length
    }

    /** The word in front of the space the caret is right behind (`word |`), or null when there is none (#612). */
    fun wordBeforeSpace(inWord: (Char) -> Boolean): IntRange? {
        if (hasSelection || text.getOrNull(at - 1) != ' ') return null
        val length = text.substring(0, at - 1).takeLastWhile(inWord).length
        return if (length == 0) null else at - 1 - length until at - 1
    }

    /**
     * [span] run through [recase], the caret left where it was. Null when that
     * changes nothing, or changes the length, which would move the text under
     * the caret.
     */
    fun recasedAt(span: IntRange, recase: (String) -> String): CaretText? {
        val word = text.substring(span)
        val next = recase(word)
        if (next == word || next.length != word.length) return null
        return CaretText(text.replaceRange(span, next), at)
    }

    /** The same selection with its ends changed over: the fixed one now moves (#665). */
    fun withEndsSwapped(): CaretText = CaretText(text, caret = anchorAt, anchor = at)

    /** The whole buffer selected. */
    fun selectedAll(): CaretText = CaretText(text, text.length, 0)

    /** [text] typed at the caret, in place of the selection if there is one. */
    fun typed(insert: String): CaretText {
        if (hasSelection) return withoutSelection().typed(insert)
        if (insert.isEmpty()) return this
        val i = at
        return CaretText(text.substring(0, i) + insert + text.substring(i), i + insert.length)
    }

    /** Backspace: the selection, or else the character before the caret, whole emoji included. */
    fun deletedBackward(length: Int = 1): CaretText {
        if (hasSelection) return withoutSelection()
        val i = at
        if (i <= 0) return this
        val from = (i - length.coerceAtLeast(1)).coerceAtLeast(0).let { safeBack(it) }
        return CaretText(text.substring(0, from) + text.substring(i), from)
    }

    /** Forward delete: the selection, or else the character after the caret. */
    fun deletedForward(): CaretText {
        if (hasSelection) return withoutSelection()
        val i = at
        if (i >= text.length) return this
        return CaretText(text.substring(0, i) + text.substring(stepForward(text, i)), i)
    }

    /**
     * Where Up ([up]) or Down puts the caret (#1241): the same column on the
     * line above or below, cut to that line's length, and the buffer's start
     * or end from its first or last line. A one-line buffer's Up and Down are
     * its ends, as they always were. Lines are the text's own, split at
     * newlines, not the ones a narrow box wraps it into.
     */
    fun lineStep(up: Boolean): Int {
        val i = at
        val start = lineStartOf(i)
        val column = i - start
        if (up) {
            if (start == 0) return 0
            val above = lineStartOf(start - 1)
            return clamp(minOf(above + column, start - 1))
        }
        val end = text.indexOf('\n', i).let { if (it < 0) return text.length else it }
        val next = end + 1
        val nextEnd = text.indexOf('\n', next).let { if (it < 0) text.length else it }
        return clamp(minOf(next + column, nextEnd))
    }

    /** The start ([end] false) or end of the line the caret is on: Home and End in a buffer of several lines (#1241). */
    fun lineEdge(end: Boolean): Int {
        val i = at
        return if (end) text.indexOf('\n', i).let { if (it < 0) text.length else it } else lineStartOf(i)
    }

    private fun lineStartOf(index: Int): Int =
        if (index <= 0) 0 else text.lastIndexOf('\n', index - 1) + 1

    /**
     * The caret moved [delta] characters, clamped to the buffer's ends. With
     * [extend] the anchor stays put and the selection grows or shrinks; without
     * it a selection collapses to the end the arrow points at, as in any field.
     */
    fun caretMoved(delta: Int, extend: Boolean = false): CaretText {
        if (hasSelection && !extend && delta != 0) {
            val edge = if (delta < 0) selectionStart else selectionEnd
            return CaretText(text, edge)
        }
        var i = at
        repeat(kotlin.math.abs(delta)) {
            i = if (delta < 0) stepBack(text, i) else stepForward(text, i)
        }
        return if (extend) CaretText(text, i, anchorAt) else CaretText(text, i)
    }

    /** The caret put at [index] — what a tap in the middle of the text asks for. */
    fun caretAt(index: Int, extend: Boolean = false): CaretText =
        if (extend) CaretText(text, clamp(index), anchorAt) else CaretText(text, clamp(index))

    /**
     * The word the caret is inside or at the end of, and where it starts.
     *
     * This is what a suggestion is *about*: the strip offers completions of
     * this word and a pick replaces exactly this span. A caret sitting on
     * whitespace or punctuation has no word, and the strip then shows
     * next-word predictions instead — the same split the field path makes.
     *
     * With [hyphenParts] a hyphen ends the word, so in `auto-pa|use` it is
     * `pause` alone (#413, **Hyphenated words one part at a time**).
     */
    fun wordAtCaret(hyphenParts: Boolean = false): CaretWord {
        val i = at
        val inWord = { c: Char -> isWordChar(c) && !(hyphenParts && c == '-') }
        var start = i
        while (start > 0 && inWord(text[start - 1])) start--
        var end = i
        while (end < text.length && inWord(text[end])) end++
        // Only the part in front of the caret is "typed so far"; the tail is
        // the rest of a word being edited in the middle and is kept as-is, so
        // a pick over `he|llo` replaces the whole of `hello` rather than
        // leaving `…llo` stranded.
        return CaretWord(start = start, end = end, typed = text.substring(start, i))
    }

    /**
     * The word before [wordAtCaret], for the prediction context — the same
     * `previousWord` the field path feeds the engine.
     */
    fun wordBeforeCaret(hyphenParts: Boolean = false): String? {
        val inWord = { c: Char -> isWordChar(c) && !(hyphenParts && c == '-') }
        var i = wordAtCaret(hyphenParts).start
        while (i > 0 && !inWord(text[i - 1])) i--
        if (i <= 0) return null
        var start = i
        while (start > 0 && inWord(text[start - 1])) start--
        return text.substring(start, i).takeIf { it.isNotEmpty() }
    }

    /**
     * [word] put in place of the word at the caret, with the caret past it and
     * past the space that separates it from whatever follows.
     *
     * [spaceAfter] is the trailing space a strip pick and a glide both end
     * with. A gap that is already there is stepped over rather than doubled,
     * so picking a word in the middle of a sentence leaves the caret at the
     * start of the next word either way — which is where the next keystroke
     * belongs, and what the field's own strip does.
     */
    fun replacedWordAtCaret(word: String, spaceAfter: Boolean, hyphenParts: Boolean = false): CaretText {
        // A pick with text selected replaces the selection, as typing would.
        if (hasSelection) return withoutSelection().typed(if (spaceAfter) "$word " else word)
        val span = wordAtCaret(hyphenParts)
        // Letters typed in front of a word already there (#612): `ab|out` in
        // a clip being edited is a new word written before `out`, unless the
        // pick ends the way the word does and so finishes it. Swallowing the
        // tail overwrote text the user never touched.
        val rest = text.substring(at, span.end)
        if (rest.isNotEmpty() && !word.endsWith(rest, ignoreCase = true)) {
            val head = text.substring(0, span.start) + word
            return CaretText("$head ${text.substring(at)}", head.length + 1)
        }
        val tail = text.substring(span.end)
        val head = text.substring(0, span.start) + word
        // In front of a mark that closes up onto the word, as in the app's
        // field (#679): "comma⌶, text" with "before" picked is "comma before⌶,
        // text", not "comma before ⌶, text".
        // A part of a hyphenated word keeps the hyphen after it as its gap.
        if (!spaceAfter || markHugsCaretWord(tail) || (hyphenParts && tail.startsWith("-"))) {
            return CaretText(head + tail, head.length)
        }
        if (tail.startsWith(" ")) return CaretText(head + tail, head.length + 1)
        return CaretText("$head $tail", head.length + 1)
    }

    /**
     * A glided [word] put in at the caret as a word of its own, with the
     * caret after it.
     *
     * A glide is not a pick: it never finishes the word in front of the
     * caret, it adds another one (issue #300). A glide at the end of a query
     * leaves no trailing space behind it, so the word it lands next to is
     * usually the previous glide's, and swapping that out would leave every
     * query one word long. So a word touching the caret gets a space between
     * it and the new one, and a word after the caret gets one too, stepping
     * over a gap that is already there rather than doubling it. At the very
     * end nothing trails: the next stroke brings its own space.
     */
    fun glided(word: String): CaretText {
        if (hasSelection) return withoutSelection().glided(word)
        val i = at
        val head = text.substring(0, i)
        val tail = text.substring(i)
        // Spaced off a word, and off the mark that ends one (#880): a glide
        // after `hello,` is the next word, not `hello,world`. An opening
        // bracket or quote keeps the word against it.
        val lead = if (head.isNotEmpty() && (isWordChar(head.last()) || head.last() in SPACED_BEFORE_GLIDE)) " " else ""
        val body = head + lead + word
        return when {
            tail.isEmpty() -> CaretText(body, body.length)
            tail.startsWith(" ") -> CaretText(body + tail, body.length + 1)
            isWordChar(tail.first()) -> CaretText("$body $tail", body.length + 1)
            else -> CaretText(body + tail, body.length)
        }
    }

    private fun clamp(index: Int): Int {
        val i = index.coerceIn(0, text.length)
        return safeBack(i)
    }

    /** [i], moved back one if it would sit between a surrogate pair. */
    private fun safeBack(i: Int): Int =
        if (i in 1 until text.length &&
            Character.isHighSurrogate(text[i - 1]) && Character.isLowSurrogate(text[i])
        ) {
            i - 1
        } else {
            i
        }

    companion object {
        fun stepBack(s: String, at: Int): Int =
            if (at >= 2 && Character.isLowSurrogate(s[at - 1]) && Character.isHighSurrogate(s[at - 2])) at - 2
            else (at - 1).coerceAtLeast(0)

        fun stepForward(s: String, at: Int): Int =
            if (at + 1 < s.length && Character.isHighSurrogate(s[at]) && Character.isLowSurrogate(s[at + 1])) at + 2
            else (at + 1).coerceAtMost(s.length)

        /**
         * What counts as part of a word for the caret's purposes. Letters and
         * digits in any script, plus the two marks that sit inside words in
         * the languages this keyboard ships — the apostrophe of `don't` and
         * `c'est`, and the hyphen of `well-known`.
         */
        fun isWordChar(c: Char): Boolean =
            c.isLetterOrDigit() || c == '\'' || c == '’' || c == '-'

        /** The marks a glided word is spaced off when it lands right after one: clause ends and closers. */
        private const val SPACED_BEFORE_GLIDE = ".,!?;:।)]}”»…"

        /**
         * The word [index] is on or just after, as a range of [text], or null
         * when it touches no word. What a long press selects, here and on the
         * tools' read-only text.
         */
        fun wordSpanAt(text: String, index: Int): IntRange? {
            if (text.isEmpty()) return null
            val i = index.coerceIn(0, text.length)
            // On a word, or at the end of one: a press just past the last letter
            // still means that word.
            val probe = when {
                i < text.length && isWordChar(text[i]) -> i
                i > 0 && isWordChar(text[i - 1]) -> i - 1
                else -> return null
            }
            var start = probe
            while (start > 0 && isWordChar(text[start - 1])) start--
            var end = probe + 1
            while (end < text.length && isWordChar(text[end])) end++
            // Trim the hyphens and apostrophes a word does not start or end with.
            while (start < end && !text[start].isLetterOrDigit()) start++
            while (end > start && !text[end - 1].isLetterOrDigit()) end--
            return if (start < end) start until end else null
        }
    }
}

/** The span [CaretText.wordAtCaret] found, and the part of it already typed. */
data class CaretWord(val start: Int, val end: Int, val typed: String)

/**
 * Which keyboard-owned field has the keys.
 *
 * Read off the state by [KeyboardUiState.captureTarget], once, in the priority
 * order the typed-text path always used. Every ladder that used to re-derive
 * this branches on the enum instead, so the seven copies cannot drift apart
 * again — they already had, which is what [KeyboardUiState.keysTakenByKeyboard]
 * was an incomplete patch for.
 */
enum class CaptureTarget(
    /**
     * Whether the field holds *words* — so a glide can spell into it and the
     * suggestion strip has something to offer. False for the two numeric
     * fields, where a word list means nothing, and for the typing test, which
     * decodes its own strokes against the prompt it is scoring.
     */
    val takesWords: Boolean,
    /**
     * Whether the caret in this field can be moved. False only for the typing
     * test: its score counts keystrokes in the order they were made, so a
     * character inserted behind the ones already scored would be counted
     * against a word it was never typed into.
     */
    val movableCaret: Boolean = true,
    /**
     * Whether the field is written in sentences, so a punctuation mark typed
     * into it is followed by a space the way it is in a message (#880). Not
     * the searches, where a trailing space holds the results back a word
     * (#300), and not the one-word boxes.
     */
    val prose: Boolean = false,
) {
    TYPING_TEST(takesWords = false, movableCaret = false),
    AI_CUSTOM(takesWords = true, prose = true),
    /** The AI panel's chat composer (#280): free text, newlines and all. */
    AI_CHAT(takesWords = true, prose = true),

    /**
     * The reply panel's own message box (#234): what the other person said,
     * typed or pasted in. Free text — a message runs to more than one line.
     */
    AI_REPLY(takesWords = true, prose = true),

    /** The KDE Connect panel's "add by address" box: an IP address or a host name. */
    KDE_HOST(takesWords = false),

    /**
     * Typing on the paired computer, live (#285). The buffer is the line the
     * computer has been sent, and every change to it is replayed there as
     * backspaces and text — which only works while changes happen at the end,
     * so the caret does not move: arrow keys go to the computer instead.
     */
    KDE_REMOTE(takesWords = true, movableCaret = false),

    /** The same panel in compose mode: a line edited here and sent whole on Enter. */
    KDE_COMPOSE(takesWords = true, prose = true),
    PLUGIN(takesWords = true),
    FIND_QUERY(takesWords = true),
    FIND_REPLACEMENT(takesWords = true),
    LEARN_EDIT(takesWords = true),
    CALC(takesWords = false),

    /** The line being typed on the calculator's equation page (#1574), or the name one is saved under. */
    CALC_SHEET(takesWords = false),
    CONVERTER(takesWords = false),

    /** The currency converter's search for a currency: filters as it is typed, Enter takes the first. */
    CURRENCY_SEARCH(takesWords = true),
    WORD_SPELL(takesWords = true),
    EMOJI_SEARCH(takesWords = true),
    MEDIA_SEARCH(takesWords = true),
    DICTIONARY_SEARCH(takesWords = true),
    UNICODE_SEARCH(takesWords = true),
    CLIPBOARD_SEARCH(takesWords = true),
    /** The clipboard panel's clip editor: free text, newlines and all. */
    CLIP_EDIT(takesWords = true, prose = true),

    /**
     * A new clip typed in the strip's place (#1339), from the floating
     * button: text copied down by hand off the screen. One line, and Enter
     * keeps it.
     */
    CLIP_WRITE(takesWords = true, prose = true),

    /** The clipboard's Combine (#612): what goes between the clips. Punctuation, not words. */
    CLIP_JOINER(takesWords = false),

    /** Combine's text in front of the joined clips. */
    CLIP_BASE(takesWords = false),

    /** Combine's pattern for the part of each clip to keep. */
    CLIP_APPEND(takesWords = false),
    /** The snippets panel's search pill (#471). */
    SNIPPET_SEARCH(takesWords = true),

    /**
     * The fill-in row of a snippet that asks for `{ask:Name}` values as it
     * expands: one answer at a time, one line; Enter moves on, and on the last
     * field inserts the snippet.
     */
    SNIPPET_ASK(takesWords = true),

    /** The Notes panel's search pill (#560). */
    NOTE_SEARCH(takesWords = true),

    /** A note's title: one line, and Enter moves on to the body. */
    NOTE_TITLE(takesWords = true),

    /** A note's body: free text, newlines and all, like [CLIP_EDIT]. */
    NOTE_BODY(takesWords = true, prose = true),

    /** A new tag being typed in the note editor's tag row; Enter adds it. */
    NOTE_TAG(takesWords = true),

    /** The Clock panel's city search: filters as it is typed, Enter adds the best match. */
    CLOCK_SEARCH(takesWords = true),

    /** A label in the Clock panel: an alarm's, a timer's, a countdown's, a city's own name. */
    CLOCK_LABEL(takesWords = true),

    /** The To-do panel's box (#920): a task or a step, one line; Enter adds it, or keeps an edit. */
    TODO_TEXT(takesWords = true, prose = true),

    /** The Home Assistant panel's search: filters tiles as it is typed, Enter opens the first. */
    HA_SEARCH(takesWords = true),

    /** A sentence for Home Assistant's Assist: Enter sends it. */
    HA_ASSIST(takesWords = true, prose = true),

    /** A lock or alarm code, or a text entity's value, in the Home Assistant panel. */
    HA_TEXT(takesWords = true),

    /**
     * The gallery panel's text (#708): the caption that goes with what is
     * sent, or a text box being written on a photo in the editor.
     */
    GALLERY_TEXT(takesWords = true, prose = true),

    /**
     * The gallery's search boxes: photos, by what they show or by file name,
     * and albums by name (#1638). Not prose: "IMG_1.jpg" has no space in it.
     */
    GALLERY_SEARCH(takesWords = true),

    /** The file manager's box: a search over file names, a new name, or a new folder's. One line, and no words to offer. */
    FILES_TEXT(takesWords = false),

    /**
     * The notes vault's box (#1211): a new note's name (Enter makes it), or a
     * note's text or a quick capture, free text with newlines like [NOTE_BODY].
     */
    VAULT_TEXT(takesWords = true, prose = true),

    /** A calendar event's title in the Calendar composer: one line, Enter moves on to the place. */
    CALENDAR_TITLE(takesWords = true),

    /** An event's place: one line. */
    CALENDAR_LOCATION(takesWords = true),

    /** An event's notes: free text, newlines and all, like [CLIP_EDIT]. */
    CALENDAR_NOTES(takesWords = true, prose = true),

    /** A guest being added: a name to look up in the contacts, or an address. Enter adds it. */
    CALENDAR_GUEST(takesWords = false),
    /**
     * The Send files panel's boxes (#729). None takes words: a password must
     * not be guessed at, and a link or an address is not prose.
     */
    SEND_PASSWORD(takesWords = false),
    SEND_LINK(takesWords = false),
    SEND_INSTANCE(takesWords = false),

    /** The toolbox's search (#687): matches tool names as it is typed, Enter opens the first. */
    TOOLBOX_SEARCH(takesWords = true),

    /** A toolbox folder's name (#709): one line, Enter keeps it. */
    TOOLBOX_FOLDER_NAME(takesWords = true),

    /** An app folder's name in the app launcher (#919): one line, Enter keeps it. */
    LAUNCHER_FOLDER_NAME(takesWords = true),

    /** The user's note on an app in the app launcher (#1836): one line, Enter keeps it. */
    LAUNCHER_NOTE(takesWords = true),

    /** The kaomoji tab's search: filters by tag and face as it is typed, Enter puts the first in. */
    KAOMOJI_SEARCH(takesWords = true),

    /** A face being added or changed in the kaomoji tab. Punctuation, not words. */
    KAOMOJI_FACE(takesWords = false),

    /** A kaomoji tag's name: a new one in the editor, or a rename. Enter keeps it. */
    KAOMOJI_TAG(takesWords = true),

    /** The Text repeat panel's text: free text, newlines and all, like [CLIP_EDIT]. */
    REPEAT_TEXT(takesWords = true),

    /** The Text repeat panel's custom separator: punctuation and spaces, not words. */
    REPEAT_SEPARATOR(takesWords = false),

    /** The WM Pass tool's search over the vault (#1077): it narrows the list as it is typed. */
    WMPASS_SEARCH(takesWords = true),

    /**
     * A box of the WM Pass tool's forms: a new login's name, username,
     * password or website, or an item's new password. None takes words: a
     * password must not be guessed at or learned, and the rest are names.
     */
    WMPASS_TEXT(takesWords = false),

    /** The Browser tool's address bar (#1783): an address or a search, offered as it is typed, Enter goes. */
    BROWSER_URL(takesWords = true),

    /** The Browser tool's find in page, and its history's search. */
    BROWSER_FIND(takesWords = true),

    /**
     * A field inside a page that holds words. The buffer is a copy of the
     * page's: each edit is played to the page, see `ime.browser.PageFieldEdit`.
     */
    BROWSER_PAGE(takesWords = true),

    /**
     * A field inside a page that holds something else: a password, a number,
     * an address. Never learned from, and no undo step keeps what was in it.
     */
    BROWSER_PLAIN(takesWords = false),

    /** The answer to a question a page asks, or a date box's value. */
    BROWSER_PROMPT(takesWords = false),
    ;

    /**
     * Whether the field's own editor owns the caret rather than the shared one.
     * Only the word card, whose [WordSpell] carries anchor and cursor for #204.
     */
    val ownsCaret: Boolean get() = this == WORD_SPELL

    /**
     * Whether Show or hide suggestions (#413) can put a strip of words over
     * this box, which has none by itself because what goes in is mostly
     * punctuation, names or a pattern. Listed one by one: never a password, a
     * link or an address, a number, or a box of WM Pass's.
     */
    val wordsOnRequest: Boolean
        get() = this == CLIP_JOINER || this == CLIP_BASE || this == CLIP_APPEND || this == FILES_TEXT ||
            this == CALENDAR_GUEST || this == REPEAT_SEPARATOR || this == KAOMOJI_FACE

    /**
     * Whether a row of the field's own stands where its strip would go, so
     * there is no strip to show or hide. Not true of [CLIP_WRITE] while it has
     * a row of its own ([clipWriteInOwnRow]).
     */
    val ownsStripRow: Boolean
        get() = this == TYPING_TEST || this == WORD_SPELL || this == SNIPPET_ASK || this == CLIP_WRITE

    /**
     * Whether the focus switch (#665) can hand this field's keys to the app's
     * field and back. Not the typing test, whose run is the keys; not the
     * word card, a card over the keyboard rather than a tool's field; and not
     * the toolbox's own boxes or an app folder's name, which take the whole
     * keyboard and are gone the moment a tool or an app is picked.
     */
    val handsKeysToApp: Boolean
        get() = this != TYPING_TEST && this != WORD_SPELL && this != TOOLBOX_SEARCH &&
            this != TOOLBOX_FOLDER_NAME && this != LAUNCHER_FOLDER_NAME && this != LAUNCHER_NOTE &&
            // The snippet waits to go in at the app's caret: typing there
            // first would put the answer somewhere else entirely.
            this != SNIPPET_ASK &&
            // A clip written off the screen is the point of the keys being
            // up; the app behind may have no field, and must not be touched.
            this != CLIP_WRITE

    /**
     * Whether the field's key rows can be put down to see the panel under them
     * (#961). The same fields as [handsKeysToApp]: the typing test's keys are
     * the test, the word card's spelling bar sits on its own row, and the
     * toolbox's boxes and an app folder's name take the whole keyboard and
     * have Back to close them.
     */
    val lowersKeys: Boolean get() = handsKeysToApp

    /**
     * Whether the field's own strip carries a microphone that dictates into it
     * (#353). Every field that holds words, less three: the typing test scores
     * keystrokes, and the word card's spelling and the Learn speller each hold
     * a single word, which a spoken phrase is not.
     */
    val takesDictation: Boolean
        get() = takesWords && this != TYPING_TEST && this != WORD_SPELL && this != LEARN_EDIT

    /**
     * A search box rather than a place for prose: the full stop a recognizer
     * puts at the end of every phrase would become part of what is searched for.
     */
    val isSearch: Boolean
        get() = this == EMOJI_SEARCH || this == MEDIA_SEARCH || this == DICTIONARY_SEARCH ||
            this == CLIPBOARD_SEARCH || this == FIND_QUERY || this == SNIPPET_SEARCH ||
            this == NOTE_SEARCH || this == NOTE_TAG || this == CLOCK_SEARCH || this == TOOLBOX_SEARCH ||
            this == HA_SEARCH || this == KAOMOJI_SEARCH || this == KAOMOJI_TAG || this == UNICODE_SEARCH ||
            this == WMPASS_SEARCH || this == GALLERY_SEARCH || this == BROWSER_URL || this == BROWSER_FIND ||
            this == CURRENCY_SEARCH

    /**
     * Whether a conversion picked here, the kanji a reading means, is
     * remembered for the next time. Everywhere but the gallery's searches
     * (#1638): what is typed there is the names of the user's own files. And
     * but the browser's (#1783): its pages may be open in incognito.
     */
    val learnsConversions: Boolean
        get() = this != GALLERY_SEARCH && this != BROWSER_URL && this != BROWSER_FIND && this != BROWSER_PAGE
}

/**
 * Whether Close brackets for me, Close quotes for me and the selection wrap
 * apply in this box (#612): the ones that hold text, Combine's three boxes
 * included. Not the searches, where "(" closed would look for "()" (Find and
 * replace's query is the exception: a pattern is written there), and not the
 * numeric, address, password or one-mark boxes.
 */
val CaptureTarget.closesPairs: Boolean
    get() = when (this) {
        CaptureTarget.CLIP_JOINER, CaptureTarget.CLIP_BASE, CaptureTarget.CLIP_APPEND, CaptureTarget.FIND_QUERY -> true
        // A page's own editor may close its brackets itself, and would do it twice.
        CaptureTarget.WORD_SPELL, CaptureTarget.KDE_REMOTE, CaptureTarget.BROWSER_PAGE -> false
        else -> takesWords && movableCaret && !isSearch
    }

/**
 * Where a caret sits, in which buffer, and what that buffer held at the time.
 *
 * [key] identifies the buffer rather than only its [CaptureTarget], because two
 * of them are really families: a plugin has one box per widget id, and Find and
 * replace's two fields are one panel.
 *
 * [text] is what makes this safe to leave lying around. A caret is only used
 * when both the key *and* the text still match what is focused; anything else
 * — another field taking the keys, a query prefilled from the user's text, a
 * tool writing its own result into the box, a panel closing and reopening —
 * puts the caret back at the end, which is exactly where it sat before any of
 * these fields had one. So no write site has to remember to reset it, and a
 * path that sets a buffer directly cannot leave a caret pointing into text
 * that is no longer there.
 */
data class CaptureCaret(val key: String, val at: Int, val text: String, val anchor: Int = at)

/** What the selection bar over a keyboard-owned field can do with its text (#352). */
enum class CaptureSelectionAction { CUT, COPY, PASTE, SELECT_ALL, UNDO, REDO }

/**
 * A keyboard-owned field that has edits to undo or redo (#665): the field's key
 * and the text it held when the history last saw it. The buttons show only
 * while both still describe the field that has the keys, each while it has a
 * step to take.
 */
data class CaptureUndoMark(
    val key: String,
    val text: String,
    val canUndo: Boolean = true,
    val canRedo: Boolean = false,
)

/** One step of a keyboard-owned field's history: its text, with where its caret and anchor were. */
internal fun TextStack<IntArray>.pushCaret(step: CaretText) = push(step.text, intArrayOf(step.caret, step.anchor))

/** The step [pushCaret] kept last, taken off, or null when there is none. */
internal fun TextStack<IntArray>.popCaret(): CaretText? = pop()?.let { (text, at) -> CaretText(text, at[0], at[1]) }

/** What the microphone on a keyboard-owned field's strip was asked to do (#353). */
enum class CaptureVoiceAction {
    /** Start dictating into the field, or finish the phrase being said. */
    TOGGLE,

    /** Put the dictation away: the session ends and the strip has its words back. */
    CLOSE,

    /** Ask for the microphone, which an input method cannot do itself. */
    PERMISSION,

    /** Open the voice settings: a missing Whisper model or server address. */
    SETTINGS,
}
