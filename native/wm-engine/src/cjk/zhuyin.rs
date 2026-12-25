//! Zhuyin (注音, bopomofo), Taiwan's method. Its syllables are the pinyin ones
//! spelled another way, so the table is worked from the pinyin inventory and
//! a buffer converts through the pinyin pack: the Kotlin `ZhuyinSyllables`.
//! The pack has no tones, so a tone typed ranks the candidates instead, by
//! which characters can carry it: `ZhuyinTones`.

use super::segment::{segment, Seg};
use std::collections::{HashMap, HashSet};

/// The first tone in a buffer: the space bar's own character.
pub const FIRST_TONE: char = ' ';
/// Initial, medial and final: ㄓㄨㄤ.
const MAX_SYLLABLE: usize = 3;

/// The tone a mark types, 1 to 5, the last being the neutral one.
pub fn tone_of(c: char) -> Option<u8> {
    Some(match c {
        FIRST_TONE | 'ˉ' => 1,
        'ˊ' => 2,
        'ˇ' => 3,
        'ˋ' => 4,
        '˙' => 5,
        _ => return None,
    })
}

/// The symbol a key types on the standard keyboard (大千), by the US key's own
/// character. Space, the first tone, is not one.
pub fn standard_key(key: char) -> Option<char> {
    Some(match key.to_ascii_lowercase() {
        '1' => 'ㄅ', 'q' => 'ㄆ', 'a' => 'ㄇ', 'z' => 'ㄈ',
        '2' => 'ㄉ', 'w' => 'ㄊ', 's' => 'ㄋ', 'x' => 'ㄌ',
        '3' => 'ˇ', 'e' => 'ㄍ', 'd' => 'ㄎ', 'c' => 'ㄏ',
        '4' => 'ˋ', 'r' => 'ㄐ', 'f' => 'ㄑ', 'v' => 'ㄒ',
        '5' => 'ㄓ', 't' => 'ㄔ', 'g' => 'ㄕ', 'b' => 'ㄖ',
        '6' => 'ˊ', 'y' => 'ㄗ', 'h' => 'ㄘ', 'n' => 'ㄙ',
        '7' => '˙', 'u' => 'ㄧ', 'j' => 'ㄨ', 'm' => 'ㄩ',
        '8' => 'ㄚ', 'i' => 'ㄛ', 'k' => 'ㄜ', ',' => 'ㄝ',
        '9' => 'ㄞ', 'o' => 'ㄟ', 'l' => 'ㄠ', '.' => 'ㄡ',
        '0' => 'ㄢ', 'p' => 'ㄣ', ';' => 'ㄤ', '/' => 'ㄥ',
        '-' => 'ㄦ',
        _ => return None,
    })
}

