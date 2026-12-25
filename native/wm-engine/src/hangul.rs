//! Korean: jamo typed one key at a time, joined into syllable blocks (한, 글).
//! The Kotlin `HangulComposer`, `MoakeyComposer` and `HanjaConversion`, and
//! completion on jamo, which finishes a word from a syllable half typed.
//!
//! The buffer holds the jamo as typed and [`compose`] reads all of it on every
//! key, so nothing is ever decomposed: [`backspace`] takes one key off the
//! buffer and the block shrinks by that jamo.
//!
//! A syllable is `0xAC00 + (L*21 + V)*28 + T`, L an initial consonant (19), V
//! a medial vowel (21), T a final consonant (28, 0 = none). Two kinds of jamo
//! arrive here, and they mean different things:
//!
//! - Compatibility jamo (U+3131..), what a two-set keyboard (두벌식) types.
//!   One key is ㄱ whether it starts a syllable or ends one, so its place
//!   decides: a consonant after a vowel is a final, and a final followed by a
//!   vowel moves into the next syllable (간+ㅏ is 가나, 갉+ㅣ is 갈기).
//! - Conjoining jamo (U+1100..), what a three-set keyboard (세벌식) types. The
//!   key itself says whether it is an initial or a final, so nothing is
//!   guessed. Such a layout has no tense initials, so an initial typed twice
//!   doubles.
//!
//! A lone jamo comes out as a compatibility letter either way. Obsolete jamo
//! (ㆍ ㅿ ㆁ ㆆ ㅸ and the rest) have no precomposed syllables, so a syllable
//! with one comes out as conjoining jamo, which a font draws as one block.

use crate::cjk::dict::ConversionDictionary;
use crate::cjk::han::is_han;
use crate::completer;
use crate::fuzzy::Walker;

const CHOSEONG: [char; 19] =
    ['ㄱ', 'ㄲ', 'ㄴ', 'ㄷ', 'ㄸ', 'ㄹ', 'ㅁ', 'ㅂ', 'ㅃ', 'ㅅ', 'ㅆ', 'ㅇ', 'ㅈ', 'ㅉ', 'ㅊ', 'ㅋ', 'ㅌ', 'ㅍ', 'ㅎ'];
const JUNGSEONG: [char; 21] = [
    'ㅏ', 'ㅐ', 'ㅑ', 'ㅒ', 'ㅓ', 'ㅔ', 'ㅕ', 'ㅖ', 'ㅗ', 'ㅘ', 'ㅙ', 'ㅚ', 'ㅛ', 'ㅜ', 'ㅝ', 'ㅞ', 'ㅟ', 'ㅠ', 'ㅡ', 'ㅢ', 'ㅣ',
];
/// The finals from index 1; 0 is no final.
const JONGSEONG: [char; 27] = [
    'ㄱ', 'ㄲ', 'ㄳ', 'ㄴ', 'ㄵ', 'ㄶ', 'ㄷ', 'ㄹ', 'ㄺ', 'ㄻ', 'ㄼ', 'ㄽ', 'ㄾ', 'ㄿ', 'ㅀ', 'ㅁ', 'ㅂ', 'ㅄ', 'ㅅ', 'ㅆ', 'ㅇ', 'ㅈ',
    'ㅊ', 'ㅋ', 'ㅌ', 'ㅍ', 'ㅎ',
];

const COMPOUND_MEDIAL: [(char, char, char); 7] = [
    ('ㅗ', 'ㅏ', 'ㅘ'), ('ㅗ', 'ㅐ', 'ㅙ'), ('ㅗ', 'ㅣ', 'ㅚ'), ('ㅜ', 'ㅓ', 'ㅝ'), ('ㅜ', 'ㅔ', 'ㅞ'), ('ㅜ', 'ㅣ', 'ㅟ'),
    ('ㅡ', 'ㅣ', 'ㅢ'),
];
/// Two finals and the one they make, which splits back the same way.
const COMPOUND_FINAL: [(char, char, char); 11] = [
    ('ㄱ', 'ㅅ', 'ㄳ'), ('ㄴ', 'ㅈ', 'ㄵ'), ('ㄴ', 'ㅎ', 'ㄶ'), ('ㄹ', 'ㄱ', 'ㄺ'), ('ㄹ', 'ㅁ', 'ㄻ'), ('ㄹ', 'ㅂ', 'ㄼ'),
    ('ㄹ', 'ㅅ', 'ㄽ'), ('ㄹ', 'ㅌ', 'ㄾ'), ('ㄹ', 'ㅍ', 'ㄿ'), ('ㄹ', 'ㅎ', 'ㅀ'), ('ㅂ', 'ㅅ', 'ㅄ'),
];
/// The tense initial a plain one typed twice becomes, on a three-set layout.
const DOUBLED_INITIAL: [(char, char); 5] = [('ㄱ', 'ㄲ'), ('ㄷ', 'ㄸ'), ('ㅂ', 'ㅃ'), ('ㅅ', 'ㅆ'), ('ㅈ', 'ㅉ')];

const SYLLABLE_FIRST: u32 = 0xac00;
const SYLLABLE_LAST: u32 = 0xd7a3;
const CHOSEONG_FIRST: u32 = 0x1100;
const CHOSEONG_LAST: u32 = 0x1112;
const JUNGSEONG_FIRST: u32 = 0x1161;
const JUNGSEONG_LAST: u32 = 0x1175;
const JONGSEONG_FIRST: u32 = 0x11a8;
const JONGSEONG_LAST: u32 = 0x11c2;
const CHOSEONG_FILLER: u32 = 0x115f;
const JUNGSEONG_FILLER: u32 = 0x1160;
const ARAEA: u32 = 0x119e;
const DOT: char = 'ㆍ';

