package com.wasimaster.wmkeyboard.core.voice.speech

/**
 * Numbers in words for the languages [KokoroPhonemes] reads: Spanish, Italian,
 * Brazilian Portuguese and French. All four write a comma before the decimals
 * and a dot or a space between the thousands. English has its own in
 * [KokoroText].
 */
internal object KokoroNumbers {

    /** The words around a number. [time] joins hours and minutes, [hour] says a full hour. */
    private class Words(
        val ones: List<String>,
        val tens: List<String>,
        val hundreds: List<String>,
        val thousand: String,
        val million: Pair<String, String>,
        val billion: Pair<String, String>,
        val decimal: String,
        val minus: String,
        val time: String,
        val hour: String,
        val currency: Map<String, Pair<String, String>>,
        val symbols: Map<Char, String>,
        val ordinals: List<String>,
    )

    private val ES = Words(
        ones = ("cero uno dos tres cuatro cinco seis siete ocho nueve diez once doce trece catorce quince dieciséis " +
            "diecisiete dieciocho diecinueve veinte veintiuno veintidós veintitrés veinticuatro veinticinco " +
            "veintiséis veintisiete veintiocho veintinueve").split(' '),
        tens = listOf("", "", "veinte", "treinta", "cuarenta", "cincuenta", "sesenta", "setenta", "ochenta", "noventa"),
        hundreds = listOf(
            "", "ciento", "doscientos", "trescientos", "cuatrocientos", "quinientos", "seiscientos", "setecientos",
            "ochocientos", "novecientos",
        ),
        thousand = "mil",
        million = "millón" to "millones",
        billion = "billón" to "billones",
        decimal = "coma",
        minus = "menos",
        time = " ",
        hour = "",
        currency = mapOf(
            "€" to ("euro" to "euros"), "$" to ("dólar" to "dólares"), "£" to ("libra" to "libras"),
            "R$" to ("real" to "reales"),
        ),
        symbols = mapOf('%' to "por ciento", '&' to "y", '+' to "más", '=' to "igual a", '@' to "arroba", '°' to "grados"),
        ordinals = "primer segund tercer cuart quint sext séptim octav noven décim".split(' '),
    )

    private val IT = Words(
        ones = ("zero uno due tre quattro cinque sei sette otto nove dieci undici dodici tredici quattordici quindici " +
            "sedici diciassette diciotto diciannove").split(' '),
        tens = listOf("", "", "venti", "trenta", "quaranta", "cinquanta", "sessanta", "settanta", "ottanta", "novanta"),
        hundreds = emptyList(),
        thousand = "mille",
        million = "milione" to "milioni",
        billion = "miliardo" to "miliardi",
        decimal = "virgola",
        minus = "meno",
        time = " e ",
        hour = "",
        currency = mapOf(
            "€" to ("euro" to "euro"), "$" to ("dollaro" to "dollari"), "£" to ("sterlina" to "sterline"),
            "R$" to ("real" to "real"),
        ),
        symbols = mapOf('%' to "per cento", '&' to "e", '+' to "più", '=' to "uguale a", '@' to "chiocciola", '°' to "gradi"),
        ordinals = "prim second terz quart quint sest settim ottav non decim".split(' '),
    )

    private val PT = Words(
        ones = ("zero um dois três quatro cinco seis sete oito nove dez onze doze treze quatorze quinze dezesseis " +
            "dezessete dezoito dezenove").split(' '),
        tens = listOf("", "", "vinte", "trinta", "quarenta", "cinquenta", "sessenta", "setenta", "oitenta", "noventa"),
        hundreds = listOf(
            "", "cento", "duzentos", "trezentos", "quatrocentos", "quinhentos", "seiscentos", "setecentos",
            "oitocentos", "novecentos",
        ),
        thousand = "mil",
        million = "milhão" to "milhões",
        billion = "bilhão" to "bilhões",
        decimal = "vírgula",
        minus = "menos",
        time = " e ",
        hour = " horas",
        currency = mapOf(
            "€" to ("euro" to "euros"), "$" to ("dólar" to "dólares"), "£" to ("libra" to "libras"),
            "R$" to ("real" to "reais"),
        ),
        symbols = mapOf('%' to "por cento", '&' to "e", '+' to "mais", '=' to "igual a", '@' to "arroba", '°' to "graus"),
        ordinals = "primeir segund terceir quart quint sext sétim oitav non décim".split(' '),
    )

