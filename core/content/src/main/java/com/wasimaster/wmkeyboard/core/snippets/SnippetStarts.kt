package com.wasimaster.wmkeyboard.core.snippets

import java.util.Locale

/**
 * Snippets offered by the start of what they insert ([Snippet.offerFrom]),
 * rather than by a trigger (#1714, #1740).
 *
 * Type `987` and a snippet holding the phone number `9876-54321` is offered on
 * the strip, and still is at `9876`, where a trigger of `987` had nothing more
 * to say. Give one snippet the expansions `#learning`, `#todo`, `#timely` and
 * `#tomorrow`, and `#` offers all four while `#t` narrows them to the three
 * that go on that way. A tap puts the whole expansion in place of what was
 * typed.
 *
 * What is matched is the run in front of the cursor since the last space, as
 * the field holds it, against the start of each expansion, in any case. A run
 * that opens like a number (a digit or a `+`) is compared without the marks a
 * number is written with, so `98765` still finds `9876-54321` and `12345`
 * finds `123.456.789-00`. Pure, so it is tested off the device.
 */
object SnippetStarts {

    /** Most characters a snippet may ask to see typed before it is offered. */
    const val MAX_FROM = 6

    /** Most chips one offer carries; the strip scrolls past the ones that fit. */
    const val MAX_OFFERS = 12

    /** What a number is written with between its digits, left out of the comparison. */
    private const val NUMBER_MARKS = " -./()"

    /** One expansion of [snippet] that begins with what was typed. */
    data class Hit(val snippet: Snippet, val expansion: String)

    /**
     * The expansions of [snippets] that [typed] is the start of, in the
     * snippets' order and each snippet's own, at most [limit]. A snippet is
     * asked only once [typed] is as long as its [Snippet.offerFrom]; one with
     * 0 never is. An expansion already typed in full, a picture, and an
     * expansion with a template variable in it (whose text is not known until
     * it goes in) are left out.
     */
    fun find(snippets: List<Snippet>, typed: String, limit: Int = MAX_OFFERS): List<Hit> {
        if (typed.isEmpty() || typed.any(Char::isWhitespace)) return emptyList()
        val number = typed[0].isDigit() || typed[0] == '+'
        val want = key(typed, number)
        if (want.isEmpty()) return emptyList()
        val out = ArrayList<Hit>()
        for (snippet in snippets) {
            if (snippet.offerFrom <= 0 || snippet.image != null || typed.length < snippet.offerFrom) continue
            for (raw in snippet.expansions()) {
                if (raw.isBlank() || '{' in raw) continue
                val have = key(raw, number)
                if (have.length > want.length && have.startsWith(want)) {
                    out += Hit(snippet, raw)
                    if (out.size >= limit) return out
                }
            }
        }
        return out
    }

    /** [text] as it is compared: lower case, and as a number without its marks when [number]. */
    internal fun key(text: String, number: Boolean): String {
        val lower = text.lowercase(Locale.ROOT)
        return if (number) lower.filterNot { it in NUMBER_MARKS } else lower
    }
}
