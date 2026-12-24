//! Sinhala written back in Latin letters, the way people spell it in a chat:
//! කොහොමද is kohomada, මම mama, යන්නෙ yanne. A port of `SinhalaRomanizer.kt`.
//!
//! Sinhala's block is not laid out like Devanagari's, so it has its own
//! table. Every inherent vowel is said; ව is w, as Sinhala chat writes it;
//! the prenasalised letters are ng, nd, nd and mb; long vowels are doubled
//! except e and o.

const ZWJ: char = '\u{200D}';

/// A Sinhala letter or sign, not the Lith digits or the kunddaliya, or the
/// joiner that makes the yansaya and rakaransaya inside a word.
pub fn is_sinhala(c: char) -> bool {
    matches!(c, '\u{0D81}'..='\u{0DE5}' | '\u{0DF0}'..='\u{0DF3}' | ZWJ)
}

/// Whole text: every Sinhala run becomes Latin, everything else passes
/// through.
pub fn romanize(text: &str) -> String {
    let mut out = String::with_capacity(text.len());
    let mut rest = text;
    while let Some(c) = rest.chars().next() {
        if is_sinhala(c) && c != ZWJ {
            let end = rest.find(|c| !is_sinhala(c)).unwrap_or(rest.len());
            out.push_str(&romanize_word(&rest[..end]));
            rest = &rest[end..];
        } else {
            out.push(c);
            rest = &rest[c.len_utf8()..];
        }
    }
    out
}

/// One Sinhala word, without spaces.
pub fn romanize_word(word: &str) -> String {
    let chars: Vec<char> = word.chars().collect();
    let mut out = String::with_capacity(word.len());
    // The consonant written last whose vowel is still to come.
    let mut pending: Option<&'static str> = None;
    let flush = |out: &mut String, pending: &mut Option<&'static str>, vowel: &str| {
        if let Some(held) = pending.take() {
            out.push_str(held);
            out.push_str(vowel);
        }
    };
    for (i, &c) in chars.iter().enumerate() {
        if let Some(latin) = consonant(c) {
            flush(&mut out, &mut pending, "a");
            pending = Some(latin);
        } else if let Some(latin) = vowel(c) {
            flush(&mut out, &mut pending, "a");
            out.push_str(latin);
        } else if let Some(latin) = sign(c) {
            flush(&mut out, &mut pending, latin);
        } else {
            match c {
                // Al-lakuna: the consonant closes its syllable. A doubled one
                // is the second one's first letter: yanne, akka.
                '\u{0DCA}' => {
                    let next = chars.get(i + 1).filter(|n| **n != ZWJ).or_else(|| chars.get(i + 2));
                    if let Some(held) = pending.take() {
                        let doubled = next.and_then(|n| consonant(*n)) == Some(held);
                        out.push_str(if doubled { &held[..1] } else { held });
                    }
                }
                // Anusvara and visarga.
                '\u{0D82}' | '\u{0D83}' => {
                    flush(&mut out, &mut pending, "a");
                    out.push(if c == '\u{0D82}' { 'n' } else { 'h' });
                }
                _ => {}
            }
        }
    }
    flush(&mut out, &mut pending, "a");
    out
}

fn consonant(c: char) -> Option<&'static str> {
    Some(match c {
        'ක' => "k",
        'ඛ' => "kh",
        'ග' => "g",
        'ඝ' => "gh",
        'ඞ' => "n",
        'ඟ' => "ng",
        'ච' => "ch",
        'ඡ' => "chh",
        'ජ' => "j",
        'ඣ' => "jh",
        'ඤ' => "ny",
        'ඥ' => "gn",
        'ඦ' => "nj",
        'ට' => "t",
        'ඨ' => "th",
        'ඩ' => "d",
        'ඪ' => "dh",
        'ණ' => "n",
        'ඬ' => "nd",
        'ත' => "th",
        'ථ' => "th",
        'ද' => "d",
        'ධ' => "dh",
        'න' => "n",
        'ඳ' => "nd",
        'ප' => "p",
        'ඵ' => "ph",
        'බ' => "b",
        'භ' => "bh",
        'ම' => "m",
        'ඹ' => "mb",
        'ය' => "y",
        'ර' => "r",
        'ල' => "l",
        'ව' => "w",
        'ශ' => "sh",
        'ෂ' => "sh",
        'ස' => "s",
        'හ' => "h",
        'ළ' => "l",
        'ෆ' => "f",
        _ => return None,
    })
}

fn vowel(c: char) -> Option<&'static str> {
    Some(match c {
        'අ' => "a",
        'ආ' => "aa",
        'ඇ' => "ae",
        'ඈ' => "ae",
        'ඉ' => "i",
        'ඊ' => "ee",
        'උ' => "u",
        'ඌ' => "oo",
        'ඍ' => "ru",
        'ඎ' => "ru",
        'ඏ' => "lu",
        'ඐ' => "lu",
        'එ' => "e",
        'ඒ' => "e",
        'ඓ' => "ai",
        'ඔ' => "o",
        'ඕ' => "o",
        'ඖ' => "au",
        _ => return None,
    })
}

fn sign(c: char) -> Option<&'static str> {
    Some(match c {
        '\u{DCF}' => "aa",
        '\u{DD0}' => "ae",
        '\u{DD1}' => "ae",
        '\u{DD2}' => "i",
        '\u{DD3}' => "ee",
        '\u{DD4}' => "u",
        '\u{DD6}' => "oo",
        '\u{DD8}' => "ru",
        '\u{DD9}' => "e",
        '\u{DDA}' => "e",
        '\u{DDB}' => "ai",
        '\u{DDC}' => "o",
        '\u{DDD}' => "o",
        '\u{DDE}' => "au",
        '\u{DDF}' => "lu",
        '\u{DF2}' => "ru",
        '\u{DF3}' => "lu",
        _ => return None,
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn inherent_vowels_are_kept_and_a_doubled_consonant_doubled_once() {
        assert_eq!("kohomada", romanize("කොහොමද"));
        assert_eq!("mama yanne, akkaa.", romanize("මම යන්නෙ, අක්කා."));
        assert_eq!("shree", romanize("ශ්\u{200D}රී"));
        assert_eq!("2024 \u{200D}ok", romanize("2024 \u{200D}ok"));
        assert_eq!("", romanize("\u{0DCA}\u{0DCF}"));
    }
}
