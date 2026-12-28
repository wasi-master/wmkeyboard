package com.wasimaster.wmkeyboard.core.layout

import com.wasimaster.wmkeyboard.core.script.ScriptDef

/**
 * The mark this script puts on a key laid out as [mark], or null where such a
 * key stays as it is. The full stop gives way on the letters page alone; the
 * question mark and the comma do on the symbols pages too.
 */
fun ScriptDef.markInPlaceOf(mark: String, lettersPage: Boolean): String? = when {
    mark == "." -> fullStop.takeIf { lettersPage }
    mark == "?" -> questionMark
    else -> punctuationSwaps[mark]
}?.takeIf { it != mark }

/**
 * This key after its label or output was typed in the layout editor, [before]
 * being the key it was (issue #1934).
 *
 * A mark the script replaces, typed there by hand, is the mark its author
 * wants: a Marathi layout's `.` was drawn as `।` whatever was typed in the
 * field, with nothing to say why. So the key is tagged [KeyRole.Plain], the
 * tag that means exactly that. Typing something else over such a mark takes
 * the tag off again, since it was the mark that asked for it.
 */
fun Key.asTypedOver(before: Key, script: ScriptDef, lettersPage: Boolean): Key {
    val types = output ?: label
    val typed = before.output ?: before.label
    if (action != KeyAction.Text || types == typed) return this
    return when {
        script.markInPlaceOf(types, lettersPage) != null -> copy(role = KeyRole.Plain)
        role == KeyRole.Plain && script.markInPlaceOf(typed, lettersPage) != null -> copy(role = null)
        else -> this
    }
}
