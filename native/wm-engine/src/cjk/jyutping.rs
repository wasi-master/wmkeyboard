//! Cantonese Jyutping: the syllable split with tone digits folded into the
//! syllable before them (`JyutpingSyllables`), and lazy pronunciation, 懶音
//! (`JyutpingFuzzy`). Also Yale and Cantonese Pinyin, which spell the same
//! syllables their own way (`CantoneseSpellings`) and convert over the same pack.

use super::lattice::{Arc, Graph};
use super::segment::{parse_inventory, segment, Seg};
use std::collections::{HashMap, HashSet};

/// The bundled toneless inventory.
pub const SYLLABLES: &str =
    include_str!("../../../../app/src/main/assets/dictionaries/jyutping_syllables.txt");

/// Longest toneless syllable (`gwaang`).
const MAX_SYLLABLE: usize = 6;

pub fn bundled_syllables() -> HashSet<String> {
    parse_inventory(SYLLABLES)
}

/// Splits `buffer`, folding a trailing tone digit 1–6 into its syllable's span.
pub fn segment_syllables(buffer: &str, inventory: &HashSet<String>) -> Vec<Seg> {
    segment(buffer, inventory, MAX_SYLLABLE, &|_| false, &|c| {
        ('1'..='6').contains(&c)
    })
}

const INITIAL_GROUPS: [&[&str]; 4] = [&["n", "l"], &["ng", ""], &["z", "j"], &["c", "ch"]];

/// Labialised initials collapsing before a rounded final only.
const LABIAL_MERGERS: [(&str, &str, &str); 2] = [("gw", "g", "o"), ("kw", "k", "o")];

const FINAL_GROUPS: [&[&str]; 18] = [
    &["aan", "aang"],
    &["an", "ang"],
    &["en", "eng"],
    &["in", "ing"],
    &["on", "ong"],
    &["un", "ung"],
    &["aam", "aan"],
    &["am", "an"],
    &["im", "in"],
    &["aak", "aat"],
    &["ak", "at"],
    &["ek", "et"],
    &["ik", "it"],
    &["ok", "ot"],
    &["uk", "ut"],
    &["aap", "aat"],
    &["ap", "at"],
    &["ip", "it"],
];

const INITIALS: [&str; 20] = [
    "ng", "gw", "kw", "ch", "b", "p", "m", "f", "d", "t", "n", "l", "g", "k", "h", "z", "c", "s",
    "j", "w",
];

fn push_unique(out: &mut Vec<String>, s: String) {
    if !out.contains(&s) {
        out.push(s);
    }
}

fn alts(part: &str, groups: &[&[&str]]) -> Vec<String> {
    let mut out = vec![part.to_string()];
    for group in groups {
        if group.contains(&part) {
            for m in *group {
                push_unique(&mut out, m.to_string());
            }
        }
    }
    out
}

/// Every lazy-pronunciation variant of `syllable` the inventory has, itself first.
pub fn lazy_expand(syllable: &str, valid: &HashSet<String>) -> Vec<String> {
    if syllable.is_empty() {
        return Vec::new();
    }
    let initial = INITIALS
        .iter()
        .find(|i| syllable.starts_with(*i))
        .copied()
        .unwrap_or("");
    let fin = &syllable[initial.len()..];
    let mut out = vec![syllable.to_string()];
    for i in alts(initial, &INITIAL_GROUPS) {
        for f in alts(fin, &FINAL_GROUPS) {
            let cand = format!("{i}{f}");
            if !cand.is_empty() && (cand == syllable || valid.contains(&cand)) {
                push_unique(&mut out, cand);
            }
        }
    }
    for (labial, plain, condition) in LABIAL_MERGERS {
        if !fin.starts_with(condition) {
            continue;
        }
        let cand = if initial == labial {
            format!("{plain}{fin}")
        } else if initial == plain {
            format!("{labial}{fin}")
        } else {
            continue;
        };
        if valid.contains(&cand) {
            push_unique(&mut out, cand);
        }
    }
    out
}

/// A Cantonese romanisation typed in place of Jyutping.
#[derive(Clone, Copy, Debug, PartialEq, Eq, Hash)]
pub enum Scheme {
    /// `j` and `ch` for Jyutping's `z` and `c`, `y` for its `j`, `eu` for its
    /// `oe` and `eo`, a bare `a` for an open `aa`. An `h` after the vowel is a
    /// low tone, so 你 is `nei` or `neih`.
    Yale,
    /// 教院拼音, the Education Bureau's: `dz` and `ts` for `z` and `c`, `y` for
    /// the vowel `yu`, `oey` for `eoi`. An entering tone can be 7, 8 or 9.
    CantonesePinyin,
}

const YALE_INITIALS: [(&str, &str); 3] = [("z", "j"), ("c", "ch"), ("j", "y")];
const YALE_FINALS: [(&str, &str); 6] =
    [("oe", "eu"), ("oeng", "eung"), ("oek", "euk"), ("eoi", "eui"), ("eon", "eun"), ("eot", "eut")];
