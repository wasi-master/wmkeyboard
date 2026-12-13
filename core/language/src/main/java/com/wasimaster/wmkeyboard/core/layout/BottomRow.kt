package com.wasimaster.wmkeyboard.core.layout

import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import kotlin.math.abs

/**
 * What the Bottom row settings do to a grid, as one value the keyboard and the
 * layout editor both hand to [arrangedBy] (issue #420).
 *
 * The settings act on every layout at draw time, which is what they are for: a
 * layout imported from Keyman gets its 🌐 key where every other layout has it,
 * and the emoji key takes the 🌐 key's seat on all of them at once. The editor
 * used to show the grid as authored and nothing else, so its bottom row and the
 * keyboard's disagreed, and a key moved there went straight back to where the
 * settings put it. Both draw from here now, so they cannot disagree again.
 *
 * Every flag is the caller's whole answer, exceptions included: the keyboard
 * leaves the 🌐 key on a secondary layout and on an expanded tablet grid, and
 * only the letters layer's comma turns into the emoji key. Those are facts about
 * where the grid is drawn, which only the caller knows.
 */
data class BottomRowRules(
    /**
     * A whole bottom row to draw instead of the authored one (competitor gap
     * list item 15). Run before every other rule, which then acts on the row
     * it drew. The caller passes [BottomRowPreset.AS_LAID_OUT] for every grid
     * that is not a letters page.
     */
    val preset: BottomRowPreset = BottomRowPreset.AS_LAID_OUT,
    /** Take the 🌐 key off the bottom row and give its width to the spacebar (#139). */
    val hideGlobe: Boolean = false,
    /** Put the 🌐 key in the slot the built-in bottom row gives it (#310). */
    val globeInOnePlace: Boolean = false,
    /** Trade the comma and 🌐 keys' places, so the comma sits by the spacebar. */
    val swapCommaAndGlobe: Boolean = false,
    /** The 🌐 key opens the emoji panel instead, or [globeTool]. */
    val globeAsEmoji: Boolean = false,
    /** The tool [globeAsEmoji] puts in the 🌐 key's seat in place of the emoji panel (#1126); null for emoji. */
    val globeTool: ToolbarTool? = null,
    /** The comma key opens the emoji panel, with the comma on its hold. */
    val commaAsEmoji: Boolean = false,
)

/** One of [BottomRowRules], named, for saying which of them changed a grid. */
enum class BottomRowRule {
    PRESET,
    HIDE_GLOBE,
    GLOBE_IN_ONE_PLACE,
    SWAP_COMMA_AND_GLOBE,
    GLOBE_AS_EMOJI,
    COMMA_AS_EMOJI,
}

/**
 * A grid as the Bottom row settings draw it, beside the grid as it was laid out,
 * and which drawn key came from which authored one.
 *
 * The editor needs the second half: it draws [layout], but every edit is written
 * to the authored grid, so a tap on a drawn key has to find the key it stands for.
 */
class ArrangedGrid internal constructor(
    /** What the keyboard draws. The same object as [source] when nothing changed. */
    val layout: KeyboardLayout,
    /** The grid as laid out. */
    val source: KeyboardLayout,
    private val columns: List<List<Int>>,
    /** The rules that changed something here, and only those. */
    val applied: Set<BottomRowRule>,
    /**
     * Whether the row drawn here came from a [BottomRowPreset] that carries an
     * emoji key of its own ([BottomRowPreset.WITH_EMOJI]). The 🌐 and comma
     * emoji rewrites stand down on such a grid, wherever they run, so the row
     * never holds two emoji keys.
     */
    val ownEmojiKey: Boolean = false,
) {
    /**
     * The column in [source] the key drawn at [row], [col] came from, or null
     * for a key a [BottomRowPreset] added that the layout never had.
     */
    fun sourceColumn(row: Int, col: Int): Int? = columns.getOrNull(row)?.getOrNull(col)?.takeIf { it >= 0 }

    /** Whether [row] is drawn in any way other than as it is laid out. */
    fun rowChanged(row: Int): Boolean = layout.rows.getOrNull(row) != source.rows.getOrNull(row)

    /**
     * Whether the key drawn at [row], [col] is anything but its authored self in
     * its authored order: a different width or action, or a key that has changed
     * sides with another one. A key that only shifted along because the 🌐 key
     * before it was hidden is still itself. A key a preset added is always
     * rewritten: there is no authored key for an edit to go to.
     */
    fun rewritten(row: Int, col: Int): Boolean {
        val from = columns.getOrNull(row)?.getOrNull(col) ?: return false
        if (from < 0) return true
        if (layout.rows[row][col] != source.rows[row][from]) return true
        return columns[row].withIndex().any { (i, c) ->
            c >= 0 && ((i < col && c > from) || (i > col && c < from))
        }
    }
}

