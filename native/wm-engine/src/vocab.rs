//! A model's vocabulary, read in place from the model file.
//!
//! The `.wmlm` and `.wmpt` readers used to copy every word out of the mapped
//! file into a `HashMap<String, u32>`, and the language model into a
//! `Vec<String>` as well: 3.4 MB and 5.1 MB of native heap on a CPH2481 for
//! vocabularies of 24,576 and 49,152 words (heapprofd, 2026-11-26), for text
//! the mapping already holds. This keeps where each entry starts and the ids
//! sorted by text, six bytes a word, and answers a lookup with a binary
//! search over the file's own bytes.
//!
//! Lookups answer as the maps did: a word spelled twice is its first id (the
//! maps kept the first insert), a piece spelled twice its last (they kept
//! the last).

use crate::lm::{PIECE_CONT, PIECE_START};
use crate::sort;

pub(crate) struct Vocab {
    /// Where each entry's text starts in the model's bytes, by id. Its length
    /// is the u16 in front of it ([`text_at`]).
    starts: Vec<u32>,
    /// Whole words, by text then id.
    words: Ids,
    /// Pieces that start a word, by their text after [`PIECE_START`], then id.
    start: Ids,
    /// Pieces inside a word, by their text after [`PIECE_CONT`], then id.
    cont: Ids,
}

/// A table of ids, in two bytes each where the vocabulary allows it. Every
/// published model's does (49,152 entries at most).
enum Ids {
    Narrow(Box<[u16]>),
    Wide(Box<[u32]>),
}

impl Ids {
    /// `ids`, out of a vocabulary of `count`.
    fn of(ids: Vec<u32>, count: usize) -> Ids {
        if count <= 1 << 16 {
            Ids::Narrow(ids.iter().map(|&id| id as u16).collect())
        } else {
            Ids::Wide(ids.into())
        }
    }

    fn is_empty(&self) -> bool {
        match self {
            Ids::Narrow(ids) => ids.is_empty(),
            Ids::Wide(ids) => ids.is_empty(),
        }
    }
}

impl Vocab {
    /// Reads `count` entries, each a little-endian u16 length and that many
    /// bytes of UTF-8, starting at `at`. `other` is asked about each entry that
    /// is not a piece and answers true for one that is not a word either (a
    /// language token), which is then left out of the word lookups. Returns
    /// the vocabulary and where the entries end; `None` when they run off the
    /// end or one is not UTF-8.
    pub(crate) fn read(b: &[u8], mut at: usize, count: usize, mut other: impl FnMut(u32, &str) -> bool) -> Option<(Vocab, usize)> {
        let mut starts = Vec::with_capacity(count);
        let (mut words, mut start, mut cont) = (Vec::with_capacity(count), Vec::new(), Vec::new());
        for i in 0..count {
            let len = u16::from_le_bytes(b.get(at..at + 2)?.try_into().ok()?) as usize;
            at += 2;
            let text = std::str::from_utf8(b.get(at..at + len)?).ok()?;
            let id = i as u32;
            starts.push(u32::try_from(at).ok()?);
            at += len;
            if text.starts_with(PIECE_START) {
                start.push(id);
            } else if text.starts_with(PIECE_CONT) {
                cont.push(id);
            } else if !other(id, text) {
                words.push(id);
            }
        }
        // The first eight bytes of each text beside its id: they settle most
        // comparisons without going back to the file for both words.
        let sorted = |table: Vec<u32>, skip: usize| {
            let key = |id: u32| &text_at(b, starts[id as usize])[skip..];
            let mut keyed: Vec<(u64, u32)> = table.into_iter().map(|id| (head(key(id)), id)).collect();
            sort::by(&mut keyed, |x, y| x.0.cmp(&y.0).then_with(|| key(x.1).cmp(key(y.1))).then(x.1.cmp(&y.1)));
            Ids::of(keyed.into_iter().map(|(_, id)| id).collect(), count)
        };
        let (words, start, cont) = (sorted(words, 0), sorted(start, PIECE_START.len()), sorted(cont, PIECE_CONT.len()));
        Some((Vocab { starts, words, start, cont }, at))
    }

    pub(crate) fn len(&self) -> usize {
        self.starts.len()
    }

    /// The text of entry `id`, markers included.
    pub(crate) fn text<'a>(&self, b: &'a [u8], id: u32) -> Option<&'a str> {
        let &start = self.starts.get(id as usize)?;
        // SAFETY: every entry was checked to be UTF-8 by `read`, and `b` is
        // the same bytes it read.
        Some(unsafe { std::str::from_utf8_unchecked(text_at(b, start)) })
    }

    /// Whether entry `id` is a subword piece rather than a word.
    pub(crate) fn is_piece(&self, b: &[u8], id: u32) -> bool {
        self.text(b, id).is_some_and(|t| t.starts_with(PIECE_START) || t.starts_with(PIECE_CONT))
    }

    /// The id of the word spelled exactly `key`.
    pub(crate) fn word_id(&self, b: &[u8], key: &str) -> Option<u32> {
        self.find(b, &self.words, 0, key.as_bytes(), false)
    }

    /// The id of the piece `rest`: one that starts a word when `first`, else
    /// one inside a word.
    pub(crate) fn piece_id(&self, b: &[u8], first: bool, rest: &str) -> Option<u32> {
        if first {
            self.find(b, &self.start, PIECE_START.len(), rest.as_bytes(), true)
        } else {
            self.find(b, &self.cont, PIECE_CONT.len(), rest.as_bytes(), true)
        }
    }

    pub(crate) fn has_pieces(&self) -> bool {
        !self.start.is_empty()
    }

    /// `key` in `table`, comparing each entry's text after `skip` bytes:
    /// the first id spelled so, or the last when `last`.
    fn find(&self, b: &[u8], table: &Ids, skip: usize, key: &[u8], last: bool) -> Option<u32> {
        match table {
            Ids::Narrow(ids) => self.find_in(b, ids, skip, key, last),
            Ids::Wide(ids) => self.find_in(b, ids, skip, key, last),
        }
    }

    fn find_in<T: Copy + Into<u32>>(&self, b: &[u8], table: &[T], skip: usize, key: &[u8], last: bool) -> Option<u32> {
        let at = |id: T| &text_at(b, self.starts[id.into() as usize])[skip..];
        let lo = table.partition_point(|&id| at(id) < key);
        let run = table[lo..].partition_point(|&id| at(id) == key);
        match run {
            0 => None,
            _ if last => Some(table[lo + run - 1].into()),
            _ => Some(table[lo].into()),
        }
    }
}

