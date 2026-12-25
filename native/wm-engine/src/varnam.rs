//! Varnam's way of finding the word a romanized spelling means, over
//! Varnam's own symbol tables (github.com/varnamproject/schemes, MPL-2.0; the
//! engine itself, govarnam, is not used). A port of `VarnamScheme.kt`.
//!
//! The spelling is cut into the longest patterns the scheme knows (`ththa`,
//! `nn`, `zh`), and every pattern keeps all the letters it can stand for, the
//! likely ones first. The readings are then grown a pattern at a time, and
//! one survives only while some word of the language's list starts with it,
//! so the many combinations never multiply out. What is left at the end and
//! is a whole word is the answer, commonest first.
//!
//! Only Malayalam, Tamil, Telugu and Kannada, where the walk finds words the
//! phonetic index does not.

use std::collections::{HashMap, HashSet};
use std::sync::OnceLock;

use crate::phonetic_index::{has_prefix, lower_bound, SortedWords};

const VOWEL: i32 = 1;
const ANYWHERE: i32 = 0;
const STARTS: i32 = 1;
const MIDDLE: i32 = 2;
const ENDS: i32 = 3;

/// What an exact symbol counts for against the possible ones, as in Varnam.
const EXACT_WEIGHT: i32 = 200;

/// How many readings one step keeps; a long word of short patterns stays
/// bounded.
const MAX_PARTIALS: usize = 3000;

macro_rules! table {
    ($name:literal) => {
        include_str!(concat!("../../../app/src/main/assets/varnam/", $name, ".tsv"))
    };
}

/// One reading of one pattern: `value` at the start of a word, `sign` after a
/// consonant (a vowel's sign; empty when it has none).
struct Symbol {
    kind: i32,
    value: &'static str,
    sign: &'static str,
    exact: bool,
    stands: i32,
    weight: i32,
}

impl Symbol {
    fn at(&self, position: usize) -> &'static str {
        if self.kind == VOWEL && position > 0 && !self.sign.is_empty() {
            self.sign
        } else {
            self.value
        }
    }
}

pub struct VarnamScheme {
    by_pattern: HashMap<&'static str, Vec<Symbol>>,
    /// The longest pattern, in characters.
    longest: usize,
}

impl VarnamScheme {
    /// The scheme of `ml`, `ta`, `te` or `kn`, read the first time it is
    /// asked for; `None` for any other language.
    pub fn for_language(language_id: &str) -> Option<&'static VarnamScheme> {
        static LOADED: [OnceLock<VarnamScheme>; 4] = [const { OnceLock::new() }; 4];
        let (slot, table) = match language_id {
            "ml" => (0, table!("ml")),
            "ta" => (1, table!("ta")),
            "te" => (2, table!("te")),
            "kn" => (3, table!("kn")),
            _ => return None,
        };
        Some(LOADED[slot].get_or_init(|| VarnamScheme::read(table)))
    }

    /// A scheme from the app's text form of a Varnam symbol table: `#`
    /// comments, then one symbol a line, `pattern, type, value, sign, match
    /// (1 exact, 2 possible), where it may stand, weight, priority`, a
    /// pattern's symbols in Varnam's order (exact first, then by weight).
    fn read(table: &'static str) -> VarnamScheme {
        let mut by_pattern: HashMap<&'static str, Vec<Symbol>> = HashMap::new();
        for line in table.lines() {
            if line.is_empty() || line.starts_with('#') {
                continue;
            }
            let f: Vec<&str> = line.split('\t').collect();
            if f.len() < 7 {
                continue;
            }
            let Ok(kind) = f[1].parse() else {
                continue;
            };
            by_pattern.entry(f[0]).or_default().push(Symbol {
                kind,
                value: f[2],
                sign: f[3],
                exact: f[4] == "1",
                stands: f[5].parse().unwrap_or(0),
                weight: f[6].parse().unwrap_or(0),
            });
        }
        let longest = by_pattern.keys().map(|p| p.chars().count()).max().unwrap_or(0);
        VarnamScheme { by_pattern, longest }
    }

    /// The words of `words` that `roman` can be read as, best ranked first,
    /// at most `limit`. Empty when the scheme cannot cut the spelling up or
    /// no word of the list fits all of it.
    pub fn words(&self, roman: &str, words: &dyn SortedWords, limit: usize) -> Vec<String> {
        if roman.is_empty() || words.size() == 0 || limit == 0 {
            return Vec::new();
        }
        let Some(tokens) = self.tokenize(roman) else {
            return Vec::new();
        };
        let mut partials: Vec<Vec<char>> = vec![Vec::new()];
        for (i, token) in tokens.iter().enumerate() {
            let mut next: Vec<Vec<char>> = Vec::new();
            let mut seen: HashSet<Vec<char>> = HashSet::new();
            for p in &partials {
                for s in token {
                    let mut q = p.clone();
                    q.extend(s.at(i).chars());
                    if !seen.contains(&q) && has_prefix(words, &q) {
                        seen.insert(q.clone());
                        next.push(q);
                    }
                }
                if next.len() >= MAX_PARTIALS {
                    break;
                }
            }
            if next.is_empty() {
                return Vec::new();
            }
            partials = next;
        }
        let mut found: Vec<(i64, String)> = partials
            .iter()
            .filter_map(|p| {
                let at = lower_bound(words, p);
                (words.length(at) == p.len()).then(|| (words.rank(at), words.word(at)))
            })
            .collect();
        found.sort_by_key(|f| f.0);
        found.truncate(limit);
        found.into_iter().map(|f| f.1).collect()
    }

    /// The spelling cut into patterns, each with every symbol it may be, as
    /// Varnam cuts it: longest pattern first, a pattern's letters only where
    /// the scheme lets them stand (some only start a word, some only end
    /// one), and after the first possible reading, only the ones Varnam saw
    /// at least once. `None` when some letter belongs to no pattern.
    fn tokenize(&self, roman: &str) -> Option<Vec<Vec<&Symbol>>> {
        let at: Vec<usize> = roman.char_indices().map(|(i, _)| i).chain([roman.len()]).collect();
        let count = at.len() - 1;
        let mut out: Vec<Vec<&Symbol>> = Vec::new();
        let mut i = 0;
        while i < count {
            let stands = if out.is_empty() {
                STARTS
            } else if i == count - 1 {
                ENDS
            } else {
                MIDDLE
            };
            let (length, kept) = (1..=self.longest.min(count - i)).rev().find_map(|length| {
                let all = self.by_pattern.get(&roman[at[i]..at[i + length]])?;
                let kept = keep_likely(all.iter().filter(|s| s.stands == ANYWHERE || s.stands == stands));
                (!kept.is_empty()).then_some((length, kept))
            })?;
            out.push(kept);
            i += length;
        }
        Some(out)
    }
}

