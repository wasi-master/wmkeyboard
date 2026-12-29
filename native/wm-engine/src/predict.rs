//! What the strip offers and what a space commits: the typed path of the
//! Kotlin `SuggestionEngine` (core/prediction), on top of [`fuzzy`].
//!
//! [`Predictor::suggest`] ranks completions and corrections for the word
//! being typed, or the next word when nothing is; [`Predictor::decide`] says
//! whether a space should silently replace the word, offer a fix as a chip,
//! or leave it alone. The scores, gates and boosts are the phone's.
//!
//! Left on the phone: the phonetic layouts' strips, contacts and app names,
//! glide, touch positions, the per-field language mix, the elision and
//! hyphen readings and the model reranker. The user's lexicon, the
//! correction pair memory ([`CorrectionStats`]) and the fixes the user
//! taught ([`CorrectionMemory`]) are held in memory here; storing them is
//! the caller's business.

pub use crate::confidence::{self, Case, Confidence};
pub use crate::correction_memory::{CorrectionMemory, LearnedHabits};
pub use crate::correction_stats::{CorrectionStats, Penalty, UndoMemory};
use crate::freq_codec;
use crate::fuzzy::{self, EditHabits, RankScale, ScoredCandidate, Tier, TouchModel, TouchScoring, WalkSource, Walker, Workspace};
pub use crate::lm::{Prefix as LmPrefix, Session as LmSession};
pub use crate::language_mix::{AppLanguageMix, FieldLanguageMix, LanguageMixConfidence, Prior};
use crate::next_words;
pub use crate::vietnamese::VietnameseKeys;
pub use crate::next_words::NextWordReach;
use crate::proximity::KeyProximity;
use crate::unicode::is_letter;
use crate::wmdict::{self, Dict, PackedTrie};
use crate::wmng::Pack;
use crate::word_key;
use crate::{
    accents, apostrophes, arabic_clitics, correction_memory, elisions, endings, hangul, old_german, portuguese_clitics, turkic,
    vietnamese,
};
use icu_properties::props::Script;
use icu_properties::CodePointMapData;
use std::cell::{OnceCell, RefCell};
use std::cmp::Ordering;
use std::collections::{HashMap, HashSet};
use std::sync::atomic::{AtomicU64, Ordering as AtomicOrdering};

/// The sentence-start context token: what comes "before" a field's first
/// word or the word after a full stop.
pub const SENTENCE_START: &str = "\u{1}s";

pub fn is_sentinel(word: &str) -> bool {
    word.starts_with('\u{1}')
}

const USER_WORD_WEIGHT: f64 = 500.0;
const CUSTOM_WORD_WEIGHT: f64 = 100.0;
const SECONDARY_WORD_WEIGHT: f64 = 40.0;
/// How many one-edit words a known word keeps on the strip (`known_word_slips`).
const KNOWN_WORD_SLIPS: usize = 2;
/// How much deeper a list is asked for when [`Predictor::own_words_hidden`]
/// cuts most of it.
const OWN_WORDS_DEPTH: usize = 6;
/// One-edit words of a known word the words before choose its
/// `KNOWN_WORD_SLIPS` from (`slips_by_context`), when there is one.
const KNOWN_WORD_SLIP_POOL: usize = 6;
/// Nats a known word's slip stays under it at best: ln 2, half as likely.
const KNOWN_WORD_SLIP_GAP: f64 = std::f64::consts::LN_2;
const SECONDARY_SCALE_SHARE: f64 = 0.5;
const REFERENCE_TOP_FREQUENCY: f64 = 10_000.0;
const SCALE_TOLERANCE: f64 = 1.01;
const WEIGHT_SPLIT: f64 = 0.8;
/// How many digits a word typed at full speed may have slipped onto the
/// number row, how much less of a lead its fix then needs, and how many
/// spellings those digits may read as before nothing is guessed.
const EAGER_DIGIT_SLIPS: usize = 2;
const EAGER_DIGIT_CONFIDENCE: f64 = 0.5;
const MAX_DIGIT_READINGS: usize = 64;
/// The shortest word a digit in it can be a plain slip in; see
/// [`Predictor::digit_slip_clear`].
const MIN_CLEAR_DIGIT_SLIP: usize = 4;

/// Words people spell with a digit, which their endings follow: `sk8ing`, `co2s`.
const DIGIT_STEMS: [&str; 12] = ["sk8", "gr8", "str8", "h8", "l8", "m8", "w8", "co2", "h2o", "mp3", "mp4", "k9"];

/// The endings `DIGIT_STEMS` are written with.
const DIGIT_STEM_ENDINGS: [&str; 7] = ["s", "d", "r", "ed", "er", "ers", "ing"];
/// What follows a number: `5pm`, `4th` and `3kg` are what they say.
const NUMBER_SUFFIXES: &[&str] = &[
    "st", "nd", "rd", "th", "am", "pm", "s", "k", "m", "g", "h", "d", "p", "x", "km", "kg", "cm", "mm", "ml",
    "mg", "gb", "mb", "kb", "tb", "hz", "fps", "mp", "px", "pt", "min", "hr", "hrs", "yr", "yrs", "mo", "wk",
    "ft", "in", "lb", "lbs", "oz", "ms", "sec", "secs", "mins", "kw",
];
const SPLIT_AUTOCORRECT_MIN_LENGTH: usize = 5;
const SPLIT_PAIR_MIN_USES: i32 = 2;
pub const DEFAULT_AUTOCORRECT_CONFIDENCE: f64 = 4.0;
/// The slider's ends: 1 takes the best candidate whatever the runner-up, 10
/// only near-certainty.
pub const MIN_AUTOCORRECT_CONFIDENCE: f64 = 1.0;
pub const MAX_AUTOCORRECT_CONFIDENCE: f64 = 10.0;
/// The most edits [`Predictor::typo_percent`] lets one correction make.
pub const MAX_TYPO_EDITS: u32 = 3;
/// Below this the slider also lets a two-edit word fire, for hands that
/// often miss twice.
const TWO_EDIT_FIXES_BELOW: f64 = 1.5;
const SOLO_RUNNER_UP_SCORE: f64 = 1.0;
/// How many times commoner than a swapped-back word the strip's best may be
/// before `swap_fix` leaves the word alone.
const SWAP_FIX_RIVAL_RATIO: f64 = 20.0;
const SWAP_FIX_CERTAINTY: f64 = 0.5;
const ACCENT_SHADOW_RATIO: f64 = 20.0;
const TYPO_SHADOW_RATIO: f64 = 1_000.0;
const TYPO_SHADOW_MIN_RANK: usize = 50_000;
/// How many times commoner a one-edit word must be for a rarely listed
/// spelling to be asked about ([`Predictor::rare_spelling_fix`]), and how
/// long the spelling must be.
const RARE_SPELLING_RATIO: f64 = 100.0;
const RARE_SPELLING_MIN_LENGTH: usize = 4;
/// Languages that write a compound as one word whatever its length: German,
/// Dutch, the Scandinavian languages, Icelandic, Faroese, Afrikaans, Frisian,
/// Luxembourgish, Finnish, Estonian and Hungarian.
const COMPOUNDING_LANGUAGES: [&str; 15] =
    ["de", "nl", "sv", "da", "nb", "nn", "no", "is", "fo", "af", "fy", "lb", "fi", "et", "hu"];
/// How far under its last part a compound made up while typing scores, and
/// how far over the best of those one a list holds whole is lifted.
const COMPOUND_TAIL_DAMP: f64 = 0.5;
const COMPOUND_FOUNDED_LEAD: f64 = 0.25;
const MAX_COMPOUND_PARTS: usize = 4;
pub const OFFER_MARGIN_FRACTION: f64 = 0.35;
const PLAIN_WORD_LENGTH: f64 = 4.0;
const PLAIN_WORD_SPAN: f64 = 6.0;
const COMPLEXITY_SHAPE_WEIGHT: f64 = 0.7;
/// How far a verb with its pronoun stands below the verb, and how many of
/// them one word brings to the strip.
const CLITIC_DAMP: f64 = 0.6;
const CLITIC_MAX: usize = 6;
/// How far below a direct completion an Arabic prefix and stem sit, and how
/// far below its stem a pronoun ending nobody has begun to type.
const ARABIC_PREFIX_DAMP: f64 = 0.8;
const ARABIC_ENDING_DAMP: f64 = 1.5;
/// Shorter words are left to the word lists, not the spelling checker.
const MIN_SPELL_CHECK_LENGTH: usize = 3;
/// The languages whose `е` may be a `ё` written without its dots.
const YO_LANGUAGES: [&str; 2] = ["ru", "be"];
/// How many times rarer a listed word that is not spelled as Vietnamese is
/// counts on a Vietnamese strip: behind every Vietnamese reading.
const FOREIGN_SHAPE_DAMP: f64 = 10_000.0;
const CONTEXT_BIGRAM_BETA: f64 = 0.5;
const PACK_COUNT_SCALE: i32 = 50;
/// How many of the strip's head the context rerank reorders.
const RERANK_POOL: usize = 8;
const RANK_OFFSET_STEP: f64 = 1.0;
const JOIN_MAX_LENGTH: usize = 24;
const JOIN_MIN_FREQ: i32 = 50;
const JOIN_CONFIDENCE: f64 = 1.25;
/// How much commoner a [`Predictor::bridged_join`] word must be than the
/// fragment typed after the space.
const BRIDGE_FRAGMENT_RATIO: i64 = 10;
const WALK_K: usize = 32;
/// How deep `carry_followers` reads the follower list.
const FOLLOWER_POOL: usize = 24;
/// How many of the words the empty strip offered are asked for again once
/// letters are typed, at the least: [`Predictor::visible_slots`] of them are
/// kept.
const SHOWN_FOLLOWER_ASK: usize = 5;

/// A word typed in full keeps its place ahead of the followers it begins
/// when it scores within an eighth of the best of the rest.
const TYPED_NEAR_LEAD: f64 = 2.079_441_541_679_835_6;

/// How often a pair must have been typed to be a habit; until then it waits
/// behind what the corpus expects.
const PERSONAL_PAIR_HABIT: i32 = 2;

/// How many of the words that followed the same two words are weighed when
/// the first of them asks to lead.
const TRIPLE_POOL: usize = 32;
/// How far a carried follower sits above the best other candidate.
pub const FOLLOWER_LEAD: f64 = 0.5;
/// The gap between one carried follower and the next.
const FOLLOWER_STEP: f64 = 0.05;
const MAX_WORD_LENGTH: usize = 32;
const MAX_COUNT: i32 = 1_000_000;
const MAX_FOLLOWERS: usize = 32;

fn max_context_boost() -> f64 {
    4f64.ln()
}
fn seed_context_boost() -> f64 {
    1.5f64.ln()
}
fn pair_penalty() -> f64 {
    4f64.ln()
}
fn app_recency_boost() -> f64 {
    1.3f64.ln()
}
fn lang_mismatch_damp() -> f64 {
    3f64.ln()
}
fn casual_informal_boost() -> f64 {
    1.5f64.ln()
}
fn formal_informal_damp() -> f64 {
    2.5f64.ln()
}
/// How many times over the word after an elided prefix must outnumber the
/// fused spelling for that to be a stand-in for it (`cest`), and how many
/// times over the fused spelling may outnumber the word and still have the
/// elision offered.
const ELISION_SHADOW_RATIO: f64 = 200.0;
const ELISION_OFFER_FLOOR: f64 = 10.0;
/// A contraction leads the typed spelling in the strip by this much.
const CONTRACTION_LEAD: f64 = 7.0;
/// A declared contraction trails the typed word's count by this factor.
const DECLARED_TRAIL: f64 = 2.0;
/// ...and always stops just short of the typed word.
const DECLARED_BEHIND: f64 = 1e-3;
/// A confusable sibling must out-evidence the typed word this many times.
const ADVISE_DOMINANCE: f64 = 8.0;
/// What the context must say for a taught fix of a real word to fire.
const TAUGHT_DOMINANCE: f64 = 3.0;
const MIN_USER_COUNT: i32 = 3;
const MIN_CORPUS_COUNT: i32 = 25;
/// Share lead a mix language needs to be the field's language.
const DETECTED_MARGIN: f64 = 0.34;

/// How autocorrect treats a word read with several slips: the phone's
/// `SlipFixes`. Off reads no slips, Careful never applies a reading that
/// mixes slips with a real edit, Eager does.
#[derive(Clone, Copy, Debug, Default, PartialEq, Eq)]
pub enum SlipFixes {
    Off,
    #[default]
    Careful,
    Eager,
}

/// Suggestions for a hyphenated word read a part at a time: what each one
/// writes, and for those shown by their last part, that part.
#[derive(Clone, Debug, Default, PartialEq, Eq)]
pub struct CompoundParts {
    pub words: Vec<String>,
    pub labels: HashMap<String, String>,
}

/// What follows `head` in `word`, letters compared without case.
fn after_ignoring_case<'a>(head: &str, word: &'a str) -> Option<&'a str> {
    let mut rest = word.chars();
    for h in head.chars() {
        let w = rest.next()?;
        if w != h && !w.to_lowercase().eq(h.to_lowercase()) {
            return None;
        }
    }
    Some(rest.as_str())
}

/// A question about a word only the caller can answer.
pub type WordTest = Box<dyn Fn(&str) -> bool + Send + Sync>;

/// A tap per typed character, in key widths, `None` where unknown.
pub type Taps = Vec<Option<(f32, f32)>>;

pub use crate::rerank::{lm_blend_for, LM_BLEND, LM_BLEND_CAP, LM_BLEND_SLOPE, LM_CAP, LM_WEIGHT};
/// The least likely a next word may be, in log-probability, for the model
/// to offer it on an empty buffer.
pub const LM_NEXT_WORD_FLOOR: f32 = -8.0;

/// The register of the field being typed into: chat-speak rises in a
/// messaging app and sinks in email. Neutral changes nothing.
#[derive(Clone, Copy, Debug, Default, PartialEq, Eq)]
pub enum Register {
    #[default]
    Neutral,
    Casual,
    Formal,
}

/// The closed class the register acts on: chat initialisms, relaxed
/// spellings, shorthand and casual fillers.
pub const INFORMAL: &[&str] = &[
    "lol", "lmao", "rofl", "omg", "idk", "idc", "btw", "fyi", "imo", "imho", "tbh", "irl", "nvm",
    "brb", "afk", "smh", "ikr", "ffs", "wtf", "tf", "rn", "atm", "dm", "ily", "ngl", "fr", "bc",
    "cuz", "bff", "gg", "wp", "thx", "ty", "tysm", "np", "pls", "plz", "omw", "ttyl", "hbu", "wyd",
    "wbu", "lmk", "asap", "jk", "istg", "fomo", "yolo", "gonna", "wanna", "gotta", "kinda",
    "sorta", "outta", "lemme", "gimme", "dunno", "aint", "cmon", "gotcha", "betcha", "coulda",
    "shoulda", "woulda", "tryna", "finna", "bout", "til", "cos", "u", "ur", "r", "y", "k", "kk",
    "im", "ive", "dont", "cant", "wont", "didnt", "isnt", "hasnt", "havent", "wasnt", "couldnt",
    "shouldnt", "wouldnt", "yall", "yeah", "yep", "yup", "nah", "nope", "haha", "hahaha", "hehe",
    "huh", "hmm", "umm", "uhh", "ooh", "yay", "woo", "whoa", "damn", "dang", "welp", "meh", "bruh",
    "bro", "dude", "sup", "yo", "hey", "heya", "okay", "ok", "okey", "alright", "awesome", "cool",
    "sweet", "sick", "legit", "lowkey", "highkey", "deadass", "based", "cringe", "sus", "vibes",
    "vibe", "bestie", "fam", "squad", "goat", "slay", "stan", "simp", "flex", "salty", "shook",
    "snacc", "yeet", "oof", "rip",
];

fn informal(word: &str) -> bool {
    INFORMAL.contains(&word.to_lowercase().as_str())
}

/// The classic English confusables the word after can settle.
const CONFUSABLES: &[&[&str]] = &[
    &["their", "there", "they're"],
    &["your", "you're"],
    &["its", "it's"],
    &["whose", "who's"],
    &["were", "we're", "where"],
    &["then", "than"],
    &["lose", "loose"],
    &["affect", "effect"],
];

/// The rhythm of the word being typed, as a factor on the autocorrect gate:
/// the Kotlin `KeystrokeTiming`. Fast bursts correct more eagerly, slow
/// deliberate keys less. Callers pass timestamps from any monotonic clock.
#[derive(Clone, Debug, Default)]
pub struct KeystrokeTiming {
    last_ms: i64,
    gaps: u32,
    total_ms: i64,
}

impl KeystrokeTiming {
    const FAST_MS: f64 = 150.0;
    const SLOW_MS: f64 = 450.0;
    const MAX_GAP_MS: i64 = 2_000;
    const MIN_GAPS: u32 = 2;
    const MAX_SHIFT: f64 = 0.5;

    /// One composing keystroke at `now_ms`.
    pub fn keystroke(&mut self, now_ms: i64) {
        if self.last_ms != 0 {
            let gap = now_ms - self.last_ms;
            if (1..=Self::MAX_GAP_MS).contains(&gap) {
                self.gaps += 1;
                self.total_ms += gap;
            }
        }
        self.last_ms = now_ms;
    }

    /// A word boundary: the next word's rhythm starts fresh.
    pub fn reset(&mut self) {
        *self = KeystrokeTiming::default();
    }

    /// The factor at `strength` (0 off, to 1): exactly 1 with too few gaps.
    pub fn multiplier(&self, strength: f64) -> f64 {
        if strength <= 0.0 || self.gaps < Self::MIN_GAPS {
            return 1.0;
        }
        let mean = self.total_ms as f64 / self.gaps as f64;
        let t =
            ((mean - Self::FAST_MS) / (Self::SLOW_MS - Self::FAST_MS)).clamp(0.0, 1.0) * 2.0 - 1.0;
        1.0 + t * Self::MAX_SHIFT * strength.min(1.0)
    }
}
fn ln1p(v: f64) -> f64 {
    (1.0 + v).ln()
}

/// The key a word is filed under: the phone's `WordKey.of`.
pub fn key_of(word: &str) -> String {
    word_key::of_str(word)
}

/// A word list as a source: the dictionary, and the rank histogram the
/// corpus-typo check reads, built the first time it is asked.
pub struct WordList {
    dict: Dict,
    codes: OnceCell<Vec<u16>>,
}

impl WordList {
    pub fn open(bytes: Vec<u8>) -> Option<WordList> {
        Dict::open(bytes).map(|dict| WordList {
            dict,
            codes: OnceCell::new(),
        })
    }

    pub fn of<S: AsRef<str>>(entries: &[(S, i32)]) -> WordList {
        WordList::open(wmdict::write(&PackedTrie::of(entries))).expect("a written dictionary opens")
    }

    pub fn dict(&self) -> &Dict {
        &self.dict
    }

    pub fn contains(&self, word: &str) -> bool {
        self.dict.contains(word)
    }

    pub fn frequency_of(&self, word: &str) -> i32 {
        self.dict.frequency_of(word)
    }

    fn top(&self) -> i32 {
        self.dict.max_subtree(0)
    }

    /// The list as the walk reads one, `weight` times as strong.
    pub(crate) fn source(&self, weight: f64) -> WalkSource<'_> {
        WalkSource {
            walker: &self.dict,
            log_weight: weight.ln(),
            tier: Tier::Dictionary,
            scale: rank_scale_of(self),
        }
    }

    /// How many words the list holds.
    pub fn size(&self) -> usize {
        self.codes_len()
    }

    fn codes_len(&self) -> usize {
        let _ = self.rank_of_frequency(1);
        self.codes.get().map_or(0, Vec::len)
    }

    /// The count of the `rank`-th commonest word, by stored code; 0 when the
    /// list holds no more than `rank` words (the phone's
    /// `RankFloorCache.countAtRank`).
    pub fn frequency_at_rank(&self, rank: usize) -> i32 {
        if rank == 0 {
            return 0;
        }
        let _ = self.rank_of_frequency(1);
        let codes = self.codes.get().map_or(&[][..], Vec::as_slice);
        if codes.len() <= rank {
            return 0;
        }
        freq_codec::decode(codes[codes.len() - rank])
    }

    /// 1 + how many words rank above `frequency`, by stored code.
    pub fn rank_of_frequency(&self, frequency: i32) -> usize {
        if frequency <= 0 {
            return 0;
        }
        let codes = self.codes.get_or_init(|| {
            let mut c: Vec<u16> = self
                .dict
                .entries()
                .into_iter()
                .map(|(_, f)| freq_codec::encode(f))
                .collect();
            c.sort_unstable();
            c
        });
        let code = freq_codec::encode(frequency);
        codes.len() - codes.partition_point(|c| *c <= code) + 1
    }
}

/// The number the next [`Lexicon`] build gets.
static LEXICON_BUILDS: AtomicU64 = AtomicU64::new(1);

#[derive(Default, Clone)]
struct Followers {
    counts: HashMap<String, i32>,
}

impl Followers {
    fn bump(&mut self, next: &str, n: i32) {
        *self.counts.entry(next.to_string()).or_insert(0) += n;
        if self.counts.len() > MAX_FOLLOWERS {
            if let Some(low) = self
                .counts
                .iter()
                .min_by(|a, b| a.1.cmp(b.1).then_with(|| b.0.cmp(a.0)))
                .map(|(k, _)| k.clone())
            {
                self.counts.remove(&low);
            }
        }
    }

    fn ordered(&self, limit: usize) -> Vec<String> {
        let mut all: Vec<(&String, &i32)> = self.counts.iter().collect();
        all.sort_by(|a, b| b.1.cmp(a.1).then_with(|| a.0.cmp(b.0)));
        all.into_iter()
            .take(limit)
            .map(|(w, _)| w.clone())
            .collect()
    }

    fn count(&self, next: &str) -> i32 {
        self.counts.get(next).copied().unwrap_or(0)
    }
}

/// Whether `word` could be learned: the phone's gate
/// (`WordContext.isLearnableWord`), no longer than the lexicon keeps.
fn learnable(key: &str) -> bool {
    word_key::is_learnable_str(key) && key.encode_utf16().count() <= MAX_WORD_LENGTH
}

/// The user's own words and phrases: the Kotlin `UserLexicon`, in memory.
#[derive(Default)]
pub struct Lexicon {
    words: HashMap<String, i32>,
    by_hand: HashSet<String>,
    pinned: HashSet<String>,
    languages: HashMap<String, String>,
    cases: HashMap<String, String>,
    bigrams: HashMap<String, Followers>,
    trigrams: HashMap<(String, String), Followers>,
    skip1: HashMap<String, Followers>,
    skip2: HashMap<String, Followers>,
    trie: Option<WordList>,
    /// Which build `trie` is: no two builds have the same.
    built: u64,
    stale: bool,
}

impl Lexicon {
    pub fn new() -> Lexicon {
        Lexicon::default()
    }

    /// Counts `word` `count` more times, tagged with the language it was
    /// typed in (empty for every language). False when it is not a word.
    pub fn learn_word(&mut self, word: &str, count: i32, language: &str) -> bool {
        let key = key_of(word);
        if count <= 0 || !learnable(&key) {
            return false;
        }
        let next = (*self.words.get(&key).unwrap_or(&0) as i64 + count as i64).min(MAX_COUNT as i64)
            as i32;
        self.words.insert(key.clone(), next);
        if !language.is_empty() {
            self.languages.insert(key.clone(), language.to_string());
        }
        if word != key {
            self.cases.insert(key, word.to_string());
        }
        self.stale = true;
        true
    }

    /// A word the user added outright: established however rarely typed.
    pub fn add_by_hand(&mut self, word: &str, language: &str) -> bool {
        let added = self.learn_word(word, 1, language);
        if added {
            self.by_hand.insert(key_of(word));
        }
        added
    }

    pub fn forget(&mut self, word: &str) {
        let key = key_of(word);
        if self.words.remove(&key).is_some() {
            self.by_hand.remove(&key);
            self.pinned.remove(&key);
            self.languages.remove(&key);
            self.cases.remove(&key);
            self.stale = true;
        }
    }

    pub fn learn_bigram(&mut self, previous: &str, next: &str) {
        self.add_bigram(previous, next, 1);
    }

    pub fn learn_trigram(&mut self, prev2: &str, prev1: &str, next: &str) {
        self.add_trigram(prev2, prev1, next, 1);
    }

    /// `prev2` stood two words before `next`, anything between.
    pub fn learn_skip1gram(&mut self, prev2: &str, next: &str) {
        self.add_skip1gram(prev2, next, 1);
    }

    /// `prev3` stood three words before `next`.
    pub fn learn_skip2gram(&mut self, prev3: &str, next: &str) {
        self.add_skip2gram(prev3, next, 1);
    }

    /// The pair counted `count` more times, as a stored file reads back.
    pub fn add_bigram(&mut self, previous: &str, next: &str, count: i32) {
        let (p, n) = (key_of(previous), key_of(next));
        if fits(&p) && fits(&n) && count > 0 {
            self.bigrams.entry(p).or_default().bump(&n, count);
        }
    }

    pub fn add_trigram(&mut self, prev2: &str, prev1: &str, next: &str, count: i32) {
        let (a, b, c) = (key_of(prev2), key_of(prev1), key_of(next));
        if fits(&a) && fits(&b) && fits(&c) && count > 0 {
            self.trigrams.entry((a, b)).or_default().bump(&c, count);
        }
    }

    pub fn add_skip1gram(&mut self, prev2: &str, next: &str, count: i32) {
        let (p, n) = (key_of(prev2), key_of(next));
        if fits(&p) && fits(&n) && count > 0 {
            self.skip1.entry(p).or_default().bump(&n, count);
        }
    }

    pub fn add_skip2gram(&mut self, prev3: &str, next: &str, count: i32) {
        let (p, n) = (key_of(prev3), key_of(next));
        if fits(&p) && fits(&n) && count > 0 {
            self.skip2.entry(p).or_default().bump(&n, count);
        }
    }

    /// The spelling the user writes `key` in, from their case memory.
    pub fn set_case(&mut self, key: &str, spelling: &str) {
        let key = key_of(key);
        // A Turkish `İyi` is the key `iyi`, which only its own casing finds.
        if spelling != key && (key_of(spelling) == key || key_of(&turkic::lower(spelling)) == key) {
            self.cases.insert(key, spelling.to_string());
        }
    }

    /// Forgets the spelling [`Self::set_case`] or a learned capital gave
    /// `key`: the word is written in small letters again.
    pub fn clear_case(&mut self, key: &str) {
        self.cases.remove(&key_of(key));
    }

    /// Marks the spelling kept for `word` as one the user chose to keep, or
    /// takes the mark off. With no capital kept, small letters are the choice.
    pub fn pin_case(&mut self, word: &str, pinned: bool) {
        let key = key_of(word);
        if pinned {
            self.pinned.insert(key);
        } else {
            self.pinned.remove(&key);
        }
    }

    /// Whether [`Self::pin_case`] marked `word`.
    pub fn is_case_pinned(&self, word: &str) -> bool {
        self.pinned.contains(&key_of(word))
    }

    pub fn contains(&self, word: &str) -> bool {
        self.words.contains_key(&key_of(word))
    }

    pub fn frequency_of(&self, word: &str) -> i32 {
        self.words.get(&key_of(word)).copied().unwrap_or(0)
    }

    /// Seen often enough to be meant, or added by hand.
    pub fn is_established(&self, word: &str, min_count: i32) -> bool {
        let key = key_of(word);
        match self.words.get(&key) {
            None => false,
            Some(n) => min_count <= 1 || self.by_hand.contains(&key) || *n >= min_count,
        }
    }

    /// Whether the user put `word` in their dictionary themselves.
    pub fn is_added_by_hand(&self, word: &str) -> bool {
        self.by_hand.contains(&key_of(word))
    }

    pub fn language_of(&self, word: &str) -> Option<&str> {
        self.languages.get(&key_of(word)).map(String::as_str)
    }

    /// The spelling the user writes `word` in, when it is not all lower case.
    pub fn display_of(&self, word: &str) -> Option<&str> {
        self.cases.get(&key_of(word)).map(String::as_str)
    }

    pub fn next_words(&self, previous: &str, limit: usize) -> Vec<String> {
        self.bigrams
            .get(&key_of(previous))
            .map(|f| f.ordered(limit))
            .unwrap_or_default()
    }

    pub fn next_words_after(&self, prev2: &str, prev1: &str, limit: usize) -> Vec<String> {
        self.trigrams
            .get(&(key_of(prev2), key_of(prev1)))
            .map(|f| f.ordered(limit))
            .unwrap_or_default()
    }

    pub fn skip1_followers(&self, prev2: &str, limit: usize) -> Vec<String> {
        self.skip1
            .get(&key_of(prev2))
            .map(|f| f.ordered(limit))
            .unwrap_or_default()
    }

    pub fn skip2_followers(&self, prev3: &str, limit: usize) -> Vec<String> {
        self.skip2
            .get(&key_of(prev3))
            .map(|f| f.ordered(limit))
            .unwrap_or_default()
    }

    pub fn skip1gram_count(&self, prev2: &str, next: &str) -> i32 {
        self.skip1
            .get(&key_of(prev2))
            .map_or(0, |f| f.count(&key_of(next)))
    }

    pub fn skip2gram_count(&self, prev3: &str, next: &str) -> i32 {
        self.skip2
            .get(&key_of(prev3))
            .map_or(0, |f| f.count(&key_of(next)))
    }

    pub fn bigram_count(&self, previous: &str, next: &str) -> i32 {
        self.bigrams
            .get(&key_of(previous))
            .map_or(0, |f| f.count(&key_of(next)))
    }

    pub fn trigram_count(&self, prev2: &str, prev1: &str, next: &str) -> i32 {
        self.trigrams
            .get(&(key_of(prev2), key_of(prev1)))
            .map_or(0, |f| f.count(&key_of(next)))
    }

    /// Every learned word and its count.
    pub fn words(&self) -> impl Iterator<Item = (&str, i32)> {
        self.words.iter().map(|(w, n)| (w.as_str(), *n))
    }

    /// Rebuilds the walk trie after learning; cheap for a personal list.
    /// [`Predictor::suggest`] and [`Predictor::decide`] do it first thing.
    /// Until then the lexicon read as a [`Walker`] is as it last stood.
    pub fn refresh(&mut self) {
        if self.stale || (self.trie.is_none() && !self.words.is_empty()) {
            let entries: Vec<(&str, i32)> =
                self.words.iter().map(|(w, n)| (w.as_str(), *n)).collect();
            self.trie = if entries.is_empty() {
                None
            } else {
                Some(WordList::of(&entries))
            };
            self.built = LEXICON_BUILDS.fetch_add(1, AtomicOrdering::Relaxed);
            self.stale = false;
        }
    }
}

/// The learned words as a trie, for the decoder: as of the last
/// [`Lexicon::refresh`].
impl Walker for Lexicon {
    fn child(&self, node: u32, label: u16) -> Option<u32> {
        self.trie.as_ref()?.dict().child(node, label)
    }
    fn children_into(&self, node: u32, out: &mut Vec<(u16, u32)>) {
        match &self.trie {
            Some(t) => t.dict().children_into(node, out),
            None => out.clear(),
        }
    }
    fn is_word(&self, node: u32) -> bool {
        self.trie.as_ref().is_some_and(|t| t.dict().is_word(node))
    }
    fn frequency(&self, node: u32) -> i32 {
        self.trie.as_ref().map_or(0, |t| t.dict().frequency(node))
    }
    fn max_subtree(&self, node: u32) -> i32 {
        self.trie.as_ref().map_or(0, |t| t.dict().max_subtree(node))
    }
}

fn fits(key: &str) -> bool {
    !key.is_empty() && key.chars().count() <= MAX_WORD_LENGTH
}

/// The bundled next-word pairs (`en_bigrams.txt`) that cold-start English.
#[derive(Default)]
pub struct SeedBigrams {
    pairs: HashMap<String, Vec<(String, i32)>>,
}

impl SeedBigrams {
    /// `previous next [frequency]` per line; `<s>` is the sentence start.
    pub fn parse(text: &str) -> SeedBigrams {
        let mut pairs: HashMap<String, Vec<(String, i32)>> = HashMap::new();
        for line in text.lines() {
            let line = line.trim();
            if line.is_empty() || line.starts_with('#') {
                continue;
            }
            let parts: Vec<&str> = line.split_whitespace().collect();
            if parts.len() < 2 {
                continue;
            }
            let frequency = parts.get(2).and_then(|f| f.parse().ok()).unwrap_or(1);
            let token = parts[0].to_lowercase();
            let previous = if token == "<s>" {
                SENTENCE_START.to_string()
            } else {
                token
            };
            pairs
                .entry(previous)
                .or_default()
                .push((parts[1].to_string(), frequency));
        }
        for list in pairs.values_mut() {
            list.sort_by_key(|e| std::cmp::Reverse(e.1));
        }
        SeedBigrams { pairs }
    }

    pub fn next_words(&self, previous: &str) -> Vec<String> {
        self.pairs
            .get(previous)
            .map(|l| l.iter().map(|(w, _)| w.clone()).collect())
            .unwrap_or_default()
    }

    pub fn follows(&self, previous: &str, next: &str) -> bool {
        self.pairs
            .get(previous)
            .is_some_and(|l| l.iter().any(|(w, _)| w == next))
    }

    /// The pair's frequency, 0 when it is not listed.
    pub fn count(&self, previous: &str, next: &str) -> i32 {
        self.pairs
            .get(previous)
            .and_then(|l| l.iter().find(|(w, _)| w == next))
            .map_or(0, |(_, f)| *f)
    }
}

/// What a space should do with the word before it. `apply` and `offer` are
/// never both set. For a word typed in small letters either is spelled with
/// the capitals the word list gives it: `fruhstuck` is *Frühstück*.
#[derive(Clone, Debug, Default, PartialEq)]
pub struct Decision {
    pub apply: Option<String>,
    pub offer: Option<String>,
    /// How far `apply` cleared the gate, 0..1.
    pub certainty: f64,
    /// How far `apply` strays from what was typed, 0..1.
    pub complexity: f64,
}

impl Decision {
    /// Near 1 for a fix nobody looks at twice; 0 when nothing was applied.
    pub fn obviousness(&self) -> f64 {
        self.certainty * (1.0 - self.complexity)
    }
}

