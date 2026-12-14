package com.wasimaster.wmkeyboard.core.settings

/**
 * The buttons beside the suggestions as two lists, one per end of the strip:
 * [start] before the words, [end] after them. Each end holds its tools first
 * and the user's own buttons after them, the order the strip draws.
 *
 * The toolbox's row of them (Telegram 17061) reads and writes this, while
 * storage keeps the tools, the custom buttons and their sides apart
 * ([ToolbarBehavior.stripShortcuts] and its neighbours).
 */
data class StripButtons(val start: List<ToolKey>, val end: List<ToolKey>) {

    fun side(atEnd: Boolean): List<ToolKey> = if (atEnd) end else start

    fun without(button: ToolKey): StripButtons = StripButtons(start - button, end - button)

    /** Only the buttons [keep] lets through, for drawing. */
    fun filter(keep: (ToolKey) -> Boolean): StripButtons = StripButtons(start.filter(keep), end.filter(keep))

    /**
     * These buttons with [button] let go at [spot]: in front of the drawn
     * button that stands at the slot, or in the place of the one it replaces.
     * [shown] is what the row drew, which the slot counts against; a button
     * that is stored and not drawn keeps its place.
     */
    fun with(button: ToolKey, spot: Spot, shown: StripButtons = this): StripButtons {
        if (!canHold(button)) return this
        val rest = without(button)
        val target = spot.replaces
        val side = rest.side(spot.atEnd)
        val next = if (target != null && target in side) {
            side.map { if (it == target) button else it }
        } else {
            val before = (shown.side(spot.atEnd) - button).getOrNull(spot.slot)
            val at = before?.let(side::indexOf)?.takeIf { it >= 0 } ?: side.size
            side.toMutableList().apply { add(at, button) }
        }
        val ordered = next.sortedBy { it is ToolKey.Custom }
        return if (spot.atEnd) rest.copy(end = ordered) else rest.copy(start = ordered)
    }

    /**
     * Where a dragged button would land: the end, the slot among the buttons
     * drawn there, and the button it would take the place of, if it is held
     * over the middle of one.
     */
    data class Spot(val atEnd: Boolean, val slot: Int, val replaces: ToolKey? = null)

    companion object {
        /** Whether the strip has buttons of this kind: tools and the user's own, not plugins or folders. */
        fun canHold(button: ToolKey): Boolean = button is ToolKey.Builtin || button is ToolKey.Custom

        fun of(behavior: ToolbarBehavior): StripButtons {
            val (endTools, startTools) = behavior.stripShortcuts.partition { it in behavior.stripEndTools }
            val (endCustom, startCustom) =
                behavior.stripCustomButtons.partition { it in behavior.stripEndCustomButtons }
            return StripButtons(
                start = startTools.toolKeys() + startCustom.map(::customToolKey),
                end = endTools.toolKeys() + endCustom.map(::customToolKey),
            )
        }
    }
}
