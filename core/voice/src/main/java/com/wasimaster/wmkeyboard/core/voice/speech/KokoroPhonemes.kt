package com.wasimaster.wmkeyboard.core.voice.speech

import android.content.Context
import java.text.Normalizer
import java.util.Locale

/**
 * Spanish, Italian, Brazilian Portuguese and French text as the phonemes
 * Kokoro reads (#1851). The model has voices for them, but sherpa-onnx 2.0
 * ships word lists for English and Mandarin only and no longer links
 * espeak-ng, which made the phonemes for the rest.
 *
 * A word is looked up whole first, then letter by letter with the letters
 * around it, from a table `scripts/build_kokoro_g2p.py` learned from how the
 * 50,000 commonest words of the language are said. What changes between words
 * is here: French liaison and elision, Spanish d and b softening after a
 * vowel, Portuguese s before a vowel.
 *
 * sherpa-onnx takes words, not phonemes, so [spell] writes each word as the
 * keys of [LEXICON] joined by hyphens: a hyphenated word it does not know is
 * cut at the hyphens and every part looked up, which hands it the phonemes
 * one by one.
 */
internal class KokoroPhonemes(private val language: KokoroVoices.Language, private val table: Map<String, String>) {

    private val rules = RULES.getValue(language)

    /** [text] as phonemes, words apart by spaces, with the punctuation Kokoro pauses at. [locale] picks the accent. */
    fun phonemes(text: String, locale: Locale): String {
        val said = KokoroNumbers.normalize(
            Normalizer.normalize(text, Normalizer.Form.NFC).replace('’', '\''),
            language,
        )
        val out = ArrayList<String>()
        // The word before, or null behind a pause: nothing joins across one.
        var before: String? = null
        for (match in TOKEN.findAll(said)) {
            val token = match.value
            if (!token[0].isLetter()) {
                MARKS[token[0]]?.let { mark ->
                    if (out.isNotEmpty() && out.last() !in PAUSES) out += mark
                    before = null
                }
                continue
            }
            val word = token.lowercase(Locale.ROOT)
            var sounds = if (initials(token, word)) letters(word) else read(word)
            if (sounds.isEmpty()) continue
            if (before != null) sounds = join(out, before, word, sounds)
            if (language == KokoroVoices.Language.ES && locale.country.isNotEmpty() && locale.country != "ES") {
                // Latin America: z and c as s, ll as y.
                sounds = sounds.replace('θ', 's').replace('ʎ', 'ʝ')
            }
            out += sounds
            before = word
        }
        val line = StringBuilder()
        for (part in out) {
            if (line.isNotEmpty() && part !in PAUSES) line.append(' ')
            line.append(part)
        }
        return line.toString()
    }

    /** Two or three capitals with no vowel among them, "TV" or "DVD", are said as letters. */
    private fun initials(token: String, word: String): Boolean =
        token.length in 2..3 && token.all(Char::isUpperCase) && word.none { it in VOWEL_LETTERS }

    private fun letters(word: String): String =
        word.mapNotNull { rules.names[it] }.joinToString("") { spelled(it) }

    /** [word], lower case, which may hold apostrophes and hyphens. */
    private fun read(word: String): String {
        rules.short[word]?.let { return it.split(' ').joinToString(" ", transform = ::read) }
        val cut = word.indexOf('\'')
        if (cut > 0 && cut < word.length - 1) {
            when (language) {
                KokoroVoices.Language.FR -> return frenchElision(word, cut)
                KokoroVoices.Language.IT -> return italianElision(word, cut)
                else -> Unit
            }
        }
        val parts = word.split('-', '\'').filter(String::isNotEmpty)
        val sounds = StringBuilder()
        for ((i, part) in parts.withIndex()) {
            val one = single(part)
            if (i > 0 && language == KokoroVoices.Language.FR && one.isNotEmpty()) {
                // The t of "peut-être" and of "vingt-deux", though not of "quatre-vingt-deux".
                val last = parts[i - 1]
                val counted = last == "vingt" && parts.getOrNull(i - 2) != "quatre" && !startsWithVowel(one)
                if (counted) sounds.append('t') else liaison(last, part, one)?.let { sounds.append(it) }
            }
            sounds.append(one)
        }
        return sounds.toString()
    }