/// The engine. Fields are the phone's settings and sources, set directly.
pub struct Predictor {
    /// The language's own word list.
    pub dictionary: Option<WordList>,
    /// A list the user imported for the language.
    pub custom: Option<WordList>,
    /// The secondary languages' lists, by language id.
    pub secondaries: Vec<(String, WordList)>,
    /// How much each secondary is typed, 0..1 (absent = 1).
    pub secondary_confidence: HashMap<String, f64>,
    pub lexicon: Lexicon,
    pub ngrams: Option<Pack>,
    pub seeds: SeedBigrams,
    /// The language is English: the seed pairs and verb forms apply.
    pub english_sources: bool,
    /// The language being typed, for damping learned words of another.
    pub primary_language: String,
    pub proximity: KeyProximity,
    /// The letters next to the space bar on the bottom row: a space may have
    /// been typed where one of them was meant ([`Self::join_candidate`],
    /// [`Self::period_slip_join`]). QWERTY's unless set; empty turns those
    /// readings off.
    pub space_adjacent_keys: String,
    /// Never suggested, never a correction target. Keys.
    pub blacklist: HashSet<String>,
    /// The language's offensive words, kept out the same way. Keys.
    pub offensive: HashSet<String>,
    /// English spellings the chosen region writes another way (`color` where
    /// `colour` is the word): not suggested and not a correction target,
    /// unless [`Self::dictionary`] holds the word or the user added it by
    /// hand. The phone's `regionalAvoid`. Keys.
    pub regional_avoid: HashSet<String>,
    /// The languages whose word list a person put together, by tag. Every
    /// word of one was put in on purpose, so none is a corpus's typo or a
    /// tokenizer's stand-in, however far another outnumbers it.
    pub curated: HashSet<String>,
    /// Whether [`Self::suggest`] leaves out the words of the language typed and
    /// offers only the ones its other languages have. The lists stay loaded,
    /// so what is typed still counts as a word and is left alone. The phone's
    /// `ownWordsHidden`.
    pub own_words_hidden: bool,
    /// Words never offered and never a correction, beside the `blacklist`:
    /// the user's hidden-word patterns, asked with the word in small letters.
    pub hidden: Option<WordTest>,
    /// Whether a word, as typed, is known from somewhere other than the word
    /// lists and the lexicon: a contact, an app, a word the spelling checker
    /// accepts. Such a word is never corrected, nor asked about.
    pub vouched: Option<WordTest>,
    /// Whether the spelling checker installed for the language accepts a
    /// word, as typed: a word of three letters or more it takes is known, and
    /// offered no corrections. Arabic also asks it which pronoun endings a
    /// stem takes, and offers none without one.
    pub checker: Option<WordTest>,
    /// How many words the strip shows at once; 0 when the caller has not
    /// said. The word typed with its accents put back, where that is a word
    /// too, stands within them (within three at 0). So many of the next
    /// words the empty strip offered stay on it while their letters are
    /// typed, corpus words too (none at 0).
    pub visible_slots: usize,
    /// The capitals the word list writes its words with (#481), as the
    /// phone's `DictionaryCapitals` trie: a shape per key.
    pub capitals: Option<Dict>,
    /// The secondary languages' own capitals, by language id. A word only
    /// they list takes theirs, and beside Vietnamese, whose list writes the
    /// foreign names its text quotes (Hell), a word another language of the
    /// mix has is spelled as that language spells it. Empty, only
    /// [`Self::capitals`] is read.
    pub secondary_capitals: HashMap<String, Dict>,
    /// Whether the words a Vietnamese syllable could be with its marks on
    /// ([`vietnamese::forms`]) come before the longer words it starts. They
    /// are on the strip either way.
    pub tone_forms_first: bool,
    /// The tone style Vietnamese words are offered in while Vietnamese is the
    /// language typed: true for the old one (hòa), false for the new one
    /// (hoà). Both spellings count as one word then; the lists should hold
    /// both ([`vietnamese::with_both_tone_styles`]). None offers every word as
    /// its list spells it.
    pub old_tone_style: Option<bool>,
    /// The user's rank steps per key (#99).
    pub rank_offsets: HashMap<String, i32>,
    /// Words recently typed in this app. Keys.
    pub context_words: HashSet<String>,
    /// Context rerank (the phone's `NgramReranker`, behind its Context
    /// rerank setting): the head of the strip reordered by the phrases
    /// that end in each candidate.
    pub context_rerank: bool,
    /// The words last committed in the field, for the rerank's recency.
    pub recent_words: Vec<String>,
    pub autocorrect_confidence: f64,
    pub adaptive_confidence: bool,
    pub autocorrect_splits: bool,
    pub skip_all_caps: bool,
    pub digit_slips: bool,
    /// The word being decided was typed at full speed, where a digit in it is
    /// far more likely a thumb landing on the number row than a number: with
    /// [`Self::digit_slips`], up to two digits may then be read as the
    /// letters under them (`y97` is `you`). Set before each decision.
    pub fast_typing: bool,
    /// Whether a two-letter word goes through the ordinary correction rules
    /// once [`Self::short_accent_fix`] finds nothing. Off, two letters are as
    /// often a whole word as a slip of one.
    pub correct_two_letter_words: bool,
    /// How many typos a correction may fix, as a percentage of the typed
    /// word's length: 25 lets an eight-letter word have two and a
    /// twelve-letter one three, never fewer than one or more than
    /// [`MAX_TYPO_EDITS`]. 0 keeps the classic shapes: one edit, two at the
    /// slider's boldest end.
    pub typo_percent: u32,
    pub learned_word_min_count: i32,
    pub stats: CorrectionStats,
    /// The fixes the user taught by hand.
    pub memory: CorrectionMemory,
    /// The slips the user's hand makes on this layout, from [`Self::memory`].
    pub habits: LearnedHabits,
    /// Where the field is: chat-speak's standing in the strip.
    pub register: Register,
    /// Fix missing apostrophes: the contraction readings and [`Self::elide`].
    pub apostrophe_fixes: bool,
    /// The language the field is being written in, from its words.
    pub field_mix: FieldLanguageMix,
    /// How far that detection may shift the mix; 0 is off. See
    /// [`crate::language_mix::FIELD_SHIFT_BALANCED`].
    pub field_detection_shift: f64,
    /// The layout's key centres, for the taps a word was typed with
    /// ([`Self::suggest_touch`], [`Self::decide_touch`]); none reads the
    /// typed letters alone.
    pub touch: Option<TouchModel>,
    pub slip_fixes: SlipFixes,
    /// The neural context model (`lm`), reading the words set by
    /// [`Self::set_lm_context`]; none leaves the n-gram stores alone in charge.
    pub lm: Option<RefCell<LmSession>>,
    pub lm_prefix: LmPrefix,
    pub lm_weight: f64,
    pub lm_cap: f64,
    /// Whether the model's likeliest next words join the empty-buffer strip.
    pub lm_next_words: bool,
    /// The model's say on the typed word's candidates in score space, before
    /// ranking: `lm_blend` engine nats per nat of its preference over the
    /// engine's own first choice, within `lm_blend_cap`. The engine's unit is
    /// the compressed frequency scale (`ln(1 + f)` of a log-scaled count), so
    /// one of its nats is worth several of the model's; 0 is off.
    pub lm_blend: f64,
    pub lm_blend_cap: f64,
    /// How the blend grows with the taps' spread; see [`lm_blend_for`].
    pub lm_blend_slope: f64,
    /// How far a carried follower leads the strip ([`FOLLOWER_LEAD`]).
    pub follower_lead: f64,
    /// Whether the corpus pack and seed pairs' followers are carried too,
    /// not only the user's own and the context model's.
    pub follower_corpus: bool,
    /// How many next words are offered, and from which sources: the setting
    /// of that name. [`NextWordReach::More`] sets `follower_corpus` too.
    pub next_word_reach: NextWordReach,
    /// The language's own words for the start of a sentence, where `seeds`
    /// speaks for English: ahead of the pairs typed there once.
    pub openers: Vec<String>,
    /// The learned autocorrect gate; none keeps the margin gate.
    pub confidence: Option<Confidence>,
    /// What the gate saw on the last decision with a candidate, and that
    /// candidate: the typing harness reads them to fit the gate.
    pub last_case: RefCell<Option<(Case, String)>>,
    /// The user's words in the other Vietnamese tone style, and the lexicon
    /// build they are of.
    own_twins: (u64, Option<WordList>),
    taps: RefCell<Taps>,
    ws: RefCell<Workspace>,
}

impl Default for Predictor {
    fn default() -> Predictor {
        Predictor {
            dictionary: None,
            custom: None,
            secondaries: Vec::new(),
            secondary_confidence: HashMap::new(),
            lexicon: Lexicon::new(),
            ngrams: None,
            seeds: SeedBigrams::default(),
            english_sources: true,
            primary_language: String::new(),
            proximity: KeyProximity::qwerty(false),
            space_adjacent_keys: "cvbnm".into(),
            blacklist: HashSet::new(),
            offensive: HashSet::new(),
            regional_avoid: HashSet::new(),
            curated: HashSet::new(),
            hidden: None,
            vouched: None,
            checker: None,
            visible_slots: 0,
            capitals: None,
            secondary_capitals: HashMap::new(),
            tone_forms_first: false,
            old_tone_style: None,
            rank_offsets: HashMap::new(),
            context_words: HashSet::new(),
            context_rerank: false,
            recent_words: Vec::new(),
            autocorrect_confidence: DEFAULT_AUTOCORRECT_CONFIDENCE,
            adaptive_confidence: true,
            autocorrect_splits: false,
            skip_all_caps: true,
            digit_slips: false,
            fast_typing: false,
            correct_two_letter_words: false,
            typo_percent: 0,
            own_words_hidden: false,
            learned_word_min_count: 1,
            stats: CorrectionStats::default(),
            memory: CorrectionMemory::default(),
            habits: LearnedHabits::default(),
            register: Register::Neutral,
            apostrophe_fixes: true,
            field_mix: FieldLanguageMix::default(),
            field_detection_shift: 0.0,
            touch: None,
            slip_fixes: SlipFixes::Careful,
            lm: None,
            lm_prefix: LmPrefix::default(),
            // The rank-unit term is off: measured 2026-10-26 (typing harness,
            // 1,200 careful/fast/sloppy words), the score-space blend below at
            // 0.2 / 1.0 beat it on every profile (+0.8, +0.4, +1.8 points of
            // strip top-1 over the rank term at 0.25 / 1.5) and the two
            // together lost to the blend alone.
            lm_weight: 0.0,
            lm_cap: LM_CAP,
            lm_next_words: true,
            lm_blend: LM_BLEND,
            lm_blend_cap: LM_BLEND_CAP,
            lm_blend_slope: LM_BLEND_SLOPE,
            follower_lead: FOLLOWER_LEAD,
            follower_corpus: false,
            next_word_reach: NextWordReach::Normal,
            openers: Vec::new(),
            confidence: None,
            last_case: RefCell::new(None),
            own_twins: (0, None),
            taps: RefCell::new(Vec::new()),
            ws: RefCell::new(Workspace::new()),
        }
    }
}

struct Scales {
    active: f64,
    custom: f64,
    secondary: Vec<f64>,
}

fn scaled_weight(top: i32, weight: f64, target: f64) -> f64 {
    let effective = top as f64 * weight;
    if top <= 0 || effective <= target * SCALE_TOLERANCE {
        weight
    } else {
        target / top as f64
    }
}

/// How `list`'s counts are read for ranking: on the bundled list's log line
/// when they are corpus counts, as stored otherwise
/// ([`RankScale::for_list`]).
fn rank_scale_of(list: &WordList) -> RankScale {
    RankScale::for_list(
        list.top(),
        list.frequency_at_rank(RankScale::ANCHOR_RANK),
        REFERENCE_TOP_FREQUENCY,
        SCALE_TOLERANCE,
    )
}

/// `list`'s commonest word as ranking reads it: the reference itself on the
/// log line.
fn ranked_top(list: &WordList) -> i32 {
    if rank_scale_of(list).is_raw() {
        list.top()
    } else {
        REFERENCE_TOP_FREQUENCY as i32
    }
}

fn scaled(frequency: i32, weight: f64) -> i32 {
    if frequency <= 0 || weight <= 0.0 {
        0
    } else {
        (frequency as f64 * weight).clamp(1.0, i32::MAX as f64) as i32
    }
}

fn by_score(a: &ScoredCandidate, b: &ScoredCandidate) -> Ordering {
    b.score
        .partial_cmp(&a.score)
        .unwrap_or(Ordering::Equal)
        .then_with(|| a.word.cmp(&b.word))
}

impl Predictor {
    pub fn new() -> Predictor {
        Predictor::default()
    }

    /// Whether the language typed cases `i` the Turkish way.
    fn turkic(&self) -> bool {
        turkic::applies(&self.primary_language)
    }

    /// `text` in small letters as the language typed writes them: a Turkish
    /// `İ` is `i` and its `I` is `ı`, so `İyi` is looked up as the `iyi` the
    /// lists hold.
    pub fn lowered(&self, text: &str) -> String {
        if self.turkic() {
            turkic::lower(text)
        } else {
            text.to_lowercase()
        }
    }

    /// `suggestion` in the capitals `typed` was written in, as the language
    /// typed cases its letters.
    pub fn match_case(&self, typed: &str, suggestion: &str) -> String {
        match_case_in(typed, suggestion, self.turkic())
    }

    // ---- Vietnamese ----

    fn vietnamese(&self) -> bool {
        self.primary_language == vietnamese::LANGUAGE
    }

    /// [`Self::old_tone_style`], when the language typed is one it is about.
    fn tone_style(&self) -> Option<bool> {
        self.old_tone_style.filter(|_| self.vietnamese())
    }

    /// `word` under the other tone style, when it has another spelling and
    /// the styles count.
    fn tone_twin(&self, word: &str) -> Option<String> {
        self.tone_style().and_then(|_| vietnamese::other_tone_style(word))
    }

    /// `word` in the tone style in use, except that the word `typed` stays as
    /// it was typed: somebody who went back to a hòa is not offered hoà for it.
    fn in_tone_style(&self, word: &str, typed: &str) -> String {
        let Some(old) = self.tone_style() else {
            return word.to_string();
        };
        if !typed.is_empty() && (word == typed || vietnamese::other_tone_style(word).as_deref() == Some(typed)) {
            return typed.to_string();
        }
        vietnamese::place_tones(word, old)
    }

    /// `walked`, best first, with each word that came back in both tone
    /// styles made one, in the style to offer. Left as two, they would be
    /// each other's closest rival, and no correction to either could clear
    /// the gate. The phone's `mergeToneStyles`.
    fn merge_tone_styles(&self, lower: &str, walked: Vec<ScoredCandidate>) -> Vec<ScoredCandidate> {
        if self.tone_style().is_none() {
            return walked;
        }
        let mut merged: Vec<ScoredCandidate> = Vec::with_capacity(walked.len());
        let mut place: HashMap<String, usize> = HashMap::new();
        for mut c in walked {
            c.word = self.in_tone_style(&c.word, lower);
            match place.get(&c.word) {
                Some(&at) => {
                    let kept = &mut merged[at];
                    kept.dict_score = kept.dict_score.max(c.dict_score);
                    kept.user_score = kept.user_score.max(c.user_score);
                }
                None => {
                    place.insert(c.word.clone(), merged.len());
                    merged.push(c);
                }
            }
        }
        merged
    }

    /// How far `c`, a word the walk found for `lower`, falls behind on a
    /// Vietnamese strip for not being spelled as Vietnamese is: `vau`
    /// completed to Vault and Vaughan ahead of every Vietnamese reading,
    /// because the downloaded list holds the names its web text quotes. Not
    /// the word as typed, not one of the user's own, and not one another
    /// language of the mix lists. The phone's `foreignShapeDamp`.
    fn foreign_shape_damp(&self, c: &ScoredCandidate, lower: &str) -> f64 {
        if !self.vietnamese() || !c.dict_score.is_finite() || c.user_score.is_finite() {
            return 0.0;
        }
        let word = c.word.to_lowercase();
        let theirs = || self.owning_languages(&word).iter().any(|l| l != vietnamese::LANGUAGE);
        if word == lower || vietnamese::spells_vietnamese(&word) || theirs() {
            return 0.0;
        }
        FOREIGN_SHAPE_DAMP.ln()
    }

    /// Brings the lexicon's trie up to date, and the other tone style of its
    /// words with it, so a name kept as Thuý is found under thúy too.
    fn refresh(&mut self) {
        self.lexicon.refresh();
        if self.tone_style().is_none() || self.own_twins.0 == self.lexicon.built {
            return;
        }
        let twins = match &self.lexicon.trie {
            Some(own) => vietnamese::tone_twins(|word| own.frequency_of(word)),
            None => Vec::new(),
        };
        self.own_twins = (self.lexicon.built, (!twins.is_empty()).then(|| WordList::of(&twins)));
    }

    // ---- sources ----

    /// Each list's multiplier: on its counts as stored, or, `ranked`, on the
    /// scale the walk reads them at ([`rank_scale_of`]).
    fn scales(&self, ranked: bool) -> Scales {
        let top_of = |list: &WordList| if ranked { ranked_top(list) } else { list.top() };
        let active_top = self.dictionary.as_ref().map_or(0, top_of);
        let custom_top = self.custom.as_ref().map_or(0, top_of);
        let active = scaled_weight(active_top, 1.0, REFERENCE_TOP_FREQUENCY);
        let custom = scaled_weight(custom_top, CUSTOM_WORD_WEIGHT, REFERENCE_TOP_FREQUENCY);
        let primary_top = (active_top as f64 * active).max(custom_top as f64 * custom);
        let primary_top = if primary_top > 0.0 {
            primary_top
        } else {
            REFERENCE_TOP_FREQUENCY
        };
        let secondary = self
            .secondaries
            .iter()
            .map(|(lang, list)| {
                scaled_weight(
                    top_of(list),
                    SECONDARY_WORD_WEIGHT,
                    primary_top * SECONDARY_SCALE_SHARE,
                ) * self.secondary_confidence.get(lang).copied().unwrap_or(1.0)
            })
            .collect();
        Scales {
            active,
            custom,
            secondary,
        }
    }

    /// Every dictionary-tier list with its multiplier.
    fn dictionary_tier(&self) -> Vec<(&WordList, f64)> {
        self.tier(false).into_iter().map(|(list, w, _)| (list, w)).collect()
    }

    /// [`Predictor::dictionary_tier`] as the walk ranks it: each list with
    /// its multiplier on the scale it is read at, and that scale.
    fn rank_tier(&self) -> Vec<(&WordList, f64, RankScale)> {
        self.tier(true)
    }

    fn tier(&self, ranked: bool) -> Vec<(&WordList, f64, RankScale)> {
        let s = self.scales(ranked);
        let scale = |list: &WordList| if ranked { rank_scale_of(list) } else { RankScale::RAW };
        let factors = self.field_factors();
        let factor = |lang: &str| factors.get(lang).copied().unwrap_or(1.0);
        let primary = factor(&self.primary_language);
        let mut out = Vec::new();
        if let Some(d) = &self.dictionary {
            out.push((d, s.active * primary, scale(d)));
        }
        if let Some(c) = &self.custom {
            out.push((c, s.custom * primary, scale(c)));
        }
        for ((lang, list), w) in self.secondaries.iter().zip(s.secondary) {
            if w > 0.0 {
                out.push((list, w * factor(lang), scale(list)));
            }
        }
        out
    }

    // ---- the field's language ----

    fn mix_languages(&self) -> Vec<&str> {
        let mut out = vec![self.primary_language.as_str()];
        out.extend(self.secondaries.iter().map(|(l, _)| l.as_str()));
        out.retain(|l| !l.is_empty());
        out
    }

    /// The languages of the mix that know `word`; empty without a mix, so a
    /// keyboard with one language records nothing.
    pub fn owning_languages(&self, word: &str) -> HashSet<String> {
        let mut out = HashSet::new();
        if self.secondaries.is_empty() {
            return out;
        }
        let key = key_of(word);
        if !self.primary_language.is_empty()
            && (self.dictionary.as_ref().is_some_and(|d| d.contains(&key))
                || self.custom.as_ref().is_some_and(|d| d.contains(&key)))
        {
            out.insert(self.primary_language.clone());
        }
        for (lang, list) in &self.secondaries {
            if list.contains(&key) {
                out.insert(lang.clone());
            }
        }
        if let Some(l) = self.lexicon.language_of(&key) {
            if !l.is_empty() {
                out.insert(l.to_string());
            }
        }
        out
    }

    /// The one language of the mix a committed `word` counts towards in
    /// [`LanguageMixConfidence`]: the primary where its lists hold the word,
    /// the first secondary that does otherwise, and the primary for a word
    /// none knows. None without a mix, which has nothing to weigh.
    pub fn usage_language(&self, word: &str) -> Option<&str> {
        if self.secondaries.is_empty() {
            return None;
        }
        let owners = self.owning_languages(&self.lowered(word));
        let primary = self.primary_language.as_str();
        let owner = self.secondaries.iter().map(|(l, _)| l.as_str()).find(|l| owners.contains(*l));
        Some(if owners.contains(primary) { primary } else { owner.unwrap_or(primary) })
    }

    /// A fresh field: the app's habit first, then the words already there,
    /// oldest first.
    pub fn seed_field(&mut self, words: &[&str], prior: Option<&Prior>) {
        self.field_mix.reset();
        if self.secondaries.is_empty() {
            return;
        }
        if let Some(p) = prior {
            self.field_mix.seed_prior(p);
        }
        for w in words {
            let owners = self.owning_languages(w);
            self.field_mix.record(&owners);
        }
    }

    /// One word committed in the field.
    pub fn record_field(&mut self, word: &str) {
        if self.secondaries.is_empty() {
            return;
        }
        let owners = self.owning_languages(word);
        self.field_mix.record(&owners);
    }

    /// One weight factor per mix language from the field's shares:
    /// `e^(shift·ramp·delta)` against its strongest rival; none while the
    /// field says nothing.
    fn field_factors(&self) -> HashMap<String, f64> {
        let mut out = HashMap::new();
        if self.field_detection_shift <= 0.0 {
            return out;
        }
        let Some(shares) = self.field_mix.shares() else {
            return out;
        };
        let langs = self.mix_languages();
        if langs.len() < 2 {
            return out;
        }
        for lang in &langs {
            let rival = langs
                .iter()
                .filter(|o| *o != lang)
                .map(|o| shares.share_of(o))
                .fold(0.0, f64::max);
            let delta = shares.share_of(lang) - rival;
            if delta != 0.0 {
                out.insert(
                    lang.to_string(),
                    (self.field_detection_shift * shares.ramp * delta).exp(),
                );
            }
        }
        out
    }

    /// The language the field is written in: the primary unless detection
    /// is on and another mix language clearly leads its words.
    pub fn detected_language(&self) -> &str {
        let active = self.primary_language.as_str();
        if active.is_empty() || self.field_detection_shift <= 0.0 {
            return active;
        }
        let Some(shares) = self.field_mix.shares() else {
            return active;
        };
        let mut top = active;
        let mut top_share = shares.share_of(active);
        for lang in self.mix_languages() {
            let share = shares.share_of(lang);
            if share > top_share {
                top = lang;
                top_share = share;
            }
        }
        if top_share - shares.share_of(active) >= DETECTED_MARGIN {
            top
        } else {
            active
        }
    }