/// The obsolete compatibility letters, each with its conjoining initial,
/// medial and final; 0 where it has none.
#[rustfmt::skip]
const OLD_COMPAT: [(char, u32, u32, u32); 42] = [
    ('ㅥ', 0x1114, 0, 0x11ff),
    ('ㅦ', 0x1115, 0, 0x11c6),
    ('ㅧ', 0x115b, 0, 0x11c7),
    ('ㅨ', 0, 0, 0x11c8),
    ('ㅩ', 0, 0, 0x11cc),
    ('ㅪ', 0xa966, 0, 0x11ce),
    ('ㅫ', 0, 0, 0x11d3),
    ('ㅬ', 0, 0, 0x11d7),
    ('ㅭ', 0, 0, 0x11d9),
    ('ㅮ', 0x111c, 0, 0x11dc),
    ('ㅯ', 0xa971, 0, 0x11dd),
    ('ㅰ', 0, 0, 0x11df),
    ('ㅱ', 0x111d, 0, 0x11e2),
    ('ㅲ', 0x111e, 0, 0),
    ('ㅳ', 0x1120, 0, 0xd7e3),
    ('ㅴ', 0x1122, 0, 0),
    ('ㅵ', 0x1123, 0, 0xd7e7),
    ('ㅶ', 0x1127, 0, 0xd7e8),
    ('ㅷ', 0x1129, 0, 0),
    ('ㅸ', 0x112b, 0, 0x11e6),
    ('ㅹ', 0x112c, 0, 0),
    ('ㅺ', 0x112d, 0, 0x11e7),
    ('ㅻ', 0x112e, 0, 0),
    ('ㅼ', 0x112f, 0, 0x11e8),
    ('ㅽ', 0x1132, 0, 0x11ea),
    ('ㅾ', 0x1136, 0, 0xd7ef),
    ('ㅿ', 0x1140, 0, 0x11eb),
    ('ㆀ', 0x1147, 0, 0x11ee),
    ('ㆁ', 0x114c, 0, 0x11f0),
    ('ㆂ', 0, 0, 0x11f1),
    ('ㆃ', 0, 0, 0x11f2),
    ('ㆄ', 0x1157, 0, 0x11f4),
    ('ㆅ', 0x1158, 0, 0),
    ('ㆆ', 0x1159, 0, 0x11f9),
    ('ㆇ', 0, 0x1184, 0),
    ('ㆈ', 0, 0x1185, 0),
    ('ㆉ', 0, 0x1188, 0),
    ('ㆊ', 0, 0x1191, 0),
    ('ㆋ', 0, 0x1192, 0),
    ('ㆌ', 0, 0x1194, 0),
    ('ㆍ', 0, 0x119e, 0),
    ('ㆎ', 0, 0x11a1, 0),
];

fn l_index(c: char) -> Option<usize> {
    CHOSEONG.iter().position(|&x| x == c)
}

fn v_index(c: char) -> Option<usize> {
    JUNGSEONG.iter().position(|&x| x == c)
}

/// `c`'s place among the finals, from 1.
fn t_index(c: char) -> Option<usize> {
    JONGSEONG.iter().position(|&x| x == c).map(|i| i + 1)
}

fn compound(table: &[(char, char, char)], a: char, b: char) -> Option<char> {
    table.iter().find(|row| row.0 == a && row.1 == b).map(|row| row.2)
}

/// A compound final as (the final kept, the consonant that moves on).
fn split_final(c: char) -> Option<(char, char)> {
    COMPOUND_FINAL.iter().find(|row| row.2 == c).map(|row| (row.0, row.1))
}

fn syllable(l: usize, v: usize, t: usize) -> char {
    char::from_u32(SYLLABLE_FIRST + ((l * 21 + v) * 28 + t) as u32).unwrap_or('\u{fffd}')
}

/// A syllable block as its L, V and T.
fn parts(c: char) -> Option<(usize, usize, usize)> {
    let code = c as u32;
    if !(SYLLABLE_FIRST..=SYLLABLE_LAST).contains(&code) {
        return None;
    }
    let at = (code - SYLLABLE_FIRST) as usize;
    Some((at / (21 * 28), at / 28 % 21, at % 28))
}

fn is_old_initial(code: u32) -> bool {
    matches!(code, 0x1113..=0x115e | 0xa960..=0xa97c)
}

fn is_old_medial(code: u32) -> bool {
    matches!(code, 0x1176..=0x11a7 | 0xd7b0..=0xd7c6)
}

fn is_old_final(code: u32) -> bool {
    matches!(code, 0x11c3..=0x11ff | 0xd7cb..=0xd7fb)
}

fn is_old(c: char) -> bool {
    let code = c as u32;
    OLD_COMPAT.iter().any(|row| row.0 == c) || is_old_initial(code) || is_old_medial(code) || is_old_final(code)
}