/**
 * A key, and the column it has in the grid as laid out; [FRESH_SEAT] for a
 * key a [BottomRowPreset] added.
 */
private data class Seat(val key: Key, val from: Int)

private const val FRESH_SEAT = -1

/**
 * This grid as the Bottom row settings in [rules] draw it.
 *
 * The order is load-bearing. A [BottomRowRules.preset] goes first, because it
 * replaces the row the others read; the 🌐 key's placement stands down after
 * it, since a preset already puts the key where it wants it. The 🌐 key is
 * hidden before anything else reads the row, because both the placement and
 * the swap find it by where it is. The placement comes next and, under the
 * swap, already leaves the comma after the key, so the swap is not run on a
 * row it has placed; swapping again would undo it. The emoji keys come last, because they are found by what the keys were.
 *
 * A grid with [KeyboardLayout.bottomRowAsLaidOut] set keeps every key where it
 * is laid out, so the rules that move keys (the preset, the placement, the
 * swap) leave it alone. The rules that only change what a key is still apply,
 * each in the key's own seat: the 🌐 and comma keys turn into the emoji key,
 * and a hidden 🌐 key becomes one (see [laidOutWithoutGlobe]). A row frozen in
 * the layout editor used to ignore those too, so the emoji and 🌐 settings
 * did nothing on any layout that had ever had a bottom-row key edited
 * (Telegram, 2026-11-27).
 *
 * Before any rule, a key such an edit wrote down mid-rewrite is read back as
 * the key it was: see [unbaked].
 */
fun KeyboardLayout.arrangedBy(rules: BottomRowRules): ArrangedGrid {
    val untouched = ArrangedGrid(this, this, rows.map { it.indices.toList() }, emptySet())
    if (rows.isEmpty()) return untouched
    val applied = mutableSetOf<BottomRowRule>()
    val lastRow = rows.lastIndex
    // Only a grid with an emoji key can hold one written down mid-rewrite.
    val unbakedRows = if (rows.none { row -> row.any { it.action == KeyAction.Emoji } }) {
        rows
    } else {
        rows.mapIndexed { r, row -> row.map { it.unbaked(r, lastRow) } }
    }
    val repaired = unbakedRows != rows
    var seats = unbakedRows.map { row -> row.mapIndexed { i, key -> Seat(key, i) } }
    // A row that already has an emoji key of its own, from a preset or from a
    // hidden 🌐 key on a laid-out row: the emoji rewrites stand down on it.
    val ownEmoji: Boolean

    if (bottomRowAsLaidOut) {
        ownEmoji = if (rules.hideGlobe) {
            laidOutWithoutGlobe(seats.last(), lastRow)?.let { (row, emoji) ->
                seats = seats.dropLast(1) + listOf(row)
                applied += BottomRowRule.HIDE_GLOBE
                emoji
            } ?: false
        } else {
            false
        }
    } else {
        ownEmoji = seatsMovedBy(rules, seats, applied).let { (moved, presetEmoji) ->
            seats = moved
            presetEmoji
        }
    }

    val commaAsEmoji = rules.commaAsEmoji && !ownEmoji
    val globeAsEmoji = rules.globeAsEmoji && !ownEmoji
    if (globeAsEmoji || commaAsEmoji) {
        seats = seats.mapIndexed { r, row ->
            row.map { seat ->
                val key = seat.key
                when {
                    commaAsEmoji && key.roleIn(r, lastRow) == KeyRole.Comma -> {
                        applied += BottomRowRule.COMMA_AS_EMOJI
                        seat.copy(key = key.asEmojiKey())
                    }
                    globeAsEmoji && key.action == KeyAction.LanguageSwitch -> {
                        applied += BottomRowRule.GLOBE_AS_EMOJI
                        seat.copy(key = key.asGlobeReplacement(rules.globeTool))
                    }
                    else -> seat
                }
            }
        }
    }

    if (applied.isEmpty() && !repaired) return untouched
    return ArrangedGrid(
        layout = copy(rows = seats.map { row -> row.map { it.key } }),
        source = this,
        columns = seats.map { row -> row.map { it.from } },
        applied = applied,
        ownEmojiKey = ownEmoji,
    )
}

