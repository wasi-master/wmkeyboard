//! Greeklish: Greek typed in Latin letters. A port of `GreekPhonetic.kt`.
//!
//! The rules alone cannot choose between the five spellings of the sound i or
//! the two of o, and do not know where the accent goes, so
//! [`GreekPhoneticIndex`] over the word list is what finds καλημέρα for
//! "kalimera". [`transliterate`] is for a word the list does not have.

use std::collections::HashMap;

use icu_normalizer::DecomposingNormalizerBorrowed;
use icu_properties::props::GeneralCategory;
use icu_properties::CodePointMapData;

use crate::phonetic_index::{bounded_entries, PhoneticIndex, SortedWords, WordList, PHONETIC_INDEX_BUDGET};

/// Two Latin letters the rules read as one sound.
fn digraph(s: &str) -> Option<&'static str> {
    Some(match s {
        "th" => "θ",
        "ch" => "χ",
        "ps" => "ψ",
        "ks" => "ξ",
        "ou" => "ου",
        "ai" => "αι",
        "ei" => "ει",
        "oi" => "οι",
        "au" | "ay" => "αυ",
        "eu" | "ey" => "ευ",
        "mp" => "μπ",
        "nt" => "ντ",
        "gk" => "γκ",
        "gg" => "γγ",
        _ => return None,
    })
}

/// One Latin letter, or the digit that looks like the Greek one.
fn letter(s: char) -> Option<&'static str> {
    Some(match s {
        'a' => "α",
        'b' => "μπ",
        'c' | 's' => "σ",
        'd' => "δ",
        'e' => "ε",
        'f' => "φ",
        'g' => "γ",
        'h' => "η",
        'i' => "ι",
        'j' | '3' => "ξ",
        'k' => "κ",
        'l' => "λ",
        'm' => "μ",
        'n' => "ν",
        'o' => "ο",
        'p' => "π",
        'q' => ";",
        'r' => "ρ",
        't' => "τ",
        'u' | 'y' => "υ",
        'v' => "β",
        'w' => "ω",
        'x' => "χ",
        'z' => "ζ",
        '8' => "θ",
        _ => return None,
    })
}

/// Transliterates Greeklish, one word or free text. A number typed alone
/// stays a number.
pub fn transliterate(input: &str) -> String {
    let mut out = String::with_capacity(input.len() * 2);
    let mut rest = input;
    while let Some(c) = rest.chars().next() {
        let end = rest.find(|c: char| !c.is_alphanumeric()).unwrap_or(rest.len());
        if end == 0 {
            out.push(c);
            rest = &rest[c.len_utf8()..];
            continue;
        }
        let word = &rest[..end];
        if word.chars().all(char::is_numeric) {
            out.push_str(word);
        } else {
            transliterate_word(word, &mut out);
        }
        rest = &rest[end..];
    }
    out
}

/// The two letters of `lower` at `i` as `pairs` reads them. "nth" is ν then
/// θ, not ντ then η.
fn pair_at(lower: &[char], i: usize, pairs: fn(&str) -> Option<&'static str>) -> Option<&'static str> {
    if i + 2 > lower.len() || lower[i..].starts_with(&['n', 't', 'h']) {
        return None;
    }
    pairs(&lower[i..i + 2].iter().collect::<String>())
}

fn transliterate_word(word: &str, out: &mut String) {
    let typed: Vec<char> = word.chars().collect();
    let lower: Vec<char> = typed.iter().map(|c| c.to_lowercase().next().unwrap_or(*c)).collect();
    let mut i = 0;
    while i < lower.len() {
        let pair = pair_at(&lower, i, digraph);
        let own = lower[i].to_string();
        let piece = pair.or_else(|| letter(lower[i])).unwrap_or(&own);
        let mut chars = piece.chars();
        match chars.next() {
            Some(first) if typed[i].is_uppercase() => out.extend(first.to_uppercase()),
            Some(first) => out.push(first),
            None => {}
        }
        out.push_str(chars.as_str());
        i += if pair.is_some() { 2 } else { 1 };
    }
    // A word ends in the other sigma.
    if out.ends_with('σ') {
        out.pop();
        out.push('ς');
    }
}

/// One Greek word as it would be spelt in Latin letters: what a swipe or a
/// search reads it as.
pub fn romanize(word: &str) -> String {
    key_of_greek(word).replace('8', "th").replace('3', "ks")
}

/// A letter or sign of a Greek word.
pub fn is_greek(c: char) -> bool {
    matches!(c, '\u{370}'..='\u{3FF}' | '\u{1F00}'..='\u{1FFE}')
}

/// Accents off and σ for ς, the form the fold reads.
fn plain(word: &str) -> String {
    let categories = CodePointMapData::<GeneralCategory>::new();
    DecomposingNormalizerBorrowed::new_nfd()
        .normalize(&word.to_lowercase())
        .chars()
        .filter(|&c| categories.get(c) != GeneralCategory::NonspacingMark)
        .map(|c| if c == 'ς' { 'σ' } else { c })
        .collect()
}

/// The sound of two Greek letters read together.
fn greek_pair(s: &str) -> Option<&'static str> {
    Some(match s {
        "ου" => "u",
        "αι" => "e",
        "ει" | "οι" | "υι" => "i",
        "αυ" => "av",
        "ευ" => "ev",
        "ηυ" => "iv",
        "μπ" => "b",
        "ντ" => "d",
        "γκ" | "γγ" => "g",
        _ => return None,
    })
}

