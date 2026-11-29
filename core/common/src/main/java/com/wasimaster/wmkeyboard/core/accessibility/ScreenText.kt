package com.wasimaster.wmkeyboard.core.accessibility

/** A box in screen pixels. Android's own Rect does nothing in a unit test on the JVM. */
data class ScreenBox(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
    val area: Long get() = width.toLong() * height

    /** The part of this box inside [other], empty when they do not meet. */
    fun within(other: ScreenBox): ScreenBox {
        val cut = ScreenBox(maxOf(left, other.left), maxOf(top, other.top), minOf(right, other.right), minOf(bottom, other.bottom))
        return if (cut.right <= cut.left || cut.bottom <= cut.top) ScreenBox(cut.left, cut.top, cut.left, cut.top) else cut
    }

    /** The smallest box round both. */
    fun with(other: ScreenBox): ScreenBox =
        ScreenBox(minOf(left, other.left), minOf(top, other.top), maxOf(right, other.right), maxOf(bottom, other.bottom))

    /** How much of the smaller of the two the other covers, 0 to 1. */
    fun overlap(other: ScreenBox): Float {
        val smaller = minOf(area, other.area)
        return if (smaller <= 0L) 0f else within(other).area.toFloat() / smaller
    }
}

/** One piece of text as an app reports it, for [ScreenText.pieces]. */
class ScreenNode(
    val text: String,
    val box: ScreenBox,
    /** The node it sits straight inside, text or not: the parts of one line share it. */
    val parent: Int,
    /** Where in the list the nearest node above it with text is, or -1. Always earlier in the list. */
    val owner: Int,
    /** Its text is its description, the words for a screen reader, rather than text it shows. */
    val described: Boolean = false,
    /** How tall its lines are, or 0 where the app did not say. */
    val lineHeight: Int = 0,
)

/** One piece of text to translate, and where it is on screen. */
data class ScreenPiece(val text: String, val box: ScreenBox, val lineHeight: Int = 0)

/** What [ScreenReader.readPieces] found; [cut] when there was more on screen than it takes. */
class ScreenPieces(val pieces: List<ScreenPiece>, val cut: Boolean)

/**
 * Turns the text nodes of a screen into the pieces Translate the screen
 * (#1592) draws over: each text once, where it is, and no more of them than
 * one read may take. Plain values in and out, so it can be tested off a phone.
 */
object ScreenText {

    /** Pieces one read hands over, and characters in one of them. */
    const val MAX_PIECES = 160
    const val MAX_PIECE_CHARS = 1_500

    /** How much of a node's letters the nodes inside it have to say for it to be left to them. */
    private const val SAID_INSIDE = 0.8f

    /** How far two pieces of one parent overlap when they are parts of the same paragraph. */
    private const val SAME_PARAGRAPH = 0.25f

    /** How far two windows overlap before the lower one counts as covered: split screen halves only touch. */
    private const val COVERED = 0.1f

    /** How far a paragraph's visible part reaches for the rest of a word cut at its edge. */
    private const val WORD_REACH = 24

    /** [text] as it is kept: no placeholders for pictures, and no space round it. */
    fun clean(text: CharSequence): String = text.toString().replace("￼", "").trim()

    /**
     * Whether there is anything to translate in [text]: letters, more than a
     * lone one unless that is a whole word (漢), and not just an address.
     */
    fun translatable(text: String): Boolean {
        val letters = letters(text)
        if (letters == 0) return false
        if (letters == 1 && !hasIdeograph(text)) return false
        if (text.any { it.isWhitespace() }) return true
        return !text.startsWith("@") && "://" !in text && !text.startsWith("www.") && '@' !in text
    }

    /** [text] no longer than a piece may be, cut after a whole word where there is one to cut after. */
    fun capped(text: String): String {
        if (text.length <= MAX_PIECE_CHARS) return text
        val head = text.substring(0, MAX_PIECE_CHARS)
        val space = head.indexOfLast { it.isWhitespace() }
        return if (space > MAX_PIECE_CHARS / 2) head.substring(0, space) else head.dropLastWhile { it.isHighSurrogate() }
    }

    /**
     * Which of the app windows [others] are read along with the one in
     * [front]: those beside it, as the other half of a split screen is. One
     * it covers is the page behind a dialog, whose text would be drawn over
     * the dialog's. In the order given, top window first.
     */
    fun beside(front: ScreenBox, others: List<ScreenBox>): List<Int> {
        val taken = arrayListOf(front)
        return others.indices.filter { index ->
            val box = others[index]
            val free = box.area > 0L && taken.none { it.overlap(box) > COVERED }
            if (free) taken += box
            free
        }
    }

