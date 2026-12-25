//! Shape methods: a character by how it is written, not how it is read. A
//! table of code to Hanzi, for 笔画 (stroke order, the digits 1 to 5), 倉頡
//! Cangjie (radicals, the letters a to y) and Wubi 86 (components, a to y),
//! and the keys each of them is typed with. The Kotlin `CodeTableDictionary`
//! with `StrokeComposer`, `CangjieComposer` and `WubiComposer`.
//!
//! The tables are packs the user downloads, `code<TAB>hanzi<TAB>count` a
//! line, handed in as text at run time. An empty one offers nothing.

/// A code table, kept sorted by code so a prefix is one contiguous range.
/// A `.` in a pattern is any one code character, which costs a full scan.
#[derive(Clone, Debug, Default)]
pub struct CodeTable {
    rows: Vec<Row>,
}

#[derive(Clone, Debug)]
struct Row {
    code: Box<str>,
    word: Box<str>,
    count: i32,
}

/// How many characters a code offers.
pub const LIMIT: usize = 24;
/// The longest Wubi code; a key past it starts the next one.
pub const WUBI_CODE: usize = 4;
const CANGJIE_CODE: usize = 5;

impl CodeTable {
    /// A stroke pack. Rows whose code no key can type are dropped, here and in
    /// the other two.
    pub fn stroke(text: &str) -> CodeTable {
        CodeTable::parse(text, |code| code.bytes().all(|c| (b'1'..=b'5').contains(&c)))
    }

    /// A Cangjie pack, which serves Quick as well.
    pub fn cangjie(text: &str) -> CodeTable {
        CodeTable::parse(text, |code| code.len() <= CANGJIE_CODE && letters(code))
    }

    /// A Wubi 86 pack. `z` is a wildcard, typed only.
    pub fn wubi(text: &str) -> CodeTable {
        CodeTable::parse(text, |code| code.len() <= WUBI_CODE && letters(code))
    }

    fn parse(text: &str, valid: impl Fn(&str) -> bool) -> CodeTable {
        let mut rows = Vec::new();
        for line in text.lines().map(str::trim) {
            if line.is_empty() || line.starts_with('#') {
                continue;
            }
            let mut parts = line.split('\t').map(str::trim);
            let (Some(code), Some(word)) = (parts.next(), parts.next()) else {
                continue;
            };
            if code.is_empty() || word.is_empty() || !valid(code) {
                continue;
            }
            let count = parts.next().and_then(|n| n.parse().ok()).unwrap_or(0);
            rows.push(Row { code: code.into(), word: word.into(), count });
        }
        rows.sort_by(|a, b| a.code.cmp(&b.code));
        CodeTable { rows }
    }

    pub fn is_empty(&self) -> bool {
        self.rows.is_empty()
    }

    /// Characters whose code starts with `pattern`, those it spells in full
    /// first and then the commonest. A code is a whole spelling and not the
    /// start of a word: by count alone 二 (`11`, and rare) came 271st under
    /// its own code.
    pub fn candidates(&self, pattern: &str, limit: usize) -> Vec<String> {
        if pattern.is_empty() {
            return Vec::new();
        }
        let hits: Vec<&Row> = if pattern.contains('.') {
            self.rows.iter().filter(|row| matches(&row.code, pattern)).collect()
        } else {
            self.starting(pattern).iter().collect()
        };
        ranked(hits, limit, |row| row.code.len() == pattern.len())
    }

    /// Characters whose code starts with `first` and ends with `last`: Quick
    /// (速成), which types only those two radicals. A code of one letter is
    /// both.
    pub fn quick(&self, first: char, last: char, limit: usize) -> Vec<String> {
        let bucket = self.starting(first.encode_utf8(&mut [0; 4]));
        ranked(bucket.iter().filter(|row| row.code.ends_with(last)).collect(), limit, |_| false)
    }

    fn starting(&self, prefix: &str) -> &[Row] {
        let from = self.rows.partition_point(|row| *row.code < *prefix);
        let rest = &self.rows[from..];
        &rest[..rest.partition_point(|row| row.code.starts_with(prefix))]
    }
}

fn letters(code: &str) -> bool {
    code.bytes().all(|c| (b'a'..=b'y').contains(&c))
}

fn matches(code: &str, pattern: &str) -> bool {
    code.len() >= pattern.len() && pattern.bytes().zip(code.bytes()).all(|(p, c)| p == b'.' || p == c)
}

fn ranked(mut hits: Vec<&Row>, limit: usize, exact: impl Fn(&Row) -> bool) -> Vec<String> {
    hits.sort_by_key(|row| (!exact(row), std::cmp::Reverse(row.count)));
    let mut out: Vec<String> = Vec::new();
    for row in hits {
        if out.len() >= limit {
            break;
        }
        if !out.iter().any(|word| **word == *row.word) {
            out.push(row.word.to_string());
        }
    }
    out
}

// ---- Keys ----

const STROKES: [char; 5] = ['一', '丨', '丿', '丶', '乙'];

