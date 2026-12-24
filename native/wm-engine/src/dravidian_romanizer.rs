//! Tamil, Telugu, Kannada and Malayalam written back in Latin letters, the
//! way people spell them in a chat: காதல் is kaadhal, ఎక్కడ ekkada, ഞാൻ
//! njaan. A port of `DravidianRomanizer.kt`.
//!
//! Not the Hindi romanizer over the same letters: Hindi leaves the inherent
//! vowel unsaid at the end of a word and between voiced syllables, and
//! Dravidian speech says it. The four blocks are laid out like Devanagari,
//! so each letter is read by its place in the block. What differs by script
//! is small: Tamil writes no voiced stops and is read by where the stop
//! stands, Malayalam closes a word on a spoken u and has its chillus and its
//! റ്റ, and Tamil's ற்ற is a tr.
//!
//! Long vowels are doubled (aa, ee, oo) but e and o single, the plain
//! dentals are th and dh, and ழ is zh.

use crate::indic_script::IndicScript;

/// Whether `script` is one of the four this reads.
pub fn reads(script: IndicScript) -> bool {
    matches!(script, IndicScript::Tamil | IndicScript::Telugu | IndicScript::Kannada | IndicScript::Malayalam)
}

/// One word of `script`, without spaces, in Latin letters.
pub fn romanize_word(script: IndicScript, word: &str) -> String {
    let syllables = parse(script, word);
    let mut out = String::with_capacity(word.len());
    for (i, s) in syllables.iter().enumerate() {
        if s.consonant.is_some() {
            out.push_str(consonant(script, &syllables, i));
        }
        if !s.killed {
            out.push_str(s.vowel.unwrap_or("a"));
        }
        if s.nasal {
            // Said as the nasal of the consonant after it, and as m closing
            // the word (മലയാളം is "malayaalam").
            let next = syllables.get(i + 1);
            let labial = |s: &Syllable| s.consonant.is_some_and(|p| (0x092A..=0x092E).contains(&p));
            out.push(if next.is_none_or(labial) { 'm' } else { 'n' });
        }
        if s.visarga {
            out.push('h');
        }
    }
    // Malayalam's closing virama is a spoken u: ആണ് is "aanu".
    if script == IndicScript::Malayalam && syllables.last().is_some_and(|s| s.killed && s.explicit_virama) {
        out.push('u');
    }
    out
}

/// Whole text: every run of `script`'s letters becomes Latin, everything else
/// passes through.
pub fn romanize(script: IndicScript, text: &str) -> String {
    let mut out = String::with_capacity(text.len());
    let mut rest = text;
    while let Some(c) = rest.chars().next() {
        if script.is_native(c) {
            let end = rest.find(|c| !script.is_native(c)).unwrap_or(rest.len());
            out.push_str(&romanize_word(script, &rest[..end]));
            rest = &rest[end..];
        } else {
            out.push(c);
            rest = &rest[c.len_utf8()..];
        }
    }
    out
}

/// One written syllable: a consonant (its Devanagari place, or none for an
/// independent vowel), the vowel said after it (none for the inherent one),
/// or no vowel at all when `killed`.
#[derive(Default)]
struct Syllable {
    consonant: Option<u32>,
    vowel: Option<&'static str>,
    killed: bool,
    /// Killed by a written virama, not by a chillu.
    explicit_virama: bool,
    nasal: bool,
    visarga: bool,
}

const NGA: u32 = 0x0919;
const NYA: u32 = 0x091E;
const RRA: u32 = 0x0931;
const TA: u32 = 0x0924;
const DA: u32 = 0x0926;

