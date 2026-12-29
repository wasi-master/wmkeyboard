package com.wasimaster.wmkeyboard.core.tools

import com.wasimaster.wmkeyboard.core.phone.PhoneNumbers
import com.wasimaster.wmkeyboard.core.regex.ReleasableRegex
import com.wasimaster.wmkeyboard.core.regex.releasable
import com.wasimaster.wmkeyboard.core.settings.NumberGrouping
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.core.vocab.VocabIndex
import com.wasimaster.wmkeyboard.core.vocab.VocabNudgeScope
import java.util.Locale

/**
 * Pre-loaded input handed to a tool panel when it is opened from a smart
 * chip, so "1 ft" lands on the converter with Length/ft→m and 1 already
 * filled in instead of on whatever the panel was last used for.
 */
sealed interface ToolPrefill {
    data class Calc(val expression: String) : ToolPrefill
    data class Units(
        val category: String,
        val from: String,
        val to: String,
        val value: String,
    ) : ToolPrefill

    data class Currency(val from: String, val to: String, val amount: String) : ToolPrefill

    /** The calendar opens showing (and selecting) this Gregorian day. */
    data class Calendar(val year: Int, val month: Int, val day: Int) : ToolPrefill

    /**
     * A new event the calendar opens its editor on: from selected text read
     * as a date ("Add to calendar"). An [allDay] one is the days [start] and
     * [end] fall on in [zoneId], the zone the text named or else the device's.
     */
    data class CalendarEvent(
        val title: String,
        val start: Long,
        val end: Long,
        val allDay: Boolean,
        val zoneId: String,
        /** Repeats every year: a birthday the notes assistant found (#1293). */
        val yearly: Boolean = false,
    ) : ToolPrefill

    /** A term the dictionary or Wikipedia panel looks up as it opens. */
    data class Lookup(val term: String) : ToolPrefill

    /** A search the GIF/sticker panel opens on. */
    data class Gif(val query: String) : ToolPrefill

    /**
     * "good morning in hindi" (#1139): the words before the hint, which the
     * translator opens on, and the language it named as a translation
     * language code, null for "translate this". [hintLength] is how much of
     * the text before the cursor the hint itself takes ("in hindi" and the
     * space before it), and [textLength] how much the words before it take,
     * so the keyboard can drop the one and select the other.
     */
    data class Translate(val text: String, val target: String?, val textLength: Int, val hintLength: Int) : ToolPrefill

    /** An app the app chip opens (#656), by package and launcher activity. */
    data class OpenApp(val packageName: String, val activityName: String) : ToolPrefill

    /** A sentence the Home Assistant panel sends to Assist as it opens. */
    data class Assist(val sentence: String) : ToolPrefill

    /** A vocabulary word whose card the panel opens on. */
    data class Vocab(val word: String) : ToolPrefill

    /** A Send share link seen in the field (#729): the panel opens on receiving it. */
    data class SendLink(val url: String) : ToolPrefill

    /**
     * The person a contact chip offers to call or text. Not a panel's input:
     * the service reads it to start the dialer or the messaging app.
     */
    data class Contact(val name: String, val number: String) : ToolPrefill

    /**
     * "@weather dhaka": the plugin whose manifest claimed the keyword opens,
     * and hears [query] through its `@plugin.keyword` callback. [name] is the
     * plugin's, for the chip's face.
     */
    data class Plugin(val id: String, val name: String, val keyword: String, val query: String) : ToolPrefill

    /**
     * Text the repeat chip found written [count] times already, with
     * [separator] between the copies. [runLength] is how many characters
     * before the cursor that run takes, so the tool can write it out properly
     * in its place.
     */
    data class TextRepeat(val text: String, val separator: String, val count: Int, val runLength: Int) : ToolPrefill
}

/**
 * Recognises tool-shaped text as it is typed and offers the answer on the
 * suggestion strip: "12*4" → 48, "150 usd" → the amount in your currency,
 * "1 ft" → the same length in metres, "wiki" → open Wikipedia.
 *
 * Everything here is pure and synchronous — [detect] takes the text before
 * the cursor plus a [Context] snapshot and returns at most one [SmartHit].
 * The only thing it cannot compute on its own is a currency conversion with
 * no rates loaded, which comes back as [SmartHit.pending] so the caller can
 * kick off a fetch and show a placeholder chip meanwhile.
 */
object SmartSuggest {

    /**
     * What a hit is, which decides how the strip draws it. [CALC], [CURRENCY],
     * [UNIT], [NUMBER], [DATE] and [WEATHER] are answers and take the whole
     * strip; [TOOL] (a typed keyword), [LOOKUP] (a term to look up) and
     * [INTENT] (text that sounds like a job a tool does) stay narrow beside
     * the word candidates. [CONTACT] (a saved contact's name) is narrow too,
     * with a call face and a message button, and so is [REPEAT] (the same
     * text typed several times over), which opens the Text repeat tool.
     * [COLOUR] is an answer too: a colour code written in another format by
     * WM Chroma, which the keyboard asks once the code is recognised here.
     * [NOTE_LINE] is a line from the user's notes or clips (#1099): the rest of
     * the line whose first words were typed, or the line after one already there.
     */
    enum class Kind { CALC, CURRENCY, UNIT, NUMBER, DATE, WEATHER, TOOL, LOOKUP, INTENT, VOCAB, CONTACT, REPEAT, SEND_LINK, SEARCH, APP, COLOUR, NOTE_LINE }

    /** The kinds that only claim the space their label needs. */
    val narrowKinds: Set<Kind> =
        setOf(Kind.TOOL, Kind.LOOKUP, Kind.INTENT, Kind.VOCAB, Kind.CONTACT, Kind.REPEAT, Kind.SEND_LINK, Kind.SEARCH, Kind.APP)

    /**
     * A switch under Smart chips, as far as the tools behind it go. The
     * settings screen asks [missingTools] so a switch that is on, with no tool
     * left to hand off to, says so (#176) instead of reading on while nothing
     * happens.
     */
    enum class Family { CALC, CURRENCY, UNITS, NUMBERS, DATES, WEATHER, LOOKUPS, TRANSLATE, GIFS, REPEATS }

    /**
     * Whether [family] still raises its chip with every tool it names switched
     * off. The answer families do: the chip types its answer by itself, and
     * only the gear button needs the tool. The rest have nothing to offer but
     * the tool, so their detectors stay silent without it.
     */
    fun answersWithoutTool(family: Family): Boolean = when (family) {
        Family.CALC, Family.CURRENCY, Family.UNITS, Family.NUMBERS -> true
        Family.DATES, Family.WEATHER, Family.LOOKUPS, Family.TRANSLATE, Family.GIFS, Family.REPEATS -> false
    }

    /**
     * The tools [family] hands off to, one list per job it does. A job works
     * while any tool of its list is on, and the first is the one to turn on:
     * lookups do two jobs ("define" → Dictionary, "who is" → Wikipedia), and a
     * celebration falls back from GIFs to stickers. The detectors check the
     * same tools; `SmartSuggestTest` pins the two together.
     */
    fun toolsFor(family: Family): List<List<ToolbarTool>> = when (family) {
        Family.CALC, Family.NUMBERS -> listOf(listOf(ToolbarTool.CALCULATOR))
        Family.CURRENCY -> listOf(listOf(ToolbarTool.CURRENCY))
        Family.UNITS -> listOf(listOf(ToolbarTool.UNIT_CONVERT))
        Family.DATES -> listOf(listOf(ToolbarTool.CALENDAR))
        Family.WEATHER -> listOf(listOf(ToolbarTool.WEATHER))
        Family.LOOKUPS -> listOf(listOf(ToolbarTool.DICTIONARY), listOf(ToolbarTool.WIKIPEDIA))
        Family.TRANSLATE -> listOf(listOf(ToolbarTool.TRANSLATE))
        Family.GIFS -> listOf(listOf(ToolbarTool.GIF, ToolbarTool.STICKER))
        Family.REPEATS -> listOf(listOf(ToolbarTool.TEXT_REPEAT))
    }

    /**
     * One tool to turn on for each job of [family] that nothing in
     * [enabledTools] can do: the first of its list that [canTurnOn] allows, so
     * a build without GIFs points at stickers instead. A job with no such tool
     * is left out, since there is nothing to offer.
     */
    fun missingTools(
        family: Family,
        enabledTools: Collection<ToolbarTool>,
        canTurnOn: (ToolbarTool) -> Boolean = { true },
    ): List<ToolbarTool> =
        toolsFor(family)
            .filter { job -> job.none { it in enabledTools } }
            .mapNotNull { job -> job.firstOrNull(canTurnOn) }

    /**
     * One way of drawing an answer chip, verbose first. The strip walks the
     * list until one fits its width: "1 thousand Dollar → 120,000.00 Taka",
     * then the result loses its ".00", then it rounds (a "~" marks a rounding
     * that actually moved the number — a tap still inserts the exact amount),
     * then the codes give way to symbols. Tiers marked [lastResort] trade the
     * amount as typed for plain digits ("1 thousand" → "1000") and are only
     * reached after the strip has also tried a smaller font.
     */
    data class ChipTier(
        val query: String,
        val result: String,
        val lastResort: Boolean = false,
    )

    /**
     * One recognised trigger. [replaceSpan] is how many characters before
     * the cursor the trigger occupies — tapping the chip deletes exactly
     * that many and types [insert] in their place. A trigger that ends in
     * "=" reports a span of 0 so the result appends after it.
     */
    data class SmartHit(
        val kind: Kind,
        /** What was recognised, shown on the left of the chip. */
        val query: String,
        /** The answer, or null while rates are still in flight. */
        val result: String?,
        /** Text a tap types, or null when the chip only opens a tool. */
        val insert: String?,
        val replaceSpan: Int,
        val tool: ToolbarTool,
        val prefill: ToolPrefill?,
        /** True while a currency conversion is waiting on exchange rates. */
        val pending: Boolean = false,
        /** True when what is missing is the coin table rather than the fiat one. */
        val pendingCrypto: Boolean = false,
        /**
         * True when what the chip is missing (rates, or a forecast) is fetched
         * only once it is tapped. The tap is the go-ahead, so the chip asks for
         * it rather than spinning. See [Context.ratesOnTap] and
         * [Context.weatherOnTap].
         */
        val awaitingTap: Boolean = false,
        /** True while a weather chip is waiting on a forecast fetch. */
        val pendingWeather: Boolean = false,
        /** Width-tiered renderings of query → result; empty for keyword chips. */
        val tiers: List<ChipTier> = emptyList(),
        /** A date chip with more than one of the user's formats: a hold shows the next (#1089). */
        val moreFormats: Boolean = false,
        /** A sum's other answer, or the day a span of time lands on, on a part of the chip of its own; null for every other chip. */
        val other: OtherAnswer? = null,
        /** A sum's two chips (#1651), drawn in place of this one; null for every other chip, and unless they are asked for. */
        val sum: SumAnswers? = null,
        /** A colour chip's colour, as ARGB, drawn where the tool's icon would be. */
        val swatch: Int? = null,
        /** Where a note-line chip's line is; null for every other chip. */
        val noteLine: NoteLines.Spot? = null,
        /**
         * A note-line chip's next line for the same words, when another note
         * or clip has one too (#1099): pass it back as [Context.noteLineSkip].
         */
        val noteLineNext: NoteLines.Skip? = null,
    )

    /**
     * The other way to type a sum's answer (Telegram 14800). Where the chip's
     * face leaves the answer alone this keeps the sum in front of it, and
     * after a typed "=", where the face adds the answer to the sum, this
     * leaves the answer alone. [replaceSpan] counts as [SmartHit.replaceSpan].
     */
    data class OtherAnswer(val label: String, val insert: String, val replaceSpan: Int)

    /** The [OtherAnswer] to [result], for a sum typed as [raw] with or without its "=" ([explicit]). */
    private fun otherAnswer(raw: String, result: String, explicit: Boolean): OtherAnswer {
        val typed = raw.trimStart()
        if (explicit) return OtherAnswer(result, result, typed.length + 1)
        // Spaced the way the sum is: "2+4=6", "2 + 4 = 6".
        val equals = if (' ' in typed.trimEnd()) " = " else "="
        return OtherAnswer("=$result", typed.trimEnd() + equals + result, typed.length)
    }

    /** Everything [detect] needs from settings and live tool state. */
    data class Context(
        /** `#3b82f6`, `rgb(…)` and the other CSS colours → the same colour in another format (WM Chroma). */
        val colourChips: Boolean = false,
        val calcEnabled: Boolean = true,
        /** A sum gets a chip for each of its two answers (#1651). See [SumAnswers]. */
        val twoForSums: Boolean = false,
        val currencyEnabled: Boolean = true,
        val unitsEnabled: Boolean = true,
        val keywordsEnabled: Boolean = true,
        val degrees: Boolean = true,
        val precision: Int = 8,
        val rates: CurrencyClient.Rates? = null,
        val currencyFrom: String = "USD",
        val currencyTo: String = "BDT",
        val currencyDecimals: Int = 2,
        /** How a fiat result names its currency. See [CurrencyLabel]. */
        val currencyLabel: CurrencyLabel = CurrencyLabel.NAME,
        val cryptoEnabled: Boolean = true,
        /** The coins that are on; empty means the catalogue defaults. */
        val cryptoTickers: Set<String> = emptySet(),
        /** Decimal places for coin amounts; 0 means significant digits instead. */
        val cryptoDecimals: Int = 0,
        /** Set while the coin table cannot be fetched, so a coin chip gives up rather than spins. */
        val cryptoUnavailable: Boolean = false,
        /**
         * Set where no rates can ever be fetched: the offline build. With none
         * pasted either there is nothing for a currency chip to wait for.
         */
        val ratesUnavailable: Boolean = false,
        /**
         * Rates are fetched only when a chip is tapped, and no fetch is
         * running, so a chip missing its rates asks for the tap. See
         * [SmartHit.awaitingTap].
         */
        val ratesOnTap: Boolean = false,
        /** The same for a weather chip missing its forecast. */
        val weatherOnTap: Boolean = false,
        val unitLast: String = "",
        /**
         * Read a length in feet as feet and inches — "3 ft 3.37 in" rather
         * than "3.2808399 ft". See [CompoundUnits].
         */
        val compoundUnits: Boolean = true,
        val enabledTools: Collection<ToolbarTool> = emptyList(),
        val keywordOverrides: String = "",
        /**
         * The writing systems the user's languages type, which decide which of
         * a tool's default keywords are live. See [KeywordScripts].
         */
        val keywordScripts: KeywordScripts = KeywordScripts.ALL,
        /** Tools whose keywords must match the typed capitals exactly. */
        val caseSensitiveKeywords: String = "",
        // ---- contextual chips ----
        val dateChips: Boolean = true,
        /** Today as a Julian Day Number; date chips stay off at the default. */
        val todayJdn: Long = -1,
        /**
         * The keyboard's languages as locale tags, whose own date words the
         * date chip reads too ("morgen", "dans 3 jours"). See [DatePhrases].
         */
        val dateLanguages: List<String> = emptyList(),
        /** The user's date patterns (#1089); empty keeps the chip's own wording. */
        val dateFormats: List<String> = emptyList(),
        /** Which of [dateFormats] the chip shows, counted from the first and wrapping. */
        val dateFormatStep: Int = 0,
        /** Past dates, holidays and the date beside a span of days too (#413); see [DateWords]. */
        val dateWords: Boolean = false,
        /** The minute of the day, for [DateWords]' hour phrases; -1 leaves them out. */
        val nowMinute: Int = -1,
        /** How those write the time. */
        val hour24: Boolean = true,
        val weatherChips: Boolean = true,
        /** The last fetched conditions, or null when none are fresh. */
        val weather: WeatherInfo? = null,
        /** Whether a weather location is configured, so a fetch could succeed. */
        val weatherAvailable: Boolean = false,
        val weatherFahrenheit: Boolean = false,
        val lookupChips: Boolean = true,
        val intentChips: Boolean = true,
        val gifChips: Boolean = true,
        /** Home Assistant is connected, so a command for the house can be run by a chip. */
        val haReady: Boolean = false,
        // ---- vocabulary nudges ----
        /** "hate" → abhor, when a plainer word with a stronger alternative is typed. */
        val vocabChips: Boolean = true,
        /** Also offer the card when a vocabulary word itself is typed. */
        val vocabSelfChips: Boolean = true,
        /** The loaded pack index, or null before the packs are read — like [rates]. */
        val vocab: VocabIndex? = null,
        val vocabScope: VocabNudgeScope = VocabNudgeScope.UNLEARNT,
        /** The Zipf gap a trigger needs, from the sensitivity setting. */
        val vocabMinGap: Double = 0.0,
        /** Whether the user has marked a lemma learnt; one hash lookup, nothing slower. */
        val vocabLearnt: (String) -> Boolean = { false },
        /** Typed words that already nudged in this field (or today), lowercase. */
        val vocabRetired: Set<String> = emptySet(),
        // ---- number grouping ----
        /** "1234567" → the same digits punctuated. */
        val numberChips: Boolean = true,
        val numberGrouping: NumberGrouping = NumberGrouping.AUTO,
        /** Sums' and units' chips show their numbers with separators too, as currency's do (#1536). */
        val groupResults: Boolean = false,
        /**
         * The language being typed in, as a locale tag. Only read when
         * [numberGrouping] is [NumberGrouping.AUTO], which follows it.
         */
        val numberLocale: String = "",
        /**
         * The digit glyphs the keyboard is typing, when they are not Latin —
         * "১২৩৪৫৬৭" has to come back as "১২,৩৪,৫৬৭" and not as ASCII. Ten
         * glyphs for 0..9 in order, as the numeral systems store them.
         */
        val numberDigits: String? = null,
        // ---- contacts ----
        /**
         * Names and numbers from the address book, for the call/message chip
         * (#656). Null while the switch is off or nothing is loaded.
         */
        /** Offer to receive a Send share link typed or pasted into the field (#729). */
        val sendLinkChips: Boolean = false,
        val contacts: ContactPhones? = null,
        /** The installed apps by name, for the chip that opens one (#656); null while that is off. */
        val apps: AppNames? = null,
        // ---- repeated text ----
        /** "no no no" → the Text repeat tool, opened on that text. */
        val repeatChips: Boolean = true,
        /** How many copies in a row before the chip shows. */
        val repeatAfter: Int = TextRepeat.DEFAULT_REPEAT_AFTER,
        /** Units (lowercase) already offered in this field, so each gets one chip. */
        val repeatRetired: Set<String> = emptySet(),
        // ---- search shortcuts ----
        /** "@gif cats" → a GIF search for "cats" (#1242); empty while the switch is off. */
        val searchTriggers: List<SearchTrigger> = emptyList(),
        /** Plugin keywords, without the @, to the plugin's id and name; empty while the switch is off. */
        val pluginKeywords: Map<String, Pair<String, String>> = emptyMap(),
        // ---- lines from notes ----
        /**
         * The lines of the user's notes, for a quote typed line by line (#1099);
         * null while the switch is off. Reads up to [NoteLines.LOOKBEHIND] of the text.
         */
        val noteLines: NoteLines? = null,
        /** The line that chip last put in, to go on from, or null; see [NoteLines.match]. */
        val noteLineTaken: NoteLines.Spot? = null,
        /** Lines the user stepped past on that chip, or null; see [NoteLines.Skip]. */
        val noteLineSkip: NoteLines.Skip? = null,
        // ---- sums with units ----
        /**
         * Numbat, for the sums [CalcEngine] cannot read: "5 ft + 30 cm -> m",
         * "3 km/h * 20 min". Null when its library is not on the phone, and
         * then the strip behaves as it always has.
         */
        val numbat: NumbatLookup? = null,
    )