/**
 * The rules that move keys, run on a grid that is not laid out by hand: the
 * preset, the 🌐 key hidden, placed and swapped, in the order [arrangedBy]
 * gives. Answers the rows and whether a preset drew an emoji key of its own.
 */
private fun seatsMovedBy(
    rules: BottomRowRules,
    start: List<List<Seat>>,
    applied: MutableSet<BottomRowRule>,
): Pair<List<List<Seat>>, Boolean> {
    var seats = start
    val lastRow = seats.lastIndex

    if (rules.preset != BottomRowPreset.AS_LAID_OUT) {
        seatsForPreset(seats, rules.preset)?.let { row ->
            if (row !== seats.last()) {
                seats = seats.dropLast(1) + listOf(row)
                applied += BottomRowRule.PRESET
            }
        }
    }
    val presetDrawn = BottomRowRule.PRESET in applied
    // The emoji rewrites [arrangedBy] runs after this would add a second
    // emoji key to a row that already has one of its own.
    val presetEmoji = presetDrawn && seats.last().any { it.key.action == KeyAction.Emoji }

    if (rules.hideGlobe) {
        seatsWithoutGlobe(seats.last())?.let {
            seats = seats.dropLast(1) + listOf(it)
            applied += BottomRowRule.HIDE_GLOBE
        }
    }

    val placed = if (rules.globeInOnePlace && !presetDrawn) {
        seatsWithGlobeInPlace(seats, rules.swapCommaAndGlobe)
    } else {
        null
    }
    if (placed != null && placed != seats.last()) {
        val before = seats.last()
        seats = seats.dropLast(1) + listOf(placed)
        // A row that only needed the swap reads as the swap's doing, which is
        // the setting that would put it back. The built-in rows are all this.
        val swappedOnly = rules.swapCommaAndGlobe &&
            seatsSwapped(before, lastRow, lastRow)?.let { sameSeats(placed, it) } == true
        if (!swappedOnly) applied += BottomRowRule.GLOBE_IN_ONE_PLACE
        if (rules.swapCommaAndGlobe && commaFollowsGlobe(placed, lastRow)) {
            applied += BottomRowRule.SWAP_COMMA_AND_GLOBE
        }
    }

    // Not scoped to the bottom row: the row would otherwise reshuffle on the
    // way into ?123, which is worse than either order.
    if (rules.swapCommaAndGlobe) {
        seats = seats.mapIndexed { r, row ->
            if (r == lastRow && placed != null) {
                row
            } else {
                seatsSwapped(row, r, lastRow)?.also { applied += BottomRowRule.SWAP_COMMA_AND_GLOBE } ?: row
            }
        }
    }

    return seats to presetEmoji
}

/**
 * The bottom row of a laid-out grid ([KeyboardLayout.bottomRowAsLaidOut]) with
 * "Show the 🌐 language key" off: the 🌐 key turns into the emoji key in its
 * own seat, at its own width, the way Gboard and iOS fill that seat when there
 * is no language to switch to. Taking it out instead would slide the keys
 * after it out of their columns, and on a 12-key pad (the Japanese flick pad,
 * Telegram 11205) the columns are the layout. Every other key stays as laid
 * out.
 *
 * A row with an emoji key of its own gets a comma there instead, and one with
 * both keeps the emoji key twice rather than move anything.
 *
 * Null for a row with no 🌐 key; otherwise the row, and whether the key
 * became an emoji key (so the emoji rewrites after it stand down).
 */
