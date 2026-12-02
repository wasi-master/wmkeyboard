package com.wasimaster.wmkeyboard.core.prediction

/**
 * English verb forms, read from the rest of the verb (#395).
 *
 * The bundled English list is a ranked subset of the language, and it holds
 * `corrected` without `corrects` or `correcting`, `fixed` without `fixes` —
 * hundreds of verbs with a form that never made the cut. Unknown means
 * correctable, and the cheapest fix for `corrects` is the one-letter deletion
 * to `correct`, so "the autocorrect corrects" lost its `s` behind the user's
 * back.
 *
 * A spelling is such a verb form when taking off the ending leaves a listed
 * word that the list also knows as a verb, because it holds another of its
 * forms. That witness is what keeps a typo that happens to end like an
 * inflection correctable: `thes` leaves `the`, which is listed but has no
 * `theed` or `theing`. For `-ed` and `-ing` the witness has to be the other
 * participle, never a plural, since nouns take `-s` too: `beds` says nothing
 * about `beding`.
 *
 * Just as important is what this must not protect: a misspelling of a form
 * the list does hold. So nothing is vouched for when any correct spelling of
 * the same form is listed (`admited` beside `admitted`, `fixs` beside
 * `fixes`), when a short verb left out the consonant it doubles (`stoped`),
 * or when the verb is irregular and has no `-ed` at all (`begined`).
 */
internal object Inflections {

    /** Shortest stem worth reading as a verb; `hes`, `ifs` are not. */
    private const val MIN_STEM = 3

    /** How many times rarer than the form a word may be in its list and still count; see [takesEnding]. */
    private const val LISTED_RATIO = 50L

    /** How many times rarer than its stem a form may be and still be one; see [takesEnding]. */
    private const val FORM_RATIO = 1000L

    /**
     * Whether [lower] is the `-s`, `-ed` or `-ing` form of a verb [known]
     * holds in its other forms. [known] answers for lower-case spellings.
     */
    fun isVerbForm(lower: String, known: (String) -> Boolean): Boolean {
        val n = lower.length
        // Cheap string tests first: this runs on every unknown word a space
        // commits, and almost none of them get past here.
        if (n <= MIN_STEM) return false
        return when (lower[n - 1]) {
            's' -> lower[n - 2] != 's' && lettersOnly(lower) && isThirdPerson(lower, n, known)
            'd' -> n > MIN_STEM + 1 && lower[n - 2] == 'e' && lettersOnly(lower) && isPast(lower, n, known)
            'g' -> n > MIN_STEM + 2 && lower.endsWith("ing") && lettersOnly(lower) && isParticiple(lower, n, known)
            else -> false
        }
    }

    /**
     * The endings that make one word out of another (#679), after the list
     * the reporter linked: nouns (*happiness*, *government*, *creation*,
     * *friendship* aside), verbs (*soften*, *realize*, *simplify*) and
     * adjectives (*hopeful*, *famous*, *active*, *historic*, *biggest*).
     *
     * Left out are the ones English also writes as words, since a word typed
     * after another is far likelier than an ending: `able` (*not able*),
     * `less` (*care less*), `or`, `ate`, `ant`, `ice`, `ship`, `hood`, `ward`
     * and `er`.
     */
    val DERIVED_ENDINGS: Set<String> = hashSetOf(
        // Nouns.
        "ness", "ment", "ments", "ity", "ities", "ion", "ions", "ation", "ations", "ition", "tion", "tions",
        "sion", "sions", "ance", "ances", "ence", "ences", "ancy", "ency", "ism", "isms", "ist", "ists", "ian", "ians",
        "ization", "isation", "ogy", "ers", "ery",
        // Verbs.
        "en", "ize", "ise", "izes", "ises", "ized", "ised", "izing", "ising", "ify", "ifies", "ified", "fy",
        // Adjectives.
        "al", "ial", "ible", "ent", "est", "ier", "iest", "ful", "ic", "ical", "ically", "istic", "ive",
        "ous", "ious", "ish", "ings", "ingly",
    )