const PINYIN_INITIALS: [(&str, &str); 2] = [("z", "dz"), ("c", "ts")];
const PINYIN_FINALS: [(&str, &str); 6] =
    [("yu", "y"), ("yun", "yn"), ("yut", "yt"), ("eoi", "oey"), ("eon", "oen"), ("eot", "oet")];

fn respelled<'a>(table: &[(&str, &'static str)], part: &'a str) -> &'a str {
    table.iter().find(|row| row.0 == part).map_or(part, |row| row.1)
}

/// Every way `scheme` writes the Jyutping `syllable`, without a tone. The
/// first is the plain one.
pub fn spellings(scheme: Scheme, syllable: &str) -> Vec<String> {
    // INITIALS has `ch` too, which no Jyutping syllable begins with.
    let initial = INITIALS.iter().find(|i| syllable.starts_with(*i)).copied().unwrap_or("");
    let end = &syllable[initial.len()..];
    if scheme == Scheme::CantonesePinyin {
        return vec![format!("{}{}", respelled(&PINYIN_INITIALS, initial), respelled(&PINYIN_FINALS, end))];
    }
    let head = respelled(&YALE_INITIALS, initial);
    let rest = respelled(&YALE_FINALS, end);
    // Yale's y and the vowel yu share a letter: 魚 is `yu`.
    let plain = match rest.strip_prefix('y') {
        Some(rest) if head == "y" => format!("y{rest}"),
        _ => format!("{head}{rest}"),
    };
    let mut out = Vec::new();
    // 媽 is `ma`, though plenty of people type it long.
    if end == "aa" {
        out.push(format!("{head}a"));
    }
    out.push(plain);
    for i in 0..out.len() {
        let spelled = &out[i];
        // After the vowels (`sihk`), or last on a bare nasal (`mh`).
        let at = spelled.rfind(['a', 'e', 'i', 'o', 'u']).map_or(spelled.len(), |v| v + 1);
        let low = format!("{}h{}", &spelled[..at], &spelled[at..]);
        push_unique(&mut out, low);
    }
    out
}

/// The syllables of an inventory by how a scheme spells them. A spelling can
/// be several: Yale's `ma` is both `maa` and `ma`.
#[derive(Clone, Debug)]
pub struct SpellingTable {
    pub scheme: Scheme,
    table: HashMap<String, Vec<String>>,
}

/// The longest spelling there is: Yale's `gwaahng`.
const MAX_SPELLING: usize = 7;
const LAZY_VARIANTS: usize = 2;

/// A spelling from one position, and where it lands with its tone digit.
struct Step<'a> {
    syllables: &'a [String],
    to: usize,
}

impl SpellingTable {
    pub fn new(scheme: Scheme, inventory: &HashSet<String>) -> SpellingTable {
        let mut table: HashMap<String, Vec<String>> = HashMap::with_capacity(inventory.len() * 2);
        let mut syllables: Vec<&String> = inventory.iter().collect();
        syllables.sort();
        for syllable in syllables {
            for spelled in spellings(scheme, syllable) {
                push_unique(table.entry(spelled).or_default(), syllable.clone());
            }
        }
        SpellingTable { scheme, table }
    }

    /// Every way of splitting the longest stretch of `buffer` that splits at
    /// all. A graph and not one split, since Yale's `neihou` is `nei` and
    /// `hou` (你好) as well as `neih` and `ou`, and only the words can tell.
    /// A first syllable still being typed reads as every one it starts. With
    /// `lazy` (the penalty of a merged sound) each syllable is also read as
    /// the ones lazy pronunciation confuses it with.
    pub fn graph(&self, buffer: &str, inventory: &HashSet<String>, lazy: Option<f64>) -> Option<Graph> {
        let letters: Vec<char> = buffer.chars().collect();
        let n = letters.len();
        let steps: Vec<Vec<Step>> = (0..n).map(|from| self.steps(&letters, from)).collect();
        let mut reach = vec![false; n + 1];
        reach[0] = true;
        for i in 0..n {
            if reach[i] {
                steps[i].iter().for_each(|step| reach[step.to] = true);
            }
        }
        let Some(end) = (1..=n).rev().find(|&i| reach[i]) else {
            return self.unfinished(buffer, n);
        };
        // Only a position on a complete split is a node, or the decoder would
        // follow a reading into a dead end.
        let mut to_end = vec![false; end + 1];
        to_end[end] = true;
        for i in (0..end).rev() {
            to_end[i] = steps[i].iter().any(|step| step.to <= end && to_end[step.to]);
        }
        let positions: Vec<usize> = (0..=end).filter(|&i| reach[i] && to_end[i]).collect();
        let node = |at: usize| positions.binary_search(&at).ok();
        let arcs = positions
            .iter()
            .map(|&at| {
                let steps = steps.get(at).filter(|_| at < end).into_iter().flatten();
                steps
                    .filter_map(|step| Some((step, node(step.to)?)))
                    .flat_map(|(step, to)| arcs_for(step, to, inventory, lazy))
                    .collect()
            })
            .collect();
        Some(Graph { consumed: positions, arcs })
    }

