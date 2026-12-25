//! Bengali endings joined onto a known stem: the Kotlin `BengaliSuffixes`.
//! Bengali piles classifiers and case endings onto a noun (ছেলে "boy", ছেলেগুলো
//! "the boys", ছেলেদের "of the boys") and a word list holds the stems and only
//! some of the rest. So a romanized spelling that is a known stem and one of
//! these endings takes the stem's best reading with the ending's own put back
//! on, and `chelegulo` reaches ছেলেগুলো though no list has it.

use std::collections::HashMap;

/// The longest first, so গুলোর is not taken for a গুলো. Avro and Borno spell
/// all of them alike.
const ENDINGS: [&str; 9] = ["guloke", "gulor", "gulo", "gula", "guli", "derke", "der", "khana", "khani"];
/// Shorter than this before an ending is a particle or a typo, not a stem.
const MIN_STEM: usize = 3;
/// How many of desktop Avro's endings one spelling may add to the strip.
const TABLE_JOINS: usize = 2;

/// The joined readings of `roman`, best first. `stem_reading` is a stem's best
/// Bengali reading, or None when it is no word, which keeps an ending off
/// nonsense; `transliterate` reads the ending.
pub fn join(
    roman: &str,
    stem_reading: impl Fn(&str) -> Option<String>,
    transliterate: impl Fn(&str) -> String,
) -> Vec<String> {
    let mut out = Vec::new();
    for ending in ENDINGS {
        let Some(stem) = roman.strip_suffix(ending).filter(|stem| stem.chars().count() >= MIN_STEM) else {
            continue;
        };
        if let Some(reading) = stem_reading(stem).filter(|reading| !reading.is_empty()) {
            push_new(&mut out, reading + &transliterate(ending));
        }
    }
    out
}

/// The readings of `roman` as a known stem and one of desktop Avro's endings
/// (`table`, ibus-avro's `suffix.json`), the longest ending first and two at
/// most. The ending's Bengali is put on as Avro joins it ([`glue`]), so one
/// that begins with a vowel works too: `rajshahite` is রাজশাহীতে where the
/// letters alone read রাজশাহিতে. One equal to `literal` adds nothing.
pub fn join_table(
    roman: &str,
    table: &HashMap<String, String>,
    stem_reading: impl Fn(&str) -> Option<String>,
    literal: &str,
) -> Vec<String> {
    let mut out = Vec::new();
    if table.is_empty() {
        return out;
    }
    for (at, _) in roman.char_indices().skip(MIN_STEM) {
        let Some(ending) = table.get(&roman[at..].to_lowercase()) else { continue };
        let Some(reading) = stem_reading(&roman[..at]).filter(|reading| !reading.is_empty()) else { continue };
        let joined = glue(&reading, ending);
        if joined != literal {
            push_new(&mut out, joined);
        }
        if out.len() >= TABLE_JOINS {
            break;
        }
    }
    out
}

fn push_new(out: &mut Vec<String>, word: String) {
    if !out.contains(&word) {
        out.push(word);
    }
}

/// `stem` with `ending` after it, as desktop Avro joins them: a য় between a
/// vowel and a vowel sign (মা, মায়ের), ৎ opened up to ত (হঠাৎ, হঠাতই) and ং to ঙ
/// (রং, রঙের).
pub fn glue(stem: &str, ending: &str) -> String {
    let (Some(last), Some(first)) = (stem.chars().next_back(), ending.chars().next()) else {
        return format!("{stem}{ending}");
    };
    let body = &stem[..stem.len() - last.len_utf8()];
    match last {
        _ if is_vowel(last) && is_vowel_sign(first) => format!("{stem}\u{9df}{ending}"),
        'ৎ' => format!("{body}ত{ending}"),
        'ং' => format!("{body}ঙ{ending}"),
        _ => format!("{stem}{ending}"),
    }
}

fn is_vowel_sign(c: char) -> bool {
    matches!(c, '\u{9be}'..='\u{9c4}' | '\u{9c7}' | '\u{9c8}' | '\u{9cb}' | '\u{9cc}')
}

fn is_vowel(c: char) -> bool {
    is_vowel_sign(c) || "অআইঈউঊঋঌএঐওঔৡ".contains(c)
}

#[cfg(test)]
mod tests {
    use super::*;

    fn table(rows: &[(&str, &str)]) -> HashMap<String, String> {
        rows.iter().map(|(a, b)| (a.to_string(), b.to_string())).collect()
    }

    fn joined(roman: &str) -> Vec<String> {
        let stems = table(&[("chele", "ছেলে"), ("bondhu", "বন্ধু"), ("boi", "বই")]);
        let endings = table(&[
            ("gulo", "গুলো"), ("gulor", "গুলোর"), ("gula", "গুলা"), ("guli", "গুলি"), ("der", "দের"), ("derke", "দেরকে"), ("khana", "খানা"),
        ]);
        join(roman, |stem| stems.get(stem).cloned(), |ending| endings.get(ending).cloned().unwrap_or(ending.into()))
    }

    #[test]
    fn a_known_stem_takes_its_ending() {
        for (roman, word) in [
            ("chelegulo", "ছেলেগুলো"), ("bondhuder", "বন্ধুদের"), ("boikhana", "বইখানা"),
            // The longer ending wins.
            ("chelegulor", "ছেলেগুলোর"), ("bondhuderke", "বন্ধুদেরকে"),
        ] {
            assert_eq!(vec![word], joined(roman));
        }
        for roman in ["xyzgulo", "chele", "bondhu", "gulo", "der", "", "é"] {
            assert!(joined(roman).is_empty(), "{roman}");
        }
    }

    #[test]
    fn avros_table_joins_with_avros_seams() {
        let endings = table(&[
            ("e", "\u{9c7}"), ("er", "\u{9c7}\u{9b0}"), ("r", "\u{9b0}"), ("i", "\u{987}"), ("te", "\u{9a4}\u{9c7}"), ("ra", "\u{9b0}\u{9be}"),
        ]);
        let stems = table(&[("rajshahi", "রাজশাহী"), ("baba", "বাবা"), ("hothat", "হঠাৎ"), ("rong", "রং"), ("chele", "ছেলে")]);
        let join = |roman: &str, literal: &str| join_table(roman, &endings, |stem| stems.get(stem).cloned(), literal);
        for (roman, word) in [
            ("rajshahite", "রাজশাহীতে"), ("babaer", "বাবা\u{9df}\u{9c7}\u{9b0}"), ("hothati", "হঠাতই"), ("ronger", "রঙের"), ("chelera", "ছেলেরা"),
        ] {
            assert_eq!(vec![word], join(roman, ""));
        }
        assert!(join("chelera", "ছেলেরা").is_empty() && join("xyzer", "").is_empty() && join("éééé", "").is_empty());
        assert!(join_table("babaer", &HashMap::new(), |stem| stems.get(stem).cloned(), "").is_empty());
        assert_eq!(("মা", "ই"), (glue("মা", "").as_str(), glue("", "ই").as_str()));
    }
}
