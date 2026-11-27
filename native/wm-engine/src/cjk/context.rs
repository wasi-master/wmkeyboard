//! Ephemeral evidence from the committed text before the caret.
use std::collections::HashMap;

use super::{dict::ConversionDictionary, han::is_han, ngrams::CjkNgrams};

const WINDOW: usize = 1500;
const MAX_WORD: usize = 16;
const MAX_PHRASE: usize = 8;

#[derive(Default)]
struct Occurrences {
    count: u32,
    decay: f64,
}

impl Occurrences {
    fn add(&mut self, decay: f64) {
        self.count += 1;
        self.decay += decay;
    }

    fn weight(&self) -> f64 {
        self.decay * (1.0 + 0.35 * f64::from(self.count).ln())
    }
}

#[derive(Default)]
struct ReadingNode {
    arcs: HashMap<String, usize>,
    words: Vec<String>,
}

pub struct ContextBias {
    chars: HashMap<char, f64>,
    words: HashMap<String, f64>,
    pairs: HashMap<String, HashMap<String, f64>>,
    phrases: Vec<(String, f64)>,
    readings: Vec<ReadingNode>,
    phrase_weights: HashMap<String, f64>,
}

fn boundary(word: &str) -> bool {
    matches!(
        word,
        "的" | "了" | "是" | "在" | "和" | "着" | "吗" | "嗎" | "也" | "都" | "与" | "與"
    )
}

/// The reading must be unambiguous, or supported by a dictionary entry. Unknown
/// phrases with unresolved polyphones still contribute text and prediction evidence.
fn resolve_syllables<'a>(
    options: &[&'a Vec<String>],
    word: &str,
    dict: &ConversionDictionary,
) -> Option<Vec<&'a str>> {
    if options.iter().all(|readings| readings.len() == 1) {
        return Some(
            options
                .iter()
                .map(|readings| readings[0].as_str())
                .collect(),
        );
    }
    let mut states = vec![(String::new(), Vec::new(), 0..dict.len())];
    for readings in options {
        let mut next = Vec::new();
        for (prefix, path, range) in states {
            for reading in *readings {
                let combined = format!("{prefix}{reading}");
                let sub = dict.prefix_range(&combined, range.clone());
                if sub.is_empty() {
                    continue;
                }
                if next.len() == 32 {
                    return None;
                }
                let mut parts = path.clone();
                parts.push(reading.as_str());
                next.push((combined, parts, sub));
            }
        }
        states = next;
    }
    let mut matches = states.into_iter().filter_map(|(reading, parts, _)| {
        dict.rows_for(&reading)
            .any(|row| dict.word(row) == word)
            .then_some(parts)
    });
    let reading = matches.next()?;
    matches.next().is_none().then_some(reading)
}