    fn walk_sources(&self) -> Vec<WalkSource<'_>> {
        let mut out: Vec<WalkSource> = self
            .rank_tier()
            .into_iter()
            .map(|(list, w, scale)| WalkSource {
                walker: list.dict(),
                log_weight: w.ln(),
                tier: Tier::Dictionary,
                scale,
            })
            .collect();
        let twins = self.own_twins.1.as_ref().filter(|_| self.tone_style().is_some());
        for t in self.lexicon.trie.iter().chain(twins) {
            out.push(WalkSource {
                walker: t.dict(),
                log_weight: USER_WORD_WEIGHT.ln(),
                tier: Tier::User,
                scale: RankScale::RAW,
            });
        }
        out
    }

    /// Whether any list the user cannot edit holds `word`.
    pub fn in_dictionaries(&self, word: &str) -> bool {
        let key = key_of(word);
        self.dictionary.as_ref().is_some_and(|d| d.contains(&key))
            || self.custom.as_ref().is_some_and(|d| d.contains(&key))
            || self.secondaries.iter().any(|(_, d)| d.contains(&key))
    }

    /// Known to any list or the lexicon.
    pub fn is_known_word(&self, word: &str) -> bool {
        self.in_dictionaries(word)
            || self.lexicon.contains(word)
            || self.tone_twin(&key_of(word)).is_some_and(|twin| self.lexicon.contains(&twin))
            || self.portuguese_enclitic(word)
            || self.spell_accepted(word)
    }

    /// Whether [`Self::checker`] accepts `word` as typed, case and all, or it
    /// is Arabic, a known stem with a pronoun ending, which the checker and
    /// the lists both cover only in part. Short words are left to the lists.
    /// The phone's `spellAccepted`.
    fn spell_accepted(&self, word: &str) -> bool {
        let long_enough = |w: &str| w.chars().count() >= MIN_SPELL_CHECK_LENGTH;
        let accepts = |w: &str| long_enough(w) && self.checker.as_ref().is_some_and(|c| c(w));
        if !long_enough(word) {
            return false;
        }
        accepts(word)
            || self.arabic()
                && arabic_clitics::has_known_stem(&self.lowered(word), &|stem| {
                    self.in_dictionaries(stem) || self.lexicon.contains(stem) || accepts(stem)
                })
    }

    fn arabic(&self) -> bool {
        self.primary_language == arabic_clitics::LANGUAGE
    }

    /// Whether Portuguese is one of the languages being typed.
    fn writes_portuguese(&self) -> bool {
        self.mix_languages().into_iter().any(|l| apostrophes::base(l) == portuguese_clitics::LANGUAGE)
    }

    /// Whether `word` is a Portuguese verb with its pronoun on (cortá-lo),
    /// which no list holds.
    fn portuguese_enclitic(&self, word: &str) -> bool {
        word.contains('-')
            && self.writes_portuguese()
            && portuguese_clitics::is_enclitic(&self.lowered(word), &|w| self.in_dictionaries(w) || self.lexicon.contains(w))
    }

    fn dictionary_frequency_of(&self, word: &str) -> i32 {
        self.dictionary_tier()
            .into_iter()
            .map(|(list, w)| scaled(list.frequency_of(word), w))
            .max()
            .unwrap_or(0)
    }

    fn dictionary_score(&self, lower: &str) -> f64 {
        let mut best = f64::NEG_INFINITY;
        for (list, w) in self.dictionary_tier() {
            if let Some(node) = list.dict().node_for(lower) {
                if list.dict().is_word(node) {
                    best = best.max(w.ln() + ln1p(list.dict().frequency(node) as f64));
                }
            }
        }
        best
    }

    /// [`Predictor::dictionary_score`] on the walk's ranking scale: what a
    /// reading put on the strip beside the walk's own words scores.
    fn rank_score(&self, lower: &str) -> f64 {
        let mut best = f64::NEG_INFINITY;
        for (list, w, scale) in self.rank_tier() {
            if let Some(node) = list.dict().node_for(lower) {
                if list.dict().is_word(node) {
                    best = best.max(w.ln() + scale.ln1p(list.dict().frequency(node)));
                }
            }
        }
        best
    }

    /// A walk candidate's dictionary score with its list's counts read as
    /// stored, for the rules measured as "N times commoner" on raw counts
    /// (the typo and accent shadows): the walk's frequency term swapped for
    /// the raw one, every price it paid kept.
    fn raw_dict_score(&self, c: &ScoredCandidate) -> f64 {
        if !c.dict_score.is_finite() || self.rank_tier().iter().all(|(_, _, scale)| scale.is_raw()) {
            return c.dict_score;
        }
        c.dict_score - self.rank_score(&c.word) + self.dictionary_score(&c.word)
    }

    /// Whether `word` must not be offered or used as a correction: withheld,
    /// or a German spelling nothing but a counted list vouches for.
    fn suppressed(&self, word: &str) -> bool {
        self.withheld(word) || self.outdated(word)
    }

    /// Whether `word` is an old German spelling the user has not asked for.
    /// Having learned it is not asking: what autocorrect put in is learned
    /// like anything else. Adding it by hand is.
    fn outdated(&self, word: &str) -> bool {
        if !word.contains(['ß', 'ẞ']) {
            return false;
        }
        let lower = self.lowered(word);
        self.old_german(&lower) && !self.lexicon.is_added_by_hand(&lower) && !self.is_vouched(word)
    }

    /// Whether `lower` is one of [`old_german`]'s spellings and German is what
    /// it is written in: the language being typed, or one riding beside it
    /// whose list is the only one to hold the word. Such a word is never
    /// offered, and never replaced once typed. The phone's `keepsOldSpelling`.
    pub fn old_german(&self, lower: &str) -> bool {
        if !old_german::contains(lower) {
            return false;
        }
        let german = |language: &str| apostrophes::base(language) == old_german::LANGUAGE;
        if german(&self.primary_language) {
            return true;
        }
        let holds = |list: &WordList| list.contains(lower);
        self.secondaries.iter().any(|(l, _)| german(l))
            && !self.secondaries.iter().any(|(l, list)| !german(l) && holds(list))
            && !self.dictionary.iter().chain(&self.custom).any(holds)
    }

    /// [`Self::suppressed`] for a reason of the user's own or their settings.
    fn withheld(&self, word: &str) -> bool {
        if self.blacklist.is_empty() && self.offensive.is_empty() && self.regional_avoid.is_empty() && self.hidden.is_none() {
            return false;
        }
        let key = key_of(word);
        let blocked = |key: &str| self.blacklist.contains(key) || self.hidden.as_ref().is_some_and(|h| h(key));
        blocked(&key)
            || self.offensive.contains(&key)
            || self.regionally_avoided(&key)
            || self.tone_twin(&key).is_some_and(|twin| blocked(&twin))
    }

    fn regionally_avoided(&self, key: &str) -> bool {
        self.regional_avoid.contains(key)
            && !self.dictionary.as_ref().is_some_and(|d| d.contains(key))
            && !self.lexicon.is_added_by_hand(key)
    }

    fn rank_offset(&self, word: &str) -> f64 {
        let key = key_of(word);
        self.rank_offsets
            .get(&key)
            .or_else(|| self.rank_offsets.get(&self.tone_twin(&key)?))
            .map_or(0.0, |s| *s as f64 * RANK_OFFSET_STEP)
    }

    // ---- the walk ----

    fn ranked(&self, lower: &str, limit: usize) -> Vec<ScoredCandidate> {
        self.ranked_with(lower, limit, &self.habits)
    }

    fn ranked_with(
        &self,
        lower: &str,
        limit: usize,
        habits: &dyn EditHabits,
    ) -> Vec<ScoredCandidate> {
        let k = (limit * 2).max(WALK_K);
        let sources = self.walk_sources();
        let typed: Vec<u16> = lower.encode_utf16().collect();
        let taps = self.taps.borrow();
        let scoring = match &self.touch {
            Some(model) if taps.len() == typed.len() && taps.iter().any(Option::is_some) => {
                Some(TouchScoring::new(model, taps.clone()))
            }
            _ => None,
        };
        let walked = fuzzy::search_units(
            &sources,
            &typed,
            &self.proximity,
            k / 2,
            &mut self.ws.borrow_mut(),
            fuzzy::default_max_edits(typed.len()).max(self.typo_allowance(typed.len())),
            scoring.as_ref(),
            habits,
            None,
        )
        .into_iter()
        .map(|c| ScoredCandidate {
            word: String::from_utf16_lossy(&c.word),
            score: c.score,
            edit_cost: c.edit_cost,
            edits: c.edits,
            completed_chars: c.completed_chars,
            tier: c.tier,
            dict_score: c.dict_score,
            user_score: c.user_score,
            accents: c.accents,
            slips: c.slips,
        })
        .collect();
        self.merge_tone_styles(lower, self.damp_mismatched_languages(walked))
    }

    /// The edit budget [`Self::typo_percent`] gives a word of `length`
    /// letters, or 0 when it is off.
    fn typo_allowance(&self, length: usize) -> u32 {
        if self.typo_percent == 0 {
            return 0;
        }
        let edits = length as u64 * u64::from(self.typo_percent) / 100;
        edits.clamp(1, u64::from(MAX_TYPO_EDITS)) as u32
    }

    /// [`Self::suggest`] for a word typed with `taps`, one per character.
    pub fn suggest_touch(&mut self, composing: &str, previous: &[&str], limit: usize, taps: &[Option<(f32, f32)>]) -> Vec<String> {
        *self.taps.borrow_mut() = taps.to_vec();
        let out = self.suggest(composing, previous, limit);
        self.taps.borrow_mut().clear();
        out
    }

    /// [`Self::decide_after`] for a word typed with `taps`, one per character.
    pub fn decide_touch(&mut self, word: &str, timing: f64, previous: Option<&str>, taps: &[Option<(f32, f32)>]) -> Decision {
        *self.taps.borrow_mut() = taps.to_vec();
        let out = self.decide_after(word, timing, previous);
        self.taps.borrow_mut().clear();
        out
    }

    /// The words before the caret, oldest first, for the context model: the
    /// sentence so far (the caller starts a new list at each sentence end).
    pub fn set_lm_context(&self, words: &[&str]) {
        if let Some(lm) = &self.lm {
            lm.borrow_mut().set_context(self.lm_prefix, words);
        }
    }

    /// The mean distance of the current word's taps to the nearest key
    /// centre, in key widths: how little the keys say. `None` without taps.
    fn tap_spread(&self) -> Option<f64> {
        let model = self.touch.as_ref()?;
        let taps = self.taps.borrow();
        let distances: Vec<f64> = taps.iter().filter_map(|t| t.and_then(|p| model.nearest_distance(p))).collect();
        if distances.is_empty() {
            None
        } else {
            Some(distances.iter().sum::<f64>() / distances.len() as f64)
        }
    }

    /// ln P(`word` next) from the context model, when it has one.
    /// ln P(`word` next) for a word the model lists, `None` otherwise: the
    /// per-keystroke question (blend, rerank, the gate's candidates).
    fn lm_logprob(&self, word: &str) -> Option<f32> {
        self.lm.as_ref().and_then(|lm| lm.borrow_mut().logprob_listed(word))
    }

    /// ln P(`word` next) with unknown words spelled in pieces: once per
    /// commit, for the typed word the gate judges.
    fn lm_logprob_pieces(&self, word: &str) -> Option<f32> {
        self.lm.as_ref().and_then(|lm| lm.borrow_mut().logprob(word))
    }

    /// The context model's rank for `word` here and the entropy of its
    /// next-word distribution; `None`s without a model.
    fn lm_gate_view(&self, word: &str) -> (Option<u32>, Option<f32>) {
        match &self.lm {
            Some(lm) => {
                let mut s = lm.borrow_mut();
                (s.rank_of(word), Some(s.entropy()))
            }
            None => (None, None),
        }
    }

    /// Learned-only words tagged with another language yield to this one's.
    fn damp_mismatched_languages(&self, ranked: Vec<ScoredCandidate>) -> Vec<ScoredCandidate> {
        let active = self.detected_language();
        if active.is_empty() {
            return ranked;
        }
        let mut changed = false;
        let mut out: Vec<ScoredCandidate> = ranked
            .into_iter()
            .map(|mut c| {
                let pure_user =
                    c.dict_score == f64::NEG_INFINITY && c.user_score != f64::NEG_INFINITY;
                if pure_user
                    && self
                        .lexicon
                        .language_of(&c.word)
                        .is_some_and(|t| t != active)
                {
                    c.score -= lang_mismatch_damp();
                    c.user_score -= lang_mismatch_damp();
                    changed = true;
                }
                c
            })
            .collect();
        if changed {
            out.sort_by(by_score);
        }
        out
    }

    /// A spelling the lists hold only as a corpus typo (#244).
    /// A word the user added is not one, however few lists agree.
    fn typo_shadowed(&self, lower: &str) -> bool {
        self.shadowed_by_typo(lower, TYPO_SHADOW_RATIO)
    }

    /// [`Self::typo_shadowed`] at a one-edit word `ratio` times commoner.
    fn shadowed_by_typo(&self, lower: &str, ratio: f64) -> bool {
        if self.lexicon.is_added_by_hand(lower) || self.curated_holds(lower) {
            return false;
        }
        let mut typed = f64::NEG_INFINITY;
        let mut holders = Vec::new();
        for (list, w) in self.dictionary_tier() {
            if let Some(node) = list.dict().node_for(lower) {
                if list.dict().is_word(node) {
                    let f = list.dict().frequency(node);
                    typed = typed.max(w.ln() + ln1p(f as f64));
                    holders.push((list, f));
                }
            }
        }
        if holders.is_empty() {
            return false;
        }
        let fix = self
            .ranked(lower, fuzzy::AUTOCORRECT_K / 2)
            .into_iter()
            .take(fuzzy::AUTOCORRECT_K)
            .filter(|c| c.edits == 1 && c.completed_chars == 0 && !self.suppressed(&c.word))
            .map(|c| self.raw_dict_score(&c))
            .fold(f64::NEG_INFINITY, f64::max);
        if fix == f64::NEG_INFINITY || fix - typed < ratio.ln() {
            return false;
        }
        holders
            .iter()
            .all(|(list, f)| list.rank_of_frequency(*f) > TYPO_SHADOW_MIN_RANK)
    }

    /// The fix to ask about for a listed spelling too near a typo to wave
    /// through and too far from one to rewrite: `verg` for `very`, a tenth of
    /// the way to a corpus typo ([`Self::typo_shadowed`]). The word stands;
    /// [`Self::decide`] offers the fix. None for a word the user, or
    /// [`Self::vouched`], stands behind. `lower` is `word` in small letters.
    /// The phone's `rareSpellingFix`.
    pub fn rare_spelling_fix(&self, word: &str, lower: &str) -> Option<String> {
        if lower.encode_utf16().count() < RARE_SPELLING_MIN_LENGTH
            || self.lexicon.is_established(lower, self.learned_word_min_count)
            || self.known_compound(lower)
            || self.is_vouched(word)
            || !self.shadowed_by_typo(lower, RARE_SPELLING_RATIO)
        {
            return None;
        }
        let mut best: Option<ScoredCandidate> = None;
        let near = self.ranked(lower, fuzzy::AUTOCORRECT_K / 2).into_iter().take(fuzzy::AUTOCORRECT_K);
        for c in near.filter(|c| c.edits == 1 && c.completed_chars == 0 && !self.suppressed(&c.word)) {
            if best.as_ref().is_none_or(|b| c.dict_score > b.dict_score) {
                best = Some(c);
            }
        }
        let fix = best?.word;
        (self.stats.penalty(lower, &fix) == Penalty::None).then(|| self.match_case(word, &fix))
    }

    /// The lists of `language` out of the mix's, with their weights.
    fn language_tier(&self, language: &str, ranked: bool) -> Vec<(&WordList, f64, RankScale)> {
        let own: Vec<&WordList> = if language == self.primary_language {
            self.dictionary.iter().chain(&self.custom).collect()
        } else {
            self.secondaries.iter().filter(|(l, _)| l == language).map(|(_, list)| list).collect()
        };
        self.tier(ranked).into_iter().filter(|(list, _, _)| own.iter().any(|o| std::ptr::eq(*o, *list))).collect()
    }

    fn curated_holds(&self, lower: &str) -> bool {
        self.curated.iter().any(|l| self.language_tier(l, false).iter().any(|(list, _, _)| list.contains(lower)))
    }

    fn is_vouched(&self, word: &str) -> bool {
        self.vouched.as_ref().is_some_and(|v| v(word)) || self.spell_accepted(word)
    }

    /// A spelling far rarer than its own accented twin: `zle` for `źle`.
    /// Never a word the user added, nor one typed with marks of its own:
    /// Vietnamese `đen` is not `đến` with its tone left off.
    fn accent_shadowed(&self, lower: &str) -> bool {
        if self.lexicon.is_added_by_hand(lower) || accents::has_marks(lower) || self.curated_holds(lower) {
            return false;
        }
        let twin = self
            .ranked(lower, fuzzy::AUTOCORRECT_K / 2)
            .into_iter()
            .filter(|c| c.edits == 0 && c.completed_chars == 0 && c.accents > 0)
            .map(|c| self.raw_dict_score(&c) + c.accents as f64 * fuzzy::cost_accent())
            .fold(f64::NEG_INFINITY, f64::max);
        if twin == f64::NEG_INFINITY {
            return false;
        }
        let typed = self.dictionary_score(lower);
        typed != f64::NEG_INFINITY && twin - typed >= ACCENT_SHADOW_RATIO.ln()
    }

    fn known_compound(&self, lower: &str) -> bool {
        if !lower.contains('-') {
            return false;
        }
        let parts: Vec<&str> = lower.split('-').collect();
        (2..=MAX_COMPOUND_PARTS).contains(&parts.len())
            && parts
                .iter()
                .all(|p| !p.is_empty() && (self.in_dictionaries(p) || self.lexicon.contains(p)))
            || self.portuguese_enclitic(lower)
    }

    /// Completions of the part after `lower`'s last hyphen, each put back
    /// behind the parts in front of it. Only when every part in front is a
    /// word, so a dash inside a code or an address completes nothing, and
    /// corrections of the last part only when it is not a word already.
    /// Lifted by how often the word follows the part before the hyphen:
    /// `avez-v` is *avez-vous* long before it is *avez-ville*. The phone's
    /// `compoundTailCandidates`.
    fn compound_tails(&self, lower: &str, limit: usize) -> Vec<(String, f64)> {
        let Some((front, tail)) = lower.rsplit_once('-').filter(|(f, t)| !f.is_empty() && !t.is_empty()) else {
            return Vec::new();
        };
        let word = |p: &str| self.in_dictionaries(p) || self.lexicon.contains(p);
        let parts: Vec<&str> = front.split('-').collect();
        if parts.len() >= MAX_COMPOUND_PARTS || !parts.iter().all(|p| !p.is_empty() && word(p)) {
            return Vec::new();
        }
        let before = parts.last().copied().unwrap_or_default();
        let known = word(tail);
        // The taps on the last part's own keys.
        let taps = self.taps.borrow().clone();
        let own = if taps.len() == lower.encode_utf16().count() {
            taps[taps.len() - tail.encode_utf16().count()..].to_vec()
        } else {
            Vec::new()
        };
        self.taps.replace(own);
        let walked = self.ranked(tail, limit);
        self.taps.replace(taps);
        walked
            .into_iter()
            .filter(|c| (c.edits == 0 || !known) && !c.word.contains(['-', ' ']))
            .map(|c| {
                let word = key_of(&c.word);
                let boost = context_boost(self.context_count(before, None, &word));
                (format!("{front}-{word}"), c.score - COMPOUND_TAIL_DAMP + boost)
            })
            .collect()
    }

    /// The completions of the stem after `lower`'s Arabic prefix, with the
    /// prefix put back, a little below the words the lists complete `lower`
    /// to directly. Completions only: a correction of the stem is a guess on
    /// top of a guess. The phone's `arabicPrefixCandidates`.
    fn arabic_prefixed(&self, lower: &str, limit: usize) -> Vec<(String, f64)> {
        let Some((prefix, stem)) = arabic_clitics::split(lower) else {
            return Vec::new();
        };
        // The taps are the whole word's, not the stem's.
        let taps = self.taps.take();
        let walked = self.ranked(stem, limit);
        self.taps.replace(taps);
        walked
            .into_iter()
            .filter(|c| c.edits == 0 && !c.word.contains(' '))
            .map(|c| (key_of(&c.word), c.score - ARABIC_PREFIX_DAMP))
            // A stem that already carries the article does not take it twice.
            .filter(|(word, _)| !(prefix.ends_with("ال") && word.starts_with("ال")))
            .map(|(word, score)| (format!("{prefix}{word}"), score))
            // The checker's rules have the last word on the pair.
            .filter(|(whole, _)| self.checker.as_ref().is_none_or(|accepts| accepts(whole)))
            .collect()
    }

    /// `lower` read as a listed stem and a pronoun ending, finished or just
    /// begun: كتاب offers كتابها and كتابهم, مدرستك offers مدرستكم. A stem and
    /// ending are a guess the lists can't check, so only with a
    /// [`Self::checker`], and only the forms it vouches for
    /// ([`arabic_clitics::takes`]). At the stem's own score, less a damp that
    /// keeps them behind the words the lists complete to. The phone's
    /// `arabicEndingCandidates`.
    fn arabic_endings(&self, lower: &str) -> Vec<(String, f64)> {
        let Some(accepts) = &self.checker else {
            return Vec::new();
        };
        let mut out = Vec::new();
        for e in arabic_clitics::endings(lower) {
            if e.whole == lower {
                continue;
            }
            let stem = self.rank_score(&e.stem);
            if stem.is_finite() && arabic_clitics::takes(&e, accepts) {
                let damp = if e.typed_ending > 0 { ARABIC_PREFIX_DAMP } else { ARABIC_ENDING_DAMP };
                out.push((e.whole, stem - damp));
            }
        }
        out
    }

    /// `words`, the suggestions for `typed`, read a part at a time (#413):
    /// every made-up compound keeps the parts before the last hyphen exactly
    /// as they were typed, its last part is cased the way the part being
    /// typed is, and that part is its label. A word known whole
    /// ([`Self::is_whole_compound`], or `whole`: a contact, an app), one that
    /// changes an earlier part, an address and a phrase come back as they
    /// are, with no label. A part that is hidden on its own is left out,
    /// unless it is what was typed. None when `typed` has no part after a
    /// hyphen yet, and when nothing in `words` is shown by its part. The
    /// phone's `compoundParts`.
    pub fn compound_parts(&self, typed: &str, words: &[String], whole: impl Fn(&str) -> bool) -> Option<CompoundParts> {
        let cut = typed.rfind('-').filter(|cut| *cut > 0)?;
        let (head, tail) = typed.split_at(cut + 1);
        if tail.is_empty() {
            return None;
        }
        // One letter in capitals is the start of a name or of a word in
        // capitals, and only the rest of what was typed tells which.
        let case_model = if tail.encode_utf16().count() == 1 && letters_all_upper(typed) { typed } else { tail };
        let mut out = CompoundParts::default();
        for word in words {
            let rest = after_ignoring_case(head, word)
                .filter(|r| !r.is_empty() && !r.contains(|c: char| c == '-' || c == '@' || c.is_whitespace()))
                .filter(|_| !self.is_whole_compound(word) && !whole(word));
            let Some(rest) = rest else {
                if !out.words.contains(word) {
                    out.words.push(word.clone());
                }
                continue;
            };
            // What was typed stays exactly that, whatever case its list has.
            let part = if after_ignoring_case(typed, word) == Some("") {
                tail.to_string()
            } else {
                let part = self.match_case(case_model, &self.display_of(&self.lowered(rest)));
                if self.suppressed(&part) {
                    continue;
                }
                part
            };
            let written = format!("{head}{part}");
            if !out.words.contains(&written) {
                out.words.push(written.clone());
            }
            out.labels.insert(written, part);
        }
        (!out.labels.is_empty()).then_some(out)
    }

    /// Whether a word list or the user's own words hold `word`, a hyphenated
    /// one, as a whole. Its parts being words is not enough.
    pub fn is_whole_compound(&self, word: &str) -> bool {
        let lower = self.lowered(word);
        self.in_dictionaries(&lower)
            || self.lexicon.is_established(&lower, self.learned_word_min_count)
            || self.portuguese_enclitic(&lower)
    }

    // ---- the strip ----

    /// A known word's nearest slips, below it on the strip (#979): up to
    /// `KNOWN_WORD_SLIPS` one-edit words, best first, each at its own score
    /// but never above `KNOWN_WORD_SLIP_GAP` under the word typed. The phone's
    /// `SuggestionEngine.knownWordSlips`; autocorrect still leaves the word alone.
    /// With a word before it, they are chosen out of `KNOWN_WORD_SLIP_POOL`
    /// by what the words before say of each (`slips_by_context`).
    fn known_word_slips(&self, lower: &str, walked: &[ScoredCandidate], previous: &[&str]) -> Vec<(String, f64)> {
        let Some(typed) = walked
            .iter()
            .find(|c| c.edits == 0 && c.completed_chars == 0 && c.word.to_lowercase() == lower)
            .map(|c| c.score)
        else {
            return Vec::new();
        };
        let ceiling = typed - KNOWN_WORD_SLIP_GAP;
        let key = key_of(lower);
        let prev = previous.first().map(|p| self.lowered(p)).filter(|p| !p.is_empty());
        let prev2 = previous.get(1).map(|p| self.lowered(p)).filter(|p| !p.is_empty());
        let pool: Vec<(String, f64)> = walked
            .iter()
            .filter(|c| c.edits == 1 && c.completed_chars == 0 && key_of(&c.word) != key)
            // The word with a hyphen in it is not a slip.
            .filter(|c| c.word.replace('-', "").to_lowercase() != lower)
            .filter(|c| !self.suppressed(&c.word))
            .take(if prev.is_some() { KNOWN_WORD_SLIP_POOL } else { KNOWN_WORD_SLIPS })
            .map(|c| (c.word.clone(), c.score))
            .collect();
        self.slips_by_context(pool, prev.as_deref(), prev2.as_deref())
            .into_iter()
            .take(KNOWN_WORD_SLIPS)
            .map(|(word, score)| (word, score.min(ceiling)))
            .collect()
    }

    /// `pool`, a known word's one-edit words best first, reordered by what
    /// the words before say of each (#979): `is` typed for `us` after a word
    /// the user writes `us` after. Each is lifted by the same bounded context
    /// boost the strip gives every candidate; with no evidence for any of
    /// them the walk's order stands. The phone's `SuggestionEngine.byContext`.
    fn slips_by_context(&self, pool: Vec<(String, f64)>, prev: Option<&str>, prev2: Option<&str>) -> Vec<(String, f64)> {
        let Some(prev) = prev else { return pool };
        if pool.len() < 2 {
            return pool;
        }
        let lifts: Vec<f64> = pool
            .iter()
            .map(|(word, _)| {
                let candidate = word.to_lowercase();
                let count = self.context_count(prev, prev2, &candidate);
                if count > 0 {
                    context_boost(count)
                } else if self.english_sources && self.seeds.follows(prev, &candidate) {
                    seed_context_boost()
                } else {
                    0.0
                }
            })
            .collect();
        if lifts.iter().all(|l| *l == 0.0) {
            return pool;
        }
        let mut order: Vec<usize> = (0..pool.len()).collect();
        // Stable, so ties keep the walk's order.
        order.sort_by(|a, b| {
            (pool[*b].1 + lifts[*b]).partial_cmp(&(pool[*a].1 + lifts[*a])).unwrap_or(Ordering::Equal)
        });
        order.into_iter().map(|i| pool[i].clone()).collect()
    }

    /// Korean words the jamo `buffer` could be the start of, commonest first,
    /// out of every list and the user's own: the syllable being typed is still
    /// open, so ㅎㅏㄴ reaches 하나 as well as 한국. Not the block it spells
    /// already, which is the word as typed.
    pub fn jamo_completions(&mut self, buffer: &str, limit: usize) -> Vec<String> {
        self.refresh();
        let composed = hangul::compose(buffer);
        let mut found: HashMap<String, f64> = HashMap::new();
        for source in self.walk_sources() {
            for (word, count) in hangul::completions(source.walker, buffer, &composed, limit + 1) {
                let score = source.log_weight + source.scale.ln1p(count);
                let best = found.entry(word).or_insert(score);
                *best = best.max(score);
            }
        }
        found.retain(|word, _| *word != composed && !self.suppressed(word));
        let mut words: Vec<(String, f64)> = found.into_iter().collect();
        words.sort_by(|a, b| b.1.total_cmp(&a.1).then_with(|| a.0.cmp(&b.0)));
        words.into_iter().take(limit).map(|word| word.0).collect()
    }

    /// The strip for `composing`, `previous` nearest first. Next words when
    /// nothing is being typed.
    pub fn suggest(&mut self, composing: &str, previous: &[&str], limit: usize) -> Vec<String> {
        if !self.own_words_hidden {
            return self.suggest_all(composing, previous, limit);
        }
        let mut words = self.suggest_all(composing, previous, limit.saturating_mul(OWN_WORDS_DEPTH));
        words.retain(|word| self.offered_without_own(word, composing));
        words.truncate(limit);
        words
    }

    /// Whether `word`, offered for `composing`, is another language's, the
    /// user's own, or no word at all. The phone's `offeredWithoutOwn`.
    fn offered_without_own(&self, word: &str, composing: &str) -> bool {
        if word == composing || !word.chars().any(is_letter) {
            return true;
        }
        if word.contains(' ') {
            return word.split(' ').all(|part| self.offered_without_own(part, composing));
        }
        let lower = self.lowered(word);
        if self.owning_languages(&lower).iter().any(|language| *language != self.primary_language)
            || self.lexicon.is_added_by_hand(word)
        {
            return true;
        }
        // A reading of another language's phonetic scheme (मराठी for `marathi`).
        let script = |text: &str| text.chars().next().map(|c| CodePointMapData::<Script>::new().get(c));
        !composing.is_empty() && script(word) != script(composing)
    }

    /// [`Self::suggest`] before [`Self::own_words_hidden`] has its say.
    fn suggest_all(&mut self, composing: &str, previous: &[&str], limit: usize) -> Vec<String> {
        self.refresh();
        if composing.is_empty() {
            return self.next_words(previous, limit);
        }
        let lower = self.lowered(composing);
        let known = self.is_known_word(&lower)
            && !self.typo_shadowed(&lower)
            || self.known_compound(&lower)
            || self.spell_accepted(composing);
        let mut merged: HashMap<String, f64> = HashMap::new();
        let put = |merged: &mut HashMap<String, f64>, w: String, s: f64| {
            let e = merged.entry(w).or_insert(f64::NEG_INFINITY);
            *e = e.max(s);
        };
        let walked = self.ranked(&lower, limit);
        // The letters typed with an accent put back, where that spells
        // another listed word: `e` is also *é*, `so` *só*.
        let accent_twin = if known && !self.vietnamese() {
            self.accent_twin_of(&lower, &walked)
        } else {
            None
        };
        let mut slips: Vec<String> = Vec::new();
        if known {
            for (word, score) in self.known_word_slips(&lower, &walked, previous) {
                slips.push(word.to_lowercase());
                put(&mut merged, word, score);
            }
        }
        if self.arabic() {
            for (word, score) in self.arabic_prefixed(&lower, limit).into_iter().chain(self.arabic_endings(&lower)) {
                put(&mut merged, word, score);
            }
        }
        // A Portuguese verb with its pronoun on, typed in full, begun after
        // the hyphen or typed with no hyphen at all: `cortá-l` and `cortalo`
        // offer cortá-lo. Each scores a little below the verb it hangs on, so
        // the verb typed alone still leads its own forms.
        if self.writes_portuguese() {
            let is_word = |w: &str| self.in_dictionaries(w) || self.lexicon.contains(w);
            for reading in portuguese_clitics::readings(&lower, &is_word).into_iter().take(CLITIC_MAX) {
                let score = self.rank_score(&reading.host);
                if score.is_finite() {
                    put(&mut merged, reading.word, score - CLITIC_DAMP);
                }
            }
        }
        // A compound typed a part at a time ("auto-sp"): the lists hold only
        // the commonest compounds whole, so the last part is completed as a
        // word of its own and offered behind the parts already typed.
        let tails = self.compound_tails(&lower, limit);
        let mut whole: Vec<String> = Vec::new();
        if !tails.is_empty() {
            whole.extend(
                walked
                    .iter()
                    .filter(|c| c.edits == 0 && c.completed_chars > 0 && c.word.contains('-') && c.word.to_lowercase().starts_with(&lower))
                    .map(|c| c.word.clone()),
            );
        }
        for c in walked {
            if c.edits > 0 && known {
                continue;
            }
            let score = c.score - self.foreign_shape_damp(&c, &lower);
            put(&mut merged, c.word, score);
        }
        // What a Vietnamese syllable could be with more marks on it: the walk
        // has no place for the rarer ones, and does not read a letter with
        // one mark as the same letter with two.
        let mut tone_forms: HashSet<String> = HashSet::new();
        if self.vietnamese() {
            for (form, score) in vietnamese::forms_in(&lower, &self.walk_sources()) {
                let form = self.in_tone_style(&form, &lower);
                put(&mut merged, form.clone(), score);
                tone_forms.insert(form);
            }
        }
        let forms_lead = self.tone_forms_first && lower.chars().count() >= 2;
        let forms_ahead = |order: Vec<String>| -> Vec<String> {
            if !forms_lead || tone_forms.is_empty() {
                return order;
            }
            let (mut forms, rest): (Vec<String>, Vec<String>) =
                order.into_iter().partition(|w| tone_forms.contains(&w.to_lowercase()));
            forms.extend(rest);
            forms
        };
        // The compounds a list holds whole go just over the best made-up one,
        // in their own order: a made-up one scores as its last part does, and
        // that is often one of the commonest words there are (`grands-p` is
        // *grands-parents* before it is *grands-pour*).
        if let Some(top) = tails.iter().map(|t| t.1).reduce(f64::max) {
            let score = |w: &String| merged.get(w).copied().unwrap_or(f64::NEG_INFINITY);
            whole.sort_by(|a, b| score(b).total_cmp(&score(a)));
            for (i, word) in whole.into_iter().enumerate() {
                put(&mut merged, word, top + COMPOUND_FOUNDED_LEAD - i as f64 * FOLLOWER_STEP);
            }
            for (word, score) in tails {
                put(&mut merged, word, score);
            }
        }
        if !known && self.autocorrect_splits {
            for (text, score) in self.split_candidates(&lower) {
                put(&mut merged, text, score);
            }
        }
        if let Some((spelling, score, _)) = self.apostrophe_reading(&lower) {
            put(&mut merged, spelling, score);
        }
        // The context model in score space: each candidate the model knows
        // moves by its preference over the engine's current leader, so a
        // "by" the keys explain as well as "buy" gives way after "want to"
        // while a far-fetched candidate the model likes cannot climb over the
        // keys' evidence. Bounded, and silent when the leader is unknown.
        if self.lm_blend > 0.0 && self.lm.is_some() && merged.len() > 1 {
            let leader = merged.iter().max_by(|a, b| a.1.partial_cmp(b.1).unwrap_or(Ordering::Equal)).map(|(w, _)| w.clone());
            if let Some(reference) = leader.and_then(|w| self.lm_logprob(&w)) {
                let weight = lm_blend_for(self.lm_blend, self.lm_blend_slope, self.tap_spread());
                let shifts: Vec<(String, f64)> = merged
                    .keys()
                    .filter_map(|w| self.lm_logprob(w).map(|lp| (w.clone(), (weight * (lp - reference) as f64).clamp(-self.lm_blend_cap, self.lm_blend_cap))))
                    .collect();
                for (w, shift) in shifts {
                    if let Some(score) = merged.get_mut(&w) {
                        *score += shift;
                    }
                }
            }
        }
        if let Some(prev) = previous.first().map(|p| self.lowered(p)) {
            let prev2 = previous.get(1).map(|p| self.lowered(p));
            for (word, score) in merged.iter_mut() {
                let candidate = word.to_lowercase();
                let count = self.context_count(&prev, prev2.as_deref(), &candidate);
                let boost = if count > 0 {
                    context_boost(count)
                } else if self.english_sources && self.seeds.follows(&prev, &candidate) {
                    seed_context_boost()
                } else {
                    0.0
                };
                *score += boost;
            }
        }
        if !self.context_words.is_empty() {
            for (word, score) in merged.iter_mut() {
                if self.context_words.contains(&word.to_lowercase()) {
                    *score += app_recency_boost();
                }
            }
        }
        if self.register != Register::Neutral {
            let shift = if self.register == Register::Casual {
                casual_informal_boost()
            } else {
                -formal_informal_damp()
            };
            for (word, score) in merged.iter_mut() {
                if informal(word) {
                    *score += shift;
                }
            }
        }
        self.carry_followers(&lower, known, &mut merged, previous);
        if !self.rank_offsets.is_empty() {
            for (word, score) in merged.iter_mut() {
                *score += self.rank_offset(word);
            }
        }
        let mut by_key: HashMap<String, (String, f64)> = HashMap::new();
        for (word, score) in merged {
            let key = if self.tone_style().is_some() { key_of(&self.in_tone_style(&word, &lower)) } else { key_of(&word) };
            match by_key.get(&key) {
                Some((_, s)) if *s >= score => {}
                _ => {
                    by_key.insert(key, (word, score));
                }
            }
        }
        let mut ranked: Vec<(String, f64)> = by_key.into_values().collect();
        ranked.sort_by(|a, b| {
            b.1.partial_cmp(&a.1)
                .unwrap_or(Ordering::Equal)
                .then_with(|| a.0.cmp(&b.0))
        });
        let mut ranked: Vec<String> = forms_ahead(ranked.into_iter().map(|(w, _)| w).collect())
            .into_iter()
            .filter(|w| !self.suppressed(w))
            .take(limit.max(RERANK_POOL))
            .collect();
        let head = if self.context_rerank {
            self.rerank(previous, &ranked[..ranked.len().min(RERANK_POOL)])
        } else {
            None
        };
        if let Some(head) = head {
            let rest: Vec<String> = ranked.into_iter().filter(|w| !head.contains(w)).collect();
            ranked = head.into_iter().chain(rest).collect();
        }
        // A slip stays behind the word typed, whatever context says of it. The
        // typed letters with an apostrophe put back are no slip.
        if let Some(at) = ranked.iter().position(|w| w.to_lowercase() == lower) {
            let (jumped, kept): (Vec<String>, Vec<String>) =
                ranked[..at].iter().cloned().partition(|w| {
                    let letters: String = w.chars().filter(|c| c.is_alphanumeric()).collect();
                    slips.contains(&w.to_lowercase()) && letters.to_lowercase() != lower
                });
            if !jumped.is_empty() {
                let tail = ranked[at + 1..].to_vec();
                let typed = ranked[at].clone();
                ranked = kept.into_iter().chain([typed]).chain(jumped).chain(tail).collect();
            }
        }
        // Again after the rerank, which may have moved them.
        let ranked = forms_ahead(ranked);
        let slots = if self.visible_slots == 0 { 3 } else { self.visible_slots };
        accent_twin_beside(ranked, &lower, accent_twin, limit.min(slots))
            .into_iter()
            .take(limit)
            .map(|w| {
                if w.contains('@') {
                    w
                } else {
                    self.match_case(composing, &self.display_form(&w, &lower))
                }
            })
            .collect()
    }

    /// Another listed word `lower`'s letters spell once an accent is put
    /// back, for a word typed that is a word itself. The walk's own reading
    /// first; a short word's walk fills with the longer words its letters
    /// begin, so the lists are then read directly. Only the lists of the
    /// language typed: with French beside English, `the` is not offered
    /// *thé*. The phone's `accentTwinOf`.
    fn accent_twin_of(&self, lower: &str, walked: &[ScoredCandidate]) -> Option<String> {
        let mut own = self.rank_tier();
        let primary = self.dictionary.iter().chain(&self.custom).count();
        if primary > 0 {
            own.truncate(primary);
        }
        let listed = |w: &str| own.iter().any(|(list, _, _)| list.contains(w));
        let found = walked.iter().find(|c| {
            c.edits == 0
                && c.completed_chars == 0
                && c.accents > 0
                && c.word.to_lowercase() != lower
                && !self.suppressed(&c.word)
                && listed(&c.word.to_lowercase())
        });
        if let Some(c) = found {
            return Some(c.word.clone());
        }
        let (word, _) = accented_lookup(lower, &own, &accents::is_accent_of, true)?;
        (word.to_lowercase() != lower && !self.suppressed(&word)).then_some(word)
    }

    /// The phone's `NgramReranker`: each candidate's rank, less a step per
    /// place, plus the bounded evidence of the phrases it would end — the
    /// user's trigram, bigram and skip-grams, the pack's, the seed pairs,
    /// the field's recent words. None when no candidate has any.
    fn rerank(&self, previous: &[&str], candidates: &[String]) -> Option<Vec<String>> {
        let prev = self.lowered(previous.first()?);
        if is_sentinel(&prev) || candidates.is_empty() {
            return None;
        }
        let prev2 = previous.get(1).map(|p| self.lowered(p));
        let prev3 = previous.get(2).map(|p| self.lowered(p));
        let recent: HashSet<String> = self.recent_words.iter().map(|w| self.lowered(w)).collect();
        let lex = &self.lexicon;
        let pack_bigram =
            |a: &str, b: &str| self.ngrams.as_ref().map_or(0, |p| p.bigram_count(a, b));
        let pack_trigram = |a: &str, b: &str, c: &str| {
            self.ngrams.as_ref().map_or(0, |p| p.trigram_count(a, b, c))
        };
        let frequency = self
            .dictionary
            .as_ref()
            .map_or(0, |d| d.frequency_of(&prev));
        // An unknown word before: the word before it speaks instead.
        let skip = prev2
            .as_deref()
            .filter(|_| frequency == 0 && !lex.contains(&prev));
        let term = |weight: f64, count: i32, cap: f64| {
            (weight * (1.0 + count.max(0) as f64).ln()).min(cap)
        };
        // The context model's say: how much more (or less) it expects each
        // candidate than the engine's own first choice, in ranks, capped.
        // A word it does not know moves nothing, and neither does anything
        // when it does not know the leader.
        let lm_terms: Option<Vec<f64>> = self.lm.as_ref().and_then(|_| {
            let scores: Vec<Option<f32>> = candidates.iter().map(|w| self.lm_logprob(w)).collect();
            let reference = scores.first().copied().flatten()?;
            Some(
                scores
                    .iter()
                    .map(|s| match s {
                        Some(lp) => (self.lm_weight * (*lp - reference) as f64).clamp(-self.lm_cap, self.lm_cap),
                        None => 0.0,
                    })
                    .collect(),
            )
        });
        let mut any = lm_terms.as_ref().is_some_and(|t| t.iter().any(|v| *v != 0.0));
        let mut scored: Vec<(usize, &String, f64)> = candidates
            .iter()
            .enumerate()
            .map(|(i, word)| {
                let w = word.to_lowercase();
                let user3 = prev2
                    .as_deref()
                    .map_or(0, |p2| lex.trigram_count(p2, &prev, &w));
                let user2 = lex.bigram_count(&prev, &w);
                let skip1 = prev2.as_deref().map_or(0, |p2| lex.skip1gram_count(p2, &w));
                let skip2 = prev3.as_deref().map_or(0, |p3| lex.skip2gram_count(p3, &w));
                let pack3 = prev2.as_deref().map_or(0, |p2| pack_trigram(p2, &prev, &w));
                let pack2 = pack_bigram(&prev, &w);
                let seed = if self.english_sources {
                    self.seeds.count(&prev, &w)
                } else {
                    0
                };
                let skip_user = skip.map_or(0, |s| lex.bigram_count(s, &w));
                let skip_pack = skip.map_or(0, |s| pack_bigram(s, &w));
                let evidence = term(1.2, user3, 2.5)
                    + term(0.8, user2, 2.0)
                    + term(0.5, skip1, 1.2)
                    + term(0.4, skip2, 1.1)
                    + term(0.6, pack3 / PACK_COUNT_SCALE, 1.5)
                    + term(0.45, pack2 / PACK_COUNT_SCALE, 1.2)
                    + term(0.4, seed, 1.5)
                    + term(0.5, skip_user, 1.2)
                    + term(0.3, skip_pack / PACK_COUNT_SCALE, 0.8)
                    + if recent.contains(&w) { 0.3 } else { 0.0 };
                if evidence > 0.0 {
                    any = true;
                }
                let lm = lm_terms.as_ref().map_or(0.0, |t| t[i]);
                (i, word, -(i as f64) + evidence + lm)
            })
            .collect();
        if !any {
            return None;
        }
        // Kotlin's sortedByDescending is stable: a tie keeps the rank order.
        scored.sort_by(|a, b| {
            b.2.partial_cmp(&a.2)
                .unwrap_or(Ordering::Equal)
                .then(a.0.cmp(&b.0))
        });
        Some(scored.into_iter().map(|(_, w, _)| w.clone()).collect())
    }

    /// The spelling a lower-case candidate is offered in.
    pub fn display_of(&self, word: &str) -> String {
        if word.is_empty() || key_of(word) != word {
            return word.to_string();
        }
        if let Some(own) = self.lexicon.display_of(word) {
            return own.to_string();
        }
        // The capital the user gave it in the other Vietnamese tone style.
        let twin = self.tone_twin(word);
        let twins_own = twin.as_deref().and_then(|t| self.lexicon.display_of(t));
        if let Some(own) = twins_own.and_then(vietnamese::other_tone_style) {
            return own;
        }
        self.listed_capital(word).unwrap_or_else(|| word.to_string())
    }

    /// [`Self::list_capital`] where the word has one in both Vietnamese tone
    /// styles. One word in two tone styles has one case, and a capital only
    /// one of them has says less than the other's small letter: the
    /// Vietnamese list has Thuỷ oftener than thuỷ, and thủy far oftener than
    /// Thủy. The phone's `listSpelling`.
    fn listed_capital(&self, key: &str) -> Option<String> {
        self.list_capital(key)
            .filter(|_| self.tone_twin(key).is_none_or(|t| self.list_capital(&t).is_some()))
    }

    /// The capital a word `lower` is written with, or None when it is written
    /// in small letters: the lists', or one the user pinned where no list
    /// writes the word small. A capital the user's own memory only learned
    /// counts where a list agrees, and small letters learned are the word as
    /// typed rather than a choice. The phone's `capitalOf`, less the contacts
    /// and the system's dictionary, which this does not see.
    pub fn capital_of(&self, lower: &str) -> Option<String> {
        let listed = self.listed_capital(lower);
        let own = self.lexicon.display_of(lower);
        let agreed = |own: &str| listed.as_deref() == Some(own);
        let spelling = if self.lexicon.is_case_pinned(lower) {
            own.filter(|own| agreed(own) || !self.in_dictionaries(lower)).map(str::to_string)
        } else {
            match own {
                Some(own) if own != lower => agreed(own).then(|| own.to_string()),
                _ => listed,
            }
        };
        spelling.filter(|s| s != lower)
    }

    /// `decision` with its fix spelled as the list writes the word (#1539):
    /// `fruhstuck` corrects to *Frühstück*, the noun's capital included. Only
    /// for a `word` typed with no capital at all, since a shifted or shouted
    /// one has already given the fix its case, and only for a fix that came
    /// out in small letters. The phone's `withListCapital`.
    fn with_list_capital(&self, word: &str, mut decision: Decision) -> Decision {
        if word != self.lowered(word) {
            return decision;
        }
        for fix in [&mut decision.apply, &mut decision.offer].into_iter().flatten() {
            if fix.contains(' ') || *fix != self.lowered(fix) || self.suppressed(fix) {
                continue;
            }
            if let Some(cased) = self.capital_of(fix) {
                *fix = cased;
            }
        }
        decision
    }

    /// [`Self::display_of`] in the Vietnamese tone style in use. Not for a
    /// word that carries its own capitals: a name is spelled as its owner
    /// spells it. `typed` is the word typed so far; see
    /// [`Self::in_tone_style`].
    fn display_form(&self, word: &str, typed: &str) -> String {
        if self.tone_style().is_none() || word.contains(char::is_uppercase) {
            return self.display_of(word);
        }
        self.display_of(&self.in_tone_style(word, typed))
    }

    /// The capitals the lists write `key` with. The phone's `listSpellingOf`.
    fn list_capital(&self, key: &str) -> Option<String> {
        let primary = || list_spelling_in(self.capitals.as_ref()?, key, self.turkic());
        if self.secondary_capitals.is_empty() {
            return primary();
        }
        let of = |lang: &str| list_spelling_in(self.secondary_capitals.get(lang)?, key, turkic::applies(lang));
        if self.vietnamese() && !vietnamese::spells_vietnamese(key) {
            let owners = self.owning_languages(key);
            let mut theirs = self.mix_languages().into_iter().skip(1).filter(|l| owners.contains(*l)).peekable();
            if theirs.peek().is_some() {
                let spelled: Option<Vec<String>> = theirs.map(of).collect();
                return spelled?.into_iter().next();
            }
        }
        if let Some(own) = primary() {
            return Some(own);
        }
        if self.dictionary.iter().chain(&self.custom).any(|list| list.contains(key)) {
            return None;
        }
        self.secondaries.iter().find_map(|(lang, _)| of(lang))
    }

    /// The most any store has seen `candidate` after `prev`, each in either
    /// Vietnamese tone style while one is in use: a pair is kept under the
    /// style it was written in.
    fn context_count(&self, prev: &str, prev2: Option<&str>, candidate: &str) -> i32 {
        let (prev_twin, twin) = (self.tone_twin(prev), self.tone_twin(candidate));
        let mut best = 0;
        for before in std::iter::once(prev).chain(prev_twin.as_deref()) {
            for word in std::iter::once(candidate).chain(twin.as_deref()) {
                best = best.max(self.context_count_of(before, prev2, word));
            }
        }
        best
    }

    fn context_count_of(&self, prev: &str, prev2: Option<&str>, candidate: &str) -> i32 {
        let mut best = self.lexicon.bigram_count(prev, candidate);
        if let Some(p2) = prev2 {
            best = best.max(self.lexicon.trigram_count(p2, prev, candidate) * 2);
        }
        if let Some(pack) = &self.ngrams {
            best = best.max(pack.bigram_count(prev, candidate) / PACK_COUNT_SCALE);
            if let Some(p2) = prev2 {
                best = best.max(pack.trigram_count(p2, prev, candidate) * 2 / PACK_COUNT_SCALE);
            }
        }
        best
    }

    /// What follows `previous` (nearest first): the user's phrases, then the
    /// corpus pack, then the seed pairs.
    pub fn next_words(&self, previous: &[&str], limit: usize) -> Vec<String> {
        if self.next_word_reach == NextWordReach::Off {
            return Vec::new();
        }
        let personal = self.next_word_reach.personal_only();
        let mut ordered = self.follower_order(previous, limit, personal);
        // What follows the last word in its other Vietnamese tone style.
        if let Some(twin) = previous.first().and_then(|p| self.tone_twin(&self.lowered(p))) {
            let mut before = previous.to_vec();
            before[0] = &twin;
            ordered.extend(self.follower_order(&before, limit, personal));
        }
        let mut result: Vec<String> = ordered
            .into_iter()
            .filter(|w| !self.suppressed(w) && !is_sentinel(w))
            .take(limit)
            .collect();
        if self.register == Register::Formal {
            result.sort_by_key(|w| informal(w));
        }
        if !self.rank_offsets.is_empty() {
            result.sort_by_key(|w| -self.rank_offsets.get(&key_of(w)).copied().unwrap_or(0));
        }
        let mut keys = HashSet::new();
        result
            .into_iter()
            .map(|w| self.display_form(&w, ""))
            .filter(|w| keys.insert(key_of(w)))
            .collect()
    }

    /// Every word expected after `previous`, best evidence first and
    /// unfiltered: what [`Self::next_words`] offers on an empty buffer, and
    /// what [`Self::carry_followers`] keeps once letters are typed. With
    /// `personal` set, only the user's own pairs and triples and the context
    /// model: skip-grams, the corpus pack and the seed pairs stay out.
    fn follower_order(&self, previous: &[&str], limit: usize, personal: bool) -> Vec<String> {
        let Some(prev) = previous.first().map(|p| self.lowered(p)) else {
            return Vec::new();
        };
        let prev2 = previous.get(1).map(|p| self.lowered(p));
        let prev3 = previous.get(2).map(|p| self.lowered(p));
        let opening = is_sentinel(&prev);
        // What the user's own typing expects, best first: the two words
        // before, then the one before. A pair typed once is not a habit yet
        // and waits, or every word ever typed after `the` would lead the
        // strip after `the` for good. A triple typed once stays ahead.
        let mut habits: Vec<String> = Vec::new();
        let mut lead: Option<String> = None;
        if let Some(p2) = &prev2 {
            let mut triples = self.lexicon.next_words_after(p2, &prev, limit.max(TRIPLE_POOL));
            lead = next_words::lead(&triples, |w| self.lexicon.trigram_count(p2, &prev, w)).cloned();
            triples.truncate(limit);
            habits = triples;
        }
        let mut once: Vec<String> = Vec::new();
        for word in self.lexicon.next_words(&prev, limit) {
            if habits.contains(&word) {
                continue;
            }
            if self.lexicon.bigram_count(&prev, &word) >= PERSONAL_PAIR_HABIT {
                habits.push(word);
            } else {
                once.push(word);
            }
        }
        // The context model's likeliest next words, taking turns with the
        // habits. A sentence's first word has nothing for a model to read,
        // so there the habits stay in front.
        let mut model: Vec<String> = Vec::new();
        let mut model_sure = false;
        if self.lm_next_words {
            if let Some(lm) = &self.lm {
                for (word, logprob) in lm.borrow_mut().top(limit, LM_NEXT_WORD_FLOOR) {
                    model_sure |= logprob >= next_words::SURE;
                    model.push(word);
                }
            }
        }
        let mut ordered = if opening { habits } else { next_words::blend(lead.as_ref(), habits, &model) };
        // An English phrase nearly everyone ends one way goes first while the
        // model is unsure, behind the user's own strong habit.
        if !opening && !personal && !model_sure && self.english_sources {
            let endings = next_words::common_endings(prev3.as_deref(), prev2.as_deref(), &prev);
            ordered = next_words::endings_ahead(ordered, lead.as_ref(), endings);
        }
        let mut add = |words: Vec<String>| {
            for w in words {
                if !ordered.contains(&w) {
                    ordered.push(w);
                }
            }
            ordered.len()
        };
        // Gappy pairs are weaker evidence: offered on an empty strip, read by
        // the rerank, never carried.
        if !personal {
            if let Some(p2) = &prev2 {
                add(self.lexicon.skip1_followers(p2, limit));
            }
            if let Some(p3) = &prev3 {
                add(self.lexicon.skip2_followers(p3, limit));
            }
        }
        // At a sentence's start the model's words come here; either way they
        // are before the corpus pack, which the model reads the same text as.
        add(model);
        if personal {
            add(once);
            return ordered;
        }
        if let Some(pack) = &self.ngrams {
            if let Some(p2) = &prev2 {
                add(pack.next_words_after(p2, &prev, limit));
            }
            add(pack.next_words(&prev, limit));
        }
        // A sentence's first word has no pack to speak for it, so there the
        // seeds, or the language's own openers, are the corpus.
        if opening {
            add(if self.english_sources { self.seeds.next_words(&prev) } else { self.openers.clone() });
        }
        add(once);
        if self.english_sources && !opening {
            add(self.seeds.next_words(&prev));
        }
        // A word joined with hyphens that no pair knows whole (French
        // `fais-moi`) is followed by what follows its last part.
        if add(Vec::new()) < limit {
            if let Some((_, tail)) = prev.rsplit_once('-').filter(|(_, tail)| !tail.is_empty()) {
                add(self.lexicon.next_words(tail, limit));
                if let Some(pack) = &self.ngrams {
                    add(pack.next_words(tail, limit));
                }
            }
        }
        // An unknown word before the caret is read through: "met Priya" still
        // offers what follows "met".
        if add(Vec::new()) < limit {
            if let Some(p2) = &prev2 {
                add(self.lexicon.next_words(p2, limit));
                if let Some(pack) = &self.ngrams {
                    add(pack.next_words(p2, limit));
                }
            }
        }
        ordered
    }

    /// Keeps the words the empty strip predicted on the strip while the keys
    /// still spell their start: a follower outside the walk's top
    /// [`WALK_K`] for a short prefix never reached `merged`, so no context
    /// boost could bring it back. Up to [`NextWordReach::carry`] of the first
    /// [`FOLLOWER_POOL`] followers continuing `lower` go in, in their own
    /// order, `follower_lead` above the best other candidate. Only the
    /// user's own followers and the context model's unless `follower_corpus`
    /// is set, on `typing_eval` the corpus pack's cost a new user keystrokes,
    /// and the ones the strip was showing, whatever predicted them
    /// ([`Self::visible_slots`]). The phone's
    /// `SuggestionEngine.carryFollowers`.
    fn carry_followers(&self, lower: &str, known: bool, merged: &mut HashMap<String, f64>, previous: &[&str]) {
        if previous.is_empty() {
            return;
        }
        let key = key_of(lower);
        if key.is_empty() {
            return;
        }
        let reach = self.next_word_reach;
        if reach.carry() == 0 {
            return;
        }
        let key_len = key.chars().count();
        let mut shown = Vec::new();
        if self.visible_slots > 0 {
            shown = self.next_words(previous, self.visible_slots.max(SHOWN_FOLLOWER_ASK));
            shown.truncate(self.visible_slots);
        }
        let personal = !self.follower_corpus && reach.carry_personal_only();
        let mut keys = HashSet::new();
        let carried: Vec<String> = shown
            .into_iter()
            .chain(self.follower_order(previous, FOLLOWER_POOL, personal).into_iter().map(|w| self.in_tone_style(&w, "")))
            .filter(|w| {
                let k = key_of(w);
                k.chars().count() > key_len && k.starts_with(&key)
            })
            .filter(|w| !is_sentinel(w) && !self.suppressed(w))
            .filter(|w| keys.insert(key_of(w)))
            .take(reach.carry())
            .collect();
        if carried.is_empty() {
            return;
        }
        let mut typed_score = f64::NEG_INFINITY;
        let mut anchor = f64::NEG_INFINITY;
        for (word, score) in merged.iter() {
            if key_of(word) == key {
                typed_score = typed_score.max(*score);
            } else {
                anchor = anchor.max(*score);
            }
        }
        if anchor == f64::NEG_INFINITY {
            anchor = if typed_score.is_finite() { typed_score } else { 0.0 };
        }
        for (i, word) in carried.into_iter().enumerate() {
            let score = anchor + self.follower_lead - i as f64 * FOLLOWER_STEP;
            let e = merged.entry(word).or_insert(f64::NEG_INFINITY);
            *e = e.max(score);
        }
        // A listed word typed in full keeps its place ahead of them, lifted
        // over the followers: held under it, they left the strip where the
        // letters spell a rare word on the way to a common one (`su` on the
        // way to *suis*). Only a word in the running, though. One far down
        // (Polish `si` on the way to *się*) is a beginning first and goes in
        // right behind the first follower.
        if known && typed_score.is_finite() {
            let first = anchor + self.follower_lead;
            let lead = if typed_score >= anchor - TYPED_NEAR_LEAD { first + FOLLOWER_STEP } else { first - FOLLOWER_STEP / 2.0 };
            for (word, score) in merged.iter_mut() {
                if *score < lead && key_of(word) == key {
                    *score = lead;
                }
            }
        }
    }

    /// `previous` + `composing` as one word, when that word is far commoner
    /// than its rarer half: "some" "thing" -> "something". Also the word a
    /// letter next to the space bar would have made of them, had the space
    /// not taken its place: "e" "ough" -> "enough".
    pub fn join_candidate(&self, previous: Option<&str>, composing: &str) -> Option<String> {
        let prev = self.lowered(previous?);
        if is_sentinel(&prev) {
            return None;
        }
        let lower = self.lowered(composing);
        if lower.is_empty() || prev.is_empty() {
            return None;
        }
        if !prev.chars().all(char::is_alphabetic) || !lower.chars().all(char::is_alphabetic) {
            return None;
        }
        let joined = format!("{prev}{lower}");
        if joined.chars().count() > JOIN_MAX_LENGTH || self.suppressed(&joined) {
            return None;
        }
        let freq = |w: &str| self.join_frequency(w);
        // A lone "s" after a word is that word's plural left off before the
        // space: "capital s" offers "capitals". "s" is no word to weigh
        // against, so both words only have to be known.
        if lower == "s" {
            return (prev.chars().count() >= 2 && freq(&prev) > 0 && freq(&joined) > 0).then_some(joined);
        }
        if lower.chars().count() >= 2 {
            let joined_freq = freq(&joined);
            let rarer = freq(&prev).min(freq(&lower));
            if joined_freq >= JOIN_MIN_FREQ && joined_freq as f64 * JOIN_CONFIDENCE > rarer as f64 {
                return Some(joined);
            }
            if let Some(bridged) = self.bridged_join(&prev, &lower) {
                return Some(bridged);
            }
        }
        self.ending_left_off(&prev, composing)
    }

    /// How common `word` is to a join: its best list's count or the user's.
    fn join_frequency(&self, word: &str) -> i32 {
        let own = (self.lexicon.frequency_of(word) as f64 * USER_WORD_WEIGHT).min(i32::MAX as f64) as i32;
        self.dictionary_frequency_of(word).max(own)
    }

    /// The commonest of `readings` that may be offered as a joined word, when
    /// it is at least as common as a plain join's.
    fn commonest_join(&self, readings: impl Iterator<Item = String>) -> Option<(String, i32)> {
        let mut best: Option<(String, i32)> = None;
        for joined in readings {
            if joined.chars().count() > JOIN_MAX_LENGTH || self.suppressed(&joined) {
                continue;
            }
            let freq = self.join_frequency(&joined);
            if freq > best.as_ref().map_or(JOIN_MIN_FREQ - 1, |b| b.1) {
                best = Some((joined, freq));
            }
        }
        best
    }

    /// [`Self::space_adjacent_keys`] that are letters, in small ones.
    fn space_letters(&self) -> impl Iterator<Item = char> + Clone + '_ {
        let letters = self.space_adjacent_keys.chars().filter(|c| c.is_alphabetic());
        letters.map(|c| c.to_lowercase().next().unwrap_or(c))
    }

    /// Whether `lower`, typed after the space, is a fragment beside a joined
    /// word `freq` common. Not a word no list holds: a downloaded list counts
    /// `ough` from the text it was built on, and typing the slip a few times
    /// teaches it. `i to` stays two words, `to` being far commoner than
    /// *into*.
    fn is_fragment_beside(&self, lower: &str, freq: i32) -> bool {
        i64::from(self.join_frequency(lower)) * BRIDGE_FRAGMENT_RATIO < i64::from(freq)
    }

    /// [`Self::join_candidate`] across a space that took the place of a
    /// letter (#1107): the thumb meant the `n` above the space bar, so
    /// `e ough` is *enough*. The commonest word any of the letters next to
    /// the bar gives, and only while what is being typed is a fragment. The
    /// phone's `bridgedJoin`.
    fn bridged_join(&self, prev: &str, lower: &str) -> Option<String> {
        let (joined, freq) = self.commonest_join(self.space_letters().map(|c| format!("{prev}{c}{lower}")))?;
        self.is_fragment_beside(lower, freq).then_some(joined)
    }

    /// [`Self::join_candidate`] across the full stop a double space put in
    /// (#1107): two thumbs that meant `bb` hit the space bar twice, that was
    /// read as the end of a sentence, and `lo. y` stands where *lobby* was
    /// meant. Each space is tried as one of the letters next to the space
    /// bar, so two letters go between the halves. Chip only, like every join.
    /// The phone's `periodSlipJoin`.
    pub fn period_slip_join(&self, previous: Option<&str>, composing: &str) -> Option<String> {
        let prev = self.lowered(previous?);
        let lower = self.lowered(composing);
        if prev.is_empty() || lower.is_empty() || is_sentinel(&prev) {
            return None;
        }
        if !prev.chars().all(char::is_alphabetic) || !lower.chars().all(char::is_alphabetic) {
            return None;
        }
        let pairs = self.space_letters().flat_map(|a| self.space_letters().map(move |b| (a, b)));
        let (joined, freq) = self.commonest_join(pairs.map(|(a, b)| format!("{prev}{a}{b}{lower}")))?;
        // A lone letter is a fragment whatever a downloaded list counts for
        // it (`y` is a Spanish word); the joined word still has to be listed.
        (lower.chars().count() == 1 || self.is_fragment_beside(&lower, freq)).then_some(joined)
    }

    /// `prev` with `composing` back on it, when that is an ending left off
    /// before the space ([`endings`]): `love d`, `run ing`, `Frei heit`. Only
    /// where English, or German, is the one language being typed, `es` being
    /// among the commonest words of Spanish; never for a capital, which is a
    /// word's own ("Ed", "D"), nor for an ending the user added as a word.
    /// Each list is read by its own counts. The phone's `endingLeftOff`.
    fn ending_left_off(&self, prev: &str, composing: &str) -> Option<String> {
        let mut lists = self.dictionary.iter().chain(&self.custom);
        let joined = if endings::joins(composing) && self.ending_joins("en", composing) {
            lists.find_map(|list| endings::with_ending(prev, composing, &|w| list.frequency_of(w)))?
        } else if endings::joins_german(composing) && self.ending_joins("de", composing) {
            // German keeps its nouns' capitals, which the lists key in small
            // letters.
            let joined = lists.find_map(|list| endings::with_german_ending(prev, composing, &|w| list.frequency_of(w)))?;
            self.display_of(&joined)
        } else {
            return None;
        };
        (joined.chars().count() <= JOIN_MAX_LENGTH && !self.suppressed(&joined)).then_some(joined)
    }

    /// Whether `language` is the only one being typed and `ending` no word the
    /// user added.
    fn ending_joins(&self, language: &str, ending: &str) -> bool {
        apostrophes::base(self.language_or_english()) == language
            && self.secondaries.iter().all(|(l, _)| apostrophes::base(l) == language)
            && !self.lexicon.is_added_by_hand(ending)
    }

    /// Whether `rest`, letters that stand right after the caret, finish
    /// `pick` as one word: `regular` in front of `ly`. The two have to spell a
    /// word of the lists' or of the user's own, and `rest` has to be an
    /// ending no one writes by itself, so `in` in front of `to` stays two
    /// words. English and German alone. The phone's `finishesWord`.
    pub fn finishes_word(&self, pick: &str, rest: &str) -> bool {
        let (head, ending) = (self.lowered(pick), self.lowered(rest));
        let english = endings::finishes(&ending) && self.ending_joins("en", &ending);
        if !english && !(endings::joins_german(&ending) && self.ending_joins("de", &ending)) {
            return false;
        }
        let word = format!("{head}{ending}");
        if head.chars().count() < 2
            || word.chars().count() > JOIN_MAX_LENGTH
            || !head.chars().all(char::is_alphabetic)
            || self.suppressed(&word)
        {
            return false;
        }
        self.lexicon.is_added_by_hand(&word)
            || self.dictionary.iter().chain(&self.custom).any(|list| endings::holds_beside(&head, &word, &|w| list.frequency_of(w)))
    }

    /// Missing-space readings, scored by the rarer half.
    fn split_candidates(&self, word: &str) -> Vec<(String, f64)> {
        let chars: Vec<char> = word.chars().collect();
        if chars.len() < 4 || !chars.iter().all(|c| c.is_alphabetic()) {
            return Vec::new();
        }
        let freq = |part: &str| {
            let learned = if self
                .lexicon
                .is_established(part, self.learned_word_min_count)
            {
                (self.lexicon.frequency_of(part) as f64 * USER_WORD_WEIGHT).min(i32::MAX as f64)
                    as i32
            } else {
                0
            };
            self.dictionary_frequency_of(part).max(learned)
        };
        let mut out = Vec::new();
        for i in 1..chars.len() {
            let left: String = chars[..i].iter().collect();
            let left_freq = freq(&left);
            if left_freq <= 0 {
                continue;
            }
            // No split ends on one letter: that is a tokenised apostrophe.
            if chars.len() - i < 2 {
                continue;
            }
            let right: String = chars[i..].iter().collect();
            let right_freq = freq(&right);
            if right_freq > 0 {
                out.push((
                    format!("{left} {right}"),
                    ln1p(left_freq.min(right_freq) as f64 * WEIGHT_SPLIT),
                ));
            }
        }
        out
    }

    fn known_phrase(&self, left: &str, right: &str) -> bool {
        self.ngrams
            .as_ref()
            .is_some_and(|p| p.bigram_count(left, right) > 0)
            || (self.english_sources && self.seeds.follows(left, right))
            || self.lexicon.bigram_count(left, right) >= SPLIT_PAIR_MIN_USES
    }

    // ---- autocorrect ----

    /// The correction a space applies to `word`, if any.
    pub fn should_autocorrect(&mut self, word: &str) -> Option<String> {
        self.decide(word, 1.0).apply
    }

    /// What to do with `word`, which a space is about to commit.
    /// `timing` scales the gate: under 1 for fast bursts, over for slow.
    pub fn decide(&mut self, word: &str, timing: f64) -> Decision {
        self.decide_after(word, timing, None)
    }

    /// [`Self::decide`] with the word before it, which a fix the user taught
    /// for a spelling that is itself a word needs as a second witness.
    pub fn decide_after(&mut self, word: &str, timing: f64, previous: Option<&str>) -> Decision {
        self.refresh();
        self.with_list_capital(word, self.decide_letters(word, timing, previous))
    }

    /// [`Self::decide_after`] before the fix gets its list's capitals.
    fn decide_letters(&self, word: &str, timing: f64, previous: Option<&str>) -> Decision {
        let lower = self.lowered(word);
        // Whoever types *daß* writes it that way, unless they have taught a
        // fix for it.
        if self.old_german(&lower) {
            return self.with_taught_fix(word, &lower, previous, Decision::default());
        }
        if let Some(decision) = self.yo_fix(word, &lower) {
            return decision;
        }
        if self.skip_all_caps && is_all_caps(word) {
            return Decision::default();
        }
        if lower.encode_utf16().count() < 3 {
            let accent = self.short_accent_fix(word, &lower);
            if accent != Decision::default() {
                return accent;
            }
            if !self.correct_two_letter_words || lower.chars().count() != 2 {
                return Decision::default();
            }
        }
        let ordinary = keep_head(&lower, self.decide_ordinary(word, &lower, timing));
        self.with_taught_fix(word, &lower, previous, ordinary)
    }

    /// The fix a two-letter word gets: its accents put back. Romanian writes
    /// `în` and `și` dozens of times a page. An accent twin spends every key
    /// as pressed, so it is safe: it applies when the typed spelling is no
    /// word of its own, or is one only as the twin typed without its accents
    /// ([`Self::accent_shadowed`]). Two twins within [`ACCENT_SHADOW_RATIO`]
    /// of each other are offered, not applied. The phone's `shortAccentFix`.
    fn short_accent_fix(&self, word: &str, lower: &str) -> Decision {
        if lower.encode_utf16().count() != 2 || !lower.chars().all(char::is_alphabetic) {
            return Decision::default();
        }
        let known = self.in_dictionaries(lower) || self.lexicon.is_established(lower, self.learned_word_min_count);
        if known && !self.accent_shadowed(lower) || self.is_vouched(word) {
            return Decision::default();
        }
        let mut twins: Vec<(String, f64)> = self
            .ranked(lower, fuzzy::AUTOCORRECT_K / 2)
            .into_iter()
            .filter(|c| c.edits == 0 && c.completed_chars == 0 && c.accents > 0 && !self.suppressed(&c.word))
            .filter(|c| self.stats.penalty(lower, &c.word) != Penalty::Blocked)
            .map(|c| {
                let score = self.raw_dict_score(&c) + c.accents as f64 * fuzzy::cost_accent();
                (c.word, score)
            })
            .collect();
        twins.sort_by(|a, b| b.1.partial_cmp(&a.1).unwrap_or(Ordering::Equal));
        let Some((best, score)) = twins.first() else {
            return Decision::default();
        };
        let fixed = Some(self.match_case(word, best));
        let clear = twins.get(1).is_none_or(|(_, rival)| score - rival >= ACCENT_SHADOW_RATIO.ln());
        if !clear || self.stats.penalty(lower, best) != Penalty::None {
            return Decision { offer: fixed, ..Decision::default() };
        }
        Decision { apply: fixed, certainty: 1.0, ..Decision::default() }
    }

    /// `word` with the `ё` its `е` stands for put back, in Russian and
    /// Belarusian: `еще` is *ещё*, `ее` is *её*. Most people never type `ё`,
    /// and a list that only writes the word with it left the typed spelling
    /// unknown, or corrected it to something else a key away.
    ///
    /// Only for those two languages: elsewhere in Cyrillic a letter with a
    /// mark is a letter of its own (`й` is not `и`). It applies when the
    /// typed spelling is no word, or only a rare stand-in for the `ё` one
    /// ([`ACCENT_SHADOW_RATIO`]); a word both ways that is common as typed
    /// (`все` and `всё`) stands, and so does one the user added or a curated
    /// list holds. None when there is nothing to put back. The phone's
    /// `yoFix`.
    fn yo_fix(&self, word: &str, lower: &str) -> Option<Decision> {
        let ours = YO_LANGUAGES.contains(&apostrophes::base(&self.primary_language));
        if !ours || !lower.contains('е') || lower.contains('ё') {
            return None;
        }
        let dotted = |listed: u16, typed: u16| listed == 'ё' as u16 && typed == 'е' as u16;
        let (twin, twin_score) = accented_lookup(lower, &self.tier(false), &dotted, false)?;
        if twin == lower || self.suppressed(&twin) {
            return None;
        }
        let typed = self.dictionary_score(lower);
        if typed.is_finite() || self.lexicon.is_established(lower, self.learned_word_min_count) {
            let theirs = self.lexicon.is_added_by_hand(lower) || self.curated_holds(lower);
            if theirs || !typed.is_finite() || twin_score - typed < ACCENT_SHADOW_RATIO.ln() {
                return None;
            }
        }
        let fixed = Some(self.match_case(word, &twin));
        match self.stats.penalty(lower, &twin) {
            Penalty::None => Some(Decision { apply: fixed, certainty: 1.0, ..Decision::default() }),
            Penalty::Blocked => None,
            _ => Some(Decision { offer: fixed, ..Decision::default() }),
        }
    }

    /// Lays what the user has taught about `lower` over the engine's own
    /// decision: fixed by hand twice is applied, once is offered, and a
    /// spelling that is a word gives way only after three fixes with the
    /// context agreeing.
    fn with_taught_fix(
        &self,
        word: &str,
        lower: &str,
        previous: Option<&str>,
        ordinary: Decision,
    ) -> Decision {
        let Some(taught) = self.memory.fix_for(lower) else {
            return ordinary;
        };
        let fixed = taught.fixed;
        if fixed == lower || fixed.split(' ').any(|p| self.withheld(p)) {
            return ordinary;
        }
        if self.stats.penalty(lower, &fixed) != Penalty::None {
            return ordinary;
        }
        // A spelling on Never suggest is one the user does not mean,
        // whatever list holds it (#881): their fix is taught as for a typo.
        let known_typed = !self.blacklist.contains(&key_of(lower))
            && (self.in_dictionaries(lower)
                || self
                    .lexicon
                    .is_established(lower, self.learned_word_min_count));
        let applied = || Decision {
            apply: Some(self.match_case(word, &fixed)),
            certainty: taught.count as f64 / (taught.count as f64 + 1.0),
            complexity: complexity_of_edit(lower, &fixed),
            ..Decision::default()
        };
        let offered = || Decision {
            offer: Some(self.match_case(word, &fixed)),
            ..Decision::default()
        };
        if known_typed {
            if taught.count < correction_memory::APPLY_AT || !self.precedes(previous, lower, &fixed)
            {
                return ordinary;
            }
            return if taught.count >= correction_memory::APPLY_KNOWN_AT {
                applied()
            } else {
                offered()
            };
        }
        if taught.count >= correction_memory::APPLY_AT {
            return applied();
        }
        if ordinary
            .apply
            .as_ref()
            .is_some_and(|a| a.eq_ignore_ascii_case(&fixed))
        {
            return ordinary;
        }
        offered()
    }

    /// What to do with `word`, which the keys composed and Vietnamese cannot
    /// spell: `ônh` from `oonh`, `ngiêng` from `ngieeng`. Nothing for a word
    /// that is no such slip ([`vietnamese::is_slip`]). It carries a mark, so
    /// it was meant as Vietnamese, and it is no syllable, so it went wrong:
    /// fixing it adds nothing left out on purpose, which is why it needs no
    /// setting about restoring marks. The user's own words, taught fixes,
    /// undos and blocks, the all-caps rule and the confidence slider hold as
    /// in [`Self::decide_after`].
    ///
    /// `previous` is nearest first. `own_capital` is a capital pressed away
    /// from the start of a sentence, which reads as a name: that fix is
    /// offered, not applied. `taps` has one for each of the keys, or is empty.
    /// The phone's `decideVietnameseSlip`.
    pub fn decide_vietnamese_slip(
        &mut self,
        word: &str,
        keys: &VietnameseKeys<'_>,
        timing: f64,
        previous: &[&str],
        own_capital: bool,
        taps: &[Option<(f32, f32)>],
    ) -> Decision {
        if !vietnamese::is_slip(word) {
            return Decision::default();
        }
        self.refresh();
        let lower = self.lowered(word);
        let ordinary = if self.skip_all_caps && is_all_caps(word) {
            Decision::default()
        } else {
            keep_head(&lower, self.read_slip(word, &lower, keys, timing, previous, taps))
        };
        let decision = self.with_list_capital(word, self.with_taught_fix(word, &lower, previous.first().copied(), ordinary));
        let name = own_capital && word.starts_with(char::is_uppercase) && !self.in_dictionaries(&lower);
        match decision.apply {
            Some(fixed) if name => Decision { offer: Some(fixed), ..Decision::default() },
            _ => decision,
        }
    }

    /// The engine's own verdict on a slip.
    ///
    /// A word that only lacks hats or horns under its tone (`đuòng` for
    /// đường) spends every key as pressed, so no other reading rivals it.
    /// Otherwise four kinds compete: a key gone wrong, the walk's one-edit
    /// words, which know about a key left out, the onset spelled right, and a
    /// tone the ending can carry. The last two break a rule of spelling and
    /// still have to compete: put first, they made `lafc` lạc when it is là
    /// with a stray c. The onset is free, and a tone costs a far key, since
    /// the keys of two tones are seldom neighbours. The phone's `readSlip`.
    fn read_slip(
        &self,
        word: &str,
        lower: &str,
        keys: &VietnameseKeys<'_>,
        timing: f64,
        previous: &[&str],
        taps: &[Option<(f32, f32)>],
    ) -> Decision {
        let length = lower.chars().count();
        let established = |w: &str| self.lexicon.is_established(w, self.learned_word_min_count);
        let theirs = self.lexicon.is_added_by_hand(lower)
            || self.curated_holds(lower)
            || established(lower)
            || self.is_vouched(word);
        if length < 2 || theirs {
            return Decision::default();
        }
        // On the walk's scale with every key as typed; not finite unless it
        // is listed or learned.
        let slip_score = |w: &str| {
            let listed = self.rank_score(w);
            if listed.is_finite() || !established(w) {
                return listed;
            }
            USER_WORD_WEIGHT.ln() + ln1p(f64::from(self.lexicon.frequency_of(w)))
        };
        let mut found: HashMap<String, f64> = HashMap::new();
        let mut add = |candidate: &str, score: f64| {
            let stands = candidate != lower
                && score.is_finite()
                && !self.suppressed(candidate)
                && vietnamese::is_syllable(candidate);
            if stands {
                let best = found.entry(self.in_tone_style(candidate, "")).or_insert(score);
                *best = best.max(score);
            }
            stands
        };
        let mut formed = false;
        for (form, score) in vietnamese::forms_in(lower, &self.walk_sources()) {
            formed |= add(&form, score);
        }
        if let Some(respelled) = vietnamese::respelled(word) {
            add(&respelled, slip_score(&respelled));
        }
        // Two letters are too few to guess a slip from, as everywhere else.
        if !formed && length >= 3 {
            let touch = self.touch.as_ref().map(|model| (model, taps));
            for (reading, cost) in vietnamese::slip_readings(keys, &self.proximity, touch, &self.habits) {
                add(&reading, slip_score(&reading) - cost);
            }
            for spelling in vietnamese::retoned(word) {
                add(&spelling, slip_score(&spelling) - fuzzy::cost_sub_far());
            }
            for c in self.ranked(lower, fuzzy::AUTOCORRECT_K / 2).into_iter().take(fuzzy::AUTOCORRECT_K) {
                if c.slips > 0 || !(self.in_dictionaries(&c.word) || established(&c.word)) {
                    continue;
                }
                match (c.edits, c.completed_chars) {
                    (1, 0) => add(&c.word, c.score),
                    (0, 1) if c.accents == 0 => add(&c.word, c.score - fuzzy::cost_insert_adjacent()),
                    _ => false,
                };
            }
        }

        let before: Vec<String> = previous.iter().take(2).map(|p| self.lowered(p)).collect();
        let prev2 = before.get(1).filter(|p| !p.is_empty()).map(String::as_str);
        let mut readings: Vec<(String, f64, Penalty)> = found
            .into_iter()
            .filter_map(|(reading, score)| {
                let context = before.first().filter(|p| !p.is_empty()).map_or(0, |p| self.context_count(p, prev2, &reading));
                let lifted = score + context_boost(context);
                match self.stats.penalty(lower, &reading) {
                    Penalty::Blocked => None,
                    Penalty::Penalized => Some((reading, lifted - pair_penalty(), Penalty::Penalized)),
                    penalty => Some((reading, lifted, penalty)),
                }
            })
            .collect();
        readings.sort_by(|a, b| b.1.total_cmp(&a.1).then_with(|| a.0.cmp(&b.0)));
        let Some((top, score, penalty)) = readings.first() else {
            return Decision::default();
        };
        if self.list_stands_by(lower, top) {
            return Decision::default();
        }
        let adaptive = if self.adaptive_confidence { self.stats.multiplier() } else { 1.0 };
        let gate = (self.autocorrect_confidence * adaptive * timing)
            .clamp(MIN_AUTOCORRECT_CONFIDENCE, MAX_AUTOCORRECT_CONFIDENCE)
            .ln();
        let margin = score - readings.get(1).map_or(SOLO_RUNNER_UP_SCORE, |r| r.1);
        let fixed = Some(self.match_case(word, top));
        // Typed for a word of another language they write: English "dies" is
        // `díe` on Telex, and no fix to the Vietnamese gives it back.
        let foreign = self.owning_languages(&self.lowered(keys.keys)).iter().any(|l| *l != self.primary_language);
        if margin >= gate && *penalty == Penalty::None && !foreign {
            return Decision {
                apply: fixed,
                certainty: certainty_of(margin, gate),
                complexity: complexity_of_edit(lower, top),
                ..Decision::default()
            };
        }
        let offers = *penalty != Penalty::Penalized && margin >= gate * OFFER_MARGIN_FRACTION;
        Decision { offer: fixed.filter(|_| offers), ..Decision::default() }
    }

    /// Whether a word list is a reason to leave the slip `lower` alone rather
    /// than make it `fix`. The downloadable list is counted from text people
    /// typed, typos included: it holds `đợc` four times beside được's
    /// 301,963. A spelling no syllable has needs less against it than one
    /// that could be a word, so the ratio is the accent rule's. A word among
    /// the first [`TYPO_SHADOW_MIN_RANK`] of any list stands. The phone's
    /// `listStandsBy`.
    fn list_stands_by(&self, lower: &str, fix: &str) -> bool {
        let typed = self.dictionary_score(lower);
        let stands = |(list, _): (&WordList, f64)| {
            let frequency = list.frequency_of(lower);
            frequency > 0 && list.rank_of_frequency(frequency) <= TYPO_SHADOW_MIN_RANK
        };
        typed.is_finite()
            && (self.dictionary_score(fix) - typed < ACCENT_SHADOW_RATIO.ln()
                || self.dictionary_tier().into_iter().any(stands))
    }

    /// The user undid `fixed` back to `typed`. `deliberate` is a backspace
    /// on the fix itself or the undo chip; otherwise only a word that is
    /// known is believed.
    pub fn reject_correction(&mut self, typed: &str, fixed: &str, deliberate: bool) {
        self.reject_correction_for(typed, fixed, deliberate, typed);
    }

    /// [`Self::reject_correction`] where the user rewrote the fix into a
    /// third word, `survivor`, rather than back into what was typed.
    pub fn reject_correction_for(
        &mut self,
        typed: &str,
        fixed: &str,
        deliberate: bool,
        survivor: &str,
    ) {
        if typed.is_empty() || fixed.is_empty() {
            return;
        }
        if !deliberate && self.stats.memory != UndoMemory::Strict && !self.is_known_word(survivor) {
            return;
        }
        self.stats.record_revert(typed, fixed, deliberate);
        self.memory.unteach(typed, fixed);
    }

    /// The user let the correction of `typed` into `fixed` stand.
    pub fn record_kept(&mut self, typed: &str, fixed: &str) {
        self.stats.record_kept(typed, fixed);
    }

    /// The apostrophe `word` was typed without, when the space should put it
    /// in: "thats" -> "that's". None for a spelling that is a word of its own
    /// (offered on the strip instead), or one whose repair was undone.
    pub fn elide(&self, word: &str) -> Option<String> {
        let (spelling, _, shadowed) = self.apostrophe_reading(&self.lowered(word))?;
        if !shadowed {
            return None;
        }
        let out = self.match_case(word, &spelling);
        (out != word).then_some(out)
    }

    /// `lower` read as a contraction: the spelling, its strip score, and
    /// whether it is the one to commit.
    fn apostrophe_reading(&self, lower: &str) -> Option<(String, f64, bool)> {
        if !self.apostrophe_fixes {
            return None;
        }
        let mut best = self.contraction_reading(lower).or_else(|| self.elision_reading(lower, &self.primary_language));
        for (language, _) in &self.secondaries {
            if let Some(reading) = self.elision_reading(lower, language) {
                if best.as_ref().is_none_or(|b| reading.1 > b.1) {
                    best = Some(reading);
                }
            }
        }
        best
    }

    /// `lower` read as an elision typed without its apostrophe (#215): the
    /// spelling with it, its score on the strip, and whether it is the
    /// reading to commit. It is when the fused spelling is unknown to every
    /// list, or known only as a stand-in the word after the prefix outnumbers
    /// [`ELISION_SHADOW_RATIO`] times over. The score is the word's own when
    /// the fused spelling is unknown, and that less the ratio when it is a
    /// word, so a real word that splits (`tas`, `lune`) leads its elision.
    /// The phone's `elisionReading`.
    fn elision_reading(&self, lower: &str, language: &str) -> Option<(String, f64, bool)> {
        let rules = elisions::rules_for(language)?;
        let splits = rules.splits(lower);
        if splits.is_empty() {
            return None;
        }
        // The word after the prefix has to be a word of this language; the
        // fused spelling being a word is a question for the whole mix.
        let own = self.language_tier(language, false);
        let own_ranked = self.language_tier(language, true);
        if own.is_empty() {
            return None;
        }
        // The fused spelling counts as the word it is with its accents back:
        // `meme` is *même*, not an unknown spelling for *m'ème* (#1520).
        let score_of = |r: Option<(String, f64)>| r.map_or(f64::NEG_INFINITY, |r| r.1);
        let typed = score_of(accented_lookup(lower, &self.tier(false), &accents::is_accent_of, false));
        let typed_rank = score_of(accented_lookup(lower, &self.tier(true), &accents::is_accent_of, false));
        let price = ELISION_SHADOW_RATIO.ln();
        let vouched = typed != f64::NEG_INFINITY && self.curated_holds(lower);
        // A word the user added, or one the grammar says is meant as itself,
        // is offered the elision and never rewritten to it.
        let kept = self.lexicon.is_added_by_hand(lower) || rules.is_word_too(lower);
        let mut best: Option<(String, f64, bool)> = None;
        for split in splits {
            let as_typed = || list_score(split.rest, &own).map(|s| (split.rest.to_string(), s));
            let keeps_bare = rules.keeps_bare(&split);
            let word = rules
                .respelled(&split)
                .and_then(|w| list_score(w, &own).map(|s| (w.to_string(), s)))
                .or_else(|| listed_elision(&split, &own, !keeps_bare))
                .or_else(|| if keeps_bare { as_typed() } else { None })
                .or_else(|| accented_lookup(split.rest, &own, &accents::is_accent_of, false));
            let Some((word, score)) = word else { continue };
            let spelling = split.spell(&word);
            if self.suppressed(&word) || self.suppressed(&spelling) {
                continue;
            }
            // One the user took back is offered, never committed.
            let undone = self.stats.penalty(lower, &spelling) != Penalty::None;
            let known = typed != f64::NEG_INFINITY && !rules.always_elides(split.prefix);
            // A word far commoner than what follows it is not offered the
            // split at all: `quand` is not shown *qu'and*.
            if known && typed - score > ELISION_OFFER_FLOOR.ln() {
                continue;
            }
            let shown = if known {
                // As far from the typed spelling as the counts put it.
                let apart = typed_rank + (score - typed) - price;
                if kept || undone { apart.min(typed_rank - DECLARED_BEHIND) } else { apart }
            } else {
                list_score(&word.to_lowercase(), &own_ranked).unwrap_or(score)
            };
            let shadowed = !kept && !undone && (!known || (!vouched && score - typed >= price));
            if best.as_ref().is_none_or(|b| shown > b.1) {
                best = Some((spelling, shown, shadowed));
            }
        }
        best
    }

    /// `lower` as a contraction typed without its apostrophe, out of the
    /// tables ([`apostrophes`]).
    fn contraction_reading(&self, lower: &str) -> Option<(String, f64, bool)> {
        if !apostrophes::serves_language(self.language_or_english()) {
            return None;
        }
        let language = self.language_or_english();
        let Some(fixed) = apostrophes::fix(lower, language) else {
            return self.declared_reading(lower, apostrophes::offer(lower, language));
        };
        if self.stats.penalty(lower, &fixed) != Penalty::None {
            return self.declared_reading(lower, Some(fixed));
        }
        let finite = |w: &str| {
            let s = self.rank_score(w);
            if s.is_finite() {
                s
            } else {
                0.0
            }
        };
        let scored = finite(&fixed.to_lowercase()).max(finite(lower));
        Some((fixed, scored + CONTRACTION_LEAD, true))
    }

    fn declared_reading(&self, lower: &str, fixed: Option<String>) -> Option<(String, f64, bool)> {
        let fixed = fixed?;
        let typed = self.rank_score(lower);
        let own = self.rank_score(&fixed.to_lowercase());
        let score = if typed == f64::NEG_INFINITY {
            own
        } else {
            own.max(typed - DECLARED_TRAIL.ln())
                .min(typed - DECLARED_BEHIND)
        };
        (score != f64::NEG_INFINITY).then_some((fixed, score, false))
    }

    fn language_or_english(&self) -> &str {
        if self.primary_language.is_empty() {
            "en"
        } else {
            &self.primary_language
        }
    }

    /// The word `previous` should have been, given that `follower` came
    /// next: "their going" -> "they're". For a chip, never applied.
    pub fn advise(&self, previous: &str, follower: &str) -> Option<String> {
        let p = self.lowered(previous);
        let f = self.lowered(follower);
        if is_sentinel(&p) || is_sentinel(&f) || f.is_empty() || !f.chars().all(char::is_alphabetic)
        {
            return None;
        }
        let set = CONFUSABLES.iter().find(|s| s.contains(&p.as_str()))?;
        let mut best: Option<(&str, f64)> = None;
        for alt in set.iter().copied().filter(|a| *a != p) {
            let ratio = self.dominance(&p, alt, &f);
            if best.is_none_or(|(_, r)| ratio > r) {
                best = Some((alt, ratio));
            }
        }
        best.filter(|(_, r)| *r >= ADVISE_DOMINANCE)
            .map(|(alt, _)| self.match_case(previous, alt))
    }

    /// Whether the word before says `fixed` was meant where `typed` stands.
    fn precedes(&self, previous: Option<&str>, typed: &str, fixed: &str) -> bool {
        let Some(p) = previous.map(|p| self.lowered(p)) else {
            return false;
        };
        if p.is_empty() || is_sentinel(&p) {
            return false;
        }
        let t = self.lowered(typed);
        let f = self.lowered(fixed);
        let f = f.split(' ').next().unwrap_or("");
        if t.is_empty() || f.is_empty() {
            return false;
        }
        self.ratio_over_sources(|count| (count(&p, f), count(&p, &t))) >= TAUGHT_DOMINANCE
    }

    fn dominance(&self, prev: &str, alt: &str, follower: &str) -> f64 {
        self.ratio_over_sources(|count| (count(alt, follower), count(prev, follower)))
    }

    /// The best add-one ratio any one source gives, each source held to its
    /// own minimum: user counts and corpus counts never mix.
    fn ratio_over_sources(&self, pick: impl Fn(&dyn Fn(&str, &str) -> i32) -> (i32, i32)) -> f64 {
        let mut best = 0.0f64;
        let mut consider = |(win, lose): (i32, i32), min: i32| {
            if win >= min {
                best = best.max((win + 1) as f64 / (lose + 1) as f64);
            }
        };
        consider(
            pick(&|a: &str, b: &str| self.lexicon.bigram_count(a, b)),
            MIN_USER_COUNT,
        );
        if let Some(pack) = &self.ngrams {
            consider(
                pick(&|a: &str, b: &str| pack.bigram_count(a, b)),
                MIN_CORPUS_COUNT,
            );
        }
        if self.english_sources {
            consider(
                pick(&|a: &str, b: &str| self.seeds.count(a, b)),
                MIN_CORPUS_COUNT,
            );
        }
        best
    }

    fn decide_ordinary(&self, word: &str, lower: &str, timing: f64) -> Decision {
        let known = self.in_dictionaries(lower)
            || self
                .lexicon
                .is_established(lower, self.learned_word_min_count);
        if known && !self.accent_shadowed(lower) && !self.typo_shadowed(lower) {
            return Decision { offer: self.rare_spelling_fix(word, lower), ..Decision::default() };
        }
        if self.is_vouched(word) {
            return Decision::default();
        }
        if !known && self.english_sources && is_verb_form(lower, &|w| self.in_dictionaries(w)) {
            return Decision::default();
        }
        if self.known_compound(lower) {
            return Decision::default();
        }
        let digits = lower.chars().filter(char::is_ascii_digit).count();
        if digits > 0 && !self.digit_slips_possible(lower, digits) {
            return Decision::default();
        }
        // Two slipped digits in a short word are two edits, past the one a
        // walk of under five letters is allowed, so they are read directly:
        // each digit as the letters under it.
        if self.fast_typing && digits >= 2 {
            if let Some(read) = self.fast_digit_reading(lower) {
                return Decision {
                    apply: Some(self.match_case(word, &read)),
                    certainty: 1.0,
                    ..Decision::default()
                };
            }
        }
        let insert = fuzzy::cost_insert_adjacent();
        let shadowed = known;
        let typos = self.typo_allowance(lower.encode_utf16().count());
        let mixes = |c: &ScoredCandidate| c.slips > 0 && c.edits > c.slips;
        let mut shaped: Vec<ScoredCandidate> = self
            .ranked(lower, fuzzy::AUTOCORRECT_K / 2)
            .into_iter()
            .take(fuzzy::AUTOCORRECT_K)
            .filter(|c| {
                // Slips are the exception to one edit: any number of them
                // plus at most one real edit is a fix in place, and a mix of
                // the two applies only when eager (the phone's `SlipFixes`).
                // At full speed a word whose only changes are its digits put
                // back is one kind of slip made once per digit.
                let digit_fix = self.fast_typing
                    && digits > 0
                    && c.completed_chars == 0
                    && c.edits as usize <= digits
                    && digit_sub_shape(lower, &c.word, &self.proximity);
                let shape = if digit_fix {
                    true
                } else if c.slips > 0 {
                    c.completed_chars == 0
                        && c.edits - c.slips <= typos.max(1)
                        && (self.slip_fixes == SlipFixes::Eager || !mixes(c))
                } else {
                    match c.edits {
                        0 if c.accents > 0 => c.completed_chars == 0,
                        0 => c.completed_chars == 1 && c.word != lower,
                        1 => c.completed_chars == 0,
                        // A typo budget replaces the classic two-edit rule.
                        n if typos > 0 => c.completed_chars == 0 && n <= typos,
                        2 => c.completed_chars == 0 && self.autocorrect_confidence < TWO_EDIT_FIXES_BELOW,
                        _ => false,
                    }
                };
                shape
                    && !self.suppressed(&c.word)
                    && (digits == 0 || digit_sub_shape(lower, &c.word, &self.proximity))
            })
            .map(|mut c| {
                // A one-letter completion is the old insert-at-end edit.
                if c.edits == 0 && c.accents == 0 {
                    c.score -= insert;
                    c.edit_cost = insert;
                    c.edits = 1;
                    c.completed_chars = 0;
                    c.dict_score -= insert;
                    c.user_score -= insert;
                }
                c
            })
            .filter_map(|mut c| match self.stats.penalty(lower, &c.word) {
                Penalty::Blocked => None,
                Penalty::Penalized => {
                    c.score -= pair_penalty();
                    c.dict_score = f64::NEG_INFINITY;
                    c.user_score = f64::NEG_INFINITY;
                    Some(c)
                }
                Penalty::Probation => {
                    c.dict_score = f64::NEG_INFINITY;
                    c.user_score = f64::NEG_INFINITY;
                    Some(c)
                }
                Penalty::None => Some(c),
            })
            .collect();
        shaped.sort_by(by_score);
        // A reading that only puts accents back explains every keystroke.
        let accented: Vec<ScoredCandidate> = shaped
            .iter()
            .filter(|c| c.edits == 0 && c.accents > 0)
            .cloned()
            .collect();
        let candidates = if accented.is_empty() {
            shaped
        } else {
            accented
        };

        let mut best_dict: Option<&ScoredCandidate> = None;
        let mut best_user: Option<&ScoredCandidate> = None;
        for c in &candidates {
            if c.dict_score > best_dict.map_or(f64::NEG_INFINITY, |b| b.dict_score) {
                best_dict = Some(c);
            }
            if c.user_score > best_user.map_or(f64::NEG_INFINITY, |b| b.user_score) {
                best_user = Some(c);
            }
        }
        let two_sources = matches!((best_dict, best_user), (Some(d), Some(u)) if d.word == u.word);
        if self.confidence.is_none() {
            if let (Some(d), Some(u)) = (best_dict, best_user) {
                if d.word == u.word {
                    return Decision {
                        apply: Some(self.match_case(word, &d.word)),
                        certainty: 1.0,
                        complexity: complexity_of_candidate(lower, d),
                        ..Decision::default()
                    };
                }
            }
        }

        let multiplier = if self.adaptive_confidence {
            self.stats.multiplier()
        } else {
            1.0
        };
        let eager = if self.fast_typing && digits > 0 { EAGER_DIGIT_CONFIDENCE } else { 1.0 };
        let effective = (self.autocorrect_confidence * multiplier * timing * eager)
            .clamp(MIN_AUTOCORRECT_CONFIDENCE, MAX_AUTOCORRECT_CONFIDENCE);
        let gate = effective.ln();
        let top = candidates.first();
        // An eager mixed reading never stands as the runner-up that blocks a
        // cleaner fix: it is the speculative one of the two.
        let runner_up = match top {
            Some(t) if !mixes(t) => candidates.iter().skip(1).find(|c| !mixes(c)),
            _ => candidates.get(1),
        };
        let margin = match top {
            None => f64::NEG_INFINITY,
            Some(t) => t.score - runner_up.map_or(SOLO_RUNNER_UP_SCORE, |c| c.score),
        };
        let top_penalty = top.map_or(Penalty::None, |t| self.stats.penalty(lower, &t.word));
        let penalized = top_penalty != Penalty::None;
        let probation = top_penalty == Penalty::Probation;
        // The learned gate, when there is one: one probability over
        // everything the margin gate and its shapes used to weigh one by one.
        // Not over a plain slip onto the number row: it was fitted on words
        // without a digit in them, so the margin gate judges that one.
        *self.last_case.borrow_mut() = None;
        let probability = match (&self.confidence, top) {
            (model, Some(t)) if !self.digit_slip_clear(lower, digits, &t.word) => {
                let lm_scores: Vec<Option<f32>> = if self.lm.is_some() {
                    candidates.iter().map(|c| self.lm_logprob(&c.word)).collect()
                } else {
                    Vec::new()
                };
                let mut lm_sorted: Vec<f32> = lm_scores.iter().filter_map(|s| *s).collect();
                lm_sorted.sort_by(|a, b| b.total_cmp(a));
                let (lm_typed_rank, lm_entropy) = self.lm_gate_view(lower);
                let lm_typed = if self.lm.is_some() { self.lm_logprob(lower) } else { None };
                let lm_typed_pieces = if self.lm.is_some() && lm_typed.is_none() { self.lm_logprob_pieces(lower) } else { None };
                let case = Case {
                    margin,
                    top_score: t.score,
                    top_edit_cost: t.edit_cost,
                    top_edits: t.edits,
                    top_slips: t.slips,
                    top_accents: t.accents,
                    top_completed: t.completed_chars,
                    top_in_dictionary: t.dict_score.is_finite(),
                    top_in_lexicon: t.user_score.is_finite(),
                    two_sources,
                    mixes_slips: mixes(t),
                    typed_len: lower.chars().count(),
                    has_runner: runner_up.is_some(),
                    runner_edit_cost: runner_up.map_or(0.0, |c| c.edit_cost),
                    candidates: candidates.len(),
                    lm_top: lm_scores.first().copied().flatten(),
                    lm_best: lm_scores.iter().filter_map(|s| *s).fold(None, |m: Option<f32>, v| Some(m.map_or(v, |m| m.max(v)))),
                    timing: timing.max(1e-6).ln(),
                    typed_shadowed: shadowed,
                    lm_typed,
                    lm_typed_rank,
                    lm_entropy,
                    lm_second: lm_sorted.get(1).copied(),
                    lm_typed_pieces,
                };
                *self.last_case.borrow_mut() = Some((case, t.word.clone()));
                model.as_ref().map(|m| m.probability(&case))
            }
            _ => None,
        };
        let single = match top {
            None => None,
            Some(_) if probation => None,
            Some(_) if candidates.len() == 1 && penalized => None,
            Some(t) => match probability {
                Some(p) => (p >= confidence::apply_threshold(effective)).then_some(t),
                None => (margin >= gate).then_some(t),
            },
        };
        if let Some(t) = single {
            let certainty = match probability {
                Some(p) => {
                    let threshold = confidence::apply_threshold(effective);
                    ((p - threshold) / (1.0 - threshold)).clamp(0.0, 1.0)
                }
                None => certainty_of(margin, gate),
            };
            return Decision {
                apply: Some(self.match_case(word, &t.word)),
                certainty,
                complexity: complexity_of_candidate(lower, t),
                ..Decision::default()
            };
        }
        // Two letters typed the wrong way round.
        if !probation {
            if let Some(fix) = self.swap_fix(lower, &candidates, gate) {
                return Decision {
                    apply: Some(self.match_case(word, &fix.word)),
                    certainty: SWAP_FIX_CERTAINTY,
                    complexity: complexity_of_candidate(lower, fix),
                    ..Decision::default()
                };
            }
        }
        if let Some(split) = self.split_correction(lower, top.map(|t| t.score), effective) {
            let split = Some(self.match_case(word, &split));
            // A compounding language writes a long word nobody listed as one
            // word more often than it drops a space: Dutch `aankan` is not
            // *aan kan*. The split is asked about, never put in.
            if self.writes_compounds() {
                return Decision { offer: split, ..Decision::default() };
            }
            return Decision {
                apply: split,
                certainty: 1.0,
                complexity: 1.0,
                ..Decision::default()
            };
        }
        let may_offer = probation || !penalized;
        let clears_offer = match probability {
            Some(p) => p >= confidence::offer_threshold(effective),
            None => margin >= gate * OFFER_MARGIN_FRACTION,
        };
        let offer = top
            .filter(|_| may_offer && clears_offer)
            .map(|t| self.match_case(word, &t.word));
        Decision {
            offer,
            ..Decision::default()
        }
    }

    /// Whether the language typed writes its compounds as one word: there an
    /// unknown long word is a compound far more often than two words with the
    /// space left out, so a reading that splits one is offered, not applied.
    /// The phone's `writesCompounds`.
    pub fn writes_compounds(&self) -> bool {
        COMPOUNDING_LANGUAGES.contains(&apostrophes::base(&self.primary_language))
    }

    /// Whether a word carrying `digits` digits may still be a slip on the
    /// number row: one digit may be, two at full speed, as long as a letter
    /// is left for the reading to stand on. Never a run of them ahead of the
    /// word (`10am`), and never one ahead of what follows a number. The
    /// phone's `digitSlipsPossible`.
    fn digit_slips_possible(&self, lower: &str, digits: usize) -> bool {
        let limit = if self.fast_typing { EAGER_DIGIT_SLIPS } else { 1 };
        if !self.digit_slips || digits > limit || digits >= lower.chars().count() {
            return false;
        }
        match lower.strip_prefix(|c: char| c.is_ascii_digit()) {
            Some(rest) => !rest.starts_with(|c: char| c.is_ascii_digit()) && !NUMBER_SUFFIXES.contains(&rest),
            None => true,
        }
    }

    /// Whether the one digit of `lower` is so plainly a slip onto the number
    /// row that `candidate`, with the letter under it in its place, may be
    /// judged without the learned gate: a digit between letters (`h3llo`), one
    /// ending a word that is none without it (`hous3`, never `plan3`), or, at
    /// full speed, one starting a word the same way (`5yped`). Under four
    /// letters, or five with the digit last, a digit is as often meant (`h2o`,
    /// `mp3`), and so is one in a word made from such a spelling (`sk8ing`).
    /// The phone's `digitSlipClear`.
    fn digit_slip_clear(&self, lower: &str, digits: usize, candidate: &str) -> bool {
        let length = lower.chars().count();
        if digits != 1 || length < MIN_CLEAR_DIGIT_SLIP || !digit_sub_shape(lower, candidate, &self.proximity) {
            return false;
        }
        let rest = if let Some(rest) = lower.strip_suffix(|c: char| c.is_ascii_digit()) {
            if length == MIN_CLEAR_DIGIT_SLIP {
                return false;
            }
            rest
        } else if let Some(rest) = lower.strip_prefix(|c: char| c.is_ascii_digit()) {
            if !self.fast_typing {
                return false;
            }
            rest
        } else {
            let Some(digit) = lower.find(|c: char| c.is_ascii_digit()) else { return true };
            let (stem, ending) = lower.split_at(digit + 1);
            return !(DIGIT_STEMS.contains(&stem) && DIGIT_STEM_ENDINGS.contains(&ending));
        };
        !self.in_dictionaries(rest) && !self.lexicon.is_established(rest, self.learned_word_min_count)
    }

    /// The word `lower` spells with each digit read as a letter next to it on
    /// the number row, when one listed word clearly leads (twice the next
    /// one's count). The phone's `fastDigitReading`.
    fn fast_digit_reading(&self, lower: &str) -> Option<String> {
        let mut readings = vec![String::new()];
        for c in lower.chars() {
            let options: Vec<char> = if c.is_ascii_digit() {
                let near = self.proximity.neighbors_of(c as u16).iter();
                near.filter_map(|u| char::from_u32(u32::from(*u))).filter(|c| c.is_alphabetic()).collect()
            } else {
                vec![c]
            };
            readings = readings.iter().flat_map(|head| options.iter().map(move |o| format!("{head}{o}"))).collect();
            if readings.is_empty() || readings.len() > MAX_DIGIT_READINGS {
                return None;
            }
        }
        let mut listed: Vec<(String, i32)> = readings
            .into_iter()
            .filter(|r| !self.suppressed(r) && self.stats.penalty(lower, r) != Penalty::Blocked)
            .map(|r| {
                let n = self.dictionary_frequency_of(&r);
                (r, n)
            })
            .filter(|(_, n)| *n > 0)
            .collect();
        listed.sort_by_key(|(_, n)| std::cmp::Reverse(*n));
        let next = listed.get(1).map_or(0, |(_, n)| *n);
        let (word, n) = listed.into_iter().next()?;
        (n >= next.saturating_mul(2)).then_some(word)
    }

    /// The word `lower` spells with one neighbouring pair of letters swapped
    /// back, when the margin found no word clear enough to apply. A swap keeps
    /// every letter typed, so it is the better account of `wnat` than `what`
    /// with the `n` a slip, though `what` is commoner and ranks first. Applied
    /// when it is not far rarer than the strip's best and no second swap reads
    /// nearly as well (`hwo` is `who` and `how`), never at the slider's most
    /// careful end, and only for listed words: a pair the user undid has lost
    /// its list score in `candidates`. The phone's `SuggestionEngine.swapFix`.
    fn swap_fix<'a>(&self, lower: &str, candidates: &'a [ScoredCandidate], gate: f64) -> Option<&'a ScoredCandidate> {
        let top = candidates.first()?;
        if self.autocorrect_confidence >= MAX_AUTOCORRECT_CONFIDENCE {
            return None;
        }
        let mut swaps = candidates.iter().filter(|c| {
            c.edits == 1
                && c.slips == 0
                && c.completed_chars == 0
                && c.accents == 0
                && c.dict_score.is_finite()
                && is_one_swap(lower, &c.word.to_lowercase())
        });
        let fix = swaps.next()?;
        if swaps.next().is_some_and(|rival| fix.score - rival.score < gate) {
            return None;
        }
        (fix.score >= top.score - SWAP_FIX_RIVAL_RATIO.ln()).then_some(fix)
    }

    fn split_correction(
        &self,
        lower: &str,
        best_word: Option<f64>,
        effective: f64,
    ) -> Option<String> {
        if !self.autocorrect_splits
            || lower.chars().count() < SPLIT_AUTOCORRECT_MIN_LENGTH
            || self.lexicon.contains(lower)
        {
            return None;
        }
        let mut splits: Vec<(String, f64)> = self
            .split_candidates(lower)
            .into_iter()
            .filter(|(text, _)| {
                let halves: Vec<&str> = text.split(' ').collect();
                halves
                    .iter()
                    .all(|h| h.chars().count() >= 2 && !self.suppressed(h))
                    && self.known_phrase(halves[0], halves[1])
            })
            .collect();
        splits.sort_by(|a, b| {
            b.1.partial_cmp(&a.1)
                .unwrap_or(Ordering::Equal)
                .then_with(|| a.0.cmp(&b.0))
        });
        let best = splits.first()?;
        if self.stats.penalty(lower, &best.0) != Penalty::None {
            return None;
        }
        let rival = best_word
            .unwrap_or(f64::NEG_INFINITY)
            .max(splits.get(1).map_or(f64::NEG_INFINITY, |s| s.1))
            .max(SOLO_RUNNER_UP_SCORE);
        (best.1 - rival >= effective.ln()).then(|| best.0.clone())
    }
}

