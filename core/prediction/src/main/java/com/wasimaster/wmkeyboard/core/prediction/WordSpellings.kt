package com.wasimaster.wmkeyboard.core.prediction

import java.io.File

/**
 * The capitalisations the user gives one word, and the words each is written
 * after: "WM Keyboard" and an ordinary "keyboard" (#1823).
 *
 * [UserLexicon] keeps one spelling a word, decided by majority, which is right
 * for "Boston" and cannot hold both of these. This is asked first, with the
 * word before: a spelling written after that word [LEAD] times, and more often
 * than any other there, is the one offered. Nothing said about that word
 * before, the one spelling the lexicon keeps stands.
 *
 * Only spellings the user typed or picked themselves are told to [note], never
 * auto-capitalize's, and never at the start of a sentence, where the capital
 * belongs to the sentence. A word is kept from its first capital on, so the
 * everyday words nobody capitalises cost nothing.
 *
 * One line per spelling in `learning/word_spellings.tsv`: the spelling, how
 * often it was written, then the words before it and how often after each. A
 * null [file] (direct boot) keeps it in memory only.
 */
class WordSpellings(private val file: File?) {

    /**
     * One spelling and the words before it, the longest unseen first, in two
     * arrays side by side: at most [MAX_CONTEXTS] of them, so a search is
     * short, and a map of its own per spelling took most of this store's memory.
     */
    private class Shape(val spelling: String, var total: Int = 0) {
        private var before = arrayOfNulls<String>(2)
        private var counts = ByteArray(2)
        var contexts = 0
            private set

        private fun indexOf(word: String): Int {
            for (i in 0 until contexts) if (before[i] == word) return i
            return -1
        }

        /** Sightings after [word], 0 when there were none. */
        fun countAfter(word: String): Int = indexOf(word).let { if (it < 0) 0 else counts[it].toInt() }

        /** Sets the count after [word] where it stands, or adds it as the newest. */
        fun set(word: String, count: Int) {
            val at = indexOf(word)
            if (at < 0) append(word, count) else counts[at] = count.toByte()
        }

        /** Adds [word], which is not here yet, as the newest. */
        fun append(word: String, count: Int) {
            if (contexts == before.size) {
                val size = if (contexts < GROWN) contexts * 2 else contexts + GROWN / 2
                before = before.copyOf(size)
                counts = counts.copyOf(size)
            }
            before[contexts] = word
            counts[contexts++] = count.toByte()
        }

        /** Removes [word] and gives back the string it was filed under, which other spellings may share. */
        fun take(word: String): String? {
            val at = indexOf(word)
            return if (at < 0) null else before[at].also { removeAt(at) }
        }

        fun dropFirst() = removeAt(0)

        private fun removeAt(at: Int) {
            before.copyInto(before, at, at + 1, contexts)
            counts.copyInto(counts, at, at + 1, contexts)
            before[--contexts] = null
        }

        inline fun forEachContext(action: (String, Int) -> Unit) {
            for (i in 0 until contexts) action(before[i] ?: continue, counts[i].toInt())
        }
    }

