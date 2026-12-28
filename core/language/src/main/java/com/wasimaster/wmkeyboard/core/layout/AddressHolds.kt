package com.wasimaster.wmkeyboard.core.layout

import kotlinx.serialization.Serializable

/** The two kinds of address field the keyboard changes keys for. */
enum class AddressField { EMAIL, WEB }

/**
 * What the comma key types in a web address field (issues #1988 and #2010).
 * An address bar is a search box too, so it stays a comma until the user says
 * otherwise. Anything but a comma keeps the comma first on the key's hold.
 *
 * Stored by [name]; a name this build does not know reads as [COMMA].
 */
enum class WebCommaKey(val face: String) {
    COMMA(","),
    SLASH("/"),
    DOT_COM(".com"),
    ;

    companion object {
        fun parse(name: String?): WebCommaKey = entries.firstOrNull { it.name == name } ?: COMMA
    }
}

/**
 * What a layout hangs on the comma and full stop in an address field, in place
 * of the keyboard's own `.com`, `/` and the rest (issue #1430). Each is null
 * until the author changes it, and the keyboard's own then stand.
 *
 * Each is a [Key] for the sake of its popup alone: the characters, the
 * actions, their labels and the number of columns. What the key types in that
 * field stays the keyboard's choice. With [Key.holdAsLaidOut] on, the popup in
 * that field is these entries and nothing else; off, the key's usual entries
 * follow them, as they follow the keyboard's own.
 *
 * Kept on the layout and not on the key, so an address ending never shows in
 * an ordinary text field.
 */
@Serializable
data class AddressHolds(
    val emailComma: Key? = null,
    val emailPeriod: Key? = null,
    val webComma: Key? = null,
    val webPeriod: Key? = null,
) {
    /** What was written for the key in [role] in a field of kind [field], or null for the keyboard's own. */
    fun hold(field: AddressField, role: KeyRole?): Key? = when (role) {
        KeyRole.Comma -> if (field == AddressField.EMAIL) emailComma else webComma
        KeyRole.Period -> if (field == AddressField.EMAIL) emailPeriod else webPeriod
        else -> null
    }

    /** These with [hold] for the key in [role] in a field of kind [field]; null gives it back to the keyboard. */
    fun with(field: AddressField, role: KeyRole, hold: Key?): AddressHolds = when (role) {
        KeyRole.Comma -> if (field == AddressField.EMAIL) copy(emailComma = hold) else copy(webComma = hold)
        KeyRole.Period -> if (field == AddressField.EMAIL) copy(emailPeriod = hold) else copy(webPeriod = hold)
        KeyRole.Plain -> this
    }

    /** These with each entry through [repair], and null when nothing is left. */
    internal fun repaired(repair: (Key) -> Key?): AddressHolds? = AddressHolds(
        emailComma = emailComma?.let(repair),
        emailPeriod = emailPeriod?.let(repair),
        webComma = webComma?.let(repair),
        webPeriod = webPeriod?.let(repair),
    ).takeUnless { it == AddressHolds() }
}

/**
 * This layout with [change] made to what the key in [role] holds in a field of
 * kind [field]. The first change starts from [default], the keyboard's own
 * entries, and a change that comes back to them leaves nothing written.
 */
fun LayoutSpec.withAddressHold(field: AddressField, role: KeyRole, default: Key, change: (Key) -> Key): LayoutSpec {
    val holds = addressHolds ?: AddressHolds()
    val next = change(holds.hold(field, role) ?: default).takeUnless { it == default }
    return copy(addressHolds = holds.with(field, role, next).takeUnless { it == AddressHolds() })
}

/**
 * What the keyboard hangs on this key in [role] in a field of kind [field]
 * when the layout says nothing: the address endings on the full stop, and the
 * rest of a web address on the comma. An email address has no use for a comma,
 * so there the key types `@`, with nothing to hold.
 *
 * A key that keeps its popup to itself and lists an ending of its own gets
 * none of these. So `.com` in the popup, with **Only this key's own entries**
 * on, gives an address bar `.com` and no `www.` or `https://`.
 */
fun Key.defaultAddressHold(field: AddressField, role: KeyRole): Key {
    if (role == KeyRole.Comma) {
        return if (field == AddressField.EMAIL) Key("@") else Key(",", longPress = listOf("/", "?", "#", "&", "="))
    }
    val endings = when {
        holdAsLaidOut && longPress.any(::isAddressEnding) -> emptyList()
        field == AddressField.EMAIL -> listOf(".com", ".net", ".org", ".edu", ".co")
        else -> listOf(".com", ".org", ".net", "www.", "https://", "/")
    }
    return Key(".", longPress = endings)
}

/** `.com`, `www.`, `https://`: what the address fields add to the full stop. */
private fun isAddressEnding(entry: String): Boolean =
    (entry.length > 1 && entry[0] == '.' && entry[1].isLetter()) || entry == "www." || entry.endsWith("://")

/**
 * This key with the popup it has in an address field: [hold]'s entries ahead
 * of its own, or alone when [hold] keeps its popup to itself.
 */
fun Key.withAddressHold(hold: Key): Key {
    val labels = if (hold.textLabels.isEmpty()) textLabels else textLabels + hold.textLabels
    val columns = if (hold.alternateColumns > 0) hold.alternateColumns else alternateColumns
    if (hold.holdAsLaidOut) {
        return copy(
            longPress = hold.longPress,
            shiftLongPress = hold.shiftLongPress,
            actionAlternates = hold.actionAlternates,
            actionAlternatesAt = hold.actionAlternatesAt,
            actionAlternatesFirst = hold.actionAlternatesFirst,
            textLabels = labels,
            alternateColumns = columns,
        )
    }
    val placed = hold.actionAlternates.isNotEmpty()
    return copy(
        longPress = (hold.longPress + longPress).distinct(),
        actionAlternates = (hold.actionAlternates + actionAlternates).distinctBy { it.action },
        actionAlternatesAt = if (placed) hold.actionAlternatesAt else actionAlternatesAt,
        actionAlternatesFirst = if (placed) hold.actionAlternatesFirst else actionAlternatesFirst,
        textLabels = labels,
        alternateColumns = columns,
    )
}
