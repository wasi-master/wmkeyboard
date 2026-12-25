//! Reverse-phonetic lookup from a romanized spelling to the dictionary words
//! it could stand for, for a layout whose keys are Latin and whose text is
//! not. A port of `PhoneticIndex.kt` and `SortedWords.kt`.
//!
//! Romanized spelling is loose in every language that has one, so an index
//! folds both sides, what was typed and each dictionary word, to a lenient
//! key where the confusable sounds collapse, and words sharing a key are
//! siblings. How the fold works is the language's own business; what the
//! suggestion engine needs from it is only this trait.

use std::collections::BinaryHeap;

/// A word list in code-point order, read a character at a time so a search
/// can walk it as a tree of shared prefixes without building a string per
/// word. Words that share a prefix are one contiguous run, and within a run
/// the shorter word comes first.
pub trait SortedWords {
    fn size(&self) -> usize;
    fn length(&self, i: usize) -> usize;
    fn char_at(&self, i: usize, at: usize) -> char;
    fn word(&self, i: usize) -> String;
    /// Where word `i` goes among the matches of one search, lowest first:
    /// its place in its own list, or its frequency counted down.
    fn rank(&self, i: usize) -> i64;
}

pub trait PhoneticIndex {
    /// Every word of the list in code-point order, for a search that walks
    /// it as a tree of shared prefixes. `None` where the index keeps no such
    /// order.
    fn sorted_words(&self) -> Option<&dyn SortedWords> {
        None
    }

    /// Dictionary words phonetically matching the romanized `input`, best first.
    fn lookup(&self, input: &str) -> Vec<String>;

    /// `lookup`, widened to the readings a looser search would also allow.
    /// For the candidate list, which is meant to be long; the strip keeps
    /// `lookup`. The default is `lookup` itself.
    fn lookup_loose(&self, input: &str) -> Vec<String> {
        self.lookup(input)
    }

    /// The words `input` reaches when it is read as spelled the other ways
    /// people romanize the language, best first: for when `lookup` finds
    /// nothing at all. Empty by default.
    fn lookup_spelled_otherwise(&self, _input: &str) -> Vec<String> {
        Vec::new()
    }

    /// Dictionary frequency of a native-script `word`, 0 when unknown.
    fn frequency_of(&self, word: &str) -> i32;

    /// `word`'s frequency as `lookup` weighed it for `input`: less for what
    /// the typing argues against (Bengali's typed h, a final o), never more.
    fn weight_of(&self, _input: &str, word: &str) -> f64 {
        self.frequency_of(word) as f64
    }

    /// The list's native-script words that begin with `prefix`, commonest
    /// first, at most `limit` of them. Read off [`PhoneticIndex::sorted_words`],
    /// so an index that keeps none answers nothing.
    fn completions(&self, prefix: &str, limit: usize) -> Vec<String> {
        self.sorted_words()
            .map_or_else(Vec::new, |words| completions_in(words, prefix, limit))
    }

    /// How good `lookup`'s best answer for `input` is: that word's frequency,
    /// divided by whatever the fold's discarded detail disagreed with. 0 when
    /// nothing matches.
    fn match_strength(&self, input: &str) -> i32 {
        self.lookup(input)
            .first()
            .map_or(0, |w| self.frequency_of(w))
    }

    /// The largest frequency in the list, the scale `frequency_of` is read against.
    fn max_frequency(&self) -> i32 {
        0
    }

    /// Whether there is no word behind this index at all.
    fn is_empty(&self) -> bool;
}

/// The words of `words` with `prefix`, commonest `limit` first. They are one
/// contiguous run, walked once from a binary search.
pub fn completions_in(words: &dyn SortedWords, prefix: &str, limit: usize) -> Vec<String> {
    if prefix.is_empty() || limit == 0 {
        return Vec::new();
    }
    let prefix: Vec<char> = prefix.chars().collect();
    // The head of the heap is the weakest word kept so far.
    let mut best: BinaryHeap<(i64, usize)> = BinaryHeap::new();
    let mut i = lower_bound(words, &prefix);
    while i < words.size() && starts_with(words, i, &prefix) {
        best.push((words.rank(i), i));
        if best.len() > limit {
            best.pop();
        }
        i += 1;
    }
    best.into_sorted_vec()
        .into_iter()
        .map(|(_, i)| words.word(i))
        .collect()
}

/// The first word of `words` not before `key`, in code-point order.
pub(crate) fn lower_bound(words: &dyn SortedWords, key: &[char]) -> usize {
    let mut low = 0;
    let mut high = words.size();
    while low < high {
        let mid = (low + high) >> 1;
        let length = words.length(mid);
        let before = (0..length.min(key.len()))
            .map(|k| words.char_at(mid, k).cmp(&key[k]))
            .find(|o| o.is_ne())
            .unwrap_or(length.cmp(&key.len()))
            .is_lt();
        if before {
            low = mid + 1;
        } else {
            high = mid;
        }
    }
    low
}

