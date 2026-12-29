package com.wasimaster.wmkeyboard.core.share

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Themes, layouts and snippets asked as questions of a [LinkCoder].
 *
 * It walks the tree of an export file: which key comes next, what kind of
 * value it has, whether the text is the one this place usually holds, and
 * letter by letter when it is not. A colour is first compared with the colours
 * already used, then told as red, green and blue from the ones near it.
 *
 * Reading is the same walk with the answers coming the other way, so there is
 * one function for both: what goes in is ignored while the coder reads, and
 * what comes out is the value.
 *
 * ## What it knows before the first link
 *
 * A coder that has seen nothing spends eight bits on a letter. So both sides
 * first [learn] the same bundled file: the name of every field, the choices of
 * every enum, common words, and a few dozen whole themes or layouts. The file
 * is itself packed by this class, which makes unpacking it the lesson.
 *
 * Neither this walk nor such a file may change once links are in the world;
 * see [LinkCoder]. Fields that came later are fine: a name that is not in the
 * file is spelled out.
 */
class LinkJson private constructor(private val coder: LinkCoder) {

    constructor() : this(LinkCoder())

    /** One step of a bundled lesson; see [learn]. */
    sealed interface Lesson {
        /** The fields a class has, in their order. */
        data class Fields(val path: String, val names: List<String>) : Lesson

        /** A map, and the keys it may have when those are known. */
        data class Keys(val path: String, val names: List<String>) : Lesson

        /** The values an enum has. */
        data class Choices(val path: String, val values: List<String>) : Lesson

        /** Something people write: words, not one of a few values. */
        data class Prose(val path: String) : Lesson

        /** What the fields of a class are when nobody touched them; see [defaults]. */
        data class Default(val path: String, val value: JsonObject) : Lesson

        data class Word(val text: String) : Lesson
        data class Number(val text: String) : Lesson

        /** A whole [value] of the kind [root]. */
        data class Example(val root: String, val value: JsonElement) : Lesson
    }

    private val cx = coder.contexts
    private val places = HashMap<Int, Place>()
    private val guesses = HashMap<Int, String>()
    private val given = HashMap<String, JsonObject>()

    /** The untouched value of the class at each path the lesson had one for. */
    val defaults: Map<String, JsonObject> get() = given

    /** What is known about one field, whichever object it is in. */
    private class Place(val hash: Int, val name: String) {
        val names = ArrayList<String>()
        val numbers = HashMap<String, Int>()
        var isClass = false
        var isMap = false
        var isProse = false

        var kind = KIND_TEXT
        var values = 0
        var lastKind = 0
        var lastSize = 0
        var lastAlpha = 0
        var hits = 0
        var last = ""
        var lastButOne = ""
        var label: String? = ""
        var labelBefore: String? = ""
        val after = IntArray(MOST_NAMES + 3)
        val had = BooleanArray(MOST_NAMES + 3)

        fun add(name: String): Int {
            numbers[name]?.let { return it }
            if (names.size >= MOST_NAMES) return UNKNOWN
            names += name
            return (names.size + 1).also { numbers[name] = it }
        }

        fun forget() {
            lastKind = 0
            lastSize = 0
            lastAlpha = 0
            hits = 0
            last = ""
            lastButOne = ""
            label = ""
            labelBefore = ""
            after.fill(0)
            had.fill(false)
        }

        fun copy(): Place = Place(hash, name).also {
            it.names += names
            it.numbers += numbers
            it.isClass = isClass
            it.isMap = isMap
            it.isProse = isProse
            it.kind = kind
            it.values = values
        }
    }

    private class Used(val colour: Int, var place: Int, var times: Int)

    private val palette = ArrayList<Used>()
    private var lastColour = FIRST_COLOUR
    private var firstColour = FIRST_COLOUR
    private var lastAlpha = OPAQUE
    private var language = 0
    private val said = Said()

    /** The same knowledge, to go on from here twice. */
    fun copy(): LinkJson = LinkJson(coder.copy()).also { to ->
        for ((hash, place) in places) to.places[hash] = place.copy()
        to.guesses += guesses
        to.given += given
        to.said.take(said)
    }