/// What a compatibility jamo can be in conjoining form (initial, medial,
/// final); None when it is not one.
fn compat_forms(c: char) -> Option<(u32, u32, u32)> {
    if let Some(row) = OLD_COMPAT.iter().find(|row| row.0 == c) {
        return Some((row.1, row.2, row.3));
    }
    let (l, v, t) = (l_index(c), v_index(c), t_index(c));
    if l.is_none() && v.is_none() && t.is_none() {
        return None;
    }
    let form = |first: u32, index: Option<usize>| index.map_or(0, |i| first + i as u32);
    Some((form(CHOSEONG_FIRST, l), form(JUNGSEONG_FIRST, v), form(JONGSEONG_FIRST - 1, t)))
}

/// The compatibility letter a lone conjoining jamo shows as, or itself.
fn lone(code: u32) -> Option<char> {
    let at = |first: u32| (code - first) as usize;
    match code {
        CHOSEONG_FIRST..=CHOSEONG_LAST => Some(CHOSEONG[at(CHOSEONG_FIRST)]),
        JUNGSEONG_FIRST..=JUNGSEONG_LAST => Some(JUNGSEONG[at(JUNGSEONG_FIRST)]),
        JONGSEONG_FIRST..=JONGSEONG_LAST => Some(JONGSEONG[at(JONGSEONG_FIRST)]),
        _ => OLD_COMPAT
            .iter()
            .find(|row| row.1 == code || row.2 == code || row.3 == code)
            .map(|row| row.0)
            .or_else(|| char::from_u32(code)),
    }
}

/// Two medials in conjoining form as one: the modern compounds, ㆍㅣ and ㆍㆍ.
fn old_compound_medial(a: u32, b: u32) -> Option<u32> {
    let i = JUNGSEONG_LAST;
    match (a, b) {
        (ARAEA, ARAEA) => return Some(0x11a2),
        (ARAEA, b) if b == i => return Some(0x11a1),
        _ => {}
    }
    let letter = |code: u32| JUNGSEONG.get(code.checked_sub(JUNGSEONG_FIRST)? as usize).copied();
    let joined = v_index(compound(&COMPOUND_MEDIAL, letter(a)?, letter(b)?)?)?;
    Some(JUNGSEONG_FIRST + joined as u32)
}

/// The syllable being built, and what is written before it.
#[derive(Default)]
struct Block {
    out: String,
    l: Option<usize>,
    v: Option<usize>,
    /// 0 for no final.
    t: usize,
    /// While set the syllable is an old-Hangul one, held in conjoining code
    /// points (0 = empty) and `l`, `v`, `t` stay empty.
    old: bool,
    xl: u32,
    xv: u32,
    xt: u32,
    /// The compatibility letter the final was typed as.
    xt_compat: Option<char>,
}

impl Block {
    fn push_code(&mut self, code: u32) {
        self.out.extend(char::from_u32(code));
    }

    fn flush(&mut self) {
        if self.old {
            let (xl, xv, xt) = (self.xl, self.xv, self.xt);
            let modern = (CHOSEONG_FIRST..=CHOSEONG_LAST).contains(&xl)
                && (JUNGSEONG_FIRST..=JUNGSEONG_LAST).contains(&xv)
                && (xt == 0 || (JONGSEONG_FIRST..=JONGSEONG_LAST).contains(&xt));
            if xv == 0 && xt == 0 && xl != 0 {
                self.out.extend(lone(xl));
            } else if xl == 0 && xt == 0 && xv != 0 {
                self.out.extend(lone(xv));
            } else if modern {
                // The syllable after an old one, typed while the run was
                // still in conjoining form, is precomposed like any other.
                let t = if xt == 0 { 0 } else { xt - JONGSEONG_FIRST + 1 };
                self.out.push(syllable((xl - CHOSEONG_FIRST) as usize, (xv - JUNGSEONG_FIRST) as usize, t as usize));
            } else if xl != 0 || xv != 0 {
                self.push_code(if xl != 0 { xl } else { CHOSEONG_FILLER });
                self.push_code(if xv != 0 { xv } else { JUNGSEONG_FILLER });
                if xt != 0 {
                    self.push_code(xt);
                }
            } else if xt != 0 {
                self.out.extend(lone(xt));
            }
            (self.old, self.xl, self.xv, self.xt, self.xt_compat) = (false, 0, 0, 0, None);
            return;
        }
        match (self.l, self.v) {
            (Some(l), Some(v)) => self.out.push(syllable(l, v, self.t)),
            (Some(l), None) => self.out.push(CHOSEONG[l]),
            (None, Some(v)) => self.out.push(JUNGSEONG[v]),
            (None, None) => {}
        }
        (self.l, self.v, self.t) = (None, None, 0);
    }

    fn pass(&mut self, c: char) {
        self.flush();
        self.out.push(c);
    }

    /// Carries the modern syllable open so far over into conjoining form.
    fn go_old(&mut self) {
        if self.old {
            return;
        }
        self.xl = self.l.map_or(0, |l| CHOSEONG_FIRST + l as u32);
        self.xv = self.v.map_or(0, |v| JUNGSEONG_FIRST + v as u32);
        self.xt = if self.t > 0 { JONGSEONG_FIRST + self.t as u32 - 1 } else { 0 };
        self.xt_compat = self.t.checked_sub(1).map(|t| JONGSEONG[t]);
        (self.l, self.v, self.t) = (None, None, 0);
        self.old = true;
    }

    /// A new old-Hangul syllable after the open one.
    fn next_old(&mut self, xl: u32, xv: u32) {
        self.flush();
        (self.old, self.xl, self.xv) = (true, xl, xv);
    }

