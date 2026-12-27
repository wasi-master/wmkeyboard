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

    private class Shape(val spelling: String, var total: Int = 0) {
        val after = LinkedHashMap<String, Int>()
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
        val count = shape.after.remove(before) ?: 0
        // At the top a new sighting counts against the others instead, so a
        // habit that changed is followed in a few words.
        if (count >= MAX_AFTER) {
            for (s in shapes) {
                if (s === shape) continue
                val less = (s.after[before] ?: continue) - 1
                if (less > 0) s.after[before] = less else s.after.remove(before)
            }
        }
        // Put back last, so the word before that is longest unseen goes first.
        shape.after[before] = (count + 1).coerceAtMost(MAX_AFTER)
        if (shape.after.size > MAX_CONTEXTS) shape.after.remove(shape.after.keys.first())
        unsaved = true
        return true
    }

    /** How [word] is written after [previous], or null when nothing there decides it. */
    @Synchronized
    fun after(previous: String?, word: String): String? {
        val before = contextOf(previous) ?: return null
        val shapes = words[word.lowercase()] ?: return null
        val lead = shapes.maxByOrNull { it.after[before] ?: 0 } ?: return null
        val count = lead.after[before] ?: 0
        return lead.spelling.takeIf { count >= LEAD && shapes.none { it !== lead && (it.after[before] ?: 0) >= count } }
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
            others.filter { before in it.after }.maxByOrNull { it.after.getValue(before) }?.let { return it.spelling }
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
                        for ((before, count) in shape.after) append('\t').append(before).append('\t').append(count)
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
        runCatching {
            source.forEachLine { line ->
                val parts = line.split('\t')
                val total = parts.getOrNull(1)?.toIntOrNull() ?: return@forEachLine
                if (!storable(parts[0])) return@forEachLine
                val shape = Shape(parts[0], total)
                for (i in 2 until parts.size - 1 step 2) {
                    parts[i + 1].toIntOrNull()?.let { shape.after[parts[i]] = it.coerceIn(1, MAX_AFTER) }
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
        /** Sightings kept after one word, so a habit of years is turned round in a few. */
        const val MAX_AFTER = 4
        const val MAX_TOTAL = 200
    }
}
