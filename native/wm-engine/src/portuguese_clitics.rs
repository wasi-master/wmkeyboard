//! Portuguese pronouns written onto the verb with a hyphen: cortar-se,
//! cortá-lo, vendê-la, parti-los, pô-lo, fazemo-lo, cortam-no. No word list
//! holds them. A port of `PortugueseClitics.kt`.
//!
//! - After an infinitive the r drops before lo, la, los, las, and the vowel
//!   takes its accent: cortar → cortá-lo, vender → vendê-lo, partir →
//!   parti-lo, pôr → pô-lo. The same lo forms follow a verb ending in s or z,
//!   which drops it: cortas → corta-lo, fazemos → fazemo-lo, fiz → fi-lo.
//! - After a nasal ending (-m, -ão, -õe) o and a become no and na: cortam-no.
//! - Every other pronoun goes on the verb as it is: cortar-se, deu-me,
//!   disse-lhe. The bare o, a, os, as only after a vowel: cortou-o.
//!
//! Mesoclisis (far-se-á) and the joined pairs (lho, mo) are left out.

/// The base language code whose words take these.
pub const LANGUAGE: &str = "pt";

/// Pronouns that replace a final r, s or z.
const LO: [&str; 4] = ["lo", "la", "los", "las"];
/// Pronouns after a nasal ending.
const NO: [&str; 4] = ["no", "na", "nos", "nas"];
/// The bare third-person pronouns, after a vowel only.
const BARE: [&str; 4] = ["o", "a", "os", "as"];
/// The rest, which go on any verb form.
const PLAIN: [&str; 7] = ["se", "me", "te", "nos", "vos", "lhe", "lhes"];
/// Every one of them once, in the order they are read.
const ALL: [&str; 18] = [
    "se", "me", "te", "nos", "vos", "lhe", "lhes", "lo", "la", "los", "las", "no", "na", "nas", "o", "a", "os", "as",
];
/// Offered right after a bare hyphen, the commonest first.
const AFTER_HYPHEN: [&str; 8] = ["se", "lo", "la", "me", "los", "las", "lhe", "nos"];
/// The fewest letters before the pronoun when no hyphen was typed: `amase` is
/// not `am-ase`.
const MIN_FORM: usize = 3;

/// One spelling of a verb with a pronoun on it, and the listed word it hangs
/// on.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Reading {
    pub word: String,
    pub host: String,
}

/// Whether `typed` is a verb with its pronoun on, spelled right: the test that
/// keeps cortá-lo out of autocorrect's way.
pub fn is_enclitic(typed: &str, is_word: &dyn Fn(&str) -> bool) -> bool {
    typed.rsplit_once('-').is_some_and(|(form, pronoun)| {
        ALL.contains(&pronoun) && hosts(form, pronoun, is_word).iter().any(|(_, spelled)| spelled == form)
    })
}

/// Each spelling `typed` can be read as, in the order found. Typed with a
/// hyphen, the part after it is the pronoun or its start (nothing after it
/// offers the common ones). Typed without, it has to end in a whole pronoun
/// and not be a word itself, and the single-letter ones are not read:
/// `cortalo` is cortá-lo, `cortarse` cortar-se.
pub fn readings(typed: &str, is_word: &dyn Fn(&str) -> bool) -> Vec<Reading> {
    let mut out: Vec<Reading> = Vec::new();
    let mut read = |form: &str, pronoun: &str| {
        for (host, spelled) in hosts(form, pronoun, is_word) {
            let word = format!("{spelled}-{pronoun}");
            if out.iter().all(|r| r.word != word) {
                out.push(Reading { word, host });
            }
        }
    };
    if let Some((form, begun)) = typed.rsplit_once('-').filter(|(form, _)| !form.is_empty()) {
        if form.contains('-') {
            return out;
        }
        let pronouns: &[&str] = if begun.is_empty() { &AFTER_HYPHEN } else { &ALL };
        for pronoun in pronouns.iter().filter(|p| p.starts_with(begun)) {
            read(form, pronoun);
        }
        return out;
    }
    if is_word(typed) {
        return out;
    }
    let mut longest = ALL;
    longest.sort_by_key(|p| std::cmp::Reverse(p.len()));
    for pronoun in longest.into_iter().filter(|p| p.len() > 1) {
        if let Some(form) = typed.strip_suffix(pronoun).filter(|form| form.chars().count() >= MIN_FORM) {
            read(form, pronoun);
        }
    }
    out
}