    /**
     * Answers an expression with [Numbat], or says it cannot yet. [answer]
     * returns null while Numbat is still loading (the caller warms it up and
     * runs [detect] again once it is ready), never for an expression it read
     * and refused, which is a [Numbat.Outcome.Failure].
     */
    fun interface NumbatLookup {
        fun answer(expression: String): Numbat.Outcome?
    }

    /** Characters of context the scanners look back over. */
    const val LOOKBEHIND = 48

    /**
     * Characters fetched when Send links are watched for (#729): a share link
     * is some seventy characters, and only the link scanner reads past
     * [LOOKBEHIND]; the rest still see the same tail.
     */
    const val LINK_LOOKBEHIND = 160

    /**
     * The first trigger that matches the tail of [text], in priority order:
     * the answer chips first (currency, units, arithmetic — phrase forms
     * before symbol forms — dates, weather), then the narrow ones (lookups,
     * intents, tool keywords), and the ambient grammar hint dead last since
     * it matches no text at all. Currency and units both start with a number
     * so they can never both match; arithmetic is tried after them because
     * "12/04" style text should lose to a real unit or currency reading, and
     * a bare number is tried after all three because a number that means
     * something is worth more than a number that is merely long.
     */
    /**
     * A colour code just typed: `#` and 3, 4, 6 or 8 hex digits, or a CSS colour function.
     * Unanswered here: [SmartHit.result] stays null until the keyboard has asked WM Chroma.
     *
     * A hashtag is not a colour, so hex made only of letters counts only when it repeats like
     * one (`#fff`, `#aabbcc`): `#bad`, `#cafe` and `#facade` stay words.
     */
    internal fun detectColour(tail: String): SmartHit? {
        // Neither pattern can match without its "#" or ")", so ordinary text never compiles them.
        val match = (if ('#' in tail) COLOUR_HEX.find(tail) else null)
            ?: (if (')' in tail) COLOUR_FUNCTION.find(tail) else null)
        val code = match?.groupValues?.get(1) ?: return null
        if (code.startsWith("#") && !hexLooksLikeColour(code.substring(1))) return null
        return SmartHit(
            kind = Kind.COLOUR, query = code, result = null, insert = null, replaceSpan = code.length,
            tool = ToolbarTool.WM_CHROMA, prefill = null,
        )
    }

    internal fun hexLooksLikeColour(hex: String): Boolean {
        val h = hex.lowercase()
        return h.any { it.isDigit() } || h.toSet().size == 1 ||
            (h.length % 2 == 0 && h.chunked(2).all { it[0] == it[1] })
    }

    /**
     * Lets go of the patterns behind the chips, the dates' and the clip
     * entities' as well: about 125 KB of native memory after plain words, 530
     * once a number was typed. Those of notes, places and dictation go too.
     * The next chip compiles what it needs again.
     */
    fun releasePatterns() = ReleasableRegex.releaseAll()

    // Every Regex in this object is `by releasable`, and [detect] only reaches
    // one once the text could match it. A compiled pattern holds native ICU
    // sets until [releasePatterns], and the Unicode classes cost 20-100 KB
    // each: built all at once, these came to about 805 KB, most of it for
    // sums, amounts and phrases that plain typing never contains.
    //
    // A pattern whose match is counted into [SmartHit.replaceSpan] ends in
    // `\z` and not `$`. `$` also matches in front of a line break that ends
    // the text (\n, \r\n, U+2028 and more), but a tap counts back from the
    // caret: "2+4" and Enter lost "+4" and the break, and became "26".
    // Chips that take no text out keep `$`, so they still show after Enter.
    private val COLOUR_HEX by releasable { Regex("""(?:^|[\s(:,;="'`])(#(?:[0-9a-fA-F]{8}|[0-9a-fA-F]{6}|[0-9a-fA-F]{3,4}))\z""") }
    private val COLOUR_FUNCTION by releasable {
        Regex(
            """(?:^|[\s(:,;="'`])((?:rgba?|hsla?|hwb|oklch|oklab|lab|lch|color)\([^()\n]{1,80}\))\z""",
            RegexOption.IGNORE_CASE,
        )
    }

    /** What joins the parts of a sum with units; the "-" is also the start of "->". */
    private const val SUM_JOINS = "+-*/×÷−·^→"

    /**
     * Whether [text] can hold a sum with units. [CalcRouting.chipShaped] takes
     * only text with an operator or an arrow in it, since "to", "in", "into"
     * and "as" count as prose there.
     */
    internal fun hasSumJoin(text: CharSequence): Boolean = text.any { it in SUM_JOINS }

    /** The most breaks between words that an amount with its unit has after its last digit. */
    private const val AMOUNT_GAPS = 4

    /** The same for a sum in words, see [detectCalcPhrase]. */
    private const val PHRASE_GAPS = 1

    fun detect(text: String, ctx: Context): SmartHit? {
        if (text.isEmpty()) return null
        // A share link is recognised anywhere in the window, not only at its tail.
        if (ctx.sendLinkChips) detectSendLink(text)?.let { return it }
        // A search shortcut is asked for by name, so it outranks every guess below.
        if (ctx.searchTriggers.isNotEmpty()) detectSearch(text, ctx)?.let { return it }
        if (ctx.pluginKeywords.isNotEmpty()) detectPluginKeyword(text, ctx)?.let { return it }
        // A line from a note needs two words and a match in the notes, so a
        // guess below never reads the same text as something it means more.
        // One raised by less, where the user lets it, waits for the answers:
        // "tomorrow" is a date first, and only then the start of a line.
        val line = ctx.noteLines?.match(
            text,
            truncated = text.length >= NoteLines.LOOKBEHIND,
            taken = ctx.noteLineTaken,
            skip = ctx.noteLineSkip,
        )
        if (line != null && !line.short) return noteLineHit(line)
        val tail = text.takeLast(LOOKBEHIND)
        // A colour code says what it is: nothing below reads "#3b82f6" or "rgb(…)" as anything else.
        if (ctx.colourChips) detectColour(tail)?.let { return it }
        // The amount, unit and sum patterns all need a digit (`\d`), and the
        // Numbat one a digit or "(": text with neither cannot match them, so
        // they are skipped, and never compiled for a session of plain words.
        // A sum also needs a √ or π to stand in for its digits (see calcHit).
        val digit = hasDecimalDigit(tail)
        // Those patterns end at the cursor too, so a number too many words
        // back cannot match either. The longest an amount and its unit get is
        // "5 lakh bdt to usd", and a sum in words "split 4500 3 ways".
        val gaps = if (digit) gapsSinceDigit(tail) else Int.MAX_VALUE
        // Ahead of currency and units: "5 ft + 30 cm" ends in "30 cm", which
        // the unit chip would answer alone, and the sum is what was meant.
        // A bracketed sum with a unit after it converts (#1536), ahead of the
        // sums: Numbat would answer "(5 * 5)m" with "25 m" and stop there.
        if (ctx.unitsEnabled && digit && ')' in tail) detectUnitExpression(tail, ctx)?.let { return it }
        if (ctx.calcEnabled && ctx.numbat != null && (digit || '(' in tail) && hasSumJoin(tail)) {
            detectNumbat(tail, ctx, ctx.numbat, text)?.let { return sumHit(it, tail, ctx) }
        }
        if (ctx.currencyEnabled && gaps <= AMOUNT_GAPS) detectCurrency(tail, ctx)?.let { return it }
        if (ctx.unitsEnabled && gaps <= AMOUNT_GAPS) detectUnit(tail, ctx)?.let { return spanHit(it, tail, ctx) }
        if (ctx.calcEnabled && gaps <= PHRASE_GAPS) detectCalcPhrase(tail, ctx)?.let { return it }
        if (ctx.calcEnabled && endsInSum(tail)) {
            detectCalc(tail, ctx, text)?.let { return sumHit(it, tail, ctx) }
        }
        if (ctx.numberChips) detectNumber(tail, ctx)?.let { return it }
        if (ctx.dateChips) detectDate(tail, ctx)?.let { return it }
        if (ctx.weatherChips) detectWeather(tail, ctx)?.let { return it }
        if (line != null) return noteLineHit(line)
        if (ctx.lookupChips) detectLookup(tail, ctx)?.let { return it }
        if (ctx.intentChips) detectIntent(tail, ctx)?.let { return it }
        if (ctx.keywordsEnabled) detectKeyword(tail, ctx)?.let { return it }
        val truncated = text.length > LOOKBEHIND
        // The same thing three times is a pattern, which beats a name that
        // happens to be in it.
        if (ctx.repeatChips) detectRepeat(tail, ctx, truncated)?.let { return it }
        // A name only says who: anything above that recognised what is wanted
        // has more to offer.
        ctx.contacts?.let { contacts ->
            detectContact(tail, contacts, truncated)?.let { return it }
        }
        ctx.apps?.let { apps ->
            detectApp(tail, apps, truncated)?.let { return it }
        }
        // Last: a nudge is advice, and every explicit trigger above outranks it.
        if (ctx.vocabChips) detectVocab(tail, ctx)?.let { return it }
        return null
    }

    /** A sum's [hit], with its two chips when they are asked for. */
    private fun sumHit(hit: SmartHit, tail: String, ctx: Context): SmartHit =
        if (ctx.twoForSums) SumAnswers.split(hit, tail) else hit

    private fun toolOn(tool: ToolbarTool, ctx: Context): Boolean = tool in ctx.enabledTools

    /**
     * A line from the user's notes or clips (#1099; see [NoteLines]). The chip
     * shows the words typed, or the note's name for the line after one already
     * in the field, then the line; a tap types it in their place. Its tool is
     * the one the line came from. Only the face is cut, and the whole line is
     * typed: text layout measures all it is handed, and one line of a clip can
     * hold half a million characters.
     */
    private fun noteLineHit(hit: NoteLines.Hit): SmartHit {
        val shown = hit.typed.ifEmpty { hit.source }
        val short = if (shown.length > NOTE_LINE_SHOWN) shown.take(NOTE_LINE_SHOWN).trimEnd() + "…" else shown
        // Words found far into a line would be past the end of the strip, so
        // the face starts at them instead.
        val at = if (hit.typed.isEmpty()) -1 else hit.line.indexOf(hit.typed, ignoreCase = true)
        val shownLine = if (at > NOTE_LINE_LEAD) "…" + hit.line.substring(at) else hit.line
        val face = if (shownLine.length > NOTE_LINE_FACE) shownLine.take(NOTE_LINE_FACE) + "…" else shownLine
        return SmartHit(
            kind = Kind.NOTE_LINE,
            query = shown,
            result = face,
            insert = hit.insert,
            replaceSpan = hit.replaceSpan,
            tool = if (hit.spot.clip) ToolbarTool.CLIPBOARD else ToolbarTool.NOTES,
            prefill = null,
            tiers = listOf(ChipTier(shown, face), ChipTier(short, face)),
            noteLine = hit.spot,
            noteLineNext = hit.next,
        )
    }

    /** How much of the typed words or the note's name a note-line chip keeps once the line needs the room. */
    private const val NOTE_LINE_SHOWN = 12

    /** How far into a line the typed words may be before the chip's face starts at them. */
    private const val NOTE_LINE_LEAD = 24

    /** How much of a line its chip's face is handed: more than the widest strip can show. */
    private const val NOTE_LINE_FACE = 400

    /**
     * A search shortcut at the end of the text (#1242; see [SearchTriggers]).
     * The chip takes the shortcut and its words out of the field as it opens
     * the tool on them. A contact shortcut raises the contact chip instead,
     * for the first saved name that starts with the words.
     */
    private fun detectPluginKeyword(text: String, ctx: Context): SmartHit? {
        // The same rules as a search shortcut: "@weather" starts a word and a
        // space comes before the words. The target is a stand-in; only the
        // prefix is read back.
        if ('@' !in text) return null
        val triggers = ctx.pluginKeywords.keys.map { SearchTrigger("@$it", SearchTarget.WEB) }
        val found = SearchTriggers.match(text, triggers) ?: return null
        val keyword = found.trigger.prefix.removePrefix("@")
        val (id, name) = ctx.pluginKeywords[keyword] ?: return null
        return SmartHit(
            kind = Kind.SEARCH,
            query = found.query,
            result = null,
            insert = null,
            replaceSpan = found.span,
            tool = ToolbarTool.PLUGINS,
            prefill = ToolPrefill.Plugin(id, name, keyword, found.query),
        )
    }

    private fun detectSearch(text: String, ctx: Context): SmartHit? {
        val found = SearchTriggers.match(text, ctx.searchTriggers) ?: return null
        val target = found.trigger.target
        if (target == SearchTarget.CONTACTS) {
            val contact = ctx.contacts?.startingWith(found.query) ?: return null
            return SmartHit(
                kind = Kind.CONTACT,
                query = contact.name,
                // Shown the way the phone writes numbers; the prefill keeps the contact's own spelling.
                result = com.wasimaster.wmkeyboard.core.phone.PhoneNumbers.format(contact.number) ?: contact.number,
                insert = null,
                replaceSpan = 0,
                tool = ToolbarTool.SELECTION_ACTIONS,
                prefill = ToolPrefill.Contact(contact.name, contact.number),
            )
        }
        val tool = target.tool?.takeIf { toolOn(it, ctx) } ?: return null
        val prefill = when (target) {
            SearchTarget.GIF, SearchTarget.STICKER -> ToolPrefill.Gif(found.query)
            else -> ToolPrefill.Lookup(found.query)
        }
        return SmartHit(
            kind = Kind.SEARCH,
            query = found.query,
            result = null,
            insert = null,
            replaceSpan = found.span,
            tool = tool,
            prefill = prefill,
        )
    }

    /**
     * A Send share link (#729): opens the Send files tool on receiving it. The
     * link stays in the field (span 0), since it was probably meant to be sent on.
     */
    private fun detectSendLink(text: String): SmartHit? {
        val link = com.wasimaster.wmkeyboard.core.send.SendLink.find(text) ?: return null
        return SmartHit(
            kind = Kind.SEND_LINK,
            query = link.url,
            result = null,
            insert = null,
            replaceSpan = 0,
            tool = ToolbarTool.SEND_FILES,
            prefill = ToolPrefill.SendLink(link.url),
        )
    }

    // ---- numbers ----

    /** "1500", "1,500", "1500.25" — grouping commas allowed, not required. */
    private const val NUM = """\d{1,3}(?:,\d{3})+(?:\.\d+)?|\d+(?:\.\d+)?"""

    private fun parseNumber(raw: String): Double? = raw.replace(",", "").toDoubleOrNull()

    private fun money(value: Double, decimals: Int): String = MoneyFormat.fixed(value, decimals)

    // ---- amount phrases ----

    /**
     * What a number can be multiplied by when it is written short or spelled
     * out: "1.5k", "2 million", "3 crore". The single letters are only ever
     * read this way in front of a currency, where "5m usd" cannot be metres.
     */
    private val magnitudes: Map<String, Double> = mapOf(
        "k" to 1e3, "thousand" to 1e3, "thousands" to 1e3, "hajar" to 1e3,
        "m" to 1e6, "mn" to 1e6, "million" to 1e6, "millions" to 1e6,
        "b" to 1e9, "bn" to 1e9, "billion" to 1e9, "billions" to 1e9,
        "lakh" to 1e5, "lakhs" to 1e5, "lac" to 1e5, "lacs" to 1e5,
        "koti" to 1e7, "crore" to 1e7, "crores" to 1e7,
    )

    // Longest first, so "million" is never read as "m" with "illion" left over.
    private val MAG = magnitudes.keys.sortedByDescending { it.length }.joinToString("|")

    /**
     * A multiplier has to end where it ends: without this, "150 bdt" reads as
     * 150 billion of a currency called "dt".
     */
    private const val MAG_END = """(?![\p{L}])"""

    /** One number with an optional multiplier after it. */
    private val CHUNK by releasable { Regex("""($NUM)(?:\s?($MAG)$MAG_END)?""", RegexOption.IGNORE_CASE) }

    /** A run of such numbers: "1500", "1.5k", "1 thousand 500". */
    private val AMOUNT = """(?:$NUM)(?:\s?(?:$MAG)$MAG_END)?""" +
        """(?:\s+(?:$NUM)(?:\s?(?:$MAG)$MAG_END)?)*"""

    /**
     * An amount phrase read back as a number, plus where in the phrase the
     * part that counts begins — text to the left of [start] is prose that
     * happened to end in a number.
     */
    private data class Amount(val value: Double, val text: String, val start: Int)

    /**
     * Reads [phrase] right to left. Only the last number may stand without a
     * multiplier, and each number further left has to name a bigger one, so
     * "1 thousand 500" is 1500 while "in 2020 500" keeps only the 500.
     */
    private fun parseAmount(phrase: String): Amount? {
        val chunks = CHUNK.findAll(phrase).toList()
        if (chunks.isEmpty()) return null
        var total = 0.0
        var lastScale = 0.0
        var start = phrase.length
        for (index in chunks.indices.reversed()) {
            val chunk = chunks[index]
            val word = chunk.groupValues[2]
            val scale = if (word.isEmpty()) 1.0 else magnitudes[word.lowercase(Locale.ROOT)] ?: break
            if (index != chunks.lastIndex && (word.isEmpty() || scale <= lastScale)) break
            val value = parseNumber(chunk.groupValues[1]) ?: break
            total += value * scale
            lastScale = scale
            start = chunk.range.first
        }
        if (start >= phrase.length) return null
        return Amount(total, phrase.substring(start).trim(), start)
    }