private fun laidOutWithoutGlobe(bottom: List<Seat>, lastRow: Int): Pair<List<Seat>, Boolean>? {
    if (bottom.none { it.key.action == KeyAction.LanguageSwitch }) return null
    val hasEmoji = bottom.any { it.key.action == KeyAction.Emoji }
    val hasComma = bottom.any { it.key.roleIn(lastRow, lastRow) == KeyRole.Comma }
    val asComma = hasEmoji && !hasComma
    val row = bottom.map { seat ->
        val key = seat.key
        when {
            key.action != KeyAction.LanguageSwitch -> seat
            asComma -> seat.copy(key = PresetComma.copy(width = key.width, rowSpan = key.rowSpan))
            else -> seat.copy(key = key.asEmojiKey())
        }
    }
    return row to !asComma
}

/**
 * This key as it was before a layout editor edit wrote it down half-way
 * through a rewrite, or itself.
 *
 * Until 2026-11-27 an edit to a bottom-row key wrote the row down exactly as
 * it was drawn, the 🌐 key already turned into the emoji key by "Emoji key
 * instead of 🌐" and the comma by "Comma key opens emoji", and froze it. The
 * stored row then had no 🌐 key for "Show the 🌐 language key" to hide or
 * show, and turning the emoji settings off left the emoji key where it was.
 * [asEmojiKey] keeps the key's label and, on a comma, puts its character at
 * the front of the hold, so both are still recognisable:
 * - an emoji key labelled 🌐 was the 🌐 key;
 * - an emoji key in the comma's slot whose hold starts with its own character
 *   was the comma.
 *
 * Neither is a key anyone lays out on purpose: an emoji key that shows a 🌐,
 * or a comma whose hold repeats the comma it types.
 */
internal fun Key.unbaked(row: Int, lastRow: Int): Key = when {
    action != KeyAction.Emoji -> this
    label == GLOBE_LABEL -> copy(action = KeyAction.LanguageSwitch)
    longPress.firstOrNull() == (output ?: label) &&
        copy(action = KeyAction.Text).roleIn(row, lastRow) == KeyRole.Comma ->
        copy(action = KeyAction.Text, longPress = longPress.drop(1))
    else -> this
}

/** What the 🌐 key shows; what [unbaked] reads a baked emoji key by. */
private const val GLOBE_LABEL = "🌐"

/**
 * The bottom row [preset] draws in place of the authored one, built from the
 * authored keys wherever the row has them, or null when the row is not one a
 * preset can stand in for (competitor gap list item 15).
 *
 * The authored `?123`, spacebar, enter, 🌐, emoji, comma and full stop keys
 * are reused rather than rebuilt, so their labels, holds and roles survive: an
 * Arabic row keeps its ، and the comma's hold keeps its marks. A key the
 * preset wants and the row lacks is added fresh. Each key gets the preset's
 * share of the row, and the row keeps its total, so a key spanning down into
 * it stays where it was.
 *
 * Returns null, leaving the row alone, when:
 * - the row has more or fewer than one `?123`, spacebar and enter key;
 * - any key in the grid spans rows, since the row's keys would slide under it;
 * - the row holds any other kind of key, a flick or multi-tap key, or a key
 *   that types a letter, a digit or a combining mark. That is the row a 12-key
 *   pad, a kana board or a CJK layout builds for itself, and a script whose
 *   letters reach the bottom row needs them there.
 */
