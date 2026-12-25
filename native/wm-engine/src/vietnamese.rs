//! What Vietnamese asks of the predictor beyond a word list: the two places
//! a tone may be written, what a syllable may be spelled like, the marked
//! forms of the letters typed, and the slips behind a word that is no
//! syllable. Ports of `VietnameseTones.kt`, `VietnameseOrthography.kt`,
//! `VietnameseForms.kt`, `VietnameseSlips.kt` and `VietnameseToneWords.kt`.
//!
//! The input method itself (Telex, VNI) is the caller's.

use std::collections::{HashMap, HashSet};

use icu_normalizer::{ComposingNormalizerBorrowed, DecomposingNormalizerBorrowed};

use crate::accents;
use crate::fuzzy::{self, EditHabits, TouchModel, WalkSource};
use crate::predict::WordList;
use crate::proximity::KeyProximity;

/// The language whose words take these marks.
pub const LANGUAGE: &str = "vi";

fn small(c: char) -> char {
    c.to_lowercase().next().unwrap_or(c)
}

fn nfc(text: &str) -> String {
    ComposingNormalizerBorrowed::new_nfc().normalize(text).into_owned()
}

fn nfd(text: &str) -> String {
    DecomposingNormalizerBorrowed::new_nfd().normalize(text).into_owned()
}

// --- Where the tone is written ------------------------------------------------

/// Each vowel of the endings oa, oe and uy with no tone, then under the five
/// tones, always in the same order.
const TONE_ROWS: [[char; 6]; 5] = [
    ['o', 'ò', 'ó', 'ỏ', 'õ', 'ọ'],
    ['u', 'ù', 'ú', 'ủ', 'ũ', 'ụ'],
    ['a', 'à', 'á', 'ả', 'ã', 'ạ'],
    ['e', 'è', 'é', 'ẻ', 'ẽ', 'ẹ'],
    ['y', 'ỳ', 'ý', 'ỷ', 'ỹ', 'ỵ'],
];

/// The onsets a syllable ending in one of the three can open with, and none
/// at all.
const TONE_ONSETS: [&str; 22] = [
    "", "b", "c", "ch", "d", "đ", "g", "h", "kh", "l", "m", "n", "ng", "nh", "ph", "r", "s", "t", "th", "tr", "v",
    "x",
];

/// `c`'s row and tone in [`TONE_ROWS`].
fn cell(c: char) -> Option<(usize, usize)> {
    let c = small(c);
    TONE_ROWS.iter().enumerate().find_map(|(row, letters)| Some((row, letters.iter().position(|&l| l == c)?)))
}

/// The two cells of the syllable ending at `at`, when it is one the styles
/// spell differently.
fn ends_differently(text: &[char], at: usize) -> Option<((usize, usize), (usize, usize))> {
    let second = cell(text[at])?;
    if text.get(at + 1).is_some_and(|c| c.is_alphabetic()) {
        return None;
    }
    let first = cell(text[at - 1])?;
    let rhyme = matches!((first.0, second.0), (0, 2) | (0, 3) | (1, 4));
    if !rhyme || (first.1 == 0) == (second.1 == 0) {
        return None;
    }
    let start = text[..at - 1].iter().rposition(|c| !c.is_alphabetic()).map_or(0, |i| i + 1);
    let onset: String = text[start..at - 1].iter().map(|&c| small(c)).collect();
    TONE_ONSETS.contains(&onset.as_str()).then_some((first, second))
}

/// `text` with each syllable the two styles differ on spelled in the `old`
/// one (hòa, khỏe, thúy) or the new one (hoà, khoẻ, thuý), in the case it is
/// in. Only whole Vietnamese syllables are moved, so a name such as Zoé keeps
/// its é. NFC in, NFC out.
pub fn place_tones(text: &str, old: bool) -> String {
    let mut chars: Vec<char> = text.chars().collect();
    let letter = |row: usize, tone: usize, like: char| {
        let c = TONE_ROWS[row][tone];
        if like.is_uppercase() { c.to_uppercase().next().unwrap_or(c) } else { c }
    };
    for at in 1..chars.len() {
        let Some((first, second)) = ends_differently(&chars, at) else {
            continue;
        };
        if (first.1 != 0) == old {
            continue;
        }
        let tone = first.1.max(second.1);
        chars[at - 1] = letter(first.0, if old { tone } else { 0 }, chars[at - 1]);
        chars[at] = letter(second.0, if old { 0 } else { tone }, chars[at]);
    }
    chars.into_iter().collect()
}

/// Whether `word` is written in the old style, or `None` when both styles
/// write it alike.
pub fn is_old_style(word: &str) -> Option<bool> {
    let chars: Vec<char> = word.chars().collect();
    if chars.len() < 2 {
        return None;
    }
    ends_differently(&chars, chars.len() - 1).map(|(first, _)| first.1 != 0)
}

/// `word` in the style it is not written in, or `None` when both styles write
/// it alike.
pub fn other_tone_style(word: &str) -> Option<String> {
    is_old_style(word).map(|old| place_tones(word, !old))
}

