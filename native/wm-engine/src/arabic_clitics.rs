//! Arabic writes conjunctions, prepositions, the article and pronouns onto
//! the word: وبمقتنياتهن is و + ب + مقتنيات + هن. A word list holds the stems
//! and the commonest whole forms, never all of them, so the prefix comes off
//! before the stem completes and the ending is read back onto it. A port of
//! `ArabicClitics.kt`.

/// The language whose words take these.
pub const LANGUAGE: &str = "ar";

/// The prefixes, longest first so وبال is read before و: a conjunction (و,
/// ف), then a preposition (ب, ل, ك) or the future marker (س), then the
/// article (ال). لل is ل before ال, which drops its alif.
#[rustfmt::skip]
const PREFIXES: [&str; 25] = [
    "وبال", "فبال", "وكال", "فكال",
    "ولل", "فلل", "وال", "فال", "بال", "كال",
    "لل", "وب", "فب", "ول", "فل", "وك", "فك", "وس", "فس", "ال",
    "و", "ف", "ب", "ل", "ك",
];

/// The fewest letters of stem worth completing after a prefix: one letter
/// would list half the dictionary.
pub const MIN_STEM: usize = 2;

/// The pronoun endings: his, her, their (two, men, women), your (one, two,
/// men, women), my, our, and me on a verb (كتبني).
pub const ENCLITICS: [&str; 12] = ["ه", "ها", "هم", "هما", "هن", "ك", "كم", "كما", "كن", "ي", "ني", "نا"];

/// The endings any noun or verb takes alike, so that one speaks for the rest.
/// ني is a verb's alone.
const INTERCHANGEABLE: [&str; 8] = ["ها", "هم", "هما", "هن", "كم", "كما", "كن", "نا"];

const LONGEST_ENCLITIC: usize = 3;

fn letters(text: &str) -> usize {
    text.chars().count()
}

/// `typed` as its prefix and the stem being typed after it; None when it
/// starts with none or leaves fewer than [`MIN_STEM`] letters after it. The
/// longest prefix that leaves a stem wins.
pub fn split(typed: &str) -> Option<(&'static str, &str)> {
    PREFIXES.iter().find_map(|prefix| {
        let stem = typed.strip_prefix(prefix)?;
        (letters(stem) >= MIN_STEM).then_some((*prefix, stem))
    })
}

/// Whether `word` reads as a stem `known` vouches for, after any prefix, with
/// a whole pronoun ending of two letters or more: the spelling checker's
/// rules let some nouns take only a few of the endings, and a word list holds
/// the commonest forms only.
///
/// A one-letter ending (ه, ك, ي) is left to the checker and the lists: مدرسه
/// is "his teacher" but far oftener مدرسة typed with ه, and that slip must
/// stay correctable. Nor after the article: الكتابهم is no word. The stem is
/// tried with a final ت or ا read back as ة or ى (مدرستهن) and a verb's و as
/// its وا (كتبوهن).
pub fn has_known_stem(word: &str, known: &dyn Fn(&str) -> bool) -> bool {
    ENCLITICS.iter().filter(|e| letters(e) >= 2).any(|ending| {
        let Some(head) = word.strip_suffix(ending).filter(|h| letters(h) >= MIN_STEM) else {
            return false;
        };
        let verb = head.ends_with('و').then(|| format!("{head}ا"));
        let forms = [Some(head.to_string()), restored(head), verb];
        forms.iter().flatten().filter(|form| !form.starts_with("ال")).any(|form| {
            known(form)
                || PREFIXES.iter().filter(|p| !p.ends_with("ال") && !p.ends_with("لل")).any(|prefix| {
                    form.strip_prefix(prefix)
                        .is_some_and(|stem| letters(stem) >= MIN_STEM && !stem.starts_with("ال") && known(stem))
                })
        })
    })
}

/// One reading of a typed word as stem plus ending.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Ending {
    /// The word to offer.
    pub whole: String,
    /// The stem as a word list holds it: without any prefix, and with its own
    /// final letter, ة or ى, where the ending changed it.
    pub stem: String,
    /// How many letters of the ending were already typed.
    pub typed_ending: usize,
    pub ending: &'static str,
}

