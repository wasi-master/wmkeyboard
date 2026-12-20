package com.wasimaster.wmkeyboard.core.layout

/**
 * What a key becomes under Unexpected Keyboard's Fn modifier, when the layout
 * file's own `<fn a="…" b="…"/>` mappings say nothing about it: the table the
 * other keyboard applies to every layout.
 *
 * There, Fn is a modifier: press it and the next key types its Fn form, so `1`
 * is F1, `e` is €, an arrow is Page Up or Home, Esc is Insert and the hidden
 * `f11_placeholder` swipe is F11. Here Fn is a page of keys ([KeyAction.Fn]),
 * so [UnexpectedLayouts] builds that page from the layout's own grid with
 * every key value passed through this, and the Fn key a file places works the
 * way it did there.
 *
 * Both maps hold key values in the file's own syntax, read by the same parser
 * as the file. The texts are transcribed from the other keyboard's
 * `srcs/compose/fn.json` (data, not code), less the Tamil entries, whose
 * values use a syntax this reader does not have, and the two Church Slavonic
 * marks it names differently. Marks and invisible characters are written as
 * code points: a table of combining marks in glyphs cannot be proof-read.
 */
internal object UnexpectedFnKeys {

    /** The named keys' Fn forms; `removed` hides a key Fn would otherwise show twice. */
    val named: Map<String, String> = mapOf(
        "up" to "page_up",
        "down" to "page_down",
        "left" to "home",
        "right" to "end",
        "esc" to "insert",
        "tab" to "\\t",
        "page_up" to "removed",
        "page_down" to "removed",
        "home" to "removed",
        "end" to "removed",
        "switch_numeric" to "switch_greekmath",
        "f11_placeholder" to "f11",
        "f12_placeholder" to "f12",
        "shindot_placeholder" to "shindot",
        "sindot_placeholder" to "sindot",
        "ole_placeholder" to "ole",
        "meteg_placeholder" to "meteg",
        "undo" to "redo",
        "paste" to "pasteAsPlainText",
        "space" to "nbsp",
    )