    private val FR = Words(
        ones = ("zéro un deux trois quatre cinq six sept huit neuf dix onze douze treize quatorze quinze seize " +
            "dix-sept dix-huit dix-neuf").split(' '),
        tens = listOf(
            "", "", "vingt", "trente", "quarante", "cinquante", "soixante", "soixante", "quatre-vingt", "quatre-vingt",
        ),
        hundreds = emptyList(),
        thousand = "mille",
        million = "million" to "millions",
        billion = "milliard" to "milliards",
        decimal = "virgule",
        minus = "moins",
        time = " heures ",
        hour = " heures",
        currency = mapOf(
            "€" to ("euro" to "euros"), "$" to ("dollar" to "dollars"), "£" to ("livre" to "livres"),
            "R$" to ("real" to "reals"),
        ),
        symbols = mapOf('%' to "pour cent", '&' to "et", '+' to "plus", '=' to "égale", '@' to "arobase", '°' to "degrés"),
        ordinals = emptyList(),
    )

    private fun wordsOf(language: KokoroVoices.Language): Words = when (language) {
        KokoroVoices.Language.ES -> ES
        KokoroVoices.Language.IT -> IT
        KokoroVoices.Language.PT_BR -> PT
        KokoroVoices.Language.FR -> FR
        KokoroVoices.Language.EN_US, KokoroVoices.Language.EN_GB, KokoroVoices.Language.ZH ->
            error("${language.lang} has its own number words")
    }

    // Built on first use, as in KokoroText: a compiled Regex keeps native ICU sets.
    private const val NUM = """\d+(?:[.,]\d+)*"""
    private val SPACED_THOUSANDS by lazy { Regex("""(?<=\d) (?=\d{3}(?!\d))""") }
    private val CLOCK by lazy { Regex("""(?<!\d)(\d{1,2}):(\d{2})(?!\d)""") }
    private val MONEY_BEFORE by lazy { Regex("""(R\$|[€$£]) ?($NUM)""") }
    private val MONEY_AFTER by lazy { Regex("""($NUM) ?([€$£])""") }
    private val ORDINAL by lazy { Regex("""(?<!\d)(\d{1,2})\.?([ºª])""") }
    private val FRENCH_ORDINAL by lazy { Regex("""(?<!\d)(\d{1,3})(ers?|res?|[èe]mes?|es?)(?!\p{L})""") }
    private val NEGATIVE by lazy { Regex("""(?<![\p{L}\p{N}])-(?=\d)""") }
    private val NUMBER by lazy { Regex(NUM) }

