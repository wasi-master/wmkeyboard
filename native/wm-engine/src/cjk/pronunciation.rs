use super::{dict::ConversionDictionary, ngrams::CjkNgrams};
use crate::strict_math;
use std::collections::HashMap;

pub(super) struct Pronunciations(HashMap<char, Vec<(String, f64)>>);

impl Pronunciations {
    pub(super) fn build(dict: &ConversionDictionary, ngrams: &CjkNgrams) -> Self {
        let mut syllables: HashMap<char, Vec<&str>> = HashMap::new();
        for row in 0..dict.len() {
            let mut word = dict.word(row).chars();
            if let (Some(ch), None) = (word.next(), word.next()) {
                let readings = syllables.entry(ch).or_default();
                let reading = dict.reading(row);
                if !readings.contains(&reading) {
                    readings.push(reading);
                }
            }
        }
        let mut words = HashMap::new();
        for row in 0..dict.len() {
            let word = dict.word(row);
            if dict.word_length(row) < 2
                || dict.word_length(row) > 8
                || !word
                    .chars()
                    .any(|ch| syllables.get(&ch).is_some_and(|r| r.len() > 1))
            {
                continue;
            }
            let reading = dict.reading(row);
            words
                .entry(word)
                .and_modify(|previous| {
                    if *previous != Some(reading) {
                        *previous = None;
                    }
                })
                .or_insert(Some(reading));
        }
        let mut counts: HashMap<char, HashMap<&str, i64>> = HashMap::new();
        for (word, reading) in words {
            let Some(reading) = reading else { continue };
            let freq = i64::from(ngrams.unigram(word));
            if freq == 0 {
                continue;
            }
            let chars: Vec<_> = word.chars().collect();
            let mut matched = None;
            if align(&chars, reading, &syllables, &mut Vec::new(), &mut matched) {
                continue;
            }
            for (&ch, s) in chars.iter().zip(matched.into_iter().flatten()) {
                if syllables[&ch].len() > 1 {
                    *counts.entry(ch).or_default().entry(s).or_default() += freq;
                }
            }
        }
        let mut penalties = HashMap::new();
        for (ch, counts) in counts {
            let max = counts.values().copied().max().unwrap_or(0);
            let readings = syllables[&ch]
                .iter()
                .filter_map(|&reading| {
                    // Smooth sparse observations and leave close readings alone.
                    let n = counts.get(reading).copied().unwrap_or(0);
                    let score = strict_math::log((n as f64 + 100.0) / (max as f64 + 100.0));
                    (score < -0.7).then(|| (reading.to_string(), (score + 0.7).max(-5.0)))
                })
                .collect::<Vec<_>>();
            if !readings.is_empty() {
                penalties.insert(ch, readings);
            }
        }
        Self(penalties)
    }

    /// The reading's penalty for a free-standing character. Explicit words
    /// already carry their own spellings and need no character prior.
    pub(super) fn penalty(&self, word: &str, reading: &str) -> f64 {
        let mut chars = word.chars();
        if let (Some(ch), None) = (chars.next(), chars.next()) {
            if let Some(readings) = self.0.get(&ch) {
                return readings
                    .iter()
                    .find(|(s, _)| s == reading)
                    .map_or(0.0, |(_, p)| *p);
            }
        }
        0.0
    }
}

// True means more than one way to align the dictionary spelling to its characters.
fn align<'a>(
    chars: &[char],
    remaining: &str,
    syllables: &HashMap<char, Vec<&'a str>>,
    path: &mut Vec<&'a str>,
    matched: &mut Option<Vec<&'a str>>,
) -> bool {
    let Some((&ch, tail)) = chars.split_first() else {
        if !remaining.is_empty() {
            return false;
        }
        if matched.is_some() {
            return true;
        }
        *matched = Some(path.clone());
        return false;
    };
    for &syllable in syllables.get(&ch).into_iter().flatten() {
        if let Some(rest) = remaining.strip_prefix(syllable) {
            path.push(syllable);
            let ambiguous = align(tail, rest, syllables, path, matched);
            path.pop();
            if ambiguous {
                return true;
            }
        }
    }
    false
}