    fn steps(&self, letters: &[char], from: usize) -> Vec<Step<'_>> {
        let start = from + letters[from..].iter().take_while(|&&c| c == '\'').count();
        let last_tone = if self.scheme == Scheme::Yale { '6' } else { '9' };
        (start + 1..=letters.len().min(start + MAX_SPELLING))
            .filter_map(|after| {
                let syllables = self.table.get(&String::from_iter(&letters[start..after]))?;
                let toned = letters.get(after).is_some_and(|c| ('1'..=last_tone).contains(c));
                Some(Step { syllables, to: after + usize::from(toned) })
            })
            .collect()
    }

    /// `ch` or `dz` is no syllable yet, and the pack spells them `c` and `z`.
    fn unfinished(&self, buffer: &str, len: usize) -> Option<Graph> {
        if buffer.is_empty() {
            return None;
        }
        let starting = self.table.iter().filter(|(spelled, _)| spelled.starts_with(buffer));
        let mut syllables: Vec<&String> = starting.flat_map(|(_, syllables)| syllables).collect();
        syllables.sort();
        syllables.dedup();
        let arcs: Vec<Arc> = syllables.into_iter().map(|s| Arc::new(1, s.clone(), 0.0)).collect();
        (!arcs.is_empty()).then(|| Graph { consumed: vec![0, len], arcs: vec![arcs, Vec::new()] })
    }
}

fn arcs_for(step: &Step, to: usize, inventory: &HashSet<String>, lazy: Option<f64>) -> Vec<Arc> {
    let mut arcs: Vec<Arc> = step.syllables.iter().map(|s| Arc::new(to, s.clone(), 0.0)).collect();
    let Some(penalty) = lazy else { return arcs };
    // The z and j merger is for Yale's `j` typed on a Jyutping board. Here the
    // scheme has read that key already, so 知 `ji` is not also 二.
    let same_key = |a: &str, b: &str| (a.starts_with('z') && b.starts_with('j')) || (a.starts_with('j') && b.starts_with('z'));
    let mut merged: Vec<String> = Vec::new();
    for syllable in step.syllables {
        let variants = lazy_expand(syllable, inventory).into_iter().filter(|v| v != syllable && !same_key(syllable, v));
        for variant in variants.take(LAZY_VARIANTS).filter(|v| !step.syllables.contains(v)) {
            push_unique(&mut merged, variant);
        }
    }
    arcs.extend(merged.into_iter().map(|variant| Arc { guess: true, ..Arc::new(to, variant, penalty) }));
    arcs
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn tones_fold_and_lazy_mergers() {
        let v = bundled_syllables();
        let segs = segment_syllables("nei5hou2", &v);
        assert_eq!(
            vec![("nei", 4), ("hou", 4)],
            segs.iter()
                .map(|s| (s.syllable.as_str(), s.input_len))
                .collect::<Vec<_>>()
        );
        let lazy = lazy_expand("lei", &v);
        assert_eq!("lei", lazy[0]);
        assert!(lazy.contains(&"nei".to_string()));
        assert!(lazy_expand("gok", &v).contains(&"gwok".to_string()));
        assert!(!lazy_expand("kaa", &v).contains(&"kwaa".to_string()));
    }

    #[test]
    fn yale_spells_initials_and_finals_its_own_way() {
        for (jyutping, yale) in [
            ("zi", "ji"), ("ci", "chi"), ("jat", "yat"), ("jyu", "yu"), ("jyun", "yun"), ("syu", "syu"), ("zyu", "jyu"),
            ("juk", "yuk"), ("hoeng", "heung"), ("seoi", "seui"), ("ceon", "cheun"), ("maa", "ma"), ("baak", "baak"),
            ("gwong", "gwong"),
        ] {
            assert_eq!(yale, spellings(Scheme::Yale, jyutping)[0], "{jyutping}");
        }
        for (jyutping, low) in [
            ("nei", "neih"), ("sik", "sihk"), ("jung", "yuhng"), ("mou", "mouh"), ("maa", "mah"), ("maa", "maa"), ("m", "mh"),
            ("ng", "ngh"),
        ] {
            assert!(spellings(Scheme::Yale, jyutping).contains(&low.to_string()), "{jyutping}");
        }
    }

    #[test]
    fn cantonese_pinyin_spells_initials_and_finals_its_own_way() {
        for (jyutping, pinyin) in [
            ("zi", "dzi"), ("ci", "tsi"), ("jyu", "jy"), ("jyun", "jyn"), ("jyut", "jyt"), ("seoi", "soey"), ("ceon", "tsoen"),
            ("eot", "oet"), ("maa", "maa"), ("hoeng", "hoeng"), ("gwong", "gwong"),
        ] {
            assert_eq!(vec![pinyin], spellings(Scheme::CantonesePinyin, jyutping), "{jyutping}");
        }
    }
}