/// `list` with both spellings of each word the two styles write differently,
/// at the larger of their counts. Lists mix the styles: the downloadable one
/// has hòa 3,490 times and hoà 101, so a word typed in the style its list
/// uses less was ranked as a rare word or was no word.
/// [`crate::predict::Predictor::old_tone_style`] picks the one to offer.
/// Rewrites the list, so it belongs where the list is loaded.
pub fn with_both_tone_styles(list: WordList) -> WordList {
    let twins = tone_twins(|word| list.frequency_of(word));
    if twins.is_empty() {
        return list;
    }
    let respelled: HashSet<&str> = twins.iter().map(|(word, _)| word.as_str()).collect();
    let mut entries = list.dict().entries();
    entries.retain(|(word, _)| !respelled.contains(word.as_str()));
    entries.extend(twins.iter().cloned());
    WordList::of(&entries)
}

/// Everyday spoken words the downloadable list is missing, or counts so low
/// that its size cap or its noise floor drops them: it is counted on written,
/// mostly northern text, so *tui* or *rứa* was never offered. The counts sit
/// well under the standard words a reading would compete with. The phone's
/// `RegionalWords.kt`. First the ones said constantly where they are said at
/// all.
const REGIONAL_COMMON: (&str, i32) = (
    "mô tê răng rứa chừ ni nớ mần mạ mi tui hông hổng nầy mầy vầy ổng bả ảnh trển nhiêu má tía thiệt xài bự vô lẹ",
    300,
);
const REGIONAL_FAMILIAR: (&str, i32) = (
    "nác mệ bọ eng choa tau hỉ nỏ cươi trốc tru ngái rú chộ đọi gấy cấy mụ hung bây \
     nghen hén nè hen dìa dô dzô dzậy ngoải trỏng bển hổm nẫy xạo rầu dĩa mền mùng hột bắp \
     xỉu quẹo nhậu kiếng chớ nhứt hường cưng ghe xuồng giỡn bịnh ưng ráng dòm ngó dóc rớt mướn mập",
    90,
);

/// `list` with the regional words beside it; one it counts higher keeps its
/// own count. For the list the user downloaded, before
/// [`with_both_tone_styles`], where the list is loaded: it is rewritten.
pub fn with_regional_words(list: WordList) -> WordList {
    let mut entries = list.dict().entries();
    for (words, count) in [REGIONAL_COMMON, REGIONAL_FAMILIAR] {
        entries.extend(words.split_whitespace().map(|word| (word.to_string(), count)));
    }
    WordList::of(&entries)
}

/// The spellings `count` has less often than their other one, under the other
/// one's count.
pub(crate) fn tone_twins(count: impl Fn(&str) -> i32) -> Vec<(String, i32)> {
    let mut entries = Vec::new();
    for onset in TONE_ONSETS {
        for (first, second) in [(0, 2), (0, 3), (1, 4)] {
            for tone in 1..6 {
                let new = format!("{onset}{}{}", TONE_ROWS[first][0], TONE_ROWS[second][tone]);
                let old = format!("{onset}{}{}", TONE_ROWS[first][tone], TONE_ROWS[second][0]);
                let (n, o) = (count(&new), count(&old));
                if n > o {
                    entries.push((old, n));
                } else if o > n {
                    entries.push((new, o));
                }
            }
        }
    }
    entries
}

// --- What a syllable is spelled with -------------------------------------------

const ONSETS: [&str; 28] = [
    "", "b", "c", "ch", "d", "đ", "g", "gh", "gi", "h", "k", "kh", "l", "m", "n", "ng", "ngh", "nh", "p", "ph", "qu",
    "r", "s", "t", "th", "tr", "v", "x",
];
const CODAS: [&str; 9] = ["", "c", "ch", "m", "n", "ng", "nh", "p", "t"];
/// A syllable that ends in one of these can only carry sắc or nặng.
const STOP_CODAS: [&str; 4] = ["c", "ch", "p", "t"];
/// Every vowel nucleus, written without its tone.
#[rustfmt::skip]
const NUCLEI: [&str; 56] = [
    "a", "ă", "â", "e", "ê", "i", "o", "ô", "ơ", "u", "ư", "y",
    "ai", "ao", "au", "ay", "ây", "âu",
    "eo", "êu",
    "ia", "iê", "iu", "iêu",
    "oa", "oai", "oay", "oă", "oe", "oeo", "oi", "oo", "ôi", "ơi",
    "ua", "uâ", "uay", "uây", "uô", "uôi", "uơ", "uê", "ui", "uy", "uya",
    "uyê", "uyu",
    "ưa", "ươ", "ưi", "ưu", "ươi", "ươu",
    "ya", "yê", "yêu",
];