    fn old_vowel(&mut self, vowel: u32, positional: bool) {
        if self.xv == 0 && self.xt == 0 {
            self.xv = vowel;
            return;
        }
        if self.xt == 0 {
            match old_compound_medial(self.xv, vowel) {
                Some(joined) => self.xv = joined,
                None => self.next_old(0, vowel),
            }
            return;
        }
        let Some(typed) = self.xt_compat.filter(|_| !positional) else {
            return self.next_old(0, vowel);
        };
        // Two-set: the final moves on to be the next syllable's initial.
        let split = split_final(typed);
        let moved = compat_forms(split.map_or(typed, |s| s.1)).map_or(0, |forms| forms.0);
        if moved == 0 {
            return self.next_old(0, vowel);
        }
        self.xt = split.and_then(|s| t_index(s.0)).map_or(0, |t| JONGSEONG_FIRST + t as u32 - 1);
        self.next_old(moved, vowel);
    }

    /// `c` as an initial or a final (`forms` the two, 0 where it has none).
    fn old_consonant(&mut self, c: char, forms: (u32, u32), positional: bool) {
        let (initial, end) = forms;
        let empty = self.xl == 0 && self.xv == 0 && self.xt == 0;
        if positional && initial != 0 {
            if empty {
                self.xl = initial;
                return;
            }
        } else if positional {
            if self.xv != 0 && self.xt == 0 {
                (self.xt, self.xt_compat) = (end, None);
            } else {
                self.flush();
                self.out.extend(lone(end));
            }
            return;
        } else if self.xv == 0 {
            if self.xl == 0 && initial != 0 {
                self.xl = initial;
                return;
            }
        } else if self.xt == 0 {
            if end != 0 {
                (self.xt, self.xt_compat) = (end, Some(c));
                return;
            }
        } else if let Some(joined) = self.xt_compat.and_then(|t| compound(&COMPOUND_FINAL, t, c)) {
            self.xt = t_index(joined).map_or(0, |t| JONGSEONG_FIRST + t as u32 - 1);
            self.xt_compat = Some(joined);
            return;
        }
        if initial != 0 {
            self.next_old(initial, 0);
        } else {
            self.pass(c);
        }
    }

    /// Any jamo, once the syllable is an old-Hangul one.
    fn old_jamo(&mut self, c: char) {
        let code = c as u32;
        if (CHOSEONG_FIRST..=CHOSEONG_LAST).contains(&code) || is_old_initial(code) {
            self.old_consonant(c, (code, 0), true);
        } else if (JUNGSEONG_FIRST..=JUNGSEONG_LAST).contains(&code) || is_old_medial(code) {
            self.old_vowel(code, true);
        } else if (JONGSEONG_FIRST..=JONGSEONG_LAST).contains(&code) || is_old_final(code) {
            self.old_consonant(c, (0, code), true);
        } else {
            match compat_forms(c) {
                None => self.pass(c),
                Some((_, v, _)) if v != 0 => self.old_vowel(v, false),
                Some((l, _, t)) => self.old_consonant(c, (l, t), false),
            }
        }
    }

    /// A vowel, from either block: only what a final does differs.
    fn vowel(&mut self, vowel: usize, positional: bool) {
        let Some(open) = self.v else {
            self.v = Some(vowel);
            return;
        };
        let mut initial = None;
        if self.t == 0 {
            if let Some(joined) = compound(&COMPOUND_MEDIAL, JUNGSEONG[open], JUNGSEONG[vowel]).and_then(v_index) {
                self.v = Some(joined);
                return;
            }
        } else if !positional {
            // Two-set: the final becomes the next syllable's initial.
            let end = JONGSEONG[self.t - 1];
            let (kept, moved) = split_final(end).map_or((None, end), |(kept, moved)| (t_index(kept), moved));
            self.t = kept.unwrap_or(0);
            initial = l_index(moved);
        }
        self.flush();
        (self.l, self.v) = (initial, Some(vowel));
    }

    /// A conjoining initial: never a final, and doubled when typed twice.
    fn initial(&mut self, l: usize) {
        if self.v.is_none() {
            let doubled = DOUBLED_INITIAL.iter().find(|row| self.l == Some(l) && row.0 == CHOSEONG[l]);
            if let Some(row) = doubled {
                self.l = l_index(row.1);
                return;
            }
        }
        self.flush();
        self.l = Some(l);
    }

    /// A conjoining final, from 1: closes the open syllable or stands alone.
    fn end(&mut self, t: usize) {
        let c = JONGSEONG[t - 1];
        if self.l.is_some() && self.v.is_some() {
            if self.t == 0 {
                self.t = t;
                return;
            }
            if let Some(joined) = compound(&COMPOUND_FINAL, JONGSEONG[self.t - 1], c).and_then(t_index) {
                self.t = joined;
                return;
            }
        }
        self.pass(c);
    }

    /// A compatibility consonant: initial or final by where it lands.
    fn consonant(&mut self, c: char) {
        if self.v.is_some() {
            let joined = match self.t {
                0 if self.l.is_some() => t_index(c),
                0 => None,
                t => compound(&COMPOUND_FINAL, JONGSEONG[t - 1], c).and_then(t_index),
            };
            if let Some(t) = joined {
                self.t = t;
                return;
            }
        }
        self.flush();
        match l_index(c) {
            Some(l) => self.l = Some(l),
            None => self.out.push(c),
        }
    }
}