    // ---- currency ----

    private val CURRENCY_SUFFIX by releasable {
        Regex("""(?<![\w.,])($AMOUNT)\s?([\p{L}]{2,8}|[^\s\w])\z""", RegexOption.IGNORE_CASE)
    }
    private val CURRENCY_PREFIX by releasable {
        Regex("""(?<![\w])([\p{L}]{0,2}[^\s\w])\s?($AMOUNT)\z""", RegexOption.IGNORE_CASE)
    }

    /**
     * The end of "1 USD to CAD", "$20 in euros", "5k bdt to $" (Telegram
     * 16493): the currency to answer in, named the way [UNIT_TO_TAIL] lets a
     * unit be. What stands before it is read as an amount on its own.
     */
    private val CURRENCY_ASKED by releasable {
        Regex("""\s+(?:to|in|into|as)\s+([\p{L}]{2,8}|[\p{L}]{0,2}[^\s\w])\z""", RegexOption.IGNORE_CASE)
    }

    /** How the trigger was typed, kept so the chip can echo it back. */
    private data class CurrencyMatch(
        val amount: Amount,
        val token: String,
        val span: Int,
        /** True when the token sat in front of the amount, "$150" style. */
        val tokenLeads: Boolean,
    )

    private fun detectCurrency(tail: String, ctx: Context): SmartHit? {
        CURRENCY_ASKED.find(tail)?.let { asked ->
            resolveCurrency(asked.groupValues[1], ctx)?.let { (target, _) ->
                currencyHit(tail.substring(0, asked.range.first), ctx, target, asked.value.length)?.let { return it }
            }
        }
        return currencyHit(tail, ctx)
    }

    /**
     * The chip for the amount [tail] ends in: in [target] when the text went
     * on to name one, in [asked] more characters, else in the pair's other side.
     */
    private fun currencyHit(tail: String, ctx: Context, target: String? = null, asked: Int = 0): SmartHit? {
        val typed = run {
            CURRENCY_SUFFIX.find(tail)?.let { match ->
                val parsed = parseAmount(match.groupValues[1]) ?: return null
                return@run CurrencyMatch(
                    parsed, match.groupValues[2], match.value.length - parsed.start, tokenLeads = false,
                )
            }
            CURRENCY_PREFIX.find(tail)?.let { match ->
                val parsed = parseAmount(match.groupValues[2]) ?: return null
                // The symbol sits in front of the amount, so dropping a
                // leading number would leave it stranded outside the span.
                if (parsed.start != 0) return null
                return@run CurrencyMatch(parsed, match.groupValues[1], match.value.length, tokenLeads = true)
            }
            return null
        }
        val m = typed.copy(span = typed.span + asked)
        val (from, scale) = resolveCurrency(m.token, ctx) ?: return null
        // "100000 sats" is a thousandth of a bitcoin: the token carries its
        // own scale, and everything downstream works in whole coins.
        val amount = m.amount.value * scale
        val to = if (target != null) target.takeIf { it != from } else targetCurrency(from, ctx)
        if (to == null) return null
        val fromCrypto = isCryptoCode(from, ctx)
        val toCrypto = isCryptoCode(to, ctx)

        // "100000 sats" must not read back as "100000 BTC", so a token that
        // carries a scale of its own keeps its spelling on the chip.
        val fromLabel = if (scale != 1.0) m.token else from
        val query = "${m.amount.text} $fromLabel"
        val prefill = ToolPrefill.Currency(from, to, prefillAmount(amount, fromCrypto))
        fun pendingHit(onCoins: Boolean) = SmartHit(
            kind = Kind.CURRENCY, query = query, result = null, insert = null,
            replaceSpan = m.span, tool = ToolbarTool.CURRENCY, prefill = prefill,
            pending = true, pendingCrypto = onCoins, awaitingTap = ctx.ratesOnTap,
        )

        val rates = ctx.rates ?: return if (ctx.ratesUnavailable) null else pendingHit(fromCrypto || toCrypto)
        // A coin the table does not carry yet is worth waiting for — the
        // fiat rates arriving first must not make the chip disappear. A coin
        // source that is down gives up instead, so the chip never spins for
        // good.
        val missing = listOf(from, to).filterNot { rates.rates.containsKey(it) }
        if (missing.isNotEmpty()) {
            val coinsMissing = missing.any { isCryptoCode(it, ctx) }
            return if (coinsMissing && !ctx.cryptoUnavailable) pendingHit(true) else null
        }
        val converted = CurrencyClient.convert(amount, from, to, rates) ?: return null
        // The result side is the user's local currency: by default show and
        // insert its name ("Taka") rather than the ISO code ("BDT"). Coins
        // keep their ticker, since their names shorten badly.
        val amountText = cryptoAware(converted, toCrypto, ctx)
        val label = ctx.currencyLabel.takeUnless { it == CurrencyLabel.NAME && nameIsVague(from, to, asked = target != null) }
            ?: CurrencyLabel.CODE
        val result = if (toCrypto) "$amountText $to" else labelled(amountText, to, label)
        return SmartHit(
            kind = Kind.CURRENCY, query = query, result = result, insert = result,
            replaceSpan = m.span, tool = ToolbarTool.CURRENCY, prefill = prefill,
            tiers = if (toCrypto) {
                cryptoTiers(m, fromLabel, to, converted, ctx)
            } else {
                currencyTiers(m, from, to, converted, ctx.currencyDecimals, label)
            },
        )
    }

    /**
     * True when [to]'s name would not say which currency it is: "1 USD" in
     * Canadian dollars is not "1.37 Dollar". The saved pair's own name is
     * known to whoever picked it, so it only counts against one named in the
     * text ([asked]), or where both sides go by the same word.
     */
    private fun nameIsVague(from: String, to: String, asked: Boolean): Boolean {
        val name = CurrencyClient.unitName(to)
        return CurrencyClient.unitName(from) == name ||
            asked && CurrencyClient.names.keys.any { it != to && CurrencyClient.unitName(it) == name }
    }

    /**
     * What an amount converts into: the saved pair's other side, unless that
     * code has left the rate table — turning coins off or dropping a ticker
     * would otherwise leave [Context.currencyTo] pointing at nothing and
     * take every currency chip down with it.
     */
    private fun targetCurrency(from: String, ctx: Context): String? {
        val saved = listOf(
            if (from == ctx.currencyTo) ctx.currencyFrom else ctx.currencyTo,
            if (from == ctx.currencyTo) ctx.currencyTo else ctx.currencyFrom,
        )
        saved.firstOrNull { it != from && inTable(it, ctx) }?.let { return it }
        return CurrencyClient.popular.firstOrNull { it != from && inTable(it, ctx) }
    }

    /** With no rates yet every code is still a candidate; the chip pends either way. */
    private fun inTable(code: String, ctx: Context): Boolean =
        ctx.rates?.rates?.containsKey(code) ?: true

    private fun isCryptoCode(code: String, ctx: Context): Boolean =
        ctx.rates?.isCrypto(code) == true ||
            (ctx.cryptoEnabled && code in CryptoCatalog.enabled(ctx.cryptoTickers))

    private fun cryptoAware(value: Double, isCrypto: Boolean, ctx: Context): String =
        MoneyFormat.amount(value, isCrypto, ctx.currencyDecimals, ctx.cryptoDecimals)

    /** The answers with their separators in, where the setting asks; what the chip types stays plain. */
    private fun List<ChipTier>.grouped(ctx: Context): List<ChipTier> {
        if (!ctx.groupResults) return this
        val style = NumberGroups.styleFor(ctx.numberGrouping, ctx.numberLocale)
        return map { it.copy(result = NumberGroups.groupIn(it.result, style)) }
    }

    /**
     * The amount the panel opens with. It goes into a text field that reads
     * plain digits back, so it stays ungrouped; four decimals would round a
     * fraction of a coin down to "0", so coins get room for twelve.
     */
    private fun prefillAmount(value: Double, isCrypto: Boolean): String =
        CalcEngine.format(value, if (isCrypto) 12 else 4)

    /**
     * The display ladder for a currency chip. The widest tier echoes the
     * trigger the way it was typed — "150 dollar" stays "150 Dollar", not
     * "150 USD" — and the result carries full decimals and the currency's
     * name. Each step down gives something up: the ".00", exactness (the "~"
     * tiers round to whole units), the name (code, then symbol). The
     * [ChipTier.lastResort] tiers also flatten a spelled-out amount
     * ("1 thousand") into digits, which the strip only shows once a smaller
     * font has failed too.
     */
    private fun currencyTiers(
        m: CurrencyMatch,
        from: String,
        to: String,
        converted: Double,
        decimals: Int,
        label: CurrencyLabel,
    ): List<ChipTier> {
        val full = money(converted, decimals)
        val rounded = kotlin.math.round(converted)
        // "~" only when the rounding visibly moved the number: nobody calls
        // 18,300.55 → 18,301 an approximation, but 1.25 → 1 is one.
        val tilde = if (kotlin.math.abs(converted - rounded) > 0.005 * kotlin.math.abs(converted)) "~" else ""
        val roundText = "$tilde${money(rounded, 0)}"
        val symbolResult = symbolFor(to)?.let { "$tilde$it${money(rounded, 0)}" } ?: "$roundText $to"

        val word = m.token.takeIf { it.lowercase(Locale.ROOT) in currencyWords }
            ?.replaceFirstChar { it.titlecase(Locale.ROOT) }
        val qTyped = when {
            // "150 dollar" reads back as "150 Dollar" — the word the user
            // wrote, not the code it resolved to.
            word != null -> "${m.amount.text} $word"
            m.token.none(Char::isLetter) ->
                if (m.tokenLeads) "${m.token}${m.amount.text}" else "${m.amount.text}${m.token}"
            else -> "${m.amount.text} $from"
        }
        val qCode = "${m.amount.text} $from"
        val digits = CalcEngine.format(m.amount.value, 4)
        val qDigits = "$digits $from"
        val qCompact = symbolFor(from)?.let { "$it$digits" } ?: qDigits
        return buildList {
            add(ChipTier(qTyped, labelled(full, to, label)))
            if (decimals > 0 && full.endsWith("." + "0".repeat(decimals))) {
                add(ChipTier(qTyped, labelled(money(converted, 0), to, label)))
            }
            add(ChipTier(qTyped, labelled(roundText, to, label)))
            add(ChipTier(qCode, labelled(roundText, to, label)))
            add(ChipTier(qCode, symbolResult))
            add(ChipTier(qDigits, symbolResult, lastResort = true))
            add(ChipTier(qCompact, symbolResult, lastResort = true))
        }.distinct()
    }


    /**
     * The display ladder for a coin result. Rounding is useless here — a
     * whole number of bitcoin is almost always zero — so each step drops a
     * significant digit instead, and the ticker stays put because it is
     * already as short as the name can get.
     */
    private fun cryptoTiers(
        m: CurrencyMatch,
        fromLabel: String,
        to: String,
        converted: Double,
        ctx: Context,
    ): List<ChipTier> {
        val qTyped = when {
            m.token.none(Char::isLetter) ->
                if (m.tokenLeads) "${m.token}${m.amount.text}" else "${m.amount.text}${m.token}"
            else -> "${m.amount.text} ${m.token}"
        }
        val qCode = "${m.amount.text} $fromLabel"
        val qDigits = "${CalcEngine.format(m.amount.value, 4)} $fromLabel"
        val amounts = if (ctx.cryptoDecimals > 0) {
            listOf(MoneyFormat.fixed(converted, ctx.cryptoDecimals))
        } else {
            listOf(5, 4, 3).map { MoneyFormat.significant(converted, sig = it) }
        }
        return buildList {
            for (text in amounts) add(ChipTier(qTyped, "$text $to"))
            add(ChipTier(qCode, "${amounts.last()} $to"))
            add(ChipTier(qDigits, "${amounts.last()} $to", lastResort = true))
        }.distinct()
    }

    /**
     * A currency token → the code it means and the scale one unit of it
     * carries (1, or a hundred-millionth for "sats"). Symbols and
     * spelled-out names always match; bare three-letter codes match the
     * well-known list in any case, and any other live code only when typed
     * in capitals, so "150 all" stays English text while "150 ALL" is
     * Albanian lek. Coins go through the same rule in [CryptoCatalog].
     */
    private fun resolveCurrency(token: String, ctx: Context): Pair<String, Double>? {
        if (token.isEmpty()) return null
        val rates = ctx.rates
        currencySymbols[token]?.let { return it to 1.0 }
        val lower = token.lowercase(Locale.ROOT)
        currencyWords[lower]?.let { return it to 1.0 }
        if (ctx.cryptoEnabled) {
            CryptoCatalog.resolve(token, ctx.cryptoTickers)?.let { return it }
        }
        val upper = token.uppercase(Locale.ROOT)
        if (upper.length != 3) return null
        if (upper in CurrencyClient.names || upper in CurrencyClient.popular) {
            // "try" reads as the verb far more often than Turkish lira.
            if (lower == "try" && token != "TRY") return null
            return upper to 1.0
        }
        if (token == upper && rates?.rates?.containsKey(upper) == true) return upper to 1.0
        return null
    }

    /** The code a currency sign or an everyday word stands for ("$", "rmb", "quid"), or null. */
    fun currencyNamed(word: String): String? = currencySymbols[word] ?: currencyWords[word.lowercase(Locale.ROOT)]

    private val currencySymbols: Map<String, String> = mapOf(
        "$" to "USD", "US$" to "USD", "C$" to "CAD", "A$" to "AUD", "S$" to "SGD",
        "NZ$" to "NZD", "R$" to "BRL", "HK$" to "HKD", "NT$" to "TWD",
        "€" to "EUR", "£" to "GBP", "¥" to "JPY", "₹" to "INR", "₨" to "PKR",
        "৳" to "BDT", "₽" to "RUB", "₩" to "KRW", "₺" to "TRY", "₦" to "NGN",
        "₱" to "PHP", "฿" to "THB", "₫" to "VND", "₪" to "ILS", "₴" to "UAH",
        "₸" to "KZT", "₭" to "LAK", "₮" to "MNT", "₡" to "CRC", "﷼" to "SAR", "₿" to "BTC",
        "₾" to "GEL", "₼" to "AZN", "៛" to "KHR", "₲" to "PYG", "₵" to "GHS",
        "zł" to "PLN", "Kč" to "CZK",
    )

    /**
     * The display symbol for a code — the reverse of [currencySymbols],
     * first spelling wins so USD is "$" and not "US$".
     */
    private val symbolByCode: Map<String, String> = buildMap {
        currencySymbols.forEach { (symbol, code) -> putIfAbsent(code, symbol) }
    }

    private fun symbolFor(code: String): String? = symbolByCode[code]

    /**
     * A fiat [amount] named the way [label] asks. The symbol goes in front
     * with no space ("₹96.04"), after any "~" the amount already carries so
     * a rounded result reads "~₹96" rather than "₹~96".
     */
    private fun labelled(amount: String, code: String, label: CurrencyLabel): String = when (label) {
        CurrencyLabel.NAME -> "$amount ${CurrencyClient.unitName(code)}"
        CurrencyLabel.CODE -> "$amount $code"
        CurrencyLabel.SYMBOL -> symbolFor(code)
            ?.let { "${amount.takeWhile { it == '~' }}$it${amount.trimStart('~')}" }
            ?: "$amount $code"
    }

    // "pound(s)" is deliberately absent: it reads as mass far more often
    // than as sterling, and £/GBP/quid cover the currency.
    private val currencyWords: Map<String, String> = mapOf(
        "dollar" to "USD", "dollars" to "USD", "buck" to "USD", "bucks" to "USD",
        "euro" to "EUR", "euros" to "EUR",
        "quid" to "GBP", "sterling" to "GBP",
        "tk" to "BDT", "taka" to "BDT", "takas" to "BDT",
        "rupee" to "INR", "rupees" to "INR",
        "yen" to "JPY", "yuan" to "CNY", "rmb" to "CNY",
        "ringgit" to "MYR", "riyal" to "SAR", "riyals" to "SAR",
        "dirham" to "AED", "dirhams" to "AED", "dinar" to "KWD",
        "peso" to "MXN", "pesos" to "MXN", "rand" to "ZAR",
        "lira" to "TRY", "ruble" to "RUB", "rubles" to "RUB", "rouble" to "RUB",
        "franc" to "CHF", "francs" to "CHF",
        "krona" to "SEK", "kronor" to "SEK", "krone" to "NOK", "kroner" to "NOK",
        "baht" to "THB", "rupiah" to "IDR", "naira" to "NGN",
        "shekel" to "ILS", "shekels" to "ILS", "zloty" to "PLN",
        "koruna" to "CZK", "forint" to "HUF", "dong" to "VND", "won" to "KRW",
    )

    // ---- units ----

    /**
     * The magnitudes a unit amount may spell out — the words only. The
     * single-letter shorthands stay currency-territory: "5m" is five metres
     * and "1.5k" could be kelvin, but "1 thousand miles" is unambiguous.
     */
    private val MAG_WORDS = magnitudes.keys.filter { it.length >= 2 }
        .sortedByDescending { it.length }.joinToString("|")

    /** "1500", "1.5", "2 lakh", "1 thousand 500" — in front of a unit. */
    private val UNIT_AMOUNT = """(?:$NUM)(?:\s?(?i:$MAG_WORDS)$MAG_END)?""" +
        """(?:\s+(?:$NUM)(?:\s?(?i:$MAG_WORDS)$MAG_END)?)*"""

    private val UNIT_TAIL by releasable { Regex("""(?<![\w.,])($UNIT_AMOUNT)(\s?)([\p{L}°²³/]{1,9})\z""") }

    /**
     * "1 mile in cm", "5 kg to lb", "30c as f" (#970): the amount and unit,
     * then the unit to answer in. The second unit may be any spelling the
     * converter knows, the one-letter ones included, since nobody types
     * "to c" meaning anything but the unit.
     */
    private val UNIT_TO_TAIL by releasable {
        Regex(
            """(?<![\w.,])($UNIT_AMOUNT)(\s?)([\p{L}°²³/]{1,9})\s+(?i:to|in|into|as)\s+([\p{L}°²³/]{1,12})\z""",
        )
    }

    private fun detectUnit(tail: String, ctx: Context): SmartHit? {
        UNIT_TO_TAIL.find(tail)?.let { asked ->
            unitHit(tail, asked, ctx, asked.groupValues[4])?.let { return it }
        }
        val match = UNIT_TAIL.find(tail) ?: return null
        return unitHit(tail, match, ctx, target = null)
    }

