//! Borno Phonetic: the phonetic layout of Codepotro's Borno keyboard, for
//! Bangla. The Kotlin `BornoPhonetic` and `BornoPhoneticComposer`, written from
//! how Borno behaves and its published keymap; nothing is taken from Borno
//! itself, whose parser is GPL.
//!
//! It parts from Avro in the keys people notice: `c` is চ and `ch` ছ, `z` is
//! য, `y` and `w` after a consonant are য-ফলা and ব-ফলা, `kkh` is ক্ষ, `gg`
//! জ্ঞ, `A` or `xx` চন্দ্রবিন্দু, and the reph takes `rr` (`korrm` is কর্ম, `korm`
//! করম). A letter named in neither case reads as its lower-case key. `Z` is
//! the য-ফলা anywhere, as on Avro: `oZ` is অ্য where `oz` is অয.

use crate::bengali_graphemes::is_bengali;
use crate::unicode::is_letter;

const HASANT: char = '\u{9cd}';
const ZWNJ: char = '\u{200c}';
const ZWJ: char = '\u{200d}';
const NUKTA: char = '\u{9bc}';

/// A vowel's key, letter and sign.
const VOWELS: [(&str, &str, &str); 13] = [
    ("o", "অ", ""), ("a", "আ", "া"), ("i", "ই", "ি"), ("I", "ঈ", "ী"), ("ee", "ঈ", "ী"), ("u", "উ", "ু"),
    ("oo", "উ", "ু"), ("U", "ঊ", "ূ"), ("rri", "ঋ", "ৃ"), ("e", "এ", "ে"), ("OI", "ঐ", "ৈ"), ("O", "ও", "ো"),
    ("OU", "ঔ", "ৌ"),
];
const CONSONANTS: [(&str, &str); 44] = [
    ("k", "ক"), ("kh", "খ"), ("g", "গ"), ("gh", "ঘ"), ("Ng", "ঙ"), ("c", "চ"), ("ch", "ছ"), ("j", "জ"), ("jh", "ঝ"),
    ("NG", "ঞ"), ("T", "ট"), ("Th", "ঠ"), ("D", "ড"), ("Dh", "ঢ"), ("N", "ণ"), ("t", "ত"), ("th", "থ"), ("d", "দ"),
    ("dh", "ধ"), ("n", "ন"), ("p", "প"), ("ph", "ফ"), ("f", "ফ"), ("b", "ব"), ("bh", "ভ"), ("v", "ভ"), ("m", "ম"),
    ("l", "ল"), ("sh", "শ"), ("S", "শ"), ("Sh", "ষ"), ("SH", "ষ"), ("s", "স"), ("h", "হ"), ("R", "ড়"), ("Rh", "ঢ়"),
    ("Y", "য়"), ("q", "ক"), ("kkh", "ক্ষ"), ("kx", "ক্ষ"), ("gg", "জ্ঞ"), ("Ngx", "ঙ্ক্ষ"), ("ngh", "ঙ্ঘ"),
    ("ngH", "ংহ"),
];
/// Written as they are, with nothing joining on after them.
const MARKS: [(&str, &str); 9] = [
    ("X", "ৎ"), ("TH", "ৎ"), ("t``", "ৎ"), ("::", "ঃ"), ("ff", "ঃ"), ("HH", "ঃ"), ("^", "ঁ"), ("xx", "ঁ"), ("A", "ঁ"),
];
/// The hasant, and the joiners that shape the conjunct it makes.
const BREAKS: [(&str, &str); 3] = [(",,", "\u{9cd}"), (",.", "\u{9cd}\u{200c}"), (",..", "\u{9cd}\u{200d}")];
/// A vowel's sign whatever stands before it, and marks written as themselves.
const FORCED: [(&str, &str); 13] = [
    ("a`", "া"), ("i`", "ি"), ("I`", "ী"), ("u`", "ু"), ("U`", "ূ"), ("e`", "ে"), ("o`", ""), ("O`", "ো"),
    ("OI`", "ৈ"), ("OU`", "ৌ"), ("rri`", "ৃ"), ("^`", "^"), (":`", ":"),
];
/// Punctuation, which ends whatever cluster was being built, as digits do.
const PLAIN: [(&str, &str); 8] = [
    ("`", ""), ("``", "`"), (".", "।"), ("..", "।।"), ("...", "..."), ("$", "৳"), ("$$", "$"), ("$%", "₹"),
];
/// The other keys a token can be; [`Parser::key`] says what each writes.
const RULED: [&str; 10] = ["r", "rr", "y", "z", "Z", "w", "x", "ng", "./", "/"];
const LONGEST_KEY: usize = 4;