/// Syllables that are no initial and final: those whose written i is no
/// vowel, ㄦ, and the y and w spellings of a bare medial.
#[rustfmt::skip]
const WHOLE: [(&str, &str); 33] = [
    ("zhi", "ㄓ"), ("chi", "ㄔ"), ("shi", "ㄕ"), ("ri", "ㄖ"), ("zi", "ㄗ"), ("ci", "ㄘ"), ("si", "ㄙ"), ("er", "ㄦ"),
    ("yi", "ㄧ"), ("ya", "ㄧㄚ"), ("yo", "ㄧㄛ"), ("ye", "ㄧㄝ"), ("yai", "ㄧㄞ"), ("yao", "ㄧㄠ"), ("you", "ㄧㄡ"),
    ("yan", "ㄧㄢ"), ("yin", "ㄧㄣ"), ("yang", "ㄧㄤ"), ("ying", "ㄧㄥ"), ("yong", "ㄩㄥ"),
    ("yu", "ㄩ"), ("yue", "ㄩㄝ"), ("yuan", "ㄩㄢ"), ("yun", "ㄩㄣ"),
    ("wu", "ㄨ"), ("wa", "ㄨㄚ"), ("wo", "ㄨㄛ"), ("wai", "ㄨㄞ"), ("wei", "ㄨㄟ"), ("wan", "ㄨㄢ"), ("wen", "ㄨㄣ"),
    ("wang", "ㄨㄤ"), ("weng", "ㄨㄥ"),
];
/// Two letters before one, so zh is never read as z.
const INITIALS: [(&str, &str); 21] = [
    ("zh", "ㄓ"), ("ch", "ㄔ"), ("sh", "ㄕ"), ("b", "ㄅ"), ("p", "ㄆ"), ("m", "ㄇ"), ("f", "ㄈ"), ("d", "ㄉ"), ("t", "ㄊ"),
    ("n", "ㄋ"), ("l", "ㄌ"), ("g", "ㄍ"), ("k", "ㄎ"), ("h", "ㄏ"), ("j", "ㄐ"), ("q", "ㄑ"), ("x", "ㄒ"), ("r", "ㄖ"),
    ("z", "ㄗ"), ("c", "ㄘ"), ("s", "ㄙ"),
];
#[rustfmt::skip]
const FINALS: [(&str, &str); 35] = [
    ("a", "ㄚ"), ("o", "ㄛ"), ("e", "ㄜ"), ("ê", "ㄝ"), ("ai", "ㄞ"), ("ei", "ㄟ"), ("ao", "ㄠ"), ("ou", "ㄡ"), ("an", "ㄢ"),
    ("en", "ㄣ"), ("ang", "ㄤ"), ("eng", "ㄥ"), ("i", "ㄧ"), ("ia", "ㄧㄚ"), ("ie", "ㄧㄝ"), ("iao", "ㄧㄠ"), ("iu", "ㄧㄡ"),
    ("ian", "ㄧㄢ"), ("in", "ㄧㄣ"), ("iang", "ㄧㄤ"), ("ing", "ㄧㄥ"), ("iong", "ㄩㄥ"), ("u", "ㄨ"), ("ua", "ㄨㄚ"),
    ("uo", "ㄨㄛ"), ("uai", "ㄨㄞ"), ("ui", "ㄨㄟ"), ("uan", "ㄨㄢ"), ("un", "ㄨㄣ"), ("uang", "ㄨㄤ"), ("ong", "ㄨㄥ"),
    ("v", "ㄩ"), ("ve", "ㄩㄝ"), ("van", "ㄩㄢ"), ("vn", "ㄩㄣ"),
];