    /**
     * A sum in brackets with a unit after it (#1536): "(5 * 5)m", "(2+3) kg
     * to lb". The brackets are worked out first, and the answer converts as
     * a typed amount would.
     */
    private val UNIT_EXPR_TAIL by releasable { Regex("""(?<![\w.,)])(\([^()\n]{1,40}\))(\s?)([\p{L}°²³/]{1,9})\z""") }

    private val UNIT_EXPR_TO_TAIL by releasable {
        Regex(
            """(?<![\w.,)])(\([^()\n]{1,40}\))(\s?)([\p{L}°²³/]{1,9})\s+(?i:to|in|into|as)\s+([\p{L}°²³/]{1,12})\z""",
        )
    }

    private const val BRACKET_SUM_OPERATORS = "+-−*×/÷^%"

    private fun detectUnitExpression(tail: String, ctx: Context): SmartHit? {
        // The sum in the brackets, as the calculator reads it; one it can't read is no amount.
        val amountOf: (String) -> Amount? = { bracketed ->
            val inner = bracketed.substring(1, bracketed.length - 1)
            // A sum, not a number in brackets: "(1)st" and "(2)s" are list items.
            if (inner.none { it in BRACKET_SUM_OPERATORS }) {
                null
            } else {
                runCatching { CalcEngine.evaluate(inner, ctx.degrees) }.getOrNull()?.let { Amount(it, bracketed, 0) }
            }
        }
        UNIT_EXPR_TO_TAIL.find(tail)?.let { asked ->
            unitHit(tail, asked, ctx, asked.groupValues[4], amountOf)?.let { return it }
        }
        val match = UNIT_EXPR_TAIL.find(tail) ?: return null
        return unitHit(tail, match, ctx, target = null, amountOf = amountOf)
    }

    /** What may stand in front of a minus that is a sign: "(-5C", "it's -5C", but never "10-5C". */
    private const val SIGN_OPENERS = "([{\"'“‘~≈"

    /**
     * The minus that makes the amount starting at [start] of [text] a negative
     * one, or null. A hyphen between two numbers is a range or a sum, so the
     * sign has to start a word of its own.
     */
    private fun signBefore(text: String, start: Int): Char? {
        val sign = text.getOrNull(start - 1)?.takeIf { it == '-' || it == '−' } ?: return null
        val before = text.getOrNull(start - 2) ?: return sign
        return sign.takeIf { before.isWhitespace() || before in SIGN_OPENERS }
    }

    /**
     * The chip for a [match] of [UNIT_TAIL] or [UNIT_TO_TAIL]: in [target]
     * when the text named one and it measures the same thing, else in the
     * unit [targetUnit] picks.
     */
    private fun unitHit(
        tail: String,
        match: MatchResult,
        ctx: Context,
        target: String?,
        amountOf: (String) -> Amount? = { parseAmount(it) },
    ): SmartHit? {
        val unsigned = amountOf(match.groupValues[1]) ?: return null
        val spaced = match.groupValues[2].isNotEmpty()
        val token = match.groupValues[3]
        val from = resolveUnit(token, spaced) ?: return null
        val category = UnitConvert.categories.first { cat -> cat.units.any { it.symbol == from.symbol } }
        // Only a temperature goes below zero (Telegram 14712). The amount may
        // start part of the way into the match, past other words' numbers.
        val sign = if (category.id == UnitConvert.TEMPERATURE) {
            signBefore(tail, match.range.first + unsigned.start)
        } else {
            null
        }
        val amount = if (sign == null) unsigned else unsigned.copy(value = -unsigned.value, text = sign + unsigned.text)
        val to = if (target != null) {
            resolveUnit(target, spaced = false)
                ?.takeIf { asked -> asked.symbol != from.symbol && category.units.any { it.symbol == asked.symbol } }
                ?: return null
        } else {
            targetUnit(category, from, ctx.unitLast) ?: return null
        }

        val converted = UnitConvert.convert(amount.value, from, to)
        if (converted.isNaN() || converted.isInfinite()) return null
        val digits = CalcEngine.format(amount.value, ctx.precision)
        val resultValue = CalcEngine.format(converted, ctx.precision)
        // A unit the user spelled out is answered in words ("1 meter" →
        // "3 feet 3.37 inches"); one written as a symbol gets symbols back.
        val style = if (token.lowercase(Locale.ROOT) == from.symbol.lowercase(Locale.ROOT)) {
            CompoundUnits.Style.SYMBOL
        } else {
            CompoundUnits.Style.WORD
        }
        val compound = compoundResult(converted, to.symbol, style, ctx)
        val result = compound ?: "$resultValue ${to.symbol}"
        return SmartHit(
            kind = Kind.UNIT,
            query = "$digits ${from.symbol}",
            result = result,
            insert = result,
            // Like currency, prose to the left of the amount that happened to
            // end in a number ("in 2020 500 miles") stays outside the span.
            replaceSpan = match.value.length - amount.start + (if (sign == null) 0 else 1),
            tool = ToolbarTool.UNIT_CONVERT,
            prefill = ToolPrefill.Units(
                category = category.id,
                from = from.symbol,
                to = to.symbol,
                value = digits,
            ),
            tiers = unitTiers(amount, token, spaced, digits, from, to, result, converted, style, ctx).grouped(ctx),
        )
    }

    /**
     * How many decimals a compound minor gets. Hundredths of an inch is
     * already past what a measurement means, so the setting only ever takes
     * the number down.
     */
    private const val COMPOUND_MINOR_DECIMALS = 2

    /**
     * The compound reading of a result, or null when it has none — the unit
     * does not take one, or the user turned them off.
     */
    private fun compoundResult(
        converted: Double,
        toSymbol: String,
        style: CompoundUnits.Style,
        ctx: Context,
        decimals: Int = ctx.precision.coerceAtMost(COMPOUND_MINOR_DECIMALS),
    ): String? =
        if (ctx.compoundUnits) CompoundUnits.format(converted, toSymbol, style, decimals) else null

    /**
     * The display ladder for a unit chip, mirroring [currencyTiers]: the
     * amount and unit as typed with the full result first, then the result
     * rounds to two decimals and then to whole units ("~" when a rounding
     * visibly moved the number), then a spelled-out unit shrinks to its
     * symbol ("1 thousand miles" → "1 thousand mi"), and as a last resort
     * the amount flattens to digits — "1000 mi".
     */
    private fun unitTiers(
        amount: Amount,
        token: String,
        spaced: Boolean,
        digits: String,
        from: UnitConvert.ConvUnit,
        to: UnitConvert.ConvUnit,
        fullResult: String,
        converted: Double,
        style: CompoundUnits.Style,
        ctx: Context,
    ): List<ChipTier> {
        /** "~" once a rounding has visibly moved the number. */
        fun tilde(shown: Double): String =
            if (kotlin.math.abs(converted - shown) > 0.005 * kotlin.math.abs(converted)) "~" else ""
        val qTyped = "${amount.text}${if (spaced) " " else ""}$token"
        // Swapping the typed unit for its symbol only helps when the symbol
        // is actually shorter — "miles" → "mi", but never "c" → "°C".
        val qMid = if (token.length > from.symbol.length) "${amount.text} ${from.symbol}" else qTyped
        val qCanon = "$digits ${from.symbol}"
        // The digits tier exists to flatten spelled-out amounts; a glued
        // short form like "30c" is already narrower than "30 °C".
        val digitsTierFits = qCanon != qMid && qCanon.length < qMid.length

        val minorDecimals = ctx.precision.coerceAtMost(COMPOUND_MINOR_DECIMALS)
        fun compound(form: CompoundUnits.Style, decimals: Int): String? =
            compoundResult(converted, to.symbol, form, ctx, decimals)
                ?.let { tilde(CompoundUnits.snap(converted, to.symbol, decimals)) + it }

        // A compound result gives up its two halves in a different order than
        // a plain one: the spelled-out names go first, then the hundredths of
        // the minor, and only then the names give way to ' and ", which say
        // feet and inches to everyone and cost four characters less.
        compound(style, minorDecimals)?.let { full ->
            val symbols = compound(CompoundUnits.Style.SYMBOL, minorDecimals)
            val whole = compound(CompoundUnits.Style.SYMBOL, 0)
            val prime = compound(CompoundUnits.Style.PRIME, 0)
            return buildList {
                add(ChipTier(qTyped, full))
                symbols?.let { add(ChipTier(qTyped, it)) }
                whole?.let { add(ChipTier(qTyped, it)) }
                whole?.let { add(ChipTier(qMid, it)) }
                prime?.let { add(ChipTier(qMid, it)) }
                if (digitsTierFits) prime?.let { add(ChipTier(qCanon, it, lastResort = true)) }
            }.distinct()
        }

        fun rounded(value: Double): String =
            "${tilde(value)}${CalcEngine.format(value, 2)} ${to.symbol}"
        val twoText = rounded(kotlin.math.round(converted * 100) / 100)
        val wholeText = rounded(kotlin.math.round(converted))
        return buildList {
            add(ChipTier(qTyped, fullResult))
            add(ChipTier(qTyped, twoText))
            add(ChipTier(qTyped, wholeText))
            add(ChipTier(qMid, wholeText))
            if (digitsTierFits) add(ChipTier(qCanon, wholeText, lastResort = true))
        }.distinct()
    }

    /**
     * Where a recognised unit converts to by default: whatever the user last
     * paired it with in the converter, else the counterpart in [unitPartner],
     * else the category's first other unit.
     */
    private fun targetUnit(
        category: UnitConvert.Category,
        from: UnitConvert.ConvUnit,
        unitLast: String,
    ): UnitConvert.ConvUnit? {
        val saved = unitLast.split(';').firstOrNull { entry ->
            val parts = entry.split('|')
            parts.size == 3 && parts[0] == category.id && parts[1] == from.symbol
        }?.split('|')?.getOrNull(2)
        saved?.let { symbol ->
            category.units.firstOrNull { it.symbol == symbol && it.symbol != from.symbol }
                ?.let { return it }
        }
        unitPartner[from.symbol]?.let { symbol ->
            category.units.firstOrNull { it.symbol == symbol }?.let { return it }
        }
        return category.units.firstOrNull { it.symbol != from.symbol }
    }

    /**
     * A unit by any name the chips understand ("km", "miles", "°F", "light
     * years"), for the AI's converter (#698). Read as the glued form, so the
     * one-letter abbreviations count: a model naming a unit means a unit.
     */
    fun unitNamed(name: String): UnitConvert.ConvUnit? = resolveUnit(name.trim().replace(" ", ""), spaced = false)

    /**
     * A typed unit token → catalog unit. [spaced] is false for the glued
     * "30c" form, which is the only place the one-letter temperature and
     * mass abbreviations are safe — "30 c" is far more likely to be prose.
     */
    private fun resolveUnit(token: String, spaced: Boolean): UnitConvert.ConvUnit? {
        val exact = unitAliases[token]
        val lower = token.lowercase(Locale.ROOT)
        val symbol = exact ?: unitAliases[lower] ?: return null
        if (spaced && lower in spacedUnitBlocklist) return null
        return UnitConvert.categories.firstNotNullOfOrNull { cat ->
            cat.units.firstOrNull { it.symbol == symbol }
        }
    }

    /**
     * Tokens that only count as units when glued to the number. Each is a
     * common English word or an abbreviation short enough to appear mid
     * sentence, and a chip firing on "5 in the box" is worse than missing
     * "5 in" as inches.
     */
    private val spacedUnitBlocklist = setOf(
        "in", "s", "d", "h", "t", "b", "c", "f", "a", "w", "j", "k", "l",
        "pt", "st", "at", "ct", "gon", "bar", "cup", "ton", "turn", "mo", "bit",
    )

    /**
     * Every spelling that maps onto a [UnitConvert] symbol. Keys are matched
     * case-sensitively first (so "MB" beats "mb" → millibar were that ever
     * added) and then lowercased, which is why the odd-cased entries below
     * carry both forms.
     */
    private val unitAliases: Map<String, String> = buildMap {
        fun alias(symbol: String, vararg names: String) {
            put(symbol, symbol)
            names.forEach { put(it, symbol) }
        }
        // Length
        alias("mm", "millimetre", "millimetres", "millimeter", "millimeters")
        alias("cm", "centimetre", "centimetres", "centimeter", "centimeters")
        alias("m", "metre", "metres", "meter", "meters")
        alias("km", "kms", "kilometre", "kilometres", "kilometer", "kilometers")
        alias("in", "inch", "inches")
        alias("ft", "foot", "feet")
        alias("yd", "yds", "yard", "yards")
        alias("mi", "mile", "miles")
        alias("nmi", "nauticalmile", "nauticalmiles")
        alias("µm", "um", "micrometre", "micrometres", "micron", "microns")
        alias("nm", "nanometre", "nanometres", "nanometer", "nanometers")
        alias("ly", "lightyear", "lightyears")
        // Mass
        alias("mg", "milligram", "milligrams")
        alias("g", "gm", "gram", "grams", "gramme", "grammes")
        alias("kg", "kgs", "kilo", "kilos", "kilogram", "kilograms")
        alias("t", "tonne", "tonnes")
        alias("oz", "ounce", "ounces")
        alias("lb", "lbs", "pound", "pounds")
        alias("st", "stone", "stones")
        alias("ton", "tons")
        alias("ct", "carat", "carats")
        // Temperature
        alias("°C", "c", "celsius", "centigrade", "°c")
        alias("°F", "f", "fahrenheit", "°f")
        alias("K", "kelvin")
        // Area
        alias("mm²", "mm2", "sqmm")
        alias("cm²", "cm2", "sqcm")
        alias("m²", "m2", "sqm")
        alias("ha", "hectare", "hectares")
        alias("km²", "km2", "sqkm")
        alias("in²", "in2", "sqin")
        alias("ft²", "ft2", "sqft")
        alias("yd²", "yd2", "sqyd")
        alias("ac", "acre", "acres")
        alias("mi²", "mi2", "sqmi")
        alias("katha", "kathas")
        alias("bigha", "bighas")
        // Volume
        alias("mL", "ml", "millilitre", "millilitres", "milliliter", "milliliters")
        alias("L", "l", "litre", "litres", "liter", "liters")
        alias("cL", "cl", "centilitre", "centilitres", "centiliter", "centiliters")
        alias("m³", "m3")
        alias("tsp", "teaspoon", "teaspoons")
        alias("tbsp", "tablespoon", "tablespoons")
        alias("fl oz", "floz", "fluidounce", "fluidounces")
        alias("cup", "cups")
        alias("pt", "pint", "pints")
        alias("qt", "quart", "quarts")
        alias("gal", "gallon", "gallons")
        alias("in³", "in3")
        alias("ft³", "ft3")
        // Speed
        alias("m/s", "mps")
        alias("km/h", "kmh", "kph", "kmph")
        alias("mph")
        alias("kn", "knot", "knots")
        alias("ft/s", "fps")
        alias("Mach", "mach")
        // Time
        alias("ms", "millisecond", "milliseconds")
        alias("s", "sec", "secs", "second", "seconds")
        alias("min", "mins", "minute", "minutes")
        alias("h", "hr", "hrs", "hour", "hours")
        alias("d", "day", "days")
        alias("wk", "wks", "week", "weeks")
        alias("mo", "month", "months")
        alias("yr", "yrs", "year", "years")
        // Data
        alias("bit", "bits")
        alias("B", "byte", "bytes")
        alias("kB", "kb", "kilobyte", "kilobytes")
        alias("MB", "mb", "megabyte", "megabytes")
        alias("GB", "gb", "gigabyte", "gigabytes")
        alias("TB", "tb", "terabyte", "terabytes")
        alias("KiB", "kib")
        alias("MiB", "mib")
        alias("GiB", "gib")
        alias("TiB", "tib")
        // Energy
        alias("J", "j", "joule", "joules")
        alias("kJ", "kj", "kilojoule", "kilojoules")
        alias("cal", "calorie", "calories")
        alias("kcal", "kilocalorie", "kilocalories")
        alias("Wh", "wh")
        alias("kWh", "kwh")
        alias("BTU", "btu")
        alias("eV", "ev")
        // Power
        alias("W", "w", "watt", "watts")
        alias("kW", "kw", "kilowatt", "kilowatts")
        alias("MW", "mw", "megawatt", "megawatts")
        alias("hp", "horsepower")
        alias("PS")
        // Pressure
        alias("Pa", "pa", "pascal", "pascals")
        alias("kPa", "kpa")
        alias("bar", "bars")
        alias("atm", "atmosphere", "atmospheres")
        alias("psi")
        alias("mmHg", "mmhg", "torr")
        // Angle
        alias("°", "deg", "degree", "degrees")
        alias("rad", "radian", "radians")
        alias("gon", "gradian", "gradians")
        alias("turn", "turns")
        // Frequency
        alias("Hz", "hz", "hertz")
        alias("kHz", "khz")
        alias("MHz", "mhz")
        alias("GHz", "ghz")
        alias("rpm")
        // Fuel economy
        alias("L/100km", "l/100km")
        alias("km/L", "kmpl", "km/l")
        alias("mpg")
    }

    /** The unit each recognised unit converts into unless told otherwise. */
    private val unitPartner: Map<String, String> = mapOf(
        "mm" to "in", "cm" to "in", "m" to "ft", "km" to "mi",
        "in" to "cm", "ft" to "m", "yd" to "m", "mi" to "km", "nmi" to "km",
        "mg" to "g", "g" to "oz", "kg" to "lb", "t" to "kg",
        "oz" to "g", "lb" to "kg", "st" to "kg", "ton" to "t", "ct" to "g",
        "°C" to "°F", "°F" to "°C", "K" to "°C",
        "m²" to "ft²", "ft²" to "m²", "ha" to "ac", "ac" to "ha",
        "km²" to "mi²", "mi²" to "km²", "katha" to "m²", "bigha" to "ac",
        "mL" to "fl oz", "cL" to "fl oz", "L" to "gal", "gal" to "L", "fl oz" to "mL",
        "cup" to "mL", "tsp" to "mL", "tbsp" to "mL", "pt" to "L", "qt" to "L",
        "m/s" to "km/h", "km/h" to "mph", "mph" to "km/h", "kn" to "km/h",
        "ft/s" to "m/s", "Mach" to "km/h",
        "ms" to "s", "s" to "min", "min" to "h", "h" to "min",
        "d" to "h", "wk" to "d", "mo" to "d", "yr" to "d",
        "bit" to "B", "B" to "KiB", "kB" to "MB", "MB" to "GB", "GB" to "MB",
        "TB" to "GB", "KiB" to "kB", "MiB" to "MB", "GiB" to "GB", "TiB" to "TB",
        "J" to "cal", "kJ" to "kcal", "cal" to "J", "kcal" to "kJ",
        "Wh" to "kWh", "kWh" to "Wh", "BTU" to "kJ", "eV" to "J",
        "W" to "hp", "kW" to "hp", "MW" to "kW", "hp" to "kW", "PS" to "kW",
        "Pa" to "psi", "kPa" to "psi", "bar" to "psi", "atm" to "bar",
        "psi" to "bar", "mmHg" to "kPa",
        "°" to "rad", "rad" to "°", "gon" to "°", "turn" to "°",
        "Hz" to "kHz", "kHz" to "MHz", "MHz" to "GHz", "GHz" to "MHz", "rpm" to "Hz",
        "L/100km" to "mpg", "km/L" to "mpg", "mpg" to "L/100km", "mpg UK" to "L/100km",
    )

