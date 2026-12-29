package com.wasimaster.wmkeyboard.core.settings

import com.wasimaster.wmkeyboard.core.share.LinkCoder
import com.wasimaster.wmkeyboard.core.share.LinkSeal

/**
 * Settings small enough to be a link: only the ones that were changed, each
 * told by its number, and most of them by nothing else.
 *
 * Both phones have the bundled [SettingCodes] table: the names, what a switch
 * is when nobody touched it, and the choices a list offers. So the link says
 * which settings were changed, which a switch needs no more than, and for the
 * rest which choice or which number. The answers go through a [LinkCoder], so
 * neighbours cost less than strangers and a likely answer costs next to
 * nothing. Thirty changed switches come to about forty characters.
 *
 * In the order they are asked:
 *
 * 1. How many settings there are.
 * 2. For each setting in the table, from the first: is this one changed? Until
 *    all of them have been told.
 * 3. After each yes, the value. A switch is asked whether it is the other way
 *    round from how it comes. A choice is one of the setting's own, any choice
 *    in the table, a list of those, or runs of choices and letters. A decimal
 *    is hundredths, or its four bytes.
 *
 * ## Versions
 *
 * The two phones are rarely on the same release, so a link has to be readable
 * from both sides for good:
 *
 * - A setting newer than the reader has a number past the end of its table.
 *   Those come last, so everything before them is read and the rest is
 *   counted in [Read.Settings.skipped].
 * - A choice newer than the reader drops only the setting it is in.
 * - A setting that is gone keeps its number, its type and its choices, marked
 *   retired, so it is stepped over.
 * - The questions, their order and what they are guessed from never change. A
 *   better way is another format, which [LinkSeal] has a bit for; this one
 *   stays readable.
 */
object SettingsLink {

    /** What a link turned out to be. */
    sealed interface Read {
        /** [skipped] settings were left out: this version does not have them, or not that choice of them. */
        data class Settings(val entries: List<SettingsBackup.Entry>, val skipped: Int) : Read

        /** Written by a later version, in a way this one cannot read. */
        data object Newer : Read

        /** Cut short, mistyped, or never a settings link. */
        data object Damaged : Read
    }

    /**
     * [entries] as a link's characters. The ones [codes] will not let travel
     * ([SettingCodes.shareable]) are left out; null when that leaves nothing,
     * or more than [most] characters.
     */
    fun write(entries: List<SettingsBackup.Entry>, codes: SettingCodes, most: Int = MOST): String? {
        val numbered = entries
            .mapNotNull { entry -> codes.shareable(entry)?.let { codes.numberOf(it.name)!! to it } }
            .distinctBy { it.first }
            .sortedBy { it.first }
        if (numbered.isEmpty()) return null
        val walk = Walk(codes)
        walk.coder.write(most)
        return try {
            walk.settings(numbered)
            LinkSeal.seal(walk.coder.finish())
        } catch (_: IllegalStateException) {
            null
        }
    }

    fun read(text: String, codes: SettingCodes): Read {
        val body = when (val opened = LinkSeal.open(text)) {
            is LinkSeal.Opened.Whole -> opened.body
            LinkSeal.Opened.Newer -> return Read.Newer
            LinkSeal.Opened.Damaged -> return Read.Damaged
        }
        val walk = Walk(codes)
        walk.coder.read(body)
        return try {
            walk.settings(null)
        } catch (_: IllegalStateException) {
            Read.Damaged
        } catch (_: IllegalArgumentException) {
            Read.Damaged
        } catch (_: ArithmeticException) {
            // A number past what its type holds, which only a link written by hand has.
            Read.Damaged
        }
    }

    /** More than any chat takes. */
    private const val MOST = 16 * 1024

    /** Slots enough for one link, which is all it ever learns from. */
    private const val SLOT_BITS = 15

    /** The settings there were when this format began. Only a guess hangs on it: it stays when the table grows. */
    private const val SPAN = 1588

    private const val HUNDRED = 100
    private const val MOST_SETTINGS = 20_000
    private const val MOST_PARTS = 10_000