private fun seatsForPreset(rows: List<List<Seat>>, preset: BottomRowPreset): List<Seat>? {
    if (preset == BottomRowPreset.AS_LAID_OUT) return null
    val bottom = rows.lastOrNull() ?: return null
    if (rows.any { row -> row.any { it.key.rowSpan > 1 } }) return null
    if (bottom.any { !it.key.fitsPreset() }) return null
    fun only(action: KeyAction): Seat? = bottom.filter { it.key.action == action }.singleOrNull()
    val symbols = only(KeyAction.Symbols) ?: return null
    val space = only(KeyAction.Space) ?: return null
    val enter = only(KeyAction.Enter) ?: return null
    val lastRow = rows.lastIndex
    val spaceAt = bottom.indexOf(space)
    val marks = bottom.filter { it.key.action == KeyAction.Text }
    val period = marks.firstOrNull { it.key.roleIn(lastRow, lastRow) == KeyRole.Period }
        ?: marks.lastOrNull { bottom.indexOf(it) > spaceAt && it.key.roleIn(lastRow, lastRow) != KeyRole.Comma }
    val comma = marks.lastOrNull { it !== period && it.key.roleIn(lastRow, lastRow) == KeyRole.Comma }
        ?: marks.firstOrNull { it !== period && bottom.indexOf(it) < spaceAt }
    val globe = bottom.firstOrNull { it.key.action == KeyAction.LanguageSwitch }
    val emoji = bottom.firstOrNull { it.key.action == KeyAction.Emoji }
    val commaSeat = comma ?: Seat(PresetComma, FRESH_SEAT)
    val periodSeat = period ?: Seat(PresetPeriod, FRESH_SEAT)

    // Shares of a ten-unit row: ?123 and enter as the built-in row has them.
    val plan: List<Pair<Seat, Float>> = when (preset) {
        BottomRowPreset.AS_LAID_OUT -> return null
        BottomRowPreset.CLASSIC -> listOf(
            symbols to 1.5f, commaSeat to 1f, space to 5f, periodSeat to 1f, enter to 1.5f,
        )
        BottomRowPreset.IPHONE -> listOf(
            symbols to 1.5f, (globe ?: Seat(PresetGlobe, FRESH_SEAT)) to 1.5f, space to 5f, enter to 2f,
        )
        BottomRowPreset.MINIMAL -> listOf(symbols to 1.5f, space to 6.5f, enter to 2f)
        // The 🌐 key is seated whether or not the layout drew one, the way
        // the iPhone row does: the row promises "?123 ☺ , 🌐 ␣ . ⏎", and a
        // layout without one lost its only language key to it (Telegram
        // 10139/10165). "Show the 🌐 language key" off still takes it away, after this.
        BottomRowPreset.WITH_EMOJI -> listOf(
            symbols to 1.5f,
            (emoji ?: Seat(PresetEmoji, FRESH_SEAT)) to 1f,
            commaSeat to 1f,
            (globe ?: Seat(PresetGlobe, FRESH_SEAT)) to 1f,
            space to 3f,
            periodSeat to 1f,
            enter to 1.5f,
        )
    }
    val unit = bottom.sumOf { it.key.width.toDouble() }.toFloat() / PRESET_ROW_UNITS
    val row = plan.map { (seat, share) -> seat.withSnappedWidth(share * unit) }
    return if (sameSeats(row, bottom)) bottom else row
}

/**
 * Whether a [BottomRowPreset] knows what to do with this bottom-row key: keep
 * it, move it or drop it. Anything else means the row is the layout's own.
 */
private fun Key.fitsPreset(): Boolean = when (action) {
    KeyAction.Symbols, KeyAction.Space, KeyAction.Enter, KeyAction.LanguageSwitch, KeyAction.Emoji -> true
    KeyAction.Text -> flick.isEmpty() && flickActions.isEmpty() && multitap.isEmpty() &&
        !kanaVariantWhileComposing && (output ?: label).let { text -> text.isNotEmpty() && text.none(::isWordChar) }
    else -> false
}

/** A letter, a digit or a combining mark: a character a script types, not punctuation. */
private fun isWordChar(c: Char): Boolean = c.isLetterOrDigit() || when (Character.getType(c).toByte()) {
    Character.NON_SPACING_MARK, Character.COMBINING_SPACING_MARK, Character.ENCLOSING_MARK -> true
    else -> false
}

/** The keys a preset adds to a row that lacks them, as the built-in row has them. */
private val PresetComma = Key(",", role = KeyRole.Comma, longPress = listOf("!", "?"))
private val PresetPeriod = Key(".", role = KeyRole.Period, longPress = listOf("…", ",", "?", "!", ":", ";"))
private val PresetGlobe = Key(GLOBE_LABEL, action = KeyAction.LanguageSwitch)
private val PresetEmoji = Key("☺", action = KeyAction.Emoji)

/** The units [seatsForPreset] shares a row out in; the built-in row is ten keys wide. */
private const val PRESET_ROW_UNITS = 10f