/// `lower`'s best reading in `lists` with any letters `twin` allows put in
/// for the ones typed, and its score there; None when no list holds one, or
/// with `other` when only `lower` itself is listed. `twin` is asked about
/// (listed letter, typed letter). A direct descent rather than a walk: the
/// only branching is a letter's accented twins. The phone's `accentedLookup`.
fn accented_lookup(
    lower: &str,
    lists: &[(&WordList, f64, RankScale)],
    twin: &dyn Fn(u16, u16) -> bool,
    other: bool,
) -> Option<(String, f64)> {
    struct Descent<'a> {
        dict: &'a Dict,
        typed: &'a [u16],
        twin: &'a dyn Fn(u16, u16) -> bool,
        other: bool,
        spelled: Vec<u16>,
        best: Option<(Vec<u16>, i32)>,
    }
    impl Descent<'_> {
        fn go(&mut self, node: u32) {
            let Some(&expected) = self.typed.get(self.spelled.len()) else {
                if self.dict.is_word(node) && !(self.other && self.spelled == self.typed) {
                    let f = self.dict.frequency(node);
                    if self.best.as_ref().is_none_or(|(_, b)| f > *b) {
                        self.best = Some((self.spelled.clone(), f));
                    }
                }
                return;
            };
            let mut children = Vec::new();
            self.dict.children_into(node, &mut children);
            for (label, child) in children {
                if label == expected || (self.twin)(label, expected) {
                    self.spelled.push(label);
                    self.go(child);
                    self.spelled.pop();
                }
            }
        }
    }
    let typed: Vec<u16> = lower.encode_utf16().collect();
    // No word runs past this, and the descent goes as deep as it is long.
    if typed.is_empty() || typed.len() > MAX_WORD_LENGTH {
        return None;
    }
    let mut best: Option<(String, f64)> = None;
    for (list, weight, scale) in lists {
        let mut d = Descent { dict: list.dict(), typed: &typed, twin, other, spelled: Vec::new(), best: None };
        d.go(0);
        if let Some((word, f)) = d.best {
            let score = weight.ln() + scale.ln1p(f);
            if best.as_ref().is_none_or(|(_, b)| score > *b) {
                best = Some((String::from_utf16_lossy(&word), score));
            }
        }
    }
    best
}

