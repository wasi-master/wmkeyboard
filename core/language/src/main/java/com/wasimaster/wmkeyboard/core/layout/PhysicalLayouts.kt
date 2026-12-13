package com.wasimaster.wmkeyboard.core.layout

/**
 * Layouts for a keyboard that is plugged in, for when the phone has no right
 * one to offer (#1830).
 *
 * Android types whatever the phone's own physical-keyboard layout gives a key.
 * That list comes from the phone's maker, and some leave out layouts or only
 * offer them to their own keyboard. A layout here replaces it: every key is
 * looked up by where it is on the board, its scan code, which no setting of the
 * phone's changes, unlike the key code.
 *
 * Not to be confused with [DesktopLayouts], which turns a computer layout file
 * into a grid of on-screen keys.
 */
object PhysicalLayouts {

    /** What one key types. Null where the layout gives a level nothing. */
    class PhysicalKey(
        val base: String,
        val shift: String,
        val altGr: String? = null,
        /** Caps Lock acts as Shift here, which it does on letters only. */
        val isLetter: Boolean = false,
    )

    /**
     * One layout. [keys] goes by evdev scan code. A text that is one combining
     * mark is a dead key, as everywhere in this app (see `DeadKeys`).
     */
    class PhysicalLayout(
        val id: String,
        /** BCP 47, for the name the settings show. */
        val languageTag: String,
        val keys: Map<Int, PhysicalKey>,
    ) {
        /**
         * What the key at [scanCode] types, or null where this layout says
         * nothing and the phone's own has the last word.
         */
        fun textFor(scanCode: Int, shift: Boolean, capsLock: Boolean, altGr: Boolean): String? {
            val key = keys[scanCode] ?: return null
            if (altGr) return if (shift) null else key.altGr
            val shifted = if (key.isLetter) shift != capsLock else shift
            return if (shifted) key.shift else key.base
        }
    }

    /**
     * Portuguese (Portugal), the layout Windows ships as KBDPO and the one
     * printed on keyboards sold there. Dead: ´ and ` right of +, ~ and ^
     * beside Enter, and ¨ on AltGr and +.
     */
    private val PortuguesePortugal = PhysicalLayout(
        id = "pt_pt",
        languageTag = "pt-PT",
        keys = buildMap {
            put(SCAN_GRAVE, PhysicalKey("\\", "|"))
            val digits = listOf("!", "\"", "#", "$", "%", "&", "/", "(", ")", "=")
            val digitsAltGr = listOf(null, "@", "£", "§", "€", null, "{", "[", "]", "}")
            "1234567890".forEachIndexed { i, digit ->
                put(SCAN_1 + i, PhysicalKey(digit.toString(), digits[i], digitsAltGr[i]))
            }
            put(SCAN_MINUS, PhysicalKey("'", "?"))
            put(SCAN_EQUAL, PhysicalKey("«", "»"))
            letters(SCAN_Q, "qwertyuiop")
            put(SCAN_E, PhysicalKey("e", "E", "€", isLetter = true))
            put(SCAN_LEFT_BRACE, PhysicalKey("+", "*", "\u0308"))
            put(SCAN_RIGHT_BRACE, PhysicalKey("\u0301", "\u0300", "]"))
            letters(SCAN_A, "asdfghjklç")
            put(SCAN_APOSTROPHE, PhysicalKey("º", "ª"))
            put(SCAN_BACKSLASH, PhysicalKey("\u0303", "\u0302"))
            put(SCAN_102ND, PhysicalKey("<", ">"))
            letters(SCAN_Z, "zxcvbnm")
            put(SCAN_COMMA, PhysicalKey(",", ";"))
            put(SCAN_COMMA + 1, PhysicalKey(".", ":"))
            put(SCAN_SLASH, PhysicalKey("-", "_"))
        },
    )

    /** Every layout there is, in the order the setting lists them. */
    val all: List<PhysicalLayout> = listOf(PortuguesePortugal)

    /** The layout stored as [id], or null for an empty or unknown one: the phone's own. */
    fun byId(id: String): PhysicalLayout? = all.firstOrNull { it.id == id }

    /**
     * What a US board prints on the key at [scanCode], which names its place.
     * Null for a key outside the main block and for the extra one an ISO
     * keyboard has beside the left Shift.
     */
    fun usKeyAt(scanCode: Int): Char? = when (scanCode) {
        in SCAN_1..SCAN_EQUAL -> "1234567890-="[scanCode - SCAN_1]
        in SCAN_Q..SCAN_RIGHT_BRACE -> "qwertyuiop[]"[scanCode - SCAN_Q]
        in SCAN_A..SCAN_GRAVE -> "asdfghjkl;'`"[scanCode - SCAN_A]
        in SCAN_BACKSLASH..SCAN_SLASH -> "\\zxcvbnm,./"[scanCode - SCAN_BACKSLASH]
        else -> null
    }

    private fun MutableMap<Int, PhysicalKey>.letters(first: Int, row: String) =
        row.forEachIndexed { i, letter ->
            put(first + i, PhysicalKey(letter.toString(), letter.uppercase(), isLetter = true))
        }

    // Scan codes as Linux numbers them, named for what a US keyboard has there.
    private const val SCAN_1 = 2
    private const val SCAN_MINUS = 12
    private const val SCAN_EQUAL = 13
    private const val SCAN_Q = 16
    private const val SCAN_E = 18
    private const val SCAN_LEFT_BRACE = 26
    private const val SCAN_RIGHT_BRACE = 27
    private const val SCAN_A = 30
    private const val SCAN_APOSTROPHE = 40
    private const val SCAN_GRAVE = 41
    private const val SCAN_BACKSLASH = 43
    private const val SCAN_Z = 44
    private const val SCAN_COMMA = 51
    private const val SCAN_SLASH = 53
    private const val SCAN_102ND = 86
}