/**
 * The 🌐 key as the key the user put in its seat (#1126): the emoji key, or
 * [tool]'s key, which draws the tool's icon, so the 🌐 label goes. Kept a copy
 * for the reason [asEmojiKey] is.
 */
fun Key.asGlobeReplacement(tool: ToolbarTool?): Key =
    if (tool == null || tool == ToolbarTool.EMOJI) {
        asEmojiKey()
    } else {
        copy(action = KeyAction.Tool(tool), label = "", shiftLabel = null, shiftText = null)
    }

/**
 * This key as the emoji key: the 🌐 key simply opens the panel instead, and a
 * comma keeps its character at the front of its hold, once even when the
 * layout lists it there too.
 *
 * A copy rather than a fresh key, so a width, a span or a label size the layout
 * gave the slot survives; building one from scratch made the bottom row jump
 * whenever the preference was on.
 */
fun Key.asEmojiKey(): Key = if (action == KeyAction.LanguageSwitch) {
    copy(action = KeyAction.Emoji)
} else {
    val typed = output ?: label
    copy(action = KeyAction.Emoji, longPress = listOf(typed) + longPress.filterNot { it == typed })
}

/**
 * This grid with the 🌐 key taken off its bottom row, and the width the key
 * used given to the spacebar (issue #139).
 *
 * The spacebar gets all of it rather than every key a share: a bigger spacebar
 * is what the setting is for, and an even share would also widen `?123` and
 * enter. A row with no spacebar shares the width out instead, so it still fills
 * the board rather than leaving a gap at one end. Either way the row keeps its
 * total, which is what leaves a key spanning down into it where it was.
 *
 * Only the bottom row, because that is the key the setting names; a 🌐 key an
 * author placed anywhere else was placed on purpose. A row of nothing but 🌐
 * keys is left alone, since removing them would leave a row with no keys.
 */
fun KeyboardLayout.withoutGlobeKey(): KeyboardLayout {
    val bottom = rows.lastOrNull() ?: return this
    val row = seatsWithoutGlobe(bottom.mapIndexed { i, key -> Seat(key, i) }) ?: return this
    return copy(rows = rows.dropLast(1) + listOf(row.map { it.key }))
}

private fun seatsWithoutGlobe(bottom: List<Seat>): List<Seat>? {
    val globes = bottom.count { it.key.action == KeyAction.LanguageSwitch }
    if (globes == 0 || globes == bottom.size) return null
    val freed = bottom.filter { it.key.action == KeyAction.LanguageSwitch }
        .sumOf { it.key.width.toDouble() }.toFloat()
    val kept = bottom.filterNot { it.key.action == KeyAction.LanguageSwitch }
    val space = kept.indexOfFirst { it.key.action == KeyAction.Space }
    return if (space >= 0) {
        kept.mapIndexed { index, seat ->
            if (index == space) seat.withWidth(seat.key.width + freed) else seat
        }
    } else {
        val total = kept.sumOf { it.key.width.toDouble() }.toFloat()
        kept.map { it.withWidth(it.key.width * (total + freed) / total) }
    }
}

/**
 * This grid with its 🌐 key in the slot the built-in bottom row gives it
 * (#310), or null when the bottom row cannot take that without damage — in
 * which case it is drawn as its author made it.
 *
 * The slot is a share of the row, not a count of keys, because rows differ in
 * both: `?123 , 🌐 ␣ . ⏎` puts the key's left edge at 25% of the row and makes
 * it 10% wide. With [outer] (the comma swap, on by default) the key and the
 * comma trade, so the key starts at 15% and the comma follows it. Everything
 * before the spacebar other than those two is scaled to fill what is left of
 * the slot's start; the spacebar gives or takes whatever the row's width needs,
 * and the keys after it keep their widths. The row keeps its total and the
 * order of every other key.
 *
 * A row with nothing before the 🌐 key widens the key to fill the space up to
 * the slot, so a thumb aimed where the key is on every other layout lands on
 * it here too, rather than on the spacebar.
 *
 * Returns null, leaving the grid alone, when:
 * - the bottom row has no spacebar, or more or fewer than one 🌐 key;
 * - any key spans rows, since moving keys would slide them under it;
 * - the keys before the slot would shrink below half or grow past two and a
 *   half times their width (a row with a long run of keys by the spacebar);
 * - the spacebar would end up under a fifth of the row.
 *
 * A row already in place comes back as the same grid. The built-in row is
 * already in place, and under [outer] it comes out exactly as the comma swap
 * would have left it, so the built-in layouts look as they always did. Null
 * is only for the rows it will not touch, which the caller then swaps the
 * old way.
 */