/// The codas each nucleus that can be closed takes. `nh` and `ch` follow only
/// `a`, `ê`, `i` and the glides that end on them, and `ng` never follows `ê`,
/// `i` or `y`: `anh` and `ông` are words, `ônh` and `cùnh` one key out. A
/// nucleus with no row here is left alone.
#[rustfmt::skip]
const CODAS_OF: [(&str, &[&str]); 24] = [
    ("a", &["c", "ch", "m", "n", "ng", "nh", "p", "t"]),
    ("ă", &["c", "m", "n", "ng", "p", "t"]),
    ("â", &["c", "m", "n", "ng", "p", "t"]),
    ("e", &["c", "m", "n", "ng", "p", "t"]),
    ("ê", &["ch", "m", "n", "nh", "p", "t"]),
    ("i", &["c", "ch", "m", "n", "nh", "p", "t"]),
    ("o", &["c", "m", "n", "ng", "p", "t"]),
    ("ô", &["c", "m", "n", "ng", "p", "t"]),
    ("ơ", &["m", "n", "p", "t"]),
    ("u", &["c", "m", "n", "ng", "p", "t"]),
    ("ư", &["c", "m", "n", "ng", "t"]),
    ("y", &["p", "t"]),
    ("iê", &["c", "m", "n", "ng", "p", "t"]),
    ("yê", &["m", "n", "ng", "t"]),
    ("oa", &["c", "ch", "m", "n", "ng", "nh", "p", "t"]),
    ("oă", &["c", "m", "n", "ng", "p", "t"]),
    ("oe", &["m", "n", "ng", "t"]),
    ("oo", &["c", "n", "ng"]),
    ("uâ", &["n", "ng", "t"]),
    ("uê", &["ch", "n", "nh"]),
    ("uô", &["c", "m", "n", "ng", "t"]),
    ("ươ", &["c", "m", "n", "ng", "p", "t"]),
    ("uy", &["ch", "n", "nh", "p", "t"]),
    ("uyê", &["n", "t"]),
];

/// Words the tables refuse that are words all the same.
const EXCEPTIONS: [&str; 2] = ["gen", "huyênh"];
/// The codas of the `i` a bare `gi` swallows: gìn, gin, gích, gíp. `gìm` is
/// ghìm.
const GI_CODAS: [&str; 6] = ["", "c", "ch", "n", "p", "t"];
/// The onsets the open nucleus `uơ` may follow: huơ, quơ and thuở.
const UO_ONSETS: [&str; 7] = ["", "c", "h", "k", "kh", "qu", "th"];
/// Longest first, so `ngh` is not read as `ng`.
const LONG_ONSETS: [&str; 11] = ["ngh", "ng", "nh", "ch", "gh", "kh", "ph", "th", "tr", "qu", "gi"];
const LONG_CODAS: [&str; 3] = ["ng", "nh", "ch"];

const ACUTE: char = '\u{301}';
const DOT: char = '\u{323}';

/// Whether `c` is one of the five tones as a combining mark.
fn is_tone(c: char) -> bool {
    matches!(c, ACUTE | DOT | '\u{300}' | '\u{309}' | '\u{303}')
}

/// A word split into the parts a syllable has, its letters written without
/// the tone.
struct Parts {
    onset: String,
    nucleus: String,
    coda: String,
    tone: Option<char>,
}

fn is_nucleus(part: &str) -> bool {
    NUCLEI.contains(&part)
}

/// Whether `part` is a nucleus with marks still to come: `uo` for `ươ`.
fn is_bare_nucleus(part: &str) -> bool {
    let bare = |c: char| match c {
        'ă' | 'â' => 'a',
        'ê' => 'e',
        'ô' | 'ơ' => 'o',
        'ư' => 'u',
        _ => c,
    };
    NUCLEI.iter().any(|whole| {
        whole.chars().count() == part.chars().count()
            && part.chars().zip(whole.chars()).all(|(p, w)| p == w || p == bare(w))
    })
}

/// `word`, trimmed and in lower case, split into its parts when each of them
/// is one Vietnamese has, by `nucleus` for its vowels. Whether they go
/// together is another question ([`is_syllable`]).
fn parts_of(word: &str, nucleus_ok: fn(&str) -> bool) -> Option<Parts> {
    // A tone is a property of the whole syllable, so the tables are written
    // without it.
    let mut tone = None;
    let mut bare = String::with_capacity(word.len());
    for c in nfd(word).chars() {
        if !is_tone(c) {
            bare.push(c);
        } else if tone.replace(c).is_some() {
            // Two tones on one syllable is not a syllable.
            return None;
        }
    }
    let base = nfc(&bare);
    let first = base.chars().next()?;
    let onset = match LONG_ONSETS.iter().find(|o| base.starts_with(**o)) {
        // `gi` is the onset before another vowel (gió), but in `gì` and `gìn`
        // the i is the nucleus and the onset a bare g.
        Some(&"gi") if !base.chars().nth(2).is_some_and(|c| "aeiouyăâêôơư".contains(c)) => "g",
        Some(o) => o,
        None if "bcdđghklmnpqrstvx".contains(first) => &base[..first.len_utf8()],
        None => "",
    };
    let rest = &base[onset.len()..];
    let last = rest.chars().next_back()?;
    let coda = match LONG_CODAS.iter().find(|c| rest.ends_with(**c)) {
        Some(c) => c,
        None if "cmnpt".contains(last) => &rest[rest.len() - 1..],
        None => "",
    };
    let nucleus = &rest[..rest.len() - coda.len()];
    if nucleus.is_empty() || !ONSETS.contains(&onset) || !CODAS.contains(&coda) || !nucleus_ok(nucleus) {
        return None;
    }
    Some(Parts { onset: onset.into(), nucleus: nucleus.into(), coda: coda.into(), tone })
}

