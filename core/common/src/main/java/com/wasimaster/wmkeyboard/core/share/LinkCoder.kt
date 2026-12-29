package com.wasimaster.wmkeyboard.core.share

/**
 * Yes and no answers packed into as few characters as they can be guessed in.
 *
 * Whoever writes a link asks this a question at a time, in an order the reader
 * can follow ("is there another key?", "is it the one that usually comes
 * next?"). Each answer is guessed first, from how the same question went
 * before, and an arithmetic coder spends on it only what the guess was off by:
 * next to nothing on an answer that was all but certain, one bit on a coin
 * toss. The reader makes the same guesses, so the characters say the rest.
 *
 * The guess is a mix of several, one for each of the [contexts] the question is
 * asked in ("after this letter", "in this field", "in this field after that
 * value"). Every context keeps how often the answer was yes, and small weights
 * learn which contexts are worth listening to.
 *
 * ## Both sides have to agree to the last bit
 *
 * Everything here is whole numbers, because a phone, a tablet and a computer
 * may round a decimal differently, and one guess that differs turns the rest
 * of a link into rubbish. For the same reason **no number and no line of
 * arithmetic in here may change** once links are in the world. A better coder
 * is a new class for the next format.
 */
class LinkCoder private constructor(private val model: Model, private var mode: Int) {

    constructor(slotBits: Int = SLOT_BITS) : this(Model(slotBits), LEARN)

    /** What the next question is asked in. The first `n` of them count; see [bit]. */
    val contexts = IntArray(MAX_CONTEXTS)

    val isReading: Boolean get() = mode == READ

    private var low = 0L
    private var high = TOP
    private var code = 0L
    private var input: Digits? = null
    private val out = StringBuilder()

    /** Answers a reader still takes. A damaged link could ask for ever. */
    private var left = Int.MAX_VALUE

    /** The same knowledge, to go on from here twice. */
    fun copy(): LinkCoder = LinkCoder(Model(model), LEARN)

    /** The longest text [write] was told to make. */
    private var most = Int.MAX_VALUE

    /** From here on answers go into [finish]'s text, which may be [most] characters: past that this throws. */
    fun write(most: Int = Int.MAX_VALUE) {
        restart(WRITE)
        this.most = most
        left = if (most == Int.MAX_VALUE) most else MOST_ANSWERS
    }

    /** From here on answers come out of [text]. Throws on a character no link has. */
    fun read(text: String) = read(Digits { i -> if (i < text.length) digit(text[i]) else 0 }, MOST_ANSWERS)

    /** [read] of the bytes of a bundled file, as long as it likes to be. */
    fun read(bytes: ByteArray) = read(Digits { i -> sixBits(bytes, i) }, Int.MAX_VALUE)

    /** Back to only learning. What came before is remembered. */
    fun learn() {
        restart(LEARN)
    }

    private fun read(digits: Digits, answers: Int) {
        restart(READ)
        left = answers
        input = digits
        repeat(DIGITS) { code = (code shl DIGIT) or digits.next().toLong() }
    }

    private fun restart(to: Int) {
        mode = to
        low = 0
        high = TOP
        code = 0
        left = Int.MAX_VALUE
        out.setLength(0)
    }

    /**
     * One answer: [value], or the one in the text when reading. [node] is where
     * in a longer answer this is and [set] the kind of question, 0 until
     * [SETS]. The first [n] of [contexts] are what it is guessed from.
     */
    fun bit(value: Int, node: Int, set: Int, n: Int): Int {
        check(--left >= 0) { "too much in one link" }
        val chance = model.guess(contexts, n, node, set)
        var bit = value
        if (mode != LEARN) {
            val range = high - low
            val middle = low + (range ushr 16) * chance + (((range and 0xFFFF) * chance) ushr 16)
            if (mode == READ) bit = if (code <= middle) 1 else 0
            if (bit == 1) high = middle else low = middle + 1
            while ((low xor high) ushr LAST_DIGIT == 0L) {
                if (mode == WRITE) {
                    check(out.length < most) { "too long" }
                    out.append(ALPHABET[(low ushr LAST_DIGIT).toInt()])
                }
                low = (low shl DIGIT) and TOP
                high = ((high shl DIGIT) and TOP) or DIGIT_MASK.toLong()
                if (mode == READ) code = ((code shl DIGIT) and TOP) or input!!.next().toLong()
            }
        }
        model.learn(bit, set, n)
        return bit
    }

