//! Elision: a short word losing its vowel against the vowel that follows, and
//! the apostrophe that marks the loss. French "ce est" is *c'est*, Italian
//! "lo albero" *l'albero*, and people skip the apostrophe as often as they
//! skip an accent (#215, #240). A port of `Elisions.kt`, whose comments give
//! the counts behind each table.
//!
//! The word lists were tokenised at the apostrophe, so they hold the fused
//! misspelling as a word and the real spelling hardly at all. What they do
//! hold is the two halves: a fused spelling is a prefix that elides plus a
//! word that starts with a vowel. Which prefix takes which word is grammar.
//! The short function words follow some prefixes and not others (`jet` is
//! never *j'et*), so those are listed; a longer content word is open to the
//! prefixes that take nouns and verbs alike, and for the pronoun prefixes
//! that only precede a verb it is asked to end the way a verb does.
//!
//! This decides only whether a spelling could be an elision. Whether it is
//! one is the engine's call, made against the lists.

use crate::accents;

/// The straight apostrophe, which is what the lists spell an elision with.
pub const APOSTROPHE: char = '\'';

/// A content word this short is a function word the tables did not list, and
/// guessing at it (`d` + `os`) is how nonsense gets in.
const MIN_CONTENT_WORD: usize = 3;

/// Whether `c` is an apostrophe, straight or typographic, or the Hebrew or
/// Armenian mark written in its place.
pub fn is_apostrophe(c: char) -> bool {
    matches!(c, '\'' | '\u{2019}' | '\u{2018}' | '\u{05F3}' | '\u{055A}')
}

/// One reading of a fused spelling: the prefix and the word after it.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct Split<'a> {
    pub prefix: &'static str,
    pub rest: &'a str,
}

impl Split<'_> {
    /// The spelling with its apostrophe, given the word `rest` resolved to.
    pub fn spell(&self, word: &str) -> String {
        format!("{}{APOSTROPHE}{word}", self.prefix)
    }
}

/// Words, and the prefixes that take them.
type Listed = (&'static [&'static str], &'static [&'static str]);

/// How one language elides.
pub struct Rules {
    /// Every prefix that elides, as typed without its lost vowel, longest
    /// first where one begins another.
    prefixes: &'static [&'static str],
    /// The short words that only some prefixes take, with their accents off.
    /// The last entry naming a word is the one that counts.
    function_words: &'static [Listed],
    /// Prefixes no word begins with on its own: `aujourdhui` is never a word,
    /// however often a list has seen it typed.
    always_elide: &'static [&'static str],
    /// Prefixes that take any content word: an article before a noun.
    open: &'static [&'static str],
    /// Prefixes that take a content word only when it looks like a verb.
    verbs_only: &'static [&'static str],
    verb_endings: &'static [&'static str],
    /// What a content word may start with to elide the prefix before it.
    vowels: &'static str,
    /// Function words whose accent the typist also left off: the word as
    /// typed, the prefixes, and what it is after them (`jusqua` is *jusqu'à*).
    respelled: &'static [(&'static str, &'static [&'static str], &'static str)],
    /// Spellings that are words whatever the grammar and the counts make of
    /// them.
    never: &'static [&'static str],
    /// Spellings meant as words far more often than as the elision, however
    /// the counts compare: the elision is offered, never committed.
    words_too: &'static [&'static str],
}

impl Rules {
    /// Whether the elision of `fused` is only ever offered.
    pub fn is_word_too(&self, fused: &str) -> bool {
        self.words_too.contains(&fused)
    }

    /// Whether `letters`, a composing buffer, is a prefix that elides, so an
    /// apostrophe typed after it ends the prefix rather than joining the word.
    pub fn is_prefix(&self, letters: &str) -> bool {
        self.prefixes.iter().any(|p| p.eq_ignore_ascii_case(letters))
    }