fn compose_run(jamo: &str, dot_is_stroke: bool) -> String {
    let mut block = Block::default();
    for c in jamo.chars() {
        let code = c as u32;
        if dot_is_stroke && c == DOT {
            block.pass(c);
        } else if block.old || is_old(c) {
            block.go_old();
            block.old_jamo(c);
        } else if (CHOSEONG_FIRST..=CHOSEONG_LAST).contains(&code) {
            block.initial((code - CHOSEONG_FIRST) as usize);
        } else if (JUNGSEONG_FIRST..=JUNGSEONG_LAST).contains(&code) {
            block.vowel((code - JUNGSEONG_FIRST) as usize, true);
        } else if (JONGSEONG_FIRST..=JONGSEONG_LAST).contains(&code) {
            block.end((code - JONGSEONG_FIRST) as usize + 1);
        } else if let Some(v) = v_index(c) {
            block.vowel(v, false);
        } else if l_index(c).is_some() || t_index(c).is_some() {
            block.consonant(c);
        } else {
            block.pass(c);
        }
    }
    block.flush();
    block.out
}

/// The text `buffer`, jamo as typed on a two-set or a three-set keyboard,
/// spells. Anything that is no jamo passes through and ends the syllable.
pub fn compose(buffer: &str) -> String {
    compose_run(buffer, false)
}

/// [`compose`] for a keyboard that draws its vowels, where ㆍ is a stroke of
/// one and never the old vowel arae-a.
pub fn compose_strokes(buffer: &str) -> String {
    compose_run(buffer, true)
}

/// `buffer` after one Backspace: the last jamo typed comes off the open
/// syllable (닭, 달, 다, ㄷ).
pub fn backspace(buffer: &str) -> String {
    let mut rest = buffer.to_string();
    rest.pop();
    rest
}

/// The jamo a QWERTY key types on the standard two-set keyboard (두벌식): a
/// capital is the key with Shift.
pub fn two_set(key: char) -> Option<char> {
    const KEYS: &str = "qwertyuiopasdfghjklzxcvbnm";
    const JAMO: [char; 26] = [
        'ㅂ', 'ㅈ', 'ㄷ', 'ㄱ', 'ㅅ', 'ㅛ', 'ㅕ', 'ㅑ', 'ㅐ', 'ㅔ', 'ㅁ', 'ㄴ', 'ㅇ', 'ㄹ', 'ㅎ', 'ㅗ', 'ㅓ', 'ㅏ', 'ㅣ', 'ㅋ', 'ㅌ',
        'ㅊ', 'ㅍ', 'ㅠ', 'ㅜ', 'ㅡ',
    ];
    Some(match key {
        'Q' => 'ㅃ',
        'W' => 'ㅉ',
        'E' => 'ㄸ',
        'R' => 'ㄲ',
        'T' => 'ㅆ',
        'O' => 'ㅒ',
        'P' => 'ㅖ',
        _ => JAMO[KEYS.find(key.to_ascii_lowercase())?],
    })
}

// ---- Moakey ----

/// The syllable a drag on the consonant `initial` towards `vowel` types on a
/// Moakey (모아키) keyboard, or None when either is not one.
pub fn moakey_syllable(initial: char, vowel: char) -> Option<char> {
    Some(syllable(l_index(initial)?, v_index(vowel)?, 0))
}

/// The text a Moakey `buffer` spells. A drag types its syllable whole (`바`)
/// and a tap the bare consonant, which becomes the final of the syllable
/// before it: `바ㄱ` is 박, `바가` 바가, `바ㄱ아` 박아. The side keys ㅣ and ㆍ change
/// the vowel before them. The buffer holds what each stroke typed, so
/// [`backspace`] takes back one stroke.
pub fn compose_moakey(buffer: &str) -> String {
    compose_strokes(&fold_vowel_keys(&open_syllables(buffer)))
}

/// `buffer` with every open syllable written as its initial and vowel.
fn open_syllables(buffer: &str) -> String {
    let mut out = String::with_capacity(buffer.len() * 2);
    for c in buffer.chars() {
        match parts(c) {
            Some((l, v, 0)) => out.extend([CHOSEONG[l], JUNGSEONG[v]]),
            _ => out.push(c),
        }
    }
    out
}

/// Jamo with the side keys folded into the vowel before them: ㅏㅣ is ㅐ, ㅏㆍ is
/// ㅑ, ㅗㅣㆍ is ㅘ. A key that follows no vowel is left as it is.
fn fold_vowel_keys(jamo: &str) -> String {
    const WITH_I: [(char, char); 4] = [('ㅏ', 'ㅐ'), ('ㅑ', 'ㅒ'), ('ㅓ', 'ㅔ'), ('ㅕ', 'ㅖ')];
    /// Each vowel and its y-form, which a dot swaps both ways.
    const WITH_DOT: [(char, char); 6] = [('ㅏ', 'ㅑ'), ('ㅓ', 'ㅕ'), ('ㅗ', 'ㅛ'), ('ㅜ', 'ㅠ'), ('ㅐ', 'ㅒ'), ('ㅔ', 'ㅖ')];
    let mut out: Vec<char> = Vec::with_capacity(jamo.len());
    for c in jamo.chars() {
        let folded = match (c, out.as_slice()) {
            ('ㅣ', [.., last]) => WITH_I.iter().find(|row| row.0 == *last).map(|row| row.1),
            (DOT, [.., 'ㅜ', 'ㅣ']) => Some('ㅓ'),
            (DOT, [.., 'ㅜ', 'ㅓ']) => Some('ㅣ'),
            (DOT, [.., 'ㅣ']) => Some('ㅏ'),
            (DOT, [.., 'ㅡ']) => Some('ㅜ'),
            (DOT, [.., last]) => WITH_DOT.iter().find_map(|&(plain, y)| match *last {
                l if l == plain => Some(y),
                l if l == y => Some(plain),
                _ => None,
            }),
            _ => None,
        };
        match (folded, out.last_mut()) {
            (Some(folded), Some(last)) => *last = folded,
            _ => out.push(c),
        }
    }
    out.into_iter().collect()
}