fn find(table: &[(&str, &'static str)], key: &str) -> Option<&'static str> {
    table.iter().find(|row| row.0 == key).map(|row| row.1)
}

/// The bopomofo of a toneless pinyin syllable (`zhuang` is ㄓㄨㄤ); None for one
/// that has none, such as `hm`.
pub fn encode(syllable: &str) -> Option<String> {
    let s = syllable.to_lowercase();
    if let Some(whole) = find(&WHOLE, &s).or_else(|| find(&FINALS, &s)) {
        return Some(whole.to_string());
    }
    let (initial, symbol) = INITIALS.iter().find(|row| s.len() > row.0.len() && s.starts_with(row.0))?;
    let rest = &s[initial.len()..];
    // After j, q and x a written u is always ü.
    let umlaut = rest.strip_prefix('u').filter(|_| matches!(*initial, "j" | "q" | "x"));
    let end = match umlaut {
        Some(rest) => find(&FINALS, &format!("v{rest}")),
        None => find(&FINALS, rest),
    };
    Some(format!("{symbol}{}", end?))
}

/// One syllable of a buffer: its pinyin, the symbols it spans with its tone
/// mark, and that tone, 0 for none.
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct Syllable {
    pub pinyin: String,
    pub input_len: usize,
    pub tone: u8,
}

/// Every bopomofo syllable and its pinyin.
#[derive(Clone, Debug, Default)]
pub struct ZhuyinSyllables {
    inventory: HashSet<String>,
    pinyin: HashMap<String, String>,
}

impl ZhuyinSyllables {
    /// Worked from the toneless pinyin `inventory`.
    pub fn new(inventory: &HashSet<String>) -> ZhuyinSyllables {
        let pinyin: HashMap<String, String> =
            inventory.iter().filter_map(|s| Some((encode(s)?, s.to_lowercase()))).collect();
        ZhuyinSyllables { inventory: pinyin.keys().cloned().collect(), pinyin }
    }

    pub fn is_empty(&self) -> bool {
        self.pinyin.is_empty()
    }

    /// `buffer`'s leading syllables. A tone mark belongs to the syllable
    /// before it; a syllable half typed ends the split.
    pub fn segment(&self, buffer: &str) -> Vec<Syllable> {
        let marks: Vec<char> = buffer.chars().collect();
        let mut at = 0;
        let read = |seg: Seg| {
            at += seg.input_len;
            let toned = seg.input_len > seg.syllable.chars().count();
            let tone = if toned { marks.get(at - 1).copied().and_then(tone_of).unwrap_or(0) } else { 0 };
            let pinyin = self.pinyin.get(&seg.syllable).cloned().unwrap_or_default();
            Syllable { pinyin, input_len: seg.input_len, tone }
        };
        segment(buffer, &self.inventory, MAX_SYLLABLE, &|_| false, &|c| tone_of(c).is_some()).into_iter().map(read).collect()
    }

    /// Whether `buffer` ends in a whole syllable with no tone yet, which is
    /// when the space bar is the first tone and not the key that converts.
    pub fn takes_tone(&self, buffer: &str) -> bool {
        buffer.chars().next_back().is_some_and(|c| tone_of(c).is_none())
            && self.segment(buffer).iter().map(|s| s.input_len).sum::<usize>() == buffer.chars().count()
    }
}

/// The phone's table of which tones a character has under each syllable, from
/// Rime's terra_pinyin.
pub const TONES: &str = include_str!("../../../../app/src/main/assets/dictionaries/zh_tones.txt");

/// Which tones each character is read with, syllable by syllable.
#[derive(Clone, Debug, Default)]
pub struct ZhuyinTones(HashMap<String, HashMap<char, u8>>);

impl ZhuyinTones {
    pub fn bundled() -> ZhuyinTones {
        ZhuyinTones::parse(TONES)
    }

    /// `xi1<TAB>西希息吸…` lines; `#` comments and malformed ones are skipped.
    pub fn parse(text: &str) -> ZhuyinTones {
        let mut table: HashMap<String, HashMap<char, u8>> = HashMap::new();
        for line in text.lines().filter(|line| !line.starts_with('#')) {
            let Some((key, characters)) = line.split_once('\t') else { continue };
            let Some(tone) = key.chars().next_back().and_then(|c| c.to_digit(10)).filter(|t| (1..=5).contains(t)) else {
                continue;
            };
            let syllable = &key[..key.len() - 1];
            if syllable.is_empty() {
                continue;
            }
            let row = table.entry(syllable.to_string()).or_default();
            for c in characters.chars() {
                *row.entry(c).or_default() |= 1 << tone;
            }
        }
        ZhuyinTones(table)
    }

    pub fn is_empty(&self) -> bool {
        self.0.is_empty()
    }

    /// Whether `text`, read over the leading `syllables` that span `consumed`
    /// symbols, has a character known under its syllable but never with the
    /// tone typed there. The neutral tone depends on the word and is not
    /// asked about, and what the table cannot answer is no contradiction.
    pub fn contradicts(&self, text: &str, syllables: &[Syllable], consumed: usize) -> bool {
        let (mut covered, mut used) = (0, 0);
        while covered < syllables.len() && used < consumed {
            used += syllables[covered].input_len;
            covered += 1;
        }
        if used != consumed || text.chars().count() != covered {
            return false;
        }
        text.chars().zip(syllables).any(|(c, syllable)| {
            let known = self.0.get(&syllable.pinyin).and_then(|row| row.get(&c)).copied().unwrap_or(0);
            (1..=4).contains(&syllable.tone) && known != 0 && known & (1 << syllable.tone) == 0
        })
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::cjk::segment::parse_inventory;

    #[test]
    fn pinyin_syllables_spell_in_bopomofo() {
        for (pinyin, zhuyin) in [
            ("ni", "ㄋㄧ"), ("hao", "ㄏㄠ"), ("zhuang", "ㄓㄨㄤ"), ("zhi", "ㄓ"), ("si", "ㄙ"), ("yi", "ㄧ"), ("weng", "ㄨㄥ"),
            ("yong", "ㄩㄥ"), ("ju", "ㄐㄩ"), ("quan", "ㄑㄩㄢ"), ("lv", "ㄌㄩ"), ("ang", "ㄤ"),
        ] {
            assert_eq!(Some(zhuyin), encode(pinyin).as_deref(), "{pinyin}");
        }
        assert_eq!(None, encode("hm"));
        assert_eq!(None, encode("é"));
    }

    #[test]
    fn every_syllable_of_the_inventory_has_one_spelling_of_its_own() {
        let inventory = parse_inventory(crate::cjk::pinyin::SYLLABLES);
        let mut left: Vec<&String> = inventory.iter().filter(|s| encode(s).is_none()).collect();
        left.sort();
        assert!(left.iter().all(|s| s.chars().all(|c| "hmng".contains(c))), "{left:?}");
        assert_eq!(inventory.len() - left.len(), ZhuyinSyllables::new(&inventory).pinyin.len());
    }

    #[test]
    fn a_tone_mark_belongs_to_the_syllable_before_it() {
        let table = ZhuyinSyllables::new(&["ni", "hao"].map(String::from).into());
        let read = |buffer: &str| -> Vec<(String, usize, u8)> {
            table.segment(buffer).into_iter().map(|s| (s.pinyin, s.input_len, s.tone)).collect()
        };
        assert_eq!(vec![("ni".into(), 3, 3), ("hao".into(), 3, 1)], read("ㄋㄧˇㄏㄠ "));
        assert_eq!(vec![("ni".into(), 2, 0), ("hao".into(), 2, 0)], read("ㄋㄧㄏㄠ"));
        assert!(table.takes_tone("ㄋㄧ") && !table.takes_tone("ㄋㄧˇ") && !table.takes_tone("ㄋ") && !table.takes_tone(""));
    }

    #[test]
    fn the_standard_keyboard_has_every_symbol_once() {
        let symbols: HashSet<char> = (' '..='~').filter(|c| !c.is_ascii_uppercase()).filter_map(standard_key).collect();
        assert!(('ㄅ'..='ㄩ').all(|c| symbols.contains(&c)));
        assert_eq!(41, symbols.len());
        assert_eq!("ㄋㄧˇㄏㄠˇ", "su3cl3".chars().filter_map(standard_key).collect::<String>());
    }

    #[test]
    fn a_character_never_read_with_a_tone_contradicts_it() {
        let table = ZhuyinSyllables::new(&["xi", "ni"].map(String::from).into());
        let tones = ZhuyinTones::bundled();
        let says = |text: &str, buffer: &str| tones.contradicts(text, &table.segment(buffer), buffer.chars().count());
        assert!(says("系", "ㄒㄧ ") && !says("吸", "ㄒㄧ ") && !says("系", "ㄒㄧˋ"));
        // No tone, the neutral one, a character it lacks, or a text that is no
        // character a syllable: no answer.
        assert!(!says("系", "ㄒㄧ") && !says("系", "ㄒㄧ˙") && !says("A", "ㄒㄧ ") && !says("系系", "ㄒㄧ "));
        assert!(ZhuyinTones::parse("# x\nxi9\t西\n1\t西\nxi\nxi1").is_empty());
    }
}
