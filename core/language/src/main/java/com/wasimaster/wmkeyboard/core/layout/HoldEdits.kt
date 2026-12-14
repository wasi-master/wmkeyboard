package com.wasimaster.wmkeyboard.core.layout

/**
 * Changing a key's popup from the popup itself, as the layout editor does
 * (issue #1612).
 *
 * What the keyboard opens on a key is seldom only what the layout wrote: the
 * hold shortcuts, the letters of other languages, the marks on the full stop
 * and more join it as it is drawn, and some of them sort it. Every function
 * here is given the key as the keyboard draws it, `shown`, names entries by
 * their place in that popup, and is called on the key as stored.
 *
 * An edit that only touches the key's own entries is made to them, and the
 * keyboard goes on adding its own. One that cannot be, such as taking out an
 * entry the keyboard added or moving one in front of it, makes the whole popup
 * the key's own: what is on screen is written down, and [Key.holdAsLaidOut]
 * keeps it that way.
 */

/** This key with the popup of [other]: its entries, their order and labels, and whether its corner shows one. */
fun Key.withHoldOf(other: Key): Key = copy(
    longPress = other.longPress,
    shiftLongPress = other.shiftLongPress,
    actionAlternates = other.actionAlternates,
    actionAlternatesAt = other.actionAlternatesAt,
    actionAlternatesFirst = other.actionAlternatesFirst,
    textLabels = other.textLabels,
    hideHint = other.hideHint,
    // A Keyman key keeps the keys of its popup in its action.
    action = other.action,
)

/**
 * This key after [change] was made to it as [underShift] draws it: what the
 * change did to the characters lands in [Key.shiftLongPress], and the rest of
 * it, the actions and the labels, is the key's own.
 */
fun Key.withShiftHold(change: (Key) -> Key): Key {
    val changed = change(underShift(true))
    return changed.copy(longPress = longPress, shiftLongPress = changed.longPress)
}

/**
 * Whether this key's popup can be edited entry by entry. A Keyman key's
 * entries are keys of its own rules, listed twice over, and are left to them.
 */
fun Key.canEditHold(): Boolean = canHoldAlternates() && action !is KeyAction.KeymanKey

/** For each entry of [shown]'s popup, whether the keyboard added it: it is not one this key lists. */
fun Key.holdAdditions(shown: Key): List<Boolean> {
    val own = alternateEntries()
    return shown.alternateEntries().map { entry -> own.none { it.sameAs(entry) } }
}

/**
 * This key with the entries of [shown]'s popup in [order], which names each of
 * them once by its place there. An [order] that does not fit leaves the key alone.
 */
fun Key.withHoldOrder(shown: Key, order: List<Int>): Key {
    val before = shownEntries(shown)
    if (order == before.indices.toList() || order.sorted() != before.indices.toList()) return this
    val after = actionsTogether(order, before).map { before[it] }
    if (after == before) return this
    val own = alternateEntries()
    val added = before.filter { it !in own }
    val visible = before.filter { it in own }
    val visibleAfter = after.filter { it in own }
    if (holdAsLaidOut || (before == visible + added && after == visibleAfter + added)) {
        // Only its own entries moved, ahead of whatever the keyboard adds. One
        // the keyboard is leaving out for now, such as a digit while the
        // number row shows it, keeps its place.
        val next = visibleAfter.iterator()
        return withHold(own.map { if (it in visible && next.hasNext()) next.next() else it }, shown)
    }
    return withHold(after, shown).copy(holdAsLaidOut = true)
}

/** [withHoldOrder] with the entry at [from] taken out and put back at [to]. */
fun Key.withHoldMoved(shown: Key, from: Int, to: Int): Key {
    val order = shown.alternateEntries().indices.toMutableList()
    if (from !in order.indices || to !in order.indices) return this
    order.add(to, order.removeAt(from))
    return withHoldOrder(shown, order)
}

/** This key without the entry at [index] of [shown]'s popup. */
fun Key.withoutHoldEntry(shown: Key, index: Int): Key {
    val before = shownEntries(shown)
    val gone = before.getOrNull(index) ?: return this
    val own = alternateEntries()
    return if (gone in own) {
        withHold(own - gone, shown)
    } else {
        withHold(before.filterIndexed { i, _ -> i != index }, shown).copy(holdAsLaidOut = true)
    }
}

/** This key with [text] at the end of its own characters, drawn as [label]; itself when [text] is empty or already there. */
fun Key.withHoldText(text: String, label: String? = null): Key =
    if (text.isEmpty() || text in longPress) this else copy(longPress = longPress + text).withTextLabel(text, label)

/**
 * This key with [text] in place of [old] in its popup, drawn as [label]
 * (nothing of its own when blank). Itself when the popup has no [old], when
 * [text] is empty, or when the key types [text] from another entry.
 *
 * Found by its text and not its place: this is called for every letter typed
 * into a field, when [shown] can be an edit behind the key.
 */
fun Key.withHoldTextChanged(shown: Key, old: String, text: String, label: String?): Key {
    if (text.isEmpty() || (text != old && text in longPress)) return this
    val from: AlternateEntry = AlternateEntry.Character(old)
    val to: AlternateEntry = AlternateEntry.Character(text)
    val own = alternateEntries()
    val before = shownEntries(shown)
    val changed = when {
        from in own -> withHold(own.map { if (it == from) to else it }, shown)
        from !in before || (text != old && to in before) -> return this
        else -> withHold(before.map { if (it == from) to else it }, shown).copy(holdAsLaidOut = true)
    }
    return changed.let { if (text == old) it else it.withTextLabel(old, null) }.withTextLabel(text, label)
}