    private fun frenchElision(word: String, cut: Int): String {
        if (word == "aujourd'hui") return "oʒuʁdyˈi"
        val head = word.substring(0, cut)
        return (FRENCH_ELIDED[head] ?: read(head).replace("ˈ", "")) + read(word.substring(cut + 1))
    }

    /** "l'università", "anch'io": the short word runs into the next. "un po'" and "c'è" are words of their own. */
    private fun italianElision(word: String, cut: Int): String {
        val head = word.substring(0, cut)
        val rest = word.substring(cut + 1)
        val sounds = when {
            head == "c" -> if (rest[0] in "eèéiì") "ʧ" else "k"
            head.length == 1 && head[0] in "ldmtsvn" -> head
            else -> single(ITALIAN_ELIDED[head] ?: (head + "a")).replace("ˈ", "").dropLast(1)
        }
        // "è" alone is said lightly; in "dov'è" and "c'è" it is what the word leans on.
        return sounds + if (rest == "è") "ˈɛ" else read(rest)
    }

    /** One word with nothing joined to it: whole from the table, else by its letters. */
    private fun single(word: String): String {
        val plain = folded(word)
        if (plain.isEmpty()) return ""
        table["=$plain"]?.let { return it }
        if (plain.none { it in VOWEL_LETTERS }) return letters(plain)
        return spelled(plain)
    }

    /** [word] by the letter rules, with its stress. */
    private fun spelled(word: String): String {
        table["=$word"]?.let { return it }
        val parts = word.indices.mapTo(ArrayList()) { look(word, it, LETTER_CONTEXT) }
        val vowels = parts.indices.filter { i -> parts[i].any { it in VOWEL_SOUNDS } }
        if (vowels.isEmpty()) return parts.joinToString("")
        val written = vowels.lastOrNull { word[it] in rules.accents }
        val fromEnd = look(word, word.length, STRESS_CONTEXT).toIntOrNull()
        val at = written
            ?: fromEnd?.let { vowels[maxOf(0, vowels.size - 1 - it)] }
            ?: return parts.joinToString("")
        val cut = parts[at].indexOfFirst { it in VOWEL_SOUNDS }
        parts[at] = parts[at].substring(0, cut) + "ˈ" + parts[at].substring(cut)
        return parts.joinToString("")
    }

    /** The answer of the longest key in the table for position [at] of [word]; past its end, the stress's. */
    private fun look(word: String, at: Int, context: IntArray): String {
        val key = StringBuilder().append(word.getOrElse(at) { '#' })
        var best = table[key.toString()].orEmpty()
        for (step in context) {
            key.append(word.getOrElse(at + step) { '#' })
            table[key.toString()]?.let { best = it }
        }
        return best
    }

    /** [word] with any letter the language does not write brought down to its plain form, or dropped. */
    private fun folded(word: String): String {
        if (word.all { it in rules.alphabet }) return word
        return buildString {
            for (c in word) {
                if (c in rules.alphabet) {
                    append(c)
                } else {
                    Normalizer.normalize(c.toString(), Normalizer.Form.NFD).filterTo(this) { it in rules.alphabet }
                }
            }
        }
    }

    /** What [sounds] becomes behind the last word of [out], which may change too. */
    private fun join(out: ArrayList<String>, before: String, word: String, sounds: String): String {
        val last = out.last()
        when (language) {
            KokoroVoices.Language.ES -> {
                if (last.last() !in "nmŋ") {
                    return (SOFTENED[sounds[0]] ?: return sounds) + sounds.substring(1)
                }
                if (last.last() == 'n' && sounds[0] in "bp") out[out.size - 1] = last.dropLast(1) + "m"
            }
            KokoroVoices.Language.PT_BR -> {
                val first = sounds.trimStart('ˈ')[0]
                if (last.last() == 's' && (first in VOWEL_SOUNDS || first in VOICED)) out[out.size - 1] = last.dropLast(1) + "z"
            }
            KokoroVoices.Language.FR -> liaison(before.substringAfterLast('-'), word, sounds)?.let { heard ->
                // "six" and "dix" end on an s of their own, which turns into the z.
                val open = if (heard == 'z') last.removeSuffix("s") else last
                if (last.last() != heard) out[out.size - 1] = open + heard
            }
            else -> Unit
        }
        return sounds
    }