fun KeyboardLayout.withGlobeInPlace(outer: Boolean): KeyboardLayout? {
    val seats = rows.map { row -> row.mapIndexed { i, key -> Seat(key, i) } }
    val row = seatsWithGlobeInPlace(seats, outer) ?: return null
    return if (row == seats.last()) this else copy(rows = rows.dropLast(1) + listOf(row.map { it.key }))
}

private fun seatsWithGlobeInPlace(rows: List<List<Seat>>, outer: Boolean): List<Seat>? {
    val bottom = rows.lastOrNull() ?: return null
    if (rows.any { row -> row.any { it.key.rowSpan > 1 } }) return null
    if (bottom.count { it.key.action == KeyAction.LanguageSwitch } != 1) return null
    val globe = bottom.first { it.key.action == KeyAction.LanguageSwitch }
    val others = bottom.filterNot { it.key.action == KeyAction.LanguageSwitch }
    val space = others.indexOfFirst { it.key.action == KeyAction.Space }
    if (space < 0) return null
    val lastRow = rows.lastIndex
    inSlotBesideOtherKeys(bottom, lastRow, outer)?.let { return it }
    val before = others.subList(0, space)
    val after = others.subList(space + 1, others.size)
    // Under the swap the comma is the key that follows the globe, so it leaves
    // the run before the slot. The last one, the one nearest the spacebar.
    val commaIndex = if (outer) {
        before.indexOfLast { it.key.roleIn(lastRow, lastRow) == KeyRole.Comma }
    } else {
        -1
    }
    val comma = before.getOrNull(commaIndex)
    val lead = if (comma == null) before else before.filterIndexed { i, _ -> i != commaIndex }

    val total = bottom.sumOf { it.key.width.toDouble() }.toFloat()
    val slotStart = total * (if (outer) GLOBE_SLOT_OUTER else GLOBE_SLOT_INNER)
    val slotWidth = total * GLOBE_SLOT_WIDTH
    val leadWidth = lead.sumOf { it.key.width.toDouble() }.toFloat()
    val leadScale = if (lead.isEmpty()) 1f else slotStart / leadWidth
    if (leadScale < GLOBE_LEAD_MIN_SCALE || leadScale > GLOBE_LEAD_MAX_SCALE) return null
    val globeWidth = if (lead.isEmpty()) slotStart + slotWidth else slotWidth
    val commaWidth = if (comma == null) 0f else slotWidth
    val afterWidth = after.sumOf { it.key.width.toDouble() }.toFloat()
    val spaceWidth = total - slotStart - slotWidth - commaWidth - afterWidth
    if (spaceWidth < total * GLOBE_MIN_SPACE_SHARE) return null

    // Each width snapped back to the key's own where they differ by float noise
    // alone, so a row already in place keeps 1.5 rather than 1.5000001, and a
    // row the editor writes down as drawn does not fill its file with noise.
    val row = buildList {
        lead.forEach { add(it.withSnappedWidth(it.key.width * leadScale)) }
        add(globe.withSnappedWidth(globeWidth))
        comma?.let { add(it.withSnappedWidth(commaWidth)) }
        add(others[space].withSnappedWidth(spaceWidth))
        addAll(after)
    }
    // Already there, give or take float rounding: hand back the row itself, so
    // an unchanged layout stays the same object and nothing downstream redraws.
    return if (sameSeats(row, bottom)) bottom else row
}

/**
 * [bottom] when its 🌐 key is in the slot already and there are other keys
 * between it and the spacebar, as in `?123 , 🌐 ; ␣ . ⏎`, Khipro with its `;`
 * on the left (#1794): the same row, or, with [outer], the 🌐 key and the comma
 * before it traded. Null for any other row.
 *
 * Fitting everything before the spacebar in front of the slot would squeeze
 * those keys and carry them to the other side of a 🌐 key that has nowhere to
 * go.
 */