/// Whether `word` could be one Vietnamese syllable: a shape test, not a word
/// test. `ônh` fails because no rhyme in ô ends nh, while `mèo` passes
/// whether or not any list has heard of it.
pub fn is_syllable(word: &str) -> bool {
    let clean = nfc(&word.trim().to_lowercase());
    let Some(parts) = parts_of(&clean, is_nucleus) else {
        return false;
    };
    if EXCEPTIONS.contains(&clean.as_str()) {
        return true;
    }
    if parts.nucleus == "uơ" && (!UO_ONSETS.contains(&parts.onset.as_str()) || !parts.coda.is_empty()) {
        return false;
    }
    onset_fits(&parts) && takes_coda(&parts, !has_mark(&clean)) && tone_fits(&parts)
}

/// Sắc and nặng are the only tones a stop can carry.
fn tone_fits(parts: &Parts) -> bool {
    !STOP_CODAS.contains(&parts.coda.as_str()) || matches!(parts.tone, None | Some(ACUTE | DOT))
}

/// Whether the onset is written the way its vowel asks for: before i, e and ê
/// the sounds of g and ng are written gh and ngh, and nowhere else. A g in
/// front of an i is the onset `gi` with the vowel swallowed, as long as the
/// rhyme is one it has ([`GI_CODAS`]).
fn onset_fits(parts: &Parts) -> bool {
    let front = parts.nucleus.starts_with(['i', 'e', 'ê']);
    let y = parts.nucleus.starts_with('y');
    match parts.onset.as_str() {
        "gh" => front,
        "ngh" => front || y,
        "ng" => !front && !y,
        "g" => !front || (parts.nucleus == "i" && GI_CODAS.contains(&parts.coda.as_str())),
        _ => true,
    }
}

/// Whether a syllable may close the way `parts` does ([`CODAS_OF`]). `gi`
/// swallows the i of iê (giếng) and `qu` the u of uy (quỳnh). In a word with
/// no mark at all an e may be the ê the user left off.
fn takes_coda(parts: &Parts, unmarked: bool) -> bool {
    let coda = parts.coda.as_str();
    let nucleus = parts.nucleus.as_str();
    let rhyme = match (parts.onset.as_str(), nucleus) {
        ("gi", "ê" | "e") => "iê",
        ("qu", "y") => "uy",
        _ => nucleus,
    };
    let of = |n: &str| CODAS_OF.iter().find(|(row, _)| *row == n).map(|(_, codas)| *codas);
    coda.is_empty()
        || of(rhyme).is_none_or(|codas| codas.contains(&coda))
        || (rhyme != nucleus && of(nucleus).is_some_and(|codas| codas.contains(&coda)))
        || (unmarked && nucleus == "e" && of("ê").is_some_and(|codas| codas.contains(&coda)))
}

/// Whether `word` carries a mark Vietnamese has and Latin text does not.
fn has_mark(word: &str) -> bool {
    nfd(word).chars().any(is_tone) || word.chars().any(|c| "ăâêôơưđĂÂÊÔƠƯĐ".contains(c))
}

/// Whether `word` is Vietnamese that went wrong at a key, rather than another
/// spelling of something: it has a mark the keyboard made, it is no syllable,
/// and every part of it is one Vietnamese has. `ônh`, `ngiêng`, `càc`, and
/// `đuòng`, whose tone says the marks under it were left off by mistake. Not
/// `fải`, `khôg` or `đkm`, which are written that way on purpose, and not
/// `đuong`, which may be somebody who types đ and no other mark.
pub fn is_slip(word: &str) -> bool {
    let clean = nfc(&word.trim().to_lowercase());
    if !has_mark(&clean) || is_syllable(&clean) {
        return false;
    }
    parts_of(&clean, is_nucleus).is_some()
        || parts_of(&clean, is_bare_nucleus).is_some_and(|parts| parts.tone.is_some())
}

/// `word` with its onset spelled the way its vowel asks for and every other
/// letter kept, in lower case: nghiêng for `ngiêng`, gà for `ghà`. `None`
/// when the onset is right, or when that still leaves no syllable.
pub fn respelled(word: &str) -> Option<String> {
    let clean = nfc(&word.trim().to_lowercase());
    let parts = parts_of(&clean, is_nucleus)?;
    if onset_fits(&parts) {
        return None;
    }
    let onset = match parts.onset.as_str() {
        bare @ ("g" | "ng") => format!("{bare}h"),
        long => long[..long.len() - 1].to_string(),
    };
    // Counted in letters: `ǵe` has a tone on its onset, so the letter is not
    // the one the parts hold.
    let rest: String = clean.chars().skip(parts.onset.chars().count()).collect();
    Some(onset + &rest).filter(|w| is_syllable(w))
}

/// `word` under each tone its stop coda can carry, in lower case, when it has
/// one it cannot: các and cạc for `càc`. Empty otherwise.
pub fn retoned(word: &str) -> Vec<String> {
    let clean = nfc(&word.trim().to_lowercase());
    let Some(parts) = parts_of(&clean, is_nucleus) else {
        return Vec::new();
    };
    let Some(tone) = parts.tone.filter(|_| !tone_fits(&parts)) else {
        return Vec::new();
    };
    let letters = nfd(&clean);
    [ACUTE, DOT]
        .into_iter()
        .map(|t| {
            let retoned: String = letters.chars().map(|c| if c == tone { t } else { c }).collect();
            nfc(&retoned)
        })
        .filter(|w| is_syllable(w))
        .collect()
}

// --- The marked forms of the letters typed --------------------------------------

/// Longer than any syllable (`nghiêng`), so anything past it is not one.
const MAX_LENGTH: usize = 7;

