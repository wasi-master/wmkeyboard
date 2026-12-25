//! Endings left off before a space and joined back on: `love d` is *loved*,
//! `run ing` *running*, `happy ness` *happiness*, `Frei heit` *Freiheit*. A
//! port of `Inflections.withEnding` and `GermanEndings.kt`.
//!
//! Spelling alone is not enough. `car ed` and `hat es` spell words, but it is
//! *care* and *hate* that take the ending. So the ending has to be one the
//! language writes on that stem, no listed word may own the form instead, and
//! the list has to hold the joined word often enough beside the stem to be
//! more than a stray count.
//!
//! Everywhere here `count` is one list's own counts, 0 for a word it does not
//! hold, and stems and endings are in lower case.

use crate::predict::{drops_e, ends_consonant_y, has_participle, must_double, takes_es, undoubled, vowel, IRREGULAR, MIN_STEM};

type Count<'a> = &'a dyn Fn(&str) -> i32;

/// How many times rarer than the form a word may be in its list and still
/// count: a full list holds nearly any string a few times.
const LISTED_RATIO: i64 = 50;
/// How many times rarer than its stem a form may be and still be one.
const FORM_RATIO: i64 = 1_000;

/// The English endings that make one word out of another. Left out are the
/// ones English also writes as words: `able`, `less`, `or`, `ate`, `ant`,
/// `ice`, `ship`, `hood`, `ward` and `er`.
#[rustfmt::skip]
const DERIVED_ENDINGS: &[&str] = &[
    // Nouns.
    "ness", "ment", "ments", "ity", "ities", "ion", "ions", "ation", "ations", "ition", "tion", "tions",
    "sion", "sions", "ance", "ances", "ence", "ences", "ancy", "ency", "ism", "isms", "ist", "ists", "ian", "ians",
    "ization", "isation", "ogy", "ers", "ery",
    // Verbs.
    "en", "ize", "ise", "izes", "ises", "ized", "ised", "izing", "ising", "ify", "ifies", "ified", "fy",
    // Adjectives.
    "al", "ial", "ible", "ent", "est", "ier", "iest", "ful", "ic", "ical", "ically", "istic", "ive",
    "ous", "ious", "ish", "ings", "ingly",
];

/// Endings no one writes as a word of their own, so that letters already in
/// the text that spell one are the rest of a word. Not `al`, a name, nor
/// `ive`, which is *I've* to some.
#[rustfmt::skip]
const WRITTEN_ENDINGS: &[&str] = &[
    "s", "d", "ed", "es", "ers", "est", "ing", "ings", "ly", "ful", "ness", "ment", "ments", "ous", "ity",
    "ation", "ations", "ance", "ence",
    "ities", "ition", "tion", "tions", "sion", "sions", "ances", "ences", "ancy", "ency", "ism", "isms",
    "ist", "ists", "ian", "ians", "ization", "isation", "ogy", "ize", "izes", "ized", "izing", "ises",
    "ised", "ising", "ify", "ifies", "ified", "ible", "ial", "ical", "ically", "istic", "ious", "ier", "iest",
    "ingly",
];

/// German endings. Left out are the ones German also writes as words (`bar`,
/// `los`, `haft`, `voll`, `reich`, `in` and the like) and the inflections.
#[rustfmt::skip]
const GERMAN_ENDINGS: &[&str] = &[
    "ung", "ungen", "heit", "heiten", "keit", "keiten", "schaft", "schaften",
    "lich", "liche", "lichen", "licher", "liches", "lichem",
    "isch", "ische", "ischen", "ischer", "isches", "ischem",
    "ig", "ige", "igen", "iger", "iges", "igem",
    "chen", "nis", "nisse", "tum", "sam", "ität", "ismus", "isten",
];

/// Adverbs [`adverb_of`]'s rules do not spell, or will not for any other word
/// that looks the same.
#[rustfmt::skip]
const ADVERBS: &[(&str, &str)] = &[
    ("true", "truly"), ("due", "duly"), ("whole", "wholly"), ("full", "fully"), ("dull", "dully"),
    ("gentle", "gently"), ("simple", "simply"), ("subtle", "subtly"), ("humble", "humbly"),
    ("noble", "nobly"), ("idle", "idly"), ("single", "singly"), ("double", "doubly"), ("ample", "amply"),
];

/// The three-letter words [`adverb_of`] takes; `ear`, `app`, `rep` and `imp`
/// are why it takes no others.
const SHORT_ADJECTIVES: &[&str] =
    &["bad", "mad", "sad", "odd", "new", "low", "hot", "shy", "sly", "dry", "wry", "coy", "fit", "dim", "due"];