private fun inSlotBesideOtherKeys(bottom: List<Seat>, lastRow: Int, outer: Boolean): List<Seat>? {
    val globe = bottom.indexOfFirst { it.key.action == KeyAction.LanguageSwitch }
    val space = bottom.indexOfFirst { it.key.action == KeyAction.Space }
    if (space <= globe + 1) return null
    val total = bottom.sumOf { it.key.width.toDouble() }.toFloat()
    val start = bottom.take(globe).sumOf { it.key.width.toDouble() }.toFloat()
    val slotWidth = total * GLOBE_SLOT_WIDTH
    fun fillsSlot(seat: Seat) = abs(seat.key.width - slotWidth) < GLOBE_WIDTH_EPSILON
    if (abs(start - total * GLOBE_SLOT_INNER) >= GLOBE_WIDTH_EPSILON || !fillsSlot(bottom[globe])) return null
    if (!outer) return bottom
    val comma = bottom.getOrNull(globe - 1)
        ?.takeIf { it.key.roleIn(lastRow, lastRow) == KeyRole.Comma && fillsSlot(it) } ?: return null
    return bottom.toMutableList().also {
        it[globe - 1] = bottom[globe]
        it[globe] = comma
    }
}

/** Whether two rows hold the same keys in the same order, widths give or take float noise. */
private fun sameSeats(a: List<Seat>, b: List<Seat>): Boolean =
    a.size == b.size && a.indices.all { i ->
        a[i].from == b[i].from &&
            a[i].key.copy(width = b[i].key.width) == b[i].key &&
            abs(a[i].key.width - b[i].key.width) < GLOBE_WIDTH_EPSILON
    }

/**
 * Trades the comma key and the 🌐 key's places in one row, leaving every other
 * key where it was. Null for a row that hasn't got both.
 */
private fun seatsSwapped(row: List<Seat>, rowIndex: Int, lastRow: Int): List<Seat>? {
    val comma = row.indexOfFirst { it.key.roleIn(rowIndex, lastRow) == KeyRole.Comma }
    val globe = row.indexOfFirst { it.key.action == KeyAction.LanguageSwitch }
    if (comma < 0 || globe < 0) return null
    return row.toMutableList().also {
        val held = it[comma]
        it[comma] = it[globe]
        it[globe] = held
    }
}

/** Whether a comma sits right after the 🌐 key in [row], as the swap leaves it. */
private fun commaFollowsGlobe(row: List<Seat>, lastRow: Int): Boolean {
    val globe = row.indexOfFirst { it.key.action == KeyAction.LanguageSwitch }
    return globe >= 0 && row.getOrNull(globe + 1)?.key?.roleIn(lastRow, lastRow) == KeyRole.Comma
}

private fun Seat.withWidth(width: Float): Seat = copy(key = key.copy(width = width))

private fun Seat.withSnappedWidth(width: Float): Seat =
    if (abs(width - key.width) < GLOBE_WIDTH_EPSILON) this else withWidth(width)

/** Where the 🌐 key starts in the built-in row, as a share of it: after `?123 ,`. */
private const val GLOBE_SLOT_INNER = 0.25f

/** The same under the comma swap: after `?123`, with the comma after the key. */
private const val GLOBE_SLOT_OUTER = 0.15f

/** The 🌐 key's width in the built-in row, as a share of it. */
private const val GLOBE_SLOT_WIDTH = 0.10f

/** The keys before the slot may not be squeezed below half their width… */
private const val GLOBE_LEAD_MIN_SCALE = 0.5f

/** …or stretched past two and a half times it (a lone `?123` at 1.0 just fits). */
private const val GLOBE_LEAD_MAX_SCALE = 2.5f

/** The spacebar keeps at least this share of the row, or the row is left alone. */
private const val GLOBE_MIN_SPACE_SHARE = 0.2f

/** Width differences below this are float noise, not a move. */
private const val GLOBE_WIDTH_EPSILON = 0.001f
