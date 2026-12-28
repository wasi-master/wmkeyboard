//! Port of PyLexer.kt. Turns source text into tokens, with Python's significant
//! indentation (synthetic INDENT, DEDENT and NEWLINE tokens) and f-strings split
//! into their pieces. Newlines inside (), [] and {} are ignored, and `#` starts
//! a comment. It walks code points, as Python's does: a combining mark or an
//! emoji modifier right after a quote is the string's first character, not
//! part of the quote.

use std::rc::Rc;

use super::error::PyError;
use super::text::{category_abbr, char_is_hex_digit, char_is_letter, char_is_number, parse_swift_double, parse_swift_int, trim_whitespaces};

/// One segment of an f-string as the lexer sees it; the expression stays raw source.
#[derive(Clone, Debug, PartialEq)]
pub(crate) enum FRawPart {
    Lit(String),
    Expr { source: String, conv: Option<String>, spec: Option<Vec<FRawPart>> },
}

#[derive(Clone, Debug, PartialEq)]
pub(crate) enum Tok {
    Int(i64),
    /// An imaginary literal, `2j`: its value.
    Imag(f64),
    /// An int literal past 64 bits.
    Big(Rc<num_bigint::BigInt>),
    Float(f64),
    Str(String),
    /// `b"…"` (an addition to PyMini).
    Bytes(Vec<u8>),
    FString(Vec<FRawPart>),
    Name(Rc<str>),
    /// A literal this interpreter reads but cannot make, kept until it runs:
    /// it raises (kind, message) there, so the rest of the module still loads.
    /// A complex number, an unknown `\N{name}`.
    Invalid(&'static str, String),
    Keyword(&'static str),
    Op(&'static str),
    Newline,
    Indent,
    Dedent,
    Eof,
}

/// A token plus its 1-based source line.
#[derive(Clone, Debug)]
pub(crate) struct Token {
    pub kind: Tok,
    pub line: u32,
}

const KEYWORDS: &[&str] = &[
    "if", "elif", "else", "while", "for", "in", "def", "return", "break", "continue", "pass", "True", "False", "None",
    "and", "or", "not", "lambda", "try", "except", "finally", "raise", "import", "from", "as", "is", "del", "global",
    // Additions to PyMini.
    "class", "with", "nonlocal", "assert", "yield", "async", "await",
];

// Longest first, so `**=` and `//=` beat `**` and `//`.
const MULTI_OPS: &[&str] = &[
    "...", "**=", "//=", "<<=", ">>=", "**", "//", "<<", ">>", "==", "!=", "<=", ">=", "+=", "-=", "*=", "/=", "%=", "&=", "|=", "^=", "@=", "->", ":=",
];
const SINGLE_OPS: &[&str] =
    &["+", "-", "*", "/", "%", "<", ">", "=", "(", ")", ",", ":", ".", "[", "]", "{", "}", "&", "|", "^", "~", ";", "@"];

fn keyword(word: &str) -> Option<&'static str> {
    KEYWORDS.iter().find(|k| **k == word).copied()
}

fn perr(message: impl Into<String>, line: u32) -> PyError {
    PyError::perr(message, line)
}

/// Scan the whole source. Always ends with `Eof`.
pub(crate) fn tokenize(source: &str) -> Result<Vec<Token>, PyError> {
    // A byte order mark some editors write first is not code.
    let source = source.strip_prefix('\u{FEFF}').unwrap_or(source);
    let normalised = source.replace("\r\n", "\n").replace('\r', "\n");
    let chars = code_points(&normalised);
    let mut lexer = Lexer {
        chars: &chars,
        pos: 0,
        line: 1,
        indent_stack: vec![0],
        bracket_depth: 0,
        tokens: Vec::new(),
        at_line_start: true,
        names: std::collections::HashMap::new(),
        deferred: None,
    };
    lexer.run()?;
    Ok(lexer.tokens)
}

struct Lexer<'a> {
    chars: &'a [&'a str],
    pos: usize,
    line: u32,
    indent_stack: Vec<usize>,
    bracket_depth: usize,
    tokens: Vec<Token>,
    at_line_start: bool,
    /// One shared string per identifier, so a name the parser hands the
    /// interpreter in two places is the same pointer: a scope finds it by
    /// address before comparing text.
    names: std::collections::HashMap<String, Rc<str>>,
    /// A string's own error, raised when the string is used: an unknown `\N{name}`.
    deferred: Option<String>,
}