/// Words `ly` after a space does not join: *love you* comes after the first
/// ones, then *comply* and names.
#[rustfmt::skip]
const NO_ADVERB: &[&str] = &[
    "night", "dear", "sweet", "good", "much", "home", "mother", "father", "brother", "sister",
    "comp", "char", "phil", "kimber", "waver",
];

/// Whether `ending`, on its own after a space, may be one of English's that
/// [`with_ending`] puts on a word.
pub fn joins(ending: &str) -> bool {
    matches!(ending, "d" | "ed" | "es" | "ing" | "ly") || DERIVED_ENDINGS.contains(&ending)
}

/// [`joins`] for German and [`with_german_ending`].
pub fn joins_german(ending: &str) -> bool {
    GERMAN_ENDINGS.contains(&ending)
}

/// Whether English letters already in the text that spell `ending` can only
/// be the rest of a word.
pub fn finishes(ending: &str) -> bool {
    WRITTEN_ENDINGS.contains(&ending)
}

/// `stem` with `ending`, one [`joins`] takes, on it as English spells the two
/// together; none when `ending` is not `stem`'s own.
pub fn with_ending(stem: &str, ending: &str, count: Count) -> Option<String> {
    if stem.len() < MIN_STEM || !stem.bytes().all(|b| b.is_ascii_lowercase()) {
        return None;
    }
    match ending {
        "ing" => participle_of(stem, count),
        "ly" => adverb_of(stem, count),
        "d" | "ed" | "es" => takes_ending(stem, ending, count).then(|| format!("{stem}{ending}")),
        _ => derived_form(stem, ending, count),
    }
}

/// `stem` with a German `ending` on it: the two as they stand and, before a
/// vowel, the stem without the e it ends in (*Bote*, *Botin*). The list says
/// which ending a word takes.
pub fn with_german_ending(stem: &str, ending: &str, count: Count) -> Option<String> {
    if !joins_german(ending) || stem.chars().count() < MIN_STEM || !stem.chars().all(char::is_alphabetic) {
        return None;
    }
    let mut forms = vec![format!("{stem}{ending}")];
    if let Some(bare) = stem.strip_suffix('e').filter(|_| ending.starts_with(['a', 'e', 'i', 'o', 'u', 'ä', 'ö', 'ü'])) {
        forms.push(format!("{bare}{ending}"));
    }
    commonest_own(stem, forms, ending, count)
}

/// Whether a list holds `word`, which starts with `stem`, often enough beside
/// it for it to be more than a stray count.
pub fn holds_beside(stem: &str, word: &str, count: Count) -> bool {
    let uses = i64::from(count(word));
    uses > 0 && uses * FORM_RATIO >= i64::from(count(stem))
}

/// Whether `form` is in the list, at least as common as `ending` on its own,
/// and it and `stem` near enough in use for neither to be a stray count.
fn is_own_form(stem: &str, form: &str, ending: &str, count: Count) -> bool {
    let uses = i64::from(count(form));
    holds_beside(stem, form, count) && i64::from(count(ending)) <= uses && i64::from(count(stem)) * LISTED_RATIO >= uses
}

/// The first of the commonest of `forms` that are `stem`'s own.
fn commonest_own(stem: &str, forms: Vec<String>, ending: &str, count: Count) -> Option<String> {
    forms.into_iter().rev().filter(|form| is_own_form(stem, form, ending, count)).max_by_key(|form| count(form))
}

/// `stem` with one of [`DERIVED_ENDINGS`] on it: as they stand (*government*),
/// the silent e dropped before a vowel (*creation*), a y after a consonant
/// turned to i (*happiness*), or a short word's last consonant doubled
/// (*biggest*).
fn derived_form(stem: &str, ending: &str, count: Count) -> Option<String> {
    let bytes = stem.as_bytes();
    if !bytes.iter().any(|b| vowel(*b)) {
        return None;
    }
    let (bare, last) = (&stem[..stem.len() - 1], bytes[stem.len() - 1]);
    let vowel_first = ending.starts_with(['a', 'e', 'i', 'o', 'u']);
    let mut forms = vec![format!("{stem}{ending}")];
    if vowel_first && last == b'e' {
        forms.push(format!("{bare}{ending}"));
    }
    if ends_consonant_y(stem) && !ending.starts_with('i') {
        forms.push(format!("{bare}i{ending}"));
    }
    if vowel_first && must_double(stem) {
        forms.push(format!("{stem}{}{ending}", last as char));
    }
    commonest_own(stem, forms, ending, count)
}