    fun flag(value: Boolean, set: Int, n: Int): Boolean = bit(if (value) 1 else 0, 1, set, n) == 1

    /** A number of [bits] bits, asked from the top bit down. */
    fun number(value: Int, bits: Int, set: Int, n: Int): Int {
        var node = 1
        for (i in bits - 1 downTo 0) node = node * 2 + bit((value ushr i) and 1, node, set, n)
        return node - (1 shl bits)
    }

    /**
     * What was written. The reader takes the end of the text for a row of
     * zeros, so the shortest text whose zeros land in the right place will do.
     * One that ends in a letter or a digit is picked where there is a choice,
     * because some apps leave a dash at the end out of a link.
     */
    fun finish(): String {
        for (digits in 0..DIGITS) {
            val unit = 1L shl (DIGITS - digits) * DIGIT
            var end = (low + unit - 1) / unit * unit
            if (end > high) continue
            for (i in 0 until ALPHABET.length) {
                val last = ((end + i * unit) ushr (DIGITS - digits) * DIGIT).toInt() and DIGIT_MASK
                if (digits == 0 || end + i * unit > high) break
                if (last < DASHES) {
                    end += i * unit
                    break
                }
            }
            for (i in 1..digits) out.append(ALPHABET[(end ushr (DIGITS - i) * DIGIT).toInt() and DIGIT_MASK])
            break
        }
        while (out.isNotEmpty() && out.last() == ALPHABET[0]) out.setLength(out.length - 1)
        if (out.isNotEmpty() && digit(out.last()) >= DASHES) out.append(ALPHABET[0])
        return out.toString()
    }

    private class Digits(private val at: (Int) -> Int) {
        private var i = 0
        fun next(): Int = at(i++)
    }