/// Each code point of [s] as its own slice.
fn code_points(s: &str) -> Vec<&str> {
    s.char_indices().map(|(i, c)| &s[i..i + c.len_utf8()]).collect()
}

/// Whether [c] may continue a name past its first character: a letter, a
/// digit, `_`, a combining mark (the vowel signs and virama of Indic
/// scripts), or a zero width joiner or non-joiner.
fn continues_name(c: &str) -> bool {
    if char_is_letter(c) || char_is_number(c) || c == "_" {
        return true;
    }
    let Some(ch) = c.chars().next() else { return false };
    matches!(ch, '\u{200C}' | '\u{200D}') || category_abbr(ch).starts_with('M') || category_abbr(ch) == "Pc"
}

/// Split one placeholder's raw text into expression, `!conversion` and `:spec`.
/// A self-documenting `{x=}` also gives the text it writes before the value.
fn placeholder(body: &str, line: u32) -> Result<(Option<String>, FRawPart), PyError> {
    let chars = code_points(body);
    let mut depth: i64 = 0;
    let mut quote: Option<&str> = None;
    let mut conv: Option<String> = None;
    let mut expr_end = chars.len();
    let mut spec_start: Option<usize> = None;
    let mut i = 0;
    while i < chars.len() {
        let c = chars[i];
        if let Some(q) = quote {
            if c == "\\" {
                i += 2;
                continue;
            }
            if c == q {
                quote = None;
            }
        } else if c == "\"" || c == "'" {
            quote = Some(c);
        } else if c == "{" || c == "[" || c == "(" {
            depth += 1;
        } else if c == "}" || c == "]" || c == ")" {
            depth -= 1;
        } else if depth == 0 && c == "!" && i + 1 < chars.len() && chars[i + 1] != "=" {
            // `!r` or `!s`, but only when it ends the expression.
            let next = chars[i + 1];
            let after = if i + 2 < chars.len() { chars[i + 2] } else { ":" };
            if ((next == "r" || next == "s" || next == "a") && after == ":") || i + 2 == chars.len() {
                conv = Some(next.to_string());
                expr_end = expr_end.min(i);
                i += 2;
                continue;
            }
        } else if depth == 0 && c == ":" {
            expr_end = expr_end.min(i);
            spec_start = Some(i + 1);
            break;
        }
        i += 1;
    }
    let raw = chars[..expr_end.min(chars.len())].concat();
    let mut source = trim_whitespaces(&raw).to_string();
    // `{x=}` and `{x + 1 = }` write the expression as typed, then its repr.
    let mut label = None;
    if let Some(stripped) = source.strip_suffix('=') {
        if !stripped.ends_with(['=', '!', '<', '>']) {
            label = Some(raw.clone());
            source = trim_whitespaces(stripped).to_string();
            if conv.is_none() && spec_start.is_none() {
                conv = Some("r".into());
            }
        }
    }
    if source.is_empty() {
        return Err(perr("empty expression in f-string", line));
    }
    let spec = match spec_start {
        Some(s) => Some(spec_parts(&chars[s.min(chars.len())..].concat(), line)?),
        None => None,
    };
    Ok((label, FRawPart::Expr { source, conv, spec }))
}

/// A format spec can interpolate too, as in `{value:>{width}}`.
fn spec_parts(spec: &str, line: u32) -> Result<Vec<FRawPart>, PyError> {
    let mut parts = Vec::new();
    let mut lit = String::new();
    let chars = code_points(spec);
    let mut i = 0;
    while i < chars.len() {
        if chars[i] == "{" {
            if !lit.is_empty() {
                parts.push(FRawPart::Lit(std::mem::take(&mut lit)));
            }
            let mut depth = 1;
            let mut inner = String::new();
            i += 1;
            while i < chars.len() && depth > 0 {
                if chars[i] == "{" {
                    depth += 1;
                } else if chars[i] == "}" {
                    depth -= 1;
                    if depth == 0 {
                        break;
                    }
                }
                inner.push_str(chars[i]);
                i += 1;
            }
            if i >= chars.len() {
                return Err(perr("unterminated format spec", line));
            }
            i += 1;
            parts.push(placeholder(&inner, line)?.1);
            continue;
        }
        lit.push_str(chars[i]);
        i += 1;
    }
    if !lit.is_empty() {
        parts.push(FRawPart::Lit(lit));
    }
    Ok(parts)
}

