//! Extended Wylie in, Tibetan out (`bkra shis` is བཀྲ་ཤིས), written from the
//! published EWTS scheme: the Kotlin `WylieTibetan`. A space is a tsheg and
//! `/` a shad, so plain Wylie transliterates whole. Which letters of a
//! syllable stack follows the rules a reader uses: the prefix, the
//! superscripts and the subscripts Tibetan allows. `.` keeps two letters apart
//! (`g.yag`) and `+` stacks them regardless (`pad+ma`).

/// What the space bar writes: the mark between syllables.
pub const TSHEG: char = '\u{f0b}';
const SHAD: char = '\u{f0d}';
const DOUBLE_SHAD: char = '\u{f0e}';
/// The letter a, which carries a vowel nothing else does.
const CARRIER: char = '\u{f68}';

/// Each consonant's full form.
const CONSONANTS: [(&str, char); 36] = [
    ("k", '\u{f40}'), ("kh", '\u{f41}'), ("g", '\u{f42}'), ("ng", '\u{f44}'), ("c", '\u{f45}'), ("ch", '\u{f46}'),
    ("j", '\u{f47}'), ("ny", '\u{f49}'), ("t", '\u{f4f}'), ("th", '\u{f50}'), ("d", '\u{f51}'), ("n", '\u{f53}'),
    ("p", '\u{f54}'), ("ph", '\u{f55}'), ("b", '\u{f56}'), ("m", '\u{f58}'), ("ts", '\u{f59}'), ("tsh", '\u{f5a}'),
    ("dz", '\u{f5b}'), ("w", '\u{f5d}'), ("zh", '\u{f5e}'), ("z", '\u{f5f}'), ("'", '\u{f60}'), ("y", '\u{f61}'),
    ("r", '\u{f62}'), ("l", '\u{f63}'), ("sh", '\u{f64}'), ("s", '\u{f66}'), ("h", '\u{f67}'), ("T", '\u{f4a}'),
    ("Th", '\u{f4b}'), ("D", '\u{f4c}'), ("N", '\u{f4e}'), ("Sh", '\u{f65}'), ("f", '\u{f55}'), ("v", '\u{f56}'),
];
const VOWELS: [(&str, &str); 12] = [
    ("a", ""), ("i", "\u{f72}"), ("u", "\u{f74}"), ("e", "\u{f7a}"), ("o", "\u{f7c}"), ("ai", "\u{f7b}"),
    ("au", "\u{f7d}"), ("A", "\u{f71}"), ("I", "\u{f71}\u{f72}"), ("U", "\u{f71}\u{f74}"), ("-i", "\u{f80}"),
    ("-I", "\u{f71}\u{f80}"),
];
const SIGNS: [(&str, &str); 3] = [("M", "\u{f7e}"), ("~M", "\u{f83}"), ("H", "\u{f7f}")];

/// Its form under another letter: 0x50 on, but for these.
fn subjoined(letter: &str, full: char) -> char {
    match letter {
        "w" => '\u{fad}',
        "y" => '\u{fb1}',
        "r" => '\u{fb2}',
        "l" => '\u{fb3}',
        "'" => '\u{fb0}',
        _ => char::from_u32(full as u32 + 0x50).unwrap_or(full),
    }
}

fn is_prefix(letter: &str) -> bool {
    matches!(letter, "g" | "d" | "b" | "m" | "'")
}

fn over_ok(over: &str, under: &str) -> bool {
    match over {
        "r" => matches!(under, "k" | "g" | "ng" | "j" | "ny" | "t" | "d" | "n" | "b" | "m" | "ts" | "dz"),
        "l" => matches!(under, "k" | "g" | "ng" | "c" | "j" | "t" | "d" | "p" | "b" | "h"),
        "s" => matches!(under, "k" | "g" | "ng" | "ny" | "t" | "d" | "n" | "p" | "b" | "m" | "ts"),
        _ => false,
    }
}

fn under_ok(above: &str, under: &str) -> bool {
    match under {
        "y" => matches!(above, "k" | "kh" | "g" | "p" | "ph" | "b" | "m" | "h"),
        "r" => matches!(above, "k" | "kh" | "g" | "t" | "th" | "d" | "n" | "p" | "ph" | "b" | "m" | "sh" | "s" | "h" | "dz"),
        "l" => matches!(above, "k" | "g" | "b" | "z" | "r" | "s"),
        "w" => {
            matches!(above, "k" | "kh" | "g" | "ny" | "d" | "ts" | "tsh" | "zh" | "z" | "r" | "l" | "sh" | "s" | "h" | "c" | "t" | "n" | "ph")
        }
        _ => false,
    }
}

/// A Tibetan letter or sign, which is what a word has to hold to be worth
/// remembering.
pub fn is_tibetan(c: char) -> bool {
    ('\u{f00}'..='\u{fff}').contains(&c)
}

/// Whether `c`, no letter, goes into the syllable being typed.
pub fn buffers_char(c: char) -> bool {
    matches!(c, '+' | '.' | '~' | '-')
}

fn in_syllable(c: char) -> bool {
    c.is_ascii_alphabetic() || c == '\'' || buffers_char(c)
}