/// Whether `e` is a form to offer, going by a checker that `accepts` whole
/// words. The checker gives many stems only some of the endings, so once an
/// ending has been begun, a stem it takes with one of the
/// [`INTERCHANGEABLE`] ones is taken with all of them. A particle (ثم) takes
/// none and gets none.
pub fn takes(e: &Ending, accepts: &dyn Fn(&str) -> bool) -> bool {
    if accepts(&e.whole) {
        return true;
    }
    if e.typed_ending == 0 || !INTERCHANGEABLE.contains(&e.ending) {
        return false;
    }
    let attached = e.whole.strip_suffix(e.ending).unwrap_or(&e.whole);
    INTERCHANGEABLE.iter().any(|other| *other != e.ending && accepts(&format!("{attached}{other}")))
}

/// Every way `typed` reads as a stem followed by the start of a pronoun
/// ending, each ending that start could become spelled out. A stem ending in
/// ة takes the ending on ت (مدرسة, مدرستها) and one ending in ى on ا
/// (مستشفى, مستشفاه), so a typed ت or ا before the ending is tried as the
/// stem's own ة or ى as well. The stem is tried whole and with each prefix it
/// could start with taken off, since a word may start with a prefix's letter
/// (كتاب). Nothing for a stem shorter than [`MIN_STEM`], and the ending is
/// never the whole word.
pub fn endings(typed: &str) -> Vec<Ending> {
    let mut out: Vec<Ending> = Vec::new();
    let cuts: Vec<usize> = typed.char_indices().map(|(i, _)| i).chain([typed.len()]).collect();
    for k in 0..=LONGEST_ENCLITIC.min(cuts.len() - 1) {
        let (head, tail) = typed.split_at(cuts[cuts.len() - 1 - k]);
        if letters(head) < MIN_STEM {
            continue;
        }
        let enclitics: Vec<&'static str> = ENCLITICS.into_iter().filter(|e| e.starts_with(tail)).collect();
        if enclitics.is_empty() {
            continue;
        }
        let attached = attached_form(head);
        for as_typed in [Some(head.to_string()), restored(head)].iter().flatten() {
            let bare = PREFIXES.iter().filter_map(|p| as_typed.strip_prefix(p));
            for stem in std::iter::once(as_typed.as_str()).chain(bare).filter(|s| letters(s) >= MIN_STEM) {
                for ending in &enclitics {
                    let whole = format!("{attached}{ending}");
                    if !out.iter().any(|e| e.whole == whole && e.stem == stem) {
                        out.push(Ending { whole, stem: stem.to_string(), typed_ending: k, ending });
                    }
                }
            }
        }
    }
    out
}

/// `head` with its last letter `from` changed to `to`.
fn swapped(head: &str, from: char, to: char) -> Option<String> {
    head.strip_suffix(from).map(|rest| format!("{rest}{to}"))
}

/// `head` with a final ت or ا read back as the stem's own ة or ى.
fn restored(head: &str) -> Option<String> {
    swapped(head, 'ت', 'ة').or_else(|| swapped(head, 'ا', 'ى'))
}

/// `stem` as it is spelled with an ending after it: a final ة on ت, a final ى
/// on ا.
fn attached_form(stem: &str) -> String {
    swapped(stem, 'ة', 'ت').or_else(|| swapped(stem, 'ى', 'ا')).unwrap_or_else(|| stem.to_string())
}

#[cfg(test)]
mod tests {
    use super::*;

    fn wholes(typed: &str, stem: &str) -> Vec<String> {
        endings(typed).into_iter().filter(|e| e.stem == stem).map(|e| e.whole).collect()
    }

    fn sorted(mut words: Vec<String>) -> Vec<String> {
        words.sort();
        words
    }

    #[test]
    fn the_longest_prefix_that_leaves_a_stem_wins() {
        assert_eq!(Some(("وب", "مقتني")), split("وبمقتني"));
        assert_eq!(Some(("وال", "كتا")), split("والكتا"));
        assert_eq!(Some(("لل", "طلا")), split("للطلا"));
        assert!(PREFIXES.windows(2).all(|p| letters(p[0]) >= letters(p[1])));
    }

