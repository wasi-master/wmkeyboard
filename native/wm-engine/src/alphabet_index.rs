//! Dictionary words for the alphabet languages typed in Latin letters:
//! Yiddish, Mongolian, Santali in Ol Chiki and Manipuri in Meetei Mayek. A
//! port of `AlphabetPhoneticIndex.kt`.
//!
//! The typed spelling goes through the language's own rules first
//! ([`minor_phonetic`]), so a key is always read off that language's letters
//! and the tables here are the one place that says what a letter means.

use std::collections::HashMap;

use crate::minor_phonetic;
use crate::phonetic_index::{bounded_entries, PhoneticIndex, SortedWords, WordList, PHONETIC_INDEX_BUDGET};
use crate::word_key;

/// A language's letters with their sounds, and the signs that say nothing.
struct Alphabet {
    pieces: &'static [(&'static str, &'static str)],
    dropped: fn(char) -> bool,
}

impl Alphabet {
    /// The longest piece at the start of `text`: its length in characters
    /// and its sound.
    fn piece(&self, text: &[char]) -> Option<(usize, &'static str)> {
        self.pieces
            .iter()
            .filter_map(|&(letters, sound)| {
                let mut n = 0;
                for c in letters.chars() {
                    if text.get(n) != Some(&c) {
                        return None;
                    }
                    n += 1;
                }
                Some((n, sound))
            })
            .max_by_key(|&(n, _)| n)
    }
}

/// What a pointed list writes as one sound comes before the bare letters.
#[rustfmt::skip]
const YIDDISH: &[(&str, &str)] = &[
    ("ײַ", "ey"), ("ײ", "ey"), ("יי", "ey"), ("ױ", "oy"), ("וי", "oy"), ("װ", "v"), ("וו", "v"),
    ("פֿ", "f"), ("ף", "f"), ("בֿ", "v"), ("כּ", "k"), ("תּ", "t"), ("שׂ", "s"), ("א", "a"),
    ("ב", "b"), ("ג", "g"), ("ד", "d"), ("ה", "h"), ("ו", "u"), ("ז", "z"), ("ח", "kh"),
    ("ט", "t"), ("י", "i"), ("כ", "kh"), ("ך", "kh"), ("ל", "l"), ("מ", "m"), ("ם", "m"),
    ("נ", "n"), ("ן", "n"), ("ס", "s"), ("ע", "e"), ("פ", "p"), ("צ", "ts"), ("ץ", "ts"),
    ("ק", "k"), ("ר", "r"), ("ש", "sh"), ("ת", "t"),
];

#[rustfmt::skip]
const MONGOLIAN: &[(&str, &str)] = &[
    ("а", "a"), ("б", "b"), ("в", "v"), ("г", "g"), ("д", "d"), ("е", "e"), ("ё", "yo"),
    ("ж", "j"), ("з", "z"), ("и", "i"), ("й", "i"), ("к", "k"), ("л", "l"), ("м", "m"),
    ("н", "n"), ("о", "o"), ("ө", "o"), ("п", "p"), ("р", "r"), ("с", "s"), ("т", "t"),
    ("у", "u"), ("ү", "u"), ("ф", "f"), ("х", "kh"), ("ц", "ts"), ("ч", "ch"), ("ш", "sh"),
    ("щ", "sh"), ("ы", "i"), ("э", "e"), ("ю", "yu"), ("я", "ya"),
];

#[rustfmt::skip]
const OL_CHIKI: &[(&str, &str)] = &[
    ("ᱚ", "o"), ("ᱛ", "t"), ("ᱜ", "g"), ("ᱝ", "ng"), ("ᱞ", "l"), ("ᱟ", "a"), ("ᱠ", "k"),
    ("ᱡ", "j"), ("ᱢ", "m"), ("ᱣ", "w"), ("ᱤ", "i"), ("ᱥ", "s"), ("ᱦ", "h"), ("ᱧ", "ny"),
    ("ᱨ", "r"), ("ᱩ", "u"), ("ᱪ", "c"), ("ᱫ", "d"), ("ᱬ", "n"), ("ᱭ", "y"), ("ᱮ", "e"),
    ("ᱯ", "p"), ("ᱰ", "d"), ("ᱱ", "n"), ("ᱲ", "r"), ("ᱳ", "o"), ("ᱴ", "t"), ("ᱵ", "b"),
    ("ᱶ", "v"), ("ᱷ", "h"),
];

