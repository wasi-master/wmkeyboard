package com.wasimaster.wmkeyboard.core.layout

import java.util.concurrent.ConcurrentHashMap

/**
 * Where the `;` key sits on Khipro Classic and Khipro Dark (#1794).
 *
 * `;` is Khipro's separator and has a key of its own beside the spacebar, where
 * a thumb going for a space can land on it instead.
 *
 * Stored by name, so renaming an entry is a settings migration.
 */
enum class KhiproSemicolon {
    /** Right after the spacebar, as the two layouts ship. */
    RIGHT_OF_SPACE,

    /** Right before the spacebar. */
    LEFT_OF_SPACE,

    /** Traded with the dari key, so the dari sits beside the spacebar. */
    SWAPPED_WITH_DARI,
}

/**
 * This layout with its `;` key where [placement] puts it: Khipro Classic and
 * Khipro Dark as they ship, and nothing else.
 *
 * Told by identity, not by id or by value. A user's own edit of either layout
 * has the same id and may even hold the same keys (moved away and back), and
 * its keys stay where the user put them.
 *
 * Answers the same object every time for the same question, like the shipped
 * layouts themselves, so the caches keyed on a spec keep working.
 */
fun LayoutSpec.withKhiproSemicolon(placement: KhiproSemicolon): LayoutSpec {
    if (placement == KhiproSemicolon.RIGHT_OF_SPACE) return this
    if (this !== BuiltInLayouts.KHIPRO && this !== BuiltInLayouts.KHIPRO_DARK) return this
    return khiproPlacements.getOrPut(id to placement) { semicolonAt(placement) }
}

private val khiproPlacements = ConcurrentHashMap<Pair<String, KhiproSemicolon>, LayoutSpec>()

/** Every key keeps its width, so the row fills the board as it did. */
private fun LayoutSpec.semicolonAt(placement: KhiproSemicolon): LayoutSpec {
    val letters = layer(LayoutLayer.LETTERS) ?: return this
    val bottom = letters.rows.lastOrNull() ?: return this
    val semicolon = bottom.firstOrNull { it.action == KeyAction.Text && it.label == ";" } ?: return this
    val others = bottom.filterNot { it === semicolon }
    val at = when (placement) {
        KhiproSemicolon.RIGHT_OF_SPACE -> return this
        KhiproSemicolon.LEFT_OF_SPACE -> others.indexOfFirst { it.action == KeyAction.Space }
        KhiproSemicolon.SWAPPED_WITH_DARI -> others.indexOfFirst { it.role == KeyRole.Period } + 1
    }
    // Either key missing: -1 for the spacebar, 0 for the dari.
    if (at <= 0) return this
    val row = others.take(at) + semicolon + others.drop(at)
    val moved = letters.copy(rows = letters.rows.dropLast(1) + listOf(row))
    return copy(layers = layers + (LayoutLayer.LETTERS.key to moved))
}