    /** Keyed by the word in small letters, the least recently used first. */
    private val words = object : LinkedHashMap<String, MutableList<Shape>>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, MutableList<Shape>>) = size > MAX_WORDS
    }

    /** Whether anything changed since the file was last written, so a [save] with nothing to say costs no disk. */
    private var unsaved = false

    init {
        load()
    }

    /** [word] was written this way after [previous]. True when that is worth a [save]. */
    @Synchronized
    fun note(previous: String?, word: String): Boolean {
        val before = contextOf(previous) ?: return false
        if (!storable(word)) return false
        val key = word.lowercase()
        val shapes = words[key] ?: if (word == key) return false else ArrayList<Shape>(2).also { words[key] = it }
        val shape = shapes.firstOrNull { it.spelling == word } ?: Shape(word).also { new ->
            if (shapes.size >= MAX_SHAPES) shapes.remove(shapes.minBy { it.total })
            shapes.add(new)
        }
        shape.total++
        if (shape.total > MAX_TOTAL) for (s in shapes) s.total = (s.total + 1) / 2
        val count = shape.countAfter(before)
        val filed = shape.take(before) ?: before
        // At the top a new sighting counts against the others instead, so a
        // habit that changed is followed in a few words.
        if (count >= MAX_AFTER) {
            for (s in shapes) {
                if (s === shape) continue
                when (val seen = s.countAfter(before)) {
                    0 -> Unit
                    1 -> s.take(before)
                    else -> s.set(before, seen - 1)
                }
            }
        }
        // Put back last, so the word before that is longest unseen goes first.
        if (shape.contexts >= MAX_CONTEXTS) shape.dropFirst()
        shape.append(filed, (count + 1).coerceAtMost(MAX_AFTER))
        unsaved = true
        return true
    }

    /** How [word] is written after [previous], or null when nothing there decides it. */
    @Synchronized
    fun after(previous: String?, word: String): String? {
        val before = contextOf(previous) ?: return null
        val shapes = words[word.lowercase()] ?: return null
        val lead = shapes.maxByOrNull { it.countAfter(before) } ?: return null
        val count = lead.countAfter(before)
        return lead.spelling.takeIf { count >= LEAD && shapes.none { it !== lead && it.countAfter(before) >= count } }
    }

    /**
     * The other way the user writes [shown], to be offered beside it: one
     * written after [previous] before, or else one written often enough next
     * to [shown] to be a spelling of its own and not a slip of Shift.
     */
    @Synchronized
    fun other(previous: String?, shown: String): String? {
        val shapes = words[shown.lowercase()] ?: return null
        val others = shapes.filter { it.spelling != shown }
        if (others.isEmpty()) return null
        contextOf(previous)?.let { before ->
            others.maxByOrNull { it.countAfter(before) }?.takeIf { it.countAfter(before) > 0 }?.let { return it.spelling }
        }
        val usual = shapes.firstOrNull { it.spelling == shown }?.total ?: 0
        return others.maxByOrNull { it.total }?.takeIf { it.total >= LEAD && it.total * RARE >= usual }?.spelling
    }

    /** Whether [word], capitals and all, is a way the user writes it. */
    @Synchronized
    fun holds(word: String): Boolean = words[word.lowercase()]?.any { it.spelling == word } == true

    /** Forgets every spelling of [word]. True when there was one. */
    @Synchronized
    fun forget(word: String): Boolean = (words.remove(word.lowercase()) != null).also { if (it) unsaved = true }

    /** Forgets the words (in small letters) [keep] says no to. True when any went. */
    @Synchronized
    fun retain(keep: (String) -> Boolean): Boolean = words.keys.retainAll { keep(it) }.also { if (it) unsaved = true }

    /** Drops what is in memory for what the file says, after something else rewrote or deleted it. */
    @Synchronized
    fun reload() {
        words.clear()
        unsaved = false
        load()
    }

    /** Writes the file, unless nothing changed since it was last written. */
    fun save() {
        val target = file ?: return
        val text = synchronized(this) {
            if (!unsaved) return
            unsaved = false
            buildString {
                for (shapes in words.values) {
                    for (shape in shapes) {
                        append(shape.spelling).append('\t').append(shape.total)
                        shape.forEachContext { before, count -> append('\t').append(before).append('\t').append(count) }
                        append('\n')
                    }
                }
            }
        }
        runCatching {
            target.parentFile?.mkdirs()
            val part = File(target.parentFile, target.name + ".part")
            part.writeText(text)
            if (!part.renameTo(target)) {
                target.writeText(text)
                part.delete()
            }
        }.onFailure { synchronized(this) { unsaved = true } }
    }

    @Synchronized
    private fun load() {
        val source = file?.takeIf { it.isFile } ?: return
        // "the" stands before hundreds of words. One string for all of them.
        val shared = HashMap<String, String>()
        runCatching {
            source.forEachLine { line ->
                val parts = line.split('\t')
                val total = parts.getOrNull(1)?.toIntOrNull() ?: return@forEachLine
                if (!storable(parts[0])) return@forEachLine
                val shape = Shape(parts[0], total)
                for (i in 2 until parts.size - 1 step 2) {
                    val count = parts[i + 1].toIntOrNull() ?: continue
                    shape.set(shared.getOrPut(parts[i]) { parts[i] }, count.coerceIn(1, MAX_AFTER))
                }
                words.getOrPut(parts[0].lowercase()) { ArrayList(2) }.add(shape)
            }
        }
    }

    /** The word before as it is filed, or null at a sentence start and wherever there is none. */
    private fun contextOf(previous: String?): String? =
        previous?.takeIf { !WordContext.isSentinel(it) && storable(it) }?.lowercase()

    private fun storable(word: String): Boolean = word.isNotEmpty() && word.none { it == '\t' || it == '\n' || it == '\r' }

    private companion object {
        /** Sightings after one word that make a spelling the one offered there. */
        const val LEAD = 2

        /** A spelling this many times rarer than the one shown is a slip, not a choice. */
        const val RARE = 4

        const val MAX_WORDS = 2_000
        const val MAX_SHAPES = 3
        const val MAX_CONTEXTS = 24

        /** Contexts a spelling's arrays double up to; past it they grow by half this, to end at [MAX_CONTEXTS]. */
        const val GROWN = 16

        /** Sightings kept after one word, so a habit of years is turned round in a few. */
        const val MAX_AFTER = 4
        const val MAX_TOTAL = 200
    }
}