    /// Whether `text` ends in an elided prefix and its apostrophe ("l'",
    /// "qu'") with a word boundary in front of the prefix. What is composed
    /// after that is a word of its own.
    pub fn ends_with_elided_prefix(&self, text: &str) -> bool {
        let mut chars = text.chars();
        if !chars.next_back().is_some_and(is_apostrophe) {
            return false;
        }
        let before = chars.as_str();
        for prefix in self.prefixes {
            let start = match before.len().checked_sub(prefix.len()) {
                Some(start) if before.is_char_boundary(start) => start,
                _ => continue,
            };
            if before[start..].eq_ignore_ascii_case(prefix) {
                return !before[..start].chars().next_back().is_some_and(char::is_alphabetic);
            }
        }
        false
    }

    /// The readings of `fused`, a small-letter spelling with no apostrophe,
    /// that the grammar admits.
    pub fn splits<'a>(&self, fused: &'a str) -> Vec<Split<'a>> {
        if self.never.contains(&fused) || fused.contains(is_apostrophe) {
            return Vec::new();
        }
        self.prefixes
            .iter()
            .filter_map(|prefix| Some(Split { prefix, rest: fused.strip_prefix(prefix)? }))
            .filter(|s| !s.rest.is_empty() && self.admits(s.prefix, s.rest))
            .collect()
    }

    /// What `split`'s word is after its prefix when the lists must not choose
    /// it.
    pub fn respelled(&self, split: &Split) -> Option<&'static str> {
        let word = bare(split.rest);
        self.respelled.iter().find(|(w, p, _)| *w == word && p.contains(&split.prefix)).map(|r| r.2)
    }

    /// Whether `split`'s word stays as typed: a function word whose accented
    /// twin is a different word, after a prefix that takes the bare one. `ta`
    /// is *t'a*, never *t'à* (#1520).
    pub fn keeps_bare(&self, split: &Split) -> bool {
        let word = bare(split.rest);
        self.respelled.iter().any(|r| r.0 == word) && self.respelled(split).is_none()
    }

    /// Whether a spelling fused onto `prefix` can only ever be an elision.
    pub fn always_elides(&self, prefix: &str) -> bool {
        self.always_elide.contains(&prefix)
    }

    /// Whether the grammar lets `prefix` elide before `rest`.
    pub fn admits(&self, prefix: &str, rest: &str) -> bool {
        let word = bare(rest);
        if let Some((_, prefixes)) = self.function_words.iter().rev().find(|(w, _)| w.contains(&word.as_str())) {
            return prefixes.contains(&prefix);
        }
        let opens = rest.chars().next().is_some_and(|c| self.vowels.contains(c));
        if rest.encode_utf16().count() < MIN_CONTENT_WORD || !opens {
            return false;
        }
        self.open.contains(&prefix)
            || self.verbs_only.contains(&prefix) && self.verb_endings.iter().any(|e| rest.ends_with(e))
    }
}

/// The rules for `language`, or None for a language that does not elide.
pub fn rules_for(language: &str) -> Option<&'static Rules> {
    Some(match language.split(['-', '_']).next().unwrap_or(language) {
        "fr" => &FRENCH,
        "it" => &ITALIAN,
        "ca" => &CATALAN,
        "oc" => &OCCITAN,
        "rm" => &ROMANSH,
        "co" => &CORSICAN,
        "sc" => &SARDINIAN,
        "pms" => &PIEDMONTESE,
        _ => return None,
    })
}

/// Whether `text` ends in one of `language`'s elided prefixes and its
/// apostrophe; see [`Rules::ends_with_elided_prefix`].
pub fn ends_with_elided_prefix(text: &str, language: &str) -> bool {
    rules_for(language).is_some_and(|r| r.ends_with_elided_prefix(text))
}

/// `word` with its accents off.
fn bare(word: &str) -> String {
    let units: Vec<u16> = word.encode_utf16().map(accents::bare).collect();
    String::from_utf16_lossy(&units)
}