/// `word`'s best score in `lists`, None when none holds it.
fn list_score(word: &str, lists: &[(&WordList, f64, RankScale)]) -> Option<f64> {
    let score = |(list, weight, scale): &(&WordList, f64, RankScale)| {
        let node = list.dict().node_for(word).filter(|n| list.dict().is_word(*n))?;
        Some(weight.ln() + scale.ln1p(list.dict().frequency(node)))
    };
    lists.iter().filter_map(score).reduce(f64::max)
}

/// The word after `split`'s prefix as the lists themselves write the elision,
/// with that word's score: `ma` is *m'a* where a list holds `m'a`, never
/// *m'à* because `à` outnumbers `a`. With `accented`, the word with its
/// accents back is asked too, and the elision listed higher wins.
fn listed_elision(
    split: &elisions::Split,
    own: &[(&WordList, f64, RankScale)],
    accented: bool,
) -> Option<(String, f64)> {
    let mut rests = vec![split.rest.to_string()];
    if accented {
        rests.extend(accented_lookup(split.rest, own, &accents::is_accent_of, false).map(|r| r.0));
    }
    let mut best: Option<(String, f64)> = None;
    let mut best_whole = f64::NEG_INFINITY;
    for rest in rests {
        let Some(whole) = list_score(&split.spell(&rest).to_lowercase(), own).filter(|w| *w > best_whole) else {
            continue;
        };
        best_whole = whole;
        let score = list_score(&rest, own).unwrap_or(whole);
        best = Some((rest, score));
    }
    best
}

/// `order` with `twin`, the word typed with its accents put back, right
/// behind the word typed; in the last of the `visible` slots when the word
/// typed is not among them. Left where it is when it already stands there or
/// ahead: the Polish *się* outranks the `sie` its list keeps. The phone's
/// `accentTwinBeside`.
fn accent_twin_beside(mut order: Vec<String>, lower: &str, twin: Option<String>, visible: usize) -> Vec<String> {
    let Some(twin) = twin else { return order };
    let shown = visible.max(1);
    let folded = twin.to_lowercase();
    let at = order.iter().position(|w| w.to_lowercase() == folded);
    let want = match order.iter().position(|w| w.to_lowercase() == lower) {
        Some(typed) if typed < shown => typed + 1,
        _ => shown - 1,
    };
    if at.is_some_and(|at| at <= want) {
        return order;
    }
    let word = at.map_or(twin, |at| order.remove(at));
    order.insert(want.min(order.len()), word);
    order
}

/// Capitals past the eleventh letter are not kept.
const MASK_BITS: usize = 11;
const ALL_CAPS: i32 = (1 << MASK_BITS) - 1;

/// `key` as a capitals trie spells it, if it has a capital there.
pub fn list_spelling(capitals: &Dict, key: &str) -> Option<String> {
    list_spelling_in(capitals, key, false)
}

/// [`list_spelling`] in a language that cases `i` the Turkish way
/// ([`turkic::applies`]): `istanbul` is `İstanbul` there.
pub fn list_spelling_in(capitals: &Dict, key: &str, turkic: bool) -> Option<String> {
    let shape = capitals.frequency_of(key);
    if shape <= 0 {
        return None;
    }
    if shape == ALL_CAPS {
        return Some(if turkic { turkic::upper(key) } else { key.to_uppercase() });
    }
    Some(
        key.chars()
            .enumerate()
            .map(|(i, c)| {
                if i < MASK_BITS && shape & (1 << i) != 0 {
                    if turkic {
                        turkic::upper_char(c)
                    } else {
                        c.to_uppercase().next().unwrap_or(c)
                    }
                } else {
                    c
                }
            })
            .collect(),
    )
}

fn context_boost(count: i32) -> f64 {
    if count > 0 {
        ln1p(CONTEXT_BIGRAM_BETA * ln1p(count as f64)).min(max_context_boost())
    } else {
        0.0
    }
}

fn certainty_of(margin: f64, gate: f64) -> f64 {
    let surplus = (margin - gate).max(0.0);
    // At the boldest end the gate is 0: a dead heat is no certainty.
    if surplus + gate <= 0.0 {
        return 0.0;
    }
    surplus / (surplus + gate)
}

/// [`complexity_of`] with a candidate's slips counted: each is half a far
/// substitution, since the edit cost never sees them.
fn complexity_of_candidate(lower: &str, c: &ScoredCandidate) -> f64 {
    complexity_of(lower, c.edit_cost + c.slips as f64 * fuzzy::cost_sub_far() / 2.0)
}

/// [`complexity_of`] a fix no walk priced, by the edits it makes.
fn complexity_of_edit(lower: &str, fixed: &str) -> f64 {
    let edits = correction_memory::distance(lower, fixed) as f64;
    complexity_of(lower, edits / 2.0 * fuzzy::cost_sub_far())
}

fn complexity_of(lower: &str, edit_cost: f64) -> f64 {
    let shape = (edit_cost / fuzzy::cost_sub_far()).clamp(0.0, 1.0);
    let length = ((lower.encode_utf16().count() as f64 - PLAIN_WORD_LENGTH) / PLAIN_WORD_SPAN)
        .clamp(0.0, 1.0);
    COMPLEXITY_SHAPE_WEIGHT * shape + (1.0 - COMPLEXITY_SHAPE_WEIGHT) * length
}

/// `candidate` is `typed` with its one digit swapped for a letter.
/// `candidate` is `typed` with each digit swapped for a letter next to it on
/// the number row and nothing else changed. Next to it, because the reading
/// is a claim about where a thumb landed: `3` is the `w`, `e` or `r` under
/// it, never a `y` four keys over, which let `tony` crowd `tone` out of
/// `ton3` (#1107, the phone's `digitSubShape`).
fn digit_sub_shape(typed: &str, candidate: &str, proximity: &KeyProximity) -> bool {
    let t: Vec<char> = typed.chars().collect();
    let c: Vec<char> = candidate.chars().collect();
    t.len() == c.len()
        && t.iter().zip(&c).all(|(t, c)| {
            if t.is_ascii_digit() {
                !c.is_ascii_digit() && proximity.are_adjacent(*t as u16, *c as u16)
            } else {
                t == c
            }
        })
}

/// Whether `intended` is `typed` with one neighbouring pair of letters
/// swapped and nothing else changed. The phone's `EditOps.isOneSwap`.
fn is_one_swap(typed: &str, intended: &str) -> bool {
    let t: Vec<char> = typed.chars().collect();
    let m: Vec<char> = intended.chars().collect();
    if t.len() != m.len() || t.len() < 2 {
        return false;
    }
    let Some(i) = t.iter().zip(&m).position(|(a, b)| a != b) else {
        return false;
    };
    i + 1 < t.len() && t[i] == m[i + 1] && t[i + 1] == m[i] && t[i + 2..] == m[i + 2..]
}

fn letters_all_upper(word: &str) -> bool {
    word.chars().all(|c| !c.is_alphabetic() || c.is_uppercase())
}

/// More than one letter long, and in capitals.
pub fn is_all_caps(word: &str) -> bool {
    word.chars().count() > 1 && word.chars().any(char::is_alphabetic) && letters_all_upper(word)
}

fn capitalize_first(word: &str) -> String {
    let mut chars = word.chars();
    match chars.next() {
        None => String::new(),
        Some(first) => first.to_uppercase().chain(chars).collect(),
    }
}

/// `decision` without a fix that throws away the first letters of `lower`
/// ([`drops_head`]): `unintereste` stays as typed rather than becoming
/// *interested*. The phone's `SuggestionEngine.keepHead`.
fn keep_head(lower: &str, decision: Decision) -> Decision {
    let apply = decision.apply.clone().filter(|f| !drops_head(lower, f));
    let offer = decision.offer.clone().filter(|f| !drops_head(lower, f));
    if apply == decision.apply && offer == decision.offer {
        return decision;
    }
    if apply.is_some() {
        Decision { offer, ..decision }
    } else {
        Decision { offer, ..Decision::default() }
    }
}

/// Whether `fixed` reads `typed` with its first two to four letters thrown
/// away: `unintereste` as *interested*, `неинтересно` as *интересно*. The
/// walk may spend both its edits on the first two letters, and a prefixed
/// word the lists did not count then has the bare stem as its only near
/// match. What stands there is a prefix, usually one that negates (un-, in-,
/// dis-, не-, без-), so the fix says the opposite. One letter is left to the
/// walk: a stray tap before a word is a real slip. The phone's `DroppedHead`.
pub fn drops_head(typed: &str, fixed: &str) -> bool {
    let t: Vec<char> = typed.to_lowercase().chars().collect();
    let f: Vec<char> = fixed.to_lowercase().chars().collect();
    if f.contains(&' ') || f == t {
        return false;
    }
    for k in 2..=4usize {
        let rest = &t[k.min(t.len())..];
        if rest.len() < 3 {
            break;
        }
        // The rest of the word, maybe completed by a letter, not the whole of
        // it with a letter changed (`babana`, `banana`).
        if f.len() > rest.len() + 1 || f.len() < 3 || f[..3] != rest[..3] {
            continue;
        }
        if (rest.len() - 1..=rest.len() + 1).any(|m| osa(rest, &f[..m.min(f.len())]) <= 1) {
            return true;
        }
    }
    false
}

/// Edits (insert, delete, change, swap of neighbours) from `a` to `b`.
fn osa(a: &[char], b: &[char]) -> usize {
    let mut d = vec![vec![0usize; b.len() + 1]; a.len() + 1];
    for (i, row) in d.iter_mut().enumerate() {
        row[0] = i;
    }
    for j in 0..=b.len() {
        d[0][j] = j;
    }
    for i in 1..=a.len() {
        for j in 1..=b.len() {
            let cost = usize::from(a[i - 1] != b[j - 1]);
            let mut v = (d[i - 1][j] + 1).min(d[i][j - 1] + 1).min(d[i - 1][j - 1] + cost);
            if i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1] {
                v = v.min(d[i - 2][j - 2] + 1);
            }
            d[i][j] = v;
        }
    }
    d[a.len()][b.len()]
}

/// `suggestion` in the capitals `typed` was written in.
pub fn match_case(typed: &str, suggestion: &str) -> String {
    match_case_in(typed, suggestion, false)
}

/// [`match_case`] in a language that cases `i` the Turkish way
/// ([`turkic::applies`]).
pub fn match_case_in(typed: &str, suggestion: &str, turkic: bool) -> String {
    if typed.chars().count() > 1 && letters_all_upper(typed) {
        if turkic { turkic::upper(suggestion) } else { suggestion.to_uppercase() }
    } else if typed.chars().next().is_some_and(char::is_uppercase) {
        if turkic { turkic::capitalized(suggestion) } else { capitalize_first(suggestion) }
    } else {
        suggestion.to_string()
    }
}

// ---- English verb forms (#395), the Kotlin `Inflections` ----

pub(crate) const MIN_STEM: usize = 3;
const VOWELS: &[u8] = b"aeiouy";
pub(crate) const IRREGULAR: &[&str] = &[
    "arise",
    "awake",
    "bear",
    "beat",
    "become",
    "begin",
    "bend",
    "bet",
    "bind",
    "bite",
    "bleed",
    "blow",
    "break",
    "breed",
    "bring",
    "build",
    "burst",
    "buy",
    "cast",
    "catch",
    "choose",
    "cling",
    "come",
    "cost",
    "creep",
    "cut",
    "deal",
    "dig",
    "draw",
    "drink",
    "drive",
    "eat",
    "fall",
    "feed",
    "feel",
    "fight",
    "find",
    "flee",
    "fling",
    "fly",
    "forbid",
    "forget",
    "forgive",
    "freeze",
    "get",
    "give",
    "grind",
    "grow",
    "hang",
    "have",
    "hear",
    "hide",
    "hit",
    "hold",
    "hurt",
    "keep",
    "kneel",
    "know",
    "lay",
    "lead",
    "leave",
    "lend",
    "let",
    "lie",
    "light",
    "lose",
    "make",
    "mean",
    "meet",
    "mistake",
    "overcome",
    "pay",
    "put",
    "quit",
    "read",
    "ride",
    "ring",
    "rise",
    "run",
    "say",
    "see",
    "seek",
    "sell",
    "send",
    "set",
    "shake",
    "shed",
    "shine",
    "shoot",
    "shrink",
    "shut",
    "sing",
    "sink",
    "sit",
    "slay",
    "sleep",
    "slide",
    "sling",
    "slit",
    "speak",
    "speed",
    "spend",
    "spin",
    "spit",
    "split",
    "spread",
    "spring",
    "stand",
    "steal",
    "stick",
    "sting",
    "stink",
    "stride",
    "strike",
    "string",
    "strive",
    "swear",
    "sweep",
    "swim",
    "swing",
    "take",
    "teach",
    "tear",
    "tell",
    "think",
    "throw",
    "thrust",
    "tread",
    "understand",
    "undertake",
    "undo",
    "upset",
    "wake",
    "wear",
    "weave",
    "weep",
    "win",
    "wind",
    "withdraw",
    "wring",
    "write",
];

pub(crate) fn vowel(b: u8) -> bool {
    VOWELS.contains(&b)
}

/// Whether `lower` is the -s, -ed or -ing form of a verb `known` holds in
/// its other forms.
pub fn is_verb_form(lower: &str, known: &dyn Fn(&str) -> bool) -> bool {
    let b = lower.as_bytes();
    let n = b.len();
    if n <= MIN_STEM || !b.iter().all(u8::is_ascii_lowercase) {
        return false;
    }
    match b[n - 1] {
        b's' => b[n - 2] != b's' && third_person(lower, known),
        b'd' => n > MIN_STEM + 1 && b[n - 2] == b'e' && past(lower, known),
        b'g' => n > MIN_STEM + 2 && lower.ends_with("ing") && participle(lower, known),
        _ => false,
    }
}

fn last(s: &str) -> u8 {
    *s.as_bytes().last().unwrap_or(&0)
}

fn has_third_person(stem: &str, known: &dyn Fn(&str) -> bool) -> bool {
    known(&format!("{stem}s"))
        || known(&format!("{stem}es"))
        || (last(stem) == b'y' && known(&format!("{}ies", &stem[..stem.len() - 1])))
}

fn has_past(stem: &str, known: &dyn Fn(&str) -> bool) -> bool {
    let l = last(stem);
    known(&format!("{stem}ed"))
        || (l == b'e' && known(&format!("{stem}d")))
        || (l == b'y' && known(&format!("{}ied", &stem[..stem.len() - 1])))
        || (!vowel(l) && known(&format!("{stem}{}ed", l as char)))
}

pub(crate) fn has_participle(stem: &str, known: &dyn Fn(&str) -> bool) -> bool {
    let l = last(stem);
    known(&format!("{stem}ing"))
        || (l == b'e' && known(&format!("{}ing", &stem[..stem.len() - 1])))
        || (!vowel(l) && known(&format!("{stem}{}ing", l as char)))
}

pub(crate) fn must_double(stem: &str) -> bool {
    let s = stem.as_bytes();
    let k = s.len();
    if k < 3 {
        return false;
    }
    let l = s[k - 1];
    if vowel(l) || l == b'w' || l == b'x' || !vowel(s[k - 2]) || vowel(s[k - 3]) {
        return false;
    }
    !s[..k - 2].iter().any(|c| vowel(*c))
}

pub(crate) fn undoubled(stem: &str) -> Option<&str> {
    let s = stem.as_bytes();
    let k = s.len();
    (k > MIN_STEM && s[k - 1] == s[k - 2] && !vowel(s[k - 1])).then(|| &stem[..k - 1])
}

pub(crate) fn ends_consonant_y(stem: &str) -> bool {
    let s = stem.as_bytes();
    s.len() >= 2 && s[s.len() - 1] == b'y' && !vowel(s[s.len() - 2])
}

pub(crate) fn drops_e(stem: &str) -> bool {
    let s = stem.as_bytes();
    s.len() >= 2 && s[s.len() - 1] == b'e' && !b"eoy".contains(&s[s.len() - 2])
}

pub(crate) fn takes_es(stem: &str) -> bool {
    stem.len() >= MIN_STEM
        && (matches!(last(stem), b's' | b'x' | b'z' | b'o')
            || stem.ends_with("ch")
            || stem.ends_with("sh"))
}

fn third_person(lower: &str, known: &dyn Fn(&str) -> bool) -> bool {
    let n = lower.len();
    let fits = |stem: &str| {
        stem.len() >= MIN_STEM
            && known(stem)
            && !has_third_person(stem, known)
            && (has_past(stem, known) || has_participle(stem, known))
    };
    let s = &lower[..n - 1];
    if !takes_es(s) && !ends_consonant_y(s) && fits(s) {
        return true;
    }
    if lower.as_bytes()[n - 2] != b'e' {
        return false;
    }
    let es = &lower[..n - 2];
    if takes_es(es) && fits(es) {
        return true;
    }
    lower.as_bytes()[n - 3] == b'i' && fits(&format!("{}y", &lower[..n - 3]))
}

