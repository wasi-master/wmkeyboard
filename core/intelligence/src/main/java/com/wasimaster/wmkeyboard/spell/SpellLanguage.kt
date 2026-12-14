package com.wasimaster.wmkeyboard.spell

import com.wasimaster.wmkeyboard.core.prediction.SuggestionEngine
import com.wasimaster.wmkeyboard.core.prediction.UserLexicon
import com.wasimaster.wmkeyboard.core.prediction.WordChecker
import com.wasimaster.wmkeyboard.core.prediction.WordKey
import java.lang.Character.UnicodeScript

/** One language the system spell checker asks about a word. */
interface Speller {

    /** What this language makes of [word]; see [Verdict]. */
    fun judge(word: String, enginesFirst: Boolean): Verdict

    /** Spellings of a word this language does not know, best first, at most [limit]. */
    fun suggestions(word: String, limit: Int, enginesFirst: Boolean): List<String>

    enum class Verdict {
        /** Spelt right. */
        RIGHT,

        /** Not a word of this language. */
        WRONG,

        /** In an alphabet the language is not written in, so it has nothing to say. */
        NO_OPINION,
    }
}

/**
 * One language of the system spell checker: its word lists behind [engine],
 * the words learned from the user ([lexicon]), and [checker], the Hunspell,
 * GiellaLT or Voikko speller the user installed for it ([WordChecker.NONE]
 * without one).
 *
 * `enginesFirst` is the setting that lets the speller overrule the lists. A
 * counted list holds whatever people typed, misspellings included, so with a
 * speller to ask, a word only the list knows is marked; the user's own words
 * still stand. Without a speller it changes nothing.
 *
 * [scripts] are the alphabets the language is written in ([isInScripts]).
 */
class SpellLanguage(
    private val engine: SuggestionEngine,
    private val lexicon: UserLexicon,
    private val checker: WordChecker,
    private val scripts: Set<UnicodeScript>,
) : Speller {

    private val hasChecker: Boolean get() = checker !== WordChecker.NONE

    init {
        engine.wordChecker = checker
    }

    override fun judge(word: String, enginesFirst: Boolean): Speller.Verdict = when {
        !isInScripts(word, scripts) -> Speller.Verdict.NO_OPINION
        knows(word, enginesFirst) -> Speller.Verdict.RIGHT
        else -> Speller.Verdict.WRONG
    }

    private fun knows(word: String, enginesFirst: Boolean): Boolean {
        // The full stop that ends an abbreviation is cut off before the word
        // gets here, so "etc." in the dictionary has to answer for "etc".
        if (isUsersOwn(word) || isUsersOwn("$word.")) return true
        if (hasChecker) {
            if (checker.acceptsWaiting(word)) return true
            if (enginesFirst) return false
        }
        return synchronized(engine) { engine.isKnownWord(word) }
    }

    /** Whether the keyboard's personal dictionary or Android's holds [word]. */
    private fun isUsersOwn(word: String): Boolean {
        val key = WordKey.of(word)
        return lexicon.contains(key) || engine.systemDictionary.contains(key)
    }

    override fun suggestions(word: String, limit: Int, enginesFirst: Boolean): List<String> {
        if (limit <= 0) return emptyList()
        val spellings = if (hasChecker) checker.suggestions(word, limit) else emptyList()
        val (fix, listed) = synchronized(engine) {
            engine.shouldAutocorrect(word) to engine.suggest(word.lowercase(), previousWord = null, limit = limit)
        }
        val ranked = if (hasChecker && enginesFirst) {
            spellings + (listOfNotNull(fix) + listed).filter { knows(it, enginesFirst = true) }
        } else {
            // The correction the keyboard would make, then the speller's best,
            // then each in its own order.
            listOfNotNull(fix) + spellings.take(1) + listed + spellings.drop(1)
        }
        return ranked.filterNot { it.equals(word, ignoreCase = true) }.distinct().take(limit)
    }
}

/** What several languages together make of a word ([spell]). */
sealed interface SpellAnswer {
    /** Nothing here can read the word. */
    data object NoOpinion : SpellAnswer

    /** A word of at least one of the languages. */
    data object Right : SpellAnswer

    /** A word of none, with [spellings] to offer, best first. */
    data class Wrong(val spellings: List<String>) : SpellAnswer
}

/**
 * Asks [spellers] about [word], the field's own language first. One language
 * knowing it is enough, so an English word in a Hungarian message is left
 * alone once English is asked too. The fixes take turns, each language's best
 * before anyone's second, from the first [SUGGESTING_LANGUAGES] that could
 * read the word: a suggestion run can take a quarter of a second.
 */
fun spell(word: String, spellers: List<Speller>, limit: Int, enginesFirst: Boolean): SpellAnswer {
    val wrong = ArrayList<Speller>()
    for (speller in spellers) {
        when (speller.judge(word, enginesFirst)) {
            Speller.Verdict.RIGHT -> return SpellAnswer.Right
            Speller.Verdict.WRONG -> wrong += speller
            Speller.Verdict.NO_OPINION -> Unit
        }
    }
    if (wrong.isEmpty()) return SpellAnswer.NoOpinion
    val each = wrong.take(SUGGESTING_LANGUAGES).map { it.suggestions(word, limit, enginesFirst) }
    val out = LinkedHashSet<String>()
    for (rank in 0 until (each.maxOfOrNull { it.size } ?: 0)) {
        for (list in each) list.getOrNull(rank)?.let { out += it }
    }
    return SpellAnswer.Wrong(out.take(limit))
}

/** Whether [word] is at least [minLength] letters long, counted as a reader counts them. */
fun isLongEnough(word: String, minLength: Int): Boolean =
    minLength <= 1 || word.codePoints().toArray().count { Character.isLetter(it) } >= minLength

/**
 * Whether [word] is single letters with full stops between them: a.m, U.S, e.g.
 * No word list is cut that way, so none can say one of these is wrong.
 */
fun isDottedLetters(word: String): Boolean {
    val parts = word.removeSuffix(".").split('.')
    return parts.size > 1 && parts.all { it.codePointCount(0, it.length) == 1 && Character.isLetter(it.codePointAt(0)) }
}

private const val SUGGESTING_LANGUAGES = 3