    #[test]
    fn too_little_left_after_the_prefix_is_no_split() {
        assert_eq!(None, split("وب"));
        assert_eq!(None, split("ك"));
        assert_eq!(None, split("مكتبة"));
        assert_eq!(None, split(""));
    }

    #[test]
    fn a_finished_stem_takes_every_ending() {
        let words = wholes("كتاب", "كتاب");
        assert!(words.contains(&"كتابها".to_string()));
        assert!(words.contains(&"كتابهم".to_string()));
        assert_eq!(ENCLITICS.len(), words.len());
    }

    #[test]
    fn a_begun_ending_narrows_to_the_endings_it_starts() {
        // The word as typed is among them; the engine leaves that one out.
        let expected = sorted(["كتابه", "كتابها", "كتابهم", "كتابهما", "كتابهن"].map(String::from).to_vec());
        assert_eq!(expected, sorted(wholes("كتابه", "كتاب")));
        assert!(endings("كتابه").iter().filter(|e| e.stem == "كتاب").all(|e| e.typed_ending == 1));
    }

    #[test]
    fn ta_marbuta_and_alif_maqsura_take_the_ending_on_their_own_letters() {
        let holds = |typed: &str, whole: &str| endings(typed).iter().any(|e| e.whole == whole);
        assert!(holds("مدرسة", "مدرستها"));
        assert!(wholes("مدرستك", "مدرسة").contains(&"مدرستكم".to_string()));
        assert!(holds("مستشفى", "مستشفاه"));
    }

    #[test]
    fn a_prefix_comes_off_the_stem_the_lists_are_asked_for() {
        assert!(endings("وكتابه").iter().any(|e| e.whole == "وكتابهم" && e.stem == "كتاب"));
        assert!(endings("و").is_empty());
        assert!(endings("").is_empty());
    }

    #[test]
    fn one_ending_the_checker_takes_speaks_for_the_others() {
        // The checker knows مقتنيات with هن and not with هما.
        let checker = |w: &str| ["وبمقتنياتهن", "كتابه"].contains(&w);
        let offered = |typed: &str| {
            endings(typed).into_iter().filter(|e| takes(e, &checker)).collect::<Vec<Ending>>()
        };
        let begun = offered("وبمقتنياته").into_iter().filter(|e| e.stem == "مقتنيات").map(|e| e.whole).collect();
        let expected = ["وبمقتنياتها", "وبمقتنياتهم", "وبمقتنياتهما", "وبمقتنياتهن"].map(String::from).to_vec();
        assert_eq!(sorted(expected), sorted(begun));
        // With no ending begun only what the checker takes is offered.
        assert!(!offered("وبمقتنيات").is_empty());
        assert!(offered("وبمقتنيات").iter().all(|e| e.whole == "وبمقتنياتهن"));
        // A particle takes no ending, so none is made up for it.
        assert!(offered("ثمه").is_empty());
    }

    fn known(word: &str) -> bool {
        ["مقتنيات", "مدرسة", "كتاب", "كتبوا", "مدرس"].contains(&word)
    }

    #[test]
    fn a_known_stem_takes_every_pronoun_ending_behind_any_prefix() {
        for word in ["وبمقتنياتهن", "وبمقتنياتهما", "مقتنياتهم", "مدرستهن", "فكتابكما", "كتبوهن"] {
            assert!(has_known_stem(word, &known), "{word}");
        }
    }

    #[test]
    fn one_letter_endings_the_article_and_unknown_stems_are_left_to_the_checker() {
        for word in ["مدرسه", "الكتابهم", "وبالكتابهم", "مقتنياتهب", "كتيبهن", "", "هم"] {
            assert!(!has_known_stem(word, &known), "{word}");
        }
    }

    #[test]
    fn odd_unicode_does_not_panic() {
        for word in ["👩‍👧هم", "e\u{301}ها", "وب🙂🙂", "ه\u{64e}ا"] {
            let _ = (split(word), endings(word), has_known_stem(word, &|_| true));
        }
    }
}