    // The kinds of question.
    private const val SET_CHANGED = 0
    private const val SET_SWITCH = 1
    private const val SET_FORM = 2
    private const val SET_LENGTH = 3
    private const val SET_DIGITS = 4
    private const val SET_WORD = 5
    private const val SET_LETTER = 6
    private const val SET_CHOICE = 7

    /** What a text is told as. */
    private const val OWN_CHOICE = 0
    private const val ANY_CHOICE = 1
    private const val LIST = 2
    private const val RUNS = 3

    // Numbers are kept apart by what they count.
    private const val COUNT = 1
    private const val ITEMS = 2
    private const val VALUE = 3
    private const val WORD = 4
    private const val BITS = 5

    /** The runs a text is cut into: what could be a choice, and what is between them. */
    private val RUN = Regex("[A-Za-z0-9_-]+|[^A-Za-z0-9_-]+")

    /**
     * The questions, asked once for both directions: an argument is the answer
     * when writing and ignored when reading, and the result is the answer.
     */
    private class Walk(private val codes: SettingCodes) {
        val coder = LinkCoder(SLOT_BITS)
        private val cx = coder.contexts

        init {
            // What any link is like, so that the first settings do not pay for
            // it: few settings are changed, near each other, and a switch that
            // is in a link at all was turned.
            for (apart in LESSON) {
                var near = 0
                for (i in 0 until ROUNDS * apart) {
                    val changed = i % apart == apart - 1 || (near > 0 && i % 3 == 0)
                    changed(changed, bucket(1, apart), near, near > 0 && i % 2 == 0)
                    near = ((near shl 1) or (if (changed) 1 else 0)) and NEAR
                }
            }
            repeat(SWITCHES) { turned(true, known = true) }
        }

        fun settings(numbered: List<Pair<Int, SettingsBackup.Entry>>?): Read {
            val count = number(numbered?.size?.toLong() ?: 0, COUNT)
            require(count in 1..MOST_SETTINGS) { "no settings" }
            val out = ArrayList<SettingsBackup.Entry>()
            var told = 0
            var at = 0
            var near = 0
            var family = ""
            while (told < count) {
                // Past the end of this build's table: a later version's
                // settings, of types unknown here, and so is all after them.
                val code = codes.at(at.toLong()) ?: break
                val start = code.key.substringBefore('_')
                val entry = numbered?.getOrNull(told)?.takeIf { it.first == at }?.second
                val left = (count - told).toInt()
                val changed = changed(entry != null, bucket(left, maxOf(SPAN - at, left)), near, start == family)
                near = ((near shl 1) or (if (changed) 1 else 0)) and NEAR
                at++
                if (!changed) continue
                family = start
                told++
                val value = value(entry?.value, code) ?: continue
                if (code.retired) continue
                // The same rule on the way in as on the way out: a link somebody
                // wrote by hand gets no further than one the app made.
                codes.shareable(SettingsBackup.Entry(code.key, code.type.stored, value))?.let { out += it }
            }
            return Read.Settings(out, count.toInt() - out.size)
        }

        private fun changed(value: Boolean, rare: Int, near: Int, sameFamily: Boolean): Boolean {
            val family = if (sameFamily) 1 else 0
            cx[0] = hash(1, rare)
            cx[1] = hash(2, hash(rare, near), family)
            cx[2] = hash(3, near, family)
            cx[3] = hash(4, hash(rare, family), Integer.bitCount(near))
            return coder.flag(value, SET_CHANGED, 4)
        }

        /** How far apart the settings still to come are, in steps of half a doubling. */
        private fun bucket(left: Int, places: Int): Int {
            val apart = places * 2L / left
            val top = Long.SIZE_BITS - 1 - java.lang.Long.numberOfLeadingZeros(apart)
            return top * 2 + (if (top > 0) (apart shr (top - 1) and 1).toInt() else 0)
        }

        private fun turned(value: Boolean, known: Boolean): Boolean {
            cx[0] = hash(11, if (known) 1 else 0)
            return coder.flag(value, SET_SWITCH, 1)
        }