/// A vowel opening a syllable is ꯑ with the vowel's sign on it; the letters
/// from ꯛ on are the ones that close a syllable.
#[rustfmt::skip]
const MEETEI: &[(&str, &str)] = &[
    ("ꯑꯣ", "o"), ("ꯑꯥ", "a"), ("ꯑꯦ", "e"), ("ꯑꯧ", "ou"), ("ꯑꯩ", "ei"), ("ꯀ", "k"), ("ꯁ", "s"),
    ("ꯂ", "l"), ("ꯃ", "m"), ("ꯄ", "p"), ("ꯅ", "n"), ("ꯆ", "c"), ("ꯇ", "t"), ("ꯈ", "k"),
    ("ꯉ", "ng"), ("ꯊ", "t"), ("ꯋ", "w"), ("ꯌ", "y"), ("ꯍ", "h"), ("ꯎ", "u"), ("ꯏ", "i"),
    ("ꯐ", "p"), ("ꯑ", "a"), ("ꯒ", "g"), ("ꯓ", "j"), ("ꯔ", "r"), ("ꯕ", "b"), ("ꯖ", "j"),
    ("ꯗ", "d"), ("ꯘ", "g"), ("ꯙ", "d"), ("ꯚ", "b"), ("ꯛ", "k"), ("ꯜ", "l"), ("ꯝ", "m"),
    ("ꯞ", "p"), ("ꯟ", "n"), ("ꯠ", "t"), ("ꯡ", "ng"), ("ꯢ", "i"), ("ꯣ", "o"), ("ꯤ", "i"),
    ("ꯦ", "e"), ("ꯧ", "ou"), ("ꯨ", "u"), ("ꯩ", "ei"), ("ꯪ", "ng"),
];

fn alphabet_of(language_id: &str) -> Option<Alphabet> {
    let (pieces, dropped): (_, fn(char) -> bool) = match language_id {
        "yi" => (YIDDISH, |c| matches!(c, '\u{591}'..='\u{5C7}' | '׳' | '״')),
        "mn" => (MONGOLIAN, |c| matches!(c, 'ъ' | 'ь')),
        "sat" => (OL_CHIKI, |c| matches!(c, '\u{1C78}'..='\u{1C7F}')),
        // ꯥ is only the a a consonant already says, longer, and nobody's
        // spelling agrees on that.
        "mni" => (MEETEI, |c| matches!(c, '\u{ABE5}' | '\u{ABED}' | '\u{ABEB}' | '\u{ABEC}')),
        _ => return None,
    };
    Some(Alphabet { pieces, dropped })
}

/// The key `word` is filed under: its sounds in plain Latin letters, without
/// what a romanized spelling does not tell apart. ө and о are both `o`, ᱴ and
/// ᱛ both `t`, and a long vowel or doubled letter counts once. `None` where
/// something in it is not a letter of `language_id`'s alphabet.
pub fn key(language_id: &str, word: &str) -> Option<String> {
    let alphabet = alphabet_of(language_id)?;
    let lower: Vec<u16> = word.to_lowercase().encode_utf16().collect();
    let text: Vec<char> = String::from_utf16_lossy(&word_key::nfc(&lower)).chars().collect();
    // A silent alef carries a word that opens on ו or י.
    let silent = language_id == "yi"
        && text.first() == Some(&'א')
        && text.get(1).is_some_and(|c| "ויױײ".contains(*c));
    let mut i = usize::from(silent);
    let mut out = String::with_capacity(text.len() + 2);
    while i < text.len() {
        if let Some((n, sound)) = alphabet.piece(&text[i..]) {
            if !out.ends_with(sound) {
                out.push_str(sound);
            }
            i += n;
        } else if (alphabet.dropped)(text[i]) {
            i += 1;
        } else {
            return None;
        }
    }
    (!out.is_empty()).then_some(out)
}

/// Dictionary words a romanized spelling can stand for in an alphabet
/// language, those sharing a key commonest first.
pub struct AlphabetPhoneticIndex {
    language_id: String,
    words: WordList,
    by_key: HashMap<String, Vec<u32>>,
    rules: fn(&str, &str) -> String,
}

impl AlphabetPhoneticIndex {
    /// The index for `yi`, `mn`, `sat` or `mni`; `None` for any other.
    pub fn for_language(entries: Vec<(String, i32)>, language_id: &str) -> Option<AlphabetPhoneticIndex> {
        Self::with_rules(entries, language_id, minor_phonetic::transliterate)
    }

    fn with_rules(
        entries: Vec<(String, i32)>,
        language_id: &str,
        rules: fn(&str, &str) -> String,
    ) -> Option<AlphabetPhoneticIndex> {
        alphabet_of(language_id)?;
        let mut keyed = bounded_entries(entries, PHONETIC_INDEX_BUDGET);
        keyed.retain(|(word, _)| key(language_id, word).is_some());
        let words = WordList::new(keyed);
        let mut by_key: HashMap<String, Vec<u32>> = HashMap::new();
        for i in 0..words.size() {
            if let Some(k) = key(language_id, &words.word(i)) {
                by_key.entry(k).or_default().push(i as u32);
            }
        }
        Some(AlphabetPhoneticIndex {
            language_id: language_id.to_string(),
            words,
            by_key,
            rules,
        })
    }
}