    /**
     * The pieces of one window's [nodes], which come in reading order with a
     * node before the ones inside it.
     *
     * A text an app reports twice, on a row and on the label in it, is kept
     * once. Where the nodes inside a node say nearly all it says they are
     * kept, since each has its own place; where they only repeat parts of it
     * (a link in a paragraph) the whole is. Parts of one paragraph that a web
     * page reports side by side, their boxes lying over each other, are
     * joined, so the sentence is translated as one.
     *
     * Descriptions are for icons and pictures in most apps, where a
     * translation would only hide the icon. In some (Flutter's) they are all
     * the text there is, so they count only when they say more than the rest.
     */
    fun pieces(nodes: List<ScreenNode>): List<ScreenPiece> {
        val described = nodes.filter { it.described }.sumOf { letters(it.text) }
        val written = nodes.filterNot { it.described }.sumOf { letters(it.text) }
        val useDescribed = described > written
        val kept = withoutRepeats(nodes, BooleanArray(nodes.size) { useDescribed || !nodes[it].described })
        val joined = ArrayList<ScreenPiece>()
        var parent = -1
        for (index in kept) {
            val node = nodes[index]
            val last = joined.lastOrNull()
            if (last != null && node.parent == parent && last.box.overlap(node.box) > SAME_PARAGRAPH) {
                joined[joined.lastIndex] = ScreenPiece(
                    text = capped(last.text + between(last.text, node.text) + node.text),
                    box = last.box.with(node.box),
                    lineHeight = if (last.lineHeight > 0 && node.lineHeight > 0) minOf(last.lineHeight, node.lineHeight) else 0,
                )
            } else {
                joined += ScreenPiece(capped(node.text), node.box, node.lineHeight)
            }
            parent = node.parent
        }
        return joined
    }

    /** The first of [pieces] that fit the limits, and whether any were left out. */
    fun limited(pieces: List<ScreenPiece>, maxPieces: Int = MAX_PIECES, maxChars: Int = ScreenContextService.MAX_CHARS): ScreenPieces {
        val out = ArrayList<ScreenPiece>()
        var chars = 0
        for (piece in pieces) {
            if (out.size >= maxPieces || chars + piece.text.length > maxChars) return ScreenPieces(out, cut = true)
            out += piece
            chars += piece.text.length
        }
        return ScreenPieces(out, cut = false)
    }

    /**
     * The paragraphs of a long [text] that can be seen, from where each of
     * its characters is: a whole article can be one text view, of which the
     * screen shows a part. [boxes] has null for a character out of sight and
     * may stop before the text does. Each paragraph is its own piece, at its
     * own place, with its lines' height.
     */
    fun paragraphs(text: String, boxes: List<ScreenBox?>, area: ScreenBox): List<ScreenPiece> {
        val out = ArrayList<ScreenPiece>()
        var start = 0
        while (start <= text.length) {
            val end = text.indexOf('\n', start).let { if (it < 0) text.length else it }
            visible(text, start, end, boxes, area)?.let { out += it }
            start = end + 1
        }
        return out
    }

    private fun visible(text: String, start: Int, end: Int, boxes: List<ScreenBox?>, area: ScreenBox): ScreenPiece? {
        var first = -1
        var last = -1
        var bounds: ScreenBox? = null
        var line = 0
        for (index in start until minOf(end, boxes.size)) {
            val box = boxes[index]?.within(area)?.takeIf { it.area > 0L } ?: continue
            if (first < 0) first = index
            last = index
            bounds = bounds?.with(box) ?: box
            line = maxOf(line, boxes[index]?.height ?: 0)
        }
        val box = bounds ?: return null
        // A line cut by the screen's edge is whole words, not the halves in sight.
        var from = first
        while (from > start && first - from < WORD_REACH && !text[from - 1].isWhitespace()) from--
        var until = last + 1
        while (until < end && until - last < WORD_REACH && !text[until].isWhitespace()) until++
        val shown = clean(text.substring(from, until))
        return if (translatable(shown)) ScreenPiece(capped(shown), box, line) else null
    }

    /** The places in [nodes] that are kept, in order, out of those still [offered]. */
    private fun withoutRepeats(nodes: List<ScreenNode>, offered: BooleanArray): List<Int> {
        val inside = Array(nodes.size) { ArrayList<Int>() }
        val top = ArrayList<Int>()
        // What each node and all inside it come down to. An owner is always
        // earlier in the list, so from the end every node's own are ready.
        for (index in nodes.indices.reversed()) {
            val below = inside[index]
            val result: List<Int> = when {
                !offered[index] -> below
                below.isEmpty() -> listOf(index)
                else -> {
                    val whole = flat(nodes[index].text)
                    val (repeats, others) = below.partition { flat(nodes[it].text) in whole }
                    val said = repeats.sumOf { letters(nodes[it].text) }
                    if (repeats.isNotEmpty() && said >= letters(whole) * SAID_INSIDE) below else others + index
                }
            }
            val owner = nodes[index].owner
            if (owner in 0 until index) inside[owner].addAll(result) else top.addAll(result)
        }
        return top.sorted()
    }

    /** [text] on one line with single spaces, so the same words compare equal however they were laid out. */
    private fun flat(text: String): String = buildString(text.length) {
        for (char in text) {
            if (!char.isWhitespace()) append(char) else if (isNotEmpty() && last() != ' ') append(' ')
        }
    }.trimEnd()

    /** A space between two joined parts, but not where the script has none. */
    private fun between(before: String, after: String): String =
        if (before.isEmpty() || after.isEmpty() || hasIdeograph(before.takeLast(1)) || hasIdeograph(after.take(1))) "" else " "

    private fun letters(text: String): Int = text.count { it.isLetter() }

    private fun hasIdeograph(text: String): Boolean =
        text.any { it in '぀'..'ヿ' || it in '㐀'..'鿿' || it in '豈'..'﫿' }
}