    /** The endings [withEnding] puts on a word, on their own after a space. */
    val JOINED_ENDINGS: Set<String> = hashSetOf("d", "ed", "es", "ing", "ly") + DERIVED_ENDINGS

    /**
     * [stem] with [ending], one of [JOINED_ENDINGS], on it as English spells
     * the two together, or null when [ending] is not [stem]'s own: `love d`
     * is *loved*, `run ing` *running*, `happy ly` *happily*, `happy ness`
     * *happiness* (#679). [count] is as in [takesEnding].
     */
    fun withEnding(stem: String, ending: String, count: (String) -> Int): String? = when (ending) {
        "ing" -> participleOf(stem, count)
        "ly" -> adverbOf(stem, count)
        in DERIVED_ENDINGS -> derivedForm(stem, ending, count)
        else -> (stem + ending).takeIf { takesEnding(stem, ending, count) }
    }

    /**
     * [stem] with one of [DERIVED_ENDINGS] on it, spelled the ways English
     * joins the two: as they stand (*government*), the silent `e` dropped
     * before a vowel (*creation*, *famous*), a `y` after a consonant turned
     * to `i` (*happiness*, *beautiful*), or a short word's last consonant
     * doubled (*biggest*). Of those, the commonest the list holds as
     * [stem]'s own form ([isOwnForm]); null when it holds none.
     *
     * The list is what says the word exists, so a stem the ending does not
     * belong to (`hop ful`) finds nothing.
     */
    private fun derivedForm(stem: String, ending: String, count: (String) -> Int): String? {
        if (stem.length < MIN_STEM || !lettersOnly(stem) || stem.none { it in VOWELS }) return null
        val last = stem.last()
        val vowelFirst = ending[0] in PLAIN_VOWELS
        val forms = LinkedHashSet<String>(4)
        forms += stem + ending
        if (vowelFirst && last == 'e') forms += stem.dropLast(1) + ending
        if (endsConsonantY(stem) && ending[0] != 'i') forms += stem.dropLast(1) + "i" + ending
        if (vowelFirst && mustDouble(stem)) forms += stem + last + ending
        return forms.filter { isOwnForm(stem, it, ending, count) }.maxByOrNull(count)
    }

    /**
     * Whether [ending], a `d`, `ed` or `es`, is [stem]'s own ending with a
     * space in front of it: `love d`, `walk ed`, `box es` (#679).
     *
     * Spelling alone is not enough. `car ed`, `not ed` and `hat es` all spell
     * a word, but it is *care*, *note* and *hate* that take the ending, and
     * `she d` and `fee d` spell words of no such verb at all. So the ending
     * has to be one English writes on that stem, no listed word with an `e`
     * on the end may own it instead, and a past needs the verb's `-ing` form
     * in the list too. Irregular verbs have none.
     *
     * [count] is one list's own counts, 0 for a word it does not hold. A full
     * list holds nearly any string a few times, so the stem, the `-ing` form
     * and a word that would own the ending count only within
     * [LISTED_RATIO] of the form, and the form within [FORM_RATIO] of the stem.
     *
     * `ed` is also a name, which the lists count in small letters, so it
     * joins only into a word at least as common. `d` and `es` are no words
     * in English, whatever a list counted.
     */
    fun takesEnding(stem: String, ending: String, count: (String) -> Int): Boolean {
        if (stem.length < MIN_STEM || !lettersOnly(stem)) return false
        val form = count(stem + ending).toLong()
        if (form <= 0) return false
        fun listed(word: String): Boolean = count(word) * LISTED_RATIO >= form
        if (!listed(stem) || form * FORM_RATIO < count(stem)) return false
        val last = stem.last()
        return when (ending) {
            // Not `fee d`, `wee d`, nor a stem with no other vowel.
            "d" -> last == 'e' && !(stem.length == MIN_STEM && stem[1] == 'e') && stem !in IRREGULAR &&
                stem.dropLast(1).any { it in VOWELS } && hasParticiple(stem, ::listed)
            "ed" -> last != 'e' && !endsConsonantY(stem) && stem !in IRREGULAR && !mustDouble(stem) &&
                count(ending) <= form && !listed(stem + "e") && hasParticiple(stem, ::listed)
            // Not on a plural: `boys es`, `eggs es`.
            "es" -> takesEs(stem) && (last != 's' || stem[stem.length - 2] in "saiou") && !listed(stem + "e")
            else -> false
        }
    }

