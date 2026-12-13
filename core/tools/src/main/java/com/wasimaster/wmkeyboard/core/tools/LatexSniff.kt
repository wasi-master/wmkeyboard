package com.wasimaster.wmkeyboard.core.tools

/**
 * Whether a copied text is a LaTeX formula, or has some in it (#1841), for the
 * clipboard panel to draw. [LatexMath] reads whatever it is handed and never
 * fails, so it cannot answer that; this is the part that says no.
 *
 * A formula between delimiters says what it is. One copied without them, like
 * `x = \frac{a}{b}`, has only its commands to go by, so every command in it has
 * to be one [LatexMath] draws, one of them has to mean maths, and the words
 * around them may not read as a sentence. A path (`C:\beta\x`), a regular
 * expression (`\d+\w`) and a page of a LaTeX document all fall at the first.
 */
object LatexSniff {

    /** Longer than this is a document, not a formula. */
    private const val MAX_CHARS = 2_000

    /** The source of the one formula [text] is, its delimiters off, or null when it is anything else. */
    fun whole(text: String): String? {
        val t = text.trim()
        if (t.length !in 3..MAX_CHARS || ('\\' !in t && '$' !in t)) return null
        val lines = t.lines()
        if (LatexMath.displayOpen(lines[0]) != null) {
            val formula = LatexMath.display(lines, 0) ?: return null
            if (!formula.closed || formula.end != lines.size) return null
            return formula.latex.takeIf(::looksMath)
        }
        LatexMath.INLINE.matchEntire(t)?.let { match ->
            // `\(a\) and \(b\)` matches from the first mark to the last.
            return LatexMath.source(match).trim().takeIf { looksMath(it) && "\\(" !in it && "\\)" !in it }
        }
        return t.takeIf(::isBare)
    }

    /**
     * Whether [text] holds a formula between delimiters that a command marks as
     * LaTeX. `$x$` alone does not count: two prices or two shell variables on
     * one line can look like that.
     */
    fun holdsFormula(text: String): Boolean {
        if ('\\' !in text) return false
        if (LatexMath.INLINE.findAll(text).any { hasKnownCommand(LatexMath.source(it)) }) return true
        val lines = text.lines()
        return lines.indices.any { i ->
            LatexMath.displayOpen(lines[i]) != null &&
                LatexMath.display(lines, i)?.let { it.closed && hasKnownCommand(it.latex) } == true
        }
    }

    /** [lines] without the ones that are part of a display formula. */
    fun withoutDisplay(lines: List<String>): List<String> {
        if (lines.none { LatexMath.displayOpen(it) != null }) return lines
        val out = ArrayList<String>(lines.size)
        var i = 0
        while (i < lines.size) {
            val formula = LatexMath.display(lines, i)
            if (formula != null && formula.closed) {
                i = formula.end
            } else {
                out += lines[i++]
            }
        }
        return out
    }

    private fun looksMath(latex: String): Boolean = latex.isNotBlank() && latex.any { it in "\\^_=+<>" }

    private fun hasKnownCommand(latex: String): Boolean {
        var i = 0
        while (i < latex.length) {
            if (latex[i] != '\\') {
                i++
                continue
            }
            val name = commandAt(latex, i)
            if (name.length > 1 && LatexMath.knows(name)) return true
            i += 1 + name.length.coerceAtLeast(1)
        }
        return false
    }

    /** The letters after the backslash at [at]; empty for `\,` and its kind. */
    private fun commandAt(s: String, at: Int): String {
        var j = at + 1
        while (j < s.length && (s[j] in 'a'..'z' || s[j] in 'A'..'Z')) j++
        return s.substring(at + 1, j)
    }

    private enum class Piece { WORD, COMMAND, OTHER }