fn keep_likely<'a>(symbols: impl Iterator<Item = &'a Symbol>) -> Vec<&'a Symbol> {
    let mut kept = Vec::new();
    for s in symbols {
        let weight = if s.exact { EXACT_WEIGHT } else { s.weight };
        if weight == 0 && !kept.is_empty() {
            break;
        }
        kept.push(s);
    }
    kept
}

#[cfg(test)]
mod tests {
    //! Mirrors `VarnamSchemeTest.kt`, over the shipped tables.

    use super::*;
    use crate::indic_index::IndicPhoneticIndex;
    use crate::phonetic_index::{PhoneticIndex, WordList};

    fn entries() -> Vec<(String, i32)> {
        // Counts from the downloadable Malayalam list.
        [
            ("അമ്മ", 857), ("അമ്മാ", 63), ("വെള്ളം", 529), ("വെള്ളി", 40),
            ("പാത്രം", 61), ("പത്രം", 60), ("എന്താണ്", 2477), ("എന്താണു", 77),
            ("പറഞ്ഞു", 2459), ("മലയാളം", 86), ("കുട്ടികൾ", 107), ("കുറ്റികൾ", 2),
        ]
        .iter()
        .map(|&(w, f)| (w.to_string(), f))
        .collect()
    }

    #[test]
    fn every_shipped_table_reads() {
        for id in ["ml", "ta", "te", "kn"] {
            assert!(VarnamScheme::for_language(id).unwrap().tokenize("ka").is_some(), "{id}");
        }
        assert!(VarnamScheme::for_language("hi").is_none());
    }

    #[test]
    fn the_list_decides_between_the_letters_a_pattern_may_be() {
        let list = WordList::new(entries());
        let ml = VarnamScheme::for_language("ml").unwrap();
        // ll is ല്ല or ള്ള, th is ത or ത്ത or ഥ: only the listed words survive.
        assert_eq!("വെള്ളം", ml.words("vellam", &list, 3)[0]);
        assert_eq!(vec!["പാത്രം", "പത്രം"], ml.words("pathram", &list, 3));
        assert_eq!(vec!["കുട്ടികൾ", "കുറ്റികൾ"], ml.words("kuttikal", &list, 3));
        assert_eq!(vec!["അമ്മ", "അമ്മാ"], ml.words("amma", &list, 3));
        assert_eq!(vec!["അമ്മ"], ml.words("amma", &list, 1));
        assert_eq!("എന്താണ്", ml.words("enthaanu", &list, 3)[0]);
        assert_eq!("പറഞ്ഞു", ml.words("paranju", &list, 3)[0]);
    }

    #[test]
    fn nothing_when_the_list_has_no_such_word() {
        let list = WordList::new(entries());
        let ml = VarnamScheme::for_language("ml").unwrap();
        for typed in ["keralam", "amma?", "", "\u{1F600}"] {
            assert!(ml.words(typed, &list, 3).is_empty(), "{typed}");
        }
        assert!(ml.words("amma", &WordList::new(Vec::new()), 3).is_empty());
    }

    #[test]
    fn the_indic_index_hands_its_words_over() {
        let index = IndicPhoneticIndex::for_language(entries(), "ml").unwrap();
        let ml = VarnamScheme::for_language("ml").unwrap();
        assert_eq!("വെള്ളം", ml.words("vellam", index.sorted_words().unwrap(), 3)[0]);
        assert_eq!(vec!["വെള്ളം", "വെള്ളി"], index.completions("വെള്ള", 5));
        assert!(IndicPhoneticIndex::for_language(Vec::new(), "ml").unwrap().sorted_words().is_none());
    }
}