/** [shown]'s popup, with this key's own version of each entry it has: the board names a mode key by its mode. */
private fun Key.shownEntries(shown: Key): List<AlternateEntry> {
    val own = alternateEntries()
    return shown.alternateEntries().map { entry -> own.firstOrNull { it.sameAs(entry) } ?: entry }
}

private fun AlternateEntry.sameAs(other: AlternateEntry): Boolean = when (this) {
    is AlternateEntry.Character -> this == other
    is AlternateEntry.Action -> other is AlternateEntry.Action && alternate.action == other.alternate.action
}

/**
 * [order] with the actions side by side, which is the one way a key can hold
 * them ([Key.actionAlternatesAt]). An action moved away takes the others along.
 * A character moved in among them goes past them, the way it was moving.
 */
private fun actionsTogether(order: List<Int>, entries: List<AlternateEntry>): List<Int> {
    val actions = order.filter { entries[it] is AlternateEntry.Action }
    val places = order.indices.filter { entries[order[it]] is AlternateEntry.Action }
    if (places.isEmpty() || places.last() - places.first() == places.size - 1) return order
    val moved = movedEntry(order)
    val characters = order.filter { entries[it] is AlternateEntry.Character }
    val at = when {
        moved != null && entries[moved] is AlternateEntry.Action -> order.indexOf(moved) - actions.indexOf(moved)
        moved != null && order.indexOf(moved) < moved -> places.last() - (places.size - 1)
        else -> places.first()
    }.coerceIn(0, characters.size)
    return characters.take(at) + actions + characters.drop(at)
}

/** The one entry whose move turns 0, 1, 2, … into [order], or null when it took more than one. */
private fun movedEntry(order: List<Int>): Int? {
    // Two neighbours that swapped could be either one's move; take the one
    // that travelled, which for a longer move is the only answer anyway.
    return order.indices
        .sortedByDescending { kotlin.math.abs(order[it] - it) }
        .map { order[it] }
        .firstOrNull { moved -> (order - moved) == (order.indices - moved) }
}

/** This key with [entries] as its popup; labels for texts it did not have come from [shown]. */
private fun Key.withHold(entries: List<AlternateEntry>, shown: Key): Key {
    val characters = entries.filterIsInstance<AlternateEntry.Character>().map { it.text }
    val actions = entries.filterIsInstance<AlternateEntry.Action>().map { it.alternate }
    val at = entries.indexOfFirst { it is AlternateEntry.Action }
    val labels = characters.filter { it !in longPress }.mapNotNull { text -> shown.labelOf(text)?.let { text to it } }
    return copy(
        longPress = characters,
        actionAlternates = actions,
        // With no actions of its own the place says where the keyboard's go.
        actionAlternatesAt = if (actions.isEmpty()) actionAlternatesAt else at.takeIf { it < characters.size },
        actionAlternatesFirst = if (actions.isEmpty()) actionAlternatesFirst else false,
        textLabels = if (labels.isEmpty()) textLabels else labels.toMap() + textLabels,
    )
}

/**
 * [characters] as the text the layout editor shows for them: one to a line
 * when any is written right to left, since such a run of characters between
 * spaces jumps about as it is edited, and otherwise all on one line.
 */
fun alternatesText(characters: List<String>): String {
    val lines = characters.any { entry -> entry.indices.any { isRightToLeft(entry.codePointAt(it)) } }
    return characters.filterNot { it.all(::separatesAlternates) }.joinToString(if (lines) "\n" else " ")
}

/**
 * The characters [text] lists, apart from each other by spaces, tabs or line
 * breaks. Only those: a no-break space or a joiner is a character somebody
 * wants under a key.
 *
 * [current] is the list being edited. Text cannot hold an entry with a space
 * in it, such as a phrase, any other way than as it is, so an entry of
 * [current] that has one is read back whole where its words still stand
 * together. An entry that is nothing but spaces cannot be read at all, and
 * stays where it was.
 */
fun alternatesFromText(text: String, current: List<String> = emptyList()): List<String> {
    val (blank, spaced) = current.filter { entry -> entry.any(::separatesAlternates) }
        .partition { entry -> entry.all(::separatesAlternates) }
    // The longest first, so "a b c" is not read as "a b" and "c".
    val phrases = spaced.sortedByDescending { it.length }
    val out = ArrayList<String>()
    var at = 0
    while (at < text.length) {
        if (separatesAlternates(text[at])) {
            at++
            continue
        }
        val phrase = phrases.firstOrNull { entry ->
            val trimmed = entry.trim(::separatesAlternates)
            text.startsWith(trimmed, at) && (at + trimmed.length).let { it == text.length || separatesAlternates(text[it]) }
        }
        if (phrase != null) {
            out += phrase
            at += phrase.trim(::separatesAlternates).length
        } else {
            val end = (at until text.length).firstOrNull { separatesAlternates(text[it]) } ?: text.length
            out += text.substring(at, end)
            at = end
        }
    }
    for (entry in blank.distinct()) out.add(current.indexOf(entry).coerceAtMost(out.size), entry)
    return out
}

private fun separatesAlternates(char: Char): Boolean = char == ' ' || char == '\n' || char == '\t' || char == '\r'

private fun isRightToLeft(codePoint: Int): Boolean = when (Character.getDirectionality(codePoint)) {
    Character.DIRECTIONALITY_RIGHT_TO_LEFT, Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> true
    else -> false
}