/// The stroke `key` types as a code character: h s p n z, the digits 1 to 5
/// or the stroke itself, and `*` or `?` for one the writer is unsure of (`.`).
pub fn stroke_code(key: char) -> Option<char> {
    Some(match key.to_ascii_lowercase() {
        'h' | '1' | '一' => '1',
        's' | '2' | '丨' => '2',
        'p' | '3' | '丿' => '3',
        'n' | '4' | '丶' => '4',
        'z' | '5' | '乙' => '5',
        '*' | '?' | '＊' => '.',
        _ => return None,
    })
}

pub fn stroke_pattern(buffer: &str) -> String {
    buffer.chars().filter_map(stroke_code).collect()
}

/// The strokes typed, as the composing text shows them.
pub fn stroke_glyphs(buffer: &str) -> String {
    let glyph = |c: char| c.to_digit(10).and_then(|d| STROKES.get(d as usize - 1)).copied().unwrap_or('＊');
    stroke_pattern(buffer).chars().map(glyph).collect()
}

/// The radical on each Cangjie key, a to y.
const RADICALS: [char; 25] = [
    '日', '月', '金', '木', '水', '火', '土', '竹', '戈', '十', '大', '中', '一', '弓', '人', '心', '手', '口', '尸', '廿',
    '山', '女', '田', '難', '卜',
];

/// The code letters of a Cangjie `buffer`, whose keys are letters or the
/// radicals themselves.
pub fn cangjie_pattern(buffer: &str) -> String {
    let letter = |c: char| match c.to_ascii_lowercase() {
        c @ 'a'..='y' => Some(c),
        c => RADICALS.iter().position(|&r| r == c).map(|i| (b'a' + i as u8) as char),
    };
    buffer.chars().filter_map(letter).collect()
}

/// The radicals typed, as the composing text shows them.
pub fn cangjie_glyphs(buffer: &str) -> String {
    cangjie_pattern(buffer).bytes().map(|c| RADICALS[usize::from(c - b'a')]).collect()
}

/// A Wubi `buffer` as a pattern, `z` standing for any component.
pub fn wubi_pattern(buffer: &str) -> String {
    wubi_letters(buffer).replace('z', ".")
}

pub fn wubi_letters(buffer: &str) -> String {
    buffer.chars().map(|c| c.to_ascii_lowercase()).filter(char::is_ascii_lowercase).collect()
}

#[cfg(test)]
mod tests {
    use super::*;

    fn stroke() -> CodeTable {
        CodeTable::stroke("1\tA\t10\n12\tB\t30\n121\tC\t20\n1234\tD\t5\n2\tE\t100\n19\tX\t1\n")
    }

    fn cangjie() -> CodeTable {
        CodeTable::cangjie("a\tA\t50\nab\tAB\t80\nadb\tADB\t30\nadeb\tADEB\t10\nac\tAC\t60\nbd\tBD\t40\naz\tX\t1\nabcdef\tY\t1\n")
    }

    #[test]
    fn an_exact_code_leads_and_the_commonest_follow() {
        let t = stroke();
        assert_eq!(vec!["A", "B", "C", "D"], t.candidates("1", LIMIT));
        assert_eq!(vec!["B", "C", "D"], t.candidates("12", LIMIT));
        assert_eq!(vec!["E"], t.candidates("2", LIMIT));
        assert!(t.candidates("5", LIMIT).is_empty() && t.candidates("", LIMIT).is_empty());
        let rare = CodeTable::stroke("11\t二\t79\n1134\t天\t954\n112\t于\t947\n1132\t开\t922\n");
        assert_eq!("二", rare.candidates("11", LIMIT)[0]);
        assert_eq!(vec!["天", "于", "开", "二"], rare.candidates("1", LIMIT));
        assert_eq!(2, rare.candidates("1", 2).len());
        let c = cangjie();
        assert_eq!(vec!["A", "AB", "AC", "ADB", "ADEB"], c.candidates("a", LIMIT));
        assert_eq!(vec!["ADB", "ADEB"], c.candidates("ad", LIMIT));
        // z carries no radical, and six letters are no Cangjie code.
        assert_eq!(vec!["AB"], c.candidates("ab", LIMIT));
    }

    #[test]
    fn a_wildcard_is_any_one_stroke() {
        assert_eq!(vec!["B", "C", "D"], stroke().candidates("1.", LIMIT));
        assert_eq!("1.", stroke_pattern("H*"));
        assert_eq!("一＊", stroke_glyphs("1*"));
        assert_eq!("一丨丿丶乙", stroke_glyphs("hspnz"));
        assert_eq!("12", stroke_pattern("一丨é"));
    }

    #[test]
    fn quick_takes_the_first_and_last_radical() {
        let c = cangjie();
        assert_eq!(vec!["AB", "ADB", "ADEB"], c.quick('a', 'b', LIMIT));
        assert_eq!(vec!["AC"], c.quick('a', 'c', LIMIT));
        assert_eq!(vec!["A"], c.quick('a', 'a', LIMIT));
        assert!(c.quick('c', 'a', LIMIT).is_empty() && c.quick('é', 'a', LIMIT).is_empty());
    }

    #[test]
    fn cangjie_reads_letters_and_radicals_alike() {
        assert_eq!("ad", cangjie_pattern("日木"));
        assert_eq!("日木", cangjie_glyphs("aD"));
        assert_eq!("卜", cangjie_glyphs("yz1"));
    }
}