        /** The value, asked to its end either way; null when it names a choice [codes] does not have. */
        private fun value(value: Any?, code: SettingCodes.Code): Any? = when (code.type) {
            SettingCodes.Type.SWITCH -> {
                val usual = code.usual
                // Told as "not as it comes" where that is known.
                if (usual == null) turned(value == true, known = false) else turned(value != usual, known = true) != usual
            }
            SettingCodes.Type.INT -> Math.toIntExact(signed((value as Int?)?.toLong() ?: 0))
            SettingCodes.Type.LONG -> signed(value as Long? ?: 0)
            SettingCodes.Type.DECIMAL -> decimal(value as Float?)
            SettingCodes.Type.CHOICE, SettingCodes.Type.TEXT -> string(value as String?, code)
            SettingCodes.Type.SET -> set((value as Set<*>?)?.map { it as String }?.sorted())
        }

        private fun form(value: Int, bits: Int, about: Int): Int {
            cx[0] = hash(21, about)
            return coder.number(value, bits, SET_FORM, 1)
        }

        private fun signed(value: Long): Long {
            val below = form(if (value < 0) 1 else 0, 1, 1) == 1
            // The one number with no positive twin goes as its own negative.
            val n = number(if (value < 0) -(value + 1) else value, VALUE)
            return if (below) -n - 1 else n
        }

        /** [value], 0 or more: how many noughts it ends in, how long the rest is, then the rest. */
        private fun number(value: Long, about: Int): Long {
            var rest = value
            var noughts = 0
            if (about == VALUE) {
                while (noughts < 3 && rest != 0L && rest % 10 == 0L) {
                    rest /= 10
                    noughts++
                }
                noughts = form(noughts, 2, 2)
            }
            val size = Long.SIZE_BITS - java.lang.Long.numberOfLeadingZeros(rest)
            var bits = 0
            while (true) {
                cx[0] = hash(31, about, bits)
                cx[1] = hash(32, bits)
                if (!coder.flag(bits < size, SET_LENGTH, 2)) break
                bits++
                require(bits < Long.SIZE_BITS) { "too long a number" }
            }
            var out = if (bits == 0) 0L else 1L
            for (i in bits - 2 downTo 0) {
                cx[0] = hash(33, hash(about, bits), hash(i, if (bits - i <= 4) out.toInt() else -1))
                out = (out shl 1) or coder.bit((rest ushr i and 1).toInt(), 1, SET_DIGITS, 1).toLong()
            }
            repeat(noughts) { out = Math.multiplyExact(out, 10L) }
            return out
        }

        private fun decimal(value: Float?): Float {
            val hundredths = value?.let { Math.round(it * HUNDRED) } ?: 0
            val whole = value == null || hundredths / HUNDRED.toFloat() == value
            if (form(if (whole) 0 else 1, 1, 3) == 0) return signed(hundredths.toLong()) / HUNDRED.toFloat()
            var bits = value?.toRawBits() ?: 0
            var out = 0
            repeat(Int.SIZE_BYTES) {
                cx[0] = hash(BITS, it)
                out = (out shl 8) or coder.number(bits ushr 24, 8, SET_DIGITS, 1)
                bits = bits shl 8
            }
            return Float.fromBits(out).also { require(it.isFinite()) { "no such number" } }
        }

        private fun string(value: String?, code: SettingCodes.Code): String? {
            val one = value?.let(codes::wordNumber)
            val own = one?.let(code.choices::indexOf) ?: -1
            val list = value?.split(',')?.map(codes::wordNumber)
            val form = form(
                when {
                    own >= 0 -> OWN_CHOICE
                    one != null -> ANY_CHOICE
                    list != null && list.size > 1 && list.all { it != null } -> LIST
                    else -> RUNS
                },
                2,
                if (code.choices.isEmpty()) 4 else 5,
            )
            return when (form) {
                OWN_CHOICE -> {
                    val size = code.choices.size
                    val bits = Int.SIZE_BITS - Integer.numberOfLeadingZeros(maxOf(size - 1, 0))
                    cx[0] = hash(41, size)
                    val i = coder.number(maxOf(own, 0), bits, SET_CHOICE, 1)
                    require(i < size) { "no such choice" }
                    codes.word(code.choices[i].toLong())
                }
                ANY_CHOICE -> codes.word(word(one ?: 0, -1).toLong())
                LIST -> words(list?.map { it!! })?.joinToString(",")
                else -> runs(value)
            }
        }