/// Each letter with no tone, then the same letter under the five tones.
const ROWS: [&str; 12] = [
    "aáàảãạ", "ăắằẳẵặ", "âấầẩẫậ", "eéèẻẽẹ", "êếềểễệ", "iíìỉĩị", "oóòỏõọ", "ôốồổỗộ", "ơớờởỡợ", "uúùủũụ", "ưứừửữự",
    "yýỳỷỹỵ",
];

/// The row `c` is in and its place there, or `None` for a consonant.
fn row_of(c: char) -> Option<(usize, usize)> {
    ROWS.iter().enumerate().find_map(|(row, letters)| Some((row, letters.chars().position(|l| l == c)?)))
}

/// The letters `c` may stand for, and whether each has a tone. In a word that
/// already has its tone only a hat or a horn can still be missing, so every
/// letter keeps the tone it has, or its lack of one.
fn options_for(c: char, toned: bool) -> Vec<(char, bool)> {
    if c == 'd' {
        return vec![('d', false), ('đ', false)];
    }
    let Some((row, tone)) = row_of(c) else {
        return vec![(c, false)];
    };
    // The bare letters come in a hat or a horn as well.
    let family = match row {
        0 => 0..3,
        3 => 3..5,
        6 => 6..9,
        9 => 9..11,
        own => own..own + 1,
    };
    family
        .flat_map(|r| ROWS[r].chars().enumerate())
        .filter(|&(t, _)| !toned || t == tone)
        .map(|(t, letter)| (letter, t > 0))
        .collect()
}

/// The listed words `typed` (lower case, composed) could be with more marks
/// on it and no more letters, `typed` itself among them when a list has it,
/// each with its best score over `sources`: `ban` is bản, bán, bạn, bắn, bàn
/// and ban. A mark that was typed stays; a letter without a hat or a horn can
/// take one, and a word without a tone can take that. Empty for anything that
/// could not be one syllable.
pub fn forms(typed: &str, sources: &[&WordList]) -> HashMap<String, f64> {
    let sources: Vec<WalkSource> = sources.iter().map(|list| list.source(1.0)).collect();
    forms_in(typed, &sources)
}

pub(crate) fn forms_in(typed: &str, sources: &[WalkSource<'_>]) -> HashMap<String, f64> {
    let letters: Vec<char> = typed.chars().collect();
    let mut found = HashMap::new();
    if letters.is_empty() || letters.len() > MAX_LENGTH || letters.iter().all(|&c| row_of(c).is_none()) {
        return found;
    }
    let toned = letters.iter().any(|&c| row_of(c).is_some_and(|(_, tone)| tone > 0));
    let options: Vec<Vec<(char, bool)>> = letters.iter().map(|&c| options_for(c, toned)).collect();
    for source in sources {
        let walk = FormWalk { letters: &letters, options: &options, source };
        walk.descend(source.walker.root(), &mut String::new(), (0, 0, false), &mut found);
    }
    found
}

struct FormWalk<'a> {
    letters: &'a [char],
    options: &'a [Vec<(char, bool)>],
    source: &'a WalkSource<'a>,
}

impl FormWalk<'_> {
    /// `state` is how many letters are placed, how many of them differ from
    /// what was typed, and whether one carries a tone.
    fn descend(
        &self,
        node: u32,
        path: &mut String,
        state: (usize, usize, bool),
        found: &mut HashMap<String, f64>,
    ) {
        let (at, changed, toned) = state;
        let walker = self.source.walker;
        let Some(options) = self.options.get(at) else {
            if walker.is_word(node) {
                let lift = self.source.log_weight + self.source.scale.ln1p(walker.frequency(node));
                // Each letter that differs is priced as the walk prices an
                // accent.
                let score = lift - changed as f64 * fuzzy::cost_accent();
                let best = found.entry(path.clone()).or_insert(score);
                *best = best.max(score);
            }
            return;
        };
        for &(letter, tone) in options {
            // One syllable carries one tone.
            if toned && tone {
                continue;
            }
            let Some(next) = u16::try_from(letter as u32).ok().and_then(|label| walker.child(node, label)) else {
                continue;
            };
            path.push(letter);
            let step = (at + 1, changed + usize::from(letter != self.letters[at]), toned || tone);
            self.descend(next, path, step, found);
            path.pop();
        }
    }
}

/// Whether `word` is spelled the way Vietnamese spells, each part between its
/// spaces one syllable: an onset Vietnamese has, one run of vowels, and an
/// ending it allows. The shape only, marks off, so `vau` passes, while
/// `vault`, `Vaughan`, `Vauban` and `email` do not: the downloaded list is
/// counted from web text and holds the names and loanwords that text quotes.
pub fn spells_vietnamese(word: &str) -> bool {
    !word.is_empty() && word.split(' ').all(is_syllable_shape)
}