/// The listed words `form` can stand for in front of `pronoun`, each with the
/// way `form` is spelled there. `form` may be typed without its accent.
fn hosts(form: &str, pronoun: &str, is_word: &dyn Fn(&str) -> bool) -> Vec<(String, String)> {
    let Some(last) = form.chars().next_back() else {
        return Vec::new();
    };
    let mut out: Vec<(String, String)> = Vec::new();
    let mut add = |host: String, spelled: String| {
        if is_word(&host) && !out.iter().any(|(h, s)| *h == host && *s == spelled) {
            out.push((host, spelled));
        }
    };
    let stem = &form[..form.len() - last.len_utf8()];
    if LO.contains(&pronoun) {
        let ends: &[(&str, &str)] = match last {
            'a' | 'á' => &[("ar", "á")],
            'e' | 'ê' => &[("er", "ê")],
            'i' | 'í' => &[("ir", "i")],
            'o' | 'ô' => &[("ôr", "ô"), ("or", "ô")],
            _ => &[],
        };
        for (infinitive, bare) in ends {
            add(format!("{stem}{infinitive}"), format!("{stem}{bare}"));
        }
        if "aeiou".contains(last) {
            add(format!("{form}s"), form.to_string());
            add(format!("{form}z"), form.to_string());
        }
    }
    let nasal = form.ends_with("ão") || form.ends_with("õe");
    if (NO.contains(&pronoun) && (last == 'm' || nasal))
        || (BARE.contains(&pronoun) && "aeiouáéíóúâêô".contains(last) && !nasal)
        || PLAIN.contains(&pronoun)
    {
        add(form.to_string(), form.to_string());
    }
    out
}

#[cfg(test)]
mod tests {
    use super::*;

    const WORDS: [&str; 12] = [
        "cortar", "cortas", "corta", "vender", "partir", "pôr", "fazemos", "fiz", "cortam", "cortou", "deu", "disse",
    ];

    fn is_word(word: &str) -> bool {
        WORDS.contains(&word)
    }

    fn read(typed: &str) -> Vec<String> {
        readings(typed, &is_word).into_iter().map(|r| r.word).collect()
    }

    #[test]
    fn each_ending_takes_its_pronoun() {
        for (typed, word) in [
            // An infinitive drops its r and takes the accent.
            ("cortá-lo", "cortá-lo"), ("corta-lo", "cortá-lo"), ("vende-la", "vendê-la"), ("parti-los", "parti-los"),
            ("po-lo", "pô-lo"),
            // A form in s or z drops it.
            ("fazemo-lo", "fazemo-lo"), ("fi-lo", "fi-lo"), ("corta-lo", "corta-lo"),
            // Nasal and vowel endings.
            ("cortam-no", "cortam-no"), ("cortou-o", "cortou-o"), ("disse-lhe", "disse-lhe"),
            // No hyphen typed, or the pronoun only begun.
            ("cortalo", "cortá-lo"), ("cortarse", "cortar-se"), ("cortar-s", "cortar-se"),
        ] {
            assert!(read(typed).iter().any(|w| w == word), "{typed}: {:?}", read(typed));
        }
        assert!(!read("cortar-o").contains(&"cortar-o".to_string()));
        assert!(read("cortar").is_empty() && read("").is_empty() && read("-").is_empty() && read("a-b-se").is_empty());
    }

    #[test]
    fn the_pronoun_begun_or_not_typed_yet() {
        let mut found = read("cortá-lo");
        found.sort();
        assert_eq!(["cortá-lo", "cortá-los"], found[..]);
        for (typed, words) in
            [("cortá-l", &["cortá-lo", "cortá-la", "cortá-los", "cortá-las"][..]), ("cortar-", &["cortar-se", "cortar-me"])]
        {
            let found = read(typed);
            assert!(words.iter().all(|w| found.iter().any(|f| f == w)), "{typed}: {found:?}");
        }
    }

    #[test]
    fn what_is_spelled_right_is_known() {
        for word in ["cortá-lo", "cortar-se", "deu-me"] {
            assert!(is_enclitic(word, &is_word), "{word}");
        }
        for word in ["cortar-lo", "guarda-chuva", "cortá-l", "cortar-", "-se", "se", ""] {
            assert!(!is_enclitic(word, &is_word), "{word}");
        }
    }
}