impl<'a> Lexer<'a> {
    fn peek(&self, n: usize) -> Option<&'a str> {
        self.chars.get(self.pos + n).copied()
    }

    fn push(&mut self, kind: Tok, line: u32) {
        self.tokens.push(Token { kind, line });
    }

    fn run(&mut self) -> Result<(), PyError> {
        while self.pos < self.chars.len() {
            if self.at_line_start && self.bracket_depth == 0 {
                self.handle_line_start()?;
                if self.pos >= self.chars.len() {
                    break;
                }
            }
            let c = self.chars[self.pos];
            if c == "\n" {
                self.pos += 1;
                self.line += 1;
                if self.bracket_depth == 0 {
                    self.emit_newline();
                    self.at_line_start = true;
                }
                continue;
            }
            if c == " " || c == "\t" {
                self.pos += 1;
                continue;
            }
            if c == "#" {
                while self.pos < self.chars.len() && self.chars[self.pos] != "\n" {
                    self.pos += 1;
                }
                continue;
            }
            // A backslash at end of line joins the next physical line.
            if c == "\\" && self.peek(1) == Some("\n") {
                self.pos += 2;
                self.line += 1;
                continue;
            }
            if let Some(raw) = self.bytes_prefix() {
                self.lex_bytes(raw)?;
                continue;
            }
            if let Some((is_f, raw)) = self.string_prefix() {
                if is_f {
                    self.lex_fstring(raw)?;
                } else {
                    self.lex_string(raw)?;
                }
                continue;
            }
            if c == "\"" || c == "'" {
                self.lex_string(false)?;
                continue;
            }
            if char_is_number(c) || (c == "." && self.peek(1).is_some_and(char_is_number)) {
                self.lex_number()?;
                continue;
            }
            if char_is_letter(c) || c == "_" {
                self.lex_identifier();
                continue;
            }
            self.lex_operator()?;
        }
        // Close out any open indentation, then EOF.
        if self.tokens.last().is_some_and(|t| t.kind != Tok::Newline) {
            self.emit_newline();
        }
        while self.indent_stack.len() > 1 {
            self.indent_stack.pop();
            self.push(Tok::Dedent, self.line);
        }
        self.push(Tok::Eof, self.line);
        Ok(())
    }

    /// Recognise a `f"…"` / `r'…'` / `rf"…"` prefix and consume it: (fstring, raw).
    fn string_prefix(&mut self) -> Option<(bool, bool)> {
        let mut n = 0;
        let mut is_f = false;
        let mut is_r = false;
        while let Some(c) = self.peek(n) {
            if !matches!(c, "f" | "F" | "r" | "R") || n >= 2 {
                break;
            }
            if c == "f" || c == "F" {
                if is_f {
                    return None;
                }
                is_f = true;
            } else {
                if is_r {
                    return None;
                }
                is_r = true;
            }
            n += 1;
        }
        let quote = self.peek(n);
        let is_quote = |q: Option<&str>| q == Some("\"") || q == Some("'");
        // `u"…"`, Python 2's unicode prefix, which Python 3 keeps and ignores.
        if n == 0 && matches!(self.peek(0), Some("u" | "U")) && is_quote(self.peek(1)) {
            self.pos += 1;
            return Some((false, false));
        }
        if n == 0 || !is_quote(quote) {
            return None;
        }
        self.pos += n;
        Some((is_f, is_r))
    }

    /// Recognise a `b"…"` / `rb'…'` / `br"…"` prefix and consume it: raw or not.
    fn bytes_prefix(&mut self) -> Option<bool> {
        let (a, b, c) = (self.peek(0), self.peek(1), self.peek(2));
        let quote = |q: Option<&str>| q == Some("\"") || q == Some("'");
        let is_b = |x: Option<&str>| x == Some("b") || x == Some("B");
        let is_r = |x: Option<&str>| x == Some("r") || x == Some("R");
        if is_b(a) && quote(b) {
            self.pos += 1;
            return Some(false);
        }
        if ((is_b(a) && is_r(b)) || (is_r(a) && is_b(b))) && quote(c) {
            self.pos += 2;
            return Some(true);
        }
        None
    }

    /// A bytes literal: ASCII characters, and outside a raw one the escapes
    /// `\n \t \r \0 \\ \' \" \xHH`.
    fn lex_bytes(&mut self, raw: bool) -> Result<(), PyError> {
        let start_line = self.line;
        let (quote, length) = self.open_string();
        let mut out = Vec::new();
        while self.pos < self.chars.len() {
            let c = self.chars[self.pos];
            if c == "\\" && !raw && self.peek(1) == Some("x") {
                let hex: String = [self.peek(2), self.peek(3)].iter().flatten().copied().collect();
                match u8::from_str_radix(&hex, 16) {
                    Ok(v) if hex.len() == 2 => {
                        out.push(v);
                        self.pos += 4;
                        continue;
                    }
                    _ => return Err(perr("invalid \\x escape in a bytes literal", self.line)),
                }
            }
            if c == "\\" && !raw && self.peek(1) == Some("N") {
                // Not an escape in bytes: Python keeps it as written.
                out.extend_from_slice(b"\\N");
                self.pos += 2;
                continue;
            }
            if c == "\\" {
                out.extend_from_slice(self.scan_escape(raw)?.as_bytes());
                continue;
            }
            if self.closes_string(quote, length) {
                self.pos += length;
                self.push(Tok::Bytes(out), start_line);
                return Ok(());
            }
            if c == "\n" {
                if length != 3 {
                    return Err(perr("unterminated bytes literal", start_line));
                }
                self.line += 1;
            }
            if !c.is_ascii() {
                return Err(perr("bytes can only contain ASCII characters", self.line));
            }
            out.extend_from_slice(c.as_bytes());
            self.pos += 1;
        }
        Err(perr("unterminated bytes literal", start_line))
    }

    fn handle_line_start(&mut self) -> Result<(), PyError> {
        let mut width = 0;
        while self.pos < self.chars.len() {
            let c = self.chars[self.pos];
            if c == " " {
                width += 1;
                self.pos += 1;
            } else if c == "\t" {
                width += 8 - (width % 8);
                self.pos += 1;
            } else {
                break;
            }
        }
        // Blank or comment-only line: not significant for indentation.
        if self.pos >= self.chars.len() || self.chars[self.pos] == "\n" || self.chars[self.pos] == "#" {
            self.at_line_start = false;
            return Ok(());
        }
        self.at_line_start = false;
        let current = *self.indent_stack.last().unwrap();
        if width > current {
            self.indent_stack.push(width);
            self.push(Tok::Indent, self.line);
        } else if width < current {
            while !self.indent_stack.is_empty() && width < *self.indent_stack.last().unwrap() {
                self.indent_stack.pop();
                self.push(Tok::Dedent, self.line);
            }
            if self.indent_stack.last() != Some(&width) {
                return Err(perr("inconsistent indentation", self.line));
            }
        }
        Ok(())
    }

    fn emit_newline(&mut self) {
        // Collapse runs of blank lines into a single logical NEWLINE.
        match self.tokens.last() {
            None => {}
            Some(t) if t.kind == Tok::Newline || t.kind == Tok::Indent => {}
            Some(_) => self.push(Tok::Newline, self.line),
        }
    }

    fn lex_number(&mut self) -> Result<(), PyError> {
        // Base-prefixed integers: 0x1f, 0o17, 0b1010.
        if self.chars[self.pos] == "0" {
            if let Some(p) = self.peek(1) {
                if matches!(p, "x" | "X" | "o" | "O" | "b" | "B") {
                    let radix = match p {
                        "x" | "X" => 16,
                        "o" | "O" => 8,
                        _ => 2,
                    };
                    self.pos += 2;
                    let mut digits = String::new();
                    while self.pos < self.chars.len()
                        && (char_is_hex_digit(self.chars[self.pos]) || self.chars[self.pos] == "_")
                    {
                        if self.chars[self.pos] != "_" {
                            digits.push_str(self.chars[self.pos]);
                        }
                        self.pos += 1;
                    }
                    if digits.is_empty() || !digits.chars().all(|c| c.is_digit(radix)) {
                        return Err(perr("invalid number", self.line));
                    }
                    match parse_swift_int(&digits, radix) {
                        Some(v) => self.push(Tok::Int(v), self.line),
                        None => match num_bigint::BigInt::parse_bytes(digits.as_bytes(), radix) {
                            Some(b) => self.push(Tok::Big(Rc::new(b)), self.line),
                            None => return Err(perr("invalid number", self.line)),
                        },
                    }
                    return Ok(());
                }
            }
        }
        let mut s = String::new();
        let mut is_double = false;
        while self.pos < self.chars.len() {
            let c = self.chars[self.pos];
            if char_is_number(c) {
                s.push_str(c);
                self.pos += 1;
            } else if c == "_" {
                self.pos += 1;
            } else if c == "." {
                if is_double {
                    break;
                }
                is_double = true;
                s.push_str(c);
                self.pos += 1;
            } else if c == "e" || c == "E" {
                // Only an exponent when a digit or sign follows.
                let next = self.peek(1);
                let signed = next == Some("+") || next == Some("-");
                let ok = next.is_some_and(char_is_number) || (signed && self.peek(2).is_some_and(char_is_number));
                if !ok {
                    break;
                }
                is_double = true;
                s.push_str(c);
                self.pos += 1;
                if signed {
                    s.push_str(self.chars[self.pos]);
                    self.pos += 1;
                }
            } else {
                break;
            }
        }
        if matches!(self.chars.get(self.pos), Some(&"j") | Some(&"J")) {
            self.pos += 1;
            let v = if s.is_empty() { 0.0 } else { parse_swift_double(&s).ok_or_else(|| perr(format!("invalid number '{s}j'"), self.line))? };
            self.push(Tok::Imag(v), self.line);
            return Ok(());
        }
        if is_double {
            let d = parse_swift_double(&s).ok_or_else(|| perr(format!("invalid number '{s}'"), self.line))?;
            self.push(Tok::Float(d), self.line);
        } else if let Some(i) = parse_swift_int(&s, 10) {
            self.push(Tok::Int(i), self.line);
        } else if let Some(b) = s.bytes().all(|c| c.is_ascii_digit()).then(|| num_bigint::BigInt::parse_bytes(s.as_bytes(), 10)).flatten() {
            self.push(Tok::Big(Rc::new(b)), self.line);
        } else {
            let d = parse_swift_double(&s).ok_or_else(|| perr(format!("invalid number '{s}'"), self.line))?;
            self.push(Tok::Float(d), self.line);
        }
        Ok(())
    }

    /// Consume a single quote or a matching triple-quote delimiter: (quote, length).
    fn open_string(&mut self) -> (&'a str, usize) {
        let quote = self.chars[self.pos];
        let length = if self.peek(1) == Some(quote) && self.peek(2) == Some(quote) { 3 } else { 1 };
        self.pos += length;
        (quote, length)
    }

    fn closes_string(&self, quote: &str, length: usize) -> bool {
        self.chars[self.pos] == quote && (length == 1 || (self.peek(1) == Some(quote) && self.peek(2) == Some(quote)))
    }

    /// A backslash followed by a newline joins lines without adding text. In a raw
    /// string the backslash and the character after it are both kept.
    fn scan_escape(&mut self, raw: bool) -> Result<String, PyError> {
        self.pos += 1;
        if self.pos >= self.chars.len() {
            return Ok(if raw { "\\".into() } else { String::new() });
        }
        let c = self.chars[self.pos];
        self.pos += 1;
        if c == "\n" {
            self.line += 1;
            return Ok(if raw { "\\\n".into() } else { String::new() });
        }
        if raw {
            return Ok(format!("\\{c}"));
        }
        // `\N{EM DASH}`: a character by its name, from the names this
        // interpreter carries. An unknown one is the string's error when it runs.
        if c == "N" && self.chars.get(self.pos) == Some(&"{") {
            let name: String = self.chars[self.pos + 1..].iter().take_while(|c| **c != "}" && **c != "\n").copied().collect();
            let closed = self.chars.get(self.pos + 1 + code_points(&name).len()) == Some(&"}");
            if !closed {
                return Err(perr("malformed \\N character escape", self.line));
            }
            self.pos += code_points(&name).len() + 2;
            return Ok(match super::charnames::lookup(&name) {
                Some(ch) => ch.to_string(),
                None => {
                    self.deferred.get_or_insert(format!("unknown Unicode character name '{name}' in \\N{{...}}: write the character itself or its \\u escape"));
                    String::new()
                }
            });
        }
        // Unrecognised escapes keep the backslash, as Python does, so ¯\_(ツ)_/¯ survives.
        Ok(match c {
            "n" => "\n".into(),
            "t" => "\t".into(),
            "r" => "\r".into(),
            "\\" => "\\".into(),
            "'" => "'".into(),
            "\"" => "\"".into(),
            "a" => "\u{07}".into(),
            "b" => "\u{08}".into(),
            "f" => "\u{0c}".into(),
            "v" => "\u{0b}".into(),
            // \xNN, \uNNNN and \UNNNNNNNN; written wrong, they stay as written.
            "x" | "u" | "U" => {
                let digits = match c {
                    "x" => 2,
                    "u" => 4,
                    _ => 8,
                };
                match self.hex_scalar(digits) {
                    Some(ch) => ch.to_string(),
                    None => format!("\\{c}"),
                }
            }
            // Octal: \0, \12, \101 (at most three digits).
            _ if c.len() == 1 && ("0".."8").contains(&c) => {
                let mut value = c.as_bytes()[0] as u32 - b'0' as u32;
                for _ in 0..2 {
                    match self.chars.get(self.pos) {
                        Some(d) if d.len() == 1 && ("0".."8").contains(d) => {
                            value = value * 8 + (d.as_bytes()[0] - b'0') as u32;
                            self.pos += 1;
                        }
                        _ => break,
                    }
                }
                char::from_u32(value).map(String::from).unwrap_or_default()
            }
            _ => format!("\\{c}"),
        })
    }

    /// The character [digits] hex digits after the escape letter name, past them.
    fn hex_scalar(&mut self, digits: usize) -> Option<char> {
        let mut value = 0u32;
        for i in 0..digits {
            let d = self.chars.get(self.pos + i)?;
            if d.len() != 1 {
                return None;
            }
            value = value * 16 + (d.as_bytes()[0] as char).to_digit(16)?;
        }
        let ch = char::from_u32(value)?;
        self.pos += digits;
        Some(ch)
    }

    fn lex_string(&mut self, raw: bool) -> Result<(), PyError> {
        let start_line = self.line;
        let (quote, length) = self.open_string();
        let mut s = String::new();
        while self.pos < self.chars.len() {
            let c = self.chars[self.pos];
            if c == "\\" {
                s.push_str(&self.scan_escape(raw)?);
            } else if self.closes_string(quote, length) {
                self.pos += length;
                match self.deferred.take() {
                    Some(message) => self.push(Tok::Invalid("SyntaxError", message), start_line),
                    None => self.push(Tok::Str(s), start_line),
                }
                return Ok(());
            } else {
                if c == "\n" {
                    if length != 3 {
                        return Err(perr("unterminated string", start_line));
                    }
                    self.line += 1;
                }
                s.push_str(c);
                self.pos += 1;
            }
        }
        Err(perr("unterminated string", start_line))
    }

    /// Lex `f"..."` into literal runs and `{expr!conv:spec}` placeholders.
    fn lex_fstring(&mut self, raw: bool) -> Result<(), PyError> {
        let start_line = self.line;
        let (quote, length) = self.open_string();
        let mut parts = Vec::new();
        let mut lit = String::new();
        while self.pos < self.chars.len() {
            let c = self.chars[self.pos];
            // A backslash before a brace stays a backslash, and the brace opens
            // or closes a field as usual: rf"\{name}" is a backslash then name.
            if c == "\\" && matches!(self.peek(1), Some("{") | Some("}")) {
                lit.push('\\');
                self.pos += 1;
                continue;
            }
            if c == "\\" {
                lit.push_str(&self.scan_escape(raw)?);
                continue;
            }
            if self.closes_string(quote, length) {
                self.pos += length;
                if !lit.is_empty() {
                    parts.push(FRawPart::Lit(lit));
                }
                match self.deferred.take() {
                    Some(message) => self.push(Tok::Invalid("SyntaxError", message), start_line),
                    None => self.push(Tok::FString(parts), start_line),
                }
                return Ok(());
            }
            if c == "{" {
                if self.peek(1) == Some("{") {
                    lit.push('{');
                    self.pos += 2;
                    continue;
                }
                if !lit.is_empty() {
                    parts.push(FRawPart::Lit(std::mem::take(&mut lit)));
                }
                self.pos += 1;
                let body = self.scan_placeholder()?;
                let (label, part) = placeholder(&body, self.line)?;
                if let Some(label) = label {
                    parts.push(FRawPart::Lit(label));
                }
                parts.push(part);
                continue;
            }
            if c == "}" {
                if self.peek(1) == Some("}") {
                    lit.push('}');
                    self.pos += 2;
                    continue;
                }
                return Err(perr("single '}' in f-string", self.line));
            }
            if c == "\n" {
                if length != 3 {
                    return Err(perr("unterminated string", start_line));
                }
                self.line += 1;
            }
            lit.push_str(c);
            self.pos += 1;
        }
        Err(perr("unterminated string", start_line))
    }

    /// Read the raw text of one `{...}` placeholder, minding nesting and quotes.
    fn scan_placeholder(&mut self) -> Result<String, PyError> {
        let mut src = String::new();
        let mut depth = 1;
        let mut quote: Option<&str> = None;
        while self.pos < self.chars.len() {
            let c = self.chars[self.pos];
            if c == "\n" {
                self.line += 1;
            }
            if let Some(q) = quote {
                if c == "\\" {
                    src.push_str(c);
                    self.pos += 1;
                    if self.pos < self.chars.len() {
                        src.push_str(self.chars[self.pos]);
                        self.pos += 1;
                    }
                    continue;
                }
                if c == q {
                    quote = None;
                }
            } else if c == "\"" || c == "'" {
                quote = Some(c);
            } else if c == "{" || c == "[" || c == "(" {
                depth += 1;
            } else if c == "]" || c == ")" {
                depth -= 1;
            } else if c == "}" {
                depth -= 1;
                if depth == 0 {
                    self.pos += 1;
                    return Ok(src);
                }
            }
            src.push_str(c);
            self.pos += 1;
        }
        Err(perr("unterminated f-string expression", self.line))
    }

    fn lex_identifier(&mut self) {
        let mut s = String::new();
        while self.pos < self.chars.len() {
            let c = self.chars[self.pos];
            if continues_name(c) {
                s.push_str(c);
                self.pos += 1;
            } else {
                break;
            }
        }
        let kind = match keyword(&s) {
            Some(k) => Tok::Keyword(k),
            None => Tok::Name(match self.names.get(&s) {
                Some(n) => n.clone(),
                None => {
                    let n: Rc<str> = Rc::from(s.as_str());
                    self.names.insert(s, n.clone());
                    n
                }
            }),
        };
        self.push(kind, self.line);
    }

    fn lex_operator(&mut self) -> Result<(), PyError> {
        for width in [3, 2] {
            if self.pos + width > self.chars.len() {
                continue;
            }
            // Compared in place: most operators are one character, and they are a good part of any source.
            let slice = &self.chars[self.pos..self.pos + width];
            let spells = |o: &&&str| o.len() == width && o.bytes().zip(slice).all(|(b, c)| c.as_bytes() == [b]);
            if let Some(o) = MULTI_OPS.iter().find(spells).copied() {
                self.push(Tok::Op(o), self.line);
                self.pos += width;
                return Ok(());
            }
        }
        let c = self.chars[self.pos];
        let Some(o) = SINGLE_OPS.iter().find(|k| **k == c).copied() else {
            return Err(perr(format!("unexpected character '{c}'"), self.line));
        };
        match c {
            "(" | "[" | "{" => self.bracket_depth += 1,
            ")" | "]" | "}" => self.bracket_depth = self.bracket_depth.saturating_sub(1),
            _ => {}
        }
        self.push(Tok::Op(o), self.line);
        self.pos += 1;
        Ok(())
    }
}