/// The sound of a Greek letter: ι η υ are all `i`.
fn greek_letter(s: char) -> Option<&'static str> {
    Some(match s {
        'α' => "a",
        'β' => "v",
        'γ' => "g",
        'δ' => "d",
        'ε' => "e",
        'ζ' => "z",
        'η' | 'ι' | 'υ' => "i",
        'θ' => "8",
        'κ' => "k",
        'λ' => "l",
        'μ' => "m",
        'ν' => "n",
        'ξ' => "3",
        'ο' | 'ω' => "o",
        'π' => "p",
        'ρ' => "r",
        'σ' => "s",
        'τ' => "t",
        'φ' => "f",
        'χ' => "x",
        'ψ' => "ps",
        _ => return None,
    })
}

/// The sound of two Greeklish letters read together.
fn latin_pair(s: &str) -> Option<&'static str> {
    Some(match s {
        "th" => "8",
        "ch" => "x",
        "ks" => "3",
        "ou" => "u",
        "ai" => "e",
        "ei" | "oi" | "ui" | "yi" => "i",
        "au" | "ay" => "av",
        "eu" | "ey" => "ev",
        "mp" => "b",
        "nt" => "d",
        "gk" | "gg" | "ng" => "g",
        _ => return None,
    })
}

/// The sound of a Greeklish letter that is not its own name.
fn latin_letter(s: char) -> Option<&'static str> {
    Some(match s {
        'h' | 'y' | 'u' => "i",
        'w' => "o",
        'c' => "s",
        'j' => "3",
        '9' => "8",
        'q' => "k",
        _ => return None,
    })
}

/// The key a Greek word and a Greeklish spelling of it share: how the word
/// sounds, one letter per sound, so καλημέρα, kalhmera and kalimera are all
/// the same key.
pub fn key_of_greek(word: &str) -> String {
    settle(&read(&plain(word), greek_pair, greek_letter))
}

/// The keys of a Greeklish spelling, the likeliest first: `h` is χ as well as
/// η, `x` is ξ as well as χ.
pub fn keys_of_latin(input: &str) -> Vec<String> {
    let lower = input.to_lowercase();
    let mut keys = vec![settle(&read(&lower, latin_pair, latin_letter))];
    let mut also = |key: String| {
        if !keys.contains(&key) {
            keys.push(key);
        }
    };
    if lower.contains('h') {
        also(settle(&read(&lower, latin_pair, |c| if c == 'h' { Some("x") } else { latin_letter(c) })));
    }
    if lower.contains('x') {
        also(settle(&read(&lower, latin_pair, |c| if c == 'x' { Some("3") } else { latin_letter(c) })));
    }
    keys
}

fn read(
    text: &str,
    pairs: fn(&str) -> Option<&'static str>,
    letter: fn(char) -> Option<&'static str>,
) -> String {
    let text: Vec<char> = text.chars().collect();
    let mut out = String::with_capacity(text.len());
    let mut i = 0;
    while i < text.len() {
        if let Some(sound) = pair_at(&text, i, pairs) {
            out.push_str(sound);
            i += 2;
            continue;
        }
        match letter(text[i]) {
            Some(sound) => out.push_str(sound),
            None => out.push(text[i]),
        }
        i += 1;
    }
    out
}

/// What is the same to the ear either way: a doubled letter, and ev against
/// ef before anything.
fn settle(key: &str) -> String {
    let mut out = String::with_capacity(key.len());
    for c in key.chars() {
        if !out.ends_with(c) {
            out.push(c);
        }
    }
    out.replace("ev", "ef").replace("av", "af")
}

/// Dictionary words a Greeklish spelling can stand for, commonest first.
pub struct GreekPhoneticIndex {
    words: WordList,
    by_key: HashMap<String, Vec<u32>>,
}

