//! The Latin spelling a word of another script is written back with, out of
//! the lists people's own spellings come from (`tmr` to তোমার): the reverse
//! of a phonetic layout's spelling map. A port of `RomanizedConverter`'s
//! inverted map and `knownSpelling`.

use crate::correction_memory::distance;
use std::collections::{HashMap, HashSet};

/// Native word to the spelling to write it with.
pub struct KnownSpellings {
    spellings: HashMap<String, String>,
    normalize: fn(&str) -> String,
}

impl KnownSpellings {
    /// Out of `lists`, each the text of a `spelling<TAB>word` file, the first
    /// `loanword_lists` of them lists of another language's words
    /// ("keyboard"). `normalize` and `romanize_word` are the script's own, as
    /// in [`crate::bengali_romanizer`] and [`crate::devanagari_romanizer`].
    /// Reads every line, so it is for a background thread.
    pub fn from_lists(
        lists: &[&str],
        loanword_lists: usize,
        normalize: fn(&str) -> String,
        romanize_word: fn(&str) -> String,
    ) -> KnownSpellings {
        let mut order: Vec<String> = Vec::new();
        let mut forms: HashMap<String, Vec<&str>> = HashMap::new();
        let mut loanwords: HashSet<String> = HashSet::new();
        for (at, list) in lists.iter().enumerate() {
            for line in list.lines().map(str::trim).filter(|l| !l.starts_with('#')) {
                let Some((spelling, form)) = line.split_once('\t') else { continue };
                let (spelling, form) = (spelling.trim().to_lowercase(), form.trim());
                if spelling.is_empty() || form.is_empty() {
                    continue;
                }
                if at < loanword_lists {
                    loanwords.insert(spelling.clone());
                }
                let known = forms.entry(spelling.clone()).or_insert_with(|| {
                    order.push(spelling);
                    Vec::new()
                });
                if !known.contains(&form) {
                    known.push(form);
                }
            }
        }
        // Every listed spelling of each word, in the lists' order.
        let mut listed: HashMap<String, Vec<&str>> = HashMap::new();
        for spelling in &order {
            if !spelling.bytes().all(|b| b.is_ascii_lowercase()) || tripled(spelling) {
                continue;
            }
            for form in forms[spelling].iter().filter(|f| !f.contains(char::is_whitespace)) {
                listed.entry(normalize(form)).or_default().push(spelling);
            }
        }
        let spellings = listed
            .into_iter()
            .filter_map(|(word, candidates)| {
                let best = pick(&word, &candidates, &loanwords, romanize_word)?.to_string();
                Some((word, best))
            })
            .collect();
        KnownSpellings { spellings, normalize }
    }

    /// The spelling the lists write `word` back with, when they have one.
    pub fn of(&self, word: &str) -> Option<&str> {
        self.spellings.get(&(self.normalize)(word)).map(String::as_str)
    }

    pub fn len(&self) -> usize {
        self.spellings.len()
    }

    pub fn is_empty(&self) -> bool {
        self.spellings.is_empty()
    }
}

/// The spelling `word` is written back with, out of the lists' `candidates`
/// in their order, or None to leave it to the rules. A loanword's own
/// spelling first: ফোন is "phone", not "phon". Otherwise the readable ones,
/// neither chat shorthand (tmi, amr) nor an elongation of another listed
/// spelling (amarr, chaii), and of those the nearest to the rules' reading,
/// the earlier one on a tie.
fn pick<'a>(
    word: &str,
    candidates: &[&'a str],
    loanwords: &HashSet<String>,
    romanize_word: fn(&str) -> String,
) -> Option<&'a str> {
    if let Some(loan) = candidates.iter().find(|c| loanwords.contains(**c)) {
        return Some(loan);
    }
    let elongated = |s: &str| {
        let b = s.as_bytes();
        b.len() >= 3 && b[b.len() - 1] == b[b.len() - 2] && candidates.contains(&&s[..s.len() - 1])
    };
    let rules = romanize_word(word);
    candidates
        .iter()
        .copied()
        .filter(|s| !is_shorthand(s) && !elongated(s))
        .min_by_key(|s| distance(s, &rules))
}

fn vowel(b: u8) -> bool {
    b"aeiou".contains(&b)
}

/// An elongation (valoooo) is not a spelling either.
fn tripled(spelling: &str) -> bool {
    spelling.as_bytes().windows(3).any(|w| w[0] == w[1] && w[1] == w[2])
}

