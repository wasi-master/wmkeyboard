package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.wasimaster.wmkeyboard.core.regex.releasable
import com.wasimaster.wmkeyboard.core.tools.CodeSniff
import com.wasimaster.wmkeyboard.core.tools.LatexMath
import kotlin.math.ceil

/*
 * A clip that is code, Markdown or a LaTeX formula, drawn as one (see CodeSniff): code in a
 * monospace face, coloured when its language is known; Markdown formatted.
 * The card shows a few lines of it as one Text, so a clip costs the same to
 * lay out whatever it holds; the full-text popup draws Markdown whole with
 * ChatMarkdown and can switch to the source.
 */

/** Past this length a Markdown clip's popup shows its source only: ChatMarkdown lays the whole of it out. */
internal const val ClipMarkdownRenderMax = 60_000

/** [text] as a code clip's card or popup draws it: coloured when [language] is known, plain otherwise. */
internal fun clipCodeText(text: String, language: String?, dark: Boolean): AnnotatedString =
    if (language == null) AnnotatedString(text) else highlight(text, language, dark)

/** What a clip with a [shape] is called over its text in the popup. */
internal fun clipShapeName(shape: CodeSniff.Shape, markdown: String, code: String, formula: String): String = when (shape) {
    CodeSniff.Markdown -> markdown
    is CodeSniff.Formula -> formula
    is CodeSniff.Code -> shape.language?.let(CodeSniff::displayName) ?: code
}

/** A formula clip's size on its card: a little over the text beside it, since its scripts are far smaller. */
private val ClipFormulaSize = 15.sp

/** A wide formula shrinks to its card only this far; past it the end is cut, as a long line's is. */
private const val ClipFormulaMinScale = 0.5f

/**
 * A formula clip's card body (#1841): the formula drawn, shrunk to the card's
 * width and to the height [maxLines] of text would take. No scrolling here,
 * which would fight the panel's own; holding the clip opens it at full size.
 * TalkBack reads its plain text.
 */
@Composable
internal fun ClipFormulaBody(latex: String, maxLines: Int, lineHeight: TextUnit, color: Color) {
    val scope = rememberMathScope(ClipFormulaSize)
    val box = remember(latex, scope) { scope.typesetter.layout(latex, display = true) }
    val description = remember(latex) { runCatching { LatexMath.plain(latex) }.getOrDefault(latex) }
    val pad = scope.em * 0.15f
    val width = box.width + pad * 2
    val height = box.ascent + box.descent + pad * 2
    val room = with(LocalDensity.current) {
        val line = if (lineHeight.isEm) 13.sp.toPx() * lineHeight.value else 18.sp.toPx()
        line * maxLines.coerceIn(1, 40)
    }
    Spacer(
        Modifier
            .layout { measurable, constraints ->
                val widest = if (constraints.hasBoundedWidth) constraints.maxWidth.toFloat() else width
                val k = minOf(1f, widest / width, room / height).coerceAtLeast(ClipFormulaMinScale)
                val w = ceil(minOf(width * k, widest)).toInt()
                val h = ceil(height * k).toInt()
                val placeable = measurable.measure(Constraints.fixed(w, h))
                layout(w, h) { placeable.place(0, 0) }
            }
            .clipToBounds()
            .semantics { contentDescription = description }
            .drawBehind {
                val k = size.height / height
                scale(k, k, pivot = Offset.Zero) { box.draw(this, pad, pad + box.ascent, color) }
            },
    )
}

/**
 * Markdown flattened to one styled string for a clip card: the marks go and
 * what they mean stays. Headings bold, emphasis set, code in [codeFont] on
 * [codeBackground], list markers as bullets, task boxes as ☐ and ☑, quotes in
 * [dim] italics, a link's text in [accent], table rules dropped and cells
 * spaced apart. A formula is written out on its line, `$x^2$` as `x²`; the
 * popup draws it. Nothing is clickable: a tap on the card pastes the clip.
 */