    // ---- arithmetic ----

    private val CALC_TAIL by releasable { Regex("""(?<![\w.])([\d.,()+\-*/^%×÷−√πePpCc! ]{2,40}?)(=?)\z""") }
    private const val CALC_OPERATORS = "+-*/^%×÷−√!"
    /** What may stand in front of a lone "7!" on its line, next to digits: the parts of other sums. */
    private const val SUM_SIGNS = ".,()+-*/^%×÷−√π!= "
    /** nPr and nCr, the only letters the strip reads as operators. */
    private const val CHOOSE_OPS = "pPcC"
    /** A written date: "12/04/2025", "2025-01-02", "3.4.26". */
    private val DATE_LIKE by releasable { Regex("""^\d{1,4}([/.\-])\d{1,2}\1\d{1,4}$""") }
    /** "12/04" — a zero-padded pair is a date, not a division. */
    private val PADDED_PAIR by releasable { Regex("""^0\d+/\d+$|^\d+/0\d+$""") }

    /**
     * Arithmetic at the cursor. Spaces and "." are part of what a sum may be
     * spelled with, so the leftmost run of sum-shaped characters reaching the
     * cursor often starts inside the *previous* answer: after "12*5=60 5*5="
     * the run is "60 5*5", which parses as nothing. Rather than guess where
     * one sum ends and the next begins, every start the regex offers is tried
     * left to right and the first that reads as a sum wins — so the longest
     * genuine expression is still preferred, and a second sum on the same line
     * is found instead of being shadowed by the first one's result.
     *
     * A start inside a number the engine cannot read, or joined to one by
     * operators, is passed over: see [SplitNumbers].
     */
    private fun detectCalc(tail: String, ctx: Context, text: String = tail): SmartHit? {
        // [tail] is the end of [text]; the link check reads [text] so it can
        // still see a scheme the 48-character window has cut off.
        val offset = text.length - tail.length
        var from = 0
        while (from <= tail.length) {
            val match = CALC_TAIL.find(tail, from) ?: return null
            val start = offset + match.range.first
            if (!insideLink(text, start)) {
                // The match may open with the space before the sum.
                val sum = start + match.value.indexOfFirst { it != ' ' }
                val hit = calcHit(match, ctx, inProse = '!' in match.value && !standsAlone(text, sum))
                if (hit != null && !SplitNumbers.cutBefore(text, sum)) return hit
            }
            from = match.range.first + 1
        }
        return null
    }

    /**
     * What, earlier in the same word, says the digits belong to a link or a
     * path: a scheme, "www.", a domain followed by its path or query, or a
     * letter before a slash. "nature.com/articles/d41586-026-03638-3" ends in
     * a run the sum scanner reads as "026-03638-3", which is part of an
     * address and not a subtraction.
     */
    private val LINK_PREFIX by releasable {
        Regex(
            """://|^www\.|\p{L}[\p{L}\d-]*\.\p{L}{2,}[/:?#]|\p{L}[^/\s]*/""",
            RegexOption.IGNORE_CASE,
        )
    }

    /** True when the word holding [start] in [text] reads as a link before it. */
    private fun insideLink(text: String, start: Int): Boolean {
        var wordStart = start
        while (wordStart > 0 && !text[wordStart - 1].isWhitespace()) wordStart--
        return wordStart < start && LINK_PREFIX.containsMatchIn(text.substring(wordStart, start))
    }

    /**
     * Whether a sum at [at] of [text] stands by itself: nothing but numbers
     * and signs before it on its line, and none of them right up against it,
     * since the "04!" of "12/04!" is only the end of something else.
     */
    private fun standsAlone(text: String, at: Int): Boolean {
        var i = at - 1
        if (i >= 0 && !text[i].isWhitespace() && text[i] != '(' && text[i] != '=') return false
        while (i >= 0 && !breaksLine(text[i])) {
            if (!text[i].isDigit() && text[i] !in SUM_SIGNS) return false
            i--
        }
        return true
    }

    /** [inProse] is whether the sum does not [standsAlone], where its "!" may end a sentence. */
    private fun calcHit(match: MatchResult, ctx: Context, inProse: Boolean): SmartHit? {
        val explicit = match.groupValues[2] == "="
        val raw = match.groupValues[1]
        val expression = raw.trim()
        // Three characters is the shortest real sum ("1+1"); a root and a
        // factorial say what they are in two ("√9", "7!").
        if (expression.length < 3 && '√' !in expression && '!' !in expression) return null
        if (!looksLikeArithmetic(expression, explicit, inProse)) return null

        val value = runCatching { CalcEngine.evaluate(expression, ctx.degrees) }.getOrNull() ?: return null
        if (value.isNaN() || value.isInfinite()) return null
        val result = CalcEngine.format(value, ctx.precision)
        // "5" evaluating to "5" is not an answer worth a chip.
        if (result == expression.replace(" ", "")) return null

        // The narrow tier keeps two decimals; "~" says it is a preview and
        // the tap still inserts the full-precision answer.
        val short = CalcEngine.format(value, 2)
        val tiers = buildList {
            add(ChipTier(expression, result))
            if (short != result) add(ChipTier(expression, "~$short"))
        }

        return SmartHit(
            kind = Kind.CALC,
            query = expression,
            result = result,
            insert = result,
            // A typed "=" is the user asking for the answer to follow it,
            // so the chip appends instead of swallowing what they wrote.
            // Otherwise the span covers the expression *as typed* — leading
            // whitespace is not part of it, trailing whitespace is, or
            // "12*4 " would delete four characters ending in the space and
            // leave the 1 behind.
            replaceSpan = if (explicit) 0 else raw.trimStart().length,
            tool = ToolbarTool.CALCULATOR,
            prefill = ToolPrefill.Calc(expression),
            tiers = tiers.grouped(ctx),
            other = otherAnswer(raw, result, explicit),
        )
    }

    // ---- sums with units ----

    /**
     * A run that starts with a number and holds letters: "3 km/h * 20 min",
     * "5 ft + 30 cm -> m", optionally closed by "=". [CalcRouting.routeChip]
     * decides which of these are sums at all.
     */
    private val NUMBAT_TAIL by releasable { Regex("""(?<![\w.,])([(\d][\d.,()+\-*/^×÷−·→>²³µ°\s\p{L}]{2,60}?)(=?)\z""") }

    /**
     * A sum with units at the cursor, answered by Numbat. Like [detectCalc],
     * every start the pattern offers is tried left to right, so prose before
     * the sum ("it is 5 then 3 km/h * 20 min") falls away, Numbat refusing
     * each start that is not one. Only quantities make a chip: a date or a
     * string at the end of a sentence was not asked for.
     */
    private fun detectNumbat(tail: String, ctx: Context, lookup: NumbatLookup, text: String): SmartHit? {
        val offset = text.length - tail.length
        var from = 0
        while (from <= tail.length) {
            val match = NUMBAT_TAIL.find(tail, from) ?: return null
            from = match.range.first + 1
            if (insideLink(text, offset + match.range.first)) continue
            val raw = match.groupValues[1]
            // The pattern's `\s` takes line breaks too. One after the sum would
            // be deleted with it, and no sum runs over one.
            if (raw.any(::breaksLine)) continue
            val expression = raw.trim()
            if (CalcRouting.routeChip(expression, ctx.degrees) != CalcRouting.Route.NUMBAT) continue
            // Numbat reads "1,500 m" whole. This is what is left of a number it
            // can't read, such as the "000 m + 2 km" of "1'000 m + 2 km".
            if (SplitNumbers.cutBefore(text, offset + match.range.first)) continue
            // Still loading: nothing more to try until it is ready.
            val outcome = lookup.answer(CalcRouting.forNumbat(expression)) ?: return null
            val answer = outcome as? Numbat.Outcome.Answer ?: continue
            if (!answer.isQuantity) continue
            val value = answer.value ?: continue
            val result = Numbat.format(answer, ctx.precision)
            // "3 km/h" coming back as "3 km/h" is not an answer.
            if (result.replace(" ", "") == expression.replace(" ", "")) continue
            val unit = if (answer.unit.isEmpty()) "" else " ${answer.unit}"
            val short = CalcEngine.format(value, 2) + unit
            val explicit = match.groupValues[2] == "="
            return SmartHit(
                kind = Kind.CALC,
                query = expression,
                result = result,
                insert = result,
                // As for arithmetic: a typed "=" appends, and otherwise the
                // span is the sum as typed, trailing space included.
                replaceSpan = if (explicit) 0 else raw.trimStart().length,
                tool = ToolbarTool.CALCULATOR,
                prefill = ToolPrefill.Calc(expression),
                other = otherAnswer(raw, result, explicit),
                tiers = buildList {
                    add(ChipTier(expression, result))
                    if (short != result) add(ChipTier(expression, "~$short"))
                },
            )
        }
        return null
    }

    /** Whether [c] is one of the line breaks `$` matches in front of, in Java's regexes or in Android's. */
    private fun breaksLine(c: Char): Boolean = c in '\n'..'\r' || c == '\u0085' || c == '\u2028' || c == '\u2029'

    // ---- plain numbers ----

    /**
     * Shorter than this and there is nothing to offer: four digits is far more
     * often a year than an amount, and three digits group to themselves.
     */
    private const val MIN_GROUPED = 5

    /**
     * Longer than this the digits have stopped being a quantity — card
     * numbers, account numbers and IMEIs run past anything anyone types as a
     * number they mean to read.
     */
    private const val MAX_GROUPED = 15

    /**
     * What may sit immediately left of the run, besides a space or the start
     * of the field. Anything else — a letter, ".", "+", "-", "/", ":", "#",
     * or a separator from a number that is already grouped — means the digits
     * belong to a phone number, a date, a version, a ratio or an identifier,
     * none of which wants punctuation.
     */
    private const val NUMBER_OPENERS = "([{\"'“‘"

    /** The value of [c] as a digit, ASCII or in [glyphs], or -1 for anything else. */
    private fun digitValue(c: Char, glyphs: String?): Int = when {
        c in '0'..'9' -> c - '0'
        glyphs != null -> glyphs.indexOf(c)
        else -> -1
    }

    /** ASCII digits in [text] rewritten as [glyphs]; everything else survives. */
    private fun mapToGlyphs(text: String, glyphs: String): String =
        buildString(text.length) {
            for (c in text) append(if (c in '0'..'9') glyphs[c - '0'] else c)
        }

    /**
     * A long run of bare digits, offered back grouped: "1234567" → "1,234,567",
     * or "12,34,567" where people count in lakh and crore (see [NumberGroups]).
     *
     * Only the digits at the cursor count, so the chip follows the number as it
     * is typed; a decimal point that has already been typed carries its
     * fraction through untouched. The guards are all about *not* firing —
     * a keyboard that offers to punctuate phone numbers is worse than one that
     * offers nothing.
     */
    private fun detectNumber(tail: String, ctx: Context): SmartHit? {
        // Read char by char, so a system outside the BMP (Warang Citi) is left
        // out: its digits are not offered back, ASCII ones still are.
        val glyphs = ctx.numberDigits?.takeIf { it.length == 10 }
        fun digitsLeftOf(index: Int): Int {
            var i = index
            while (i > 0 && digitValue(tail[i - 1], glyphs) >= 0) i--
            return i
        }

        val trailing = digitsLeftOf(tail.length)
        // "1234567.89": group the integer half, keep the rest as typed. The
        // point needs a digit on both sides, or "3.14159" would read as a
        // fraction of a three.
        val decimal = trailing in 2 until tail.length && tail[trailing - 1] == '.'
        val fraction = if (decimal) tail.substring(trailing) else ""
        val end = if (decimal) trailing - 1 else tail.length
        val start = if (decimal) digitsLeftOf(end) else trailing
        val run = tail.substring(start, end)
        if (run.length !in MIN_GROUPED..MAX_GROUPED) return null
        // A leading zero marks an identifier — a phone number, an account, a
        // PIN — and never an amount.
        if (digitValue(run[0], glyphs) == 0) return null
        val opener = tail.getOrNull(start - 1)
        if (opener != null && !opener.isWhitespace() && opener !in NUMBER_OPENERS) return null

        val ascii = buildString(run.length) { for (c in run) append('0' + digitValue(c, glyphs)) }
        val style = NumberGroups.styleFor(ctx.numberGrouping, ctx.numberLocale)
        val grouped = NumberGroups.group(ascii, style)
        if (grouped == ascii) return null

        val asciiFraction = if (decimal) {
            "." + buildString(fraction.length) {
                for (c in fraction) append('0' + digitValue(c, glyphs))
            }
        } else {
            ""
        }
        val typedTail = if (decimal) ".$fraction" else ""
        // The answer comes back in the digits that were *typed*, not in the
        // ones the language would draw: the same keyboard commits ASCII in a
        // numeric field and Bangla digits in a message.
        val shown = glyphs
            ?.takeIf { run[0] !in '0'..'9' }
            ?.let { mapToGlyphs(grouped, it) }
            ?: grouped
        val result = shown + typedTail
        val query = run + typedTail
        return SmartHit(
            kind = Kind.NUMBER,
            query = query,
            result = result,
            insert = result,
            replaceSpan = query.length,
            tool = ToolbarTool.CALCULATOR,
            prefill = ToolPrefill.Calc(ascii + asciiFraction),
        )
    }

    /**
     * Filters the many number-and-punctuation runs that are not sums.
     * A trailing "=" is taken as the user explicitly asking, and skips the
     * ambiguity checks below. [inProse] is as for [calcHit].
     */
    private fun looksLikeArithmetic(expression: String, explicit: Boolean, inProse: Boolean): Boolean {
        val compact = expression.replace(" ", "")
        if (compact.isEmpty()) return false
        if (!compact.last().let { it.isDigit() || it == ')' || it == '%' || it == '!' || it == 'π' || it == 'e' }) {
            return false
        }
        if (!compact.first().let { it.isDigit() || it == '(' || it == '-' || it == '√' || it == 'π' }) {
            return false
        }
        // nPr and nCr only count glued between two digits — "5p3". Spread
        // out ("page 5 c 2") or up against anything else it is prose that
        // happens to hold a number, so the whole reading is dropped.
        if (expression.any { it in CHOOSE_OPS }) {
            val glued = expression.indices.filter { expression[it] in CHOOSE_OPS }.all { index ->
                index > 0 && expression[index - 1].isDigit() &&
                    expression.getOrNull(index + 1)?.isDigit() == true
            }
            if (!glued) return false
        }

        // A sign at the very front is part of the number, not a sum — but a
        // leading root is the whole point of "√9".
        val operators = compact.filterIndexed { index, c ->
            c in CHOOSE_OPS || c in CALC_OPERATORS && (index > 0 || c == '√')
        }
        if (operators.isEmpty()) return false
        if (compact.count { it.isDigit() } < 2 && compact.none { it in "√π!" }) return false
        if (explicit) return true

        // A "!" is a factorial in "7!" and the end of a sentence in "I am
        // 7!" (#1536). Where it could be either, words on the line before it
        // say it is the sentence. Two at the end are only ever for emphasis.
        val bangs = compact.length - compact.trimEnd('!').length
        val calm = compact.dropLast(bangs)
        if (bangs > 1) return false
        if (inProse && (operators.all { it == '!' } || bangs == 1 && '!' !in calm)) return false

        // "100%" is how people write a percentage, not a request to divide
        // it by a hundred. Infix "%" still counts, as does "50%+10".
        if (operators == "%" && compact.endsWith("%")) return false

        // A whole date is never a sum, and neither is the zero-padded half of
        // one: "12/04" is December. A plain "1/2" is a half, though, so an
        // unpadded pair earns its chip.
        if (DATE_LIKE.matches(calm)) return false
        if (PADDED_PAIR.matches(calm)) return false

        // Plain numbers with nothing but dashes between them are often not a
        // subtraction at all.
        val joins = operators.trimEnd('!')
        if (joins.isNotEmpty() && joins.all { it == '-' }) {
            val parts = calm.split('-')
            if (parts.all { it.isNotEmpty() && it.all(Char::isDigit) }) {
                val spaced = SPACED_DASH.findAll(expression).count() == parts.size - 1
                if (dashedNumbers(parts, spaced)) return false
            }
        }
        return true
    }

    /** A dash with a space on each side, the way a sum is spaced and a phone number is not. */
    private val SPACED_DASH by releasable { Regex(" - ") }

    /**
     * Whether [parts], numbers joined by dashes, read as something other than
     * a subtraction: a month (2024-07), a season (2024-25), a run of years
     * (2020-2024) or a phone number (555-1234). Dashes typed with a space on
     * each side ([spaced]) are a sum, the run of years aside.
     */
    private fun dashedNumbers(parts: List<String>, spaced: Boolean): Boolean {
        if (parts.size == 2) {
            val (left, right) = parts
            if (parts.any { it.length > 1 && it[0] == '0' }) return true
            if (isYear(left) && isYear(right) && left < right) return true
            if (spaced) return false
            if (isYear(left) && right.length <= 2) return true
        } else if (spaced) {
            return false
        }
        return dashedPhone(parts)
    }

    private fun isYear(digits: String): Boolean = digits.length == 4 && (digits.startsWith("19") || digits.startsWith("20"))

    /**
     * How a number is written without its area code in the countries that put
     * one dash in it, by dial code: the digits before the dash and after it.
     */
    private val LOCAL_PHONE_SHAPES: Map<String, Set<Pair<Int, Int>>> = mapOf(
        "1" to setOf(3 to 4),
        "52" to setOf(3 to 4, 4 to 4),
        "54" to setOf(3 to 4, 4 to 4),
        "55" to setOf(4 to 4, 5 to 4),
        "57" to setOf(3 to 4),
        "58" to setOf(3 to 4),
        "63" to setOf(3 to 4, 4 to 4),
        "81" to setOf(3 to 4, 4 to 4),
        "82" to setOf(3 to 4, 4 to 4),
        "886" to setOf(3 to 4, 4 to 4),
        "972" to setOf(3 to 4),
    )