// ---- Completion on jamo ----

/// The words of a list that go on from `composed`, commonest first, with
/// their counts: `composed` itself when it is one, and every word the next
/// jamo could still lead to. The syllable being typed is open, so 하 reaches
/// 한국 and, on a two-set keyboard, 한 reaches 하나, whose ㄴ was typed as the
/// final so far. `buffer` is the jamo typed and `composed` what they spell.
///
/// The phone's list walk reads whole syllables, so this has no Kotlin twin.
pub fn completions(walker: &dyn Walker, buffer: &str, composed: &str, limit: usize) -> Vec<(String, i32)> {
    let Some(last) = composed.chars().next_back() else {
        return Vec::new();
    };
    // A final typed on a three-set keyboard is one for good.
    let two_set = buffer.chars().next_back().is_some_and(|c| t_index(c).is_some());
    let head: Vec<u16> = composed[..composed.len() - last.len_utf8()].encode_utf16().collect();
    let mut start = walker.root();
    for &unit in &head {
        let Some(next) = walker.child(start, unit) else {
            return Vec::new();
        };
        start = next;
    }
    let mut seeds: Vec<(u32, Vec<u16>)> = Vec::new();
    let mut open = |node: u32, before: &[u16], fits: &dyn Fn(usize, usize, usize) -> bool| {
        let mut children = Vec::new();
        walker.children_into(node, &mut children);
        for (label, child) in children {
            let block = char::from_u32(u32::from(label)).and_then(parts);
            if block.is_some_and(|(l, v, t)| fits(l, v, t)) {
                seeds.push((child, before.iter().copied().chain([label]).collect()));
            }
        }
    };
    if let Some((l, v, t)) = parts(last) {
        if t == 0 {
            // ㅗ is on its way to ㅘ.
            let grows = |to: usize| COMPOUND_MEDIAL.iter().any(|row| row.0 == JUNGSEONG[v] && row.2 == JUNGSEONG[to]);
            open(start, &head, &|cl, cv, _| cl == l && (cv == v || grows(cv)));
        } else {
            let end = JONGSEONG[t - 1];
            let grows = |to: usize| to > 0 && split_final(JONGSEONG[to - 1]).is_some_and(|(kept, _)| kept == end);
            open(start, &head, &|cl, cv, ct| cl == l && cv == v && (ct == t || grows(ct)));
            let (kept, moved) = split_final(end).map_or((0, end), |(kept, moved)| (t_index(kept).unwrap_or(0), moved));
            let before = syllable(l, v, kept) as u32 as u16;
            if let (true, Some(initial), Some(node)) = (two_set, l_index(moved), walker.child(start, before)) {
                let before: Vec<u16> = head.iter().copied().chain([before]).collect();
                open(node, &before, &|cl, _, _| cl == initial);
            }
        }
    } else if let Some(l) = l_index(last) {
        open(start, &head, &|cl, _, _| cl == l);
    } else {
        let mut units = [0u16; 2];
        let mut path = head;
        for unit in last.encode_utf16(&mut units) {
            let Some(next) = walker.child(start, *unit) else {
                return Vec::new();
            };
            start = next;
            path.push(*unit);
        }
        seeds.push((start, path));
    }
    completer::from_many(walker, seeds, limit)
        .into_iter()
        .map(|(word, count)| (String::from_utf16_lossy(&word), count))
        .collect()
}

// ---- Hanja ----

/// The shortest stem a word with no Hanja of its own is looked up by.
const MIN_HANJA_STEM: usize = 2;

/// The Hanja for the Hangul `word` out of `table` (the phone's Hanja pack:
/// Hangul, Hanja and count a line), commonest first. Korean spells its
/// endings onto the word, so one with no entry falls back to its longest stem
/// of two syllables or more, the rest left in Hangul: 학교에 is 學校에. A single
/// syllable is not tried as a stem, since nearly every one has entries.
pub fn hanja(table: &ConversionDictionary, word: &str, limit: usize) -> Vec<String> {
    if table.is_empty() || word.is_empty() || !word.chars().all(|c| parts(c).is_some()) {
        return Vec::new();
    }
    let mut ends: Vec<usize> = word.char_indices().map(|(at, _)| at).skip(MIN_HANJA_STEM).collect();
    ends.push(word.len());
    for end in ends.into_iter().rev() {
        let mut found = table.exact(&word[..end]);
        if !found.is_empty() {
            found.truncate(limit);
            return found.into_iter().map(|hanja| hanja + &word[end..]).collect();
        }
    }
    Vec::new()
}