internal fun markdownPreview(
    md: String,
    accent: Color,
    dim: Color,
    codeBackground: Color,
    codeFont: FontFamily = FontFamily.Monospace,
): AnnotatedString = buildAnnotatedString {
    val code = SpanStyle(fontFamily = codeFont, background = codeBackground)
    var fence = false
    var started = false
    for (raw in withMathWritten(md).lineSequence()) {
        if (raw.trimStart().startsWith("```")) {
            fence = !fence
            continue
        }
        if (!fence && MdTableRule.matches(raw)) continue
        if (started) append('\n')
        started = true
        if (fence) {
            withStyle(code) { append(raw) }
            continue
        }
        val heading = MdHeading.matchEntire(raw)
        val task = MdTask.matchEntire(raw)
        val bullet = MdBullet.matchEntire(raw)
        val quote = MdQuote.matchEntire(raw)
        when {
            heading != null -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                appendInline(heading.groupValues[1], accent, dim, code)
            }
            task != null -> {
                append(task.groupValues[1])
                append(if (task.groupValues[2].isBlank()) "☐ " else "☑ ")
                appendInline(task.groupValues[3], accent, dim, code)
            }
            bullet != null -> {
                append(bullet.groupValues[1])
                append("• ")
                appendInline(bullet.groupValues[2], accent, dim, code)
            }
            quote != null -> withStyle(SpanStyle(color = dim, fontStyle = FontStyle.Italic)) {
                appendInline(quote.groupValues[1], accent, dim, code)
            }
            raw.trimStart().startsWith('|') ->
                appendInline(raw.trim().trim('|').split('|').joinToString("   ") { it.trim() }, accent, dim, code)
            else -> appendInline(raw, accent, dim, code)
        }
    }
}

/**
 * [md] with its LaTeX formulas written out in Unicode, outside fenced code and
 * code spans. Only text with a backslash command in it is touched, so a price
 * list's dollars stay.
 */
private fun withMathWritten(md: String): String {
    if ('\\' !in md || !LatexMath.contains(md)) return md
    val lines = md.lines()
    val out = ArrayList<String>(lines.size)
    var fence = false
    var i = 0
    while (i < lines.size) {
        val line = lines[i]
        if (line.trimStart().startsWith("```")) fence = !fence
        val block = if (fence) null else LatexMath.display(lines, i)
        if (block != null) {
            out += LatexMath.plain(block.latex, lines = true)
            i = block.end
            continue
        }
        out += if (fence || '`' in line) {
            line
        } else {
            LatexMath.INLINE.replace(line) { match -> LatexMath.plain(LatexMath.source(match)) }
        }
        i++
    }
    return out.joinToString("\n")
}

/** One line's inline marks: images, links, code spans, bold, strikethrough, italics. */
private fun AnnotatedString.Builder.appendInline(line: String, accent: Color, dim: Color, code: SpanStyle) {
    var at = 0
    for (m in MdInline.findAll(line)) {
        append(line, at, m.range.first)
        val g = m.groups
        when {
            g[1] != null -> withStyle(SpanStyle(color = dim)) { append(g[1]!!.value.ifEmpty { "🖼" }) }
            g[2] != null -> withStyle(SpanStyle(color = accent, textDecoration = TextDecoration.Underline)) { append(g[2]!!.value) }
            g[3] != null -> withStyle(code) { append(g[3]!!.value) }
            g[5] != null -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(g[5]!!.value) }
            g[6] != null -> withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) { append(g[6]!!.value) }
            g[7] != null -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(g[7]!!.value) }
            g[8] != null -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(g[8]!!.value) }
            else -> append(m.value)
        }
        at = m.range.last + 1
    }
    append(line, at, line.length)
}

// Built on first use and let go of when the keyboard has been away for a
// while: together this file's patterns hold about 53 KB of native ICU sets.
private val MdHeading by releasable { Regex("""^#{1,6} (.*)$""") }
private val MdTask by releasable { Regex("""^(\s*)[-*+] \[([ xX])\] (.*)$""") }
private val MdBullet by releasable { Regex("""^(\s*)[-*+] (.*)$""") }
private val MdQuote by releasable { Regex("""^> ?(.*)$""") }
private val MdTableRule by releasable { Regex("""^\s*\|?\s*:?-{3,}:?\s*(?:\|\s*:?-{3,}:?\s*)+\|?\s*$""") }

/** Groups: 1 image alt, 2 link text, 3 code, 4 bold mark, 5 bold, 6 strikethrough, 7 and 8 italics. */
private val MdInline by releasable {
    Regex(
        """!\[([^\]\n]*)\]\([^)\n]*\)""" +
            """|\[([^\]\n]+)\]\([^)\n]*\)""" +
            """|`([^`\n]+)`""" +
            """|(\*\*|__)(?=\S)(.+?)(?<=\S)\4""" +
            """|~~(?=\S)(.+?)(?<=\S)~~""" +
            """|(?<![\w*])\*(?=\S)([^*\n]+?)(?<=\S)\*(?!\*)""" +
            """|(?<![\w_])_(?=\S)([^_\n]+?)(?<=\S)_(?![\w_])""",
    )
}