    /**
     * [value] as a link's characters, or null when it would take more than
     * [most] of them. Knows more afterwards, so [copy] first to write another.
     */
    fun write(root: String, value: JsonElement, most: Int = Int.MAX_VALUE): String? = whole {
        coder.write(most)
        start(root, value)
        coder.finish()
    }

    /** What [write] was given, or null when [text] is not something it made. */
    fun read(root: String, text: String): JsonElement? = whole {
        coder.read(text)
        start(root, null)
    }

    /** Null for what [check] and [require] stop: nonsense in, or too much of it. */
    private fun <T> whole(work: () -> T): T? = try {
        work()
    } catch (_: IllegalStateException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun start(root: String, value: JsonElement?): JsonElement {
        palette.clear()
        lastColour = FIRST_COLOUR
        firstColour = FIRST_COLOUR
        lastAlpha = OPAQUE
        language = 0
        for (place in places.values) place.forget()
        return value(value, place(null, root), null, 0, 0)
    }

    // ---- the lesson ----

    /** Learns everything in [lesson], a file [pack] made. [each] is told what it was. */
    fun learn(lesson: ByteArray, each: (Lesson) -> Unit = {}) {
        coder.read(lesson)
        while (true) each(step(null) ?: break)
        coder.learn()
    }

    /** [lessons] as a bundled file. */
    fun pack(lessons: List<Lesson>): ByteArray {
        coder.write()
        lessons.forEach(::step)
        ask(LESSON_END, LESSON_BITS)
        val bytes = LinkCoder.bytesOf(coder.finish())
        coder.learn()
        return bytes
    }

    private fun ask(value: Int, bits: Int): Int {
        cx[0] = hash(141, 0)
        return coder.number(value, bits, SET_LESSON, 1)
    }

    /** One lesson, or null at the end of them. */
    private fun step(lesson: Lesson?): Lesson? {
        val scratch = place(null, "x")
        val kind = ask(
            when (lesson) {
                null -> LESSON_END
                is Lesson.Fields -> 1
                is Lesson.Keys -> 2
                is Lesson.Choices -> 3
                is Lesson.Prose -> 4
                is Lesson.Default -> 5
                is Lesson.Word -> 6
                is Lesson.Number -> 7
                is Lesson.Example -> 8
            },
            LESSON_BITS,
        )
        if (kind == LESSON_END) return null
        if (kind == 6) return Lesson.Word(text((lesson as Lesson.Word?)?.text, scratch, null, 0, SET_PROSE))
        if (kind == 7) return Lesson.Number(text((lesson as Lesson.Number?)?.text, scratch, null, 0, SET_NUMBER))
        val path = text(
            when (lesson) {
                is Lesson.Fields -> lesson.path
                is Lesson.Keys -> lesson.path
                is Lesson.Choices -> lesson.path
                is Lesson.Prose -> lesson.path
                is Lesson.Default -> lesson.path
                is Lesson.Example -> lesson.root
                else -> null
            },
            scratch, null, 0, SET_NAME,
        )
        return when (kind) {
            1 -> Lesson.Fields(path, list((lesson as Lesson.Fields?)?.names, scratch, SET_NAME)).also { read ->
                find(path).let { place ->
                    read.names.forEach(place::add)
                    place.isClass = true
                }
            }
            2 -> Lesson.Keys(path, list((lesson as Lesson.Keys?)?.names, scratch, SET_NAME)).also { read ->
                find(path).let { place ->
                    read.names.forEach(place::add)
                    place.isMap = true
                }
            }
            3 -> Lesson.Choices(path, list((lesson as Lesson.Choices?)?.values, find(path), SET_TEXT))
            4 -> Lesson.Prose(path).also { find(path).isProse = true }
            5 -> Lesson.Default(path, start("default", (lesson as Lesson.Default?)?.value) as JsonObject)
                .also { given[path] = it.value }
            8 -> Lesson.Example(path, start(path, (lesson as Lesson.Example?)?.value))
            else -> error("no such lesson")
        }
    }

    private fun list(items: List<String>?, place: Place, set: Int): List<String> {
        val size = ask(items?.size ?: 0, SIZE_BITS)
        return List(size) { text(items?.get(it), place, null, 0, set) }
    }

    private fun find(path: String): Place {
        var place: Place? = null
        for (name in path.split('.')) place = place(place, name)
        return place!!
    }

    private fun place(parent: Place?, called: String): Place {
        val name = SAME_AS[called] ?: called
        val hash = when {
            // One class in many fields is one place, however deep it is.
            name in CLASSES -> hash(name) * CLASS_FACTOR
            parent == null -> hash(name)
            called == ITEM && parent.name == "rows" -> hash("row") * CLASS_FACTOR
            else -> hash(parent.hash, hash(name))
        }
        return places.getOrPut(hash) { Place(hash, called) }
    }

    // ---- the walk ----

    /**
     * [value], or the one read. [owner] is the first text of the object it is
     * in, which is mostly its name, and [index] its number in a list.
     */
    private fun value(value: JsonElement?, place: Place, owner: String?, index: Int, depth: Int): JsonElement {
        check(depth <= MOST_DEEP) { "too deep" }
        val colour = colourOf(value)
        val actual = kindOf(value, colour)
        cx[0] = hash(place.hash, 1)
        cx[1] = hash(place.hash, 2, hash(owner))
        cx[2] = hash(place.hash, 3, place.lastKind)
        cx[3] = hash(place.hash, 4, hash(place.last))
        val kind = if (coder.flag(actual == place.kind, SET_USUAL, 4)) {
            place.kind
        } else {
            coder.number(actual, KIND_BITS, SET_KIND, 4)
        }
        if (place.values++ == 0 || kind == place.lastKind) place.kind = kind
        val read = when (kind) {
            KIND_NULL -> JsonNull
            KIND_FALSE -> JsonPrimitive(false)
            KIND_TRUE -> JsonPrimitive(true)
            KIND_NUMBER -> number(text((value as? JsonPrimitive)?.content, place, owner, index, SET_NUMBER))
            KIND_COLOUR -> JsonPrimitive(colour(colour, place, hash(owner)).toLong() and 0xFFFFFFFFL)
            KIND_TEXT -> JsonPrimitive(
                text((value as? JsonPrimitive)?.content, place, owner, index, if (place.isProse) SET_PROSE else SET_TEXT),
            )
            KIND_LIST -> items(value as? JsonArray, place, owner, depth)
            else -> fields(value as? JsonObject, place, owner, index, depth)
        }
        place.lastKind = kind
        return read
    }

    private fun kindOf(value: JsonElement?, colour: Int?): Int = when (value) {
        null -> 0
        JsonNull -> KIND_NULL
        is JsonArray -> KIND_LIST
        is JsonObject -> KIND_FIELDS
        is JsonPrimitive -> when {
            value.isString -> KIND_TEXT
            value.content == "true" -> KIND_TRUE
            value.content == "false" -> KIND_FALSE
            colour != null -> KIND_COLOUR
            else -> KIND_NUMBER
        }
    }

    /** Colours are stored as whole numbers with the opacity in the top byte. */
    private fun colourOf(value: JsonElement?): Int? {
        if (value !is JsonPrimitive || value.isString || value.content.length !in COLOUR_DIGITS) return null
        val number = value.content.toLongOrNull() ?: return null
        return number.toInt().takeIf { number in 0x1000000L..0xFFFFFFFFL }
    }

    private fun number(text: String): JsonPrimitive {
        val whole = text.toLongOrNull()
        if (whole != null && whole.toString() == text) return JsonPrimitive(whole)
        require(NUMBER.matches(text)) { "not a number" }
        // Kept as it was written: 0.1 stays 0.1 whatever type reads it.
        return exact(text)
    }

    private fun items(list: JsonArray?, place: Place, owner: String?, depth: Int): JsonArray {
        val item = place(place, ITEM)
        val out = ArrayList<JsonElement>()
        while (true) {
            val i = out.size
            val first = if (i == 0) 1 else 0
            cx[0] = hash(place.hash, 11, minOf(i, 40))
            cx[1] = hash(place.hash, 12, hash(i, hash(owner)))
            cx[2] = hash(place.hash, 13, hash(hash(item.last), first))
            cx[3] = hash(place.hash, 14, hash(place.lastSize, i))
            cx[4] = hash(place.hash, 15, hash(hash(item.label), hash(item.labelBefore), first))
            cx[5] = hash(place.hash, 16, 1 - first)
            if (!coder.flag(list != null && i < list.size, SET_MORE, 6)) break
            out += value(list?.get(i), item, owner, i, depth + 1)
        }
        place.lastSize = out.size
        return JsonArray(out)
    }

    private fun fields(from: JsonObject?, place: Place, owner: String?, index: Int, depth: Int): JsonObject {
        val out = LinkedHashMap<String, JsonElement>()
        // A class says which of its known fields are there, in their order. What
        // is left, in a class or a map, says its names.
        var rest: List<Map.Entry<String, JsonElement>> = from?.entries?.toList().orEmpty()
        var own: String? = null
        fun put(name: String, value: JsonElement) {
            out[name] = value
            if (own == null && value is JsonPrimitive && value.isString) own = value.content
        }
        var last = 0
        var named = true
        if (place.isClass) {
            val known = rest.filter { it.key in place.numbers }.sortedBy { place.numbers[it.key] }
            rest = rest.filter { it.key !in place.numbers }
            cx[0] = hash(place.hash, 20)
            named = coder.flag(rest.isNotEmpty(), SET_OPAQUE, 1)
            var path = 0
            var i = 0
            while (true) {
                val label = hash(own)
                val unnamed = if (own == null) 1 else 0
                cx[0] = hash(place.hash, 121, last)
                cx[1] = hash(place.hash, 122, hash(last, label))
                cx[2] = hash(place.hash, 123, hash(last, path))
                cx[3] = hash(place.hash, 124, hash(last, if (place.after[last] == 0) 0 else 1))
                cx[4] = hash(place.hash, 125, hash(last, hash(place.label), unnamed))
                cx[5] = 126
                if (!coder.flag(i < known.size, SET_MORE_FIELDS, 6)) break
                val target = known.getOrNull(i)?.let { place.numbers.getValue(it.key) - FIRST_NAME } ?: -1
                var k = if (last == 0) 0 else last - 1
                while (true) {
                    check(k < place.names.size) { "no such field" }
                    cx[0] = hash(place.hash, 131, k)
                    cx[1] = hash(place.hash, 132, hash(k, last))
                    cx[2] = hash(place.hash, 133, hash(k, label))
                    cx[3] = hash(place.hash, 134, hash(k, if (place.had[k]) 1 else 0))
                    cx[4] = hash(135, place.hash)
                    cx[5] = hash(place.hash, 136, hash(k, path))
                    cx[6] = hash(place.hash, 137, hash(k, hash(place.label), unnamed))
                    cx[7] = hash(place.hash, 138, hash(k, index))
                    val here = coder.flag(k == target, SET_FIELD, 8)
                    place.had[k] = here
                    if (here) break
                    k++
                }
                place.after[last] = k + FIRST_NAME
                last = k + FIRST_NAME
                path = hash(path, k)
                val name = place.names[k]
                put(name, value(known.getOrNull(i)?.value, place(place, name), own, 0, depth + 1))
                i++
            }
            place.after[last] = 0
            last = 0
        }
        var i = 0
        while (named) {
            val entry = rest.getOrNull(i)
            cx[0] = hash(place.hash, 21, last)
            cx[1] = hash(place.hash, 22, hash(last, hash(own)))
            cx[2] = hash(place.hash, 23, hash(last, place.after[last]))
            cx[3] = hash(place.hash, 24, hash(last, hash(place.label), if (own == null) 1 else 0))
            cx[4] = hash(place.hash, 25, i)
            cx[5] = hash(place.hash, 26)
            var number = coder.number(entry?.let { place.numbers[it.key] ?: UNKNOWN } ?: 0, NAME_BITS, SET_NAMED, 6)
            val name = when {
                number == 0 -> null
                number == UNKNOWN -> text(entry?.key, place, owner, index, SET_NAME).also { number = place.add(it) }
                else -> place.names.getOrNull(number - FIRST_NAME) ?: error("no such name")
            }
            place.after[last] = number
            last = number
            if (name == null) break
            check(name !in out) { "twice" }
            val inside = place(place, if (place.isMap) ANY else name)
            put(name, value(entry?.value, inside, if (place.isMap) name else own, 0, depth + 1))
            i++
        }
        if (own != null) {
            place.labelBefore = place.label
            place.label = own
        }
        return JsonObject(out)
    }

    // ---- texts ----

    /** The five things a text is guessed from, best first. */
    private val keys = IntArray(GUESSES)

    /**
     * [text], or the one read. A value that is one of a few is first compared
     * with the one that was here the last time things looked like this, which
     * settles most of a layout with one question a key.
     */
    private fun text(text: String?, place: Place, owner: String?, index: Int, set: Int): String {
        val last1 = hash(place.last)
        if (set == SET_TEXT || set == SET_NUMBER) {
            val last2 = hash(place.lastButOne)
            val whose = hash(owner)
            keys[0] = hash(place.hash, hash(201, last1, last2), hash(whose, language))
            keys[1] = hash(place.hash, hash(202, last1), whose)
            keys[2] = hash(203, last1, last2)
            keys[3] = hash(place.hash, 204, whose)
            keys[4] = hash(place.hash, 205, last1)
            val guess = guess(place, last1)
            if (guess != null) {
                val hit = coder.flag(text == guess, SET_GUESS, 8)
                place.hits = (place.hits * 2 + (if (hit) 1 else 0)) and 7
                if (hit) {
                    keep(guess)
                    remember(guess, place)
                    return guess
                }
            }
        }
        val out = letters(text, place, owner, index, set, last1)
        if (set == SET_TEXT || set == SET_NUMBER) keep(out)
        remember(out, place)
        return out
    }

    /** The text most of the [keys] agree on, with the contexts to ask about it. */
    private fun guess(place: Place, last1: Int): String? {
        var best: String? = null
        var most = 0
        var who = 0
        val said = Array(GUESSES) { guesses[keys[it]] }
        for (one in said) {
            if (one == null) continue
            var votes = 0
            var mask = 0
            for (j in 0 until GUESSES) {
                if (said[j] != one) continue
                votes += VOTES[j]
                mask = mask or (1 shl j)
            }
            if (votes > most) {
                most = votes
                who = mask
                best = one
            }
        }
        if (best == null) return null
        val what = hash(best)
        cx[0] = hash(place.hash, hash(211, what), keys[1])
        cx[1] = hash(place.hash, 212, who)
        cx[2] = hash(213, who)
        cx[3] = hash(place.hash, 214, hash(who, place.hits))
        cx[4] = hash(place.hash, hash(215, what), last1)
        cx[5] = hash(216, place.hits)
        cx[6] = hash(place.hash, 217, what)
        cx[7] = hash(keys[0], 218)
        return best
    }

    private fun keep(text: String) {
        for (key in keys) guesses[key] = text
    }

    private fun remember(text: String, place: Place) {
        place.lastButOne = place.last
        place.last = text
        if (place.name == LANGUAGE) language = hash(text)
    }

    /** [text] a byte at a time, with a zero at the end. */
    private fun letters(text: String?, place: Place, owner: String?, index: Int, set: Int, last1: Int): String {
        val bytes = text?.encodeToByteArray() ?: NOTHING
        require(bytes.all { it != 0.toByte() }) { "a zero in a text" }
        val before = place.last.encodeToByteArray()
        val whose = hash(owner)
        val last2 = hash(place.lastButOne)
        val prose = set == SET_PROSE
        val which = (if (set == SET_NUMBER) 1 else 2) * SET_FACTOR
        val from = owner?.encodeToByteArray() ?: NOTHING
        val hints = if (set == SET_TEXT) initials(owner) else from
        var hinted = 1
        var start = 0
        var c1 = 0
        var c2 = 0
        var c3 = 0
        var c4 = 0
        var word = 0
        var wordBefore = 0
        val out = java.io.ByteArrayOutputStream()
        said.start()
        while (true) {
            val i = out.size()
            val same = if (i < before.size) before[i].toInt() and 0xFF else 0
            val hint = if (i < hints.size) hints[i].toInt() and 0xFF else 0
            cx[0] = hash(place.hash, 31, hash(start, i))
            cx[1] = hash(place.hash, 32, hash(start, whose, index))
            cx[2] = hash(place.hash, 33, hash(start, last1))
            cx[3] = hash(place.hash, 34, hash(start, last1, last2))
            cx[4] = hash(35, c1 or which)
            cx[5] = hash(36, c1 or (c2 shl 8) or which)
            cx[6] = hash(37, c1 or (c2 shl 8) or (c3 shl 16), which)
            cx[7] = hash(38, hash(c1 or (c2 shl 8) or (c3 shl 16) or (c4 shl 24), which))
            cx[8] = hash(39, word, which)
            cx[9] = hash(place.hash, 40, hash(same, i, c1))
            cx[10] = if (prose) hash(41, word, wordBefore) else hash(41, start, whose)
            cx[11] = if (set == SET_NUMBER) hash(42, start) else hash(43, start)
            cx[12] = hash(place.hash, hash(44, hint), hinted)
            cx[13] = if (prose) said.context() else hash(place.hash, 45, i)
            val c = coder.number(if (i < bytes.size) bytes[i].toInt() and 0xFF else 0, BYTE_BITS, set, if (set == SET_NUMBER) 12 else 14)
            if (prose) said.add(c)
            if (c == 0) break
            out.write(c)
            if (hint != c) hinted = 0
            start = hash(start, c + 1)
            c4 = c3
            c3 = c2
            c2 = c1
            c1 = c
            if (c >= 128 || c or 32 in LETTERS) {
                word = hash(word, c or 32)
            } else if (word != 0) {
                wordBefore = word
                word = 0
            }
        }
        val read = out.toByteArray()
        // A phone that found broken UTF-8 in a link found a broken link.
        val whole = read.decodeToString()
        require(whole.encodeToByteArray().contentEquals(read)) { "not text" }
        return whole
    }

    /** "Be right back!" is mostly typed as "brb". */
    private fun initials(owner: String?): ByteArray {
        if (owner == null || ' ' !in owner) return NOTHING
        return owner.split(' ').filter { it.isNotEmpty() }.joinToString("") { it.take(1).lowercase(java.util.Locale.ROOT) }
            .encodeToByteArray()
    }

    /** Everything written so far, to find where the last four letters stood before and what came next. */
    private class Said {
        private var bytes = ByteArray(1 shl 12)
        private var size = 0
        private val ends = HashMap<Int, Int>()
        private var at = 0
        private var length = 0

        fun take(from: Said) {
            bytes = from.bytes.copyOf()
            size = from.size
            ends += from.ends
        }

        fun start() {
            at = 0
            length = 0
        }

        fun context(): Int = if (length == 0) hash(50, 0) else hash(50, bytes[at].toInt() and 0xFF, minOf(length, 15))

        fun add(c: Int) {
            if (size == bytes.size) bytes = bytes.copyOf(size * 2)
            if (length > 0 && bytes[at].toInt() and 0xFF == c) {
                at++
                length++
            } else {
                length = 0
            }
            bytes[size++] = c.toByte()
            if (size < MATCH) return
            var h = 0
            for (i in size - MATCH until size) h = hash(h, bytes[i].toInt())
            val before = ends.put(h, size)
            if (length == 0 && before != null) {
                at = before
                length = 1
            }
        }
    }

    // ---- colours ----

    private fun colour(value: Int?, place: Place, owner: Int): Int {
        val colour = value ?: 0
        val n = minOf(palette.size, PALETTE)
        fun used(i: Int) = palette[palette.size - 1 - i]
        var same = -1
        for (i in 0 until n) {
            if (used(i).colour == colour) {
                same = i
                break
            }
        }
        for (i in 0 until n) {
            val one = used(i)
            cx[0] = hash(place.hash, 51, one.place)
            cx[1] = hash(52, i, n)
            cx[2] = hash(place.hash, 53, i)
            cx[3] = hash(place.hash, 54, hash(one.place, owner))
            cx[4] = hash(55, one.times)
            cx[5] = hash(place.hash, 56, one.times)
            if (!coder.flag(i == same, SET_SAME_COLOUR, 6)) continue
            one.place = place.hash
            one.times++
            palette.removeAt(palette.size - 1 - i)
            palette += one
            return one.colour
        }
        cx[0] = hash(place.hash, 61)
        cx[1] = 62
        cx[2] = hash(place.hash, 63, owner)
        cx[3] = hash(64, lastAlpha)
        cx[4] = hash(place.hash, 65, place.lastAlpha)
        var alpha = colour ushr 24
        if (coder.flag(alpha == OPAQUE, SET_OPAQUE, 5)) {
            alpha = OPAQUE
        } else {
            alpha = coder.number(alpha, BYTE_BITS, SET_ALPHA, 5)
            lastAlpha = alpha
        }
        place.lastAlpha = alpha
        if (alpha != OPAQUE) {
            // The same paint as one before, only thinner.
            var base = -1
            for (i in 0 until n) {
                if (used(i).colour and 0xFFFFFF == colour and 0xFFFFFF) {
                    base = i
                    break
                }
            }
            for (i in 0 until n) {
                cx[0] = hash(place.hash, 71, used(i).place)
                cx[1] = hash(72, i)
                cx[2] = hash(place.hash, 73)
                if (!coder.flag(i == base, SET_SAME_PAINT, 3)) continue
                val thinner = (alpha shl 24) or (used(i).colour and 0xFFFFFF)
                palette += Used(thinner, place.hash, 1)
                return thinner
            }
        }
        val new = (alpha shl 24) or paint(colour, place)
        lastColour = new
        if (palette.isEmpty()) firstColour = new
        palette += Used(new, place.hash, 1)
        return new
    }

    /** Red, green and blue, each from the ones before it and from the last and the first colour of the theme. */
    private fun paint(colour: Int, place: Place): Int {
        var fromLast = 0
        var fromFirst = 0
        var before = 0
        var beforeThat = 0
        var out = 0
        val light = (part(firstColour, 0) * 3 + part(firstColour, 1) * 6 + part(firstColour, 2)) / 10
        for (k in 0 until 3) {
            val last = part(lastColour, k)
            val first = part(firstColour, k)
            val near = (last + fromLast).coerceIn(0, 255)
            val nearFirst = (first + fromFirst).coerceIn(0, 255)
            val grey = when {
                k == 0 -> 0
                k == 1 -> before shr 3
                before == beforeThat -> 256
                else -> before - beforeThat
            }
            cx[0] = hash(81, k)
            cx[1] = hash(place.hash, 82, k)
            cx[2] = hash(83, k, before shr 2)
            cx[3] = hash(84, k, hash(before shr 4, beforeThat shr 4))
            cx[4] = hash(85, k, near shr 3)
            cx[5] = hash(86, k, nearFirst shr 3)
            cx[6] = hash(place.hash, 87, hash(k, before, beforeThat))
            cx[7] = hash(place.hash, 88, hash(k, before shr 5, beforeThat shr 5))
            cx[8] = hash(place.hash, 89, hash(k, nearFirst shr 4))
            cx[9] = hash(90, k, hash(near shr 4, before shr 4))
            cx[10] = hash(place.hash, 91, hash(k, light shr 5, before shr 5))
            cx[11] = hash(92, k, grey)
            cx[12] = hash(93, hash(k, before), beforeThat)
            cx[13] = hash(94, hash(k, near shr 2, last shr 5))
            val part = coder.number(part(colour, k), BYTE_BITS, SET_COLOUR, 14)
            fromLast = part - last
            fromFirst = part - first
            beforeThat = before
            before = part
            out = (out shl 8) or part
        }
        return out
    }

    private fun part(colour: Int, k: Int): Int = (colour ushr (16 - 8 * k)) and 0xFF

    companion object {
        private fun hash(a: Int, b: Int): Int = LinkCoder.hash(a, b)
        private fun hash(a: Int, b: Int, c: Int): Int = LinkCoder.hash(a, b, c)
        private fun hash(text: String?): Int = LinkCoder.hash(text)

        @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
        private fun exact(text: String): JsonPrimitive = kotlinx.serialization.json.JsonUnquotedLiteral(text)

        // The kinds of question, each with weights of its own.
        private const val SET_KIND = 0
        private const val SET_FIELD = 1
        private const val SET_MORE = 2
        private const val SET_TEXT = 3
        private const val SET_NUMBER = 4
        private const val SET_NAME = 5
        private const val SET_OPAQUE = 6
        private const val SET_SAME_COLOUR = 7
        private const val SET_COLOUR = 8
        private const val SET_PROSE = 9
        private const val SET_ALPHA = 10
        private const val SET_SAME_PAINT = 11
        private const val SET_MORE_FIELDS = 12
        private const val SET_NAMED = 13
        private const val SET_GUESS = 14
        private const val SET_USUAL = 15

        /** Lessons are not in links, so they may borrow. */
        private const val SET_LESSON = SET_KIND
        private const val LESSON_END = 0
        private const val LESSON_BITS = 4
        private const val SIZE_BITS = 12

        private const val KIND_BITS = 3
        private const val KIND_NULL = 0
        private const val KIND_FALSE = 1
        private const val KIND_TRUE = 2
        private const val KIND_NUMBER = 3
        private const val KIND_COLOUR = 4
        private const val KIND_TEXT = 5
        private const val KIND_LIST = 6
        private const val KIND_FIELDS = 7

        private const val BYTE_BITS = 8
        private const val NAME_BITS = 8
        private const val UNKNOWN = 1
        private const val FIRST_NAME = 2
        private const val MOST_NAMES = 250
        private const val MOST_DEEP = 40
        private const val GUESSES = 5
        private val VOTES = intArrayOf(6, 4, 3, 3, 2)
        private const val MATCH = 4
        private const val PALETTE = 24
        private const val OPAQUE = 255
        private const val FIRST_COLOUR = 0xFF202020.toInt()
        private const val CLASS_FACTOR = 31
        private const val SET_FACTOR = 0x1000193
        private val COLOUR_DIGITS = 8..10
        private val LETTERS = 'a'.code..'z'.code
        private val NOTHING = ByteArray(0)
        private val NUMBER = Regex("-?[0-9]{1,25}(\\.[0-9]{1,25})?([eE][+-]?[0-9]{1,3})?")

        private const val ITEM = "[]"
        private const val ANY = "*"
        private const val LANGUAGE = "langId"

        /** Fields that hold the same class under another name. */
        private val SAME_AS = mapOf(
            "variants" to "theme",
            "numberRow" to "row",
            "fillRow" to "row",
            "arrowRow" to "row",
            "keyGradient" to "boardGradient",
            "gradient" to "boardGradient",
            "shiftLongPress" to "longPress",
            "holdAction" to "actionAlternates",
            "flickReturn" to "flickActions",
            "scriptFontAxes" to "fontAxes",
        )
        private val CLASSES = setOf(
            "theme", "layout", "action", "actionAlternates", "flickActions", "boardGradient", "row", "fontAxes",
            "longPress", "layers", "layer",
        )
    }
}
