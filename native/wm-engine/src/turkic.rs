//! The casing of the languages that write a dotted and a dotless i as two
//! letters: Turkish, Azerbaijani, Crimean Tatar and Gagauz. There `i` has the
//! capital `İ` and `ı` the capital `I`, where every other Latin alphabet
//! pairs `i` with `I`. The Kotlin `TurkicCase` (core/prediction).
//!
//! Folded the common way, `İyi` becomes `i` and a combining dot and matches
//! no word in any list, and a suggestion for a word in `i` comes back with
//! the dotless capital (`Iyi`, `Ile`).

/// Whether `language` (`tr`, `tr_TR`, `az-Latn`) cases its letters this way.
pub fn applies(language: &str) -> bool {
    let base = language.split(['-', '_']).next().unwrap_or("");
    ["tr", "az", "crh", "gag"].iter().any(|l| base.eq_ignore_ascii_case(l))
}

/// `text` in small letters: `İ` is `i`, `I` is `ı`.
pub fn lower(text: &str) -> String {
    let mut out = String::with_capacity(text.len());
    let mut chars = text.chars().peekable();
    while let Some(c) = chars.next() {
        match c {
            // The capital written as two characters is the one letter.
            'I' if chars.peek() == Some(&'\u{307}') => {
                chars.next();
                out.push('i');
            }
            'I' => out.push('\u{131}'),
            '\u{130}' => out.push('i'),
            c => out.push(c),
        }
    }
    out.to_lowercase()
}

/// `text` in capitals: `i` is `İ`, `ı` is `I`.
pub fn upper(text: &str) -> String {
    text.replace('i', "\u{130}").to_uppercase()
}

/// `c`'s capital: `İ` for `i`, `I` for `ı`, the usual one otherwise.
pub fn upper_char(c: char) -> char {
    match c {
        'i' => '\u{130}',
        '\u{131}' => 'I',
        c => c.to_uppercase().next().unwrap_or(c),
    }
}

/// `word` with its first letter as a capital.
pub fn capitalized(word: &str) -> String {
    let mut chars = word.chars();
    match chars.next() {
        Some(c @ ('i' | '\u{131}')) => format!("{}{}", upper_char(c), chars.as_str()),
        Some(c) => c.to_uppercase().chain(chars).collect(),
        None => String::new(),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn the_languages() {
        for l in ["tr", "tr_TR", "az-Latn", "TR", "crh", "gag"] {
            assert!(applies(l), "{l}");
        }
        for l in ["", "en", "trv", "de_AT"] {
            assert!(!applies(l), "{l}");
        }
    }

    #[test]
    fn two_letters_two_capitals() {
        assert_eq!(("iyi", "ılık"), (lower("İyi").as_str(), lower("ILIK").as_str()));
        assert_eq!("istanbul", lower("I\u{307}STANBUL"));
        assert_eq!(("İYİ", "ILIK"), (upper("iyi").as_str(), upper("ılık").as_str()));
        assert_eq!(("İyi", "Ilık"), (capitalized("iyi").as_str(), capitalized("ılık").as_str()));
        assert_eq!(("Şehir", ""), (capitalized("şehir").as_str(), capitalized("").as_str()));
        assert_eq!("I", upper_char('ı').to_string());
    }
}