/// Whether `text` has Han in it, which tells a Hanja from a Korean word.
pub fn is_hanja(text: &str) -> bool {
    text.chars().any(is_han)
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::predict::WordList;

    fn cho(c: char) -> char {
        char::from_u32(0x1100 + l_index(c).unwrap() as u32).unwrap()
    }
    fn jung(c: char) -> char {
        char::from_u32(0x1161 + v_index(c).unwrap() as u32).unwrap()
    }
    fn jong(c: char) -> char {
        char::from_u32(0x11a7 + t_index(c).unwrap() as u32).unwrap()
    }
    /// Three-set keys, `initial vowel final` a syllable, `-` for none.
    fn three(keys: &str) -> String {
        let place = |(i, c): (usize, char)| match (c, i % 3) {
            ('-', _) => None,
            (c, 0) => Some(cho(c)),
            (c, 1) => Some(jung(c)),
            (c, _) => Some(jong(c)),
        };
        keys.chars().enumerate().filter_map(place).collect()
    }

    #[test]
    fn a_two_set_keyboard_builds_syllables() {
        for (typed, block) in [
            ("ㅎㅏㄴ", "한"), ("ㄱㅏ", "가"), ("ㄱㅏㅇ", "강"), ("ㅎㅏㄴㄱㅡㄹ", "한글"), ("ㄱㅏㄴㅏ", "가나"), ("ㄱㅗㅏ", "과"),
            ("ㄱㅜㅣ", "귀"), ("ㄱㅏㄹㄱ", "갉"), ("ㄱㅏㄹㄱㅣ", "갈기"), ("ㄱㅏ ㄴㅏ", "가 나"), ("ㅎㅏㄴ.", "한."), ("ㅏ", "ㅏ"),
            ("ㅇㅏㄴㄴㅕㅇㅎㅏㅅㅔㅇㅛ", "안녕하세요"), ("ㄱㅏㄱ", "각"), ("ㅏㄱ", "ㅏㄱ"), ("ㄱㄱㅏ", "ㄱ가"), ("ㄱㅏㄸㅏ", "가따"),
            ("ㄳ", "ㄳ"), ("", ""), ("ab", "ab"), ("ㄱㅏ😀ㄴㅏ", "가😀나"),
        ] {
            assert_eq!(block, compose(typed), "{typed}");
        }
    }

    #[test]
    fn a_three_set_keyboard_says_where_each_jamo_goes() {
        for (typed, block) in [
            ("ㅎㅏㄴ", "한"), ("ㄱㅏ-", "가"), ("ㅎㅏㄴㄱㅡㄹ", "한글"), ("ㄱㅏ-ㄱ--", "가ㄱ"), ("ㄱㅏ-ㄱㅣ-", "가기"),
            // The final was typed as one, so a vowel leaves it.
            ("ㄱㅏㄴ-ㅏ-", "간ㅏ"), ("ㄱㅏㄴㅇㅏ-", "간아"),
            // An initial typed twice doubles, where it has a tense twin.
            ("ㄱ--ㄱㅏ-", "까"), ("ㄷ--ㄷㅏ-", "따"), ("ㅂ--ㅂㅏ-", "빠"), ("ㅅ--ㅅㅏ-", "싸"), ("ㅈ--ㅈㅏ-", "짜"),
            ("ㄴ--ㄴㅏ-", "ㄴ나"), ("ㄱㅏㄲ", "갂"),
            ("ㄱㅗ--ㅏ-", "과"), ("ㄱㅜ--ㅣ-", "귀"), ("ㄱㅏㄹ--ㄱ", "갉"), ("ㄱㅏㄺ", "갉"), ("ㄱㅏㄴ--ㄷ", "간ㄷ"),
            // A lone one shows as the letter.
            ("--ㄴ", "ㄴ"), ("ㄱ--", "ㄱ"), ("-ㅏ-", "ㅏ"), ("--ㄴㄱㅏ-", "ㄴ가"), ("ㄱ----ㅅ", "ㄱㅅ"),
            ("ㅇㅏㄴㄴㅕㅇㅎㅏ-ㅅㅔ-ㅇㅛ-", "안녕하세요"),
        ] {
            assert_eq!(block, compose(&three(typed)), "{typed}");
        }
    }

    #[test]
    fn old_jamo_build_a_syllable_out_of_conjoining_jamo() {
        for (typed, block) in [
            ("ㅎㆍㄴ", "\u{1112}\u{119e}\u{11ab}"), ("ㅿㅏ", "\u{1140}\u{1161}"), ("ㄱㅏㆁ", "\u{1100}\u{1161}\u{11f0}"),
            ("ㆆㅡ", "\u{1159}\u{1173}"), ("ㅎㆍㄴㅏ", "\u{1112}\u{119e}나"), ("ㅿㅏㄱㅏ", "\u{1140}\u{1161}가"), ("ㆍㅣ", "ㆎ"),
            ("ㆍ", "ㆍ"), ("ㅿ", "ㅿ"), ("ㅅㆍㆍ", "\u{1109}\u{11a2}"),
            ("\u{1140}\u{119e}\u{11eb}", "\u{1140}\u{119e}\u{11eb}"),
        ] {
            assert_eq!(block, compose(typed), "{typed}");
        }
    }

    #[test]
    fn a_moakey_drag_is_a_syllable_and_a_tap_its_final() {
        for (typed, block) in [
            ("바", "바"), ("바ㄱ", "박"), ("다ㄹㄱ", "닭"), ("바가", "바가"), ("바ㄱ아", "박아"), ("다ㄹ사", "달사"), ("바까", "바까"),
            ("바ㅣ", "배"), ("바ㆍ", "뱌"), ("바ㆍㆍ", "바"), ("보ㅣ", "뵈"), ("보ㅣㆍ", "봐"), ("보ㅣㆍㅣ", "봬"), ("부ㅣㆍ", "붜"),
            ("부ㅣㆍㆍ", "뷔"), ("브ㅣ", "븨"), ("ㄱㅣ", "기"), ("ㄱㅣㆍ", "가"), ("바ㄱㅣ", "바기"), ("ㄱㆍ", "ㄱㆍ"), ("바ㄱㆍ", "박ㆍ"),
        ] {
            assert_eq!(block, compose_moakey(typed), "{typed}");
        }
        assert_eq!(Some('배'), moakey_syllable('ㅂ', 'ㅐ'));
        assert_eq!(Some('꽤'), moakey_syllable('ㄲ', 'ㅙ'));
        assert_eq!(None, moakey_syllable('a', 'ㅏ'));
    }

    #[test]
    fn backspace_takes_one_jamo_off_the_open_syllable() {
        let mut buffer: String = "gksekfr".chars().filter_map(two_set).collect();
        let mut seen = Vec::new();
        while !buffer.is_empty() {
            seen.push(compose(&buffer));
            buffer = backspace(&buffer);
        }
        assert_eq!(vec!["한닭", "한달", "한다", "한ㄷ", "한", "하", "ㅎ"], seen);
        assert_eq!("", backspace(""));
        assert_eq!((Some('ㄲ'), Some('ㅏ'), None), (two_set('R'), two_set('K'), two_set('1')));
    }

    /// Whatever arrives, nothing panics and no jamo is lost.
    #[test]
    fn any_run_of_keys_composes() {
        let mut keys: Vec<char> = CHOSEONG.iter().chain(&JUNGSEONG).chain(&JONGSEONG).copied().collect();
        keys.extend(OLD_COMPAT.iter().map(|row| row.0));
        keys.extend((0x1100..=0x11ff).chain(0xa960..=0xa97c).chain(0xd7b0..=0xd7fb).filter_map(char::from_u32));
        keys.extend(['바', '박', ' ', 'a', 'é', '한', '😀']);
        for &a in &keys {
            for &b in &keys {
                for c in ['ㅏ', 'ㄱ', 'ㅣ', 'ㆍ', '\u{11a8}', '\u{1161}', '\u{119e}'] {
                    let typed = String::from_iter([a, b, c]);
                    assert!(!compose(&typed).is_empty() && !compose_moakey(&typed).is_empty(), "{typed}");
                }
            }
        }
    }

    #[test]
    fn a_half_typed_syllable_completes_to_every_word_its_jamo_begin() {
        let list = WordList::of(&[
            ("한국", 900), ("하나", 800), ("하늘", 700), ("한", 600), ("많다", 500), ("과일", 400), ("고기", 300), ("갈기", 200), ("갉다", 100),
            ("학교", 90), ("학기", 80), ("a", 70),
        ]);
        let words = |typed: &str| -> Vec<String> {
            completions(list.dict(), typed, &compose(typed), 9).into_iter().map(|w| w.0).collect()
        };
        assert_eq!(vec!["한국", "하나", "하늘", "한"], words("ㅎㅏㄴ"));
        assert_eq!(vec!["한국", "하나", "하늘", "한", "학교", "학기"], words("ㅎㅏ"));
        assert_eq!(vec!["한국", "하나", "하늘", "한", "학교", "학기"], words("ㅎ"));
        assert_eq!(vec!["하나"], words("ㅎㅏㄴㅏ"));
        assert_eq!(vec!["한국"], words("ㅎㅏㄴㄱ"));
        assert_eq!(vec!["많다"], words("ㅁㅏㄴ"));
        assert_eq!(vec!["과일", "고기"], words("ㄱㅗ"));
        assert_eq!(vec!["갈기", "갉다"], words("ㄱㅏㄹㄱ"));
        assert_eq!(vec!["학교", "학기"], words("ㅎㅏㄱㄱ"));
        assert_eq!(vec!["a"], words("a"));
        assert!(words("ㅏ").is_empty() && words("").is_empty() && words("ㅎㅏㄴx").is_empty());
        // Typed as a final it is one.
        assert_eq!(vec!["한국", "한"], words(&three("ㅎㅏㄴ")));
        assert_eq!(vec!["하나", "하늘"], words(&three("ㅎㅏ-ㄴ--")));
        assert_eq!(1, completions(list.dict(), "ㅎ", "ㅎ", 1).len());
    }

    #[test]
    fn a_word_offers_its_hanja_and_keeps_its_ending() {
        let table = ConversionDictionary::parse("학교\t學校\t1000\n학교\t學敎\t999\n학\t學\t1000\n에\t埃\t1000\n");
        assert_eq!(vec!["學校", "學敎"], hanja(&table, "학교", 12));
        assert_eq!(vec!["學校에", "學敎에"], hanja(&table, "학교에", 12));
        assert!(hanja(&table, "학생", 12).is_empty());
        assert_eq!(vec!["學"], hanja(&table, "학", 12));
        assert!(hanja(&table, "학ㄱ", 12).is_empty());
        assert!(hanja(&ConversionDictionary::default(), "학교", 12).is_empty());
        assert_eq!(vec!["學校"], hanja(&table, "학교", 1));
        assert!(is_hanja("學校에") && !is_hanja("학교에"));
    }
}
