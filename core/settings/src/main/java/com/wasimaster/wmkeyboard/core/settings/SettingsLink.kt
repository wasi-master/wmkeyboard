package com.wasimaster.wmkeyboard.core.settings

import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.Inflater

/**
 * Settings small enough to be a link: only the ones that were changed, with a
 * number for each setting and for each choice in place of its name.
 *
 * Both phones have the names already, in the bundled [SettingCodes] table, so
 * a switch costs one or two bytes. Thirty changed settings come to about eighty
 * characters.
 *
 * ```
 * version         1, or 2 when the rest up to the check byte is deflated
 * count           how many settings follow
 * count times     (steps since the last setting's number) * 4 + form, value
 * check           low byte of the CRC-32 of everything before it
 * ```
 *
 * Every number is a varint. The settings come in the order of their numbers.
 * What the form and the value are depends on the setting's type:
 *
 * | Type | Form 0 | Form 1 | Form 2 | Form 3 |
 * |---|---|---|---|---|
 * | switch | off | on | | |
 * | whole number | value | -value | | |
 * | decimal | hundredths | -hundredths | the four bytes | |
 * | text | one choice | choices between commas | as it is | choices and text in turns |
 * | set of texts | choices | | as they are | |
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
 * - A setting that is gone keeps its number and its type, marked retired, so
 *   it is stepped over.
 * - A change to this layout takes a new version number, and the old ones stay
 *   readable. A version this build does not know is [Read.Newer].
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

    private const val PLAIN = 1
    private const val DEFLATED = 2

    /** More than every setting there is, and far less than a phone would mind. */
    private const val MAX_BYTES = 256 * 1024

    private const val FORMS = 4
    private const val ONE = 0
    private const val COMMAS = 1
    private const val RAW = 2
    private const val MIXED = 3

    private const val HUNDREDTHS = 100f

    /**
     * [entries] as bytes. The ones [codes] will not let travel
     * ([SettingCodes.shareable]) are left out; null when that leaves nothing.
     */
    fun write(entries: List<SettingsBackup.Entry>, codes: SettingCodes): ByteArray? {
        val numbered = entries
            .mapNotNull { entry -> codes.shareable(entry)?.let { codes.numberOf(it.name)!! to it } }
            .distinctBy { it.first }
            .sortedBy { it.first }
        if (numbered.isEmpty()) return null
        val body = Writer()
        body.number(numbered.size.toLong())
        var last = -1
        for ((number, entry) in numbered) {
            val value = Writer()
            val form = value.value(entry.value, codes)
            body.number((number - last - 1).toLong() * FORMS + form)
            body.bytes(value.toByteArray())
            last = number
        }
        val plain = body.toByteArray()
        val small = deflate(plain)
        val out = ByteArrayOutputStream()
        out.write(if (small.size < plain.size) DEFLATED else PLAIN)
        out.write(if (small.size < plain.size) small else plain)
        out.write(check(out.toByteArray()))
        return out.toByteArray()
    }

    fun read(bytes: ByteArray, codes: SettingCodes): Read {
        if (bytes.size < 3) return Read.Damaged
        val version = bytes[0].toInt() and 0xFF
        // The check byte is part of every version, so a mistyped link is not
        // taken for one from the future.
        val body = bytes.copyOf(bytes.size - 1)
        if (check(body) != (bytes.last().toInt() and 0xFF)) return Read.Damaged
        val plain = when (version) {
            PLAIN -> body.copyOfRange(1, body.size)
            DEFLATED -> inflate(body.copyOfRange(1, body.size)) ?: return Read.Damaged
            0 -> return Read.Damaged
            else -> return Read.Newer
        }
        return runCatching { entries(Reader(plain), codes) }.getOrDefault(Read.Damaged)
    }

    private fun entries(input: Reader, codes: SettingCodes): Read {
        val count = input.number().toInt()
        if (count <= 0) return Read.Damaged
        val out = ArrayList<SettingsBackup.Entry>()
        var number = -1L
        for (i in 0 until count) {
            val head = input.number()
            number += head / FORMS + 1
            // Past the end of this build's table: a later version's setting,
            // of a type unknown here, and so is everything after it.
            val code = codes.at(number) ?: break
            val value = input.value(code.type, (head % FORMS).toInt(), codes) ?: continue
            if (code.retired) continue
            // The same rule on the way in as on the way out: a link somebody
            // wrote by hand gets no further than one the app made.
            codes.shareable(SettingsBackup.Entry(code.key, code.type.stored, value))?.let { out += it }
        }
        return Read.Settings(out, count - out.size)
    }

    private fun check(bytes: ByteArray): Int = (CRC32().apply { update(bytes) }.value and 0xFF).toInt()

    private fun deflate(bytes: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.BEST_COMPRESSION, true)
        try {
            deflater.setInput(bytes)
            deflater.finish()
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(BUFFER)
            while (!deflater.finished()) out.write(buffer, 0, deflater.deflate(buffer))
            return out.toByteArray()
        } finally {
            deflater.end()
        }
    }

    private fun inflate(bytes: ByteArray): ByteArray? {
        val inflater = Inflater(true)
        try {
            inflater.setInput(bytes)
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(BUFFER)
            while (!inflater.finished()) {
                val n = runCatching { inflater.inflate(buffer) }.getOrDefault(0)
                if (n == 0 && !inflater.finished()) return null
                out.write(buffer, 0, n)
                if (out.size() > MAX_BYTES) return null
            }
            return out.toByteArray()
        } finally {
            inflater.end()
        }
    }

    private const val BUFFER = 4096

    /** The runs a [MIXED] text is cut into: what could be a choice, and what is between them. */
    private val RUN = Regex("[A-Za-z0-9_-]+|[^A-Za-z0-9_-]+")

    private class Writer {
        private val out = ByteArrayOutputStream()

        fun toByteArray(): ByteArray = out.toByteArray()

        fun bytes(bytes: ByteArray) = out.write(bytes, 0, bytes.size)

        fun number(value: Long) {
            require(value >= 0)
            var rest = value
            while (rest >= 0x80) {
                out.write((rest and 0x7F).toInt() or 0x80)
                rest = rest ushr 7
            }
            out.write(rest.toInt())
        }

        fun text(text: String) {
            val bytes = text.toByteArray(Charsets.UTF_8)
            number(bytes.size.toLong())
            bytes(bytes)
        }

        /** Writes [value] and answers which form it took. */
        fun value(value: Any, codes: SettingCodes): Int = when (value) {
            is Boolean -> if (value) 1 else 0
            is Int -> signed(value.toLong())
            is Long -> signed(value)
            is Float -> decimal(value)
            is String -> string(value, codes)
            is Set<*> -> set(value.map { it as String }.sorted(), codes)
            else -> error("no form for ${value::class}")
        }

        private fun signed(value: Long): Int {
            // The one number with no positive twin goes out as its own negative.
            number(if (value < 0) -(value + 1) else value)
            return if (value < 0) 1 else 0
        }

        private fun decimal(value: Float): Int {
            val hundredths = Math.round(value * HUNDREDTHS)
            if (hundredths / HUNDREDTHS == value) {
                number(Math.abs(hundredths.toLong()))
                return if (hundredths < 0) 1 else 0
            }
            val bits = value.toRawBits()
            for (shift in intArrayOf(24, 16, 8, 0)) out.write(bits ushr shift)
            return RAW
        }

        private fun string(value: String, codes: SettingCodes): Int {
            codes.wordNumber(value)?.let {
                number(it.toLong())
                return ONE
            }
            val parts = value.split(',').map(codes::wordNumber)
            if (parts.size > 1 && parts.all { it != null }) {
                number(parts.size.toLong())
                parts.forEach { number(it!!.toLong()) }
                return COMMAS
            }
            val raw = Writer().apply { text(value) }.toByteArray()
            val mixed = Writer().apply { mixed(value, codes) }.toByteArray()
            bytes(if (mixed.size < raw.size) mixed else raw)
            return if (mixed.size < raw.size) MIXED else RAW
        }

        private fun mixed(value: String, codes: SettingCodes) {
            val runs = ArrayList<Any>()
            for (match in RUN.findAll(value)) {
                val word = codes.wordNumber(match.value)
                val last = runs.lastOrNull()
                when {
                    word != null -> runs += word
                    last is String -> runs[runs.lastIndex] = last + match.value
                    else -> runs += match.value
                }
            }
            number(runs.size.toLong())
            for (run in runs) {
                if (run is Int) {
                    number(run * 2L)
                } else {
                    val bytes = (run as String).toByteArray(Charsets.UTF_8)
                    number(bytes.size * 2L + 1)
                    bytes(bytes)
                }
            }
        }

        private fun set(items: List<String>, codes: SettingCodes): Int {
            number(items.size.toLong())
            val words = items.map(codes::wordNumber)
            if (words.all { it != null }) {
                words.forEach { number(it!!.toLong()) }
                return ONE
            }
            items.forEach(::text)
            return RAW
        }
    }

    /** Throws on anything that does not add up, which [read] turns into [Read.Damaged]. */
    private class Reader(private val bytes: ByteArray) {
        private var at = 0

        fun number(): Long {
            var value = 0L
            var shift = 0
            while (true) {
                val b = bytes[at++].toInt()
                value = value or ((b and 0x7F).toLong() shl shift)
                if (b and 0x80 == 0) break
                shift += 7
                require(shift < 63)
            }
            return value
        }

        private fun size(): Int {
            val n = number()
            require(n <= bytes.size - at)
            return n.toInt()
        }

        private fun text(size: Int = size()): String {
            require(size <= bytes.size - at)
            return String(bytes, at, size, Charsets.UTF_8).also { at += size }
        }

        /** The value, read to its end either way; null when it names a choice [codes] does not have. */
        fun value(type: SettingCodes.Type, form: Int, codes: SettingCodes): Any? = when (type) {
            SettingCodes.Type.SWITCH -> form == 1
            SettingCodes.Type.INT -> Math.toIntExact(signed(form))
            SettingCodes.Type.LONG -> signed(form)
            SettingCodes.Type.DECIMAL -> decimal(form)
            SettingCodes.Type.CHOICE, SettingCodes.Type.TEXT -> string(form, codes)
            SettingCodes.Type.SET -> set(form, codes)
        }

        private fun signed(form: Int): Long {
            val n = number()
            return if (form == 1) -n - 1 else n
        }

        private fun decimal(form: Int): Float {
            if (form != RAW) return (number() / HUNDREDTHS).let { if (form == 1) -it else it }
            var bits = 0
            repeat(4) { bits = (bits shl 8) or (bytes[at++].toInt() and 0xFF) }
            return Float.fromBits(bits).also { require(it.isFinite()) }
        }

        private fun string(form: Int, codes: SettingCodes): String? = when (form) {
            ONE -> codes.word(number())
            COMMAS -> all(List(size()) { codes.word(number()) })?.joinToString(",")
            RAW -> text()
            else -> all(
                List(size()) {
                    val head = number()
                    if (head % 2 == 0L) codes.word(head / 2) else text(Math.toIntExact(head / 2))
                },
            )?.joinToString("")
        }

        private fun set(form: Int, codes: SettingCodes): Set<String>? =
            if (form == RAW) List(size()) { text() }.toSet() else all(List(size()) { codes.word(number()) })?.toSet()

        private fun all(parts: List<String?>): List<String>? = parts.filterNotNull().takeIf { it.size == parts.size }
    }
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

    class Code(val key: String, val type: Type, val retired: Boolean)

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
            val words = ArrayList<String>()
            for (line in text.lineSequence()) {
                if (line.isEmpty() || line.startsWith("#")) continue
                val space = line.indexOf(' ')
                val name = line.substring(space + 1)
                if (line.startsWith("w ")) {
                    words += name
                } else {
                    codes += Code(name, Type.entries.first { it.letter == line[0] }, retired = line[1] == '-')
                }
            }
            return SettingCodes(codes, words)
        }
    }
}