impl ContextBias {
    pub fn build(text: &str, dict: &ConversionDictionary, ngrams: &CjkNgrams) -> Self {
        let mut chars = HashMap::<char, Occurrences>::new();
        let mut words = HashMap::<String, Occurrences>::new();
        let mut pairs = HashMap::<String, HashMap<String, Occurrences>>::new();
        let mut phrases = HashMap::<String, Occurrences>::new();

        let mut distance = 0;
        let mut tail = text.len();
        let mut by_distance = Vec::new();
        for (offset, ch) in text.char_indices().rev() {
            if distance + ch.len_utf16() > WINDOW {
                break;
            }
            distance += ch.len_utf16();
            tail = offset;
            by_distance.push((-(distance as f64 - ch.len_utf16() as f64) / 200.0).exp());
        }
        by_distance.reverse();
        let text = &text[tail..];
        let mut decay = by_distance.as_slice();
        for clause in text.split_inclusive(|ch| !is_han(ch)) {
            let count = clause.chars().count();
            let (local_decay, rest) = decay.split_at(count);
            decay = rest;
            let clause = clause.trim_end_matches(|ch| !is_han(ch));
            let mut offsets = Vec::new();
            for (i, (offset, ch)) in clause.char_indices().enumerate() {
                offsets.push(offset);
                chars.entry(ch).or_default().add(local_decay[i]);
            }
            let end = offsets.len();
            offsets.push(clause.len());
            let span = |i: usize, j: usize| &clause[offsets[i]..offsets[j]];
            for i in 0..end {
                for j in i + 1..=end.min(i + MAX_WORD) {
                    let word = span(i, j);
                    if let Some(weight) = words.get_mut(word) {
                        weight.add(local_decay[j - 1]);
                    } else {
                        let mut weight = Occurrences::default();
                        weight.add(local_decay[j - 1]);
                        words.insert(word.to_owned(), weight);
                    }
                }
            }

            // Maximise coverage by known words, using corpus frequency to break competing splits.
            let mut best = vec![0.0; end + 1];
            let mut next = vec![end; end];
            for i in (0..end).rev() {
                next[i] = i + 1;
                best[i] = best[i + 1];
                for j in i + 2..=end.min(i + MAX_PHRASE) {
                    let count = ngrams.unigram(span(i, j));
                    if count <= 0 {
                        continue;
                    }
                    let score = best[j] + (j - i) as f64 + 0.1 * f64::from(count).ln();
                    if score > best[i] {
                        best[i] = score;
                        next[i] = j;
                    }
                }
            }
            let mut tokens = Vec::new();
            let mut start = 0;
            while start < end {
                let stop = next[start];
                tokens.push((start, stop));
                start = stop;
            }
            for (i, &(start, stop)) in tokens.iter().enumerate() {
                let word = span(start, stop);
                if boundary(word) {
                    continue;
                }
                if stop > start + 1 {
                    phrases
                        .entry(word.to_owned())
                        .or_default()
                        .add(local_decay[stop - 1]);
                }
                if i > 0 {
                    let (a, b) = tokens[i - 1];
                    pairs
                        .entry(span(a, b).to_owned())
                        .or_default()
                        .entry(word.to_owned())
                        .or_default()
                        .add(local_decay[stop - 1]);
                }
                let mut singles = stop == start + 1;
                for (lookahead, &(a, b)) in tokens[i + 1..].iter().take(4).enumerate() {
                    if b - start > MAX_PHRASE || boundary(span(a, b)) {
                        break;
                    }
                    singles &= b == a + 1;
                    if lookahead < 2 || singles {
                        phrases
                            .entry(span(start, b).to_owned())
                            .or_default()
                            .add(local_decay[b - 1]);
                    }
                }
            }
        }

        let chars = chars
            .into_iter()
            .map(|(ch, hits)| {
                let count = ngrams.unigram(ch.encode_utf8(&mut [0; 4]));
                let idf = if ch == '一' || boundary(ch.encode_utf8(&mut [0; 4])) {
                    0.05
                } else {
                    (100_000.0 / (f64::from(count) + 1.0)).ln().clamp(0.05, 1.0)
                };
                (ch, hits.weight() * idf)
            })
            .collect();
        let phrase_weights: HashMap<_, _> = phrases
            .into_iter()
            .map(|(word, hits)| (word, hits.weight()))
            .collect();
        let mut phrases: Vec<_> = phrase_weights
            .iter()
            .map(|(word, &weight)| (word.clone(), weight))
            .collect();
        phrases.sort_unstable_by(|a, b| b.1.total_cmp(&a.1).then_with(|| a.0.cmp(&b.0)));
        let mut readings = vec![ReadingNode::default()];
        let characters = dict.context_readings();
        for (word, _) in &phrases {
            let options = word
                .chars()
                .map(|ch| characters.get(&ch))
                .collect::<Option<Vec<_>>>();
            let Some(syllables) =
                options.and_then(|options| resolve_syllables(&options, word, dict))
            else {
                continue;
            };
            let mut node = 0;
            for syllable in syllables {
                node = if let Some(&next) = readings[node].arcs.get(syllable) {
                    next
                } else {
                    let next = readings.len();
                    readings[node].arcs.insert(syllable.to_owned(), next);
                    readings.push(ReadingNode::default());
                    next
                };
            }
            readings[node].words.push(word.clone());
        }
        Self {
            chars,
            words: words
                .into_iter()
                .map(|(word, hits)| (word, hits.weight()))
                .collect(),
            pairs: pairs
                .into_iter()
                .map(|(left, followers)| {
                    (
                        left,
                        followers
                            .into_iter()
                            .map(|(word, hits)| (word, hits.weight()))
                            .collect(),
                    )
                })
                .collect(),
            phrases,
            readings,
            phrase_weights,
        }
    }

    pub(super) fn advance(&self, node: usize, syllable: &str) -> Option<usize> {
        self.readings[node].arcs.get(syllable).copied()
    }

    pub(super) fn words_at(&self, node: usize) -> &[String] {
        &self.readings[node].words
    }

    pub fn is_phrase(&self, word: &str) -> bool {
        self.phrase_weights.contains_key(word)
    }

    pub fn word_bonus(&self, word: &str) -> f64 {
        let exact = self.words.get(word).copied().unwrap_or_default();
        let mut total = 0.0;
        let mut length = 0;
        for ch in word.chars() {
            total += self.chars.get(&ch).copied().unwrap_or_default();
            length += 1;
        }
        let common = if word == "一" || boundary(word) { 0.12 } else { 1.0 };
        let exact_bonus = common * 5.2 * exact.min(12.0).ln_1p();
        exact_bonus + (0.85 * total / f64::from(length.max(1))).min(1.2)
    }

