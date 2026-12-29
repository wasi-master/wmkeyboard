package com.wasimaster.wmkeyboard.core.script

/**
 * The right-to-left languages that quote with « », the way Persian does: its
 * own name for the marks is گیومه, and its standard keyboard has them on Shift.
 * Persian and Dari, the other languages of Iran that write as Persian does, and
 * Kurdish in the Arabic script.
 *
 * Not every language of the script: Urdu, Sindhi and Punjabi quote with “ ”, as
 * the shared quote key already offers first, and Arabic uses both.
 */
private val GuillemetLanguages = setOf(
    "fa", "prs", "haz", "azb", "glk", "mzn", "lrc", "lki", "bqi", "sdh", "ckb",
)

/**
 * The holds of the `"` key for this language, from the [holds] the layout gives
 * it (#2026). The shared symbols page puts « » fourth and fifth, behind the
 * curly quotes, so a Persian typist saw “ on the key and took the wide ≪ off
 * the ≤ key, a maths sign, for the quote. Here they come first, which also puts
 * « in the key's corner. A layout that wrote a list of its own keeps it.
 */
fun LanguageDef.quoteHolds(holds: List<String>): List<String> =
    if (id in GuillemetLanguages && holds == SharedQuoteHolds) {
        Guillemets + (holds - Guillemets.toSet())
    } else {
        holds
    }

/** Drawn « then », as the brackets are, on a grid that is laid out left to right on every board. */
private val Guillemets = listOf("«", "»")

/** What the shared symbols page holds behind its `"`. */
internal val SharedQuoteHolds = listOf("“", "”", "„", "«", "»")