/// Whether `ending`, a `d`, `ed` or `es`, is `stem`'s own: `love d`, `walk
/// ed`, `box es`. A past needs the verb's `-ing` form in the list too, which
/// irregular verbs have without an `-ed`. `ed` is also a name, so it joins
/// only into a word at least as common.
fn takes_ending(stem: &str, ending: &str, count: Count) -> bool {
    let form = i64::from(count(&format!("{stem}{ending}")));
    let listed = |word: &str| i64::from(count(word)) * LISTED_RATIO >= form;
    if form <= 0 || !listed(stem) || form * FORM_RATIO < i64::from(count(stem)) {
        return false;
    }
    let bytes = stem.as_bytes();
    let (last, before) = (bytes[stem.len() - 1], bytes[stem.len() - 2]);
    match ending {
        // Not `fee d`, `wee d`, nor a stem with no other vowel.
        "d" => {
            last == b'e'
                && !(stem.len() == MIN_STEM && before == b'e')
                && !IRREGULAR.contains(&stem)
                && bytes[..stem.len() - 1].iter().any(|b| vowel(*b))
                && has_participle(stem, &listed)
        }
        "ed" => {
            last != b'e'
                && !ends_consonant_y(stem)
                && !IRREGULAR.contains(&stem)
                && !must_double(stem)
                && i64::from(count(ending)) <= form
                && !listed(&format!("{stem}e"))
                && has_participle(stem, &listed)
        }
        // Not on a plural: `boys es`, `eggs es`.
        _ => takes_es(stem) && (last != b's' || b"saiou".contains(&before)) && !listed(&format!("{stem}e")),
    }
}

/// `stem`'s `-ing` form as English spells it: *loving*, *running*, *dying*.
/// The verb's past has to be in the list, unless the verb is irregular, and no
/// other word may own the form or the typed letters: `hop ing` is as likely
/// *hoping*, and `bath ing` is *bathe*'s as much as *bath*'s. Where stress
/// decides whether a longer verb doubles its consonant (*admit*, but
/// *visit*), the list's commoner spelling wins.
fn participle_of(stem: &str, count: Count) -> Option<String> {
    let bytes = stem.as_bytes();
    let last = bytes[stem.len() - 1];
    let bare = stem.strip_suffix('e').unwrap_or(stem);
    if !bare.bytes().any(vowel) {
        return None;
    }
    let irregular = IRREGULAR.contains(&stem);
    let plain = format!("{stem}ing");
    let twice = format!("{stem}{}", last as char);
    let doubled = format!("{twice}ing");
    let doubles = must_double(stem) || (may_double(stem) && count(&doubled) > count(&plain));
    let form = if doubles {
        doubled
    } else if last != b'e' {
        plain.clone()
    } else if stem.len() == MIN_STEM && bytes[1] == b'e' && !irregular {
        return None;
    } else if !drops_e(stem) {
        plain.clone()
    } else if bytes[stem.len() - 2] != b'i' {
        format!("{bare}ing")
    } else if stem.len() == MIN_STEM {
        // die, lie, tie, but not a name like Carrie, whose form is *carry*'s.
        format!("{}ying", &stem[..1])
    } else {
        return None;
    };
    if !is_own_form(stem, &form, "ing", count) {
        return None;
    }
    let uses = i64::from(count(&form));
    let listed = |word: &str| i64::from(count(word)) * LISTED_RATIO >= uses;
    let past = if doubles {
        format!("{twice}ed")
    } else if last == b'e' {
        format!("{stem}d")
    } else if ends_consonant_y(stem) {
        format!("{}ied", &stem[..stem.len() - 1])
    } else {
        format!("{stem}ed")
    };
    if !irregular && !listed(&past) {
        return None;
    }
    let with_e = || listed(&format!("{stem}e"));
    let taken = if form != plain && listed(&plain) && (!doubles || must_double(stem) || with_e()) {
        true
    } else if doubles {
        !irregular && listed(&twice)
    } else if last != b'e' {
        with_e() || undoubled(stem).is_some_and(|s| must_double(s) && count(s) > count(stem))
    } else if form == plain || bare.len() < MIN_STEM {
        false
    } else {
        !must_double(bare) && count(bare) > count(stem)
    };
    (!taken).then_some(form)
}