    /** The characters' Fn forms, by the text a key types. */
    val texts: Map<String, String> = mapOf(
        "1" to "f1", "2" to "f2", "3" to "f3", "4" to "f4", "5" to "f5", "6" to "f6", "7" to "f7", "8" to "f8",
        "9" to "f9", "0" to "f10", "<" to "«", ">" to "»", "{" to "‹", "}" to "›", "[" to "‘", "]" to "’",
        "(" to "“", ")" to "”", "'" to "‚", "\"" to "„", "-" to "–", "_" to "—", "^" to "¬", "%" to "‰", "=" to "≈",
        "u" to "µ", "a" to "æ", "o" to "œ", "*" to "°", "." to "…", "," to "·", "!" to "¡", "?" to "¿", "|" to "¦",
        "§" to "¶", "†" to "‡", "×" to "∙", " " to "nbsp", "№" to "#", "↖" to "⇖", "↑" to "⇑", "↗" to "⇗",
        "←" to "⇐", "→" to "⇒", "↙" to "⇙", "↓" to "⇓", "↘" to "⇘", "↔" to "⇔", "↕" to "⇕", "e" to "€", "l" to "£",
        "r" to "₹", "y" to "¥", "c" to "¢", "p" to "₽", "b" to "₱", "h" to "₴", "z" to "₿", "€" to "removed",
        "£" to "removed", "π" to "ϖ", "θ" to "ϑ", "Θ" to "ϴ", "ε" to "ϵ", "β" to "ϐ", "ρ" to "ϱ", "σ" to "ς",
        "γ" to "ɣ", "φ" to "ϕ", "υ" to "ϒ", "κ" to "ϰ", "∪" to "⋃", "∩" to "⋂", "∃" to "∄", "∫" to "∮", "Π" to "∏",
        "Σ" to "∑", "∨" to "⋁", "∧" to "⋀", "⊷" to "⊶", "⊂" to "⊆", "⊃" to "⊇", "±" to "∓", "⍺" to "⍶", "⍵" to "⍹",
        "⋄" to "⌺", "⍝" to "⍧", "∆" to "⍙", "∇" to "⍢", "⊤" to "⍡", "⎕" to "⍞", "ק" to "qamats",
        "ר" to "hataf_qamats", "ו" to "holam", "ם" to "rafe", "פ" to "patah", "ש" to "sheva", "ד" to "dagesh",
        "ח" to "hiriq", "ף" to "hataf_patah", "ז" to "qubuts", "ס" to "segol", "ב" to "hataf_segol", "צ" to "tsere",
        "ए" to "ऍ", "\u0947" to "\u0945", "ऐ" to "ऎ", "\u0948" to "\u0946", "ऋ" to "ॠ", "\u0943" to "\u0944",
        "ळ" to "ऴ", "र" to "ऱ", "क" to "क़", "ख" to "ख़", "ग" to "ग़", "घ" to "ॻ", "ढ" to "ढ़", "न" to "ऩ", "ड" to "ड़",
        "ट" to "ॸ", "ण" to "ॾ", "फ" to "फ़", "ऌ" to "ॡ", "\u0962" to "\u0963", "औ" to "ॵ", "\u094C" to "\u094F",
        "ओ" to "ऒ", "\u094B" to "\u094A", "च" to "ॼ", "ज" to "ज़", "ब" to "ॿ", "व" to "ॺ", "य" to "य़", "अ" to "ॲ",
        "आ" to "ऑ", "\u093E" to "\u0949", "झ" to "ॹ", "ई" to "ॴ", "\u0940" to "\u093B", "इ" to "ॳ",
        "\u093F" to "\u093A", "उ" to "ॶ", "ऊ" to "ॷ", "\u0941" to "ऄ", "ष" to "क\u094Dष", "थ" to "त\u094Dर",
        "द" to "द\u094Dर", "प" to "प\u094Dर", "श" to "श\u094Dर", "छ" to "श\u094Dच", "\u0901" to "\u0900", "₹" to "₨",
        "\u0956" to "\u0957", "\u0953" to "\u0954", "॰" to "ॱ", "।" to "॥", "\u0902" to "\u0955",
        "\u093C" to "\u094E", "ऽ" to "ॽ", "۱" to "f1", "۲" to "f2", "۳" to "f3", "۴" to "f4", "۵" to "f5",
        "۶" to "f6", "۷" to "f7", "۸" to "f8", "۹" to "f9", "۰" to "f10", "١" to "f1", "٢" to "f2", "٣" to "f3",
        "٤" to "f4", "٥" to "f5", "٦" to "f6", "٧" to "f7", "٨" to "f8", "٩" to "f9", "٠" to "f10", "ꙑ" to "ы",
        "ы" to "ꙑ", "г" to "ґ", "д" to "ҙ", "ш" to "ѱ", "з" to "ꙁ", "и" to "і", "і" to "ї", "я" to "ꙗ", "ꙗ" to "я",
        "е" to "ѣ", "ѡ" to "ꙍ", "о" to "ѻ", "а" to "ѣ", "э" to "є", "ъ" to "ь", "ь" to "ъ", "й" to "ј", "ј" to "й",
        "ꙉ" to "ђ", "ђ" to "ꙉ", "ч" to "ћ", "ћ" to "ч", "ҁ" to "қ", "қ" to "ҁ", "џ" to "ҷ", "ҷ" to "џ", "ф" to "ѳ",
        "у" to "ꙋ", "м" to "ѫ", "н" to "ѧ", "с" to "ѕ", "л" to "ԯ", "ԓ" to "ԯ", "ӈ" to "ԩ", "х" to "һ",
        ":" to "zwnj", "ل" to "ڵ", "\u064F" to "ۆ", "\u0650" to "ێ", "ر" to "ڕ", "د" to "ذ", "ژ" to "ظ", "ب" to "ٮ",
        "ت" to "ط", "ه" to "ھ", "ھ" to "ه", "ث" to "پ", "ز" to "ژ", "غ" to "گ", "ك" to "ک", "ا" to "آ", "ي" to "ی",
        "ک" to "ك", "ط" to "ظ", "ص" to "ض", "ی" to "ي", "ق" to "غ", "ع" to "ء", "ح" to "ہ", "ێ" to "combining_kasra",
        "ئ" to "combining_hamza_above", "ؽ" to "combining_arabic_inverted_v", "ۉ" to "combining_arabic_inverted_v",
        "ڡ" to "combining_dammah", "ة" to "combining_fatha", "إ" to "combining_hamza_below",
        "ۆ" to "combining_arabic_v", "و" to "ڡ", "م" to "ـ", "س" to "ص", "ش" to "ض", "ف" to "ڤ", "ن" to "ں"
    )
}