fn is_syllable_shape(part: &str) -> bool {
    let mut bare = String::with_capacity(part.len());
    for c in part.chars() {
        let c = u16::try_from(small(c) as u32).map_or(0, accents::bare);
        match u8::try_from(c) {
            Ok(b @ b'a'..=b'z') => bare.push(b as char),
            _ => return false,
        }
    }
    if bare.is_empty() || bare.len() > MAX_LENGTH {
        return false;
    }
    // `uyê`, `ươi`: no syllable runs more vowels together.
    let rhyme_fits = |rest: &str| {
        let coda = rest.trim_start_matches(['a', 'e', 'i', 'o', 'u', 'y']);
        (1..=3).contains(&(rest.len() - coda.len())) && CODAS.contains(&coda)
    };
    // Every onset that fits is tried, and none at all: `gi` is the onset of
    // giá and the whole of gì, which is g and a vowel.
    ONSETS.iter().filter_map(|onset| bare.strip_prefix(onset)).any(rhyme_fits)
}

// --- The slips behind a word that is no syllable ----------------------------------

/// The keys behind a composed Vietnamese word, and what the engine needs of
/// the input method to read them another way.
pub struct VietnameseKeys<'a> {
    /// The buffer as typed: `ngieeng` behind `ngiêng`.
    pub keys: &'a str,
    /// The word a buffer composes.
    pub compose: &'a dyn Fn(&str) -> String,
}

/// Longer than the keys of any syllable with a correction or two in them
/// (`nghieengsf`).
const MAX_KEYS: usize = 14;
/// Fewer keys than this leave too much room: one slip in two keys reaches
/// half the syllables.
const MIN_KEYS: usize = 3;

/// The syllables one slip away from `keys`, each with the price of its
/// cheapest slip, on the walk's own scale: a key beside the one meant, a key
/// too many, or two in the wrong order.
///
/// Read from the keys and not from the word they made, because that is where
/// the finger was: a mark is a key of its own, so one wrong key can change a
/// letter, a mark or both. f and j are not neighbours, so no slip is ever
/// read as à for ạ.
///
/// `taps` is where each key's tap landed, when there is one for every key,
/// and prices a neighbour by how far the tap leaned towards it. `habits`
/// makes the slips this hand has shown itself to make cheaper. Whether a word
/// is one anybody uses is not asked here.
pub fn slip_readings(
    keys: &VietnameseKeys<'_>,
    proximity: &KeyProximity,
    touch: Option<(&TouchModel, &[Option<(f32, f32)>])>,
    habits: &dyn EditHabits,
) -> HashMap<String, f64> {
    let typed: Vec<char> = keys.keys.to_lowercase().chars().collect();
    let mut found: HashMap<String, f64> = HashMap::new();
    if !(MIN_KEYS..=MAX_KEYS).contains(&typed.len()) {
        return found;
    }
    let unit = |c: char| u16::try_from(c as u32).unwrap_or(0);
    let own = (keys.compose)(&typed.iter().collect::<String>());
    // Many slips spell the same word: composed once, and asked about once.
    let mut tried: HashMap<String, Option<String>> = HashMap::new();
    let mut consider = |slip: String, cost: f64| {
        let word = tried.entry(slip).or_insert_with_key(|slip| {
            Some((keys.compose)(slip)).filter(|word| *word != own && is_syllable(word))
        });
        if let Some(word) = word {
            let best = found.entry(word.clone()).or_insert(cost);
            *best = best.min(cost);
        }
    };
    let taps = touch.filter(|(_, taps)| taps.len() == typed.len());
    for (i, &c) in typed.iter().enumerate() {
        for &meant in proximity.neighbors_of(unit(c)) {
            let Some(letter) = char::from_u32(u32::from(meant)).filter(|&l| l != c) else {
                continue;
            };
            let tap = taps.and_then(|(model, taps)| Some((model, taps[i]?)));
            let price = neighbour_cost(unit(c), meant, tap);
            let mut slip = typed.clone();
            slip[i] = letter;
            consider(slip.into_iter().collect(), fuzzy::discounted(price, habits.substitution(unit(c), meant)));
        }
    }
    for (i, &c) in typed.iter().enumerate() {
        let doubled = (i > 0 && typed[i - 1] == c) || typed.get(i + 1) == Some(&c);
        let price = if doubled { fuzzy::cost_delete_doubled() } else { fuzzy::cost_deletion() };
        let mut slip = typed.clone();
        slip.remove(i);
        consider(slip.into_iter().collect(), fuzzy::discounted(price, habits.deletion(unit(c))));
    }
    for i in 0..typed.len() - 1 {
        if typed[i] == typed[i + 1] {
            continue;
        }
        let price = if proximity.same_hand(unit(typed[i]), unit(typed[i + 1])) {
            fuzzy::cost_transposition_same_hand()
        } else {
            fuzzy::cost_transposition()
        };
        let mut slip = typed.clone();
        slip.swap(i, i + 1);
        consider(slip.into_iter().collect(), price);
    }
    found
}

/// The walk's substitution price for a key beside the one meant.
fn neighbour_cost(typed: u16, meant: u16, tap: Option<(&TouchModel, (f32, f32))>) -> f64 {
    let near = fuzzy::cost_sub_adjacent();
    match tap {
        Some((model, point)) if model.knows(typed) && model.knows(meant) => {
            let gap = model.log_likelihood(point, typed) - model.log_likelihood(point, meant);
            near + gap.clamp(0.0, fuzzy::cost_sub_far() - near)
        }
        _ => near,
    }
}

#[cfg(test)]
pub(crate) mod tests {
    use super::*;