/// Which consonants take which after them with no hasant typed.
const JOINS: [(char, &str); 24] = [
    ('ক', "কটতমলসশষ"), ('গ', "ধণনমল"), ('ঘ', "ন"), ('ঙ', "কখগঘম"), ('চ', "চছঞ"), ('জ', "জঝঞ"), ('ঞ', "চছজঝ"),
    ('ট', "টম"), ('ড', "ড"), ('ণ', "টঠডঢণনম"), ('ত', "তথনম"), ('দ', "গঘদধভম"), ('ধ', "নম"), ('ন', "টঠডতথদধনমস"),
    ('প', "টতনপলস"), ('ফ', "ল"), ('ব', "জদধবল"), ('ভ', "ল"), ('ম', "থনপফবভমল"), ('ল', "কখগঘটডপফবভধমল"),
    ('শ', "চছতনমল"), ('ষ', "কটঠণপফম"), ('স', "কখটতথনপফমল"), ('হ', "ণনমল"),
];
/// `n` in front of these is the nasal of their own row: `nk` is ঙ্ক, `nj` ঞ্জ.
const ROW_NASAL: [(char, char); 6] = [('ক', 'ঙ'), ('খ', 'ঙ'), ('চ', 'ঞ'), ('ছ', 'ঞ'), ('জ', 'ঞ'), ('ঝ', 'ঞ')];

/// What the text so far ends on, which decides what the next key writes.
#[derive(Clone, Copy, PartialEq)]
enum Before {
    WordStart,
    Consonant,
    Vowel,
    Mark,
    Other,
}