fn past(lower: &str, known: &dyn Fn(&str) -> bool) -> bool {
    let n = lower.len();
    let fits = |stem: &str, doubled: bool| {
        stem.len() >= MIN_STEM
            && known(stem)
            && !IRREGULAR.contains(&stem)
            && (doubled || !must_double(stem))
            && !has_past(stem, known)
            && has_participle(stem, known)
    };
    let ed = &lower[..n - 2];
    if last(ed) != b'e' && !ends_consonant_y(ed) && fits(ed, false) {
        return true;
    }
    if fits(&lower[..n - 1], false) {
        return true;
    }
    if undoubled(ed).is_some_and(|s| fits(s, true)) {
        return true;
    }
    last(ed) == b'i' && fits(&format!("{}y", &ed[..ed.len() - 1]), false)
}

fn participle(lower: &str, known: &dyn Fn(&str) -> bool) -> bool {
    let n = lower.len();
    let fits = |stem: &str, doubled: bool| {
        stem.len() >= MIN_STEM
            && known(stem)
            && (doubled || !must_double(stem))
            && !has_participle(stem, known)
            && has_past(stem, known)
    };
    let ing = &lower[..n - 3];
    if !drops_e(ing) && fits(ing, false) {
        return true;
    }
    if !vowel(last(ing)) && fits(&format!("{ing}e"), false) {
        return true;
    }
    undoubled(ing).is_some_and(|s| fits(s, true))
}

#[cfg(test)]
mod tests {
    use super::*;

    fn list(entries: &[(&str, i32)]) -> Option<WordList> {
        Some(WordList::of(entries))
    }

    /// SuggestionEngineTest's engine: six English words.
    fn engine() -> Predictor {
        Predictor {
            dictionary: list(&[
                ("the", 100),
                ("they", 90),
                ("them", 80),
                ("hello", 70),
                ("help", 60),
                ("world", 50),
            ]),
            ..Predictor::default()
        }
    }

    fn with(entries: &[(&str, i32)]) -> Predictor {
        Predictor {
            dictionary: list(entries),
            ..Predictor::default()
        }
    }

    fn near_miss() -> Predictor {
        with(&[("test", 100), ("tear", 60)])
    }

    fn split_engine() -> Predictor {
        let mut e = engine();
        e.autocorrect_splits = true;
        for _ in 0..2 {
            e.lexicon.learn_bigram("the", "world");
        }
        e
    }

    #[test]
    fn prefix_completion_and_capitals() {
        let mut e = engine();
        let s = e.suggest("th", &[], 5);
        assert_eq!("the", s[0]);
        assert!(s.contains(&"they".to_string()));
        assert_eq!("The", e.suggest("Th", &[], 5)[0]);
    }

    #[test]
    fn typo_correction_reaches_the_strip() {
        let s = engine().suggest("helo", &[], 5);
        assert!(s.contains(&"hello".to_string()) || s.contains(&"help".to_string()));
    }

    #[test]
    fn autocorrect_fires_only_when_confident() {
        assert_eq!(Some("world".into()), engine().should_autocorrect("wprld"));
        assert_eq!(None, engine().should_autocorrect("hello"));
        assert_eq!(None, engine().should_autocorrect("xy"));
        assert_eq!(None, engine().should_autocorrect("helo"));
    }

    #[test]
    fn timing_scales_the_gate() {
        let mut e = with(&[("hello", 70)]);
        assert_eq!(Some("hello".into()), e.decide("hallo", 1.0).apply);
        assert_eq!(Some("hello".into()), e.decide("hallo", 0.5).apply);
        assert_eq!(None, e.decide("hallo", 2.5).apply);
    }

    #[test]
    fn the_blacklist_hides_and_blocks() {
        let mut e = engine();
        e.blacklist.insert("they".into());
        let s = e.suggest("th", &[], 5);
        assert!(
            !s.contains(&"they".to_string())
                && s.contains(&"the".to_string())
                && s.contains(&"them".to_string())
        );
        assert!(!e.suggest("Th", &[], 5).contains(&"They".to_string()));
        let mut e = engine();
        e.blacklist.insert("world".into());
        assert_eq!(None, e.should_autocorrect("wprld"));
    }

    #[test]
    fn a_remembered_spelling_can_be_cleared() {
        let mut l = Lexicon::new();
        l.learn_word("Will", 3, "");
        assert_eq!(Some("Will"), l.display_of("will"));
        l.clear_case("Will");
        assert_eq!((None, 3), (l.display_of("will"), l.frequency_of("will")));
    }

    #[test]
    fn the_lexicons_read_as_a_trie() {
        let words = |w: &dyn Walker| {
            fuzzy::search(
                &[WalkSource { walker: w, log_weight: 0.0, tier: Tier::User, scale: RankScale::RAW }],
                "wasim",
                &KeyProximity::qwerty(false),
                8,
                &mut Workspace::new(),
                None,
                &fuzzy::NO_HABITS,
            )
            .into_iter()
            .map(|c| c.word)
            .collect::<Vec<String>>()
        };
        let mut l = Lexicon::new();
        assert!(words(&l).is_empty(), "nothing learned, nothing walked");
        l.learn_word("wasim", 3, "");
        assert!(words(&l).is_empty());
        l.refresh();
        assert_eq!(["wasim"], words(&l)[..]);
        l.forget("wasim");
        l.refresh();
        assert!(words(&l).is_empty());
        let mut store = crate::user_lexicon::UserLexicon::new();
        assert!(words(&store).is_empty());
        store.learn_word("wasim", None, 3, "", false);
        assert_eq!(["wasim"], words(&store)[..]);
    }

    #[test]
    fn another_regions_spelling_is_kept_out_until_it_is_asked_for() {
        let avoiding = || {
            let mut e = with(&[("colour", 100), ("honor", 50)]);
            e.regional_avoid = ["color", "honor"].map(String::from).into();
            e.custom = list(&[("color", 90)]);
            e
        };
        let mut e = avoiding();
        assert_eq!(["colour"], e.suggest("colo", &[], 5)[..]);
        assert_eq!(None, e.should_autocorrect("colot"), "nothing to correct to but the avoided word");
        assert_eq!(None, e.should_autocorrect("color"), "typed, it stands");
        // A spelling the region's own list holds is one it writes.
        assert!(e.suggest("hon", &[], 5).contains(&"honor".to_string()));
        let mut e = avoiding();
        e.lexicon.learn_word("color", 9, "");
        assert!(!e.suggest("colo", &[], 5).contains(&"color".to_string()), "learned is not asked for");
        e.lexicon.add_by_hand("color", "");
        assert!(e.suggest("colo", &[], 5).contains(&"color".to_string()));
    }

    #[test]
    fn rank_offsets_lift_and_sink() {
        let mut e = engine();
        e.rank_offsets.insert("them".into(), 3);
        assert_eq!("them", e.suggest("th", &[], 5)[0]);
        e.rank_offsets.insert("them".into(), 0);
        e.rank_offsets.insert("the".into(), -3);
        assert_ne!("the", e.suggest("th", &[], 5)[0]);
    }

    #[test]
    fn a_rejected_correction_never_fires_again() {
        let mut e = engine();
        assert_eq!(Some("world".into()), e.should_autocorrect("wprld"));
        e.reject_correction("wprld", "world", true);
        assert_eq!(None, e.should_autocorrect("wprld"));
        assert_eq!(None, e.should_autocorrect("Wprld"));
        assert_eq!(Some("hello".into()), e.should_autocorrect("hallo"));
    }

    #[test]
    fn an_indirect_undo_of_a_non_word_is_not_believed() {
        let mut e = engine();
        e.reject_correction("teh", "the", false);
        assert_eq!(Penalty::None, e.stats.penalty("teh", "the"));
        e.reject_correction("them", "the", false);
        assert_eq!(Penalty::Penalized, e.stats.penalty("them", "the"));
    }

    #[test]
    fn rejecting_one_pair_leaves_the_others() {
        let mut e = with(&[("cat", 100), ("cut", 100)]);
        assert_eq!(Some("cat".into()), e.should_autocorrect("cst"));
        e.reject_correction("cst", "cat", true);
        assert_eq!(Some("cut".into()), e.should_autocorrect("cst"));
    }

    #[test]
    fn adaptive_confidence_tightens_the_gate() {
        let mut e = near_miss();
        e.autocorrect_confidence = 1.5;
        assert_eq!(Some("test".into()), e.should_autocorrect("tesr"));
        e.stats.confidence_multiplier = Some(4.0);
        assert_eq!(None, e.should_autocorrect("tesr"));
        e.adaptive_confidence = false;
        assert_eq!(Some("test".into()), e.should_autocorrect("tesr"));
    }

    #[test]
    fn short_of_the_bar_is_offered() {
        let mut e = near_miss();
        e.autocorrect_confidence = 3.0;
        let d = e.decide("tesr", 1.0);
        assert_eq!((None, Some("test".into())), (d.apply, d.offer));
        assert_eq!(Some("Test".into()), e.decide("Tesr", 1.0).offer);
        assert_eq!(Decision::default(), e.decide("test", 1.0));
        e.reject_correction("tesr", "test", true);
        assert_eq!(None, e.decide("tesr", 1.0).offer);
        let mut e = near_miss();
        e.autocorrect_confidence = 1.5;
        let d = e.decide("tesr", 1.0);
        assert_eq!((Some("test".into()), None), (d.apply, d.offer));
        e.autocorrect_confidence = 10.0;
        assert_eq!(None, e.decide("tesr", 1.0).offer);
    }

    #[test]
    fn both_sources_naming_a_fix_is_certain() {
        let mut e = with(&[("world", 50)]);
        e.lexicon.learn_word("world", 5, "");
        let d = e.decide("wprld", 1.0);
        assert_eq!(Some("world".into()), d.apply);
        assert_eq!(1.0, d.certainty);
        assert!(d.obviousness() > 0.0);
    }

    #[test]
    fn a_scraped_correction_is_less_certain() {
        let mut close = near_miss();
        close.autocorrect_confidence = 1.5;
        let mut clear = with(&[("test", 100), ("tear", 5)]);
        clear.autocorrect_confidence = 1.5;
        let (a, b) = (close.decide("tesr", 1.0), clear.decide("tesr", 1.0));
        assert_eq!(
            (Some("test".into()), Some("test".into())),
            (a.apply.clone(), b.apply.clone())
        );
        assert!(b.certainty > a.certainty);
    }

    #[test]
    fn the_same_slip_in_a_long_word_is_less_obvious() {
        let mut e = with(&[("cat", 100), ("accommodation", 100)]);
        let short = e.decide("cst", 1.0);
        let long = e.decide("accommodatiin", 1.0);
        assert_eq!(Some("cat".into()), short.apply);
        assert_eq!(Some("accommodation".into()), long.apply);
        assert!(long.complexity > short.complexity && long.obviousness() < short.obviousness());
    }

    #[test]
    fn two_edit_fixes_only_at_the_bold_end() {
        let mut e = with(&[("keyboard", 100)]);
        e.autocorrect_confidence = 1.5;
        assert_eq!(None, e.should_autocorrect("kwyboarf"));
        assert_eq!(Some("keyboard".into()), e.should_autocorrect("kwyboard"));
        e.autocorrect_confidence = MIN_AUTOCORRECT_CONFIDENCE;
        assert_eq!(Some("keyboard".into()), e.should_autocorrect("kwyboarf"));
    }

    #[test]
    fn the_boldest_end_takes_the_best_whatever_the_runner_up() {
        let mut e = with(&[("cat", 100), ("car", 100)]);
        assert_eq!(None, e.should_autocorrect("caz"));
        e.autocorrect_confidence = 1.0;
        let d = e.decide("caz", 1.0);
        assert!(d.apply.is_some() && d.certainty.is_finite());
    }

    #[test]
    fn a_fix_never_drops_the_words_prefix_at_the_bold_end() {
        let mut e = with(&[("interested", 4005), ("интересно", 4000)]);
        e.autocorrect_confidence = 1.0;
        for typed in ["uninterested", "unintereste", "неинтересно"] {
            let d = e.decide(typed, 1.0);
            assert_eq!((None, None), (d.apply, d.offer), "{typed}");
        }
    }

    #[test]
    fn turkish_cases_its_two_is_apart() {
        let mut e = with(&[("iyi", 100), ("istanbul", 90), ("ılık", 80), ("ile", 70)]);
        e.primary_language = "tr".into();
        e.capitals = Some(Dict::open(wmdict::write(&PackedTrie::of(&[("istanbul", 1)]))).unwrap());
        assert_eq!("İyi", e.suggest("İy", &[], 3)[0]);
        assert_eq!("Ilık", e.suggest("Ilı", &[], 3)[0]);
        assert_eq!("İstanbul", e.suggest("ista", &[], 3)[0]);
        assert_eq!("İSTANBUL", e.suggest("İSTA", &[], 3)[0]);
        assert_eq!(None, e.should_autocorrect("İyi"));
        assert_eq!(Some("İstanbul".into()), e.should_autocorrect("İstambul"));
        e.lexicon.learn_word("iyi", 1, "");
        e.lexicon.set_case("iyi", "İyi");
        assert_eq!(Some("İyi"), e.lexicon.display_of("iyi"));
        // Everywhere else an i is an i.
        assert_eq!("Istanbul", list_spelling(e.capitals.as_ref().unwrap(), "istanbul").unwrap());
        e.primary_language = "en".into();
        assert_eq!("Istanbul", e.suggest("Ista", &[], 3)[0]);
    }

    /// SuggestionEngineTest's fast-typing list: the words its cases aim at,
    /// and near rivals.
    fn fast_digits(fast: bool) -> Predictor {
        let mut e = with(&[("you", 9000), ("yon", 300), ("typed", 2500), ("types", 2400), ("the", 9500), ("help", 3000)]);
        e.digit_slips = true;
        e.fast_typing = fast;
        e.proximity = KeyProximity::qwerty(true);
        e
    }

    #[test]
    fn typed_fast_two_digits_are_both_slips() {
        assert_eq!(Some("you".into()), fast_digits(true).should_autocorrect("y97"));
        assert_eq!(None, fast_digits(true).should_autocorrect("Y97"), "a word in capitals is left alone");
        assert_eq!(None, fast_digits(false).should_autocorrect("y97"));
        let mut off = fast_digits(true);
        off.digit_slips = false;
        assert_eq!(None, off.should_autocorrect("y97"));
        let mut hidden = fast_digits(true);
        hidden.blacklist.insert("you".into());
        assert_ne!(Some("you".into()), hidden.should_autocorrect("y97"));
    }

    #[test]
    fn typed_fast_a_leading_digit_is_the_letter_under_it() {
        assert_eq!(Some("typed".into()), fast_digits(true).should_autocorrect("5yped"));
    }

    #[test]
    fn a_number_in_front_of_what_follows_numbers_stays() {
        for typed in ["5pm", "4th", "10am", "3kg", "2nd", "h3l4p5", "97", "9"] {
            assert_eq!(None, fast_digits(true).should_autocorrect(typed), "{typed}");
            assert_eq!(None, fast_digits(false).should_autocorrect(typed), "{typed}");
        }
    }

    #[test]
    fn two_letters_get_their_accents_back() {
        let romanian = || with(&[("în", 9000), ("și", 8000), ("si", 100), ("da", 5000), ("dă", 900), ("ca", 400), ("că", 900)]);
        let d = romanian().decide("in", 1.0);
        assert_eq!((Some("în".into()), 1.0), (d.apply, d.certainty));
        assert_eq!(Some("Și".into()), romanian().should_autocorrect("Si"), "a rare stand-in for the accented word");
        assert_eq!(None, romanian().should_autocorrect("da"), "a word of its own");
        assert_eq!(None, romanian().should_autocorrect("ca"));
        assert_eq!(None, romanian().should_autocorrect("IN"));
        // Two twins nearly as common are asked about.
        let d = with(&[("sé", 500), ("sè", 400)]).decide("se", 1.0);
        assert!(d.apply.is_none() && d.offer.is_some());
        let mut e = romanian();
        e.reject_correction("in", "în", true);
        assert_eq!(None, e.should_autocorrect("in"));
        let mut e = romanian();
        e.lexicon.add_by_hand("si", "");
        assert_eq!(None, e.should_autocorrect("si"), "a word the user added is theirs");
    }

    /// `very` and a list long enough that `verg` ranks among the corpus's
    /// leftovers, `verg` at `count`.
    fn rare(count: i32) -> Predictor {
        let mut words: Vec<(String, i32)> = (0..50_100u32)
            .map(|i| (format!("q{}", (0..4).map(|p| (b'a' + (i / 26u32.pow(p) % 26) as u8) as char).collect::<String>()), 50))
            .collect();
        words.push(("very".into(), 9000));
        words.push(("verg".into(), count));
        Predictor { dictionary: Some(WordList::of(&words)), ..Predictor::default() }
    }

    #[test]
    fn a_rare_spelling_is_asked_about_and_left_standing() {
        let d = rare(40).decide("verg", 1.0);
        assert_eq!((None, Some("very".into())), (d.apply, d.offer));
        assert_eq!(Some("Very".into()), rare(40).decide("Verg", 1.0).offer);
        // At a thousand times the fix is made; under a hundred nothing is said.
        assert_eq!(Some("very".into()), rare(5).should_autocorrect("verg"));
        let mut common = rare(40);
        common.dictionary = list(&[("very", 9000), ("verg", 40)]);
        assert_eq!(Decision::default(), common.decide("verg", 1.0), "not that deep in the list");
        let mut e = rare(40);
        e.lexicon.learn_word("verg", 1, "");
        assert_eq!(Decision::default(), e.decide("verg", 1.0));
        let mut e = rare(40);
        e.reject_correction("verg", "very", true);
        assert_eq!(Decision::default(), e.decide("verg", 1.0));
        let mut e = rare(40);
        e.vouched = Some(Box::new(|w| w == "Verg"));
        assert_eq!(Decision::default(), e.decide("Verg", 1.0));
        assert!(e.decide("verg", 1.0).offer.is_some());
    }

    fn pausing() -> Predictor {
        with(&[("auto", 400_000), ("pause", 300_000), ("paused", 200_000), ("well", 900_000), ("well-paid", 192), ("paint", 90_000)])
    }

    #[test]
    fn a_compound_being_typed_completes_a_part_at_a_time() {
        let mut e = pausing();
        let strip = e.suggest("auto-pau", &[], 5);
        assert!(strip.contains(&"auto-pause".to_string()) && strip.contains(&"auto-paused".to_string()), "{strip:?}");
        // A list's own compound leads the ones made up.
        assert_eq!("well-paid", e.suggest("well-pai", &[], 5)[0]);
        // A dash inside a code completes nothing.
        assert!(e.suggest("xq-pau", &[], 5).iter().all(|w| !w.starts_with("xq-pause")));
        // What follows the part before the hyphen comes first.
        let mut e = with(&[("avez", 500), ("ville", 900), ("vous", 880)]);
        assert_eq!("avez-ville", e.suggest("avez-v", &[], 5)[0]);
        for _ in 0..6 {
            e.lexicon.learn_bigram("avez", "vous");
        }
        assert_eq!("avez-vous", e.suggest("avez-v", &[], 5)[0]);
    }

    #[test]
    fn a_made_up_compound_is_shown_by_its_part() {
        let e = pausing();
        let list = |words: &[&str]| words.iter().map(|w| w.to_string()).collect::<Vec<_>>();
        let parts = |typed: &str, words: &[&str]| e.compound_parts(typed, &list(words), |_| false);
        let of = |typed: &str, words: &[&str]| parts(typed, words).unwrap();
        let got = of("auto-pausx", &["auto-pause", "auto-pausx"]);
        assert_eq!(Some(&"pause".to_string()), got.labels.get("auto-pause"));
        assert_eq!(Some(&"pausx".to_string()), got.labels.get("auto-pausx"));
        let got = of("well-pai", &["well-paid", "well-paint", "well-pai"]);
        assert_eq!(None, got.labels.get("well-paid"));
        assert_eq!(Some(&"paint".to_string()), got.labels.get("well-paint"));
        assert_eq!(["well-paid", "well-paint", "well-pai"], got.words[..]);
        // The parts before the last hyphen stay as typed.
        let got = of("iOS-Pau", &["Ios-pause", "Ios-pau"]);
        assert_eq!(["iOS-Pause", "iOS-Pau"], got.words[..]);
        assert_eq!(Some(&"Pause".to_string()), got.labels.get("iOS-Pause"));
        assert_eq!(["AUTO-PAUSE"], of("AUTO-P", &["AUTO-PAUSE"]).words[..]);
        // One that changes an earlier part is shown whole.
        let got = of("auto-pau", &["autopause", "auto pause", "auto-pause"]);
        assert_eq!(vec!["auto-pause"], got.labels.keys().collect::<Vec<_>>());
        assert_eq!(None, parts("auto", &["auto"]));
        assert_eq!(None, parts("auto-", &["auto-"]));
        assert_eq!(None, parts("-auto", &["-automatic"]));
        assert_eq!(None, parts("auto-pau", &["autopause"]));
        assert_eq!(None, parts("é-日", &["é"]));
    }

    #[test]
    fn a_compound_known_whole_is_shown_whole() {
        let mut e = pausing();
        e.lexicon.add_by_hand("auto-pause", "");
        let words = vec!["auto-pause".to_string()];
        assert_eq!(None, e.compound_parts("auto-paus", &words, |_| false));
        assert!(e.is_whole_compound("Auto-pause"));
        let e = pausing();
        assert_eq!(None, e.compound_parts("auto-paus", &words, |w| w == "auto-pause"));
        let mut e = pausing();
        e.blacklist.insert("pause".into());
        assert_eq!(None, e.compound_parts("auto-paus", &words, |_| false), "hidden on its own");
        assert!(e.compound_parts("auto-pause", &words, |_| false).is_some(), "but not as typed");
    }

    /// `words` wired the way every language but English reaches the engine.
    fn eliding(language: &str, words: &[(&str, i32)]) -> Predictor {
        Predictor {
            custom: list(words),
            primary_language: language.into(),
            english_sources: false,
            ..Predictor::default()
        }
    }

    /// Counts from the French word list, which was tokenised at the
    /// apostrophe: the fused misspellings are words in it.
    const FRENCH: &[(&str, i32)] = &[
        ("est", 6_942_248), ("ai", 2_437_065), ("il", 4_025_241), ("ami", 116_639), ("une", 2_717_481),
        ("un", 4_360_896), ("on", 2_756_346), ("et", 4_110_855), ("as", 974_673), ("était", 985_841),
        ("arrive", 200_000), ("cest", 1_383), ("jai", 1_758), ("quil", 270), ("lami", 10), ("don", 24_313),
        ("lune", 19_957), ("tas", 20_038), ("jet", 3_368), ("sami", 356), ("dune", 374), ("etait", 900), ("hui", 5),
        ("aujourdhui", 40), ("quelquun", 30), ("à", 4_119_959), ("a", 3_679_682),
    ];

    fn french(extra: &[(&str, i32)]) -> Predictor {
        eliding("fr", &[FRENCH, extra].concat())
    }

    #[test]
    fn a_french_elision_gets_its_apostrophe() {
        let mut e = french(&[]);
        for (typed, elided) in [("cest", "c'est"), ("jai", "j'ai"), ("lami", "l'ami"), ("quil", "qu'il"), ("jarrive", "j'arrive")] {
            assert_eq!(elided, e.suggest(typed, &[], 5)[0]);
            assert_eq!(Some(elided.into()), e.elide(typed), "{typed}");
        }
        for (typed, elided) in [
            ("Cest", "C'est"),
            ("JAI", "J'AI"),
            // A rare stand-in, a word that wants its accent back, and the
            // prefixes no word begins with.
            ("dune", "d'une"),
            ("cetait", "c'était"),
            ("aujourdhui", "aujourd'hui"),
            ("quelquun", "quelqu'un"),
            ("jusqua", "jusqu'à"),
        ] {
            assert_eq!(Some(elided.into()), e.elide(typed), "{typed}");
        }
        for word in ["jet", "don", "sami", "c'est"] {
            assert_eq!(None, e.elide(word), "{word}");
        }
        assert!(!e.suggest("don", &[], 8).contains(&"d'on".to_string()));
        e.primary_language = "en".into();
        assert_eq!(None, e.elide("cest"));
    }

    #[test]
    fn a_real_word_that_splits_leads_its_elision() {
        let mut e = french(&[]);
        for (word, elided) in [("lune", "l'une"), ("tas", "t'as")] {
            let strip = e.suggest(word, &[], 8);
            assert_eq!(word, strip[0]);
            assert!(strip.contains(&elided.to_string()), "{strip:?}");
            assert_eq!(None, e.elide(word));
        }
        let mut e = french(&[("quand", 1_000_000), ("and", 3_000)]);
        assert!(!e.suggest("quand", &[], 8).contains(&"qu'and".to_string()));
        assert_eq!(None, e.elide("quand"));
        // The possessives are words people mean, whatever the counts say.
        let mut e = french(&[("ta", 1_000), ("ma", 1_200), ("tes", 800), ("es", 900_000)]);
        for word in ["ta", "ma", "tes"] {
            assert_eq!(None, e.elide(word));
        }
        let strip = e.suggest("ta", &[], 8);
        let at = |w: &str| strip.iter().position(|s| s == w);
        assert!(at("t'à").is_none() && at("ta").unwrap() < at("t'a").unwrap(), "{strip:?}");
        // `meme` is *même* with its accents left off, not *m'ème*.
        let mut e = french(&[("même", 600_000), ("ème", 2_000), ("tête", 150_000), ("été", 300_000)]);
        for word in ["meme", "Meme", "tete"] {
            assert_eq!(None, e.elide(word));
        }
        assert!(!e.suggest("meme", &[], 8).contains(&"m'ème".to_string()));
    }

    #[test]
    fn an_elision_the_user_refused_is_not_made() {
        let mut e = french(&[]);
        e.blacklist.insert("j'ai".into());
        assert_eq!(None, e.elide("jai"));
        let mut e = french(&[]);
        e.reject_correction("jai", "j'ai", true);
        assert_eq!(None, e.elide("jai"));
        assert_eq!(Some("c'est".into()), e.elide("cest"));
        e.lexicon.add_by_hand("cest", "fr");
        assert_eq!(None, e.elide("cest"));
        let mut e = french(&[]);
        e.curated.insert("fr".into());
        assert_eq!(None, e.elide("cest"), "a list somebody wrote by hand");
        assert_eq!(Some("j'arrive".into()), e.elide("jarrive"));
    }

    #[test]
    fn an_elision_is_a_fact_about_one_language_of_the_mix() {
        let mut e = with(&[("hello", 9000)]);
        e.primary_language = "en".into();
        e.secondaries = vec![("fr".into(), WordList::of(FRENCH))];
        assert_eq!(Some("qu'il".into()), e.elide("quil"));
        // English *art* is no word after an Italian `d'`.
        let mut e = with(&[("art", 9000)]);
        e.primary_language = "en".into();
        e.secondaries = vec![("it".into(), WordList::of(&[("arte", 14_528)]))];
        assert_eq!(None, e.elide("dart"));
        assert_eq!(Some("d'arte".into()), e.elide("darte"));
    }

    #[test]
    fn an_italian_elision_gets_its_apostrophe() {
        let mut e = eliding("it", &[
            ("albero", 13_407), ("amica", 36_883), ("idea", 130_009), ("essere", 582_628), ("accordo", 129_100),
            ("arte", 14_528), ("inizio", 40_562), ("acqua", 58_651), ("aria", 34_562), ("uomo", 216_269),
            ("anno", 76_410), ("ora", 559_590), ("altro", 292_721), ("era", 657_610), ("io", 1_147_459),
            ("ho", 1_823_350), ("ha", 1_662_783), ("hai", 1_037_387), ("hanno", 357_477), ("è", 2_559_257),
            ("e", 7_389_373), ("una", 2_153_925), ("oro", 19_535), ("ira", 2_957), ("ione", 6_142), ("ire", 97),
            ("ono", 446), ("allora", 394_873), ("luna", 17_258), ("lira", 514), ("loro", 278_369), ("dire", 315_462),
            ("questione", 23_186), ("unione", 4_094), ("unico", 47_910), ("sono", 2_005_178), ("ore", 99_000),
            ("questore", 282), ("duomo", 162), ("tutto", 704_866), ("tutte", 121_576), ("tuttora", 551),
            ("niente", 376_096), ("anche", 467_913), ("dove", 344_643), ("come", 1_248_657), ("ce", 159_445),
            ("cera", 1_793), ("lho", 170), ("lora", 137), ("luomo", 10), ("questanno", 86), ("nientaltro", 197),
            ("tuttaltro", 15), ("anchio", 66), ("dessere", 36), ("daccordo", 1_355), ("mezzora", 515), ("dovè", 74),
            ("comè", 19), ("cè", 153),
        ]);
        for (typed, elided) in [
            ("lalbero", "l'albero"), ("unamica", "un'amica"), ("unidea", "un'idea"), ("dellarte", "dell'arte"),
            ("allinizio", "all'inizio"), ("sullacqua", "sull'acqua"), ("nellaria", "nell'aria"), ("luomo", "l'uomo"),
            ("lora", "l'ora"), ("lho", "l'ho"), ("lhanno", "l'hanno"), ("mha", "m'ha"), ("cè", "c'è"),
            ("dovè", "dov'è"), ("comè", "com'è"), ("questanno", "quest'anno"), ("nientaltro", "nient'altro"),
            ("tuttaltro", "tutt'altro"), ("anchio", "anch'io"), ("mezzora", "mezz'ora"), ("dessere", "d'essere"),
        ] {
            assert_eq!(Some(elided.into()), e.elide(typed), "{typed}");
            assert_eq!(elided, e.suggest(typed, &[], 5)[0]);
        }
        for word in ["allora", "luna", "lira", "unione", "dove", "come", "ce"] {
            assert_eq!(None, e.elide(word), "{word}");
            assert_eq!(word, e.suggest(word, &[], 5)[0]);
        }
        for word in ["sono", "tuttora", "unico", "questione", "questore", "duomo", "una", "tutto", "niente", "anche", "tutte", "daccordo", "l'albero"] {
            assert_eq!(None, e.elide(word), "{word}");
        }
        for (typed, elided) in [("cera", "c'era"), ("questuomo", "quest'uomo"), ("Lalbero", "L'albero"), ("CÈ", "C'È")] {
            assert_eq!(Some(elided.into()), e.elide(typed), "{typed}");
        }
        let mut offered = |typed: &str, elided: &str| e.suggest(typed, &[], 8).contains(&elided.to_string());
        assert!(offered("ce", "c'è") && offered("daccordo", "d'accordo"));
        assert!(!offered("dire", "d'ire") && !offered("loro", "l'oro"));
        assert!(!offered("sono", "s'ono") && !offered("tuttora", "tutt'ora"));
    }

    #[test]
    fn a_catalan_elision_gets_its_apostrophe() {
        let mut e = eliding("ca", &[
            ("home", 3_981), ("hora", 6_761), ("aigua", 4_898), ("escola", 5_623), ("any", 17_378), ("acord", 6_310),
            ("amic", 1_660), ("obra", 3_467), ("illa", 2_138), ("art", 2_000), ("ull", 1_500), ("ha", 104_713),
            ("han", 33_113), ("he", 12_303), ("hem", 16_982), ("hi", 56_234), ("ho", 36_308), ("està", 21_380),
            ("un", 213_796), ("una", 177_828), ("altre", 20_000), ("ona", 219), ("sona", 501), ("dona", 6_026),
            ("mona", 229), ("ens", 33_113), ("dens", 72), ("era", 23_442), ("serà", 7_586), ("és", 141_254),
            ("ses", 234), ("mes", 5_754), ("es", 109_648), ("net", 501), ("et", 9_000), ("lloc", 13_490),
            ("davant", 7_244), ("alt", 3_000), ("dalt", 1_072), ("lhome", 1), ("lhora", 1), ("lany", 2),
            ("lescola", 2), ("sha", 29), ("shan", 5), ("mha", 1), ("tha", 1), ("nhi", 1), ("dun", 25), ("duna", 25),
        ]);
        for (typed, elided) in [
            ("lhome", "l'home"), ("lhora", "l'hora"), ("laigua", "l'aigua"), ("lescola", "l'escola"), ("lany", "l'any"),
            ("lamic", "l'amic"), ("lobra", "l'obra"), ("dacord", "d'acord"), ("dart", "d'art"), ("dull", "d'ull"),
            ("dun", "d'un"), ("duna", "d'una"),
        ] {
            assert_eq!(Some(elided.into()), e.elide(typed), "{typed}");
            assert_eq!(elided, e.suggest(typed, &[], 5)[0]);
        }
        for (typed, elided) in [
            ("sha", "s'ha"), ("shan", "s'han"), ("mha", "m'ha"), ("tha", "t'ha"), ("lha", "l'ha"), ("nhi", "n'hi"),
            ("shi", "s'hi"), ("mho", "m'ho"), ("them", "t'hem"), ("sesta", "s'està"), ("Lhome", "L'home"),
        ] {
            assert_eq!(Some(elided.into()), e.elide(typed), "{typed}");
        }
        for word in ["sona", "dona", "mona", "serà", "ses", "mes", "net", "lloc", "davant"] {
            assert_eq!(None, e.elide(word), "{word}");
            assert_eq!(word, e.suggest(word, &[], 5)[0]);
        }
        assert_eq!(None, e.elide("dens"));
        assert_eq!(None, e.elide("dalt"));
        assert!(e.suggest("dalt", &[], 8).contains(&"d'alt".to_string()));
    }

