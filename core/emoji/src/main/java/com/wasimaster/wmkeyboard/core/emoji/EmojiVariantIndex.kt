package com.wasimaster.wmkeyboard.core.emoji

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream

/**
 * Exact RGI skin-toned sequences, keyed by their tone-free base emoji.
 *
 * Data comes from the bundled `emoji/variants.tsv` (generated straight out
 * of Unicode's emoji-test.txt by tools/emoji/generate_catalog.py), so every
 * sequence here is a real, fully-qualified emoji — no runtime composition
 * that could produce an unsupported combination.
 *
 * Tone indices are Fitzpatrick 1..5 (🏻..🏿); 0 means "no tone" (the
 * neutral yellow base). Bases like the handshake carry two independent
 * tone slots — [tonedPair] resolves any left/right combination.
 */
class EmojiVariantIndex private constructor(private val rows: StoredTable<Rows>) {

    private class Rows(
        /** Every base with tones, sorted. */
        val bases: PackedStrings,
        /** Base `b`'s rows are `rowStart[b] until rowStart[b + 1]`, in file order. */
        val rowStart: IntArray,
        /** Each row's tones as octal digits, first tone first: 3 is 🏽, 1,4 is `0o14`. */
        val tones: IntArray,
        val sequences: PackedStrings,
    ) {
        /** The first of base [b]'s rows whose tones are [code], or null. */
        fun sequence(b: Int, code: Int): String? {
            for (r in rowStart[b] until rowStart[b + 1]) if (tones[r] == code) return sequences[r]
            return null
        }

        fun writeTo(out: DataOutputStream) {
            bases.writeTo(out)
            for (at in rowStart) out.writeInt(at)
            sequences.writeTo(out)
            for (code in tones) out.writeShort(code)
        }

        companion object {
            fun readFrom(input: DataInputStream): Rows {
                val bases = PackedStrings.readFrom(input)
                val rowStart = IntArray(bases.size + 1) { input.readInt() }
                val sequences = PackedStrings.readFrom(input)
                return Rows(bases, rowStart, IntArray(sequences.size) { input.readUnsignedShort() }, sequences)
            }
        }
    }

    /**
     * Drops the decoded table, about 60 KB; the next question decodes it
     * again. Only a long press and a default skin tone ask any.
     */
    fun release() {
        rows.release()
    }

    /** Whether the table is decoded, so the next question costs only a lookup. */
    val isWarm: Boolean get() = rows.isDecoded

    /** Decodes the table ahead of the first question. Call off the main thread. */
    fun warm() {
        rows.get()
    }

    /** True when [base] has any skin-tone variants at all. */
    fun hasTones(base: String): Boolean = rows.get().bases.indexOf(base) >= 0

    /** True when [base] supports two independent tones (handshake, couples…). */
    fun hasDualTones(base: String): Boolean {
        val rows = rows.get()
        val b = rows.bases.indexOf(base)
        if (b < 0) return false
        for (r in rows.rowStart[b] until rows.rowStart[b + 1]) if (rows.tones[r] in DUAL_CODES) return true
        return false
    }

    /**
     * The five uniformly-toned variants of [base], in tone order 1..5.
     * Empty when the base takes no tones.
     */
    fun uniformVariants(base: String): List<String> {
        val rows = rows.get()
        val b = rows.bases.indexOf(base)
        if (b < 0) return emptyList()
        return (1..5).mapNotNull { tone -> rows.sequence(b, tone) }
    }

    /**
     * The RGI sequence for [base] with the given tones, where 0 = neutral.
     * Equal (or single-slot) tones resolve to the uniform variant; mixed
     * pairs to the per-person sequence. Null when that combination has no
     * RGI form (mixing one toned and one neutral person, for instance).
     */
    fun tonedPair(base: String, first: Int, second: Int = first): String? {
        if (first == 0 && second == 0) return base
        val rows = rows.get()
        val b = rows.bases.indexOf(base)
        if (b < 0) return null
        // No row holds a neutral or unknown tone, so neither can match.
        if (first !in 1..5 || second !in 1..5) return null
        val want = if (first == second) first else first * TONE_RADIX + second
        return rows.sequence(b, want)
    }

    /**
     * The face to show for [base] in suggestions and search, given a global
     * default [tone] (0 = neutral) and, optionally, the tone last picked for
     * this base. When [overrideWithPreferred] is on and [preferred] is set it
     * wins; otherwise the default tone is applied. Falls back to [base] when a
     * tone has no RGI form (an emoji that takes no tones).
     */
    fun tonedDisplay(
        base: String,
        tone: Int,
        preferred: String? = null,
        overrideWithPreferred: Boolean = false,
    ): String {
        if (overrideWithPreferred && preferred != null) return preferred
        if (tone == 0) return base
        return tonedPair(base, tone) ?: base
    }

    /**
     * All variants a long-press popup should offer for [base]: the neutral
     * base plus the uniform tone row. (Dual-tone combinations are picked
     * through the two-slot selector, not listed exhaustively.)
     */
    fun popupVariants(base: String): List<String> {
        val uniform = uniformVariants(base)
        return if (uniform.isEmpty()) listOf(base) else listOf(base) + uniform
    }

    companion object {

        /** Tones are 1..5, so each fits an octal digit and no code has a zero digit. */
        private const val TONE_RADIX = 8

        /** Codes of exactly two tones: 0o11..0o55. */
        private val DUAL_CODES = TONE_RADIX until TONE_RADIX * TONE_RADIX

        /** Rows with more tones than this are skipped; RGI has none past two. */
        private const val MAX_TONES = 4

        private val NONE by lazy { EmojiVariantIndex(stored(Rows(PackedStrings.EMPTY, IntArray(1), IntArray(0), PackedStrings.EMPTY))) }

        fun empty(): EmojiVariantIndex = NONE

        private fun stored(rows: Rows): StoredTable<Rows> = StoredTable(write = rows::writeTo, read = Rows::readFrom)

        /**
         * Parses `base<TAB>tones<TAB>sequence` rows; tones is "3" or "1,4".
         *
         * The keyboard holds the index all along and hardly ever asks it
         * anything, so it is stored deflated (see [StoredTable]): the 2,040
         * rows over 332 bases were 91 KB as sorted arrays (ART object sizes
         * modelled on a desktop JVM, 2026-12-28).
         */
        fun load(stream: InputStream): EmojiVariantIndex {
            val map = HashMap<String, MutableList<Pair<Int, String>>>()
            stream.bufferedReader().useLines { lines ->
                for (line in lines) {
                    if (line.isBlank() || line.startsWith("#")) continue
                    val parts = line.split('\t')
                    if (parts.size < 3) continue
                    val tones = parts[1].split(',').mapNotNull { it.trim().toIntOrNull() }
                    if (tones.isEmpty() || tones.size > MAX_TONES || tones.any { it !in 1..5 }) continue
                    val code = tones.fold(0) { acc, t -> acc * TONE_RADIX + t }
                    map.getOrPut(parts[0]) { mutableListOf() }.add(code to parts[2])
                }
            }
            val bases = PackedStrings.ofSorted(map.keys)
            val rowStart = IntArray(bases.size + 1)
            val rows = ArrayList<Pair<Int, String>>()
            for (b in 0 until bases.size) {
                rows.addAll(map.getValue(bases[b]))
                rowStart[b + 1] = rows.size
            }
            val tones = IntArray(rows.size) { rows[it].first }
            return EmojiVariantIndex(stored(Rows(bases, rowStart, tones, PackedStrings.of(rows.map { it.second }))))
        }
    }
}