    pub fn pair_bonus(&self, previous: &str, word: &str) -> f64 {
        self.pairs
            .get(previous)
            .and_then(|followers| followers.get(word))
            .map_or(0.0, |weight| 0.85 * weight.min(8.0).ln_1p())
    }

    pub fn previous_word<'a>(&self, tail: &'a str) -> Option<&'a str> {
        tail.char_indices()
            .map(|(offset, _)| &tail[offset..])
            .find(|word| self.pairs.contains_key(*word))
    }

    pub fn predictions(&self, tail: &str, fallback: bool, limit: usize) -> Vec<(String, f64)> {
        let mut offers = HashMap::<&str, f64>::new();
        let mut offer = |word, score: f64| {
            let best = offers.entry(word).or_insert(score);
            *best = best.max(score);
        };
        let offsets: Vec<_> = tail.char_indices().map(|(offset, _)| offset).collect();
        for (i, &offset) in offsets.iter().rev().take(4).enumerate() {
            let prefix = &tail[offset..];
            if boundary(prefix) {
                continue;
            }
            if let Some(followers) = self.pairs.get(prefix) {
                for (word, weight) in followers {
                    offer(word, 0.35 * i as f64 + 0.7 * weight.min(8.0).ln_1p() - 0.35);
                }
            }
            for (phrase, weight) in &self.phrases {
                if let Some(rest) = phrase.strip_prefix(prefix).filter(|rest| !rest.is_empty()) {
                    offer(rest, 0.45 * i as f64 + 0.8 * weight.min(8.0).ln_1p() - 0.45);
                }
            }
        }
        if fallback && offers.is_empty() {
            for (word, weight) in self
                .phrases
                .iter()
                .filter(|(word, _)| !tail.ends_with(word))
                .take(limit)
            {
                offers.insert(word.as_str(), -2.0 + 0.3 * weight.min(8.0).ln_1p());
            }
        }
        let mut ranked: Vec<_> = offers.into_iter().collect();
        ranked.sort_unstable_by(|a, b| b.1.total_cmp(&a.1).then_with(|| a.0.cmp(b.0)));
        ranked
            .into_iter()
            .take(limit)
            .map(|(word, score)| (word.to_owned(), score))
            .collect()
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::cjk::lattice::{decode_input, Input, Opts, UserWords, WordAdjust};

    #[test]
    fn one_occurrence_promotes_exact_and_character_matches() {
        let dict = ConversionDictionary::parse("lang\t朗\t80\nlang\t郎\t100\n");
        let ngrams = CjkNgrams::default();
        let input = Input::options(vec![vec!["lang".into()]], &[4]);
        let learned = |_: &str| None;
        let user = UserWords {
            has_prefix: &|_| false,
            pairs: None,
        };
        let decode = |context_bias| {
            decode_input(
                &input,
                &dict,
                &ngrams,
                &Opts {
                    context_bias,
                    ..Opts::default()
                },
                &learned,
                None,
                None,
                &user,
            )
        };
        assert_eq!(decode(None)[0].text, "郎");
        let bias = ContextBias::build("刚写了朗。", &dict, &ngrams);
        assert_eq!(decode(Some(&bias))[0].text, "朗");
        assert!(bias.word_bonus("朗读") > bias.word_bonus("小说"));
        assert!(bias.word_bonus("朗读") < bias.word_bonus("朗"));
    }

    #[test]
    fn phrase_from_single_characters_covers_the_reading_and_can_complete_a_prefix() {
        let dict = ConversionDictionary::parse("lan\t岚\t100\nzhou\t舟\t100\nzi\t子\t100\n");
        let ngrams = CjkNgrams::default();
        let bias = ContextBias::build("岚舟子。岚", &dict, &ngrams);
        let input = Input::options(
            vec![vec!["lan".into()], vec!["zhou".into()], vec!["zi".into()]],
            &[3, 4, 2],
        );
        let opts = Opts {
            context_bias: Some(&bias),
            coverage_order: true,
            ..Opts::default()
        };
        let user = UserWords {
            has_prefix: &|_| false,
            pairs: None,
        };
        let learned = |_: &str| None;
        let out = decode_input(&input, &dict, &ngrams, &opts, &learned, None, None, &user);
        assert_eq!((out[0].text.as_str(), out[0].consumed), ("岚舟子", 9));
        let mut adjust = WordAdjust::default();
        adjust.blocked.insert("岚舟子".into());
        let blocked = decode_input(
            &input,
            &dict,
            &ngrams,
            &opts,
            &learned,
            Some(&adjust),
            None,
            &user,
        );
        assert!(blocked.iter().all(|candidate| candidate.text != "岚舟子"));
        assert!(bias
            .predictions("岚", false, 4)
            .iter()
            .any(|(word, _)| word == "舟子"));
    }

    #[test]
    fn contextual_phrases_respect_dictionary_supported_polyphones() {
        let dict = ConversionDictionary::parse(
            "zhong\t重\t900\nchong\t重\t100\nqing\t庆\t100\nchongqing\t重庆\t100\n",
        );
        let bias = ContextBias::build("重庆。", &dict, &CjkNgrams::default());
        let matching = bias
            .advance(0, "chong")
            .and_then(|node| bias.advance(node, "qing"))
            .unwrap();
        assert_eq!(bias.words_at(matching), ["重庆"]);
        assert!(bias.advance(0, "zhong").is_none());
    }

    #[test]
    fn dictionary_tokens_provide_pairs_and_do_not_join_across_punctuation() {
        let dict = ConversionDictionary::default();
        let ngrams = CjkNgrams::parse("索尼\t100\n微单\t80\n相机\t50\n");
        let bias = ContextBias::build("索尼微单。相机。索尼", &dict, &ngrams);
        assert!(bias.pair_bonus("索尼", "微单") > 0.0);
        assert_eq!(bias.pair_bonus("微单", "相机"), 0.0);
        assert_eq!(bias.predictions("索尼", false, 4)[0].0, "微单");
    }

    #[test]
    fn repeated_and_recent_hits_weigh_more_and_surrogate_pairs_respect_the_window() {
        let dict = ConversionDictionary::default();
        let ngrams = CjkNgrams::default();
        let bias = ContextBias::build(&format!("野{}山海。海。", " ".repeat(300)), &dict, &ngrams);
        assert!(bias.word_bonus("海") > bias.word_bonus("山"));
        assert!(bias.word_bonus("山") > bias.word_bonus("野"));
        let long = ContextBias::build(&format!("野𠀀{}", "埠".repeat(WINDOW - 1)), &dict, &ngrams);
        assert_eq!(long.word_bonus("野"), 0.0);
        assert_eq!(long.word_bonus("𠀀"), 0.0);
        assert!(long.word_bonus("埠") > 0.0);
    }

    #[test]
    fn compact_double_pinyin_promotes_context_character_over_competing_readings() {
        let dict = ConversionDictionary::parse(
            "cao\t操\t673\ncao\t草\t653\nzhao\t找\t806\nzhao\t照\t739\nzhao\t着\t674\ncui\t脆\t585\nzhui\t追\t700\n",
        );
        let ngrams = CjkNgrams::parse(
            "哪种\t500\n找\t20000\n照\t15000\n着\t50000\n追\t8000\n脆\t4000\n操\t3000\n草\t1000\n",
        );
        let input = Input::options(
            vec![vec![
                "cao".into(),
                "cui".into(),
                "zhao".into(),
                "zhui".into(),
            ]],
            &[2],
        );
        let learned = |_: &str| None;
        let user = UserWords {
            has_prefix: &|_| false,
            pairs: None,
        };
        let bias = ContextBias::build("Bliss 中的草地是哪种", &dict, &ngrams);
        let out = decode_input(
            &input,
            &dict,
            &ngrams,
            &Opts {
                context_bias: Some(&bias),
                coverage_order: true,
                ..Opts::default()
            },
            &learned,
            None,
            Some("哪种"),
            &user,
        );
        assert_eq!((out[0].text.as_str(), out[0].reading.as_str()), ("草", "cao"));
    }

    #[test]
    #[ignore = "manual timing comparison"]
    fn compare_short_and_long_snapshot_cost() {
        use std::{hint::black_box, time::Instant};
        let dict =
            ConversionDictionary::parse("suo\t索\t100\nni\t尼\t100\nwei\t微\t100\ndan\t单\t100\n");
        let ngrams = CjkNgrams::parse("索尼\t100\n微单\t80\n相机\t50\n");
        let short = "索尼微单。量子纠缠。";
        let long = short.repeat(WINDOW.div_ceil(short.chars().count()));
        for text in [short, &long] {
            let start = Instant::now();
            for _ in 0..100 {
                black_box(ContextBias::build(black_box(text), &dict, &ngrams));
            }
            eprintln!(
                "{} UTF-16 units: {:?}/snapshot",
                text.encode_utf16().count().min(WINDOW),
                start.elapsed() / 100
            );
        }
    }
}