/// Chat shorthand that drops the vowels a reader needs: no vowel at all
/// (kmn, llb), or two consonants at the start or the end that no word is
/// written with (tmi, tmr; amr).
fn is_shorthand(spelling: &str) -> bool {
    let b = spelling.as_bytes();
    if !b.iter().any(|c| vowel(*c)) {
        return true;
    }
    if b.len() < 3 {
        return false;
    }
    let cluster = |p: &[u8]| !vowel(p[0]) && !vowel(p[1]) && p[1] != b'y';
    let of = |pairs: &str, p: &[u8]| pairs.split(' ').any(|q| q.as_bytes() == p);
    let (start, end) = (&b[..2], &b[b.len() - 2..]);
    cluster(start) && !of(ONSETS, start) || cluster(end) && !of(CODAS, end)
}

/// Two consonants a romanized word may start with.
const ONSETS: &str = "bl br by cl cr dr dw fl fr gl gr gy kl kr kw ky pl pr py sc sk sl sm sn sp st sw tr tw vr \
                      ph wh sh ch th kh gh dh bh jh rh zh";

/// Two consonants a romanized word may end with.
const CODAS: &str = "nd nt nk ng ns nc nj rd rt rk rm rn rs rb rp rl rg rj rc rv rf st sk sp ft ct pt kt lt ld lk \
                     lp lm lf mp ms ts ks ds ps xt ll ss ff tt zz ck sh ch th kh gh dh bh ph jh ny";

#[cfg(test)]
mod tests {
    use super::*;
    use crate::{bengali_romanizer, devanagari_romanizer};

    fn bengali(lists: &[&str], loanwords: usize) -> KnownSpellings {
        KnownSpellings::from_lists(lists, loanwords, bengali_romanizer::normalize, bengali_romanizer::romanize_word)
    }

    #[test]
    fn the_readable_spelling_is_the_one_written_back() {
        let map = bengali(
            &["tmr\tতোমার\ntomar\tতোমার\ntumar\tতোমার\nki\tকি\nki\tকী\nvalo\tভালো\nbhalo\tভালো\nvaloo\tভালো\n\
               school\tস্কুল\nphone\tফোন\nphn\tফোন\nthankss\tধন্যবাদ\ndhonnobad\tধন্যবাদ\namk\tআমাকে\nmonehoy\tমনে হয়\n"],
            0,
        );
        assert_eq!(Some("tomar"), map.of("তোমার"));
        assert_eq!(Some("bhalo"), map.of("ভালো"));
        assert_eq!(Some("phone"), map.of("ফোন"));
        assert_eq!(Some("school"), map.of("স্কুল"));
        assert_eq!(Some("dhonnobad"), map.of("ধন্যবাদ"));
        assert_eq!(Some("ki"), map.of("কী"));
        assert_eq!(None, map.of("আমাকে"), "shorthand alone is left to the rules");
        assert_eq!(None, map.of("মনে"));
        assert_eq!(None, map.of(""));
    }

    #[test]
    fn shorthand_and_elongations_are_skipped_and_loanwords_kept() {
        let map = bengali(
            &[
                "# comment\nphone\tফোন\n",
                "ami\tআমি\namie\tআমি\ntmi\tতুমি\ntumi\tতুমি\namr\tআমার\namar\tআমার\namarr\tআমার\nase\tআছে\nache\tআছে\n\
                 ashche\tআছে\nkemon\tকেমন\nkmn\tকেমন\nphon\tফোন\nbroken line\n\t\n",
            ],
            1,
        );
        for (word, spelling) in [("আমি", "ami"), ("তুমি", "tumi"), ("আমার", "amar"), ("কেমন", "kemon"), ("আছে", "ache"), ("ফোন", "phone")] {
            assert_eq!(Some(spelling), map.of(word));
        }
        assert_eq!(6, map.len());
    }

    #[test]
    fn hindi_takes_its_own_rules() {
        let map = KnownSpellings::from_lists(
            &["h\tहै\nhai\tहै\ntheek\tठीक\nthik\tठीक\nschool\tस्कूल\nnahi\tनहीं\n"],
            0,
            devanagari_romanizer::normalize,
            devanagari_romanizer::romanize_word,
        );
        assert_eq!(Some("theek"), map.of("ठीक"));
        assert_eq!(Some("hai"), map.of("है"));
        assert_eq!(Some("school"), map.of("स्कूल"));
    }
}