fn parse(script: IndicScript, word: &str) -> Vec<Syllable> {
    let shift = match script {
        IndicScript::Tamil => 0x280,
        IndicScript::Telugu => 0x300,
        IndicScript::Kannada => 0x380,
        IndicScript::Malayalam => 0x400,
        _ => return Vec::new(),
    };
    let mut out: Vec<Syllable> = Vec::with_capacity(word.len());
    for ch in word.chars() {
        if let Some(place) = chillu(ch) {
            out.push(Syllable { consonant: Some(place), killed: true, ..Syllable::default() });
            continue;
        }
        if !script.in_block(ch) {
            continue;
        }
        let code = ch as u32 - shift;
        if plain(code).is_some() {
            out.push(Syllable { consonant: Some(code), ..Syllable::default() });
        } else if let Some(vowel) = vowel(code) {
            out.push(Syllable { vowel: Some(vowel), ..Syllable::default() });
        } else if let Some(last) = out.last_mut() {
            // A sign with nothing in front of it is a stray mark.
            match code {
                0x094D => {
                    last.killed = true;
                    last.explicit_virama = true;
                }
                0x0901 | 0x0902 => last.nasal = true,
                0x0903 => last.visarga = true,
                _ => {
                    if let Some(vowel) = sign(code) {
                        last.vowel = Some(vowel);
                    }
                }
            }
        }
    }
    out
}

fn consonant(script: IndicScript, syllables: &[Syllable], i: usize) -> &'static str {
    let s = &syllables[i];
    let prev = i.checked_sub(1).map(|p| &syllables[p]);
    let next = syllables.get(i + 1);
    let Some(place) = s.consonant else { return "" };
    let geminate_first = s.killed && next.is_some_and(|n| n.consonant == Some(place));
    if geminate_first {
        // The first of a doubled pair is the second's first letter (kk, cch,
        // tth), or nothing where the pair is written as one (ങ്ങ is ng, ഞ്ഞ
        // nj). Tamil's ற்ற and Malayalam's റ്റ open on a t.
        return match place {
            RRA => "t",
            NGA | NYA => "",
            _ => plain(place).map_or("", |p| &p[..1]),
        };
    }
    // ங்க is ng and ஞ்ச nj: the nasal before another consonant is an n, and
    // the stop after it says the rest.
    if (place == NGA || place == NYA) && s.killed && next.is_some_and(|n| n.consonant.is_some()) {
        return "n";
    }
    letter(script, place, prev)
}

/// The letters for the consonant at Devanagari place `place`, with `prev` the
/// syllable in front of it, for Tamil's stops and the r clusters.
fn letter(script: IndicScript, place: u32, prev: Option<&Syllable>) -> &'static str {
    let killed = prev.filter(|p| p.killed).and_then(|p| p.consonant);
    let closed = prev.is_some_and(|p| p.killed);
    let after_same = killed == Some(place);
    let malayalam = script == IndicScript::Malayalam;
    if place == RRA {
        // ன்ற in Tamil is ndr; ന്റ in Malayalam is nt.
        return match killed {
            Some(RRA) => if malayalam { "t" } else { "r" },
            Some(0x0928 | 0x0929) => if malayalam { "t" } else { "dr" },
            _ => "r",
        };
    }
    if script == IndicScript::Tamil {
        if let Some(forms) = tamil_stop(place) {
            return match prev {
                None => forms[0],
                Some(_) if after_same => forms[3],
                Some(_) if matches!(killed, Some(NGA | NYA | 0x0923 | 0x0928 | 0x0929 | 0x092E)) => forms[1],
                Some(_) if closed => forms[3],
                Some(_) => forms[2],
            };
        }
    }
    // A doubled plain dental is tt or dd, not tth: ಹೇಗಿದ್ದೀರಾ is "hegiddeeraa".
    match place {
        TA if after_same => "t",
        DA if after_same => "d",
        _ => plain(place).unwrap_or(""),
    }
}

/// Tamil's stops, which its script writes one way whatever is said: at the
/// start of a word; after a nasal; between vowels; doubled or after another
/// consonant.
fn tamil_stop(place: u32) -> Option<[&'static str; 4]> {
    Some(match place {
        0x0915 => ["k", "g", "g", "k"],
        0x091A => ["s", "j", "s", "ch"],
        0x091F => ["t", "d", "d", "t"],
        TA => ["th", "dh", "dh", "th"],
        0x092A => ["p", "b", "b", "p"],
        _ => return None,
    })
}