    /** [text] with its numbers, prices, clock times and the signs beside them in [language]'s words. */
    fun normalize(text: String, language: KokoroVoices.Language): String {
        val w = wordsOf(language)
        var s = text.replace(' ', ' ').replace(' ', ' ')
        if (s.any(Char::isDigit)) {
            s = SPACED_THOUSANDS.replace(s, ".")
            s = CLOCK.replace(s) { m ->
                val hour = cardinal(m.groupValues[1].toLong(), language)
                val minutes = m.groupValues[2].toLong()
                if (minutes == 0L) " $hour${w.hour} " else " $hour${w.time}${cardinal(minutes, language)} "
            }
            s = MONEY_BEFORE.replace(s) { m -> money(m.groupValues[2], m.groupValues[1], w, language) }
            s = MONEY_AFTER.replace(s) { m -> money(m.groupValues[1], m.groupValues[2], w, language) }
            s = if (language == KokoroVoices.Language.FR) {
                FRENCH_ORDINAL.replace(s) { m -> " ${frenchOrdinal(m.groupValues[1].toLong(), m.groupValues[2])} " }
            } else {
                ORDINAL.replace(s) { m ->
                    val stem = w.ordinals.getOrNull(m.groupValues[1].toInt() - 1)
                    if (stem == null) m.groupValues[1] + " " else " $stem${if (m.groupValues[2] == "ª") "a" else "o"} "
                }
            }
            s = NEGATIVE.replace(s, " ${w.minus} ")
            s = NUMBER.replace(s) { m -> " ${number(m.value, w, language)} " }
        }
        if (s.any { it in w.symbols }) {
            s = buildString { for (c in s) w.symbols[c]?.let { append(' ').append(it).append(' ') } ?: append(c) }
        }
        return s
    }

    private fun money(amount: String, sign: String, w: Words, language: KokoroVoices.Language): String {
        val name = w.currency.getValue(sign)
        val said = if (amount == "1") "${shortOne(w.ones[1], language)} ${name.first}" else "${number(amount, w, language)} ${name.second}"
        return " $said "
    }

    /** 1er "premier", 1re "première", 2e "deuxième", 9e "neuvième". */
    private fun frenchOrdinal(n: Long, ending: String): String {
        if (n == 1L) return if (ending.startsWith("r")) "première" else "premier"
        val said = cardinal(n, KokoroVoices.Language.FR)
        val stem = when {
            said.endsWith("cinq") -> said + "u"
            said.endsWith("neuf") -> said.dropLast(1) + "v"
            said.endsWith("vingts") -> said.dropLast(1)
            said.endsWith("e") -> said.dropLast(1)
            else -> said
        }
        return stem + "ième"
    }

    /** "1.134" → a thousand and more, "3,5" → three comma five, "1.2.3" → its parts one by one. */
    private fun number(text: String, w: Words, language: KokoroVoices.Language): String {
        val parts = text.split('.', ',')
        val marks = text.filter { it == '.' || it == ',' }
        if (marks.isEmpty()) return whole(text, language)
        val oneMark = marks.all { it == marks[0] }
        val grouped = parts[0].length <= 3 && parts[0][0] != '0' && parts.drop(1).all { it.length == 3 }
        if (oneMark && grouped && (marks[0] == '.' || marks.length > 1)) return whole(parts.joinToString(""), language)
        val decimals = !oneMark || marks.length == 1
        if (!decimals || marks.last() in marks.dropLast(1)) return parts.joinToString(" ") { whole(it, language) }
        val tail = parts.last()
        val said = if (tail[0] == '0' || tail.length > 2) digits(tail, w) else cardinal(tail.toLong(), language)
        return "${whole(parts.dropLast(1).joinToString(""), language)} ${w.decimal} $said"
    }

    /** A phone or account number, or one that starts with a zero, is read digit by digit. */
    private fun whole(digits: String, language: KokoroVoices.Language): String =
        if (digits.length > MAX_DIGITS || (digits.length > 1 && digits[0] == '0')) {
            digits(digits, wordsOf(language))
        } else {
            cardinal(digits.toLong(), language)
        }

    private fun digits(text: String, w: Words): String = text.map { w.ones[Character.digit(it, 10)] }.joinToString(" ")