const FRENCH: Rules = Rules {
    prefixes: &[
        "jusqu", "lorsqu", "puisqu", "quoiqu", "quelqu", "presqu", "aujourd", "qu", "c", "j", "l", "d", "m", "n", "s", "t",
    ],
    function_words: &[
        // Both *a* and *à*: which one is read is `respelled`'s say.
        (&["a"], &["l", "m", "n", "t", "qu", "jusqu", "lorsqu", "puisqu", "quoiqu"]),
        (&["as", "ont"], &["l", "m", "n", "t"]),
        (&["ai"], &["j", "l", "n", "t"]),
        (&["aie"], &["j", "l", "m", "n", "t"]),
        (&["ait"], &["l", "m", "n", "t"]),
        (&["es"], &["n", "t"]),
        // Not t': *t'est* exists, but `test` is a word people type far more
        // often than they drop that apostrophe.
        (&["est"], &["c", "l", "m", "n", "s", "qu"]),
        (&["etait", "etaient"], &["c", "l", "m", "n", "s"]),
        (&["en"], &["c", "j", "l", "d", "m", "n", "s", "t", "qu", "jusqu", "lorsqu", "puisqu", "quoiqu"]),
        (&["y"], &["j", "l", "d", "m", "n", "s", "t", "qu"]),
        (&["on"], &["l", "qu", "lorsqu", "puisqu", "quoiqu"]),
        (&["un", "une"], &["l", "d", "qu", "quelqu", "lorsqu", "puisqu", "quoiqu"]),
        (&["uns", "unes"], &["quelqu"]),
        (&["il", "ils"], &["s", "qu", "lorsqu", "puisqu", "quoiqu"]),
        (&["elle", "elles"], &["d", "qu", "lorsqu", "puisqu", "quoiqu"]),
        (&["eu"], &["l", "n"]),
        (&["eux"], &["d", "qu"]),
        // *où* only; the conjunction *ou* elides nothing.
        (&["ou"], &["d", "jusqu"]),
        (&["et"], &[]),
        (&["au", "aux"], &["jusqu"]),
        (&["ici"], &["d", "qu", "jusqu"]),
        (&["avec"], &["qu"]),
        (&["hui"], &["aujourd"]),
        (&["ile"], &["l", "presqu"]),
    ],
    always_elide: &["jusqu", "lorsqu", "puisqu", "quoiqu", "quelqu", "presqu", "aujourd"],
    open: &["l", "d", "qu", "jusqu", "lorsqu", "puisqu", "quoiqu"],
    verbs_only: &["j", "n", "s", "m", "t"],
    verb_endings: &[
        "e", "es", "ent", "ons", "ez", "ais", "ait", "aient", "é", "ée", "és", "ées", "er", "ir", "re", "is", "it", "d",
        "ds", "t", "ts", "ra", "ras", "rez", "rons", "ront", "rais", "rait", "raient",
    ],
    vowels: "aeiouàâäéèêëîïôöùûüœæh",
    respelled: &[
        ("a", &["qu", "jusqu", "lorsqu", "puisqu", "quoiqu"], "à"),
        ("ou", &["d", "jusqu"], "où"),
        ("ile", &["l", "presqu"], "île"),
    ],
    never: &[],
    words_too: &["ma", "ta", "tes"],
};

const ITALIAN: Rules = Rules {
    prefixes: &[
        "quell", "quest", "nient", "grand", "dell", "nell", "dall", "sull", "anch", "tutt", "sant", "bell", "buon",
        "mezz", "all", "dov", "com", "un", "c", "d", "l", "m", "t",
    ],
    function_words: &[
        // *è*, which `respelled` spells back: the lists answer "e".
        (&["e", "era", "erano"], &["c", "dov", "com"]),
        (&["eravamo", "eravate", "ero", "eri"], &["c"]),
        (&["ho", "ha", "hanno"], &["l", "c", "m", "t"]),
        // Not t': `thai` is a word people type.
        (&["hai"], &["l", "c", "m"]),
        (&["abbiamo", "avete"], &["c"]),
        (&["io", "esso", "essa", "essi", "esse"], &["anch"]),
        // The adjectives elide in a short list of phrases (`quest'anno`,
        // `mezz'ora`) and nothing else: left open, `quest` read *questore*, a
        // police chief, as `quest'ore`. The open prefixes take these too.
        (
            &[
                "anno", "anni", "ora", "uomo", "uomini", "estate", "inverno", "idea", "aria", "opera", "epoca",
                "occasione", "immagine", "amore", "anima", "isola", "età",
            ],
            &[
                "quest", "grand", "sant", "bell", "buon", "mezz", "l", "d", "un", "dell", "nell", "dall", "sull", "all",
                "quell",
            ],
        ),
        (
            &["altro", "altra", "altri", "altre"],
            &["tutt", "nient", "quest", "un", "l", "d", "dell", "quell", "all"],
        ),
        (&["uno", "una"], &["tutt", "l"]),
    ],
    always_elide: &[],
    open: &["l", "d", "un", "dell", "nell", "dall", "sull", "all", "quell"],
    verbs_only: &[],
    verb_endings: &[],
    vowels: "aeiouàèéìíòóùúh",
    respelled: &[("e", &["c", "dov", "com"], "è")],
    // *duomo* is a cathedral, and 1,300 times rarer than *uomo*.
    never: &["duomo"],
    // *ce* is a word of its own (`ce l'ho`).
    words_too: &["ce"],
};