/// `stem`'s `-ly` form as English spells it: *regularly*, *happily*,
/// *possibly*, *basically*, *truly*. A list does not say which of its words
/// are adjectives, and `ly` ends plenty of words never made by adding it
/// (*early*, *apply*, *belly*), so short words and doubled l's are held to
/// the tables above.
fn adverb_of(stem: &str, count: Count) -> Option<String> {
    let bytes = stem.as_bytes();
    if !bytes.iter().any(|b| vowel(*b))
        || NO_ADVERB.contains(&stem)
        || (stem.len() == MIN_STEM && !SHORT_ADJECTIVES.contains(&stem))
    {
        return None;
    }
    let bare = &stem[..stem.len() - 1];
    let plain = format!("{stem}ly");
    let commoner = |first: String, second: String| if count(&second) > count(&first) { second } else { first };
    let form = if let Some((_, known)) = ADVERBS.iter().find(|(word, _)| *word == stem) {
        known.to_string()
    } else if stem.ends_with("able") || stem.ends_with("ible") {
        format!("{bare}y")
    } else if stem.ends_with("ll") || (stem.ends_with("le") && !vowel(bytes[stem.len() - 3])) {
        return None;
    } else if stem.ends_with("ic") {
        // *Medically* is *medical*'s. *Public* is the plain one: *publicly*.
        if count(&format!("{stem}al")) > count(stem) {
            return None;
        }
        commoner(format!("{stem}ally"), plain)
    } else if ends_consonant_y(stem) {
        // *Happily*, but *shyly*.
        commoner(format!("{bare}ily"), plain)
    } else if stem.ends_with('l') && count(&format!("{stem}l")) > count(stem) {
        return None;
    } else {
        plain
    };
    is_own_form(stem, &form, "ly", count).then_some(form)
}

/// Whether `stem` ends in one vowel and a consonant, so that a verb of more
/// than one syllable may double it, by stress: admit, begin. The u of `qu` is
/// no vowel here: quit, equip.
fn may_double(stem: &str) -> bool {
    let s = stem.as_bytes();
    let k = s.len();
    let plain = |b: u8| b"aeiou".contains(&b);
    let last = s[k - 1];
    if vowel(last) || last == b'w' || last == b'x' || !plain(s[k - 2]) {
        return false;
    }
    !plain(s[k - 3]) || (s[k - 3] == b'u' && k > MIN_STEM && s[k - 4] == b'q')
}

#[cfg(test)]
mod tests {
    use super::*;

    fn count_in<'a>(words: &'a [(&'a str, i32)]) -> impl Fn(&str) -> i32 + 'a {
        |word| words.iter().find(|(w, _)| *w == word).map_or(0, |(_, n)| *n)
    }

    #[test]
    fn the_ending_goes_on_as_english_spells_the_two() {
        let words = [
            ("happy", 3_000), ("happiness", 900), ("govern", 400), ("government", 2_500), ("create", 1_500),
            ("creation", 700), ("fame", 500), ("famous", 1_200), ("beauty", 900), ("beautiful", 2_000), ("big", 4_000),
            ("biggest", 800), ("soft", 900), ("soften", 100), ("real", 3_000), ("realize", 700), ("hope", 2_000),
            ("hopeful", 300), ("hop", 200), ("friend", 3_000),
        ];
        let count = count_in(&words);
        for (stem, ending, form) in [
            ("happy", "ness", "happiness"), ("govern", "ment", "government"), ("create", "ion", "creation"),
            ("fame", "ous", "famous"), ("beauty", "ful", "beautiful"), ("big", "est", "biggest"),
            ("soft", "en", "soften"), ("real", "ize", "realize"), ("hope", "ful", "hopeful"),
        ] {
            assert_eq!(Some(form), with_ending(stem, ending, &count).as_deref(), "{stem} {ending}");
        }
        assert_eq!(None, with_ending("hop", "ful", &count));
        assert_eq!(None, with_ending("friend", "ness", &count));
        for word in ["able", "less", "or", "ate", "ant", "ice", "ship", "hood", "er"] {
            assert!(!joins(word), "{word}");
        }
    }

    #[test]
    fn german_endings_join_onto_the_word_as_they_stand() {
        let words = [
            ("frei", 3_000), ("freiheit", 1_200), ("zeit", 5_000), ("zeitung", 1_500), ("freund", 2_000),
            ("freundlich", 800), ("möglich", 3_000), ("möglichkeit", 1_400), ("haus", 4_000), ("hausbar", 5),
        ];
        let count = count_in(&words);
        for (stem, ending, form) in [
            ("frei", "heit", "freiheit"), ("zeit", "ung", "zeitung"), ("freund", "lich", "freundlich"),
            ("möglich", "keit", "möglichkeit"),
        ] {
            assert_eq!(Some(form), with_german_ending(stem, ending, &count).as_deref(), "{stem} {ending}");
        }
        for (stem, ending) in [("haus", "bar"), ("haus", "ung"), ("", "ung"), ("日本", "ung")] {
            assert_eq!(None, with_german_ending(stem, ending, &count), "{stem} {ending}");
        }
    }

    #[test]
    fn odd_stems_take_no_ending() {
        let any = |_: &str| 50;
        for stem in ["", "a", "é", "été", "日本語", "bcd", "sss", "eee"] {
            for ending in ["d", "ed", "es", "ing", "ly", "ness", "ion", "xyz"] {
                let _ = with_ending(stem, ending, &any);
            }
            let _ = with_german_ending(stem, "ung", &any);
        }
        assert_eq!(None, with_ending("été", "ing", &any));
    }
}