/// The bytes of the entry whose text starts at `start`, its length read from
/// the two bytes before.
fn text_at(b: &[u8], start: u32) -> &[u8] {
    let s = start as usize;
    let len = u16::from_le_bytes([b[s - 2], b[s - 1]]) as usize;
    &b[s..s + len]
}

/// The first eight bytes of `text` as a number that orders as they do, zeros
/// past its end.
fn head(text: &[u8]) -> u64 {
    let mut first = [0u8; 8];
    let n = text.len().min(8);
    first[..n].copy_from_slice(&text[..n]);
    u64::from_be_bytes(first)
}

#[cfg(test)]
mod tests {
    use super::*;

    fn entries(words: &[String]) -> Vec<u8> {
        let mut b = vec![9u8; 7];
        for w in words {
            b.extend_from_slice(&(w.len() as u16).to_le_bytes());
            b.extend_from_slice(w.as_bytes());
        }
        b
    }

    /// Past 65,536 entries the ids need more than two bytes.
    #[test]
    fn a_small_and_a_large_vocabulary_answer_the_same() {
        let mut words: Vec<String> = ["on", "", "\u{2581}a", "##a", "on", "\u{2581}a", "##a", "না", "<x>"].map(String::from).into();
        let small = words.len();
        words.extend((0..70_000).map(|i| format!("w{i}")));
        for (count, narrow) in [(small, true), (words.len(), false)] {
            let b = entries(&words[..count]);
            let (vocab, end) = Vocab::read(&b, 7, count, |_, w| w == "<x>").expect("reads");
            assert_eq!((b.len(), count), (end, vocab.len()));
            assert_eq!(narrow, matches!(vocab.words, Ids::Narrow(_)));
            for (id, w) in words[..count].iter().enumerate() {
                assert_eq!(Some(w.as_str()), vocab.text(&b, id as u32));
                let own = (id >= small).then_some(id as u32);
                assert!(own.is_none() || own == vocab.word_id(&b, w), "{w}");
            }
            // A word spelled twice is its first id, a piece its last.
            assert_eq!([Some(0), Some(1), Some(7)], ["on", "", "না"].map(|w| vocab.word_id(&b, w)));
            assert_eq!([None, None, None], ["<x>", "o", "##a"].map(|w| vocab.word_id(&b, w)));
            assert_eq!([Some(5), Some(6), None], [(true, "a"), (false, "a"), (true, "b")].map(|(f, r)| vocab.piece_id(&b, f, r)));
            assert!(vocab.has_pieces() && vocab.is_piece(&b, 3) && !vocab.is_piece(&b, 0));
        }
        assert!(Vocab::read(&entries(&words[..3]), 7, 4, |_, _| false).is_none(), "one entry short");
    }

    /// The sort looks at eight bytes first, so the words that agree on them
    /// must still come out by their whole text, and equal ones by id.
    #[test]
    fn words_that_share_their_first_eight_bytes_are_all_found() {
        let words: Vec<String> = [
            "internats", "internationally", "a\0", "international", "internat", "interna", "a", "international", "a\0\0", "internat\0",
            "b", "internats", "আন্তর্জাতিক", "আন্তর্জাল", "\u{2581}internationally", "\u{2581}international", "\u{2581}internationally",
            "##internats", "##internat", "##internat", "##a\0", "##a",
        ]
        .map(String::from)
        .into();
        let b = entries(&words);
        let (vocab, _) = Vocab::read(&b, 7, words.len(), |_, _| false).expect("reads");
        for w in &words {
            let first = words.iter().position(|o| o == w).map(|i| i as u32);
            let last = words.iter().rposition(|o| o == w).map(|i| i as u32);
            if let Some(rest) = w.strip_prefix(PIECE_START) {
                assert_eq!(last, vocab.piece_id(&b, true, rest), "{w:?}");
            } else if let Some(rest) = w.strip_prefix(PIECE_CONT) {
                assert_eq!(last, vocab.piece_id(&b, false, rest), "{w:?}");
            } else {
                assert_eq!(first, vocab.word_id(&b, w), "{w:?}");
            }
        }
        assert_eq!([None, None, None], ["internati", "b\0", "internationall"].map(|w| vocab.word_id(&b, w)));
        // The tables are the ones a plain sort by text then id gives.
        let Ids::Narrow(got) = &vocab.words else { panic!("a small vocabulary") };
        let mut want: Vec<u16> = (0..14).collect();
        want.sort_by(|&x, &y| words[x as usize].as_bytes().cmp(words[y as usize].as_bytes()).then(x.cmp(&y)));
        assert_eq!(want, got[..]);
    }
}