    /** The silent last consonant of [before] heard in front of a vowel: "les‿enfants", "c'est‿un". */
    private fun liaison(before: String, word: String, sounds: String): Char? {
        if (!startsWithVowel(sounds) || ASPIRATED.any(word::startsWith)) return null
        return when (before.substringAfterLast('\'')) {
            in LIAISON_Z -> 'z'
            in LIAISON_N -> 'n'
            in LIAISON_T -> 't'
            else -> null
        }
    }

    private fun startsWithVowel(sounds: String): Boolean =
        sounds.trimStart('ˈ').firstOrNull()?.let { it in VOWEL_SOUNDS } == true

    /** What differs by language: its letters, the accents that mark the stress, letter names and common abbreviations. */
    private class Rules(val alphabet: String, val accents: String, names: String, val short: Map<String, String>) {
        val names: Map<Char, String> = ('a'..'z').zip(names.split(' ')).toMap()
    }

    companion object {

        private const val LATIN = "abcdefghijklmnopqrstuvwxyz"
        private val LETTER_CONTEXT = intArrayOf(1, -1, 2, -2, 3, -3, 4, -4)
        private val STRESS_CONTEXT = intArrayOf(-1, -2, -3, -4, -5, -6)

        private const val VOWEL_LETTERS = "aeiouyáéíóúüàâæèêëîïôœùûÿìòãõ"
        private const val VOWEL_SOUNDS = "aeiouɑɐæɔəɛɪʊyøœʌAIOWYQɨᵻɒɜɚ"
        private const val VOICED = "bdɡvzʒmnlʎɲrɾʤ"

        private val TOKEN by lazy { Regex("""\p{L}[\p{L}\p{M}]*(?:['-]\p{L}[\p{L}\p{M}]*)*|[.,!?;:…\n—–]""") }

        /** What a mark in the text is to Kokoro. */
        private val MARKS = mapOf(
            '.' to ".", ',' to ",", '!' to "!", '?' to "?", ';' to ";", ':' to ",", '…' to ".", '\n' to ",", '—' to ",", '–' to ",",
        )
        private val PAUSES = MARKS.values.toSet()

        private val RULES: Map<KokoroVoices.Language, Rules> = mapOf(
            KokoroVoices.Language.ES to Rules(
                alphabet = LATIN + "áéíóúüñ",
                accents = "áéíóú",
                names = "a be ce de e efe ge ache i jota ka ele eme ene o pe cu erre ese te u uve uvedoble equis ye zeta",
                short = mapOf(
                    "sr" to "señor", "sra" to "señora", "srta" to "señorita", "dr" to "doctor", "dra" to "doctora",
                    "ud" to "usted", "uds" to "ustedes", "etc" to "etcétera", "km" to "kilómetros", "kg" to "kilos",
                    "cm" to "centímetros", "mm" to "milímetros",
                ),
            ),
            KokoroVoices.Language.IT to Rules(
                alphabet = LATIN + "àèéìíîòóùú",
                accents = "àèéìíîòóùú",
                names = "a bi ci di e effe gi acca i ilunga cappa elle emme enne o pi qu erre esse ti u vu doppiavu ics ipsilon zeta",
                short = mapOf(
                    "sig" to "signor", "dott" to "dottor", "prof" to "professor", "ecc" to "eccetera", "km" to "chilometri",
                    "kg" to "chili", "cm" to "centimetri", "mm" to "millimetri",
                ),
            ),
            KokoroVoices.Language.PT_BR to Rules(
                alphabet = LATIN + "áâãàçéêíóôõúü",
                accents = "áéíóúâêô",
                names = "a bê cê dê é efe gê agá i jota cá ele eme ene ó pê quê erre esse tê u vê dáblio xis ípsilon zê",
                short = mapOf(
                    "sr" to "senhor", "sra" to "senhora", "dr" to "doutor", "dra" to "doutora", "etc" to "etcétera",
                    "km" to "quilômetros", "kg" to "quilos", "cm" to "centímetros", "mm" to "milímetros",
                    // Written short in every chat.
                    "vc" to "você", "vcs" to "vocês", "tb" to "também", "pq" to "porque", "blz" to "beleza",
                ),
            ),
            KokoroVoices.Language.FR to Rules(
                alphabet = LATIN + "àâæçéèêëîïôœùûüÿ",
                accents = "",
                names = "a bé cé dé e effe gé ache i ji ka elle emme enne o pé qu erre esse té u vé doublevé ixe igrec zède",
                short = mapOf(
                    "mme" to "madame", "mlle" to "mademoiselle", "dr" to "docteur", "etc" to "et cetera",
                    "km" to "kilomètres", "kg" to "kilos", "cm" to "centimètres", "mm" to "millimètres",
                ),
            ),
        )

        private val SOFTENED = mapOf('b' to "β", 'd' to "ð", 'ɡ' to "ɣ")

        private val ITALIAN_ELIDED = mapOf("anch" to "anche", "neanch" to "neanche", "com" to "come", "dov" to "dove", "ov" to "ove")

        private val FRENCH_ELIDED = mapOf(
            "c" to "s", "d" to "d", "j" to "ʒ", "l" to "l", "m" to "m", "n" to "n", "s" to "s", "t" to "t", "qu" to "k",
            "jusqu" to "ʒysk", "lorsqu" to "lɔʁsk", "puisqu" to "pɥisk", "quelqu" to "kɛlk", "presqu" to "pʁɛsk",
        )
        private val LIAISON_Z = ("les des mes tes ses ces nos vos leurs nous vous ils elles dans chez très sans sous aux plus " +
            "quels quelles deux trois dix six cents vingts").split(' ').toSet()
        private val LIAISON_N = "un mon ton son en on aucun bien rien".split(' ').toSet()
        private val LIAISON_T = "est sont ont petit grand quand tout cent vingt peut".split(' ').toSet()

        /** Words nothing joins on to: those with an aspirated h, and a few others. */
        private val ASPIRATED = ("haut héros honte hors huit onz oui yaourt hasard hain haï haricot hât hibou homard holland hongr " +
            "hurl handicap hockey hall hanche harcel hach halt hamster harnais hiér").split(' ')

        /** Every symbol the tables write, in [LEXICON]'s order; new ones go at the end. */
        private const val SYMBOLS =
            "ʣʥʦʨAIOQSTWYᵊabcdefhijklmnopqrstuvwxyzɑɐɒæβɔɕçɖðʤəɚɛɜɟɡɥɨɪʝɯɰŋɳɲɴøɸθœɹɾɻʁɽʂʃʈʧʊʋʌɣɤχʎʒʔˈˌːʰʲ̃ᵻ"

        /** A word of two letters for each symbol: "qa", "qb" and on, so a key is never a lone letter. */
        private val KEYS: Map<Char, String> = SYMBOLS.withIndex().associate { (i, c) -> c to "${"qxzw"[i / 26]}${'a' + i % 26}" }

        /** The pronunciation dictionary sherpa-onnx opens for these languages: a line per symbol. */
        val LEXICON: String = KEYS.entries.joinToString("") { (symbol, key) -> "$key $symbol\n" }

        /** [phonemes] as words of [LEXICON], the keys of one word joined by hyphens, its spaces and marks kept. */
        fun spell(phonemes: String): String = buildString {
            var joined = false
            for (c in phonemes) {
                val key = KEYS[c]
                if (key != null) {
                    if (joined) append('-')
                    append(key)
                    joined = true
                } else {
                    append(c)
                    joined = false
                }
            }
        }

        fun parse(tsv: String): Map<String, String> {
            val map = HashMap<String, String>(INITIAL_SIZE)
            for (line in tsv.lineSequence()) {
                val tab = line.indexOf('\t')
                if (tab > 0) map[line.substring(0, tab)] = line.substring(tab + 1)
            }
            return map
        }

        private const val INITIAL_SIZE = 16_384

        /** The reader for [language], or null where the model's own word lists read it (English, Mandarin). */
        fun open(context: Context, language: KokoroVoices.Language): KokoroPhonemes? {
            val file = language.table ?: return null
            val tsv = context.applicationContext.assets.open("speech/$file").bufferedReader().use { it.readText() }
            return KokoroPhonemes(language, parse(tsv))
        }
    }
}