        /** The number of a choice, which is often the one after the [last]: a toolbar mostly keeps its order. */
        private fun word(value: Int, last: Int): Int {
            if (last >= 0) {
                cx[0] = hash(51, 0)
                if (coder.flag(value == last + 1, SET_WORD, 1)) return last + 1
            }
            return Math.toIntExact(number(value.toLong(), WORD))
        }

        private fun size(value: Int?): Int =
            number(value?.toLong() ?: 0, ITEMS).also { require(it <= MOST_PARTS) { "too many" } }.toInt()

        private fun words(numbers: List<Int>?): List<String>? {
            var last = -1
            return all(
                List(size(numbers?.size)) { i ->
                    last = word(numbers?.get(i) ?: 0, last)
                    codes.word(last.toLong())
                },
            )
        }

        private fun runs(value: String?): String? {
            val runs = ArrayList<Any>()
            for (match in RUN.findAll(value.orEmpty())) {
                val word = codes.wordNumber(match.value)
                val last = runs.lastOrNull()
                when {
                    word != null -> runs += word
                    last is String -> runs[runs.lastIndex] = last + match.value
                    else -> runs += match.value
                }
            }
            return all(List(size(runs.size)) { run(runs.getOrNull(it)) })?.joinToString("")
        }

        /** One choice by its number, or letters. */
        private fun run(value: Any?): String? =
            if (form(if (value is Int) 1 else 0, 1, 6) == 1) {
                codes.word(word(value as Int? ?: 0, -1).toLong())
            } else {
                letters(value as String?)
            }

        private fun letters(value: String?): String {
            val bytes = value?.encodeToByteArray() ?: ByteArray(0)
            val out = java.io.ByteArrayOutputStream()
            var one = 0
            var two = 0
            repeat(size(bytes.size)) { i ->
                cx[0] = hash(61, one)
                cx[1] = hash(62, one, two)
                cx[2] = 63
                val c = coder.number(bytes.getOrElse(i) { 0 }.toInt() and 0xFF, 8, SET_LETTER, 3)
                out.write(c)
                two = one
                one = c
            }
            return out.toByteArray().decodeToString()
        }

        private fun set(items: List<String>?): Set<String>? =
            all(List(size(items?.size)) { i -> run(items?.get(i)?.let { codes.wordNumber(it) ?: it }) })?.toSet()

        private fun all(parts: List<String?>): List<String>? = parts.filterNotNull().takeIf { it.size == parts.size }

        private fun hash(a: Int, b: Int): Int = LinkCoder.hash(a, b)
        private fun hash(a: Int, b: Int, c: Int): Int = LinkCoder.hash(a, b, c)
    }

    private val LESSON = intArrayOf(4, 8, 16, 32, 64, 128)
    private const val ROUNDS = 12
    private const val SWITCHES = 60

    /** The last six places. */
    private const val NEAR = 63
}

/**
 * The table a [SettingsLink] is written in: a number for every setting that may
 * travel in one, and for every choice. Bundled as `share/setting-codes.txt` and
 * written by `scripts/setting_codes.py`, which says what each line means.
 *
 * It is also the list of what a link may hold. A setting that is not here is
 * never sent, so one added next week stays private until somebody decides
 * otherwise, and nothing with a password, a name, a place or an address in it
 * is here to begin with.
 */
class SettingCodes private constructor(private val codes: List<Code>, private val words: List<String>) {

    /** A setting's type, by its letter in the table and by [SettingsBackup.Entry.type]. */
    enum class Type(val letter: Char, val stored: String) {
        SWITCH('b', "boolean"),
        INT('i', "int"),
        LONG('l', "long"),
        DECIMAL('f', "float"),

        /** Text made of choices; see [choicesOnly]. */
        CHOICE('c', "string"),
        TEXT('s', "string"),
        SET('t', "stringSet"),
    }

    class Code(
        val key: String,
        val type: Type,
        val retired: Boolean,
        /** What a switch is until somebody touches it, where the table knows. */
        val usual: Boolean? = null,
        /** The numbers of the choices this setting offers, where the table knows. */
        val choices: List<Int> = emptyList(),
    )