    /** The counts and the weights. */
    private class Model private constructor(
        /** For each context and place: chance of a yes in 16 bits, times seen in 8, and a mark of whose it is in 8. */
        private val slots: IntArray,
        /** For each context's own chance and count, how such a guess really turned out. */
        private val trust: IntArray,
        private val weights: IntArray,
        /** A second set, picked by how many of the contexts had been seen at all. */
        private val weightsBySeen: IntArray,
        private val rounds: IntArray,
        private val roundsBySeen: IntArray,
    ) {
        constructor(slotBits: Int) : this(
            IntArray(1 shl slotBits).also { it.fill(HALF shl 16) },
            IntArray(SETS * MAX_CONTEXTS * COUNT_STEPS * TRUST_STEPS) { minOf(it % TRUST_STEPS * TRUST_WIDTH, 0xFFFF) },
            IntArray(SETS * INPUTS).also { it.fill(FIRST_WEIGHT) },
            IntArray(SETS * (MAX_CONTEXTS + 1) * INPUTS).also { it.fill(FIRST_WEIGHT) },
            IntArray(SETS),
            IntArray(SETS * (MAX_CONTEXTS + 1)),
        )

        constructor(from: Model) : this(
            from.slots.copyOf(),
            from.trust.copyOf(),
            from.weights.copyOf(),
            from.weightsBySeen.copyOf(),
            from.rounds.copyOf(),
            from.roundsBySeen.copyOf(),
        )

        private val mask = slots.size - 1
        private val slotOf = IntArray(MAX_CONTEXTS)
        private val trustOf = IntArray(MAX_CONTEXTS)
        private val inputs = IntArray(INPUTS)
        private var seen = 0
        private var guess1 = 0
        private var guess2 = 0

        /** The chance of a yes, of 65536, never nothing and never all. */
        fun guess(contexts: IntArray, n: Int, node: Int, set: Int): Int {
            seen = 0
            val step = node * GOLDEN
            for (i in 0 until n) {
                var h = contexts[i] + step
                h = h xor (h ushr 15)
                h *= MIX
                h = h xor (h ushr 13)
                val mark = h ushr 24
                var at = h and mask
                var slot = slots[at]
                if (slot and 0xFF != mark) {
                    // Somebody else's: the place next to it, or whichever of the two was used less.
                    val other = slots[at xor 1]
                    if (other and 0xFF == mark || (other ushr 8 and 0xFF) < (slot ushr 8 and 0xFF)) {
                        at = at xor 1
                        slot = other
                    }
                    if (slot and 0xFF != mark) {
                        slot = (HALF shl 16) or mark
                        slots[at] = slot
                    }
                }
                slotOf[i] = at
                val count = slot ushr 8 and 0xFF
                if (count == 0) {
                    inputs[2 * i] = 0
                    inputs[2 * i + 1] = 0
                    trustOf[i] = -1
                } else {
                    seen++
                    val chance = slot ushr 16
                    inputs[2 * i] = (STRETCH[chance ushr 4] * CONFIDENCE[if (count < 15) count else 15]) shr 8
                    val near = (chance * (TRUST_STEPS - 1) + HALF) ushr 16
                    val at2 = ((set * MAX_CONTEXTS + i) * COUNT_STEPS + countStep(count)) * TRUST_STEPS + near
                    trustOf[i] = at2
                    inputs[2 * i + 1] = STRETCH[trust[at2] ushr 4]
                }
            }
            var dot1 = 0L
            var dot2 = 0L
            val w1 = set * INPUTS
            val w2 = (set * (MAX_CONTEXTS + 1) + seen) * INPUTS
            for (i in 0 until 2 * n) {
                dot1 += inputs[i].toLong() * weights[w1 + i]
                dot2 += inputs[i].toLong() * weightsBySeen[w2 + i]
            }
            guess1 = (dot1 shr 16).coerceIn(-EDGE, EDGE).toInt()
            guess2 = (dot2 shr 16).coerceIn(-EDGE, EDGE).toInt()
            return squash((guess1 + guess2) shr 1)
        }

        /** Moves everything [guess] listened to towards [bit]. */
        fun learn(bit: Int, set: Int, n: Int) {
            val seenSet = set * (MAX_CONTEXTS + 1) + seen
            val error1 = ((bit shl 16) - squash(guess1)) * rate(rounds[set]++) shr 4
            val error2 = ((bit shl 16) - squash(guess2)) * rate(roundsBySeen[seenSet]++) shr 4
            val w1 = set * INPUTS
            val w2 = seenSet * INPUTS
            for (i in 0 until 2 * n) {
                weights[w1 + i] += (inputs[i] * error1 + 0x4000) shr 15
                weightsBySeen[w2 + i] += (inputs[i] * error2 + 0x4000) shr 15
            }
            val target = if (bit == 1) 0xFFFF else 0
            for (i in 0 until n) {
                val slot = slots[slotOf[i]]
                val count = slot ushr 8 and 0xFF
                var chance = slot ushr 16
                chance += (target - chance) * SHARE[count] shr 15
                val next = if (count < MOST_COUNTED) count + 1 else count
                slots[slotOf[i]] = (chance shl 16) or (next shl 8) or (slot and 0xFF)
                val at = trustOf[i]
                if (at >= 0) trust[at] += (target - trust[at]) shr TRUST_SPEED
            }
        }

        /** Weights move fast at first and settle. */
        private fun rate(round: Int): Int = RATE + RATE_START * RATE_FADE / (RATE_FADE + round)

        private fun countStep(count: Int): Int = when {
            count < 16 -> COUNT_STEP[count]
            count < 24 -> 12
            count < 48 -> 13
            count < 120 -> 14
            else -> 15
        }
    }