    /**
     * [stem]'s `-ing` form as English spells it: *loving*, *running*,
     * *beginning*, *dying*. Held to what [takesEnding] asks of an `ed`: the
     * verb's past has to be in the list, spelled the way the form is, unless
     * the verb is irregular.
     *
     * Nor may another word own the form or the typed letters. `hop ing` is as
     * likely *hoping*, so a form that changes the stem gives way where the
     * plain join is a word. `bath ing` is *bathe*'s as much as *bath*'s, and
     * `but ing`, `caste ing` and `tripp ing` would spell forms of *butt*,
     * *cast* and *trip*.
     *
     * Where stress decides whether a longer verb doubles its consonant
     * (*admit*, but *visit*), the list's commoner spelling wins. The rarer
     * one (*begining*) is then the same verb's, so it does not turn the form
     * down unless a verb in `-e` could own it.
     */
    private fun participleOf(stem: String, count: (String) -> Int): String? {
        if (stem.length < MIN_STEM || !lettersOnly(stem)) return null
        val last = stem.last()
        val bare = if (last == 'e') stem.dropLast(1) else stem
        if (bare.none { it in VOWELS }) return null
        val irregular = stem in IRREGULAR
        val plain = stem + "ing"
        val doubled = stem + last + "ing"
        val doubles = mustDouble(stem) || (mayDouble(stem) && count(doubled) > count(plain))
        val form = when {
            doubles -> doubled
            last != 'e' -> plain
            stem.length == MIN_STEM && stem[1] == 'e' && !irregular -> return null
            !dropsE(stem) -> plain
            stem[stem.length - 2] != 'i' -> bare + "ing"
            // die, lie, tie, but not a name like Carrie, whose form is *carry*'s.
            stem.length == MIN_STEM -> stem.substring(0, 1) + "ying"
            else -> return null
        }
        if (!isOwnForm(stem, form, "ing", count)) return null
        val uses = count(form).toLong()
        fun listed(word: String): Boolean = count(word) * LISTED_RATIO >= uses
        val past = when {
            doubles -> stem + last + "ed"
            last == 'e' -> stem + "d"
            endsConsonantY(stem) -> bare.dropLast(1) + "ied"
            else -> stem + "ed"
        }
        if (!irregular && !listed(past)) return null
        val taken = when {
            form != plain && listed(plain) &&
                (!doubles || mustDouble(stem) || listed(stem + "e")) -> true
            doubles -> !irregular && listed(stem + last)
            last != 'e' -> listed(stem + "e") ||
                undoubled(stem)?.let { mustDouble(it) && count(it) > count(stem) } == true
            form == plain || bare.length < MIN_STEM -> false
            else -> !mustDouble(bare) && count(bare) > count(stem)
        }
        return form.takeUnless { taken }
    }