    /** The whole of [t] as maths with no delimiters. */
    private fun isBare(t: String): Boolean {
        if ('$' in t || '\\' !in t) return false
        // `C:\beta`: a drive, whatever the folders are called.
        if (t.length > 2 && t[1] == ':' && t[2] == '\\') return false
        val rowed = "\\\\" in t || "\\begin" in t
        if (!rowed && t.lineSequence().count { it.isNotBlank() } > 1) return false

        // What stands outside every group, in order: the part a sentence would
        // show up in. A word's length goes with it.
        val pieces = ArrayList<Pair<Piece, Int>>()
        var depth = 0
        var telling = false
        var command = false
        var relation = t.any { it in "=^_<>" }
        var i = 0
        fun put(piece: Piece, length: Int = 0) {
            if (depth == 0) pieces += piece to length
        }
        while (i < t.length) {
            val c = t[i]
            when {
                c == '\\' -> {
                    val name = commandAt(t, i)
                    if (name.isEmpty()) {
                        put(Piece.OTHER)
                        i += 2
                        continue
                    }
                    if (!LatexMath.knows(name)) return false
                    command = true
                    telling = telling || LatexMath.isTelling(name)
                    val operator = LatexMath.isOperator(name)
                    relation = relation || operator
                    i += 1 + name.length
                    if (name in RAW) {
                        val end = groupEnd(t, i) ?: return false
                        if ((name == "begin" || name == "end") && environment(t, i, end) !in ENVIRONMENTS) return false
                        i = end
                        put(Piece.OTHER)
                    } else {
                        put(if (operator) Piece.OTHER else Piece.COMMAND)
                    }
                    continue
                }
                c == '{' -> {
                    put(Piece.OTHER)
                    depth++
                }
                c == '}' -> {
                    depth--
                    if (depth < 0) return false
                }
                c.isLetter() -> {
                    val start = i
                    while (i < t.length && t[i].isLetter()) i++
                    put(Piece.WORD, i - start)
                    continue
                }
                !c.isWhitespace() -> put(Piece.OTHER)
            }
            i++
        }
        if (depth != 0 || !command || !(telling || relation)) return false
        return !readsAsProse(pieces)
    }

    /**
     * Whether words stand next to words or commands with nothing between them,
     * as they do in a sentence about maths (`let \alpha be`) and not in a
     * formula, where a named quantity has an operator beside it
     * (`speed = \frac{d}{t}`). A pair of letters can be a product or a `dx`.
     */
    private fun readsAsProse(pieces: List<Pair<Piece, Int>>): Boolean {
        var pairs = 0
        for ((k, piece) in pieces.withIndex()) {
            if (piece.first != Piece.WORD || piece.second < 2) continue
            val beside = pieces.getOrNull(k - 1)?.first ?: Piece.OTHER
            val after = pieces.getOrNull(k + 1)?.first ?: Piece.OTHER
            if (beside == Piece.OTHER && after == Piece.OTHER) continue
            if (piece.second > 2) return true
            pairs++
        }
        return pairs > 2
    }

    /** The index past the `{…}` that starts at or after [from], or null when none does or it never closes. */
    private fun groupEnd(s: String, from: Int): Int? {
        var i = from
        if (i < s.length && s[i] == '*') i++
        while (i < s.length && s[i].isWhitespace()) i++
        if (i >= s.length || s[i] != '{') return null
        var depth = 0
        while (i < s.length) {
            when (s[i]) {
                '\\' -> i++
                '{' -> depth++
                '}' -> if (--depth == 0) return i + 1
            }
            i++
        }
        return null
    }

    private fun environment(s: String, from: Int, end: Int): String =
        s.substring(from, end).trim().removeSurrounding("{", "}").removeSuffix("*")

    /** Commands whose argument is words rather than maths. */
    private val RAW = setOf(
        "text", "textrm", "textnormal", "mbox", "hbox", "textup", "textsf", "texttt", "textit", "emph", "textbf",
        "operatorname", "begin", "end", "label", "tag", "ref", "eqref", "color",
    )

    /** The environments [LatexMath] draws. `itemize` and `document` are a page, not a formula. */
    private val ENVIRONMENTS = setOf(
        "equation", "align", "aligned", "alignat", "gather", "gathered", "multline", "eqnarray", "split", "cases",
        "dcases", "rcases", "matrix", "smallmatrix", "pmatrix", "bmatrix", "Bmatrix", "vmatrix", "Vmatrix", "array",
    )
}
