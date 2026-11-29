package com.wasimaster.wmkeyboard.core.layout

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * What a corner hint does while Shift puts the very character it shows on the
 * key itself (issue #1591). A Thai key with ฎ on Shift and first under a hold
 * shows ฎ in its corner, and with Shift on it showed ฎ twice.
 */
@Serializable
enum class ShiftHintMode {
    /** The hint stays, twice on the key. */
    @SerialName("keep") KEEP,

    /** The corner is empty until Shift goes off. */
    @SerialName("hide") HIDE,

    /**
     * The corner shows the next alternate the key does not already show, or
     * nothing when there is none. The hold's order does not change: a plain
     * press and hold still types the first alternate.
     */
    @SerialName("next_or_hide") NEXT_OR_HIDE,
}

/** A key's corner text, and whether its author wrote it ([Key.hint]) or it is the typed text of an alternate. */
data class CornerText(val text: String, val authored: Boolean)

/**
 * What this key's corner says: the author's [Key.hint], else the first
 * alternate, else nothing. [mode] is what Shift does to one that repeats the
 * key, so [ShiftHintMode.KEEP] stands for Shift being off as well; [cased] is
 * whether Shift makes a letter a capital on this board.
 *
 * Only what Shift put on the key counts. A key whose hold starts with its own
 * character looks the same with and without Shift, and its corner should too.
 */
fun Key.cornerText(mode: ShiftHintMode = ShiftHintMode.KEEP, cased: Boolean = false): CornerText? {
    if (hideHint) return null
    val authored = hint?.takeIf { it.isNotBlank() }?.let { CornerText(it, authored = true) }
    val lead = authored ?: longPress.firstOrNull()?.let { CornerText(it, authored = false) } ?: return null
    if (mode == ShiftHintMode.KEEP || action != KeyAction.Text) return lead
    fun shifted(text: String) = if (cased) keyUppercase(text) else text
    val base = output ?: label
    val typed = shiftTyped ?: shifted(base)
    val drawn = shiftDrawn ?: shifted(label)
    if (typed == base && drawn == label) return lead
    fun repeats(entry: CornerText): Boolean = if (entry.authored) {
        entry.text == drawn
    } else {
        shifted(entry.text) == typed || (labelOf(entry.text) ?: shifted(entry.text)) == drawn
    }
    return when {
        !repeats(lead) -> lead
        mode == ShiftHintMode.HIDE -> null
        else -> longPress.asSequence().map { CornerText(it, authored = false) }.firstOrNull { !repeats(it) }
    }
}