impl GreekPhoneticIndex {
    pub fn new(entries: Vec<(String, i32)>) -> GreekPhoneticIndex {
        // A word that leaves anything but plain letters in its key is not
        // plain Greek.
        let filed = |word: &str| {
            let key = key_of_greek(word);
            (!key.is_empty() && key.is_ascii()).then_some(key)
        };
        let mut kept = bounded_entries(entries, PHONETIC_INDEX_BUDGET);
        kept.retain(|(word, _)| filed(word).is_some());
        let words = WordList::new(kept);
        let mut by_key: HashMap<String, Vec<u32>> = HashMap::new();
        for i in 0..words.size() {
            if let Some(key) = filed(&words.word(i)) {
                by_key.entry(key).or_default().push(i as u32);
            }
        }
        for rows in by_key.values_mut() {
            rows.sort_by_key(|&i| words.rank(i as usize));
        }
        GreekPhoneticIndex { words, by_key }
    }
}

impl PhoneticIndex for GreekPhoneticIndex {
    fn sorted_words(&self) -> Option<&dyn SortedWords> {
        (!self.is_empty()).then_some(&self.words as &dyn SortedWords)
    }

    /// The words of every reading of `input`, a word of each in turn.
    fn lookup(&self, input: &str) -> Vec<String> {
        let rows: Vec<&Vec<u32>> = keys_of_latin(input)
            .iter()
            .filter_map(|key| self.by_key.get(key))
            .collect();
        let longest = rows.iter().map(|r| r.len()).max().unwrap_or(0);
        let mut seen: Vec<u32> = Vec::new();
        for rank in 0..longest {
            for list in &rows {
                if let Some(&i) = list.get(rank) {
                    if !seen.contains(&i) {
                        seen.push(i);
                    }
                }
            }
        }
        seen.into_iter().map(|i| self.words.word(i as usize)).collect()
    }

    fn frequency_of(&self, word: &str) -> i32 {
        self.words.frequency_of(word)
    }

    fn max_frequency(&self) -> i32 {
        self.words.max_frequency()
    }

    fn is_empty(&self) -> bool {
        self.words.size() == 0
    }
}

#[cfg(test)]
mod tests {
    //! Mirrors the Greek half of `GreekWylieTest.kt`.

    use super::*;

    fn index(words: &[(&str, i32)]) -> GreekPhoneticIndex {
        GreekPhoneticIndex::new(words.iter().map(|&(w, f)| (w.to_string(), f)).collect())
    }

    #[test]
    fn the_rules_read_digraphs_the_closing_sigma_and_capitals() {
        assert_eq!("καλημερα", transliterate("kalhmera"));
        assert_eq!("θελω", transliterate("8elw"));
        assert_eq!("Φιλος", transliterate("Filos"));
        assert_eq!("ανθρωπος", transliterate("anthrwpos"));
        assert_eq!("123", transliterate("123"));
        assert_eq!("καλος, 8 φιλος!", transliterate("kalos, 8 filos!"));
        assert_eq!("", transliterate(""));
    }

    #[test]
    fn every_spelling_of_a_sound_finds_the_word_commonest_first() {
        let index = index(&[
            ("καλημέρα", 900),
            ("θέλω", 800),
            ("ξέρω", 700),
            ("όχι", 600),
            ("αυτό", 500),
            ("μπράβο", 400),
            ("ευχαριστώ", 300),
            ("ώρα", 200),
            ("όρα", 100),
        ]);
        for (word, typed) in [
            ("καλημέρα", &["kalimera", "kalhmera", "kalymera"][..]),
            ("θέλω", &["thelw", "8elw", "thelo"]),
            ("ξέρω", &["kserw", "3erw", "xerw"]),
            ("όχι", &["oxi", "ohi", "ochi"]),
            ("αυτό", &["auto", "afto"]),
            ("μπράβο", &["mpravo", "bravo"]),
            ("ευχαριστώ", &["efxaristw", "eyxaristw", "euxaristo"]),
        ] {
            for t in typed {
                assert_eq!(Some(word), index.lookup(t).first().map(String::as_str), "{t}");
            }
        }
        assert_eq!(vec!["ώρα", "όρα"], index.lookup("wra"));
        assert!(index.lookup("zzz").is_empty());
        assert_eq!(vec!["καλημέρα"], index.completions("καλ", 3));
        assert_eq!((800, 900), (index.frequency_of("θέλω"), index.max_frequency()));
    }

    #[test]
    fn a_word_with_a_letter_outside_plain_greek_does_not_break_the_index() {
        let index = index(&[("θάʹνε", 5), ("θέλω", 3)]);
        assert!(!index.is_empty());
        assert_eq!("θέλω", index.lookup("thelw")[0]);
    }

    #[test]
    fn a_greek_word_reads_back_as_plain_greeklish() {
        assert_eq!("thelo", romanize("θέλω"));
        assert_eq!("ksero", romanize("ξέρω"));
        assert!(is_greek('ώ') && !is_greek('w'));
    }
}