fn plain(place: u32) -> Option<&'static str> {
    Some(match place {
        0x0915 => "k",
        0x0916 => "kh",
        0x0917 => "g",
        0x0918 => "gh",
        NGA => "ng",
        0x091A => "ch",
        0x091B => "chh",
        0x091C => "j",
        0x091D => "jh",
        NYA => "nj",
        0x091F => "t",
        0x0920 => "th",
        0x0921 => "d",
        0x0922 => "dh",
        0x0923 => "n",
        TA | 0x0925 => "th",
        DA | 0x0927 => "dh",
        0x0928 | 0x0929 => "n",
        0x092A => "p",
        0x092B => "ph",
        0x092C => "b",
        0x092D => "bh",
        0x092E => "m",
        0x092F => "y",
        0x0930 | RRA => "r",
        0x0932 | 0x0933 => "l",
        0x0934 => "zh",
        0x0935 => "v",
        0x0936 | 0x0937 => "sh",
        0x0938 => "s",
        0x0939 => "h",
        _ => return None,
    })
}

fn vowel(code: u32) -> Option<&'static str> {
    Some(match code {
        0x0905 => "a",
        0x0906 => "aa",
        0x0907 => "i",
        0x0908 => "ee",
        0x0909 => "u",
        0x090A => "oo",
        0x090B => "ru",
        0x0960 => "roo",
        0x090C => "lu",
        0x090E | 0x090F => "e",
        0x0910 => "ai",
        0x0912 | 0x0913 => "o",
        0x0914 => "au",
        _ => return None,
    })
}

fn sign(code: u32) -> Option<&'static str> {
    Some(match code {
        0x093E => "aa",
        0x093F => "i",
        0x0940 => "ee",
        0x0941 => "u",
        0x0942 => "oo",
        0x0943 => "ru",
        0x0944 => "roo",
        0x0946 | 0x0947 => "e",
        0x0948 => "ai",
        0x094A | 0x094B => "o",
        // The second is Malayalam's au length mark, written alone after the
        // consonant.
        0x094C | 0x0957 => "au",
        _ => return None,
    })
}

/// Malayalam's chillus: a consonant that closes a syllable, written as one
/// letter.
fn chillu(ch: char) -> Option<u32> {
    Some(match ch {
        '\u{0D7A}' => 0x0923,
        '\u{0D7B}' => 0x0928,
        '\u{0D7C}' => 0x0930,
        '\u{0D7D}' => 0x0932,
        '\u{0D7E}' => 0x0933,
        '\u{0D7F}' => 0x0915,
        _ => return None,
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn tamil_stops_are_read_by_where_they_stand() {
        let tamil = |t| romanize(IndicScript::Tamil, t);
        assert_eq!("naan unnai kaadhalikkiren", tamil("நான் உன்னை காதலிக்கிறேன்"));
        assert_eq!("thamizh", tamil("தமிழ்"));
        assert_eq!("pacchai sangam vandhu", tamil("பச்சை சங்கம் வந்து"));
        assert_eq!("kaatru ondru", tamil("காற்று ஒன்று"));
    }

    #[test]
    fn telugu_and_kannada_say_the_vowel_at_the_end_of_the_word() {
        assert_eq!("nuvvu ekkada unnaavu", romanize(IndicScript::Telugu, "నువ్వు ఎక్కడ ఉన్నావు"));
        assert_eq!("kannada", romanize(IndicScript::Kannada, "ಕನ್ನಡ"));
        assert_eq!("hegiddeeraa", romanize(IndicScript::Kannada, "ಹೇಗಿದ್ದೀರಾ"));
    }

    #[test]
    fn malayalam_chillus_its_closing_u_and_its_rra() {
        let malayalam = |t| romanize(IndicScript::Malayalam, t);
        assert_eq!("njaan", malayalam("ഞാൻ"));
        assert_eq!("malayaalam nalla bhaashayaanu", malayalam("മലയാളം നല്ല ഭാഷയാണ്"));
        assert_eq!("ente ningal otta", malayalam("എന്റെ നിങ്ങൾ ഒറ്റ"));
    }

    #[test]
    fn what_is_not_the_script_passes_through() {
        assert_eq!("2024, नमस्ते", romanize(IndicScript::Tamil, "2024, नमस्ते"));
        assert_eq!("", romanize_word(IndicScript::Tamil, "\u{0BCD}\u{0BBE}"), "stray marks");
        assert_eq!("", romanize_word(IndicScript::Devanagari, "नमस्ते"));
        assert!(reads(IndicScript::Telugu) && !reads(IndicScript::Bengali));
    }
}
