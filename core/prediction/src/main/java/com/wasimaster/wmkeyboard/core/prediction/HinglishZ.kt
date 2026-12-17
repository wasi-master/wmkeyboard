package com.wasimaster.wmkeyboard.core.prediction

/**
 * Hinglish words with a z that a recognizer wrote in Latin letters with a j:
 * "jindagi", "jarurat", "kamjor" (#1621). [HindiNukta] mends the same words
 * when they come back in Devanagari without their dot; this is for the ones
 * that come back in Latin letters already, which the romanizer leaves as they
 * are.
 *
 * Only listed spellings change, each to the spelling Hinglish chat writes.
 * Which words have a z cannot be told from their letters (jaana, jaldi and
 * jeena keep their j), and a looser match would catch a native word that
 * happens to look like one of these once its vowels are folded: "baji", the
 * bell rang, is not "baazi". Words that are also a common name or another
 * word with a j (raj, tej, jor, moj, gujar) are left out.
 */
object HinglishZ {

    /** [text] with every listed j spelling replaced, its capitals kept. The same string when none is there. */
    fun respell(text: String): String {
        if (text.none { it == 'j' || it == 'J' }) return text
        return WORD.replace(text) { match ->
            val word = match.value
            val fixed = SPELLINGS[word.lowercase()] ?: return@replace word
            when {
                word.length > 1 && word.all { it.isUpperCase() } -> fixed.uppercase()
                word[0].isUpperCase() -> fixed.replaceFirstChar { it.uppercaseChar() }
                else -> fixed
            }
        }
    }

    private val WORD = Regex("[A-Za-z]+")

    /** "z spelling: j spellings", the j ones as recognizers and people write them. */
    private val SPELLINGS: Map<String, String> = """
        zindagi: jindagi jindgi jindagee jindgee
        zindagiyan: jindagiyan jindgiyan
        zinda: jinda
        zindadil: jindadil
        zaroor: jaroor jarur jaruur
        zaroorat: jaroorat jarurat jaroorath
        zarooratein: jarooraten jaruraten
        zaroori: jaroori jaruri
        zyada: jyada jyaada jayada
        zariye: jariye jariyee
        zariya: jariya
        zameen: jameen jamin jamiin
        zamana: jamana jamaana
        zamane: jamane jamaane
        zamanat: jamanat jamaanat
        zabardast: jabardast jabardust jabarjast
        zabaan: jabaan jaban
        zubaan: jubaan juban
        zimmedaar: jimmedar jimmedaar jimmewar jimmewaar
        zimmedaari: jimmedari jimmedaari jimmewari jimmewaari
        zikr: jikr jikar
        zahir: jahir jaahir
        zalim: jalim jaalim
        zulm: julm
        zahar: jahar jehar
        zakhm: jakhm jakham
        zakhmi: jakhmi
        zukam: jukam jukaam
        zevar: jevar jewar
        zanjeer: janjeer janjir
        zidd: jidd
        zid: jid
        kamzor: kamjor kamjoor
        kamzori: kamjori kamjoori
        mazboot: majboot majbut majbuut
        mazbooti: majbooti majbuti
        mazdoor: majdoor majdur
        mazhab: majhab
        mazaak: majak majaak
        mazedaar: majedar majedaar
        maza: maja
        nazar: najar
        nazdeek: najdeek najdik
        manzil: manjil
        manzoor: manjoor manjur
        marzi: marji
        mareez: marij mareej
        hazaar: hajaar
        hazir: hajir haajir
        hazam: hajam
        awaaz: awaj awaaj aawaj aawaaj aavaj
        azaad: ajad ajaad aajad aajaad
        azaadi: ajadi ajaadi aajadi aajaadi
        andaaz: andaj andaaj
        andaaza: andaja andaaja
        intezaar: intjar intjaar intejar intejaar intajar
        intezaam: intjam intjaam intejam intejaam
        izzat: ijjat
        ijazat: ijajat
        izhaar: ijhar ijhaar
        izafa: ijafa ijaafa
        bazaar: bajar bajaar
        kagaz: kagaj kaagaj
        karz: karj
        karza: karja
        farz: farj
        rozgar: rojgar rojgaar
        rozana: rojana rojaana
        naraaz: naraj naraaj
        naraazgi: narajgi naraajgi
        gazab: gajab
        ghazal: gajal
        wazan: wajan vajan
        wazir: wajir vajir
        sabzi: sabji
        sabziyan: sabjiyan
        taaza: taja taaja
        taazgi: tajgi taajgi
        nazuk: najuk naajuk
        saazish: sajish saajish
        jahaaz: jahaj jahaaj
        auzaar: aujar aujaar
        pyaaz: pyaj pyaaj
        hargiz: hargij
        kameez: kamij kameej
        darzi: darji
        buzurg: bujurg
        lafz: lafj
        alfaaz: alfaj alfaaj
        hifazat: hifajat hifaajat
        lazmi: lajmi laajmi
        mizaaj: mijaj mijaaj
        angrez: angrej
        angrezi: angreji
        darwaza: darwaja darwaaja darvaja
        dastavez: dastavej
        tameez: tamij tameej
        badtameez: badtamij badtameej
        mezbaan: mejban mejbaan
        khazana: khajana khajaana
        razai: rajai rajaai
        azeez: ajeej ajij
        namaz: namaj namaaj
        parhez: parhej
        lihaaz: lihaj lihaaj
        etraaz: etraj etraaj aitraj aitraaj
        tarazu: taraju taraaju
        mahaz: mahaj
        muaavza: muavja muaavja muavaja
        shehzada: shahjada shehjada shahjaada shehjaada
        shehzadi: shahjadi shehjadi shahjaadi shehjaadi
        nazla: najla
        nazara: najara najaara
    """.trimIndent().lineSequence()
        .filter { ':' in it }
        .flatMap { line ->
            val z = line.substringBefore(':').trim()
            line.substringAfter(':').trim().split(' ').filter { it.isNotEmpty() }.map { it to z }
        }
        .toMap()
}