    /// A small Telex, enough for the words in these tests: the phone's is in
    /// `core:input`, and the caller of the engine brings its own.
    pub(crate) fn telex(keys: &str) -> String {
        let mut word: Vec<char> = Vec::new();
        let mut tone = None;
        let twin = |c: char, w: bool| match (small(c), w) {
            ('a', false) => 'â',
            ('e', false) => 'ê',
            ('o', false) => 'ô',
            ('a', true) => 'ă',
            ('o', true) => 'ơ',
            ('u', true) => 'ư',
            ('d', false) => 'đ',
            _ => c,
        };
        let like = |c: char, model: char| if model.is_uppercase() { c.to_uppercase().next().unwrap() } else { c };
        for key in keys.chars() {
            let k = small(key);
            let vowels = word.iter().any(|c| row_of(small(*c)).is_some());
            let mark = match k {
                's' => 1,
                'f' => 2,
                'r' => 3,
                'x' => 4,
                'j' => 5,
                _ => 0,
            };
            if mark > 0 && vowels {
                tone = Some(mark);
            } else if let Some(at) =
                word.iter().rposition(|&c| small(c) == k).filter(|_| "aeod".contains(k))
            {
                word[at] = like(twin(word[at], false), word[at]);
            } else if k == 'w' && vowels {
                let at = word.iter().rposition(|&c| twin(c, true) != c).unwrap_or(0);
                if at > 0 && small(word[at]) == 'o' && small(word[at - 1]) == 'u' {
                    word[at - 1] = like('ư', word[at - 1]);
                }
                word[at] = like(twin(word[at], true), word[at]);
            } else {
                word.push(key);
            }
        }
        let Some(tone) = tone else {
            return word.into_iter().collect();
        };
        let base: String = word.iter().map(|&c| small(c)).collect();
        let skip = if base.starts_with("qu") || (base.starts_with("gi") && word.len() > 2 && row_of(small(word[2])).is_some()) { 2 } else { 0 };
        let at: Vec<usize> = (skip..word.len()).filter(|&i| row_of(small(word[i])).is_some()).collect();
        let marked = at.iter().rev().find(|&&i| "ăâêôơư".contains(small(word[i])));
        let place = match (marked, at.as_slice()) {
            (Some(&i), _) => i,
            (None, &[.., before, last]) if last + 1 == word.len() && !matches!((small(word[before]), small(word[last])), ('o', 'a' | 'e') | ('u', 'y')) => before,
            (None, &[.., last]) => last,
            (None, &[]) => return word.into_iter().collect(),
        };
        let (row, _) = row_of(small(word[place])).unwrap();
        word[place] = like(ROWS[row].chars().nth(tone).unwrap(), word[place]);
        word.into_iter().collect()
    }

    const TELEX: &dyn Fn(&str) -> String = &telex;

    fn words() -> WordList {
        WordList::of(&[
            ("bằng", 27_739), ("bản", 6_381), ("bán", 5_756), ("bạn", 3_944), ("ban", 1_574), ("bận", 82),
            ("nước", 9_000), ("đường", 5_500), ("đuông", 2),
        ])
    }

    fn keys_of(typed: &str) -> Vec<String> {
        let mut found: Vec<String> = forms(typed, &[&words()]).into_keys().collect();
        found.sort();
        found
    }

    #[test]
    fn a_tone_moves_between_the_two_styles() {
        for (new, old) in [("hoà", "hòa"), ("khoẻ", "khỏe"), ("thuý", "thúy"), ("Thuỷ", "Thủy"), ("oà", "òa"), ("HOÀ BÌNH", "HÒA BÌNH")] {
            assert_eq!(new, place_tones(old, false));
            assert_eq!(old, place_tones(new, true));
            assert_eq!(new, place_tones(new, false));
        }
        assert_eq!(Some("hòa".to_string()), other_tone_style("hoà"));
        assert_eq!(Some(true), is_old_style("thủy"));
        // Written alike in both: closed, three vowels, a marked vowel, `qu`.
        for word in ["hoàn", "ngoài", "thuở", "quý", "hoa", "Zoé", "a", ""] {
            assert_eq!(None, other_tone_style(word), "{word}");
            assert_eq!(word, place_tones(word, true));
        }
    }

    #[test]
    fn a_list_gets_the_spelling_it_uses_less() {
        let list = WordList::of(&[("hòa", 3_490), ("hoà", 101), ("thủy", 697), ("khoẻ", 73), ("hoàn", 4_000)]);
        let list = with_both_tone_styles(list);
        for (word, count) in [("hoà", 3_490), ("hòa", 3_490), ("thuỷ", 697), ("khỏe", 73), ("hoàn", 4_000)] {
            assert_eq!(count, list.frequency_of(word), "{word}");
        }
        // Written one way only, and never made up.
        for word in ["hòan", "qúy", "thúy"] {
            assert_eq!(0, list.frequency_of(word), "{word}");
        }
        assert_eq!(5, with_both_tone_styles(WordList::of(&[("ban", 5)])).frequency_of("ban"));
        assert_eq!(0, with_both_tone_styles(WordList::of::<&str>(&[])).size());
    }

    #[test]
    fn a_tone_already_typed_leaves_only_the_hats_and_horns() {
        assert_eq!(vec!["nước"], keys_of("nuóc"));
        assert_eq!(vec!["đường"], keys_of("duòng"));
        assert_eq!(vec!["đuông", "đường"], keys_of("duong"));
        assert_eq!(vec!["bận"], keys_of("bân"));
        assert_eq!(5, keys_of("ban").len());
        for typed in ["bcd", "", "nghieengs", "b😀a"] {
            assert!(keys_of(typed).is_empty(), "{typed}");
        }
    }