const CATALAN: Rules = Rules {
    prefixes: &["l", "d", "s", "m", "t", "n"],
    function_words: &[
        // *haver*, the auxiliary every weak pronoun leans on.
        (
            &["ha", "han", "has", "he", "hem", "heu", "havia", "havien", "hauria", "haura"],
            &["l", "s", "m", "t", "n"],
        ),
        (&["hi"], &["l", "s", "m", "t", "n"]),
        (&["ho"], &["s", "m", "t", "n"]),
        (&["esta", "estan", "estava", "estaven", "estat"], &["s"]),
        (&["un", "una", "uns", "unes"], &["d", "l"]),
        (&["altre", "altra", "altres"], &["l", "d", "n"]),
    ],
    always_elide: &[],
    open: &["l", "d"],
    verbs_only: &[],
    verb_endings: &[],
    vowels: "aeiouàèéíòóúïüh",
    respelled: &[],
    // *dens* is dense, and `lamb` and `lets` are English.
    never: &["dens", "lamb", "lets"],
    words_too: &[],
};

const OCCITAN: Rules = Rules {
    prefixes: &["qu", "pr", "l", "d", "s", "n"],
    function_words: &[
        (&["a", "ei", "en", "era", "eran", "es", "avia", "avian"], &["qu"]),
        (&["an"], &["qu", "l"]),
        (&["un", "una", "unes", "unas"], &["d", "qu"]),
        (&["amor", "aquo", "aco", "aqui"], &["pr"]),
    ],
    always_elide: &[],
    // *ma* and *ta* are "my" and "your", so `m'` and `t'` are no prefixes.
    open: &["l", "d", "qu", "s", "n"],
    verbs_only: &[],
    verb_endings: &[],
    vowels: "aeiouàèéíòóúüh",
    respelled: &[],
    never: &[],
    words_too: &[],
};

const ROMANSH: Rules = Rules {
    prefixes: &["mintg", "quest", "sch", "ch", "in", "si", "l", "d", "n", "s"],
    function_words: &[
        (
            &["e", "en", "ha", "han", "era", "eran", "aveva", "avevan", "i", "ins", "il", "el", "ils", "els", "ella", "igl"],
            &["ch", "sch", "n"],
        ),
        (&["in", "ina"], &["d"]),
    ],
    always_elide: &[],
    open: &["l", "d", "in", "si", "quest", "mintg", "s", "n"],
    verbs_only: &[],
    verb_endings: &[],
    vowels: "aeiouàèéìíòóùúh",
    respelled: &[("e", &["ch", "n", "sch"], "è")],
    never: &[],
    words_too: &[],
};

const CORSICAN: Rules = Rules {
    prefixes: &["nant", "cum", "com", "ind", "sin", "ch", "un", "l", "d", "s"],
    function_words: &[
        (
            &["eddu", "ellu", "ella", "eddi", "edda", "elle", "iddu", "iddi", "era", "ha"],
            &["ch", "com", "cum", "ind"],
        ),
        (&["e"], &["ch", "ind"]),
        (&["a"], &["sin", "nant"]),
    ],
    always_elide: &[],
    open: &["l", "d", "un", "s"],
    verbs_only: &[],
    verb_endings: &[],
    vowels: "aeiouàèéìíòóùúh",
    respelled: &[("e", &["ch", "ind"], "è"), ("a", &["sin", "nant"], "à")],
    never: &[],
    words_too: &[],
};