    #[test]
    fn the_smaller_romance_languages_elide() {
        type Case<'a> = (&'a str, &'a [(&'a str, i32)], &'a [(&'a str, &'a str)], &'a [&'a str]);
        let cases: &[Case] = &[
            (
                "oc",
                &[
                    ("a", 30_307), ("es", 19_420), ("un", 17_639), ("una", 15_326), ("an", 1_862), ("ostal", 156),
                    ("na", 117), ("aiga", 100), ("amor", 79), ("entorn", 36), ("ma", 63), ("ta", 35), ("ses", 21), ("tes", 9),
                ],
                &[
                    ("lostal", "l'ostal"), ("daiga", "d'aiga"), ("dentorn", "d'entorn"), ("dun", "d'un"),
                    ("duna", "d'una"), ("ques", "qu'es"), ("lan", "l'an"), ("pramor", "pr'amor"),
                ],
                &["ma", "ta", "na", "ses", "tes"],
            ),
            (
                "rm",
                &[
                    ("è", 6_591), ("ha", 5_538), ("in", 3_932), ("ina", 3_752), ("era", 1_335), ("onn", 239),
                    ("imperi", 26), ("e", 9_000),
                ],
                &[
                    ("lonn", "l'onn"), ("limperi", "l'imperi"), ("dina", "d'ina"), ("din", "d'in"), ("che", "ch'è"),
                    ("nha", "n'ha"),
                ],
                &[],
            ),
            (
                "co",
                &[
                    ("è", 3_293), ("un", 1_833), ("eddu", 70), ("acqua", 15), ("se", 10), ("comu", 9), ("isula", 9),
                    ("cumu", 7), ("sa", 4), ("annata", 3), ("su", 1),
                ],
                &[
                    ("lisula", "l'isula"), ("lannata", "l'annata"), ("dacqua", "d'acqua"), ("cheddu", "ch'eddu"),
                    ("che", "ch'è"),
                ],
                &["se", "sa", "su", "comu", "cumu"],
            ),
            (
                "sc",
                &[("est", 2_932), ("unu", 1_754), ("at", 867), ("istadu", 437), ("àtera", 15), ("isula", 1)],
                &[("sistadu", "s'istadu"), ("sisula", "s'isula"), ("unatera", "un'àtera"), ("lat", "l'at")],
                &[],
            ),
            (
                "pms",
                &[
                    ("a", 34_415), ("la", 8_857), ("le", 2_361), ("un", 2_342), ("é", 340), ("ann", 87), ("ha", 9),
                    ("ìsola", 7), ("union", 2),
                ],
                &[("lisola", "l'ìsola"), ("lann", "l'ann"), ("lunion", "l'union"), ("lé", "l'é"), ("lha", "l'ha")],
                &["la", "le"],
            ),
        ];
        for (language, words, elided, kept) in cases {
            let e = eliding(language, words);
            for (typed, want) in *elided {
                assert_eq!(Some(want.to_string()), e.elide(typed), "{language} {typed}");
            }
            for word in *kept {
                assert_eq!(None, e.elide(word), "{language} {word}");
            }
        }
    }

    #[test]
    fn a_word_the_caller_hides_is_never_offered() {
        let mut e = with(&[("world", 900), ("worldly", 80), ("words", 100)]);
        e.lexicon.learn_word("worldwide", 9, "");
        e.lexicon.learn_bigram("the", "world");
        e.hidden = Some(Box::new(|w| w.starts_with("world")));
        assert_eq!(vec!["words"], e.suggest("wor", &["the"], 5));
        assert_eq!(None, e.should_autocorrect("wprld"));
        assert!(e.suggest("", &["the"], 5).is_empty());
        e.hidden = None;
        assert_eq!(Some("world".into()), e.should_autocorrect("wprld"));
    }

    #[test]
    fn a_word_somebody_vouches_for_is_not_corrected() {
        let mut e = engine();
        e.vouched = Some(Box::new(|w| w.eq_ignore_ascii_case("wprld")));
        assert_eq!(Decision::default(), e.decide("Wprld", 1.0));
        assert_eq!(Some("hello".into()), e.should_autocorrect("hallo"));
    }

    #[test]
    fn a_word_typed_right_gets_its_accented_twin_beside_it() {
        // The pt_BR AOSP list's own ratings: `e` begins hundreds of commoner
        // words than *é*.
        let mut words: Vec<(String, i32)> = "abcdfghijlmnoprstuvxz".chars().map(|c| (format!("e{c}a"), 150)).collect();
        for (w, n) in [("e", 212), ("é", 30), ("em", 204), ("ele", 173), ("era", 160), ("pe", 87), ("pé", 133), ("pela", 180), ("peso", 120)] {
            words.push((w.into(), n));
        }
        let portuguese = || Predictor { dictionary: Some(WordList::of(&words)), primary_language: "pt".into(), ..Predictor::default() };
        let got = portuguese().suggest("e", &[], 8);
        assert_eq!(["e", "é"], got[..2]);
        assert_eq!(["E", "É"], portuguese().suggest("E", &[], 8)[..2]);
        assert!(portuguese().suggest("pe", &[], 8)[..3].contains(&"pé".to_string()));
        let mut e = portuguese();
        e.blacklist.insert("é".into());
        assert!(!e.suggest("e", &[], 8).contains(&"é".to_string()));
        // Vietnamese has its own way with the letters under a tone.
        let mut e = portuguese();
        e.primary_language = "vi".into();
        assert_ne!("é", e.suggest("e", &[], 8)[1]);
        // Another language's twin is not this one's.
        let mut e = with(&[("the", 9000), ("then", 800)]);
        e.primary_language = "en".into();
        e.secondaries = vec![("fr".into(), WordList::of(&[("thé", 9000)]))];
        let walked = e.ranked("the", 3);
        assert_eq!(None, e.accent_twin_of("the", &walked));
        e.primary_language = "fr".into();
        e.custom = list(&[("thé", 9000)]);
        assert_eq!(Some("thé".into()), e.accent_twin_of("the", &walked));
    }

    #[test]
    fn the_accented_twin_takes_its_slot() {
        let order = |words: &[&str]| words.iter().map(|w| w.to_string()).collect::<Vec<_>>();
        let place = |words: &[&str], slots| accent_twin_beside(order(words), "so", Some("só".into()), slots);
        assert_eq!(["so", "só", "sobre", "som"], place(&["so", "sobre", "som"], 3)[..]);
        assert_eq!(["só", "so"], place(&["só", "so"], 3)[..], "ahead already");
        assert_eq!(["so", "só", "sobre"], place(&["so", "sobre", "só"], 3)[..]);
        assert_eq!(["a", "b", "só", "c", "so"], place(&["a", "b", "c", "so"], 3)[..], "the word typed is out of sight");
        assert_eq!(["só"], place(&[], 3)[..]);
    }

    #[test]
    fn a_word_counts_towards_one_language_of_the_mix() {
        let mut e = with(&[("the", 100), ("no", 50)]);
        e.primary_language = "en".into();
        assert_eq!(None, e.usage_language("the"));
        e.secondaries = vec![("es".into(), WordList::of(&[("no", 100), ("que", 90)]))];
        assert_eq!([Some("en"), Some("es"), Some("en")], ["No", "Que", "xyz"].map(|w| e.usage_language(w)));
        let mut mix = LanguageMixConfidence::default();
        for w in ["que", "que", "the"] {
            mix.record(e.usage_language(w).unwrap());
        }
        e.secondary_confidence = mix.confidences(["es"]);
        assert_eq!(2.0, e.secondary_confidence["es"]);
    }

    #[test]
    fn a_typo_budget_grows_with_the_word() {
        let mut e = Predictor::default();
        assert_eq!(0, e.typo_allowance(12));
        e.typo_percent = 25;
        assert_eq!([1, 1, 2, 3, 3], [2, 7, 8, 12, 40].map(|n| e.typo_allowance(n)));
        let mut e = with(&[("keyboard", 100), ("complication", 100)]);
        assert_eq!(None, e.should_autocorrect("kwyboarf"));
        e.typo_percent = 25;
        assert_eq!(Some("keyboard".into()), e.should_autocorrect("kwyboarf"));
        assert_eq!(None, e.should_autocorrect("kwyboaef"), "three edits, two allowed");
        // Under the classic rule the bold end allows two whatever the length.
        e.typo_percent = 10;
        e.autocorrect_confidence = 1.0;
        assert_eq!(None, e.should_autocorrect("kwyboarf"));
        assert_eq!(Some("keyboard".into()), e.should_autocorrect("kwyboard"));
    }

    #[test]
    fn two_letter_words_are_corrected_only_when_asked() {
        let mut e = with(&[("на", 9000), ("но", 300)]);
        e.proximity = KeyProximity::of_rows(&["йцукенгшщзх", "фывапролджэ", "ячсмитьбю"]);
        assert_eq!(None, e.should_autocorrect("нп"));
        e.correct_two_letter_words = true;
        assert_eq!(Some("на".into()), e.should_autocorrect("нп"));
        assert_eq!(None, e.should_autocorrect("на"));
        assert_eq!(None, e.should_autocorrect("н"));
        assert_eq!(None, e.should_autocorrect("НП"));
    }

    fn swaps() -> Predictor {
        with(&[("what", 250), ("want", 120), ("and", 250), ("an", 150), ("dan", 20), ("who", 120), ("how", 120)])
    }

    #[test]
    fn two_letters_typed_the_wrong_way_round_are_swapped_back() {
        let d = swaps().decide("wnat", 1.0);
        assert_eq!(Some("want".into()), d.apply);
        assert_eq!(SWAP_FIX_CERTAINTY, d.certainty);
        assert_eq!(Some("and".into()), swaps().should_autocorrect("adn"));
        assert_eq!(Some("Want".into()), swaps().should_autocorrect("Wnat"));
    }

    #[test]
    fn a_swap_two_words_explain_is_left_alone() {
        assert_eq!(None, swaps().should_autocorrect("hwo"));
    }

    #[test]
    fn a_swap_is_not_put_back_at_the_careful_end_or_once_undone() {
        let mut e = swaps();
        e.autocorrect_confidence = MAX_AUTOCORRECT_CONFIDENCE;
        assert_eq!(None, e.should_autocorrect("wnat"));
        let mut e = swaps();
        e.reject_correction("wnat", "want", true);
        assert_ne!(Some("want".into()), e.should_autocorrect("wnat"));
    }

    #[test]
    fn a_swap_is_one_neighbouring_pair() {
        assert!(is_one_swap("teh", "the") && is_one_swap("ab", "ba"));
        for (a, b) in [("the", "the"), ("teh", "hte"), ("a", "a"), ("abcd", "badc"), ("teh", "thee"), ("ét", "te")] {
            assert!(!is_one_swap(a, b), "{a} {b}");
        }
    }

    #[test]
    fn all_caps_is_left_alone_when_asked() {
        assert_eq!(None, engine().should_autocorrect("WPRLD"));
        assert_eq!(Some("World".into()), engine().should_autocorrect("Wprld"));
        let mut e = engine();
        e.skip_all_caps = false;
        assert_eq!(Some("WORLD".into()), e.should_autocorrect("WPRLD"));
    }

    #[test]
    fn adjacent_slips_win_and_close_calls_stay_quiet() {
        assert_eq!(
            Some("cat".into()),
            with(&[("cat", 100), ("cut", 100)]).should_autocorrect("cst")
        );
        assert_eq!(
            None,
            with(&[("test", 100), ("tear", 95)]).should_autocorrect("tesr")
        );
        let mut e = with(&[("cat", 100), ("car", 90)]);
        e.lexicon.learn_word("cat", 1, "");
        assert_eq!(Some("cat".into()), e.should_autocorrect("caz"));
    }

    #[test]
    fn splits() {
        let mut e = with(&[("of", 9000), ("the", 10000), ("a", 9500), ("lot", 800)]);
        e.autocorrect_splits = true;
        assert_eq!("of the", e.suggest("ofthe", &[], 5)[0]);
        assert!(e.suggest("alot", &[], 5).contains(&"a lot".to_string()));
        assert_eq!("Of the", e.suggest("Ofthe", &[], 5)[0]);

        assert_eq!(None, engine().should_autocorrect("theworld"));
        let mut e = split_engine();
        assert_eq!(Some("the world".into()), e.should_autocorrect("theworld"));
        assert_eq!(Some("The world".into()), e.should_autocorrect("Theworld"));
        let d = e.decide("theworld", 1.0);
        assert_eq!((1.0, 0.0), (d.complexity, d.obviousness()));
        e.reject_correction("theworld", "the world", true);
        assert_eq!(None, e.should_autocorrect("theworld"));

        let mut e = engine();
        e.autocorrect_splits = true;
        assert_eq!(None, e.should_autocorrect("theworld"));
        assert!(e
            .suggest("theworld", &[], 5)
            .contains(&"the world".to_string()));
        e.lexicon.learn_bigram("the", "world");
        assert_eq!(None, e.should_autocorrect("theworld"));
        e.lexicon.learn_bigram("the", "world");
        assert_eq!(Some("the world".into()), e.should_autocorrect("theworld"));
        assert_eq!(Some("world".into()), e.should_autocorrect("wprld"));
        assert_eq!(None, e.should_autocorrect("hello"));

        let mut e = split_engine();
        e.lexicon.learn_word("theworld", 1, "");
        assert_eq!(None, e.should_autocorrect("theworld"));
    }

    #[test]
    fn a_compounding_language_is_asked_about_a_split() {
        let compounds = |language: &str| {
            let mut e = with(&[("aan", 9000), ("kan", 8000)]);
            e.primary_language = language.into();
            e.english_sources = false;
            e.autocorrect_splits = true;
            for _ in 0..2 {
                e.lexicon.learn_bigram("aan", "kan");
            }
            e.decide("Aankan", 1.0)
        };
        for language in ["nl", "nl_be", "de", "hu"] {
            let d = compounds(language);
            assert_eq!((None, Some("Aan kan".into())), (d.apply, d.offer), "{language}");
        }
        assert_eq!(Some("Aan kan".into()), compounds("fr").apply);
    }

    #[test]
    fn a_split_never_ends_on_one_letter() {
        let mut e = with(&[
            ("that", 10_203_742),
            ("s", 110_199),
            ("a", 14_484_562),
            ("lot", 200_000),
        ]);
        e.autocorrect_splits = true;
        assert!(!e.suggest("thats", &[], 5).contains(&"that s".to_string()));
        assert_ne!(Some("that s".into()), e.should_autocorrect("thats"));
        assert!(e.suggest("alot", &[], 5).contains(&"a lot".to_string()));
    }

    #[test]
    fn digit_slips() {
        let mut e = engine();
        e.digit_slips = true;
        e.proximity = KeyProximity::qwerty(true);
        assert_eq!(Some("help".into()), e.should_autocorrect("h3lp"));
        assert_eq!(None, e.should_autocorrect("help3"));
        assert_eq!(None, e.should_autocorrect("h3lp4"));
        e.digit_slips = false;
        assert_eq!(None, e.should_autocorrect("h3lp"));
    }

    /// SuggestionEngineTest's `learnedDigitEngine`: the learned gate on, and
    /// the words a code or a unit is one key away from in the list.
    fn learned_digits(fast: bool) -> Predictor {
        let words = ["hello", "help", "voice", "house", "typed", "plane", "plan", "wall", "all", "cow", "her", "ewe", "pst", "cows", "skiing", "this"];
        let mut e = with(&words.map(|w| (w, 5_000)));
        e.confidence = Some(Confidence::shipped());
        e.digit_slips = true;
        e.fast_typing = fast;
        e.proximity = KeyProximity::qwerty(true);
        e
    }

    #[test]
    fn the_learned_gate_leaves_a_digit_inside_a_word_to_the_number_row() {
        let mut e = learned_digits(false);
        for (typed, meant) in [("h3llo", "hello"), ("h3lp", "help"), ("vo8ce", "voice"), ("hous3", "house"), ("th8s", "this")] {
            assert_eq!(Some(meant.into()), e.should_autocorrect(typed), "{typed}");
        }
        assert_eq!(Some("typed".into()), learned_digits(true).should_autocorrect("5yped"));
        e.digit_slips = false;
        assert_eq!(None, e.should_autocorrect("h3llo"));
    }

    #[test]
    fn the_learned_gate_leaves_codes_and_numbered_words_as_typed() {
        for typed in ["mp3", "h2o", "co2", "ps5", "e2e", "b2b", "h3r", "2nd", "plan3", "covid19", "hello1", "co2s", "sk8ing"] {
            assert_eq!(None, learned_digits(false).should_autocorrect(typed), "{typed}");
        }
        assert_eq!(None, learned_digits(true).should_autocorrect("2all"));
    }

    #[test]
    fn a_digit_is_only_the_letters_beside_it() {
        // #1107: `tony` is a `y` four keys from the `3`, so only `tone` reads.
        let mut e = with(&[("tone", 50_000), ("tony", 40_000)]);
        e.digit_slips = true;
        e.proximity = KeyProximity::qwerty(true);
        assert_eq!(Some("tone".into()), e.should_autocorrect("ton3"));
    }

    #[test]
    fn learned_words_personalize_and_appear_at_once() {
        let mut e = with(&[("test", 10)]);
        e.lexicon.learn_word("tezos", 1, "");
        e.lexicon.learn_word("tezos", 1, "");
        assert_eq!("tezos", e.suggest("te", &[], 5)[0]);
        let mut e = Predictor::new();
        assert!(e.suggest("wa", &[], 5).is_empty());
        e.lexicon.learn_word("wasi", 5, "");
        assert!(e.suggest("wa", &[], 5).contains(&"wasi".to_string()));
    }

    #[test]
    fn mismatched_language_tags_damp_learned_words() {
        let mut e = Predictor::new();
        e.lexicon.learn_word("wasi", 10, "bn_rom");
        e.lexicon.learn_word("wash", 5, "en");
        e.primary_language = "en".into();
        assert_eq!("wash", e.suggest("was", &[], 5)[0]);
        assert!(e.suggest("was", &[], 5).contains(&"wasi".to_string()));
        e.primary_language = "bn_rom".into();
        assert_eq!("wasi", e.suggest("was", &[], 5)[0]);
        let mut e = Predictor::new();
        e.lexicon.learn_word("wasi", 10, "");
        e.lexicon.learn_word("wash", 5, "en");
        e.primary_language = "en".into();
        assert_eq!("wasi", e.suggest("was", &[], 5)[0]);
    }

    /// A word the empty strip predicted stays while its first letters are
    /// typed, however many commoner words share them.
    fn followers_fixture() -> Predictor {
        let mut words: Vec<(String, i32)> = (0..40)
            .map(|i| (format!("d{}{}", (b'a' + (i / 26) as u8) as char, (b'a' + (i % 26) as u8) as char), 1000 - i))
            .collect();
        words.push(("dujon".into(), 1));
        words.push(("do".into(), 5000));
        words.push(("doing".into(), 2));
        let refs: Vec<(&str, i32)> = words.iter().map(|(w, f)| (w.as_str(), *f)).collect();
        let mut e = Predictor {
            dictionary: list(&refs),
            ..Predictor::default()
        };
        e.lexicon.learn_bigram("cholo", "dujon");
        e.lexicon.learn_bigram("to", "doing");
        e
    }

    #[test]
    fn a_predicted_word_stays_while_its_prefix_is_typed() {
        let mut e = followers_fixture();
        assert!(e.suggest("", &["cholo"], 3).contains(&"dujon".to_string()));
        assert_eq!("dujon", e.suggest("d", &["cholo"], 3)[0]);
        assert_eq!("dujon", e.suggest("du", &["cholo"], 3)[0]);
        // No word before, nothing carried: the frequency order stands.
        assert!(!e.suggest("d", &[], 3).contains(&"dujon".to_string()));
        // A letter past the follower's spelling lets it go.
        assert!(!e.suggest("dx", &["cholo"], 3).contains(&"dujon".to_string()));
    }

    #[test]
    fn a_known_word_typed_in_full_stays_ahead_of_a_carried_follower() {
        let mut e = followers_fixture();
        let strip = e.suggest("do", &["to"], 3);
        assert_eq!("do", strip[0]);
        assert_eq!("doing", strip[1]);
    }

    #[test]
    fn corpus_followers_are_not_carried_unless_asked() {
        let mut e = followers_fixture();
        e.seeds = SeedBigrams::parse("lets dujon 50\n");
        assert!(!e.suggest("d", &["lets"], 3).contains(&"dujon".to_string()));
        e.follower_corpus = true;
        assert_eq!("dujon", e.suggest("d", &["lets"], 3)[0]);
    }

    /// `the`, `a`, `course` and `time` after `of`, in that order, and none of
    /// them listed but `course`.
    fn of_corpus() -> Predictor {
        let mut e = with(&[("tip", 120), ("tap", 110), ("course", 90)]);
        e.seeds = SeedBigrams::parse("of the 204351\nof a 50000\nof course 40000\nof time 30000\n");
        e
    }

    #[test]
    fn a_pair_typed_once_waits_behind_the_corpus() {
        let mut e = of_corpus();
        e.english_sources = false;
        e.openers = vec!["le".into(), "je".into()];
        e.lexicon.learn_bigram(SENTENCE_START, "zebra");
        // The language's openers are the corpus where a sentence starts.
        assert_eq!(vec!["le", "je", "zebra"], e.suggest("", &[SENTENCE_START], 5));
        assert!(e.suggest("", &["of"], 5).is_empty(), "openers are only for the start");
        e.lexicon.learn_bigram(SENTENCE_START, "zebra");
        assert_eq!("zebra", e.suggest("", &[SENTENCE_START], 5)[0]);
        e.english_sources = true;
        e.seeds = SeedBigrams::parse("<s> i 10\n");
        assert_eq!(vec!["zebra", "i"], e.suggest("", &[SENTENCE_START], 5));
    }

    #[test]
    fn next_words_reach_as_far_as_asked() {
        let mut e = of_corpus();
        assert_eq!(vec!["the", "a", "course", "time"], e.suggest("", &["of"], 5));
        e.next_word_reach = NextWordReach::Fewer;
        assert!(e.suggest("", &["of"], 5).is_empty());
        for _ in 0..3 {
            e.lexicon.learn_bigram("of", "course");
        }
        assert_eq!(vec!["course"], e.suggest("", &["of"], 5));
        e.next_word_reach = NextWordReach::Off;
        assert!(e.suggest("", &["of"], 5).is_empty());
        let mut e = followers_fixture();
        e.next_word_reach = NextWordReach::Off;
        assert!(!e.suggest("d", &["cholo"], 3).contains(&"dujon".to_string()));
    }

    #[test]
    fn what_the_empty_strip_showed_stays_while_it_is_typed() {
        let mut e = of_corpus();
        let has = |strip: Vec<String>, word: &str| strip.contains(&word.to_string());
        assert!(!has(e.suggest("t", &["of"], 8), "the"));
        e.visible_slots = 2;
        assert!(has(e.suggest("t", &["of"], 8), "the"));
        assert!(!has(e.suggest("t", &["of"], 8), "time"), "fourth, and never shown");
        e.next_word_reach = NextWordReach::More;
        assert!(has(e.suggest("t", &["of"], 8), "time"));
        let mut e = with(&[("world", 100), ("words", 500)]);
        e.seeds = SeedBigrams::parse("hello there 20000\nhello world 10000\n");
        e.visible_slots = 1;
        assert_eq!("words", e.suggest("wor", &["hello"], 5)[0]);
        e.visible_slots = 2;
        assert_eq!("world", e.suggest("wor", &["hello"], 5)[0]);
    }

    #[test]
    fn a_rare_word_on_the_way_to_a_follower_stands_behind_it() {
        // `si` is an acronym on the way to *się*.
        let mut e = with(&[("si", 2), ("sil", 9000), ("się", 800)]);
        e.lexicon.learn_bigram("nie", "się");
        e.lexicon.learn_bigram("nie", "się");
        assert_eq!(["się", "si"], e.suggest("si", &["nie"], 5)[..2]);
    }

    #[test]
    fn a_phrase_everyone_ends_one_way_does() {
        let mut e = Predictor { seeds: SeedBigrams::parse("you can 90\nyou and 80\n"), ..Predictor::default() };
        assert_eq!(["too", "can", "and"], e.suggest("", &["you", "love"], 5)[..3]);
        for _ in 0..2 {
            e.lexicon.learn_trigram("love", "you", "guys");
        }
        assert_eq!(["guys", "too", "can"], e.suggest("", &["you", "love"], 5)[..3]);
        e.english_sources = false;
        assert_eq!(vec!["guys"], e.suggest("", &["you", "love"], 5));
    }

    #[test]
    fn a_word_joined_with_hyphens_is_followed_by_what_follows_its_end() {
        let mut e = Predictor::new();
        e.lexicon.learn_bigram("moi", "confiance");
        assert_eq!(vec!["confiance"], e.suggest("", &["fais-moi"], 5));
    }

    #[test]
    fn a_hidden_follower_is_not_carried() {
        let mut e = followers_fixture();
        e.blacklist.insert("dujon".into());
        assert!(!e.suggest("d", &["cholo"], 3).contains(&"dujon".to_string()));
    }

    #[test]
    fn next_words() {
        let mut e = Predictor::new();
        e.lexicon.learn_bigram("good", "morning");
        e.lexicon.learn_bigram("good", "morning");
        e.lexicon.learn_bigram("good", "night");
        assert_eq!(
            vec!["morning", "night"],
            e.suggest("", &["good"], 5)[..2].to_vec()
        );

        let mut e = Predictor::new();
        for _ in 0..3 {
            e.lexicon.learn_bigram("met", "yesterday");
        }
        assert!(e.suggest("", &["priya"], 5).is_empty());
        assert!(e
            .suggest("", &["priya", "met"], 5)
            .contains(&"yesterday".to_string()));

        // Twice: a pair typed once waits behind the corpus and the gappy
        // habits, see `a_pair_typed_once_waits_behind_the_corpus`.
        let mut e = Predictor::new();
        e.lexicon.learn_bigram("someone", "else");
        e.lexicon.learn_bigram("someone", "else");
        for _ in 0..2 {
            e.lexicon.learn_skip1gram("can", "help");
        }
        for _ in 0..3 {
            e.lexicon.learn_skip2gram("how", "please");
        }
        assert_eq!(
            vec!["else", "help", "please"],
            e.suggest("", &["someone", "can", "how"], 5)
        );
        assert_eq!(vec!["else"], e.suggest("", &["someone"], 5));

        let mut e = Predictor::new();
        for _ in 0..5 {
            e.lexicon.learn_bigram("was", "here");
        }
        e.lexicon.learn_bigram("was", "going");
        e.lexicon.learn_trigram("i", "was", "going");
        assert_eq!("here", e.suggest("", &["was"], 5)[0]);
        assert_eq!("going", e.suggest("", &["was", "i"], 5)[0]);
    }

    #[test]
    fn seeds_cold_start_below_learned_pairs() {
        let mut e = Predictor {
            seeds: SeedBigrams::parse("good morning 100\ngood night 90\nthank you 100\n"),
            ..Predictor::default()
        };
        assert_eq!(vec!["morning", "night"], e.suggest("", &["good"], 5));
        assert_eq!(vec!["you"], e.suggest("", &["Thank"], 5));
        e.lexicon.learn_bigram("good", "game");
        assert_eq!(
            vec!["game", "morning", "night"],
            e.suggest("", &["good"], 5)
        );
        let s = SeedBigrams::parse("<s> i 10\n");
        assert_eq!(vec!["i"], s.next_words(SENTENCE_START));
    }

    #[test]
    fn context_lifts_completions_within_a_cap() {
        let mut e = with(&[("world", 90), ("words", 100)]);
        for _ in 0..5 {
            e.lexicon.learn_bigram("hello", "world");
        }
        assert_eq!("world", e.suggest("wor", &["hello"], 5)[0]);
        assert_eq!("words", e.suggest("wor", &[], 5)[0]);
        let mut e = with(&[("world", 100), ("words", 500)]);
        for _ in 0..10_000 {
            e.lexicon.learn_bigram("hello", "world");
        }
        // A word the user writes after "hello" is carried to the front once
        // its letters are typed; the commoner word is right behind it.
        assert_eq!(vec!["world", "words"], e.suggest("wor", &["hello"], 5));
        // The capped boost alone still cannot bury it: corpus evidence is
        // not carried.
        let mut e = with(&[("world", 100), ("words", 500)]);
        e.seeds = SeedBigrams::parse("hello world 10000\n");
        assert_eq!("words", e.suggest("wor", &["hello"], 5)[0]);
    }

    #[test]
    fn context_rerank_lifts_the_word_the_phrase_wants() {
        let mut e = with(&[("world", 100), ("words", 500)]);
        // "hello <anything> world": a skip-gram, which only the rerank reads.
        e.lexicon.add_skip1gram("hello", "world", 20);
        assert_eq!("words", e.suggest("wor", &["big", "hello"], 5)[0]);
        e.context_rerank = true;
        assert_eq!("world", e.suggest("wor", &["big", "hello"], 5)[0]);
        // No evidence, no reorder; and never at a sentence start.
        assert_eq!("words", e.suggest("wor", &["big", "goodbye"], 5)[0]);
        assert_eq!("words", e.suggest("wor", &[SENTENCE_START, "hello"], 5)[0]);
    }

    #[test]
    fn app_recency_nudges_a_near_tie() {
        let mut e = with(&[("world", 95), ("words", 100)]);
        assert_eq!("words", e.suggest("wor", &[], 5)[0]);
        e.context_words.insert("world".into());
        assert_eq!("world", e.suggest("wor", &[], 5)[0]);
        let mut e = with(&[("world", 50), ("words", 100)]);
        e.context_words.insert("world".into());
        assert_eq!("words", e.suggest("wor", &[], 5)[0]);
    }

    #[test]
    fn join_candidate_guards() {
        let mut e = with(&[
            ("some", 5000),
            ("thing", 3000),
            ("something", 8000),
            ("a", 90000),
            ("nd", 60),
            ("and", 50000),
        ]);
        assert_eq!(
            Some("something".into()),
            e.join_candidate(Some("some"), "thing")
        );
        assert_eq!(None, e.join_candidate(None, "thing"));
        assert_eq!(None, e.join_candidate(Some(SENTENCE_START), "thing"));
        assert_eq!(None, e.join_candidate(Some("some"), "t"));
        assert_eq!(None, e.join_candidate(Some("some"), "thing1"));
        assert_eq!(None, e.join_candidate(Some("thing"), "some"));
        e.blacklist.insert("something".into());
        assert_eq!(None, e.join_candidate(Some("some"), "thing"));
    }

    #[test]
    fn a_space_typed_for_a_letter_is_joined_back() {
        let mut e = with(&[("enough", 5000), ("e", 900), ("to", 50000), ("into", 20000)]);
        assert_eq!(Some("enough".into()), e.join_candidate(Some("e"), "ough"));
        // A word after the space was a space: `i to` is not *into*.
        assert_eq!(None, e.join_candidate(Some("i"), "to"));
        e.space_adjacent_keys = "BNM".into();
        assert_eq!(Some("enough".into()), e.join_candidate(Some("e"), "ough"));
        e.space_adjacent_keys = "zx".into();
        assert_eq!(None, e.join_candidate(Some("e"), "ough"));
        e.space_adjacent_keys.clear();
        assert_eq!(None, e.join_candidate(Some("e"), "ough"));
        // A fragment some list knows does not take the join away.
        let mut e = with(&[("enough", 5778), ("ough", 40), ("to", 9493), ("into", 7000)]);
        assert_eq!(Some("enough".into()), e.join_candidate(Some("e"), "ough"));
        assert_eq!(None, e.join_candidate(Some("i"), "to"));
        e.blacklist.insert("enough".into());
        assert_eq!(None, e.join_candidate(Some("e"), "ough"));
    }

    #[test]
    fn two_spaces_typed_for_two_letters_join_back_across_the_full_stop() {
        let e = with(&[("lo", 1991), ("lobby", 1810), ("y", 5000), ("hello", 7000), ("yes", 8000)]);
        assert_eq!(Some("lobby".into()), e.period_slip_join(Some("lo"), "y"));
        assert_eq!(Some("lobby".into()), e.period_slip_join(Some("lo"), "Y"));
        // A sentence that really ended: nothing joins `hello` and `yes`.
        assert_eq!(None, e.period_slip_join(Some("hello"), "yes"));
        assert_eq!(None, e.period_slip_join(Some(SENTENCE_START), "y"));
        assert_eq!(None, e.period_slip_join(None, "y"));
        assert_eq!(None, e.period_slip_join(Some("lo"), "y1"));
    }

    #[test]
    fn secondary_lists_suggest_and_protect() {
        let mut e = engine();
        e.english_sources = false;
        e.secondaries
            .push(("es".into(), WordList::of(&[("gato", 1), ("gata", 1)])));
        assert!(e.suggest("gat", &[], 5).contains(&"gato".to_string()));
        let mut e = engine();
        e.secondaries
            .push(("es".into(), WordList::of(&[("worl", 1)])));
        assert_eq!(None, e.should_autocorrect("worl"));
        assert_eq!(Some("world".into()), engine().should_autocorrect("worl"));
    }

    #[test]
    fn list_capitals_and_case_memory_spell_the_strip() {
        let mut e = with(&[("haus", 100), ("hauses", 10)]);
        e.capitals = Dict::open(wmdict::write(&PackedTrie::of(&[("haus", 1)])));
        assert_eq!("Haus", e.suggest("hau", &[], 5)[0]);
        e.lexicon.learn_word("hauses", 1, "");
        e.lexicon.set_case("hauses", "HAUSES");
        assert!(e.suggest("hause", &[], 5).contains(&"HAUSES".to_string()));
        e.offensive.insert("haus".into());
        assert!(!e.suggest("hau", &[], 5).contains(&"Haus".to_string()));
    }

    /// #1539: a noun typed without its umlauts is corrected to the noun,
    /// capital and all.
    #[test]
    fn a_correction_to_a_noun_takes_the_nouns_capital() {
        let german = || {
            let mut e = in_language("de", &[("der", 100), ("frühstück", 100), ("tür", 100), ("früh", 100)]);
            e.capitals = Dict::open(wmdict::write(&PackedTrie::of(&[("frühstück", 1), ("tür", 1)])));
            e
        };
        let mut e = german();
        assert_eq!(Some("Frühstück".into()), e.should_autocorrect("fruhstuck"));
        // A shifted or shouted word keeps the case it was given.
        assert_eq!(Some("Frühstück".into()), e.should_autocorrect("Fruhstuck"));
        e.skip_all_caps = false;
        assert_eq!(Some("FRÜHSTÜCK".into()), e.should_autocorrect("FRUHSTUCK"));
        // One the list writes small stays small.
        assert_eq!(Some("früh".into()), e.should_autocorrect("fruh"));
        // A capital only learned, unlike the list's, is not forced on it.
        e.lexicon.learn_word("FRÜHSTÜCK", 1, "");
        assert_eq!(Some("frühstück".into()), e.should_autocorrect("fruhstuck"));
        // Small letters learned are the word as typed.
        let mut e = german();
        e.lexicon.learn_word("frühstück", 1, "");
        assert_eq!(Some("Frühstück".into()), e.should_autocorrect("fruhstuck"));
        // Small letters pinned are a choice.
        e.lexicon.pin_case("frühstück", true);
        assert_eq!(Some("frühstück".into()), e.should_autocorrect("fruhstuck"));
        // No capitals, no change.
        let mut e = german();
        e.capitals = None;
        assert_eq!(Some("frühstück".into()), e.should_autocorrect("fruhstuck"));
        // A fix that is only offered has its capital too.
        let mut e = german();
        e.reject_correction("fruhstuck", "frühstück", true);
        e.memory.teach("fruhstuk", "frühstück", "", correction_memory::Kind::PairOnly);
        let d = e.decide("fruhstuk", 1.0);
        assert_eq!(Some("Frühstück"), d.apply.as_deref().or(d.offer.as_deref()));
    }

    #[test]
    fn a_capital_the_user_pinned_is_given_where_no_list_writes_the_word_small() {
        let mut e = with(&[("will", 100)]);
        e.lexicon.learn_word("Wasi", 1, "");
        e.lexicon.learn_word("Will", 1, "");
        assert_eq!(None, e.capital_of("wasi"));
        e.lexicon.pin_case("wasi", true);
        e.lexicon.pin_case("Will", true);
        assert_eq!(Some("Wasi".into()), e.capital_of("wasi"));
        assert_eq!(None, e.capital_of("will"));
        e.lexicon.pin_case("wasi", false);
        assert_eq!(None, e.capital_of("wasi"));
    }

    #[test]
    fn stored_pairs_load_with_their_counts() {
        let mut e = Predictor::new();
        e.lexicon.add_bigram("good", "night", 3);
        e.lexicon.add_bigram("good", "morning", 2);
        e.lexicon.add_trigram("very", "good", "morning", 2);
        assert_eq!(vec!["night", "morning"], e.suggest("", &["good"], 5));
        assert_eq!("morning", e.suggest("", &["good", "very"], 5)[0]);
    }

    #[test]
    fn verb_forms_the_list_left_out_are_words() {
        let words = [
            "correct",
            "corrected",
            "fix",
            "fixed",
            "stop",
            "stopped",
            "the",
            "admit",
            "admitted",
            "admited",
        ];
        let known = |w: &str| words.contains(&w);
        assert!(is_verb_form("corrects", &known));
        assert!(is_verb_form("correcting", &known));
        assert!(is_verb_form("fixes", &known));
        assert!(!is_verb_form("fixs", &known));
        assert!(!is_verb_form("thes", &known));
        assert!(!is_verb_form("stoped", &known));
        assert!(is_verb_form("stopping", &known));
    }

    #[test]
    fn chat_speak_rises_in_chats_and_sinks_in_email() {
        let mut e = with(&[("lol", 50), ("lollipop", 60), ("lots", 55)]);
        assert_ne!("lol", e.suggest("lo", &[], 3)[0]);
        e.register = Register::Casual;
        assert_eq!("lol", e.suggest("lo", &[], 3)[0]);
        e.register = Register::Formal;
        assert_eq!("lol", e.suggest("lo", &[], 3)[2]);
    }

    #[test]
    fn a_fix_taught_twice_is_made_and_once_is_offered() {
        let mut e = with(&[("the", 100), ("thy", 1)]);
        e.memory
            .teach("thw", "thy", "qwerty", correction_memory::Kind::PairOnly);
        let d = e.decide("thw", 1.0);
        assert_eq!((None, Some("thy".into())), (d.apply, d.offer));
        e.memory
            .teach("thw", "thy", "qwerty", correction_memory::Kind::PairOnly);
        let d = e.decide("Thw", 1.0);
        assert_eq!(Some("Thy".into()), d.apply);
        assert!(d.certainty < 1.0);
        e.reject_correction("thw", "thy", true);
        assert_ne!(Some("thy".into()), e.decide("thw", 1.0).apply);
        assert_eq!(None, e.memory.fix_for("thw").filter(|t| t.count >= 2));
    }

    #[test]
    fn a_taught_fix_of_a_real_word_needs_the_context() {
        let mut e = with(&[("form", 50), ("from", 100), ("came", 80)]);
        for _ in 0..3 {
            e.memory
                .teach("form", "from", "qwerty", correction_memory::Kind::PairOnly);
        }
        assert_eq!(None, e.decide_after("form", 1.0, Some("came")).apply);
        for _ in 0..3 {
            e.lexicon.learn_bigram("came", "from");
        }
        assert_eq!(
            Some("from".into()),
            e.decide_after("form", 1.0, Some("came")).apply
        );
        assert_eq!(None, e.decide("form", 1.0).apply);
    }

    #[test]
    fn missing_apostrophes() {
        let mut e = with(&[("that's", 80), ("thats", 90), ("its", 100), ("it's", 90)]);
        e.primary_language = "en".into();
        assert_eq!(Some("that's".into()), e.elide("thats"));
        assert_eq!(Some("That's".into()), e.elide("Thats"));
        assert_eq!("that's", e.suggest("thats", &[], 3)[0]);
        assert_eq!(None, e.elide("its"), "a word of its own is only offered");
        let strip = e.suggest("its", &[], 3);
        assert_eq!(vec!["its", "it's"], strip[..2].to_vec());
        e.reject_correction("thats", "that's", true);
        assert_eq!(None, e.elide("thats"));
        e.apostrophe_fixes = false;
        assert_eq!(None, e.elide("dont"));
        e.apostrophe_fixes = true;
        e.primary_language = "fr".into();
        assert_eq!(None, e.elide("dont"));
    }

    #[test]
    fn the_word_after_settles_a_confusable() {
        let mut e = with(&[("their", 100), ("they're", 50)]);
        assert_eq!(None, e.advise("their", "going"));
        for _ in 0..3 {
            e.lexicon.learn_bigram("they're", "going");
        }
        assert_eq!(None, e.advise("their", "going"), "4 to 1 is not enough");
        for _ in 0..4 {
            e.lexicon.learn_bigram("they're", "going");
        }
        assert_eq!(Some("They're".into()), e.advise("Their", "going"));
        assert_eq!(None, e.advise("hello", "going"));
    }

    #[test]
    fn typing_rhythm() {
        let mut t = KeystrokeTiming::default();
        assert_eq!(1.0, t.multiplier(1.0));
        for at in [1000, 1080, 1160, 1240] {
            t.keystroke(at);
        }
        assert_eq!(0.5, t.multiplier(1.0));
        assert_eq!(1.0, t.multiplier(0.0));
        t.reset();
        for at in [1000, 1600, 2200] {
            t.keystroke(at);
        }
        assert_eq!(1.25, t.multiplier(0.5));
        t.reset();
        for at in [1000, 5000, 5100] {
            t.keystroke(at);
        }
        assert_eq!(1.0, t.multiplier(1.0), "a pause is not rhythm");
    }

    #[test]
    fn the_field_leans_towards_the_language_it_is_written_in() {
        let mut e = with(&[("tomake", 1), ("tomato", 3)]);
        e.primary_language = "en".into();
        e.secondaries.push((
            "bn_rom".into(),
            list(&[("tomake", 50), ("ami", 80), ("bhalo", 60)]).unwrap(),
        ));
        e.field_detection_shift = crate::language_mix::FIELD_SHIFT_AGGRESSIVE;
        assert_eq!("en", e.detected_language());
        let before = e.suggest("toma", &[], 2);
        e.seed_field(&["ami", "bhalo", "ami"], None);
        assert_eq!("bn_rom", e.detected_language());
        let after = e.suggest("toma", &[], 2);
        assert_eq!("tomake", after[0], "{before:?} -> {after:?}");
        e.field_detection_shift = 0.0;
        assert_eq!("en", e.detected_language());
    }

    #[test]
    fn a_fix_keeps_the_words_first_letters() {
        // A prefix the walk can drop as two edits: the stem is never the fix.
        for (typed, stem) in [
            ("unintereste", "interested"),
            ("uninterested", "interested"),
            ("неинтересно", "интересно"),
            ("небольшой", "большой"),
            ("rereading", "reading"),
            ("disagre", "agree"),
        ] {
            assert!(drops_head(typed, stem), "{typed} -> {stem}");
        }
        // Slips, a stray first tap, a doubled first letter and a changed
        // letter are fixes as before.
        for (typed, fixed) in [
            ("babana", "banana"),
            ("jjust", "just"),
            ("wwhat", "what"),
            ("athe", "the"),
            ("unhapy", "unhappy"),
            ("unknwn", "unknown"),
            ("thsi", "this"),
        ] {
            assert!(!drops_head(typed, fixed), "{typed} -> {fixed}");
        }
        // The two-edit fix the slider's boldest end allows stays as typed.
        let mut e = with(&[("interested", 4005), ("интересно", 4000)]);
        e.autocorrect_confidence = 1.0;
        for typed in ["uninterested", "неинтересно"] {
            let d = e.decide(typed, 1.0);
            assert_eq!(None, d.apply, "{typed}");
            assert_eq!(None, d.offer, "{typed}");
        }
    }

    fn in_language(language: &str, words: &[(&str, i32)]) -> Predictor {
        Predictor {
            custom: Some(WordList::of(words)),
            primary_language: language.into(),
            english_sources: false,
            ..Predictor::default()
        }
    }

    #[test]
    fn a_word_the_list_only_writes_with_yo_gets_it() {
        let mut e = in_language("ru", &[("ещё", 5_000), ("её", 4_000), ("дом", 3_000)]);
        for (typed, fixed) in [("еще", "ещё"), ("Еще", "Ещё"), ("ее", "её")] {
            assert_eq!(Some(fixed), e.should_autocorrect(typed).as_deref());
        }
        assert_eq!(None, e.should_autocorrect("ещё"));
        assert_eq!(Some("ещё"), in_language("be", &[("ещё", 5_000)]).should_autocorrect("еще").as_deref());
        // A curated list, an undo and a word of the user's own hold.
        e.reject_correction("еще", "ещё", true);
        assert_eq!(None, e.should_autocorrect("еще"));
        e.lexicon.add_by_hand("ее", "ru");
        assert_eq!(None, e.should_autocorrect("ее"));
    }

    #[test]
    fn a_word_common_with_ye_and_with_yo_stands_as_typed() {
        let mut e = in_language("ru", &[("все", 9_000), ("всё", 6_000)]);
        assert_eq!(None, e.should_autocorrect("все"));
        // A rare stand-in for the other spelling does not.
        let mut e = in_language("ru", &[("еще", 100), ("ещё", 6_000)]);
        assert_eq!(Some("ещё"), e.should_autocorrect("еще").as_deref());
        // Ukrainian has no such letter to put back.
        assert_ne!(Some("ещё"), in_language("uk", &[("еще", 100), ("ещё", 6_000)]).should_autocorrect("еще").as_deref());
    }

    #[test]
    fn an_arabic_prefix_goes_back_on_the_stem_it_was_typed_before() {
        let mut e = in_language("ar", &[("مقتنيات", 900), ("كتاب", 800), ("الكتاب", 700)]);
        assert!(e.suggest("وبمقتني", &[], 5).contains(&"وبمقتنيات".to_string()));
        let strip = e.suggest("والكتا", &[], 8);
        assert!(strip.contains(&"والكتاب".to_string()), "{strip:?}");
        assert!(!strip.iter().any(|w| w.contains("الال")), "{strip:?}");
        // The checker has the last word on the pair.
        e.checker = Some(Box::new(|w| w == "كتاب"));
        assert!(!e.suggest("وبمقتني", &[], 5).contains(&"وبمقتنيات".to_string()));
        // Another language written with the same letters does not.
        let mut e = in_language("fa", &[("مقتنيات", 900)]);
        assert!(!e.suggest("وبمقتني", &[], 5).contains(&"وبمقتنيات".to_string()));
    }

    #[test]
    fn arabic_pronoun_endings_need_a_checker_to_be_offered() {
        let words = [("كتاب", 800), ("مدرسة", 700)];
        let mut e = in_language("ar", &words);
        assert!(!e.suggest("كتاب", &[], 8).contains(&"كتابها".to_string()));
        e.checker = Some(Box::new(|w| ["كتاب", "كتابها", "كتابهم", "مدرستكم"].contains(&w)));
        let strip = e.suggest("كتاب", &[], 8);
        assert_eq!("كتاب", strip[0]);
        assert!(strip.contains(&"كتابها".to_string()) && strip.contains(&"كتابهم".to_string()), "{strip:?}");
        assert!(!strip.contains(&"كتابكم".to_string()), "{strip:?}");
        assert!(e.suggest("مدرستك", &[], 8).contains(&"مدرستكم".to_string()));
    }

    #[test]
    fn an_arabic_word_with_a_pronoun_on_a_known_stem_is_left_alone() {
        let mut e = in_language("ar", &[("مقتنيات", 900), ("مقتنياتها", 900), ("مدرسة", 900)]);
        assert!(e.is_known_word("وبمقتنياتهن"));
        assert_eq!(Decision::default(), e.decide("مقتنياتهن", 1.0));
        assert!(!e.is_known_word("مدرسه"));
        assert!(!in_language("fa", &[("مقتنيات", 900)]).is_known_word("مقتنياتهن"));
    }

    #[test]
    fn a_word_the_checker_accepts_is_known_and_offered_no_corrections() {
        let mut e = in_language("de", &[("hausboot", 900)]);
        assert!(e.suggest("hausbaot", &[], 3).contains(&"hausboot".to_string()));
        e.checker = Some(Box::new(|w| w == "hausbaot" || w == "ab"));
        assert!(e.is_known_word("hausbaot"));
        assert!(!e.suggest("hausbaot", &[], 3).contains(&"hausboot".to_string()));
        assert_eq!(Decision::default(), e.decide("hausbaot", 1.0));
        assert!(!e.is_known_word("ab"), "two letters are the lists' to answer");
    }

    /// A Vietnamese keyboard with `words` as the list the user downloaded.
    fn vietnamese_engine(words: &[(&str, i32)], old_tones: Option<bool>) -> Predictor {
        Predictor {
            custom: Some(vietnamese::with_both_tone_styles(WordList::of(words))),
            primary_language: "vi".into(),
            english_sources: false,
            old_tone_style: old_tones,
            ..Predictor::default()
        }
    }

    const FORMS: &[(&str, i32)] = &[
        ("bằng", 27_739), ("bản", 6_381), ("bán", 5_756), ("bảng", 4_760), ("bạn", 3_944), ("bắn", 3_583),
        ("bang", 2_172), ("bàn", 2_124), ("ban", 1_574), ("băng", 1_475), ("bánh", 1_157), ("bẩn", 122), ("bận", 82),
        ("nước", 9_000), ("đường", 5_500), ("đuông", 2),
    ];

    #[test]
    fn a_bare_vietnamese_syllable_offers_its_forms() {
        let mut e = vietnamese_engine(FORMS, None);
        let strip = e.suggest("ban", &[], 16);
        for form in ["bản", "bán", "bạn", "bắn", "ban", "bàn", "bẩn", "bận"] {
            assert!(strip.iter().any(|w| w == form), "{form} missing from {strip:?}");
        }
        // Ranked with everything else: the commonest word still leads.
        assert_eq!("bằng", strip[0]);
        // A mark already typed stays.
        let strip = e.suggest("bân", &[], 8);
        assert!(strip.contains(&"bận".into()) && strip.contains(&"bẩn".into()), "{strip:?}");
        e.tone_forms_first = true;
        let strip = e.suggest("ban", &[], 12);
        assert_eq!(["bản", "bán", "bạn", "bắn"], strip[..4]);
        let at = |w: &str| strip.iter().position(|s| s == w);
        assert!(at("bằng") > at("bận"), "{strip:?}");
        // A word of one letter keeps its completions in front.
        assert_eq!("bằng", e.suggest("b", &[], 3)[0]);
        e.primary_language = "fr".into();
        assert_eq!("bằng", e.suggest("ban", &[], 8)[0]);
    }

    #[test]
    fn the_names_a_vietnamese_list_quotes_fall_behind_its_words() {
        let list = [("vaughan", 50_000), ("vauban", 40_000), ("vài", 2_000), ("vào", 1_500)];
        let mut e = vietnamese_engine(&list, None);
        let strip = e.suggest("va", &[], 8);
        let at = |w: &str| strip.iter().position(|s| s == w).unwrap_or_else(|| panic!("{w} in {strip:?}"));
        assert!(at("vài") < at("vaughan") && at("vào") < at("vauban"));
        // Typed out whole, it is what was typed.
        assert_eq!("vaughan", e.suggest("vaughan", &[], 3)[0]);
        // Another language of the mix that lists it offers it at its strength.
        e.secondaries.push(("en".into(), WordList::of(&[("vaughan", 50_000)])));
        assert_eq!("vaughan", e.suggest("va", &[], 8)[0]);
    }

    const TONES: &[(&str, i32)] = &[
        ("hòa", 3_490), ("hoà", 101), ("thủy", 697), ("khoẻ", 73), ("hoa", 2_600), ("hoàn", 4_000), ("lũy", 367),
        ("luý", 1), ("bình", 9_000), ("quý", 900), ("tòa", 2_230),
    ];

    #[test]
    fn a_word_in_two_tone_styles_is_one_word_in_the_chosen_one() {
        let new = ["hoà", "thuỷ", "khoẻ"];
        let old = ["hòa", "thủy", "khỏe"];
        for (style, shown, hidden) in [(false, new, old), (true, old, new)] {
            let mut e = vietnamese_engine(TONES, Some(style));
            for word in ["thủy", "thuỷ", "khoẻ", "khỏe", "Thuỷ"] {
                assert!(e.is_known_word(word), "{word}");
            }
            assert!(!e.is_known_word("thúy"));
            for (i, typed) in ["ho", "thu", "kho"].into_iter().enumerate() {
                let strip = e.suggest(typed, &[], 12);
                assert_eq!(1, strip.iter().filter(|w| *w == shown[i]).count(), "{typed}: {strip:?}");
                assert!(!strip.iter().any(|w| w == hidden[i]), "{typed}: {strip:?}");
            }
            // The unmarked word's forms as well.
            let strip = e.suggest("hoa", &[], 12);
            assert_eq!(1, strip.iter().filter(|w| *w == shown[0]).count(), "{strip:?}");
            assert!(!strip.iter().any(|w| w == hidden[0]), "{strip:?}");
        }
        // The two spellings do not stand in each other's way.
        assert_eq!(Some("luỹ".into()), vietnamese_engine(TONES, Some(false)).should_autocorrect("luy"));
        assert_eq!(Some("lũy".into()), vietnamese_engine(TONES, Some(true)).should_autocorrect("luy"));
        assert_eq!(Some("Lũy".into()), vietnamese_engine(TONES, Some(true)).should_autocorrect("Luy"));
    }

    #[test]
    fn a_word_typed_in_the_other_tone_style_is_not_respelled() {
        let mut e = vietnamese_engine(TONES, Some(false));
        let strip = e.suggest("hòa", &[], 8);
        assert_eq!("hòa", strip[0]);
        assert!(!strip.contains(&"hoà".into()), "{strip:?}");
        assert_eq!(None, e.should_autocorrect("hòa"));
        assert_eq!(None, vietnamese_engine(TONES, Some(true)).should_autocorrect("hoà"));
        // Left alone, or on another language, words stay as listed.
        assert_eq!("hòa", vietnamese_engine(TONES, None).suggest("hòa", &[], 8)[0]);
        e.primary_language = "gl".into();
        assert!(e.suggest("hòa", &[], 8).contains(&"hòa".into()));
    }

    #[test]
    fn the_users_words_pairs_and_blocks_count_in_both_tone_styles() {
        let mut e = vietnamese_engine(TONES, Some(true));
        e.lexicon.learn_word("choé", 3, "");
        e.lexicon.set_case("choé", "Choé");
        assert!(e.suggest("chó", &[], 5).contains(&"Chóe".into()));
        assert!(e.is_known_word("chóe"));
        assert!(!e.suggest("cho", &[], 12).contains(&"Choé".into()));
        e.old_tone_style = Some(false);
        assert!(e.suggest("cho", &[], 12).contains(&"Choé".into()));

        for blocked in ["hoà", "hòa"] {
            let mut e = vietnamese_engine(TONES, Some(false));
            e.blacklist.insert(blocked.into());
            let strip = e.suggest("ho", &[], 12);
            assert!(!strip.iter().any(|w| w == "hoà" || w == "hòa"), "{strip:?}");
        }

        let mut e = vietnamese_engine(TONES, Some(false));
        for _ in 0..3 {
            e.lexicon.learn_bigram("hòa", "bình");
            e.lexicon.learn_bigram("bình", "tòa");
        }
        assert!(e.suggest("", &["hoà"], 5).contains(&"bình".into()));
        let after = e.suggest("", &["bình"], 5);
        assert!(after.contains(&"toà".into()) && !after.contains(&"tòa".into()), "{after:?}");
    }

    #[test]
    fn capitals_beside_vietnamese_are_each_languages_own() {
        let capitals = |entries: &[(&str, i32)]| Dict::open(wmdict::write(&PackedTrie::of(entries)));
        let mut e = vietnamese_engine(&[("hell", 500), ("thuỷ", 600), ("thủy", 9_000)], Some(false));
        // Bit 0 is the first letter.
        e.capitals = capitals(&[("hell", 1), ("thuỷ", 1)]);
        e.secondaries.push(("en".into(), WordList::of(&[("hell", 900), ("london", 900)])));
        assert_eq!("Hell", e.display_of("hell"));
        assert_eq!("thuỷ", e.display_of("thuỷ"));
        e.secondary_capitals.insert("en".into(), capitals(&[("london", 1)]).unwrap());
        assert_eq!("hell", e.display_of("hell"));
        assert_eq!("London", e.display_of("london"));
    }

    #[test]
    fn marks_left_off_are_restored_and_real_words_left_alone() {
        let list = [
            ("tiếng", 9_000), ("toán", 8_000), ("toàn", 7_500), ("nghiêng", 6_000), ("nguyễn", 7_000), ("gửi", 5_000),
            ("đường", 5_500), ("không", 8_500), ("người", 8_200),
        ];
        let mut e = Predictor { dictionary: Some(WordList::of(&list)), ..Predictor::default() };
        for word in ["tiếng", "nguyễn", "gửi", "toán", "toàn", "xyzabc", "TIENG"] {
            assert_eq!(Decision::default(), e.decide(word, 1.0), "{word}");
        }
        for (typed, meant) in [
            ("tieng", "tiếng"), ("nguyen", "nguyễn"), ("khong", "không"), ("nguoi", "người"), ("duong", "đường"),
            ("ngiêng", "nghiêng"),
        ] {
            let decision = e.decide(typed, 1.0);
            assert_eq!(Some(meant), decision.apply.as_deref(), "{typed}");
            assert!(decision.certainty > 0.5, "{typed}: {}", decision.certainty);
        }
        // toàn and toán at once: no one word to pick.
        assert_eq!(None, e.decide("toan", 1.0).apply);
    }

    const SLIP_WORDS: &[(&str, i32)] = &[
        ("ông", 77_125), ("cùng", 24_903), ("đông", 6_921), ("nghiêng", 420), ("nghe", 1_200), ("người", 113_164),
        ("gà", 900), ("ghế", 400), ("các", 205_308), ("cạc", 20), ("đường", 10_498), ("tiếng", 11_897),
        ("được", 300_059), ("hoạch", 39), ("khuếch", 35), ("chuyện", 1_916), ("phải", 9_000), ("tải", 800),
        ("méo", 60), ("không", 71_862), ("giống", 11_428), ("bệnh", 3_028), ("bện", 40),
    ];

    /// What a Telex keyboard does with a buffer at the space.
    fn slip(e: &mut Predictor, keys: &str, previous: &[&str], own_capital: bool) -> Decision {
        let compose: &dyn Fn(&str) -> String = &vietnamese::tests::telex;
        e.decide_vietnamese_slip(&compose(keys), &VietnameseKeys { keys, compose }, 1.0, previous, own_capital, &[])
    }

    fn slip_engine(words: &[(&str, i32)]) -> Predictor {
        vietnamese_engine(words, None)
    }

    #[test]
    fn one_wrong_extra_or_swapped_telex_key_is_put_back() {
        let mut e = slip_engine(SLIP_WORDS);
        for (keys, word) in [
            // h for g, twice over, and a tone key in the middle of it.
            ("oonh", "ông"), ("ddoonh", "đông"), ("cufnh", "cùng"),
            // A key too many, and the y that khuếch is often given.
            ("dduwowchj", "được"), ("khuyeechs", "khuếch"),
            // Spelling rules, and marks left off under a tone.
            ("ngieeng", "nghiêng"), ("ghaf", "gà"), ("gees", "ghế"), ("nghuwowif", "người"), ("cacf", "các"),
            ("dduongf", "đường"), ("nguoif", "người"),
            ("Oonh", "Ông"),
        ] {
            assert_eq!(Some(word), slip(&mut e, keys, &[], false).apply.as_deref(), "{keys}");
        }
        for keys in ["fair", "meof", "ddkm", "ddc", "dd", "tieng", "khong", "duong", "dduong", "oong", "gif", "OONH", ""] {
            assert_eq!(Decision::default(), slip(&mut e, keys, &[], false), "{keys}");
        }
        // Shift pressed away from the start of a sentence reads as a name.
        let name = slip(&mut e, "Oonh", &[], true);
        assert_eq!((None, Some("Ông")), (name.apply.as_deref(), name.offer.as_deref()));
        e.skip_all_caps = false;
        assert_eq!(Some("ÔNG"), slip(&mut e, "OONH", &[], false).apply.as_deref());
    }

    #[test]
    fn a_rule_of_spelling_competes_with_a_key_too_many() {
        // lafc is là and a stray c far oftener than lạc, whose tone is
        // nowhere near the key, and nghaats may be nhất with a stray g.
        let mut e = slip_engine(&[("là", 274_244), ("lạc", 835), ("lác", 40), ("nhất", 32_342), ("ngất", 40)]);
        assert_eq!(Some("là"), slip(&mut e, "lafc", &[], false).apply.as_deref());
        assert_ne!(Some("ngất"), slip(&mut e, "nghaats", &[], false).apply.as_deref());
    }

    #[test]
    fn a_vietnamese_slip_needs_a_clear_word_to_make() {
        for words in [&[][..], &[("trường", 9_000)], &[("ôngh", 9_000)]] {
            assert_eq!(Decision::default(), slip(&mut slip_engine(words), "oonh", &[], false), "{words:?}");
        }
        assert_eq!(Some("ông"), slip(&mut slip_engine(&[("ông", 77_125), ("ôn", 30)]), "oonh", &[], false).apply.as_deref());
        // A fix with a rival a few times rarer: in at the eager end, not at
        // the careful one.
        let mut e = slip_engine(&[("ông", 4_000), ("ôn", 900)]);
        e.autocorrect_confidence = MIN_AUTOCORRECT_CONFIDENCE;
        assert_eq!(Some("ông"), slip(&mut e, "oonh", &[], false).apply.as_deref());
        e.autocorrect_confidence = MAX_AUTOCORRECT_CONFIDENCE;
        assert_eq!(None, slip(&mut e, "oonh", &[], false).apply);
        // Seen once after the word before, a rarer reading does not go in on
        // the strength of it.
        let mut e = slip_engine(&[("cùng", 3_000), ("cùn", 1_500)]);
        e.lexicon.learn_bigram("cuối", "cùn");
        assert_ne!(Some("cùn"), slip(&mut e, "cufnh", &["cuối"], false).apply.as_deref());
        // "dies" is díe on Telex: a word of another language they type.
        let mut e = slip_engine(&[("dí", 5_000)]);
        e.secondaries.push(("fr".into(), WordList::of(&[("dies", 500)])));
        assert_eq!(None, slip(&mut e, "dies", &[], false).apply);
    }

    #[test]
    fn the_users_own_words_undos_blocks_and_fixes_come_before_a_slip() {
        let mut e = slip_engine(SLIP_WORDS);
        e.lexicon.add_by_hand("ônh", "");
        assert_eq!(Decision::default(), slip(&mut e, "oonh", &[], false));

        let mut e = slip_engine(SLIP_WORDS);
        e.reject_correction("ônh", "ông", true);
        assert_eq!(None, slip(&mut e, "oonh", &[], false).apply);

        let mut e = slip_engine(SLIP_WORDS);
        e.blacklist.insert("ông".into());
        assert_ne!(Some("ông"), slip(&mut e, "oonh", &[], false).apply.as_deref());

        let mut e = slip_engine(SLIP_WORDS);
        for _ in 0..correction_memory::APPLY_AT {
            e.memory.teach("ônh", "ôn", "qwerty", correction_memory::Kind::PairOnly);
        }
        assert_eq!(Some("ôn"), slip(&mut e, "oonh", &[], false).apply.as_deref());
    }

    #[test]
    fn a_list_that_counted_the_slip_does_not_protect_it_and_a_short_one_does() {
        let letters = |mut i: u32| {
            let mut word = String::from("x");
            while i > 0 {
                word.push(char::from(b'a' + (i % 26) as u8));
                i /= 26;
            }
            word + "q"
        };
        let mut entries: Vec<(String, i32)> = (0..60_000).map(|i| (letters(i), 50)).collect();
        entries.extend(SLIP_WORDS.iter().map(|(w, n)| (w.to_string(), *n)));
        entries.push(("ônh".into(), 3));
        let mut e = slip_engine(&[]);
        e.custom = Some(WordList::of(&entries));
        assert_eq!(Some("ông"), slip(&mut e, "oonh", &[], false).apply.as_deref());
        let short: Vec<(&str, i32)> = SLIP_WORDS.iter().copied().chain([("ônh", 3)]).collect();
        assert_eq!(Decision::default(), slip(&mut slip_engine(&short), "oonh", &[], false));
    }

    #[test]
    fn a_portuguese_verb_takes_its_pronoun() {
        let words = [("cortar", 900), ("corta", 700), ("cortam", 300), ("fazemos", 400), ("disse", 2_000), ("lo", 50)];
        let mut e = Predictor { primary_language: "pt_BR".into(), english_sources: false, ..with(&words) };
        for word in ["cortá-lo", "Cortar-se", "fazemo-lo", "disse-lhe"] {
            assert!(e.is_known_word(word) && e.is_whole_compound(word), "{word}");
            assert_eq!(None, e.should_autocorrect(word), "{word}");
        }
        assert!(!e.is_known_word("cortar-lo"));
        for (typed, word) in [("cortá-l", "cortá-lo"), ("cortar-", "cortar-se"), ("cortalo", "cortá-lo"), ("Cortarse", "Cortar-se")] {
            let strip = e.suggest(typed, &[], 8);
            assert!(strip.iter().any(|w| w == word), "{typed}: {strip:?}");
        }
        assert_eq!("cortar", e.suggest("cortar", &[], 8)[0]);
        e.primary_language = "es".into();
        assert!(!e.is_known_word("cortá-lo"));
        assert!(!e.suggest("cortalo", &[], 8).contains(&"cortá-lo".into()));
    }

    fn german(words: &[(&str, i32)]) -> Predictor {
        Predictor { primary_language: "de".into(), english_sources: false, ..with(words) }
    }

    #[test]
    fn an_old_german_spelling_is_never_offered_and_stands_once_typed() {
        let all: Vec<&str> = old_german::WORDS.split_whitespace().collect();
        let modern: Vec<String> = all.iter().map(|w| w.replace('ß', "ss")).collect();
        let mut listed: Vec<(&str, i32)> = modern.iter().map(|w| (w.as_str(), 1_000_000)).collect();
        listed.extend(all.iter().map(|w| (*w, 5_000)));
        let mut e = german(&listed);
        for word in &all {
            let begun: String = word.chars().take(word.chars().count() - 1).collect();
            let strip = e.suggest(&begun, &[], 5);
            assert!(!strip.iter().any(|w| w.to_lowercase() == *word), "{word} in {strip:?}");
            assert_eq!(Decision::default(), e.decide(word, 1.0), "{word}");
        }
        assert_eq!(Decision::default(), german(&[("mißbrauch", 100_000)]).decide("mißbrauvh", 1.0));
        for _ in 0..3 {
            e.lexicon.learn_bigram("ich", "muß");
            e.lexicon.learn_bigram("ich", "muss");
        }
        assert_eq!(["muss"], e.suggest("", &["ich"], 5)[..]);
    }

    #[test]
    fn an_old_german_spelling_the_user_asked_for_is_offered() {
        let mut e = german(&[("daß", 100), ("das", 100)]);
        // Autocorrect's own words are learned too, so that is not asking.
        e.lexicon.learn_word("daß", 20, "de");
        assert!(!e.suggest("da", &[], 5).contains(&"daß".into()));
        e.lexicon.add_by_hand("daß", "de");
        assert!(e.suggest("da", &[], 5).contains(&"daß".into()));

        let mut e = german(&[("das", 100)]);
        for _ in 0..2 {
            e.memory.teach("dss", "daß", "qwertz", correction_memory::Kind::PairOnly);
        }
        assert_eq!(Some("daß".into()), e.should_autocorrect("dss"));
    }

    #[test]
    fn an_old_german_spelling_is_german_only() {
        let words = [("muß", 100)];
        let mut e = german(&words);
        e.primary_language = "nl".into();
        assert!(!e.old_german("muß"));
        // Beside a language that does not have the word, German is what it is.
        let mut e = german(&[("moet", 100)]);
        e.primary_language = "nl".into();
        e.secondaries.push(("de".into(), WordList::of(&words)));
        assert!(e.old_german("muß"));
        // Beside one that does, it is that language's word.
        e.dictionary = Some(WordList::of(&words));
        assert!(!e.old_german("muß"));
    }

    /// JoinEndingTest's engine: a few verbs and `more`.
    fn joiner(more: &[(&str, i32)]) -> Predictor {
        let mut words = vec![
            ("love", 6_547), ("loved", 4_340), ("loving", 2_000), ("box", 4_063), ("boxes", 2_396), ("capital", 1_500),
            ("capitals", 60),
        ];
        words.extend(more);
        Predictor { primary_language: "en".into(), ..with(&words) }
    }

    #[track_caller]
    fn assert_joins(e: &Predictor, cases: &[(&str, &str, Option<&str>)]) {
        for (stem, ending, joined) in cases {
            assert_eq!(*joined, e.join_candidate(Some(stem), ending).as_deref(), "{stem} {ending}");
        }
    }

    #[test]
    fn a_past_joins_only_as_the_verbs_own() {
        let e = joiner(&[
            ("she", 7_723), ("shed", 2_317), ("see", 7_290), ("seed", 1_799), ("seeing", 3_000), ("fee", 1_900),
            ("feed", 2_900), ("feeing", 100), ("we", 8_588), ("wed", 700), ("wing", 1_700), ("name", 5_962), ("named", 3_692),
        ]);
        assert_joins(&e, &[
            ("love", "d", Some("loved")), ("Love", "d", Some("loved")), ("she", "d", None), ("see", "d", None),
            ("fee", "d", None), ("we", "d", None),
            // Nothing here says *name* is a verb.
            ("name", "d", None), ("love", "r", None), ("love", "D", None), ("capital", "s", Some("capitals")),
        ]);
        // Too rare for the general rule, so the ending's own decides.
        let e = joiner(&[
            ("walk", 40), ("walked", 30), ("walking", 30), ("car", 40), ("care", 45), ("cared", 30), ("caring", 30),
            ("carring", 30), ("bite", 40), ("bit", 40), ("bited", 30), ("biting", 30), ("begin", 40), ("begined", 30),
            ("beginning", 30), ("stop", 40), ("stoped", 30), ("stopping", 30), ("breath", 40), ("breathe", 45),
            ("breathed", 30), ("breathing", 30),
        ]);
        assert_joins(&e, &[
            ("walk", "ed", Some("walked")), ("car", "ed", None), ("bit", "ed", None), ("begin", "ed", None),
            ("stop", "ed", None), ("breath", "ed", None),
        ]);
        // A full list's stray counts prove nothing.
        let e = joiner(&[
            ("the", 28_787_591), ("want", 200_000), ("wanted", 40_000), ("wanting", 2_000), ("wante", 20), ("cree", 900),
            ("creed", 5_000), ("creeing", 2), ("ed", 26_011), ("boss", 100_000), ("bosses", 20), ("es", 5_269),
            ("watch", 150_000), ("watches", 6_000), ("hat", 40_000), ("hate", 300_000), ("hates", 25_000), ("cloth", 5_000),
            ("clothes", 90_000), ("eggs", 30_000), ("eggses", 200), ("ing", 1_834), ("ly", 760), ("yodel", 900),
            ("yodeled", 300), ("yodeling", 500), ("regular", 21_961), ("regularly", 3_674), ("meek", 900), ("meekly", 200),
        ]);
        assert_joins(&e, &[
            ("want", "ed", Some("wanted")), ("cree", "d", None), ("boss", "es", None), ("watch", "es", Some("watches")),
            ("hat", "es", None), ("cloth", "es", None), ("eggs", "es", None), ("want", "ing", Some("wanting")),
            ("yodel", "ing", None), ("regular", "ly", Some("regularly")), ("meek", "ly", None),
        ]);
    }

    #[test]
    fn ing_and_ly_join_spelled_the_way_english_spells_them() {
        let e = joiner(&[
            ("run", 45), ("running", 40), ("hope", 45), ("hoped", 40), ("hoping", 40), ("stop", 45), ("stopped", 40),
            ("stopping", 40), ("begin", 45), ("beginning", 40), ("begining", 2), ("visit", 45), ("visited", 40),
            ("visiting", 40), ("visitting", 2), ("quit", 45), ("quitting", 40), ("die", 45), ("died", 40), ("dying", 40),
            ("try", 45), ("tried", 40), ("trying", 40), ("see", 45), ("seeing", 40), ("agree", 45), ("agreed", 40),
            ("agreeing", 40),
        ]);
        assert_joins(&e, &[
            ("love", "ing", Some("loving")), ("run", "ing", Some("running")), ("hope", "ing", Some("hoping")),
            ("stop", "ing", Some("stopping")), ("begin", "ing", Some("beginning")), ("visit", "ing", Some("visiting")),
            ("quit", "ing", Some("quitting")), ("die", "ing", Some("dying")), ("try", "ing", Some("trying")),
            ("see", "ing", Some("seeing")), ("agree", "ing", Some("agreeing")), ("capital", "ing", None),
            ("love", "ING", None),
        ]);
        let e = joiner(&[
            ("hop", 45), ("hopped", 40), ("hopping", 40), ("hoping", 45), ("bath", 45), ("bathed", 40), ("bathing", 40),
            ("bathe", 40), ("but", 45), ("butt", 40), ("butted", 40), ("butting", 40), ("caste", 20), ("casted", 20),
            ("cast", 45), ("casting", 40), ("tripp", 10), ("trip", 45), ("tripped", 40), ("tripping", 40), ("carrie", 20),
            ("carried", 40), ("carry", 45), ("carrying", 40), ("the", 45), ("thing", 45), ("morn", 20), ("morning", 45),
            ("her", 45), ("herring", 20),
        ]);
        for stem in ["hop", "bath", "but", "caste", "tripp", "carrie", "the", "morn", "her"] {
            assert_joins(&e, &[(stem, "ing", None)]);
        }
        let forms = [
            ("regular", "regularly"), ("happy", "happily"), ("nice", "nicely"), ("possible", "possibly"),
            ("gentle", "gently"), ("basic", "basically"), ("public", "publicly"), ("true", "truly"), ("full", "fully"),
            ("shy", "shyly"), ("usual", "usually"), ("sad", "sadly"),
        ];
        let mut words: Vec<(&str, i32)> = forms.iter().flat_map(|(stem, form)| [(*stem, 45), (*form, 40)]).collect();
        words.extend([("publically", 2), ("shily", 2)]);
        for (stem, form) in forms {
            assert_joins(&joiner(&words), &[(stem, "ly", Some(form))]);
        }
        let e = joiner(&[
            ("ear", 45), ("early", 45), ("app", 45), ("apple", 45), ("apply", 40), ("comp", 10), ("comply", 40), ("rep", 45),
            ("reply", 40), ("assemble", 40), ("assembly", 40), ("supple", 20), ("supply", 40), ("bull", 45), ("bully", 40),
            ("shel", 5), ("shell", 45), ("shelly", 40), ("medic", 30), ("medical", 45), ("medically", 30), ("night", 45),
            ("nightly", 40),
        ]);
        for stem in ["ear", "app", "apple", "comp", "rep", "assemble", "supple", "bull", "shel", "medic", "night"] {
            assert_joins(&e, &[(stem, "ly", None)]);
        }
        assert_joins(&e, &[("medical", "ly", Some("medically"))]);
    }

    #[test]
    fn an_ending_joins_only_in_its_own_language() {
        for other in ["es", "de", "fr"] {
            let mut e = joiner(&[]);
            e.secondaries.push((other.into(), WordList::of::<&str>(&[])));
            assert_joins(&e, &[("love", "d", None), ("love", "ing", None), ("capital", "s", Some("capitals"))]);
        }
        let mut e = joiner(&[]);
        e.lexicon.learn_word("d", 5, "");
        assert_joins(&e, &[("love", "d", Some("loved"))]);
        e.lexicon.add_by_hand("d", "");
        e.blacklist.insert("loving".into());
        assert_joins(&e, &[("love", "d", None), ("love", "ing", None)]);

        let mut e = german(&[("frei", 40), ("freiheit", 30), ("haus", 40), ("hausbar", 5)]);
        // Bit 0 is the first letter.
        e.capitals = Dict::open(wmdict::write(&PackedTrie::of(&[("freiheit", 1)])));
        assert_joins(&e, &[("Frei", "heit", Some("Freiheit")), ("frei", "Heit", None), ("haus", "bar", None)]);
        e.primary_language = "nl".into();
        assert_joins(&e, &[("Frei", "heit", None)]);
    }

    #[test]
    fn an_ending_already_there_finishes_a_picked_word() {
        let words = [
            ("regular", 3_009), ("regularly", 1_268), ("in", 8_669), ("to", 9_493), ("into", 7_000), ("the", 9_771),
            ("therapist", 2_100), ("a", 9_331), ("bout", 2_202), ("about", 8_500), ("help", 7_000), ("helpless", 1_500),
        ];
        let mut e = joiner(&words);
        for (pick, rest) in [("regular", "ly"), ("Regular", "LY"), ("love", "d")] {
            assert!(e.finishes_word(pick, rest), "{pick}{rest}");
        }
        for (pick, rest) in
            [("in", "to"), ("the", "rapist"), ("a", "bout"), ("help", "less"), ("box", "ly"), ("as regular", "ly"), ("", "")]
        {
            assert!(!e.finishes_word(pick, rest), "{pick}{rest}");
        }
        // A full list's stray count next to a very common word is no word.
        assert!(!joiner(&[("that", 10_203_742), ("thats", 900)]).finishes_word("that", "s"));
        e.lexicon.add_by_hand("boxly", "");
        assert!(e.finishes_word("box", "ly"));
        e.blacklist.insert("regularly".into());
        assert!(!e.finishes_word("regular", "ly"));
        e.primary_language = "de".into();
        assert!(!e.finishes_word("love", "d"));
    }

    #[test]
    fn only_the_other_languages_words_are_offered() {
        let mut e = with(&[("thanh", 9_000), ("tháng", 8_000), ("thang", 500)]);
        e.primary_language = "vi".into();
        e.secondaries = vec![("en".into(), WordList::of(&[("thank", 9_000), ("than", 8_000)]))];
        let has = |e: &mut Predictor, word: &str| e.suggest("tha", &[], 5).iter().any(|w| w == word);
        assert!(has(&mut e, "thanh"));
        e.own_words_hidden = true;
        assert!(has(&mut e, "thank") && !has(&mut e, "thanh") && !has(&mut e, "tháng"));
        // The list still knows its words, so they are left alone.
        assert!(e.is_known_word("thanh"));
        assert_eq!(None, e.decide("thanh", 1.0).apply);
        // A word the user added stays.
        e.lexicon.add_by_hand("thachsanh", "vi");
        assert!(e.suggest("thach", &[], 5).contains(&"thachsanh".to_string()));
    }

    #[test]
    fn korean_completes_from_a_syllable_half_typed() {
        let mut e = with(&[("한국", 900), ("하나", 800), ("한", 700), ("학교", 600)]);
        assert_eq!(vec!["한국", "하나"], e.jamo_completions("ㅎㅏㄴ", 5));
        assert_eq!(vec!["한국"], e.jamo_completions("ㅎㅏㄴ", 1));
        e.blacklist.insert("한국".into());
        assert_eq!(vec!["하나"], e.jamo_completions("ㅎㅏㄴ", 5));
        // The user's own words are among them.
        e.lexicon.learn_word("한글", 3, "ko");
        assert_eq!(vec!["한글", "하나"], e.jamo_completions("ㅎㅏㄴ", 5));
        assert!(e.jamo_completions("", 5).is_empty());
    }
}