    /** From this many digits a real number may well be written without its leading 0: India's 98765-43210. */
    private const val PHONE_WITHOUT_TRUNK_DIGITS = 9

    /**
     * Whether dashed [parts] are a phone number where the phone is. 466-4565
     * is one in the United States and a subtraction in Bangladesh, where no
     * number is written that way, so the numbering plan of the phone's country
     * decides. With no country to go by, four digits on either side are enough.
     */
    private fun dashedPhone(parts: List<String>): Boolean {
        val longest = parts.maxOf { it.length }
        if (parts.size == 2 && longest < 4) return false
        val region = PhoneNumbers.defaultRegion
        val plan = region?.let { PhoneNumbers.metadata()?.plan(it) } ?: return parts.size == 2
        if (parts.size == 2 && (parts[0].length to parts[1].length) in LOCAL_PHONE_SHAPES[plan.countryCode].orEmpty()) return true
        val digits = parts.sumOf { it.length }
        return (plan.nationalPrefix.isEmpty() || digits >= PHONE_WITHOUT_TRUNK_DIGITS) &&
            PhoneNumbers.isValid(parts.joinToString(""), region)
    }

    // ---- spoken arithmetic ----

    /** "15% of 200", "15% tip on 4500" — a share of an amount. */
    private val PERCENT_OF by releasable {
        Regex(
            """(?<![\w.,])($NUM)\s?%\s(?:tip\s)?(?:of|on)\s($NUM)\z""",
            RegexOption.IGNORE_CASE,
        )
    }

    /** "20% off 1500" — the amount after the discount. */
    private val PERCENT_OFF by releasable {
        Regex(
            """(?<![\w.,])($NUM)\s?%\soff\s(?:of\s)?($NUM)\z""",
            RegexOption.IGNORE_CASE,
        )
    }

    /** "split 4500 between 3", "split 4500 3 ways", "4500 split 3 ways". */
    private val SPLIT_LEAD by releasable {
        Regex(
            """(?<![\p{L}])split\s($NUM)\s(?:(?:between|among|by)\s)?($NUM)(?:\s?(?:ways|people|persons|friends))?\z""",
            RegexOption.IGNORE_CASE,
        )
    }
    private val SPLIT_TRAIL by releasable {
        Regex(
            """(?<![\w.,])($NUM)\ssplit\s(?:(?:between|among|by)\s)?($NUM)(?:\s?(?:ways|people|persons|friends))?\z""",
            RegexOption.IGNORE_CASE,
        )
    }

    /**
     * The arithmetic people write as prose rather than as a sum: percentages
     * of an amount, discounts, and bills split between friends. Same chip as
     * [detectCalc]; only the trigger's spelling differs, so the calculator
     * still opens with an equivalent expression.
     */
    private fun detectCalcPhrase(tail: String, ctx: Context): SmartHit? {
        data class Phrase(val expression: String, val value: Double, val span: Int)

        val hit = run {
            PERCENT_OF.find(tail)?.let { m ->
                val p = parseNumber(m.groupValues[1]) ?: return@run null
                val base = parseNumber(m.groupValues[2]) ?: return@run null
                return@run Phrase("${digits(p)}/100*${digits(base)}", p / 100 * base, m.value.length)
            }
            PERCENT_OFF.find(tail)?.let { m ->
                val p = parseNumber(m.groupValues[1]) ?: return@run null
                val base = parseNumber(m.groupValues[2]) ?: return@run null
                return@run Phrase(
                    "${digits(base)}-${digits(p)}/100*${digits(base)}",
                    base - p / 100 * base,
                    m.value.length,
                )
            }
            val split = SPLIT_LEAD.find(tail) ?: SPLIT_TRAIL.find(tail) ?: return@run null
            val total = parseNumber(split.groupValues[1]) ?: return@run null
            val parts = parseNumber(split.groupValues[2]) ?: return@run null
            if (parts == 0.0) return@run null
            Phrase("${digits(total)}/${digits(parts)}", total / parts, split.value.length)
        } ?: return null

        if (hit.value.isNaN() || hit.value.isInfinite()) return null
        val result = CalcEngine.format(hit.value, ctx.precision)
        val query = tail.takeLast(hit.span)
        val short = CalcEngine.format(hit.value, 2)
        return SmartHit(
            kind = Kind.CALC,
            query = query,
            result = result,
            insert = result,
            replaceSpan = hit.span,
            tool = ToolbarTool.CALCULATOR,
            prefill = ToolPrefill.Calc(hit.expression),
            tiers = buildList {
                add(ChipTier(query, result))
                if (short != result) add(ChipTier(query, "~$short"))
            },
        )
    }

    /** A parsed amount back as plain digits for a calculator expression. */
    private fun digits(value: Double): String = CalcEngine.format(value, 8)

    // ---- dates ----

    private fun detectDate(tail: String, ctx: Context): SmartHit? {
        if (ctx.todayJdn <= 0 || !toolOn(ToolbarTool.CALENDAR, ctx)) return null
        val d = DateSuggest.find(tail, ctx.todayJdn, ctx.dateLanguages)
            ?: (if (ctx.dateWords) DateWords.find(tail, ctx.todayJdn, ctx.nowMinute, ctx.hour24) else null)
            ?: DateWords.aheadByDefault(tail, ctx.todayJdn)
            ?: return null
        val date = CalendarSystems.jdnToGregorian(d.jdn)
        // The user's own format, when one is set and reads (#1089): it is both
        // what the chip shows and what a tap writes. A date format has no
        // time in it, so a phrase that means an hour keeps its own wording.
        val formats = if (d.timed) emptyList() else ctx.dateFormats
        val own = ownDate(d.jdn, formats, ctx)
        return SmartHit(
            kind = Kind.DATE,
            query = d.phrase,
            result = own ?: d.display,
            // "next friday" becomes "next friday (21 Aug)": the phrase stays —
            // it is what the recipient reads — and the date it means lands
            // beside it.
            insert = "${d.phrase} (${own ?: d.annotation})",
            replaceSpan = tail.length - d.start,
            tool = ToolbarTool.CALENDAR,
            prefill = ToolPrefill.Calendar(date.year, date.month, date.day),
            tiers = if (own != null) {
                listOf(ChipTier(d.phrase, own))
            } else {
                listOf(ChipTier(d.phrase, d.display), ChipTier(d.phrase, d.annotation))
            },
            moreFormats = formats.size > 1,
        )
    }

    /** [jdn] in the user's own format, or null without one that reads. */
    private fun ownDate(jdn: Long, formats: List<String>, ctx: Context): String? =
        if (formats.isEmpty()) null else DateSuggest.format(jdn, formats[ctx.dateFormatStep.mod(formats.size)])

    /**
     * A unit chip's [hit] that is a span of time. "in 3 days" says which day,
     * so the date answers it; a bare "2 days" keeps its hours, and with
     * [Context.dateWords] the day that far from now is a part of its own on
     * the same chip (#413).
     */
    private fun spanHit(hit: SmartHit, tail: String, ctx: Context): SmartHit {
        if ((hit.prefill as? ToolPrefill.Units)?.category != UnitConvert.TIME || !ctx.dateChips) return hit
        val date = detectDate(tail, ctx)
        if (date != null && date.replaceSpan > hit.replaceSpan) return date
        if (!ctx.dateWords || ctx.todayJdn <= 0 || !toolOn(ToolbarTool.CALENDAR, ctx)) return hit
        val d = DateWords.ahead(tail, ctx.todayJdn) ?: return hit
        val own = ownDate(d.jdn, ctx.dateFormats, ctx)
        return hit.copy(
            other = OtherAnswer(own ?: d.display, "${d.phrase} (${own ?: d.annotation})", tail.length - d.start),
        )
    }

    // ---- weather ----

    private val WEATHER_PHRASE by releasable {
        Regex(
            "(?:will it rain|is it (?:going to |gonna )?rain(?:ing)?|gonna rain|" +
                "how(?:'s| is) the weather|hows the weather|what(?:'s| is) the weather(?: like)?|" +
                "how (?:hot|cold|warm) is it(?: outside)?|" +
                "temperature (?:outside|now|today|tomorrow)|chance of rain)" +
                "(?:\\s(?:today|tomorrow|tonight))?\\s?\\??$",
            RegexOption.IGNORE_CASE,
        )
    }

    /**
     * A question the weather tool can answer on the spot. The chip never
     * types into the field on its own — the question was probably meant for
     * the person on the other end — so a tap opens the tool instead, and the
     * answer sits on the strip for the asker meanwhile.
     */
    private fun detectWeather(tail: String, ctx: Context): SmartHit? {
        if (!toolOn(ToolbarTool.WEATHER, ctx)) return null
        val match = WEATHER_PHRASE.find(tail) ?: return null
        val query = match.value.trimEnd(' ', '?')
        val tomorrow = match.value.lowercase(Locale.ROOT).contains("tomorrow")
        val info = ctx.weather ?: return if (ctx.weatherAvailable) {
            SmartHit(
                kind = Kind.WEATHER, query = query, result = null, insert = null,
                replaceSpan = 0, tool = ToolbarTool.WEATHER, prefill = null,
                pending = true, pendingWeather = true, awaitingTap = ctx.weatherOnTap,
            )
        } else {
            null
        }

        val unit = if (ctx.weatherFahrenheit) "°F" else "°C"
        fun deg(celsius: Double) = "${WeatherClient.toDisplay(celsius, ctx.weatherFahrenheit)}"
        val tiers: List<ChipTier>
        if (tomorrow) {
            val high = info.tomorrowHighC ?: return null
            val low = info.tomorrowLowC ?: return null
            val emoji = WeatherClient.emoji(info.tomorrowCode ?: info.weatherCode, isDay = true)
            val range = "${deg(low)}–${deg(high)}$unit"
            val rain = info.tomorrowPrecipProbabilityPercent?.takeIf { it >= 0 }
            tiers = buildList {
                add(ChipTier("$query?", "$emoji $range" + (rain?.let { " · ☔$it%" }.orEmpty())))
                add(ChipTier("$query?", "$emoji $range"))
            }
        } else {
            val emoji = WeatherClient.emoji(info.weatherCode, info.isDay)
            val now = "${deg(info.temperatureC)}$unit"
            val range = "${deg(info.lowC)}–${deg(info.highC)}$unit"
            val rain = info.precipProbabilityPercent.takeIf { it >= 0 }
            tiers = buildList {
                add(ChipTier("$query?", "$emoji $now · $range" + (rain?.let { " · ☔$it%" }.orEmpty())))
                add(ChipTier("$query?", "$emoji $now · $range"))
                add(ChipTier("$query?", "$emoji $now"))
            }
        }
        return SmartHit(
            kind = Kind.WEATHER,
            query = query,
            result = tiers.first().result,
            insert = null,
            replaceSpan = 0,
            tool = ToolbarTool.WEATHER,
            prefill = null,
            tiers = tiers,
        )
    }

    // ---- lookups ----

    // Each lookup pattern below is costly for its \p{L} classes (17-25 KB)
    // and runs on every keystroke, so it waits behind a cheap pattern (about
    // 2 KB) cut out of its own text with the same flags: whatever the whole
    // pattern matches contains a match of the part, so the part finding
    // nothing means the whole would have found nothing too.
    private const val DEFINE_LEAD = """(?:define|definition of|meaning of)\s+"""
    private const val WHAT_MEAN_END = """\s+mean\s?\??$"""
    private const val WIKI_LEAD = """(?:who (?:is|was)|what (?:is|are)|tell me about)\s+"""
    private val DEFINE_SEEN by releasable { Regex(DEFINE_LEAD, RegexOption.IGNORE_CASE) }
    private val WHAT_MEAN_SEEN by releasable { Regex(WHAT_MEAN_END, RegexOption.IGNORE_CASE) }
    private val WIKI_SEEN by releasable { Regex(WIKI_LEAD, RegexOption.IGNORE_CASE) }
    private val DEFINE_TAIL by releasable {
        Regex(
            """(?<![\p{L}])""" + DEFINE_LEAD + """([\p{L}]{2,24})\s?\??$""",
            RegexOption.IGNORE_CASE,
        )
    }
    private val WHAT_MEAN_TAIL by releasable {
        Regex(
            """(?<![\p{L}])what does\s+([\p{L}]{2,24})""" + WHAT_MEAN_END,
            RegexOption.IGNORE_CASE,
        )
    }
    private val WIKI_TAIL by releasable {
        Regex(
            """(?<![\p{L}])""" + WIKI_LEAD + """([\p{L}][\p{L} .'\-]{1,40}?)\s?\??$""",
            RegexOption.IGNORE_CASE,
        )
    }

    /**
     * Words a "what is …" has not finished saying yet. Not stopwords in
     * general — only the ones that read as the start of a longer phrase, so
     * the chip waits for the noun instead of offering to look up "the".
     */
    private val lookupNoise = setOf(
        "the", "a", "an", "it", "this", "that", "your", "my", "his", "her",
        "their", "our", "its", "up", "so", "he", "she", "you", "there",
    )

    /**
     * A typed question with a term in it: the dictionary forms first since
     * they are more specific, then the encyclopedia ones. The chip never eats
     * the question — it may well be meant for the other person — it just
     * offers the lookup alongside.
     */
    private fun detectLookup(tail: String, ctx: Context): SmartHit? {
        val dictOn = toolOn(ToolbarTool.DICTIONARY, ctx)
        if (dictOn) {
            val word = (if (DEFINE_SEEN.containsMatchIn(tail)) DEFINE_TAIL.find(tail) else null)?.groupValues?.get(1)
                ?: (if (WHAT_MEAN_SEEN.containsMatchIn(tail)) WHAT_MEAN_TAIL.find(tail) else null)?.groupValues?.get(1)
            if (word != null && word.lowercase(Locale.ROOT) !in lookupNoise) {
                return lookupHit(ToolbarTool.DICTIONARY, word)
            }
        }
        if (toolOn(ToolbarTool.WIKIPEDIA, ctx)) {
            val term = (if (WIKI_SEEN.containsMatchIn(tail)) WIKI_TAIL.find(tail) else null)?.groupValues?.get(1)?.trim()
            if (term != null && term.length >= 3 &&
                term.last().isLetter() &&
                term.lowercase(Locale.ROOT) !in lookupNoise &&
                term.count { it == ' ' } <= 3
            ) {
                return lookupHit(ToolbarTool.WIKIPEDIA, term)
            }
        }
        return null
    }

    private fun lookupHit(tool: ToolbarTool, term: String): SmartHit = SmartHit(
        kind = Kind.LOOKUP,
        query = term,
        result = null,
        insert = null,
        replaceSpan = 0,
        tool = tool,
        prefill = ToolPrefill.Lookup(term),
    )

    // ---- intents ----

    private val TRANSLATE_TAIL by releasable {
        Regex(
            "(?:how do (?:you|i) say|translate (?:this|it)|" +
                "in (?:english|bengali|bangla|hindi|urdu|arabic|spanish|french|german|" +
                "chinese|japanese|korean|italian|portuguese|russian|turkish))\\s?\\??$",
            RegexOption.IGNORE_CASE,
        )
    }

    /** The language names [TRANSLATE_TAIL] knows, as the translator's codes. */
    private val TRANSLATE_LANGUAGES = mapOf(
        "english" to "en", "bengali" to "bn", "bangla" to "bn", "hindi" to "hi", "urdu" to "ur",
        "arabic" to "ar", "spanish" to "es", "french" to "fr", "german" to "de", "chinese" to "zh",
        "japanese" to "ja", "korean" to "ko", "italian" to "it", "portuguese" to "pt",
        "russian" to "ru", "turkish" to "tr",
    )

    /** How much text before a hint the translator is handed; a paragraph, not a document. */
    private const val TRANSLATE_PREFILL_MAX = 500

    /**
     * What the translator opens on for a [TRANSLATE_TAIL] hit (#1139): the
     * line before the hint, and the language the hint named. Null when the
     * hint stands alone, with nothing before it to translate.
     */
    private fun translatePrefill(tail: String, hit: MatchResult): ToolPrefill.Translate? {
        val before = tail.substring(0, hit.range.first)
        val line = before.substringAfterLast('\n')
        val text = line.trimEnd()
        if (text.isBlank() || text.length > TRANSLATE_PREFILL_MAX) return null
        val named = hit.value.trim().trimEnd('?').trim().lowercase(Locale.ROOT)
            .takeIf { it.startsWith("in ") }?.removePrefix("in ")?.trim()
        val hintLength = tail.length - text.length - (before.length - line.length)
        return ToolPrefill.Translate(
            text = text.trimStart(),
            target = named?.let { TRANSLATE_LANGUAGES[it] },
            textLength = text.trimStart().length,
            hintLength = hintLength,
        )
    }

    /**
     * Words that come before a place (#350): "I'm at", "my location". The chip
     * opens the Location tool and keeps what was typed, so the place goes in
     * after the words.
     */
    /**
     * A sentence that reads like a command for the house, from its verb to the
     * end of the typed text. Only the common verbs, and only with a target
     * after them: "turn" alone is not a command.
     */
    private val HA_TAIL by releasable {
        Regex(
            """(?i)\b(?:(?:turn|switch|put|set)\s+(?:on|off)\s+(?:the\s+)?\S.*|(?:turn|switch|set)\s+(?:the\s+)?\S.*\s+(?:on|off|to\s+\S.*)|dim\s+(?:the\s+)?\S.*|(?:lock|unlock)\s+(?:the\s+)?\S.*|(?:open|close)\s+(?:the\s+)?(?:garage|blinds?|curtains?|shutters?|gate|door)\b.*|start\s+(?:the\s+)?(?:vacuum|robot|cleaning)\b.*|(?:play|pause|resume|stop)\s+(?:the\s+)?(?:music|tv|radio|speaker|player)\b.*|(?:arm|disarm)\s+(?:the\s+)?(?:alarm|house|home)\b.*)$""",
        )
    }
    private const val HA_MIN_LENGTH = 8

    // The place and song phrases cost 69 KB each for one [^\p{L}] at their
    // front, and run on every keystroke while their tool is on. The rest of
    // each pattern, with the same flags, costs 5-6 KB and has to match the end
    // of the text before the whole could, so it goes first (see DEFINE_LEAD).
    private const val LOCATION_PHRASE =
        "(?:i'?m at|i am at|i'?m here|i am here|my (?:current )?location|where i am|" +
            "(?:send|share|here'?s|here is) (?:you )?my (?:current )?location)\\s?[:?!.]?$"
    private const val MUSIC_PHRASE =
        "(?:what(?:'?s| is) (?:this|that) (?:song|track|tune|music)|what song is (?:this|that|playing)|" +
            "which song is (?:this|that|playing)|name (?:this|that) (?:song|tune)|shazam (?:this|it))\\s?[:?!.]?$"
    private val LOCATION_SEEN by releasable { Regex(LOCATION_PHRASE, RegexOption.IGNORE_CASE) }
    private val MUSIC_SEEN by releasable { Regex(MUSIC_PHRASE, RegexOption.IGNORE_CASE) }

