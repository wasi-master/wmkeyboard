package com.wasimaster.wmkeyboard.core.clipboard

/**
 * A change the user can have made to every copy, on top of their own rules
 * ([ClipCopyRule]). None is on by default.
 */
enum class CopyTidy {
    /**
     * With Plain letters on, every Old Italic letter that looks like a capital
     * becomes it, not only in a copy that shows they are decoration (#612);
     * see [ClipPlainLetters].
     */
    OLD_ITALIC,

    /**
     * Plain text loses the spaces and line breaks around it on the system
     * clipboard too (#1647), as it always has in the history. The keyboard's
     * `CopyTrim` says which copies, and what stays.
     */
    TRIM_ENDS,
    ;

    companion object {
        /** The stored form: names joined by commas, unknown names dropped. */
        fun decode(raw: String): Set<CopyTidy> = raw.split(',')
            .mapNotNullTo(mutableSetOf()) { name -> entries.firstOrNull { it.name == name.trim() } }

        fun encode(tidies: Set<CopyTidy>): String = entries.filter { it in tidies }.joinToString(",") { it.name }
    }
}