    /**
     * [stem]'s `-ly` form as English spells it: *regularly*, *happily*,
     * *possibly*, *basically*, *truly*.
     *
     * A list does not say which of its words are adjectives, and `ly` ends
     * plenty of words that were never made by adding it: *early*, *apply*,
     * *reply*, *belly*. Those start from a short word or a doubled `l`, so a
     * three-letter stem has to be one of [SHORT_ADJECTIVES], a stem in `-le`
     * or `-ll` one this knows ([ADVERBS], `-able`, `-ible`), and no word with
     * one more `l` may be commoner than the stem (`bel ly`, `shel ly`). A few
     * longer ones are named in [NO_ADVERB]. It also names the words that
     * chat's `ly`, *love you*, comes after (`good night ly`).
     */
    private fun adverbOf(stem: String, count: (String) -> Int): String? {
        if (stem.length < MIN_STEM || !lettersOnly(stem) || stem.none { it in VOWELS }) return null
        if (stem in NO_ADVERB || (stem.length == MIN_STEM && stem !in SHORT_ADJECTIVES)) return null
        val bare = stem.dropLast(1)
        val plain = stem + "ly"
        val known = ADVERBS[stem]
        val form = when {
            known != null -> known
            stem.endsWith("able") || stem.endsWith("ible") -> bare + "y"
            stem.endsWith("ll") || (stem.endsWith("le") && stem[stem.length - 3] !in VOWELS) -> return null
            // *Medically* is *medical*'s. *Public* is the plain one: *publicly*.
            stem.endsWith("ic") ->
                if (count(stem + "al") > count(stem)) return null else commoner(stem + "ally", plain, count)
            // *Happily*, but *shyly*.
            endsConsonantY(stem) -> commoner(bare + "ily", plain, count)
            stem.last() == 'l' && count(stem + "l") > count(stem) -> return null
            else -> plain
        }
        return form.takeIf { isOwnForm(stem, it, "ly", count) }
    }

    /**
     * What [takesEnding]'s doc asks of every list: [form] is in it, at least
     * as common as [ending] on its own, and it and [stem] are near enough in
     * use for neither to be a stray count.
     */
    private fun isOwnForm(stem: String, form: String, ending: String, count: (String) -> Int): Boolean {
        val uses = count(form).toLong()
        return uses > 0 && count(ending) <= uses &&
            count(stem) * LISTED_RATIO >= uses && uses * FORM_RATIO >= count(stem)
    }

    /**
     * Endings no one writes as a word of their own, so that letters already in
     * the text that spell one are the rest of a word (#679). Not `able`,
     * `less`, `like` or `er`, which are words, nor `al`, a name, nor `ive`,
     * which is *I've* to some.
     */
    val WRITTEN_ENDINGS: Set<String> = hashSetOf(
        "s", "d", "ed", "es", "ers", "est", "ing", "ings", "ly", "ful", "ness", "ment", "ments", "ous", "ity",
        "ation", "ations", "ance", "ence",
        // The rest of the list the reporter linked, less the words (#679).
        "ities", "ition", "tion", "tions", "sion", "sions", "ances", "ences", "ancy", "ency", "ism", "isms",
        "ist", "ists", "ian", "ians", "ization", "isation", "ogy", "ize", "izes", "ized", "izing", "ises",
        "ised", "ising", "ify", "ifies", "ified", "ible", "ial", "ical", "ically", "istic", "ious", "ier", "iest",
        "ingly",
    )

    /**
     * Whether a list holds [word], which starts with [stem], often enough
     * beside [stem] for it to be more than a stray count. [count] is as in
     * [takesEnding].
     */
    fun holdsBeside(stem: String, word: String, count: (String) -> Int): Boolean {
        val uses = count(word).toLong()
        return uses > 0 && uses * FORM_RATIO >= count(stem)
    }

    private fun commoner(first: String, second: String, count: (String) -> Int): String =
        if (count(second) > count(first)) second else first

    private fun lettersOnly(lower: String): Boolean {
        for (ch in lower) if (ch !in 'a'..'z') return false
        return true
    }

    /** walks, fixes, tries. */
    private fun isThirdPerson(lower: String, n: Int, known: (String) -> Boolean): Boolean {
        fun fits(stem: String) = stem.length >= MIN_STEM && known(stem) &&
            !hasThirdPerson(stem, known) && (hasPast(stem, known) || hasParticiple(stem, known))
        val s = lower.substring(0, n - 1)
        // Plain `-s` only where English writes it: not `fixs`, not `trys`.
        if (!takesEs(s) && !endsConsonantY(s) && fits(s)) return true
        if (lower[n - 2] != 'e') return false
        val es = lower.substring(0, n - 2)
        if (takesEs(es) && fits(es)) return true
        return lower[n - 3] == 'i' && fits(lower.substring(0, n - 3) + "y")
    }