    private val LOCATION_TAIL by releasable { Regex("(?:^|[^\\p{L}])" + LOCATION_PHRASE, RegexOption.IGNORE_CASE) }

    /** "what song is this", "what's this song", "name that tune": the Music ID tool, keeping the words. */
    private val MUSIC_TAIL by releasable { Regex("(?:^|[^\\p{L}])" + MUSIC_PHRASE, RegexOption.IGNORE_CASE) }

    /** A celebratory phrase → the search the GIF panel opens on. */
    private val gifPhrases: List<Pair<String, String>> = listOf(
        "happy birthday" to "happy birthday",
        "hbd" to "happy birthday",
        "শুভ জন্মদিন" to "happy birthday",
        "happy anniversary" to "happy anniversary",
        "congratulations" to "congratulations",
        "congrats" to "congratulations",
        "অভিনন্দন" to "congratulations",
        "well done" to "well done",
        "good luck" to "good luck",
        "get well soon" to "get well soon",
        "happy new year" to "happy new year",
        "merry christmas" to "merry christmas",
        "eid mubarak" to "eid mubarak",
        "ঈদ মোবারক" to "eid mubarak",
    )

    /**
     * Text that sounds like a job a tool does: "how do you say" for the
     * translator, a celebration for the GIF search. Both keep what was
     * typed — the chip is a door, not an autocorrect.
     */
    private fun detectIntent(tail: String, ctx: Context): SmartHit? {
        if (ctx.gifChips) {
            // Trailing punctuation and emoji off first: "congrats!! 🎉" still
            // ends in a celebration.
            val trimmed = tail.trimEnd { !it.isLetter() }
            val lower = trimmed.lowercase(Locale.ROOT)
            for ((phrase, search) in gifPhrases) {
                if (!lower.endsWith(phrase)) continue
                val start = trimmed.length - phrase.length
                if (start > 0 && trimmed[start - 1].isLetter()) continue
                val tool = when {
                    toolOn(ToolbarTool.GIF, ctx) -> ToolbarTool.GIF
                    toolOn(ToolbarTool.STICKER, ctx) -> ToolbarTool.STICKER
                    else -> continue
                }
                return intentHit(tool, phrase, ToolPrefill.Gif(search))
            }
        }
        if (toolOn(ToolbarTool.TRANSLATE, ctx)) {
            TRANSLATE_TAIL.find(tail)?.let {
                return intentHit(ToolbarTool.TRANSLATE, it.value.trimEnd(' ', '?'), translatePrefill(tail, it))
            }
        }
        if (toolOn(ToolbarTool.LOCATION, ctx)) {
            // Straight quotes and curly ones both: phones type ’ in "I’m".
            val said = tail.replace('’', '\'')
            (if (LOCATION_SEEN.containsMatchIn(said)) LOCATION_TAIL.find(said) else null)?.let {
                return intentHit(ToolbarTool.LOCATION, it.value.trimStart { c -> !c.isLetter() }.trimEnd(' ', '?', '!', '.', ':'))
            }
        }
        if (toolOn(ToolbarTool.MUSIC_ID, ctx)) {
            val said = tail.replace('’', '\'')
            (if (MUSIC_SEEN.containsMatchIn(said)) MUSIC_TAIL.find(said) else null)?.let {
                return intentHit(ToolbarTool.MUSIC_ID, it.value.trimStart { c -> !c.isLetter() }.trimEnd(' ', '?', '!', '.', ':'))
            }
        }
        if (ctx.haReady && toolOn(ToolbarTool.HOME_ASSISTANT, ctx)) {
            // "turn off the kitchen lights", "dim the bedroom to 30%", "lock the front door":
            // the sentence goes to Assist as typed, which resolves the names itself.
            HA_TAIL.find(tail)?.let {
                val sentence = it.value.trim().trimEnd('.', '!', '?', ' ')
                if (sentence.length >= HA_MIN_LENGTH) return intentHit(ToolbarTool.HOME_ASSISTANT, sentence, ToolPrefill.Assist(sentence))
            }
        }
        return null
    }

    private fun intentHit(tool: ToolbarTool, query: String, prefill: ToolPrefill? = null): SmartHit =
        SmartHit(
            kind = Kind.INTENT,
            query = query,
            result = null,
            insert = null,
            replaceSpan = 0,
            tool = tool,
            prefill = prefill,
        )

    // ---- tool keywords ----

    /**
     * The word [tail] ends in, from [start] until [end]: a letter and what
     * follows it, 16 letters at most, with no other word character run into the
     * front of them. The vowel signs of আবহাওয়া and the joiner in دست‌نویس are
     * part of the word and count as no letter (#1979).
     *
     * Read by hand on every letter, where the pattern for it,
     * `(?<![\w])(\p{L}(?:[\p{M}\u200C\u200D]*\p{L}){0,15}[\p{M}\u200C\u200D]*)\s*\z`,
     * held 46 KB of native memory for all who type at all.
     */
    internal class KeywordTail(val start: Int, val end: Int)

    // The trailing space is stepped over, not a reason to stop matching.
    // A keyword only reads as one once the user has finished typing it, and
    // finishing it usually means hitting space — anchoring hard at the end
    // took the chip away on the very keystroke that confirmed the word.
    internal fun keywordTail(tail: String): KeywordTail? {
        var end = tail.length
        while (end > 0 && isPatternSpace(tail[end - 1])) end--
        var start = end
        var letters = 0
        while (start > 0) {
            val cp = tail.codePointBefore(start)
            if (Character.isLetter(cp)) {
                if (++letters > KEYWORD_LETTERS_MAX) return null
            } else if (!isKeywordSign(cp)) {
                if (isPatternWord(cp)) return null
                break
            }
            start -= Character.charCount(cp)
        }
        // One that opens with a sign is the end of something else.
        if (end - start < KEYWORD_LENGTH_MIN || !Character.isLetter(tail.codePointAt(start))) return null
        return KeywordTail(start, end)
    }

    /** A vowel sign, an accent on its own or a joiner: inside a word, and no letter. */
    private fun isKeywordSign(cp: Int): Boolean = when (Character.getType(cp).toByte()) {
        Character.NON_SPACING_MARK, Character.ENCLOSING_MARK, Character.COMBINING_SPACING_MARK -> true
        else -> cp == 0x200C || cp == 0x200D
    }

    /** Whether [word] can be a keyword at all: what [keywordTail] is able to read. */
    private fun isKeyword(word: String): Boolean =
        word.length >= KEYWORD_LENGTH_MIN && word.first().isLetter() &&
            word.all { it.isLetter() || isKeywordSign(it.code) }

    /**
     * [word] as keywords are compared: in lower case, without the joiner a
     * Persian word is typed with by some and without by others, and with
     * letters that have two spellings (Bengali য়) in one.
     */
    private fun foldKeyword(word: String): String {
        val lower = word.lowercase(Locale.ROOT)
        if (lower.all { it.code < 0x300 }) return lower
        return java.text.Normalizer.normalize(lower, java.text.Normalizer.Form.NFC).replace("\u200C", "")
    }

    private const val KEYWORD_LENGTH_MIN = 2
    private const val KEYWORD_LETTERS_MAX = 16

    /** `\s` as Android's ICU reads it: Unicode's White_Space. */
    private fun isPatternSpace(c: Char): Boolean = c == '\u0085' || (c.isWhitespace() && c !in '\u001C'..'\u001F')

    /** `\w` as Android's ICU reads it: a vowel sign or a joiner is part of a word too. */
    private fun isPatternWord(cp: Int): Boolean = when (Character.getType(cp).toByte()) {
        Character.NON_SPACING_MARK, Character.ENCLOSING_MARK, Character.COMBINING_SPACING_MARK,
        Character.DECIMAL_DIGIT_NUMBER, Character.CONNECTOR_PUNCTUATION,
        -> true
        else -> cp == 0x200C || cp == 0x200D || Character.isAlphabetic(cp)
    }

    /**
     * The live keywords of the tools that are on, by word, for one set of
     * settings. Made once and kept until they change, since every letter asks.
     */
    private class KeywordTable(ctx: Context) {
        // Not the context itself, which holds the user's notes, contacts and packs.
        private val overridesText = ctx.keywordOverrides
        private val scripts = ctx.keywordScripts
        private val exactText = ctx.caseSensitiveKeywords
        private val enabled = ctx.enabledTools

        /** Words that match in any case, in lower case. */
        private val folded = HashMap<String, ToolbarTool>()

        /** The words of the tools marked case-sensitive, as they are. */
        private val literal = HashMap<String, ToolbarTool>()

        /** The Han and kana ones, in tool order; see [trailingKeyword]. */
        val unspaced = ArrayList<Pair<ToolbarTool, String>>()

        init {
            val overrides = decodeKeywords(overridesText)
            val exact = decodeCaseSensitive(exactText)
            // In tool order, and the first tool to claim a word keeps it.
            for (tool in ToolbarTool.entries) {
                if (tool !in enabled) continue
                for (word in overrides[tool] ?: defaultKeywordsFor(tool, scripts)) {
                    if (tool in exact) {
                        if (word !in literal) literal[word] = tool
                    } else {
                        val key = foldKeyword(word)
                        if (key !in folded) folded[key] = tool
                    }
                    if (word.length >= 2 && word.all { it.writtenWithoutSpaces() }) unspaced += tool to word
                }
            }
        }

        fun serves(ctx: Context): Boolean =
            overridesText == ctx.keywordOverrides && scripts == ctx.keywordScripts && exactText == ctx.caseSensitiveKeywords &&
                (enabled === ctx.enabledTools || enabled == ctx.enabledTools)

        fun tool(word: String): ToolbarTool? {
            val any = folded[foldKeyword(word)]
            val exact = literal[word]
            return if (any == null || (exact != null && exact.ordinal < any.ordinal)) exact else any
        }
    }

    @Volatile
    private var keywordTable: KeywordTable? = null

    private fun keywordTable(ctx: Context): KeywordTable =
        keywordTable?.takeIf { it.serves(ctx) } ?: KeywordTable(ctx).also { keywordTable = it }

    /**
     * The tool [word] is a keyword of, or null. What a reading is checked against on a conversion strip (#1029).
     *
     * Case-insensitively by default, which is what a keyboard wants: nobody
     * types "wiki" the same way twice. A tool the user marked case-sensitive
     * compares literally instead, so "AI" can open the AI tool while "ai" in
     * the middle of a word — or "Ai" at the start of a sentence the keyboard
     * auto-capitalised — is left alone.
     */
    fun keywordTool(word: String, ctx: Context): ToolbarTool? = keywordTable(ctx).tool(word)

    private fun detectKeyword(tail: String, ctx: Context): SmartHit? {
        val found = keywordTail(tail) ?: return null
        val run = tail.substring(found.start, found.end)
        val tool: ToolbarTool
        val word: String
        val whole = keywordTool(run, ctx)
        if (whole != null) {
            tool = whole
            word = run
        } else {
            val tailing = trailingKeyword(run, ctx) ?: return null
            tool = tailing.first
            word = tailing.second
        }
        return SmartHit(
            kind = Kind.TOOL,
            query = word,
            result = null,
            insert = null,
            // The span covers the trailing space too, so opening the tool
            // doesn't leave a stray gap where the keyword used to be.
            replaceSpan = if (tool == ToolbarTool.TEXT_EDIT) 0 else tail.length - found.end + word.length,
            tool = tool,
            prefill = null,
        )
    }

    /**
     * The longest Han or kana keyword [run] ends with, and its tool. Those
     * scripts write no spaces, so 我的笔记 is a run of letters that ends in a
     * keyword rather than a word of its own (#1079).
     */
    private fun trailingKeyword(run: String, ctx: Context): Pair<ToolbarTool, String>? {
        if (!run.last().writtenWithoutSpaces()) return null
        return keywordTable(ctx).unspaced
            .filter { (_, keyword) -> run.endsWith(keyword) }
            .maxByOrNull { (_, keyword) -> keyword.length }
    }

    /** Kana, or a Han ideograph of the basic blocks. */
    private fun Char.writtenWithoutSpaces(): Boolean = this in '\u3040'..'\u30FF' || this in '\u3400'..'\u9FFF'

    // ---- repeated text ----

    /**
     * The same text just typed several times over — "no no no", "ok" on three
     * lines, "hahaha" — offered to the Text repeat tool, which opens on that
     * text with the separator and count already set (see [TextRepeat.findRun]
     * for what counts as a run). The text stays: the chip is a door, and the
     * tool decides what happens to the copies already there. Each unit gets
     * one chip per field, like the intent hints.
     */
    private fun detectRepeat(tail: String, ctx: Context, truncated: Boolean): SmartHit? {
        if (!toolOn(ToolbarTool.TEXT_REPEAT, ctx)) return null
        val run = TextRepeat.findRun(tail, ctx.repeatAfter, truncated) ?: return null
        if (run.unit.lowercase(Locale.ROOT) in ctx.repeatRetired) return null
        return SmartHit(
            kind = Kind.REPEAT,
            query = run.unit,
            result = run.count.toString(),
            insert = null,
            replaceSpan = 0,
            tool = ToolbarTool.TEXT_REPEAT,
            prefill = ToolPrefill.TextRepeat(run.unit, run.separator, run.count, run.length),
        )
    }

    // ---- vocabulary nudges ----

    /**
     * The last whole word plus up to two trailing separators, so "hate",
     * "hate " and "hate. " all offer while "hate. I" (a new word begun) does
     * not. Two rather than one because the auto-space after punctuation
     * arrives as one keystroke with the punctuation. Combining marks count
     * as letters: in Bengali or Hindi a vowel sign is part of the word.
     */
    private val VOCAB_TAIL by releasable {
        Regex("""(?<![\p{L}\p{M}\d'’-])([\p{L}\p{M}][\p{L}\p{M}'’-]{0,22}[\p{L}\p{M}])([\s\p{Punct}]{0,2})$""")
    }

    /**
     * Up to [VocabIndex.MAX_TRIGGER_WORDS] words before the separators, for
     * glosses of more than one word ("হেয় করা"); tried longest first so the
     * phrase wins over its last word.
     */
    private val VOCAB_PHRASE_TAIL by releasable {
        Regex(
            """((?:[\p{L}\p{M}][\p{L}\p{M}'’-]*[ ]+){0,${VocabIndex.MAX_TRIGGER_WORDS - 1}}""" +
                """[\p{L}\p{M}][\p{L}\p{M}'’-]*[\p{L}\p{M}])([\s\p{Punct}]{0,2})$""",
        )
    }

    /** A word a name can be made of: letters, with the marks names carry. */
    private val NAME_WORD by releasable { Regex("""[\p{L}\p{M}][\p{L}\p{M}'’.\-]*""") }

    /**
     * A saved contact's name just typed: the chip offers to call them, and its
     * button to text them (#656). The longest run of trailing words that names
     * somebody wins, so "Jane Doe" is not read as a first name alone. One
     * trailing space is allowed, since a finished name is usually followed by
     * one; the next letter typed moves the chip on.
     *
     * The text is never touched: the name may well be meant for the message.
     */
    private fun detectContact(tail: String, contacts: ContactPhones, truncated: Boolean): SmartHit? {
        val body = if (tail.endsWith(' ')) tail.dropLast(1) else tail
        if (body.isEmpty() || body.last().isWhitespace()) return null
        val tokens = body.split(' ', '\t', '\n')
        val words = ArrayList<String>()
        for (index in tokens.indices.reversed()) {
            val token = tokens[index]
            // The first token of a cut-off lookbehind may be half a word.
            if (truncated && index == 0) break
            if (!NAME_WORD.matches(token)) break
            words.add(0, token)
            if (words.size == ContactPhones.MAX_WORDS) break
        }
        for (n in words.size downTo 1) {
            val contact = contacts.match(words.takeLast(n).joinToString(" ")) ?: continue
            return SmartHit(
                kind = Kind.CONTACT,
                query = contact.name,
                // Shown the way the phone writes numbers; the prefill keeps the contact's own spelling.
                result = com.wasimaster.wmkeyboard.core.phone.PhoneNumbers.format(contact.number) ?: contact.number,
                insert = null,
                replaceSpan = 0,
                // No tool of its own; the selection macros are the other place
                // the keyboard calls or texts a number.
                tool = ToolbarTool.SELECTION_ACTIONS,
                prefill = ToolPrefill.Contact(contact.name, contact.number),
            )
        }
        return null
    }

    /**
     * An installed app's name just typed: the chip offers to open it (#656).
     * The longest run of trailing words that names an app wins ("google
     * maps", not "maps"), with one trailing space allowed, as for a contact.
     * [SmartHit.replaceSpan] covers the name and that space: opening the app
     * takes them out of the field, as a tool chip's open does, unless the
     * user keeps the text (#1908).
     */
    private fun detectApp(tail: String, apps: AppNames, truncated: Boolean): SmartHit? {
        if (apps.isEmpty) return null
        val body = if (tail.endsWith(' ')) tail.dropLast(1) else tail
        if (body.isEmpty() || body.last().isWhitespace()) return null
        val tokens = body.split(' ', '\t', '\n')
        val words = ArrayList<String>()
        for (index in tokens.indices.reversed()) {
            val token = tokens[index]
            if (truncated && index == 0) break
            if (token.isEmpty() || token.any { it.isWhitespace() }) break
            words.add(0, token)
            if (words.size == AppNames.MAX_WORDS) break
        }
        for (n in words.size downTo 1) {
            val name = words.takeLast(n).joinToString(" ")
            val app = apps.match(name) ?: continue
            return SmartHit(
                kind = Kind.APP,
                query = app.label,
                result = null,
                insert = null,
                replaceSpan = name.length + (tail.length - body.length),
                tool = ToolbarTool.APP_LAUNCHER,
                prefill = ToolPrefill.OpenApp(app.packageName, app.activityName),
            )
        }
        return null
    }