const SARDINIAN: Rules = Rules {
    prefixes: &["sant", "nch", "dd", "nd", "ch", "un", "s", "l", "b", "d"],
    function_words: &[(
        &["at", "ant", "aiant", "aiat", "est", "aian", "an", "apat", "istat", "in"],
        &["dd", "nd", "nch", "ch", "l", "b", "s"],
    )],
    always_elide: &[],
    // `s'` is the article here (su, sa), so it opens onto anything.
    open: &["s", "un", "d", "sant", "l", "b"],
    verbs_only: &[],
    verb_endings: &[],
    vowels: "aeiouàèéìíòóùúh",
    respelled: &[],
    never: &[],
    words_too: &[],
};

const PIEDMONTESE: Rules = Rules {
    prefixes: &["dl", "dj", "sl", "pr", "ch", "l", "d", "n", "j", "s"],
    function_words: &[
        (&["a", "as", "i", "el", "an", "ij", "o", "un", "na"], &["ch"]),
        (&["e", "ha"], &["l"]),
    ],
    always_elide: &[],
    open: &["l", "d", "n", "j", "dl", "dj", "sl", "pr", "s"],
    verbs_only: &[],
    verb_endings: &[],
    // `ë` is a vowel of its own here.
    vowels: "aeiouàèéìíòóùúëh",
    respelled: &[("e", &["l"], "é")],
    never: &[],
    words_too: &[],
};

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn the_prefix_tests_serve_the_apostrophe_key() {
        let rules = rules_for("fr").unwrap();
        assert!(rules.is_prefix("l") && rules.is_prefix("Qu") && rules.is_prefix("aujourd"));
        assert!(!rules.is_prefix("don") && !rules.is_prefix(""));
        // A buffer composed after "l'" is a word of its own; after "sil'" the
        // apostrophe belongs to whatever "sil" was.
        for text in ["je l'", "qu’", "L'", "«l'", "aujourd'", "1l'"] {
            assert!(ends_with_elided_prefix(text, "fr"), "{text}");
        }
        for text in ["sil'", "je l", "'", "", "él'", "é'", "😀'", "don'"] {
            assert!(!ends_with_elided_prefix(text, "fr"), "{text}");
        }
        assert!(ends_with_elided_prefix("un'", "it_IT"));
        assert!(!ends_with_elided_prefix("l'", "en"));
        let rules = rules_for("it").unwrap();
        for prefix in ["l", "d", "un", "dell", "quest", "anch"] {
            assert!(rules.is_prefix(prefix));
            assert!(rules.ends_with_elided_prefix(&format!("{prefix}'")));
        }
        assert!(!rules.is_prefix("al") && !rules.ends_with_elided_prefix("albero"));
    }

    #[test]
    fn a_named_word_is_refused_whatever_the_grammar_says() {
        let rules = rules_for("ca").unwrap();
        assert!(rules.splits("dens").is_empty());
        assert!(rules.admits("d", "ens"));
        assert!(rules_for("it").unwrap().is_word_too("ce"));
    }

    #[test]
    fn a_split_names_its_prefix_and_its_word() {
        let rules = rules_for("fr").unwrap();
        assert_eq!(vec![Split { prefix: "qu", rest: "il" }], rules.splits("quil"));
        assert_eq!("qu'il", rules.splits("quil")[0].spell("il"));
        assert!(rules.splits("jet").is_empty() && rules.splits("l'ami").is_empty() && rules.splits("l").is_empty());
        let a = Split { prefix: "jusqu", rest: "a" };
        assert_eq!(Some("à"), rules.respelled(&a));
        assert!(!rules.keeps_bare(&a));
        assert!(rules.keeps_bare(&Split { prefix: "t", rest: "a" }));
        assert!(rules.always_elides("aujourd") && !rules.always_elides("l"));
        assert!(rules.admits("c", "était"), "accents off for the tables");
        for language in ["de", "pl", "tr", "nl", "cy", "en", ""] {
            assert!(rules_for(language).is_none());
        }
    }
}
