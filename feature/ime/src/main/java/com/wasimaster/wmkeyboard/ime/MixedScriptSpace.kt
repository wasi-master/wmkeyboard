package com.wasimaster.wmkeyboard.ime

internal fun startsWithLatinLetter(text: CharSequence): Boolean {
    if (text.isEmpty()) return false
    val first = Character.codePointAt(text, 0)
    return Character.isLetter(first) && Character.UnicodeScript.of(first) == Character.UnicodeScript.LATIN
}

internal fun endsWithCjkLetter(text: CharSequence): Boolean {
    if (text.isEmpty()) return false
    val last = Character.codePointBefore(text, text.length)
    if (!Character.isLetter(last)) return false
    return when (Character.UnicodeScript.of(last)) {
        Character.UnicodeScript.HAN, Character.UnicodeScript.HIRAGANA,
        Character.UnicodeScript.KATAKANA, Character.UnicodeScript.HANGUL -> true
        else -> last == 0x30FC // Kana prolonged sound mark (shared by hiragana and katakana).
    }
}