    /** walked, hoped, stopped, tried. */
    private fun isPast(lower: String, n: Int, known: (String) -> Boolean): Boolean {
        fun fits(stem: String, doubled: Boolean) = stem.length >= MIN_STEM && known(stem) &&
            stem !in IRREGULAR && (doubled || !mustDouble(stem)) &&
            !hasPast(stem, known) && hasParticiple(stem, known)
        val ed = lower.substring(0, n - 2)
        // Plain `-ed` only where English writes it: not `hopeed`, not `tryed`.
        if (ed.last() != 'e' && !endsConsonantY(ed) && fits(ed, doubled = false)) return true
        if (fits(lower.substring(0, n - 1), doubled = false)) return true
        if (undoubled(ed)?.let { fits(it, doubled = true) } == true) return true
        return ed.last() == 'i' && fits(ed.substring(0, ed.length - 1) + "y", doubled = false)
    }

    /** walking, hoping, stopping, trying. */
    private fun isParticiple(lower: String, n: Int, known: (String) -> Boolean): Boolean {
        fun fits(stem: String, doubled: Boolean) = stem.length >= MIN_STEM && known(stem) &&
            (doubled || !mustDouble(stem)) && !hasParticiple(stem, known) && hasPast(stem, known)
        val ing = lower.substring(0, n - 3)
        // A silent e drops before `-ing` (hoping), a doubled one stays
        // (agreeing, seeing): `hopeing` is no spelling of anything.
        if (!dropsE(ing) && fits(ing, doubled = false)) return true
        if (ing.last() !in VOWELS && fits(ing + "e", doubled = false)) return true
        return undoubled(ing)?.let { fits(it, doubled = true) } == true
    }

    private fun hasThirdPerson(stem: String, known: (String) -> Boolean): Boolean =
        known(stem + "s") || known(stem + "es") ||
            (stem.last() == 'y' && known(stem.substring(0, stem.length - 1) + "ies"))

    private fun hasPast(stem: String, known: (String) -> Boolean): Boolean {
        val last = stem.last()
        return known(stem + "ed") ||
            (last == 'e' && known(stem + "d")) ||
            (last == 'y' && known(stem.substring(0, stem.length - 1) + "ied")) ||
            (last !in VOWELS && known(stem + last + "ed"))
    }

    private fun hasParticiple(stem: String, known: (String) -> Boolean): Boolean {
        val last = stem.last()
        return known(stem + "ing") ||
            (last == 'e' && known(stem.substring(0, stem.length - 1) + "ing")) ||
            (last !in VOWELS && known(stem + last + "ing"))
    }

    /**
     * Whether [stem] is one syllable ending consonant-vowel-consonant, the
     * shape that always doubles before an ending: stop, beg, plan. Longer
     * verbs double by stress (admit, but visit), which spelling cannot tell.
     */
    private fun mustDouble(stem: String): Boolean {
        val k = stem.length
        val last = stem[k - 1]
        if (last in VOWELS || last == 'w' || last == 'x') return false
        if (stem[k - 2] !in VOWELS || stem[k - 3] in VOWELS) return false
        for (i in 0 until k - 2) if (stem[i] in VOWELS) return false
        return true
    }

    /**
     * Whether [stem] ends in one vowel and a consonant, so that a verb of more
     * than one syllable may double it, by stress: admit, begin. The `u` of
     * `qu` is no vowel here: quit, equip.
     */
    private fun mayDouble(stem: String): Boolean {
        val k = stem.length
        val last = stem[k - 1]
        if (last in VOWELS || last == 'w' || last == 'x' || stem[k - 2] !in PLAIN_VOWELS) return false
        return stem[k - 3] !in PLAIN_VOWELS || (stem[k - 3] == 'u' && k > MIN_STEM && stem[k - 4] == 'q')
    }