    /** [n] in [language]'s words. */
    fun cardinal(n: Long, language: KokoroVoices.Language): String {
        val w = wordsOf(language)
        if (n < THOUSAND) return belowThousand(n.toInt(), w, language)
        if (n < MILLION) {
            val count = (n / THOUSAND).toInt()
            val rest = (n % THOUSAND).toInt()
            val head = if (count == 1) {
                w.thousand
            } else {
                var many = shortOne(belowThousand(count, w, language), language)
                if (language == KokoroVoices.Language.FR && (many.endsWith("cents") || many.endsWith("vingts"))) {
                    many = many.dropLast(1)
                }
                if (language == KokoroVoices.Language.IT) many + "mila" else "$many ${w.thousand}"
            }
            return if (rest == 0) head else head + joint(rest.toLong(), language) + belowThousand(rest, w, language)
        }
        // Spanish counts in millions up to a million million; the others have a word for a thousand million.
        val large = if (language == KokoroVoices.Language.ES) MILLION * MILLION else MILLION * THOUSAND
        val step = if (n < large) MILLION else large
        val names = if (n < large) w.million else w.billion
        val count = n / step
        val rest = n % step
        val head = if (count == 1L) {
            "${shortOne(w.ones[1], language)} ${names.first}"
        } else {
            "${shortOne(cardinal(count, language), language)} ${names.second}"
        }
        return if (rest == 0L) head else head + joint(rest, language) + cardinal(rest, language)
    }

    /** Portuguese says "e" before a last part under a hundred or of whole hundreds; the others say nothing. */
    private fun joint(rest: Long, language: KokoroVoices.Language): String =
        if (language == KokoroVoices.Language.PT_BR && (rest < 100 || (rest < THOUSAND && rest % 100 == 0L))) " e " else " "

    /** "uno" in front of a noun: "un millón", "veintiún mil", "un milione". */
    private fun shortOne(said: String, language: KokoroVoices.Language): String = when (language) {
        KokoroVoices.Language.ES -> when {
            said.endsWith("veintiuno") -> said.dropLast(3) + "ún"
            said.endsWith("uno") -> said.dropLast(1)
            else -> said
        }
        KokoroVoices.Language.IT -> if (said == "uno") "un" else said
        else -> said
    }

    private fun belowThousand(n: Int, w: Words, language: KokoroVoices.Language): String {
        val count = n / 100
        val rest = n % 100
        if (count == 0) return belowHundred(rest, w, language)
        val tail = if (rest == 0) "" else belowHundred(rest, w, language)
        return when (language) {
            KokoroVoices.Language.ES -> if (n == 100) "cien" else join(w.hundreds[count], " ", tail)
            KokoroVoices.Language.PT_BR -> if (n == 100) "cem" else join(w.hundreds[count], " e ", tail)
            KokoroVoices.Language.IT -> join((if (count == 1) "" else w.ones[count]) + "cento", " ", tail)
            else -> join(
                (if (count == 1) "" else w.ones[count] + " ") + (if (count > 1 && rest == 0) "cents" else "cent"), " ", tail,
            )
        }
    }

    private fun join(head: String, between: String, tail: String): String = if (tail.isEmpty()) head else head + between + tail

    private fun belowHundred(n: Int, w: Words, language: KokoroVoices.Language): String {
        if (n < w.ones.size) return w.ones[n]
        val ten = n / 10
        val one = n % 10
        val head = w.tens[ten]
        return when (language) {
            KokoroVoices.Language.ES -> join(head, " y ", if (one == 0) "" else w.ones[one])
            KokoroVoices.Language.PT_BR -> join(head, " e ", if (one == 0) "" else w.ones[one])
            // ventuno, ventotto, ventitré
            KokoroVoices.Language.IT -> when (one) {
                0 -> head
                1, 8 -> head.dropLast(1) + w.ones[one]
                3 -> head + "tré"
                else -> head + w.ones[one]
            }
            // soixante et onze, quatre-vingts, quatre-vingt-un
            else -> when {
                ten == 7 || ten == 9 -> head + (if (n == 71) " et " else "-") + w.ones[10 + one]
                one == 0 -> if (ten == 8) head + "s" else head
                one == 1 && ten != 8 -> "$head et un"
                else -> "$head-${w.ones[one]}"
            }
        }
    }

    private const val THOUSAND = 1_000L
    private const val MILLION = 1_000_000L
    private const val MAX_DIGITS = 15
}