fn find(table: &[(&str, &'static str)], key: &str) -> Option<&'static str> {
    table.iter().find(|row| row.0 == key).map(|row| row.1)
}

/// The letter and the sign of the vowel `key`.
fn vowel(key: &str) -> Option<(&'static str, &'static str)> {
    VOWELS.iter().find(|row| row.0 == key).map(|row| (row.1, row.2))
}

fn bangla_digit(c: char) -> Option<char> {
    char::from_u32('০' as u32 + c.to_digit(10)?)
}

/// `1` is ১ and `.5` .৫, a decimal point and no full stop.
fn number(key: &str) -> Option<String> {
    let (point, digit) = key.strip_prefix('.').map_or(("", key), |rest| (".", rest));
    let mut letters = digit.chars();
    let bangla = bangla_digit(letters.next()?)?;
    letters.next().is_none().then(|| format!("{point}{bangla}"))
}

fn known(key: &str) -> bool {
    RULED.contains(&key)
        || vowel(key).is_some()
        || [&CONSONANTS[..], &MARKS, &BREAKS, &FORCED, &PLAIN].iter().any(|table| find(table, key).is_some())
        || number(key).is_some()
}

/// `input` as keys, the longest there is each time: as typed, and only then
/// with its capitals folded, so `Sh` stays ষ while `KH` still reads as `kh`.
fn tokens(input: &str) -> Vec<String> {
    let letters: Vec<char> = input.chars().collect();
    let mut out = Vec::new();
    let mut at = 0;
    while at < letters.len() {
        let longest = LONGEST_KEY.min(letters.len() - at);
        let token = (1..=longest).rev().find_map(|length| {
            let typed = String::from_iter(&letters[at..at + length]);
            if known(&typed) {
                return Some((typed, length));
            }
            let folded = typed.to_lowercase();
            (folded != typed && known(&folded)).then_some((folded, length))
        });
        let (key, length) = token.unwrap_or_else(|| (letters[at].to_string(), 1));
        out.push(key);
        at += length;
    }
    out
}

struct Parser {
    out: String,
    before: Before,
    /// The letter a next consonant could join, or None when nothing can.
    last: Option<char>,
    /// Whether the cluster has joined once already, which is as often as it
    /// does, but for স্ক্ল and স্প্ল.
    joined: bool,
    /// Whether `last` is a ra-phala rather than a written র.
    ra_phala: bool,
}

impl Parser {
    fn consonant(&mut self, text: &str) {
        self.out.push_str(text);
        self.before = Before::Consonant;
        self.last = text.chars().next_back();
        self.ra_phala = false;
    }

    fn ended(&mut self, text: &str, state: Before) {
        self.out.push_str(text);
        self.before = state;
        self.last = None;
        self.joined = false;
        self.ra_phala = false;
    }

    /// A য-ফলা or ব-ফলা. The hasant stands for the consonant it signs: another
    /// phala may still follow, and nothing joins it.
    fn phala(&mut self, letter: char) {
        self.out.extend([HASANT, letter]);
        self.before = Before::Consonant;
        self.last = Some(HASANT);
    }

    /// What `key` writes, `next` being the key after it. True when that went
    /// into it too.
    fn key(&mut self, key: &str, next: Option<&str>) -> bool {
        let open = self.before == Before::Consonant && self.last.is_some();
        if let Some((letter, sign)) = vowel(key) {
            let text = match self.before {
                Before::Consonant => sign,
                Before::Vowel if key == "o" => "ও",
                _ => letter,
            };
            self.ended(text, Before::Vowel);
            return false;
        }
        match key {
            " " => self.ended(" ", Before::WordStart),
            "r" if open => {
                self.out.extend([HASANT, 'র']);
                self.last = Some('র');
                self.ra_phala = true;
            }
            "r" => self.consonant("র"),
            "rr" if open => {
                self.out.push(HASANT);
                self.out.push_str("রর");
                self.last = Some('র');
            }
            // A reph sits on what follows, so nothing is left to join.
            "rr" if next.is_some_and(|k| vowel(k).is_none() && k != "r" && k != "R") => {
                self.out.push('র');
                self.ended("\u{9cd}", Before::Other);
            }
            "rr" => self.consonant("রর"),
            "Z" if !open => {
                self.phala('য');
                self.joined = false;
                self.ra_phala = false;
            }
            "y" if !open => self.consonant("য়"),
            "z" if !open => self.consonant("য"),
            "y" | "z" | "Z" => {
                // র‍্য: a written র keeps its shape in front of the য-ফলা.
                if self.last == Some('র') && !self.ra_phala {
                    self.out.push(ZWJ);
                }
                self.phala('য');
            }
            "w" if open => self.phala('ব'),
            "w" if self.before == Before::Mark => self.consonant("ব"),
            "w" => {
                let (text, taken) = match next {
                    Some("a") => ("ওয়া", true),
                    Some("e") => ("ওয়ে", true),
                    _ => ("ও", false),
                };
                self.ended(text, Before::Vowel);
                return taken;
            }
            "x" => self.consonant(if self.before == Before::WordStart { "এক্স" } else { "ক্স" }),
            "ng" => {
                let Some((_, sign)) = next.and_then(vowel) else {
                    self.ended("ং", Before::Mark);
                    return false;
                };
                self.out.push_str("ঙ্গ");
                self.ended(sign, Before::Vowel);
                return true;
            }
            "./" | "/" if self.before == Before::Consonant => self.out.push(NUKTA),
            "./" | "/" => self.ended(key, Before::Other),
            _ => self.lettered(key),
        }
        false
    }

    /// A key the tables answer for, or one nothing knows, which stays.
    fn lettered(&mut self, key: &str) {
        if let Some(text) = find(&BREAKS, key) {
            // A vowel after it is still a sign; a consonant joins by the
            // hasant alone.
            self.out.push_str(text);
            (self.before, self.last, self.joined) = (Before::Consonant, None, false);
        } else if let Some(text) = find(&MARKS, key) {
            self.ended(text, Before::Mark);
        } else if let Some(text) = find(&FORCED, key) {
            self.ended(text, Before::Vowel);
        } else if let Some(text) = find(&CONSONANTS, key) {
            self.joined = self.joins(text);
            self.consonant(text);
        } else if let Some(text) = number(key) {
            self.ended(&text, Before::Other);
        } else {
            self.ended(find(&PLAIN, key).unwrap_or(key), Before::Other);
        }
    }

    /// Joins the consonant `text` to the one before, when the two do.
    fn joins(&mut self, text: &str) -> bool {
        let (Some(previous), Some(head)) = (self.last, text.chars().next()) else {
            return false;
        };
        let third = head == 'ল' && (self.out.ends_with("স্ক") || self.out.ends_with("স্প"));
        if self.before != Before::Consonant || (self.joined && !third) {
            return false;
        }
        let nasal = ROW_NASAL.iter().find(|row| previous == 'ন' && row.0 == head);
        if let Some(row) = nasal {
            self.out.pop();
            self.out.push(row.1);
        } else if !JOINS.iter().any(|row| row.0 == previous && row.1.contains(head)) {
            return false;
        }
        self.out.push(HASANT);
        true
    }
}

fn parse(input: &str) -> String {
    let mut parser = Parser {
        out: String::with_capacity(input.len() * 3),
        before: Before::WordStart,
        last: None,
        joined: false,
        ra_phala: false,
    };
    let tokens = tokens(input);
    let mut i = 0;
    while let Some(key) = tokens.get(i) {
        i += 1;
        if parser.key(key, tokens.get(i).map(String::as_str)) {
            i += 1;
        }
    }
    parser.out
}

/// One romanized word, or free text, in Bangla. What no table knows stays as
/// it is. Backslashes keep Latin: `facebook\\\\` is `facebook`, one of them is
/// itself, and past that each pair is one backslash, an odd run also keeping
/// what stands before it in Latin.
pub fn transliterate(input: &str) -> String {
    let mut out = String::with_capacity(input.len() * 3);
    let mut rest = input;
    while let Some(at) = rest.find('\\') {
        let left = &rest[..at];
        let after = rest[at..].trim_start_matches('\\');
        let run = rest.len() - at - after.len();
        let latin = if run <= 4 { run == 2 || run == 3 } else { run % 2 == 1 };
        let kept = match run {
            1 | 3 => 1,
            2 => 0,
            4 => 2,
            _ => run / 2,
        };
        if latin {
            out.push_str(left);
        } else {
            out.push_str(&parse(left));
        }
        out.extend(std::iter::repeat_n('\\', kept));
        rest = after;
    }
    out.push_str(&parse(rest));
    out
}

/// Whether `c`, no letter or digit, goes into the word being typed,
/// `composing`. `,` `.` `/` and `:` are ordinary punctuation between words, so
/// those only join one already begun: `,,` the hasant, `,.` and `,..` the
/// hasant with a joiner, `/` the nukta. A `.` needs a comma or a digit before
/// it, so a word that ends a sentence is still ranked as the word it is, which
/// is why Borno's `./` is `/` here.
pub fn buffers_char(c: char, composing: &str) -> bool {
    match c {
        '^' | '$' | '\\' | 'ৎ' | 'ঃ' | 'ঁ' | HASANT => true,
        ',' | ':' | '`' | '/' => !composing.is_empty(),
        '.' => composing.ends_with(|last: char| last == ',' || last.is_numeric()) || composing.ends_with(",."),
        _ => false,
    }
}

/// Whether `word`, as [`transliterate`] wrote it, is worth remembering: Bangla
/// letters, nothing left in Latin and no conjunct left open.
pub fn is_plausible_word(word: &str) -> bool {
    word.chars().any(|c| is_bengali(c) && is_letter(c))
        && !word.contains(|c: char| c.is_ascii_alphabetic() || c == '\\')
        && !word.ends_with([HASANT, ZWNJ, ZWJ])
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn every_key_reads_as_on_the_phone() {
        for (typed, bangla) in [
            ("ami", "আমি"), ("ki", "কি"), ("OI", "ঐ"), ("kOU", "কৌ"), ("eed", "ঈদ"), ("rri", "ঋ"), ("kolom", "কলম"),
            ("ca", "চা"), ("cha", "ছা"), ("z", "য"), ("kkh", "ক্ষ"), ("ggan", "জ্ঞান"), ("NG", "ঞ"), ("Ng", "ঙ"), ("ng", "ং"),
            ("kaA", "কাঁ"), ("kaxx", "কাঁ"), ("K", "ক"), ("KH", "খ"), ("T", "ট"), ("t", "ত"), ("Sh", "ষ"), ("S", "শ"),
            ("uX", "উৎ"), ("uTH", "উৎ"), ("ut``", "উৎ"), ("bondhu", "বন্ধু"), ("kt", "ক্ত"), ("khk", "খক"), ("pr", "প্র"),
            ("bz", "ব্য"), ("sw", "স্ব"), ("korm", "করম"), ("korrm", "কর্ম"), ("rr", "রর"), ("ky", "ক্য"), ("kY", "কয়"),
            ("rz", "র\u{200d}্য"), ("prz", "প্র্য"), ("prt", "প্রত"), ("oZ", "অ্য"), ("oZap", "অ্যাপ"), ("oz", "অয"),
            ("kZ", "ক্য"), ("rZ", "র\u{200d}্য"), ("onk", "অঙ্ক"), ("onkh", "অঙ্খ"), ("onc", "অঞ্চ"), ("onj", "অঞ্জ"),
            ("ont", "অন্ত"), ("ranga", "রাঙ্গা"), ("bangla", "বাংলা"), ("rong", "রং"), ("songh", "সঙ্ঘ"), ("skul", "স্কুল"),
            ("skl", "স্ক্ল"), ("spl", "স্প্ল"), ("ntk", "ন্তক"), ("x", "এক্স"), ("box", "বক্স"), ("q", "ক"), ("wa", "ওয়া"),
            ("we", "ওয়ে"), ("w", "ও"), ("kao", "কাও"), ("a`", "া"), ("k`t", "কত"), ("``", "`"), ("12", "১২"), ("1.5", "১.৫"),
            ("$", "৳"), ("$$", "$"), ("k/", "ক়"), ("k./", "ক়"), ("facebook\\\\", "facebook"),
            ("facebook\\\\-er", "facebook-এর"), ("ki\\", "কি\\"), ("ki\\\\\\", "ki\\"), ("kh,,k", "খ্ক"),
            ("k,.t", "ক্\u{200c}ত"), ("k,..t", "ক্\u{200d}ত"), ("uৎ", "উৎ"), ("kaঁ", "কাঁ"), ("k@", "ক@"),
        ] {
            assert_eq!(bangla, transliterate(typed), "{typed}");
        }
    }

    #[test]
    fn a_sign_joins_a_word_and_punctuation_ends_it() {
        assert!(buffers_char('^', "") && buffers_char('ৎ', "") && buffers_char('/', "k") && buffers_char(',', "k"));
        assert!(!buffers_char(',', "") && !buffers_char('/', "") && !buffers_char('.', "ami") && !buffers_char('!', "k"));
        assert!(buffers_char('.', "k,") && buffers_char('.', "k,.") && buffers_char('.', "1"));
    }

    #[test]
    fn only_a_finished_bangla_word_is_remembered() {
        assert!(is_plausible_word("আমি") && is_plausible_word("উৎ"));
        assert!(!is_plausible_word("k@") && !is_plausible_word("১২") && !is_plausible_word("ক্") && !is_plausible_word(""));
        assert!(!is_plausible_word("ক্\u{200d}") && !is_plausible_word("আমিx"));
    }

    /// Whatever is typed, nothing panics.
    #[test]
    fn any_pair_of_keys_reads() {
        let keys: Vec<char> = (' '..='~').chain(['é', 'ক', '্', 'İ', '😀']).collect();
        for &a in &keys {
            for &b in &keys {
                for c in ['r', 'o', 'n', '/'] {
                    transliterate(&String::from_iter([a, b, c, a]));
                }
            }
        }
    }
}