    /** `stopp` → `stop`: the consonant a short verb doubles before an ending. */
    private fun undoubled(stem: String): String? {
        val k = stem.length
        if (k < MIN_STEM + 1) return null
        val last = stem[k - 1]
        return if (last == stem[k - 2] && last !in VOWELS) stem.substring(0, k - 1) else null
    }

    private fun endsConsonantY(stem: String): Boolean =
        stem.length >= 2 && stem.last() == 'y' && stem[stem.length - 2] !in VOWELS

    private fun dropsE(stem: String): Boolean =
        stem.length >= 2 && stem.last() == 'e' && stem[stem.length - 2] !in "eoy"

    /** `-es` goes after a hiss or an o: fixes, watches, echoes. */
    private fun takesEs(stem: String): Boolean {
        if (stem.length < MIN_STEM) return false
        val last = stem.last()
        return last == 's' || last == 'x' || last == 'z' || last == 'o' ||
            stem.endsWith("ch") || stem.endsWith("sh")
    }

    private const val VOWELS = "aeiouy"

    private const val PLAIN_VOWELS = "aeiou"

    /** Adverbs [adverbOf]'s rules do not spell, or will not for any other word that looks the same. */
    private val ADVERBS: Map<String, String> = hashMapOf(
        "true" to "truly", "due" to "duly", "whole" to "wholly", "full" to "fully", "dull" to "dully",
        "gentle" to "gently", "simple" to "simply", "subtle" to "subtly", "humble" to "humbly",
        "noble" to "nobly", "idle" to "idly", "single" to "singly", "double" to "doubly", "ample" to "amply",
    )

    /** The three-letter words [adverbOf] takes; `ear`, `app`, `rep` and `imp` are why it takes no others. */
    private val SHORT_ADJECTIVES: Set<String> = hashSetOf(
        "bad", "mad", "sad", "odd", "new", "low", "hot", "shy", "sly", "dry", "wry", "coy", "fit", "dim", "due",
    )

    /** Words `ly` after a space does not join, and why: see [adverbOf]. */
    private val NO_ADVERB: Set<String> = hashSetOf(
        // *Love you* comes after these.
        "night", "dear", "sweet", "good", "much", "home", "mother", "father", "brother", "sister",
        // *Comply*, and names.
        "comp", "char", "phil", "kimber", "waver",
    )

    /**
     * Irregular verbs of three letters or more, whose `-ed` is a misspelling
     * (`begined`, `thinked`): the list can hold their `-ing` without an `-ed`
     * to go with it, which is exactly the witness a regular verb gives.
     */
    private val IRREGULAR: Set<String> = hashSetOf(
        "arise", "awake", "bear", "beat", "become", "begin", "bend", "bet", "bind", "bite", "bleed",
        "blow", "break", "breed", "bring", "build", "burst", "buy", "cast", "catch", "choose", "cling",
        "come", "cost", "creep", "cut", "deal", "dig", "draw", "drink", "drive", "eat", "fall", "feed",
        "feel", "fight", "find", "flee", "fling", "fly", "forbid", "forget", "forgive", "freeze", "get",
        "give", "grind", "grow", "hang", "have", "hear", "hide", "hit", "hold", "hurt", "keep", "kneel",
        "know", "lay", "lead", "leave", "lend", "let", "lie", "light", "lose", "make", "mean", "meet",
        "mistake", "overcome", "pay", "put", "quit", "read", "ride", "ring", "rise", "run", "say", "see",
        "seek", "sell", "send", "set", "shake", "shed", "shine", "shoot", "shrink", "shut", "sing", "sink",
        "sit", "slay", "sleep", "slide", "sling", "slit", "speak", "speed", "spend", "spin", "spit",
        "split", "spread", "spring", "stand", "steal", "stick", "sting", "stink", "stride", "strike",
        "string", "strive", "swear", "sweep", "swim", "swing", "take", "teach", "tear", "tell", "think",
        "throw", "thrust", "tread", "understand", "undertake", "undo", "upset", "wake", "wear", "weave",
        "weep", "win", "wind", "withdraw", "wring", "write",
    )
}