    private val numbers = HashMap<String, Int>(codes.size * 2).also { map ->
        codes.forEachIndexed { i, code -> if (!code.retired) map[code.key] = i }
    }

    private val wordNumbers = HashMap<String, Int>(words.size * 2).also { map ->
        words.forEachIndexed { i, word -> map.putIfAbsent(word, i) }
    }

    fun numberOf(key: String): Int? = numbers[key]

    internal fun at(number: Long): Code? = if (number in codes.indices) codes[number.toInt()] else null

    internal fun wordNumber(text: String): Int? = wordNumbers[text]

    internal fun word(number: Long): String? = if (number in words.indices) words[number.toInt()] else null

    /**
     * [entry] as it may travel, or null when it may not: not in the table, a
     * credential, of another type than the table says, or a choice this phone
     * made up. A list of tools keeps the built-in ones and loses the user's own
     * buttons and plugins, which mean nothing on another phone.
     */
    fun shareable(entry: SettingsBackup.Entry): SettingsBackup.Entry? {
        val code = numbers[entry.name]?.let(codes::get) ?: return null
        // The table is checked for these when it is written. Once more here,
        // because this is the one mistake that cannot be taken back.
        if (entry.name in SettingsBackup.SECRET_KEYS) return null
        val fits = when (code.type) {
            Type.SWITCH -> entry.value is Boolean
            Type.INT -> entry.value is Int
            Type.LONG -> entry.value is Long
            Type.DECIMAL -> entry.value is Float && entry.value.isFinite()
            Type.CHOICE, Type.TEXT -> entry.value is String
            Type.SET -> entry.value is Set<*> && entry.value.all { it is String }
        }
        if (!fits) return null
        if (code.type != Type.CHOICE) return entry
        val text = entry.value as String
        if (choicesOnly(text)) return entry
        if (!LIST.matches(text)) return null
        val kept = text.split(',').filter(::choicesOnly)
        return if (kept.isEmpty()) null else entry.copy(value = kept.joinToString(","))
    }

    /**
     * Whether every part of [text] is a choice the table has, a constant of a
     * later version, a number, or a character or three to type. A theme, a
     * button or a pack made on this phone has an id that is none of these.
     */
    private fun choicesOnly(text: String): Boolean = text.split(*BETWEEN).all { part ->
        part.isEmpty() || part in wordNumbers || CONSTANT.matches(part) || NUMBER.matches(part) ||
            part.codePointCount(0, part.length) <= SHORT
    }

    companion object {
        const val ASSET = "share/setting-codes.txt"

        private val BETWEEN = charArrayOf(',', ':', ';', '=', '|', '"', '{', '}', '[', ']', '\n', '\t')
        private val CONSTANT = Regex("[A-Z][A-Z0-9_]*")
        private val NUMBER = Regex("-?[0-9]{1,5}(\\.[0-9]{1,8})?")
        private val LIST = Regex("[^,{}\\[\\]\"\\n]+(,[^,{}\\[\\]\"\\n]+)+")
        private const val SHORT = 3

        /** The table in [text]. A line this build does not understand is an error: numbers are places. */
        fun parse(text: String): SettingCodes {
            val codes = ArrayList<Code>()
            val lines = text.lineSequence().filter { it.isNotEmpty() && !it.startsWith("#") }.toList()
            val words = lines.filter { it.startsWith("w ") }.map { it.substring(2) }
            val numbers = words.withIndex().associate { it.value to it.index }
            for (line in lines) {
                val parts = line.split(' ')
                val name = parts[1]
                if (parts[0] != "w") {
                    val type = Type.entries.first { it.letter == line[0] }
                    val hint = parts.getOrNull(2)
                    codes += Code(
                        name,
                        type,
                        retired = line[1] == '-',
                        usual = hint?.takeIf { type == Type.SWITCH }?.let { it == "on" },
                        choices = hint?.takeIf { type != Type.SWITCH }?.split(',')?.map(numbers::getValue).orEmpty(),
                    )
                }
            }
            return SettingCodes(codes, words)
        }
    }
}