    /**
     * "hate" → abhor: the typed word is a trigger in an installed pack. The
     * chip's face carries the replacement (bent to the typed inflection and
     * case) and [SmartHit.replaceSpan] covers the separator too, so a swap
     * keeps the spacing. When the typed word *is* a vocabulary word the hit
     * carries no [SmartHit.result] — an open-only chip that shows the card.
     */
    private fun detectVocab(tail: String, ctx: Context): SmartHit? {
        if (!toolOn(ToolbarTool.VOCABULARY, ctx)) return null
        val index = ctx.vocab ?: return null
        if (index.isEmpty) return null
        val match = VOCAB_TAIL.find(tail) ?: return null
        var typed = match.groupValues[1]
        // Everything after the word, not the pattern's own separators: its `$`
        // stops before a last line break, as after "hate. " and Enter, and a
        // swap puts all of it back.
        val trail = tail.substring(match.groups[1]!!.range.last + 1)
        var key = VocabIndex.foldKey(typed)
        if (key in ctx.vocabRetired) return null
        var hit = index.hitsFor(key, ctx.vocabMinGap).firstOrNull { vocabInScope(it.lemma, ctx) }
        // A multi-word gloss: look further back, longest phrase first.
        if (hit == null && index.maxTriggerWords > 1) {
            val phraseHit = phraseHit(tail, index, ctx)
            if (phraseHit != null) {
                typed = phraseHit.first
                key = VocabIndex.foldKey(typed)
                hit = phraseHit.second
            }
        }
        if (hit != null) {
            val replacement = if (typed[0].isUpperCase()) {
                hit.replacement.replaceFirstChar { it.titlecase(Locale.ROOT) }
            } else {
                hit.replacement
            }
            return SmartHit(
                kind = Kind.VOCAB,
                query = typed,
                result = replacement,
                insert = replacement + trail,
                replaceSpan = typed.length + trail.length,
                tool = ToolbarTool.VOCABULARY,
                prefill = ToolPrefill.Vocab(hit.lemma),
            )
        }
        if (!ctx.vocabSelfChips) return null
        val record = index.lookupAnyForm(key) ?: return null
        if (!vocabInScope(record.word, ctx)) return null
        return SmartHit(
            kind = Kind.VOCAB,
            query = typed,
            result = null,
            insert = null,
            replaceSpan = 0,
            tool = ToolbarTool.VOCABULARY,
            prefill = ToolPrefill.Vocab(record.word),
        )
    }

    private val SPACES by releasable { Regex("""\s+""") }

    /** The longest run of words before the cursor that is a gloss in the index, with its hit. */
    private fun phraseHit(tail: String, index: VocabIndex, ctx: Context): Pair<String, VocabIndex.TriggerHit>? {
        val phrase = VOCAB_PHRASE_TAIL.find(tail)?.groupValues?.get(1) ?: return null
        val words = phrase.trim().split(SPACES)
        return (minOf(words.size, index.maxTriggerWords) downTo 2).firstNotNullOfOrNull { count ->
            val candidate = words.takeLast(count).joinToString(" ")
            val candidateKey = VocabIndex.foldKey(candidate)
            if (candidateKey in ctx.vocabRetired) return@firstNotNullOfOrNull null
            index.hitsFor(candidateKey, ctx.vocabMinGap).firstOrNull { vocabInScope(it.lemma, ctx) }?.let { candidate to it }
        }
    }

    private fun vocabInScope(lemma: String, ctx: Context): Boolean = when (ctx.vocabScope) {
        VocabNudgeScope.UNLEARNT -> !ctx.vocabLearnt(lemma)
        VocabNudgeScope.ALL -> true
        VocabNudgeScope.LEARNT_ONLY -> ctx.vocabLearnt(lemma)
    }

    /** The keywords each tool answers to until the user edits them. */
    val defaultKeywords: Map<ToolbarTool, List<String>> = mapOf(
        // Each tool's words in Chinese (both scripts), Japanese and Korean follow its
        // English ones, under the same rule: what someone types to mean the tool (#1079).
        ToolbarTool.WIKIPEDIA to listOf("wiki", "wikipedia", "维基百科", "維基百科", "ウィキペディア", "위키백과"),
        ToolbarTool.TRANSLATE to listOf("translate", "翻译", "翻譯", "翻訳", "번역"),
        ToolbarTool.CALCULATOR to listOf("calc", "calculator", "计算器", "計算器", "電卓", "계산기"),
        ToolbarTool.UNIT_CONVERT to listOf("convert", "unit", "单位换算", "單位換算", "単位変換", "단위변환"),
        ToolbarTool.CURRENCY to listOf("currency", "forex", "汇率", "匯率", "為替", "환율"),
        ToolbarTool.GIF to listOf("gif", "动图", "動圖", "움짤"),
        ToolbarTool.STICKER to listOf("sticker", "贴纸", "貼紙", "貼圖", "ステッカー", "스티커"),
        ToolbarTool.EMOJI to listOf("emoji", "表情符号", "表情符號", "絵文字", "이모지"),
        ToolbarTool.WEATHER to listOf("weather", "天气", "天氣", "天気", "날씨"),
        ToolbarTool.CLIPBOARD to listOf("clipboard", "剪贴板", "剪貼簿", "クリップボード", "클립보드"),
        ToolbarTool.SNIPPETS to listOf("snippet", "snippets", "文本片段", "文字片段", "定型文", "상용구"),
        ToolbarTool.QR_GEN to listOf("qr", "二维码", "二維碼", "QRコード", "큐알코드"),
        ToolbarTool.PASSWORD_GEN to listOf("password", "passgen", "密码", "密碼", "パスワード", "비밀번호"),
        ToolbarTool.AI to listOf("ai"),
        ToolbarTool.WEB_SEARCH to listOf("search", "搜索", "搜尋", "検索", "검색"),
        ToolbarTool.IMAGE_SEARCH to listOf("images", "图片搜索", "圖片搜尋", "画像検索", "이미지검색"),
        ToolbarTool.SYMBOLS to listOf("symbol", "symbols", "符号", "符號", "記号", "기호"),
        ToolbarTool.VOICE to listOf("dictate", "语音输入", "語音輸入", "音声入力", "음성입력"),
        ToolbarTool.OCR to listOf("ocr", "文字识别", "文字辨識", "文字認識", "문자인식"),
        ToolbarTool.QR_SCAN to listOf("scan", "扫码", "掃碼", "スキャン", "스캔"),
        ToolbarTool.DOC_SCAN to listOf("docscan", "扫描文档", "掃描文件", "文書スキャン", "문서스캔"),
        ToolbarTool.HANDWRITING to listOf("handwrite", "手写", "手寫", "手書き", "손글씨"),
        ToolbarTool.TYPING_TEST to listOf("wpm", "打字测试", "打字測試", "タイピング", "타자연습"),
        // Not "speed": everyday prose. The joined word and the jargon are what someone means.
        ToolbarTool.SPEED_TEST to listOf("speedtest", "bandwidth", "测速", "測速", "速度テスト", "속도측정"),
        ToolbarTool.DICTIONARY to listOf("define", "dict", "词典", "詞典", "字典", "辞書", "사전"),
        ToolbarTool.VOCABULARY to listOf("vocab", "vocabulary", "生词", "生詞", "単語帳", "단어장"),
        ToolbarTool.GRAMMAR to listOf("grammar", "语法", "語法", "文法", "문법"),
        ToolbarTool.CALENDAR to listOf("calendar", "schedule", "日历", "日曆", "カレンダー", "달력"),
        ToolbarTool.MOON_PHASE to listOf("moon", "月相", "月齢"),
        ToolbarTool.COMPASS to listOf("compass", "指南针", "指南針", "コンパス", "나침반"),
        ToolbarTool.LOCATION to listOf("location", "gps", "定位", "現在地", "위치"),
        // Not "time" or "watch": those are ordinary prose far too often to offer a chip for.
        ToolbarTool.CLOCK to listOf("clock", "alarm", "timer", "stopwatch", "countdown", "planner", "date", "闹钟", "鬧鐘", "定时器", "計時器", "アラーム", "タイマー", "알람", "타이머"),
        // Not "song" or "music" alone: both are everyday prose. "shazam" is what people type to mean this.
        ToolbarTool.MUSIC_ID to listOf("shazam", "whatsong", "songid", "musicid", "听歌识曲", "聽歌識曲", "曲名検索", "노래찾기"),
        // Not "home" or "lights" alone: both are everyday prose.
        ToolbarTool.HOME_ASSISTANT to listOf("hass", "homeassistant", "smarthome", "googlehome", "smartthings", "hue", "openhab", "tuya", "smartlife", "switchbot", "智能家居", "智慧家庭", "スマートホーム", "스마트홈"),
        // Not "photo" or "picture" alone: said in passing far more often than meant as "send one".
        ToolbarTool.GALLERY to listOf("gallery", "photos", "pics", "相册", "相簿", "アルバム", "갤러리"),
        ToolbarTool.LEVEL to listOf("level", "水平仪", "水平儀", "水準器", "수평계"),
        ToolbarTool.THEMES to listOf("theme", "themes", "主题", "主題", "テーマ", "테마"),
        ToolbarTool.MODES to listOf("modes", "模式", "モード", "모드"),
        ToolbarTool.RESIZE to listOf("resize", "调整大小", "調整大小", "サイズ変更", "크기조절"),
        ToolbarTool.NUMPAD to listOf("numpad", "小键盘", "小鍵盤", "テンキー", "숫자패드"),
        ToolbarTool.CAMERA to listOf("camera", "相机", "相機", "カメラ", "카메라"),
        ToolbarTool.TEXT_EDIT to listOf("edit", "编辑", "編輯", "編集", "편집"),
        ToolbarTool.FIND_REPLACE to listOf("replace", "查找替换", "尋找取代", "検索置換", "찾기바꾸기"),
        ToolbarTool.NOTES to listOf("note", "notes", "笔记", "筆記", "备忘录", "備忘錄", "メモ", "ノート", "메모"),
        ToolbarTool.WM_PASS to listOf("wm pass", "wmpass", "vault", "password manager"),
        ToolbarTool.WM_CHROMA to listOf("wm chroma", "wmchroma", "colour picker", "color picker", "palette"),
        // Not "remote" alone: "remote work" is everyday prose.
        ToolbarTool.REMOTE to listOf("tv remote", "tvremote", "remote control"),
        ToolbarTool.BROWSER to listOf("browser", "webbrowser", "浏览器", "瀏覽器", "ブラウザ", "브라우저"),
        ToolbarTool.TODO to listOf("todo", "todos", "tasks", "待办", "待辦", "待办事项", "待辦事項", "やること", "할일"),
        ToolbarTool.TRACKPAD to listOf("trackpad", "触控板", "觸控板", "トラックパッド", "트랙패드"),
        // Not "send" alone: it is the commonest verb in a chat. The compound forms are meant.
        ToolbarTool.SEND_FILES to listOf("sendfile", "sendfiles", "fileshare", "wetransfer", "发送文件", "傳送檔案", "ファイル送信", "파일전송"),
        ToolbarTool.KDE_CONNECT to listOf("kdeconnect", "kde"),
        ToolbarTool.FILES to listOf("files", "filemanager", "文件管理", "檔案管理", "ファイル管理", "파일관리"),
        ToolbarTool.APP_LAUNCHER to listOf("apps", "launch", "应用列表", "應用程式", "アプリ", "앱목록"),
        ToolbarTool.TEXT_REPEAT to listOf("repeat", "重复文本", "重複文字", "繰り返し", "반복"),
    )

    /**
     * The CJK writing systems the user can type, and so which of
     * [defaultKeywords] apply to them.
     *
     * Every tool ships its words in Chinese, Japanese and Korean beside the
     * English ones, but someone typing English and Bengali can never type
     * 翻译, and seeing it in a tool's keyword list reads as noise. A default
     * keyword written in one of these scripts counts only when one of the
     * user's languages writes it: Hangul for Korean, kana for Japanese, and a
     * Han-only word for Chinese, Cantonese or Japanese, which all write Han.
     * Everything else (the English words) always counts.
     *
     * [languages] are the ids of the enabled languages, whose own words for
     * the tools come after the English ones (#1979, see [ToolWords]).
     *
     * Only defaults are filtered. Words the user typed in are theirs, and a
     * language enabled later brings its defaults back with it.
     */
    data class KeywordScripts(
        val han: Boolean = false,
        val kana: Boolean = false,
        val hangul: Boolean = false,
        val languages: Set<String> = emptySet(),
    ) {
        fun admits(keyword: String): Boolean = when {
            keyword.any { it.isHangul() } -> hangul
            keyword.any { it in '\u3040'..'\u30FF' } -> kana
            keyword.any { it in '\u3400'..'\u9FFF' || it in '\uF900'..'\uFAFF' } -> han
            else -> true
        }

        private fun Char.isHangul(): Boolean =
            this in '\uAC00'..'\uD7AF' || this in '\u1100'..'\u11FF' || this in '\u3130'..'\u318F'

        companion object {
            /** Every script, for callers with no language list to go on. */
            val ALL = KeywordScripts(han = true, kana = true, hangul = true)
        }
    }

    /** [tool]'s shipped keywords the user's [scripts] can type. */
    fun defaultKeywordsFor(tool: ToolbarTool, scripts: KeywordScripts): List<String> =
        defaultKeywords[tool].orEmpty().filter(scripts::admits).let { words ->
            if (words.isEmpty() || scripts.languages.isEmpty()) words
            else (words + ToolWords.of(tool, scripts.languages)).distinct()
        }

    fun keywordsFor(
        tool: ToolbarTool,
        overrides: String,
        scripts: KeywordScripts = KeywordScripts.ALL,
    ): List<String> = decodeKeywords(overrides)[tool] ?: defaultKeywordsFor(tool, scripts)

    /**
     * Overrides encode as "TOOL=a,b;TOOL=c". A tool with an empty list is
     * kept in the map (that is how "no keywords for this one" is stored, as
     * distinct from "never edited, use the defaults").
     *
     * Capitals are kept as the user typed them, because a tool can be marked
     * case-sensitive (see [caseSensitiveKeyword]) and a keyword folded to
     * lower case on the way in could then never match anything. Everything
     * stored before that existed is already lower case, which is exactly what
     * a case-insensitive tool wants.
     */
    fun decodeKeywords(encoded: String): Map<ToolbarTool, List<String>> =
        encoded.split(';').mapNotNull { entry ->
            val name = entry.substringBefore('=', "").ifEmpty { return@mapNotNull null }
            val tool = ToolbarTool.entries.firstOrNull { it.name == name } ?: return@mapNotNull null
            val words = entry.substringAfter('=', "")
                .split(',')
                .map { it.trim() }
                .filter(::isKeyword)
            tool to words
        }.toMap()

    fun encodeKeywords(map: Map<ToolbarTool, List<String>>): String =
        map.entries.joinToString(";") { (tool, words) -> "${tool.name}=${words.joinToString(",")}" }

    /**
     * Replaces one tool's keywords inside an encoded override string.
     *
     * A list equal to the defaults [scripts] admits is stored as no override
     * at all, so a language enabled later still adds its words to the tool.
     */
    fun withKeywords(
        encoded: String,
        tool: ToolbarTool,
        words: List<String>,
        scripts: KeywordScripts = KeywordScripts.ALL,
    ): String {
        val map = decodeKeywords(encoded).toMutableMap()
        val cleaned = words.map { it.trim() }.filter(::isKeyword).distinct()
        // As the same cleaning leaves them: "wm pass" is on the list and can't be typed back.
        val defaults = listOf(defaultKeywords[tool].orEmpty(), defaultKeywordsFor(tool, scripts))
        if (defaults.any { it.filter(::isKeyword) == cleaned }) map.remove(tool) else map[tool] = cleaned
        return encodeKeywords(map)
    }

    // ---- case sensitivity ----

    /**
     * The tools whose keywords are matched literally, encoded as a plain
     * comma-separated list of enum names. Absent means case-insensitive, which
     * is the default and by far the common case.
     */
    fun decodeCaseSensitive(encoded: String): Set<ToolbarTool> {
        if (encoded.isEmpty()) return emptySet()
        return encoded.split(',')
            .mapNotNullTo(mutableSetOf()) { name ->
                ToolbarTool.entries.firstOrNull { it.name == name }
            }
    }

    fun encodeCaseSensitive(tools: Set<ToolbarTool>): String =
        ToolbarTool.entries.filter { it in tools }.joinToString(",") { it.name }

    fun caseSensitiveKeyword(tool: ToolbarTool, encoded: String): Boolean =
        tool in decodeCaseSensitive(encoded)

    /** Adds or removes one tool from an encoded case-sensitivity list. */
    fun withCaseSensitive(encoded: String, tool: ToolbarTool, sensitive: Boolean): String {
        val tools = decodeCaseSensitive(encoded).toMutableSet()
        if (sensitive) tools += tool else tools -= tool
        return encodeCaseSensitive(tools)
    }
}

/**
 * Whether [text] holds a character regex `\d` matches: on Android's ICU that
 * is any Unicode decimal digit (Nd), outside the BMP too, which is what
 * [Character.isDigit] on a code point answers from the same data. The JVM's
 * own `\d` is ASCII only, a subset, so a pattern that needs a `\d` can be
 * skipped on either engine when this is false, and never compiled for text
 * that has no number in it.
 */
internal fun hasDecimalDigit(text: CharSequence): Boolean {
    var i = 0
    while (i < text.length) {
        val cp = Character.codePointAt(text, i)
        if (Character.isDigit(cp)) return true
        i += Character.charCount(cp)
    }
    return false
}

/**
 * How many runs of whitespace follow the last decimal digit of [text], digits
 * as in [hasDecimalDigit]; all the runs in it when it holds no digit. Counts
 * every space ICU's `\s` matches: Char.isWhitespace leaves out U+0085.
 */
internal fun gapsSinceDigit(text: CharSequence): Int {
    var gaps = 0
    var inSpace = false
    var i = text.length
    while (i > 0) {
        val cp = Character.codePointBefore(text, i)
        if (Character.isDigit(cp)) return gaps
        val c = text[i - 1]
        val space = c.isWhitespace() || c == '\u0085'
        if (space && !inSpace) gaps++
        inSpace = space
        i -= Character.charCount(cp)
    }
    return gaps
}

/**
 * Whether [text] could end in a sum: nothing but a sum's own characters after
 * its last digit, root or pi. A sum has to hold one of those three, so any
 * other text is no match for the sum pattern, whose characters these are.
 */
internal fun endsInSum(text: CharSequence): Boolean {
    var i = text.length
    while (i > 0) {
        val cp = Character.codePointBefore(text, i)
        val c = text[i - 1]
        if (Character.isDigit(cp) || c == '√' || c == 'π') return true
        if (c !in ".,()+-*/^%×÷−ePpCc! =") return false
        i -= Character.charCount(cp)
    }
    return false
}