    companion object {
        /** Kinds of question a coder keeps apart. */
        const val SETS = 16

        /** Contexts one question may have. */
        const val MAX_CONTEXTS = 14

        /** The characters of a link, by the six bits each stands for: base64url. */
        const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

        /** Mixes two numbers into one context. */
        fun hash(a: Int, b: Int): Int {
            val x = (a xor (b * GOLDEN)) * HASH_MIX
            return x xor (x ushr 16)
        }

        fun hash(a: Int, b: Int, c: Int): Int = hash(hash(a, b), c)

        fun hash(text: String?): Int = if (text == null) NO_TEXT else text.hashCode() * TEXT_FACTOR + TEXT_STEP

        /** The six bits [c] stands for. Throws on a character no link has. */
        fun digit(c: Char): Int = ALPHABET.indexOf(c).also { require(it >= 0) { "not a link's character" } }

        private fun sixBits(bytes: ByteArray, i: Int): Int {
            val bit = i.toLong() * DIGIT
            val at = (bit ushr 3).toInt()
            val first = if (at < bytes.size) bytes[at].toInt() and 0xFF else 0
            val second = if (at + 1 < bytes.size) bytes[at + 1].toInt() and 0xFF else 0
            return (((first shl 8) or second) ushr (10 - (bit and 7).toInt())) and DIGIT_MASK
        }

        /** What [finish] gave, as the bytes a file keeps it in. */
        fun bytesOf(text: String): ByteArray {
            val bytes = ByteArray((text.length * DIGIT + 7) / 8)
            for (i in text.indices) {
                val bit = i * DIGIT
                val wide = digit(text[i]) shl (10 - (bit and 7))
                bytes[bit shr 3] = (bytes[bit shr 3].toInt() or (wide shr 8)).toByte()
                if ((bit shr 3) + 1 < bytes.size) {
                    bytes[(bit shr 3) + 1] = (bytes[(bit shr 3) + 1].toInt() or (wide and 0xFF)).toByte()
                }
            }
            return bytes
        }

        private const val LEARN = 0
        private const val WRITE = 1
        private const val READ = 2

        private const val SLOT_BITS = 20
        private const val MOST_ANSWERS = 2_000_000

        private const val DIGIT = 6
        private const val DIGIT_MASK = 63
        private const val DIGITS = 8
        private const val LAST_DIGIT = 42
        private const val TOP = (1L shl 48) - 1

        /** Where the two characters of [ALPHABET] that are no letter or digit begin. */
        private const val DASHES = 62

        private const val GOLDEN = 0x9E3779B1.toInt()
        private const val MIX = 0x85EBCA6B.toInt()
        private const val HASH_MIX = 0xC2B2AE35.toInt()
        private const val TEXT_FACTOR = 0x2F0B4C47
        private const val TEXT_STEP = 13
        private const val NO_TEXT = 77

        private const val HALF = 0x8000
        private const val EDGE = 2047L
        private const val INPUTS = MAX_CONTEXTS * 2
        private const val FIRST_WEIGHT = 9000
        private const val RATE = 4
        private const val RATE_START = 20
        private const val RATE_FADE = 5000
        private const val MOST_COUNTED = 250
        private const val TRUST_STEPS = 33
        private const val TRUST_WIDTH = 2048
        private const val TRUST_SPEED = 5
        private const val COUNT_STEPS = 16
        private const val SURE = 12

        /** How much a context's own chance says after so many answers, of 256. */
        private val CONFIDENCE = intArrayOf(0, 140, 190, 215, 228, 236, 241, 245, 248, 250, 252, 253, 254, 255, 256, 256)
        private val COUNT_STEP = intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 9, 10, 10, 10, 11, 11)

        /** 65536 / (1 + e^-x) for x from -8 to 8 in halves, written out so that no phone works it out. */
        private val LOGISTIC = intArrayOf(
            22, 36, 60, 98, 162, 267, 439, 720, 1179, 1921, 3108,
            4971, 7812, 11955, 17625, 24743, 32768, 40793, 47911, 53581, 57724, 60565,
            62428, 63615, 64357, 64816, 65097, 65269, 65374, 65438, 65476, 65500, 65514,
        )

        private val SQUASH = IntArray(4096) { i ->
            val k = i shr 7
            val f = i and 127
            ((LOGISTIC[k] * (128 - f) + LOGISTIC[k + 1] * f + 64) shr 7).coerceIn(SURE, 0x10000 - SURE)
        }

        /** [SQUASH] the other way round. */
        private val STRETCH = IntArray(4096).also { out ->
            var from = 0
            for (x in 0 until 4096) {
                val v = SQUASH[x] shr 4
                while (from <= v) out[from++] = x - 2048
            }
            while (from < 4096) out[from++] = 2047
        }

        /** What a new answer moves a chance by after so many, of 32768. */
        private val SHARE = IntArray(256) { 65536 / (2 * it + 3) }

        private fun squash(x: Int): Int = SQUASH[x + 2048]
    }
}