/// Wylie, one syllable or free text, in Tibetan. Anything else stays.
pub fn transliterate(input: &str) -> String {
    let mut out = String::with_capacity(input.len() * 3);
    let mut rest = input;
    while let Some(c) = rest.chars().next() {
        let mut taken = c.len_utf8();
        match c {
            // After a shad a space is a space.
            ' ' => out.push(if out.ends_with([SHAD, DOUBLE_SHAD]) { ' ' } else { TSHEG }),
            '/' if rest.starts_with("//") => {
                out.push(DOUBLE_SHAD);
                taken = 2;
            }
            '/' => out.push(SHAD),
            '0'..='9' => out.extend(char::from_u32(0x0f20 + c as u32 - '0' as u32)),
            _ if in_syllable(c) => {
                taken = rest.find(|c| !in_syllable(c)).unwrap_or(rest.len());
                syllable(&rest[..taken], &mut out);
            }
            _ => out.push(c),
        }
        rest = &rest[taken..];
    }
    out
}

/// A consonant of the stack being read, and whether a `+` ties it to the one
/// before.
struct Letter {
    key: &'static str,
    full: char,
    tied: bool,
}

impl Letter {
    fn subjoined(&self) -> char {
        subjoined(self.key, self.full)
    }
}

fn longest<T: Copy>(table: &[(&'static str, T)], text: &str) -> Option<(&'static str, T)> {
    table.iter().filter(|row| text.starts_with(row.0)).max_by_key(|row| row.0.len()).copied()
}

/// One run of letters between spaces: stacks, each ended by its vowel, and
/// the letters after the last.
fn syllable(text: &str, out: &mut String) {
    let mut run: Vec<Letter> = Vec::new();
    let (mut tied, mut saw_vowel) = (false, false);
    let mut rest = text;
    while let Some(c) = rest.chars().next() {
        let taken;
        if c == '+' {
            tied = true;
            taken = 1;
        } else if c == '.' {
            // What stands before the dot stands alone.
            out.extend(run.drain(..).map(|letter| letter.full));
            taken = 1;
        } else if let Some((key, sign)) = longest(&SIGNS, rest) {
            stack(&mut run, None, saw_vowel, out);
            out.push_str(sign);
            taken = key.len();
        } else if let Some((key, vowel)) = longest(&VOWELS, rest) {
            stack(&mut run, Some(vowel), saw_vowel, out);
            saw_vowel = true;
            taken = key.len();
        } else if let Some((key, full)) = longest(&CONSONANTS, rest) {
            run.push(Letter { key, full, tied: std::mem::take(&mut tied) });
            taken = key.len();
        } else {
            stack(&mut run, None, saw_vowel, out);
            out.push(c);
            taken = c.len_utf8();
        }
        rest = &rest[taken..];
    }
    stack(&mut run, None, saw_vowel, out);
}

/// Writes `run`, the consonants before `vowel`, or those after the
/// syllable's vowel, and empties it.
fn stack(run: &mut Vec<Letter>, vowel: Option<&str>, after_vowel: bool, out: &mut String) {
    let run = std::mem::take(run);
    if run.is_empty() {
        if let Some(vowel) = vowel {
            out.push(CARRIER);
            out.push_str(vowel);
        }
        return;
    }
    if vowel.is_none() && after_vowel {
        // Suffixes each stand alone, unless the writer said otherwise.
        out.extend(run.iter().map(|letter| if letter.tied { letter.subjoined() } else { letter.full }));
        return;
    }
    let start = stack_start(&run);
    out.extend(run.iter().enumerate().map(|(i, letter)| if i > start { letter.subjoined() } else { letter.full }));
    out.push_str(vowel.unwrap_or_default());
}

/// Where the stack starts in `run`: past a prefix, and past nothing when the
/// letters can only be one stack.
fn stack_start(run: &[Letter]) -> usize {
    if run.iter().skip(1).all(|letter| letter.tied) {
        return 0;
    }
    let mut top = run.len() - 1;
    // A subscript the letter above can take, then a superscript over what is
    // left.
    if top >= 1 && under_ok(run[top - 1].key, run[top].key) {
        top -= 1;
    }
    if top >= 1 && over_ok(run[top - 1].key, run[top].key) {
        top -= 1;
    }
    // What comes before that is a prefix if it can be one. Letters no rule
    // accounts for, while the syllable is still being typed, stack from the
    // last that fits.
    if top == 1 && is_prefix(run[0].key) {
        return 1;
    }
    top
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn wylie_matches_pyewts() {
        for (wylie, tibetan) in [
            ("bod skad", "བོད་སྐད"), ("bkra shis bde legs", "བཀྲ་ཤིས་བདེ་ལེགས"), ("rgyal po", "རྒྱལ་པོ"),
            ("'phags pa", "འཕགས་པ"), ("bsgrubs", "བསྒྲུབས"), ("g.yag", "གཡག"), ("gya", "གྱ"), ("oM", "ཨོཾ"), ("hU~M", "ཧཱུྃ"),
            ("pad+ma", "པདྨ"), ("rdo rje/", "རྡོ་རྗེ།"), ("e'o", "ཨེའོ"), ("ka'i", "ཀའི"), ("Ta", "ཊ"), ("kaH", "ཀཿ"),
            ("dbyangs", "དབྱངས"), ("brgyad", "བརྒྱད"), ("01", "༠༡"), ("bod/ /skad", "བོད། །སྐད"),
        ] {
            assert_eq!(tibetan, transliterate(wylie), "{wylie}");
        }
    }

    /// Whatever is typed, nothing panics.
    #[test]
    fn any_run_of_keys_reads() {
        let keys: Vec<char> = (' '..='~').chain(['é', 'ཀ', '😀']).collect();
        for &a in &keys {
            for &b in &keys {
                for c in ['r', 'a', '+', '~', 'M'] {
                    transliterate(&String::from_iter([a, b, c, a]));
                }
            }
        }
        assert_eq!("é", transliterate("é"));
        assert!(is_tibetan(TSHEG) && !is_tibetan('a') && buffers_char('+') && !buffers_char(','));
    }
}