/// Whether some word of `words` starts with `prefix`.
pub(crate) fn has_prefix(words: &dyn SortedWords, prefix: &[char]) -> bool {
    let at = lower_bound(words, prefix);
    at < words.size() && starts_with(words, at, prefix)
}

fn starts_with(words: &dyn SortedWords, i: usize, prefix: &[char]) -> bool {
    words.length(i) >= prefix.len()
        && prefix.iter().enumerate().all(|(k, &c)| words.char_at(i, k) == c)
}

/// A plain list as [`SortedWords`]: each word once, at its higher frequency.
pub(crate) struct WordList {
    chars: Vec<char>,
    /// Where word `i` starts in `chars`; one extra slot for the end.
    start: Vec<usize>,
    frequencies: Vec<i32>,
}

impl WordList {
    pub(crate) fn new(mut entries: Vec<(String, i32)>) -> WordList {
        entries.sort_by(|a, b| a.0.cmp(&b.0).then(b.1.cmp(&a.1)));
        entries.dedup_by(|later, first| later.0 == first.0);
        let mut chars = Vec::with_capacity(entries.iter().map(|e| e.0.chars().count()).sum());
        let mut start = Vec::with_capacity(entries.len() + 1);
        for (word, _) in &entries {
            start.push(chars.len());
            chars.extend(word.chars());
        }
        start.push(chars.len());
        WordList {
            chars,
            start,
            frequencies: entries.iter().map(|e| e.1).collect(),
        }
    }

    pub(crate) fn frequency_of(&self, word: &str) -> i32 {
        let key: Vec<char> = word.chars().collect();
        let at = lower_bound(self, &key);
        if at < self.size() && self.length(at) == key.len() && starts_with(self, at, &key) {
            self.frequencies[at]
        } else {
            0
        }
    }

    pub(crate) fn max_frequency(&self) -> i32 {
        self.frequencies.iter().copied().max().unwrap_or(0)
    }
}

impl SortedWords for WordList {
    fn size(&self) -> usize {
        self.frequencies.len()
    }

    fn length(&self, i: usize) -> usize {
        self.start[i + 1] - self.start[i]
    }

    fn char_at(&self, i: usize, at: usize) -> char {
        self.chars[self.start[i] + at]
    }

    fn word(&self, i: usize) -> String {
        self.chars[self.start[i]..self.start[i + 1]].iter().collect()
    }

    fn rank(&self, i: usize) -> i64 {
        -(self.frequencies[i] as i64)
    }
}

/// No dictionary: every lookup misses, and the rules stand alone.
pub struct Empty;

impl PhoneticIndex for Empty {
    fn lookup(&self, _input: &str) -> Vec<String> {
        Vec::new()
    }

    fn frequency_of(&self, _word: &str) -> i32 {
        0
    }

    fn is_empty(&self) -> bool {
        true
    }
}

/// How many words a phonetic index files at most; see [`bounded_entries`].
pub const PHONETIC_INDEX_BUDGET: usize = 300_000;

/// At most `max` of `entries`, the ones a lookup is likeliest to want. Past
/// the budget the commonest words are kept; a list with no frequencies
/// (every word at the same count) keeps its shortest words instead, the
/// nearest thing to a frequency a flat list has, and never an alphabetical
/// slice.
pub fn bounded_entries(entries: Vec<(String, i32)>, max: usize) -> Vec<(String, i32)> {
    if entries.len() <= max {
        return entries;
    }
    let flat = entries.iter().all(|e| e.1 == entries[0].1);
    let mut ranked = entries;
    if flat {
        ranked.sort_by_key(|e| e.0.len());
    } else {
        ranked.sort_by_key(|e| std::cmp::Reverse(e.1));
    }
    ranked.truncate(max);
    ranked
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn bounded_entries_keeps_the_commonest_or_the_shortest() {
        let ranked = vec![
            ("a".to_string(), 1),
            ("bb".to_string(), 9),
            ("ccc".to_string(), 5),
        ];
        assert_eq!(
            vec![("bb".to_string(), 9), ("ccc".to_string(), 5)],
            bounded_entries(ranked, 2)
        );
        let flat = vec![
            ("ccc".to_string(), 1),
            ("a".to_string(), 1),
            ("bb".to_string(), 1),
        ];
        assert_eq!(
            vec![("a".to_string(), 1), ("bb".to_string(), 1)],
            bounded_entries(flat, 2)
        );
        assert!(Empty.is_empty());
        assert!(Empty.lookup("x").is_empty());
    }
}