impl PhoneticIndex for AlphabetPhoneticIndex {
    fn sorted_words(&self) -> Option<&dyn SortedWords> {
        (!self.is_empty()).then_some(&self.words as &dyn SortedWords)
    }

    fn lookup(&self, input: &str) -> Vec<String> {
        let literal = (self.rules)(&self.language_id, input);
        let Some(rows) = key(&self.language_id, &literal).and_then(|k| self.by_key.get(&k)) else {
            return Vec::new();
        };
        let literal = literal.to_lowercase();
        let mut found: Vec<(i64, bool, usize, String)> = rows
            .iter()
            .map(|&i| {
                let word = self.words.word(i as usize);
                // A flat list ties on frequency, and then the rules' own
                // spelling leads.
                let other = word.to_lowercase() != literal;
                (self.words.rank(i as usize), other, word.chars().count(), word)
            })
            .collect();
        found.sort();
        found.into_iter().map(|(_, _, _, word)| word).collect()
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
    //! Mirrors `AlphabetPhoneticIndexTest.kt`.

    use super::*;

    fn index(
        language_id: &str,
        rules: fn(&str, &str) -> String,
        words: &[(&str, i32)],
    ) -> AlphabetPhoneticIndex {
        let entries = words.iter().map(|&(w, f)| (w.to_string(), f)).collect();
        AlphabetPhoneticIndex::with_rules(entries, language_id, rules).unwrap()
    }

    #[test]
    fn mongolian_finds_the_vowel_the_rules_could_not() {
        // Chat writes "odor" for өдөр: the rules write о, the list has ө.
        let mn = index("mn", |_, _| "одор".into(), &[("өдөр", 900), ("одор", 3)]);
        assert_eq!(vec!["өдөр", "одор"], mn.lookup("odor"));
        assert_eq!(900, mn.frequency_of("өдөр"));
        assert_eq!(900, mn.max_frequency());
        assert_eq!(vec!["өдөр"], mn.completions("өд", 4));
    }

    #[test]
    fn a_flat_list_leads_with_what_the_rules_wrote() {
        let mn = index("mn", |_, _| "одор".into(), &[("өдөр", 1), ("одор", 1)]);
        assert_eq!("одор", mn.lookup("odor")[0]);
    }

    #[test]
    fn yiddish_reads_a_list_with_or_without_points() {
        let yi = index("yi", |_, _| "מאַן".into(), &[("מאן", 5), ("מאָן", 9)]);
        assert_eq!(vec!["מאָן", "מאן"], yi.lookup("man"));
        // The engine's own rules reach the same key.
        let yi = AlphabetPhoneticIndex::for_language(vec![("מאָן".into(), 9)], "yi").unwrap();
        assert_eq!(vec!["מאָן"], yi.lookup("man"));
    }

    #[test]
    fn yiddish_drops_the_silent_alef_and_reads_final_forms() {
        assert_eq!(key("yi", "אױג"), key("yi", "ױג"));
        assert_eq!(key("yi", "מאַן"), key("yi", "מאנ"));
    }

    #[test]
    fn ol_chiki_folds_retroflex_against_dental() {
        assert_eq!(key("sat", "ᱴᱟ"), key("sat", "ᱛᱟ"));
        assert_eq!(Some("santali"), key("sat", "ᱥᱟᱱᱛᱟᱞᱤ").as_deref());
    }

    #[test]
    fn meetei_reads_its_closing_letters_and_a_long_a() {
        assert_eq!(key("mni", "ꯀꯟ"), key("mni", "ꯀꯅ"));
        assert_eq!(key("mni", "ꯃꯥ"), key("mni", "ꯃ"));
    }

    #[test]
    fn a_word_with_letters_outside_the_alphabet_has_no_key() {
        assert_eq!(None, key("mn", "hello"));
        assert_eq!(None, key("mn", ""));
        let mn = index("mn", |_, _| "сайн".into(), &[("hello", 9), ("сайн", 1)]);
        assert_eq!(vec!["сайн"], mn.lookup("sain"));
        assert_eq!(1, mn.max_frequency());
    }

    #[test]
    fn only_the_four_alphabets_have_an_index() {
        for id in ["yi", "mn", "sat", "mni"] {
            let empty = AlphabetPhoneticIndex::for_language(Vec::new(), id).unwrap();
            assert!(empty.is_empty() && empty.sorted_words().is_none());
        }
        assert!(AlphabetPhoneticIndex::for_language(Vec::new(), "el").is_none());
    }
}
