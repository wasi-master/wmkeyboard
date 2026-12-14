package com.wasimaster.wmkeyboard.core.prediction

/**
 * The dot (nukta) everyday Hindi leaves out. Hindi writes the z of *zindagi*
 * as ज़ and the f of *saaf* as फ़, but most people, Google's recogniser
 * included, write the plain letters: जिंदगी, साफ. Read letter by letter those
 * are "jindagi" and "saaph", which nobody types in Hinglish (#1621).
 *
 * [restored] puts the dot back, so the spelling maps (which list the dotted
 * form) and the rules both read the sound that is said. Which words have a z
 * cannot be told from their letters, so those are listed by stem, checked
 * against a Hindi word count. For फ it is the other way round: nearly every
 * word that has it is Persian, Arabic or English and is said with an f, and
 * the native words said with ph are the ones listed.
 */
internal object HindiNukta {

    private const val NUKTA = '़'
    private const val JA = 'ज'
    private const val PHA = 'फ'
    private const val VIRAMA = '्'

    /** [word] (nukta letters taken apart, as the romanizer normalises) with its missing dots, or itself. */
    fun restored(word: String): String {
        if (JA !in word && PHA !in word) return word
        return withF(withZ(word))
    }

    private fun withZ(word: String): String {
        if (JA !in word || dotted(word, JA)) return word
        EXACT[word]?.let { return it }
        for (length in minOf(word.length, LONGEST) downTo 2) {
            val stem = word.substring(0, length)
            val whole = STEMS[stem] ?: continue
            if (NOT_Z.any { word.startsWith(it) }) return word
            return whole + word.substring(length)
        }
        return word
    }

    private fun withF(word: String): String {
        if (PHA !in word || dotted(word, PHA) || PH.any { word.startsWith(it) } || PH_INSIDE.any { it in word }) return word
        val out = StringBuilder(word.length + 1)
        for ((i, c) in word.withIndex()) {
            out.append(c)
            // स्फ is Sanskrit's sph: विस्फोट, स्फूर्ति.
            if (c == PHA && !(i >= 2 && word[i - 1] == VIRAMA && word[i - 2] == 'स')) out.append(NUKTA)
        }
        return out.toString()
    }

    /** Whether the writer already dots [letter] in [word]: then the bare ones are meant. */
    private fun dotted(word: String, letter: Char): Boolean {
        var i = word.indexOf(letter)
        while (i >= 0) {
            if (word.getOrNull(i + 1) == NUKTA) return true
            i = word.indexOf(letter, i + 1)
        }
        return false
    }

    /** Word beginnings with a z, written with the dot; whatever follows is kept (ज़रूर covers ज़रूरत, ज़रूरी). */
    private val STEMS: Map<String, String> = (
        "ज़िंदगी ज़िन्दगी ज़िंदा ज़िन्दा ज़िंदादिल ज़रूर ज़रुर ज़्यादा ज़रिए ज़रिये ज़रिया ज़मीन ज़माना ज़माने ज़मानत " +
            "ज़बरदस्त ज़बर्दस्त ज़बरन ज़बान ज़ुबान ज़िम्मेदार ज़िम्मेवार ज़िम्मा ज़िम्मे ज़िक्र ज़ाहिर ज़ालिम ज़ुल्म ज़हर ज़ख्म ज़ख्मी " +
            "ज़ुकाम ज़ेवर ज़ंजीर ज़ोर ज़ोरदार ज़ब्त ज़िद ज़िद्द ज़ीरो ज़ूम ज़ैतून ज़ेहन ज़ायका ज़मीर ज़नाना " +
            "चीज़ नज़र नज़रअंदाज़ नज़ारा नज़ारे नज़दीक नज़ाकत मज़ा मज़े मज़ेदार मज़ाक मज़बूत मज़बूर मज़दूर मज़हब मज़मून मंज़िल मंज़ूर मर्ज़ी मरीज़ मर्ज़ " +
            "हज़ार हज़म हाज़िर हाज़िरी आवाज़ आज़ाद आज़मा अंदाज़ अन्दाज़ अंदाज़ा इंतज़ार इन्तज़ार इंतज़ाम इन्तज़ाम इजाज़त इज़्ज़त इज़हार इज़ाफा " +
            "तेज़ तेज़ी दरवाज़ दस्तावेज़ बाज़ार बाज़ी बाज़ू बदतमीज़ तमीज़ कमज़ोर कागज़ कब्ज़ कर्ज़ फर्ज़ फर्ज़ी " +
            "रोज़ रोज़ा रोज़गार रोज़ाना नाराज़ गुज़र गुज़ार गज़ब गज़ल वज़न वज़ीर वज़ीफा मेज़ मेज़बान मिज़ाज अंग्रेज़ अंग्रेज़ी " +
            "खज़ान साज़िश राज़ी रज़ामंद रज़ाई नाज़ुक ताज़ा ताज़ी ताज़े ताज़गी सब्ज़ी अज़ीज़ अज़ान नमाज़ परहेज़ लिहाज़ एतराज़ ऐतराज़ " +
            "तराज़ू जहाज़ औज़ार प्याज़ हरगिज़ महज़ मुआवज़ा मोज़ा मोज़े कमीज़ दर्ज़ी बुज़ुर्ग बुज़दिल धोखेबाज़ बल्लेबाज़ गेंदबाज़ आतिशबाज़ " +
            "शहज़ादा शहज़ादी अल्फाज़ लफ्ज़ हिफाज़त लाज़मी लाज़िम नज़ला प्लीज़ साइज़ प्राइज़ सरप्राइज़ क्विज़ मैगज़ीन " +
            "म्यूज़ियम म्यूज़िक डिज़ाइन डिज़ाइनर बिज़नेस बिज़ी न्यूज़ यूज़र ब्राउज़र रिज़ल्ट रिलीज़ एग्ज़ाम सीज़न कज़िन पिज़्ज़ा टीज़र फ्रीज़र लेज़र ट्रेज़र"
        ).split(' ').associateBy { it.replace(NUKTA.toString(), "") }

    /** Short words that are only the whole word: सज़ा is a punishment, सजाना is to decorate. */
    private val EXACT: Map<String, String> =
        "ज़ोन सज़ा सज़ाएं सज़ाएँ सज़ाओं ज़रा ज़िप ज़ू फ्रिज़ फ़्रीज़ फ्रीज़ ईज़ी क्रेज़ी"
            .split(' ').associateBy { it.replace(NUKTA.toString(), "") }

    /** What a stem above would catch and should not: गुजरात is no गुज़र. */
    private val NOT_Z = listOf("गुजरात", "गुजराल", "तेजस", "तेजपाल", "मेजर", "मजाल", "रोजर", "जोरहाट", "बाजीराव", "राजीव")

    /** Native words said with ph: फिर, फल, फूल. */
    private val PH = listOf(
        "फिर", "फल", "फूल", "फुला", "फूट", "फूंक", "फूँक", "फुंक", "फेंक", "फेर", "फैल", "फट", "फाट", "फाड़", "फंस", "फँस", "फांस", "फाँस",
        "फिसल", "फोड़", "फुसफुस", "फीका", "फीकी", "फीके", "फड़", "फेफड़", "फाल्गुन", "फुदक", "फुहार", "फावड़", "फंद", "फन्द", "गुफा",
    )

    /** The same, inside a longer word: सफल, विफलता, मूंगफली. */
    private val PH_INSIDE = listOf("सफल", "विफल", "निष्फल", "मूंगफली", "मूँगफली", "फलस्वरूप")

    private val LONGEST = STEMS.keys.maxOf { it.length }
}