    #[test]
    fn the_shape_of_a_vietnamese_syllable() {
        for word in ["vau", "vài", "người", "nghiêng", "khuya", "quốc", "gì", "đường", "Hà Nội", "ạ"] {
            assert!(spells_vietnamese(word), "{word}");
        }
        for word in ["vault", "Vaughan", "Vauban", "Vaux", "email", "Facebook", "OK", "Texas", "", "a  b", "日本"] {
            assert!(!spells_vietnamese(word), "{word}");
        }
    }

    #[test]
    fn only_a_marked_word_with_vietnamese_parts_and_no_syllable_is_a_slip() {
        for slip in ["ônh", "cùnh", "ngiêng", "ghà", "gế", "càc", "hoặch", "đuòng", "nguòi", "Ônh"] {
            assert!(is_slip(slip), "{slip}");
        }
        for word in [
            // Real syllables, listed or not.
            "ông", "mèo", "gì", "gìn", "chưn", "týp", "gen", "huyênh", "giếng", "quỳnh",
            // No mark: typed without them, or not Vietnamese at all.
            "tieng", "onh", "nghieng", "king", "dies", "",
            // Teen-code, abbreviations and the currency.
            "fải", "khôg", "zậy", "đkm", "đc", "đt", "đ", "dzô",
            // đ and no other mark, which some people type.
            "đuong", "đuoc",
        ] {
            assert!(!is_slip(word), "{word}");
        }
    }

    #[test]
    fn an_onset_or_a_tone_that_breaks_a_rule_of_spelling_has_another() {
        for (wrong, right) in [
            ("ngiêng", "nghiêng"), ("Nge", "nghe"), ("nghười", "người"), ("ghà", "gà"), ("gế", "ghế"), ("gìm", "ghìm"),
        ] {
            assert_eq!(Some(right), respelled(wrong).as_deref(), "{wrong}");
        }
        // A tone on the consonant: the letter is longer than the one it is.
        assert_eq!(Some("ghe"), respelled("ǵe").as_deref());
        assert_eq!(Some("ghe"), respelled("g\u{301}e").as_deref());
        // No letter is a g with a grave, so the mark stays where it was typed.
        assert_eq!(Some("gh\u{300}e"), respelled("g\u{300}e").as_deref());
        assert_eq!(vec!["các", "cạc"], retoned("càc"));
        assert_eq!(vec!["ghét", "ghẹt"], retoned("ghẻt"));
        for word in ["ông", "gì", "gìn", "ônh", "fải", "đc", ""] {
            assert_eq!(None, respelled(word), "{word}");
            assert!(retoned(word).is_empty(), "{word}");
        }
    }

    #[test]
    fn slips_are_read_off_the_layout_on_screen() {
        // m and n are neighbours on QWERTY and not on Dvorak.
        let read = |keys, proximity: &KeyProximity| {
            slip_readings(&VietnameseKeys { keys, compose: TELEX }, proximity, None, &fuzzy::NoHabits)
        };
        let qwerty = KeyProximity::qwerty(false);
        assert_eq!(Some(&fuzzy::cost_sub_adjacent()), read("oomg", &qwerty).get("ông"));
        let dvorak = KeyProximity::of_rows(&["  pyfgcrl", "aoeuidhtns", " qjkxbmwvz"]);
        assert!(!read("oomg", &dvorak).contains_key("ông"));
        // A buffer too long to be one slip away from a word, or too short.
        assert!(read("cufnhcufnhcufnh", &qwerty).is_empty());
        assert!(read("af", &qwerty).is_empty());
    }

    #[test]
    fn a_tap_that_leaned_towards_the_key_makes_its_reading_cheaper() {
        let model = TouchModel::new(vec![('g' as u16, 5.0, 1.5), ('h' as u16, 6.0, 1.5)], 0.45);
        let cost = |x: f32| {
            let taps = [None, None, None, Some((x, 1.5))];
            slip_readings(
                &VietnameseKeys { keys: "oonh", compose: TELEX },
                &KeyProximity::qwerty(false),
                Some((&model, &taps)),
                &fuzzy::NoHabits,
            )["ông"]
        };
        assert!((fuzzy::cost_sub_adjacent() - cost(5.5)).abs() < 1e-9);
        assert!(cost(6.0) > cost(5.7));
    }

    #[test]
    fn regional_words_join_the_list_under_its_own_counts() {
        let list = with_regional_words(WordList::of(&[("tui", 6), ("má", 90_000), ("nước", 9_000)]));
        let bucket = |count| WordList::of(&[("a", count)]).frequency_of("a");
        for (word, count) in [("tui", 300), ("rứa", 300), ("nác", 90), ("mập", 90), ("má", 90_000), ("nước", 9_000)] {
            assert_eq!(bucket(count), list.frequency_of(word), "{word}");
        }
        assert_eq!(list.size(), with_regional_words(WordList::of(&list.dict().entries())).size());
        assert!(list.dict().entries().iter().all(|(word, _)| !word.contains(char::is_whitespace)));
    }
}
