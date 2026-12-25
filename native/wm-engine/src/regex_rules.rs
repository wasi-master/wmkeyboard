//! jquery.ime input methods: Wikimedia's transliteration engine, whose rule
//! files cover several hundred methods (Nepali, Sanskrit and Hindi
//! transliteration, Malayalam's Swanalekha, Odia's Lekhani, Telugu's
//! KaChaTaThaPa). The Kotlin `RegexRules`, `JqueryImeFiles` and
//! `RegexMethodComposer`.
//!
//! A method is an ordered list of rules: an expression over the text just
//! before the cursor with the key appended, an optional one over the keys
//! typed just before, and a replacement. On every key the first rule whose
//! expressions both match at the end rewrites that tail. That is all the
//! engine does, and doing exactly that, rule order included, is what makes a
//! method type here as it types on Wikipedia: `k` writes क्, `a` after it
//! makes that क, and `h` after क् makes it ख्.
//!
//! The rule files are data, handed in as text at run time; no script runs. A
//! rule whose expression [`Regex`] cannot read is left out and counted, since
//! a method with one rule fewer still types.

use std::collections::HashSet;

/// No real method looks further back; a file asking for more is wrong.
const MAX_KEY_LENGTH: usize = 64;
/// What a sign key is tried after: nothing, a consonant, a vowel.
const PROBES: [&str; 5] = ["", "k", "a", "ka", "n"];

struct Rule {
    source: String,
    input: Regex,
    context: Option<Regex>,
    replacement: Vec<char>,
}

/// One method, ready to type with.
pub struct RegexRules {
    pub id: String,
    pub name: String,
    pub description: String,
    pub author: String,
    pub license: String,
    /// How many characters before the cursor a rule may see.
    pub max_key_length: usize,
    /// How many earlier keys a rule's context may see.
    pub context_length: usize,
    /// Rules in the file that could not be read.
    pub skipped: usize,
    rules: Vec<Rule>,
    keys: HashSet<char>,
    script_chars: HashSet<char>,
    types_script: bool,
}

/// Whether `text` looks like a rule file, in either format.
pub fn looks(text: &str) -> bool {
    (text.contains("$.ime.register") && text.contains("patterns"))
        || (text.contains("<inputmethod") && text.contains("<pattern"))
}

impl RegexRules {
    /// Reads a method out of Wikimedia's own `.js` rule file, or the XML that
    /// Indic Keyboard converted them to. The script is a fixed shape, an
    /// object of strings and numbers handed to `$.ime.register`, and only that
    /// object is read; a file that builds its rules in code is refused.
    pub fn parse(text: &str) -> Option<RegexRules> {
        let file = if text.contains("<inputmethod") { read_xml(text) } else { read_js(text) }?;
        let mut rules = Vec::new();
        let (mut skipped, mut needed) = (0, 0);
        for (input, context, replacement) in file.rules {
            let source = input + "$";
            let compiled = Regex::parse(&source);
            // A file can declare less history than its own rules read:
            // Nepali's says 1 while `([क-ह]़?)्a` needs three characters before
            // the key. The rules are the better witness.
            needed = needed.max(compiled.as_ref().map_or(0, Regex::longest));
            let context = context.map(|c| Regex::parse(&(c + "$")));
            match (compiled, context) {
                (None, _) | (_, Some(None)) => skipped += 1,
                (Some(input), context) => rules.push(Rule {
                    source,
                    input,
                    context: context.flatten(),
                    replacement: replacement.chars().collect(),
                }),
            }
        }
        if rules.is_empty() {
            return None;
        }
        let mut out = RegexRules {
            name: if file.name.trim().is_empty() { file.id.clone() } else { file.name },
            id: file.id,
            description: file.description,
            author: file.author,
            license: file.license,
            max_key_length: file.max_key_length.max(needed.saturating_sub(1)).clamp(1, MAX_KEY_LENGTH),
            context_length: file.context_length.min(MAX_KEY_LENGTH),
            skipped,
            types_script: types_script(&rules),
            script_chars: rules.iter().flat_map(|r| r.source.chars()).filter(|c| !c.is_ascii()).collect(),
            rules,
            keys: HashSet::new(),
        };
        out.keys = out.sign_keys();
        Some(out)
    }

    /// How many rules the method has.
    pub fn len(&self) -> usize {
        self.rules.len()
    }

    pub fn is_empty(&self) -> bool {
        self.rules.is_empty()
    }

    /// What one key does: `input` is the text's last
    /// [`max_key_length`](Self::max_key_length) characters with the key after
    /// them, `context` the keys typed before it. None when no rule fires and
    /// the key types itself.
    pub fn transliterate(&self, input: &str, context: &str) -> Option<String> {
        let input: Vec<char> = input.chars().collect();
        let context: Vec<char> = context.chars().collect();
        self.fire(&input, &context).map(String::from_iter)
    }

    fn fire(&self, input: &[char], context: &[char]) -> Option<Vec<char>> {
        self.rules.iter().find_map(|rule| {
            let found = rule.input.find(input)?;
            if rule.context.as_ref().is_some_and(|c| c.find(context).is_none()) {
                return None;
            }
            Some(replace(&found, input, &rule.replacement))
        })
    }

    /// `keys` typed one after another into an empty field, and what it then
    /// holds: the word being typed, whose keys are kept so that a Backspace
    /// takes back one key and not one letter of the output.
    pub fn run(&self, keys: &str) -> String {
        let mut out: Vec<char> = Vec::new();
        let mut context: Vec<char> = Vec::new();
        for key in keys.chars() {
            let start = out.len().saturating_sub(self.max_key_length);
            let mut input = out.split_off(start);
            input.push(key);
            out.extend(self.fire(&input, &context).unwrap_or(input));
            context.push(key);
            context.drain(..context.len().saturating_sub(self.context_length));
        }
        out.into_iter().collect()
    }

    /// The word as it closes. On a web page the space is a key like any
    /// other, and some methods have a rule for it: Hindi drops the virama a
    /// word was left with, so `agar` is अगर् until the space makes it अगर.
    /// Kept only when the space came out as one, with what it did before it.
    pub fn finish(&self, keys: &str) -> String {
        let mut closed = self.run(&format!("{keys} "));
        if closed.ends_with(' ') {
            closed.pop();
            return closed;
        }
        self.run(keys)
    }

    /// The characters besides letters and digits that the rules read as keys:
    /// `\` to escape, a backtick or `~` for a virama, `.` for a danda.
    pub fn keys(&self) -> &HashSet<char> {
        &self.keys
    }

    /// The characters past ASCII that the rules name.
    pub fn script_chars(&self) -> &HashSet<char> {
        &self.script_chars
    }

    /// Whether the keys are the script's own letters and not roman ones, as
    /// KaChaTaThaPa's are: most rules end on a character past ASCII.
    pub fn types_script(&self) -> bool {
        self.types_script
    }

    /// Whether `c`, no letter or digit, goes into the word being typed.
    pub fn buffers_char(&self, c: char) -> bool {
        self.keys.contains(&c) || (self.types_script && self.script_chars.contains(&c))
    }

    fn sign_keys(&self) -> HashSet<char> {
        let signs = self.rules.iter().flat_map(|r| r.source.chars()).filter(char::is_ascii_punctuation);
        let candidates: HashSet<char> = signs.collect();
        let mut found: HashSet<char> =
            candidates.iter().copied().filter(|&c| PROBES.iter().any(|prefix| self.reads(prefix, c))).collect();
        if self.types_script {
            for rule in &self.rules {
                self.signs_between_letters(&rule.source, &candidates, &mut found);
            }
        }
        found
    }

    /// A sign a script-keyed method reads between its letters: the rule's own
    /// letters on either side of it, typed with it between them, lose it.
    /// KaChaTaThaPa's `అ'` is ఆ. A full stop after మ్ turns that into ం but
    /// stays a full stop, so it ends the word like any other.
    fn signs_between_letters(&self, source: &str, candidates: &HashSet<char>, found: &mut HashSet<char>) {
        let source: Vec<char> = source.chars().collect();
        let script = |c: &&char| !c.is_ascii();
        for (i, &c) in source.iter().enumerate() {
            if !candidates.contains(&c) || found.contains(&c) {
                continue;
            }
            let before: Vec<char> = source[..i].iter().rev().skip_while(|c| c.is_ascii()).take_while(script).copied().collect();
            if before.is_empty() {
                continue;
            }
            let after = source[i + 1..].iter().skip_while(|c| c.is_ascii()).take_while(script);
            let typed: String = before.iter().rev().chain([&c]).chain(after).collect();
            if !self.run(&typed).contains(c) {
                found.insert(c);
            }
        }
    }

    fn reads(&self, prefix: &str, key: char) -> bool {
        let last = |text: &str, n: usize| -> Vec<char> { text.chars().skip(text.chars().count().saturating_sub(n)).collect() };
        let mut input = last(&self.run(prefix), self.max_key_length);
        input.push(key);
        self.fire(&input, &last(prefix, self.context_length)).is_some()
    }
}

/// Whether most rules end on a character past ASCII, where a roman method's
/// end on the letter just typed.
fn types_script(rules: &[Rule]) -> bool {
    let (mut script, mut roman) = (0, 0);
    for rule in rules {
        // Syntax a pattern can end on after its last literal.
        match rule.source.chars().rev().find(|c| !")]?*+}|$".contains(*c)) {
            Some(c) if !c.is_ascii() => script += 1,
            Some(c) if c.is_ascii_alphabetic() => roman += 1,
            _ => {}
        }
    }
    script > roman
}

/// JavaScript's `String.replace` with a string replacement: `$1` to `$99`,
/// `$&`, `` $` ``, `$'` and `$$`. A group that matched nothing writes nothing.
fn replace(found: &Match, input: &[char], replacement: &[char]) -> Vec<char> {
    let mut out: Vec<char> = input[..found.start].to_vec();
    let group = |n: u32| found.groups.get(n as usize - 1);
    let mut i = 0;
    while let Some(&c) = replacement.get(i) {
        i += 1;
        let next = replacement.get(i).copied().filter(|_| c == '$');
        match next {
            Some('$') => out.push('$'),
            Some('&') => out.extend(&input[found.start..found.end]),
            Some('`') => out.extend(&input[..found.start]),
            Some('\'') => out.extend(&input[found.end..]),
            Some(d) if d.is_ascii_digit() => {
                // Two digits when they name a group, else one.
                let one = d.to_digit(10).unwrap_or(0);
                let two = replacement.get(i + 1).and_then(|c| c.to_digit(10)).map(|d| one * 10 + d);
                let named = two.filter(|&n| n > 0 && n as usize <= found.groups.len());
                let n = named.unwrap_or(one);
                if n == 0 || n as usize > found.groups.len() {
                    out.push('$');
                    continue;
                }
                if let Some(Some((from, to))) = group(n) {
                    out.extend(&input[*from..*to]);
                }
                i += usize::from(named.is_some());
            }
            _ => {
                out.push(c);
                continue;
            }
        }
        i += 1;
    }
    out.extend(&input[found.end..]);
    out
}

// ---- Expressions ----

/// The expressions rule files are written in, matched by backtracking over a
/// text no longer than a word: literals and escapes, classes, groups with
/// alternatives, the quantifiers, `^`, `$`, `\b` and the lookarounds.
struct Regex {
    alternatives: Vec<Vec<Node>>,
    groups: usize,
}

enum Node {
    Char(char),
    Any,
    Class { negated: bool, ranges: Vec<(char, char)> },
    Start,
    End,
    Boundary(bool),
    Same(usize),
    Group { index: Option<usize>, alternatives: Vec<Vec<Node>> },
    Look { ahead: bool, wanted: bool, alternatives: Vec<Vec<Node>> },
    Repeat { node: Box<Node>, least: usize, most: usize, greedy: bool },
}

struct Match {
    start: usize,
    end: usize,
    groups: Vec<Option<(usize, usize)>>,
}

/// What a match has so far.
#[derive(Clone)]
struct State {
    groups: Vec<Option<(usize, usize)>>,
    /// Nodes left to try. An imported file can hold an expression that takes
    /// for ever (`(a*)*b`), and it is tried on every key.
    left: u32,
}

const STEPS: u32 = 50_000;

/// What has to match after a node, given where it ended.
type Then<'a> = &'a mut dyn FnMut(usize, &mut State) -> bool;

fn is_word(c: Option<&char>) -> bool {
    c.is_some_and(|c| c.is_ascii_alphanumeric() || *c == '_')
}

impl Regex {
    fn parse(source: &str) -> Option<Regex> {
        let mut parser = Parser { source: source.chars().collect(), at: 0, groups: 0, depth: 0 };
        let alternatives = parser.alternatives()?;
        (parser.at == parser.source.len()).then_some(Regex { alternatives, groups: parser.groups })
    }

    /// The first match in `text`, leftmost.
    fn find(&self, text: &[char]) -> Option<Match> {
        let mut left = STEPS;
        (0..=text.len()).find_map(|start| {
            let mut state = State { groups: vec![None; self.groups], left };
            let mut end = start;
            let matched = any(&self.alternatives, text, start, &mut state, &mut |at, _| {
                end = at;
                true
            });
            left = state.left;
            matched.then_some(Match { start, end, groups: state.groups })
        })
    }

    /// The most characters it can match. A repeated atom counts once, since a
    /// rule is written for the text one key produces.
    fn longest(&self) -> usize {
        longest(&self.alternatives)
    }
}

fn longest(alternatives: &[Vec<Node>]) -> usize {
    alternatives.iter().map(|nodes| nodes.iter().map(node_longest).sum()).max().unwrap_or(0)
}

fn node_longest(node: &Node) -> usize {
    match node {
        Node::Char(_) | Node::Any | Node::Class { .. } | Node::Same(_) => 1,
        Node::Start | Node::End | Node::Boundary(_) | Node::Look { .. } => 0,
        Node::Group { alternatives, .. } => longest(alternatives),
        Node::Repeat { node, most: usize::MAX, .. } => node_longest(node),
        Node::Repeat { node, most, .. } => node_longest(node).saturating_mul((*most).clamp(1, MAX_KEY_LENGTH)),
    }
}

fn any(alternatives: &[Vec<Node>], text: &[char], at: usize, state: &mut State, then: Then) -> bool {
    alternatives.iter().any(|nodes| all(nodes, text, at, state, then))
}

fn all(nodes: &[Node], text: &[char], at: usize, state: &mut State, then: Then) -> bool {
    let Some((node, rest)) = nodes.split_first() else {
        return then(at, state);
    };
    one(node, text, at, state, &mut |at, state| all(rest, text, at, state, then))
}

fn one(node: &Node, text: &[char], at: usize, state: &mut State, then: Then) -> bool {
    if state.left == 0 {
        return false;
    }
    state.left -= 1;
    let here = text.get(at);
    match node {
        Node::Char(c) => here == Some(c) && then(at + 1, state),
        Node::Any => here.is_some_and(|c| *c != '\n' && *c != '\r') && then(at + 1, state),
        Node::Class { negated, ranges } => {
            here.is_some_and(|c| ranges.iter().any(|(from, to)| (from..=to).contains(&c)) != *negated) && then(at + 1, state)
        }
        Node::Start => at == 0 && then(at, state),
        Node::End => at == text.len() && then(at, state),
        Node::Boundary(wanted) => {
            let before = at.checked_sub(1).and_then(|i| text.get(i));
            (is_word(before) != is_word(here)) == *wanted && then(at, state)
        }
        Node::Same(index) => {
            let same = state.groups[index - 1].map(|(from, to)| &text[from..to]);
            same.is_some_and(|same| text[at..].starts_with(same) && then(at + same.len(), state))
        }
        Node::Group { index: None, alternatives } => any(alternatives, text, at, state, then),
        Node::Group { index: Some(index), alternatives } => {
            let index = index - 1;
            let old = state.groups[index];
            let matched = any(alternatives, text, at, state, &mut |end, state| {
                let inner = state.groups[index].replace((at, end));
                let matched = then(end, state);
                if !matched {
                    state.groups[index] = inner;
                }
                matched
            });
            if !matched {
                state.groups[index] = old;
            }
            matched
        }
        Node::Look { ahead, wanted, alternatives } => {
            let mut inside = state.clone();
            let seen = if *ahead {
                any(alternatives, text, at, &mut inside, &mut |_, _| true)
            } else {
                (0..=at).rev().any(|from| any(alternatives, text, from, &mut inside, &mut |end, _| end == at))
            };
            state.left = inside.left;
            if seen && *wanted {
                *state = inside;
            }
            seen == *wanted && then(at, state)
        }
        Node::Repeat { node, least, most, greedy } => repeat(node, (*least, *most, *greedy), text, at, state, then),
    }
}

fn repeat(node: &Node, times: (usize, usize, bool), text: &[char], at: usize, state: &mut State, then: Then) -> bool {
    let (least, most, greedy) = times;
    if least == 0 && !greedy && then(at, state) {
        return true;
    }
    let next = (least.saturating_sub(1), if most == usize::MAX { most } else { most.saturating_sub(1) }, greedy);
    let more = most > 0
        && one(node, text, at, state, &mut |end, state| {
            // An empty round past the ones it needs would go on for ever.
            (end > at || least > 0) && repeat(node, next, text, end, state, then)
        });
    more || (least == 0 && greedy && then(at, state))
}

/// How deep groups, or a rule file's arrays, may nest: a file that goes
/// deeper is no input method, and reading it would run out of stack.
const MAX_DEPTH: usize = 32;

struct Parser {
    source: Vec<char>,
    at: usize,
    groups: usize,
    depth: usize,
}

impl Parser {
    fn peek(&self) -> Option<char> {
        self.source.get(self.at).copied()
    }

    fn take(&mut self, text: &str) -> bool {
        let matched = text.chars().enumerate().all(|(i, c)| self.source.get(self.at + i) == Some(&c));
        if matched {
            self.at += text.chars().count();
        }
        matched
    }

    fn next(&mut self) -> Option<char> {
        let c = self.peek()?;
        self.at += 1;
        Some(c)
    }

    fn alternatives(&mut self) -> Option<Vec<Vec<Node>>> {
        let mut out = vec![Vec::new()];
        while let Some(c) = self.peek().filter(|&c| c != ')') {
            if c == '|' {
                self.at += 1;
                out.push(Vec::new());
                continue;
            }
            let atom = self.atom()?;
            let node = self.quantified(atom)?;
            out.last_mut()?.push(node);
        }
        Some(out)
    }

    fn atom(&mut self) -> Option<Node> {
        Some(match self.next()? {
            '^' => Node::Start,
            '$' => Node::End,
            '.' => Node::Any,
            '[' => self.class()?,
            '(' => self.group()?,
            '\\' => self.escape()?,
            // A quantifier with nothing before it.
            '*' | '+' | '?' | '{' => return None,
            c => Node::Char(c),
        })
    }

    fn group(&mut self) -> Option<Node> {
        let look = [("?=", true, true), ("?!", true, false), ("?<=", false, true), ("?<!", false, false)];
        let look = look.into_iter().find(|look| self.take(look.0));
        let index = if look.is_some() || self.take("?:") {
            None
        } else if self.peek() == Some('?') {
            return None;
        } else {
            self.groups += 1;
            Some(self.groups)
        };
        self.depth += 1;
        if self.depth > MAX_DEPTH {
            return None;
        }
        let alternatives = self.alternatives()?;
        self.depth -= 1;
        self.take(")").then_some(match look {
            Some((_, ahead, wanted)) => Node::Look { ahead, wanted, alternatives },
            None => Node::Group { index, alternatives },
        })
    }

    fn quantified(&mut self, node: Node) -> Option<Node> {
        let (least, most) = match self.peek() {
            Some('?') => (0, 1),
            Some('*') => (0, usize::MAX),
            Some('+') => (1, usize::MAX),
            Some('{') => {
                let end = self.at + self.source[self.at..].iter().position(|&c| c == '}')?;
                let body = String::from_iter(&self.source[self.at + 1..end]);
                self.at = end;
                let (least, most) = body.split_once(',').unwrap_or((&body, &body));
                let most = if most.is_empty() { usize::MAX } else { most.parse().ok()? };
                (least.parse().ok()?, most)
            }
            _ => return Some(node),
        };
        self.at += 1;
        let greedy = !self.take("?");
        if matches!(self.peek(), Some('*' | '+')) || least > most {
            return None;
        }
        Some(Node::Repeat { node: Box::new(node), least, most, greedy })
    }

    fn class(&mut self) -> Option<Node> {
        let negated = self.take("^");
        let mut ranges = Vec::new();
        loop {
            let from = match self.next()? {
                ']' if !ranges.is_empty() => break,
                '\\' => match self.escape()? {
                    Node::Char(c) => c,
                    Node::Class { negated: false, ranges: inner } => {
                        ranges.extend(inner);
                        continue;
                    }
                    _ => return None,
                },
                c => c,
            };
            let ranged = self.peek() == Some('-') && self.source.get(self.at + 1).is_some_and(|&c| c != ']');
            if !ranged {
                ranges.push((from, from));
                continue;
            }
            self.at += 1;
            let to = match self.next()? {
                '\\' => match self.escape()? {
                    Node::Char(c) => c,
                    _ => return None,
                },
                c => c,
            };
            if to < from {
                return None;
            }
            ranges.push((from, to));
        }
        Some(Node::Class { negated, ranges })
    }

    fn escape(&mut self) -> Option<Node> {
        let class = |negated: bool, ranges: &[(char, char)]| Node::Class { negated, ranges: ranges.to_vec() };
        let word = [('a', 'z'), ('A', 'Z'), ('0', '9'), ('_', '_')];
        let space = [('\t', '\r'), (' ', ' ')];
        Some(match self.next()? {
            'n' => Node::Char('\n'),
            't' => Node::Char('\t'),
            'r' => Node::Char('\r'),
            'f' => Node::Char('\u{c}'),
            'b' => Node::Boundary(true),
            'B' => Node::Boundary(false),
            'd' => class(false, &[('0', '9')]),
            'D' => class(true, &[('0', '9')]),
            'w' => class(false, &word),
            'W' => class(true, &word),
            's' => class(false, &space),
            'S' => class(true, &space),
            'x' => Node::Char(self.hex(2)?),
            'u' => Node::Char(self.hex(4)?),
            d @ '1'..='9' => {
                let index = d.to_digit(10)? as usize;
                return (index <= self.groups).then_some(Node::Same(index));
            }
            c if c.is_ascii_alphanumeric() => return None,
            c => Node::Char(c),
        })
    }

    fn hex(&mut self, digits: usize) -> Option<char> {
        let text = String::from_iter(self.source.get(self.at..self.at + digits)?);
        self.at += digits;
        char::from_u32(u32::from_str_radix(&text, 16).ok()?)
    }
}

// ---- Files ----

/// A method as its file has it: each rule's input, context and replacement.
#[derive(Default)]
struct RuleFile {
    id: String,
    name: String,
    description: String,
    author: String,
    license: String,
    max_key_length: usize,
    context_length: usize,
    rules: Vec<(String, Option<String>, String)>,
}

fn read_xml(text: &str) -> Option<RuleFile> {
    let head = attributes(tags(text, "<inputmethod").next()?);
    let get = |key: &str| head.iter().find(|a| a.0 == key).map(|a| a.1.clone());
    let number = |key: &str, default: usize| get(key).and_then(|v| v.parse().ok()).unwrap_or(default);
    let rules = tags(text, "<pattern").filter_map(|tag| {
        let mut attributes = attributes(tag);
        let mut take = |key: &str| attributes.iter().position(|a| a.0 == key).map(|i| attributes.swap_remove(i).1);
        // The rules on AltGr type another layer, which the keys here have not.
        if take("altGr").as_deref() == Some("true") {
            return None;
        }
        Some((take("input")?, take("context"), take("replacement")?))
    });
    Some(RuleFile {
        rules: rules.collect(),
        id: get("id").unwrap_or_default(),
        name: get("name").unwrap_or_default(),
        description: get("description").unwrap_or_default(),
        author: get("author").unwrap_or_default(),
        license: get("license").unwrap_or_default(),
        max_key_length: number("maxKeyLength", 1),
        context_length: number("contextLength", 0),
    })
}

/// What stands inside each tag that opens with `open`.
fn tags<'a>(text: &'a str, open: &'a str) -> impl Iterator<Item = &'a str> {
    text.match_indices(open).filter_map(move |(at, _)| {
        let rest = &text[at + open.len()..];
        let inside = &rest[..rest.find('>')?];
        // `<patterns>` is another tag.
        (!rest.starts_with(|c: char| c.is_alphanumeric() || c == '_')).then_some(inside)
    })
}

fn attributes(tag: &str) -> Vec<(String, String)> {
    let mut out = Vec::new();
    let mut rest = tag;
    while let Some(equals) = rest.find('=') {
        let name = rest[..equals].trim_end();
        let name = &name[name.rfind(char::is_whitespace).map_or(0, |i| i + 1)..];
        let value = rest[equals + 1..].trim_start();
        let Some(quote) = value.chars().next().filter(|c| matches!(c, '"' | '\'')) else {
            rest = &rest[equals + 1..];
            continue;
        };
        let Some(end) = value[1..].find(quote) else { break };
        out.push((name.to_string(), unescape_xml(&value[1..=end])));
        rest = &value[end + 2..];
    }
    out
}

fn unescape_xml(text: &str) -> String {
    let mut out = String::with_capacity(text.len());
    let mut rest = text;
    while let Some(at) = rest.find('&') {
        out.push_str(&rest[..at]);
        rest = &rest[at..];
        let end = rest.find(';');
        let decoded = end.and_then(|end| {
            Some(match &rest[1..end] {
                "lt" => '<',
                "gt" => '>',
                "amp" => '&',
                "quot" => '"',
                "apos" => '\'',
                name => {
                    let code = name.strip_prefix('#')?;
                    let code = code.strip_prefix('x').map_or_else(|| code.parse(), |hex| u32::from_str_radix(hex, 16));
                    char::from_u32(code.ok()?)?
                }
            })
        });
        out.push(decoded.unwrap_or('&'));
        rest = &rest[decoded.and(end).map_or(1, |end| end + 1)..];
    }
    out + rest
}

fn read_js(text: &str) -> Option<RuleFile> {
    let source = Js(text.chars().collect());
    let Some(Value::List(patterns)) = source.value_of("patterns") else {
        return None;
    };
    let rule = |value: Value| {
        let Value::List(parts) = value else { return None };
        let text = |value: Value| if let Value::Text(text) = value { Some(text) } else { None };
        let mut parts = parts.into_iter().map(text).collect::<Option<Vec<String>>>()?;
        let context = (parts.len() == 3).then(|| parts.remove(1));
        let [input, replacement] = <[String; 2]>::try_from(parts).ok()?;
        Some((input, context, replacement))
    };
    let text = |key: &str| match source.value_of(key) {
        Some(Value::Text(text)) => text,
        _ => String::new(),
    };
    let number = |key: &str, default: usize| match source.value_of(key) {
        Some(Value::Number(n)) => n as usize,
        _ => default,
    };
    Some(RuleFile {
        rules: patterns.into_iter().filter_map(rule).collect(),
        id: text("id"),
        name: text("name"),
        description: text("description"),
        author: text("author"),
        license: text("license"),
        max_key_length: number("maxKeyLength", 1),
        context_length: number("contextLength", 0),
    })
}

enum Value {
    Text(String),
    Number(f64),
    List(Vec<Value>),
}

/// Just enough of JavaScript's literals for a rule file's object: strings,
/// numbers, arrays, comments, and keys found by name.
struct Js(Vec<char>);

fn is_name(c: Option<&char>) -> bool {
    c.is_some_and(|c| c.is_alphanumeric() || matches!(c, '_' | '$'))
}

impl Js {
    fn starts(&self, at: usize, text: &str) -> bool {
        text.chars().enumerate().all(|(i, c)| self.0.get(at + i) == Some(&c))
    }

    /// Past the comment at `at`, if one opens there.
    fn comment(&self, at: usize) -> Option<usize> {
        if self.starts(at, "//") {
            return Some((at..self.0.len()).find(|&i| self.0[i] == '\n').unwrap_or(self.0.len()));
        }
        let block = self.starts(at, "/*");
        block.then(|| (at + 2..self.0.len()).find(|&i| self.starts(i, "*/")).map_or(self.0.len(), |i| i + 2))
    }

    fn blank(&self, mut at: usize) -> usize {
        while let Some(c) = self.0.get(at) {
            match self.comment(at) {
                Some(end) => at = end,
                None if c.is_whitespace() => at += 1,
                None => break,
            }
        }
        at
    }

    /// The value of the first `key:` outside a string or a comment.
    fn value_of(&self, key: &str) -> Option<Value> {
        let mut at = 0;
        while let Some(&c) = self.0.get(at) {
            if let Some(end) = self.comment(at) {
                at = end;
            } else if matches!(c, '\'' | '"') {
                at = self.text(at).map_or(self.0.len(), |text| text.1);
            } else if self.starts(at, key) && (at == 0 || !is_name(self.0.get(at - 1))) {
                at += key.chars().count();
                if is_name(self.0.get(at)) {
                    continue;
                }
                at = self.blank(at);
                if self.0.get(at) == Some(&':') {
                    return self.value(at + 1, 0).map(|value| value.0);
                }
            } else {
                at += 1;
            }
        }
        None
    }

    /// The literal at `at` and where it ends.
    fn value(&self, at: usize, depth: usize) -> Option<(Value, usize)> {
        let mut at = self.blank(at);
        match self.0.get(at)? {
            '\'' | '"' => self.text(at).map(|(text, end)| (Value::Text(text), end)),
            '[' if depth < MAX_DEPTH => {
                at += 1;
                let mut out = Vec::new();
                loop {
                    at = self.blank(at);
                    match self.0.get(at)? {
                        ']' => return Some((Value::List(out), at + 1)),
                        ',' => at += 1,
                        _ => {
                            let (value, end) = self.value(at, depth + 1)?;
                            out.push(value);
                            at = end;
                        }
                    }
                }
            }
            _ => {
                let end = (at..self.0.len()).find(|&i| !matches!(self.0[i], '0'..='9' | '.' | '-')).unwrap_or(self.0.len());
                Some((Value::Number(String::from_iter(&self.0[at..end]).parse().ok()?), end))
            }
        }
    }

    /// The string at `at`, its escapes read, and where it ends.
    fn text(&self, at: usize) -> Option<(String, usize)> {
        let quote = *self.0.get(at)?;
        let mut at = at + 1;
        // UTF-16, since an escape can be half of a pair.
        let mut units: Vec<u16> = Vec::new();
        let push = |units: &mut Vec<u16>, c: char| units.extend(c.encode_utf16(&mut [0; 2]).iter());
        let hex = |from: usize, to: usize| u32::from_str_radix(&String::from_iter(self.0.get(from..to)?), 16).ok();
        loop {
            let c = *self.0.get(at)?;
            at += 1;
            if c == quote {
                return Some((String::from_utf16_lossy(&units), at));
            }
            if c != '\\' {
                push(&mut units, c);
                continue;
            }
            let escaped = *self.0.get(at)?;
            at += 1;
            match escaped {
                'n' => push(&mut units, '\n'),
                't' => push(&mut units, '\t'),
                'r' => push(&mut units, '\r'),
                'b' => push(&mut units, '\u{8}'),
                'f' => push(&mut units, '\u{c}'),
                'v' => push(&mut units, '\u{b}'),
                '0' => push(&mut units, '\0'),
                'x' => {
                    units.push(hex(at, at + 2)? as u16);
                    at += 2;
                }
                'u' if self.0.get(at) == Some(&'{') => {
                    let end = (at..self.0.len()).find(|&i| self.0[i] == '}')?;
                    push(&mut units, char::from_u32(hex(at + 1, end)?)?);
                    at = end + 1;
                }
                'u' => {
                    units.push(hex(at, at + 4)? as u16);
                    at += 4;
                }
                // A line that goes on writes nothing.
                '\n' => {}
                '\r' => at += usize::from(self.0.get(at) == Some(&'\n')),
                c => push(&mut units, c),
            }
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn folder() -> std::path::PathBuf {
        concat!(env!("CARGO_MANIFEST_DIR"), "/../../app/src/main/assets/input_methods/jquery").into()
    }

    fn method(id: &str) -> RegexRules {
        let file = ["js", "xml"].iter().find_map(|ext| std::fs::read_to_string(folder().join(format!("{id}.{ext}"))).ok());
        RegexRules::parse(&file.expect(id)).expect(id)
    }

    #[test]
    fn every_shipped_method_reads_whole() {
        let files: Vec<_> = std::fs::read_dir(folder()).unwrap().map(|f| f.unwrap().path()).collect();
        assert!(files.len() >= 15);
        for file in files {
            let name = file.file_stem().unwrap().to_str().unwrap();
            let text = std::fs::read_to_string(&file).unwrap();
            assert!(looks(&text), "{name}");
            let rules = RegexRules::parse(&text).expect(name);
            assert_eq!((0, name), (rules.skipped, rules.id.as_str()));
            assert!(rules.len() > 50, "{name}");
        }
    }

    #[test]
    fn methods_type_what_jquery_ime_types() {
        for (id, keys, text) in [
            ("hi-transliteration", "namaH", "नमः"), ("hi-transliteration", "madhumaChiyoM", "मधुमक्खियों"),
            ("hi-transliteration", "raama", "राम"), ("hi-transliteration", "agar ", "अगर "),
            ("hi-transliteration", "agar~ ", "अगर् "), ("mr-transliteration", "oMkaara", "ओंकार"),
            ("ml-transliteration", "kshau", "ക്ഷൗ"), ("ta-transliteration", "thikShith", "திக்\u{200c}ஷித்"),
            ("or-lekhani", "dxiNeSwr", "ଦକ୍ଷିଣେଶ୍ୱର"), ("kn-transliteration", "gautam", "ಗೌತಮ್"),
            ("pa-transliteration", "k`haalasaa", "ਖ਼ਾਲਸਾ"), ("pa-transliteration", "hoiaa", "ਹੋਇਆ"),
            ("ml-swanalekha", "nanni", "നന്നി"), ("ml-swanalekha", "enthaa", "എന്താ"),
            // The file says it looks back one character; its rules need four.
            ("ne-transliteration", "namaste", "नमस्ते"), ("ne-transliteration", "ghara", "घर"),
            ("ne-transliteration", "nepaala", "नेपाल"), ("ne-transliteration", "kha", "ख"),
        ] {
            assert_eq!(text, method(id).run(keys), "{id} {keys}");
        }
        assert!(method("ne-transliteration").max_key_length >= 4);
    }

    #[test]
    fn a_word_closes_as_the_space_would_leave_it() {
        let hindi = method("hi-transliteration");
        assert_eq!(("अगर्", "अगर"), (hindi.run("agar").as_str(), hindi.finish("agar").as_str()));
        assert_eq!("राम", hindi.finish("raama"));
    }

    #[test]
    fn kachatathapa_is_typed_in_the_script_itself() {
        let k = method("te-kachatathapa");
        assert!(k.types_script() && !method("hi-transliteration").types_script());
        assert!(k.script_chars().contains(&'\u{c4d}') && k.buffers_char('\u{c4d}') && !k.buffers_char('.'));
        for (keys, text) in [
            ("నమస్త్ఎఅ", "నమస్తే"), ("త్ఎల్ఉగ్ఉ", "తెలుగు"), ("కఅ", "కా"), ("క్షఅ", "క్షా"), ("మ్బ్", "ంబ్"), ("మ్స్", "ంస్"),
            ("మ్వ్", "ంవ్"), ("మ్&భ్", "మ్భ్"), ("రామ్.", "రాం."),
        ] {
            assert_eq!(text, k.run(keys), "{keys}");
        }
        // Its signs, found between its own letters. A full stop still ends
        // the word.
        assert_eq!(&HashSet::from(['&', '\'', '^']), k.keys());
    }

    #[test]
    fn the_signs_a_method_reads_are_found() {
        let nepali = method("ne-transliteration");
        assert!(nepali.buffers_char('`') && nepali.buffers_char('.') && method("hi-transliteration").buffers_char('~'));
        assert!(!nepali.keys().iter().any(char::is_ascii_digit) && !nepali.buffers_char('\u{94d}'));
    }

    const SMALL: &str = r#"
        ( function ( $ ) {
            var t = {
                id: 'xx-test', name: 'Test', // a comment
                maxKeyLength: 2, contextLength: 1,
                patterns: [
                    /* comment */ [ 'क्h', 'ख्' ],
                    [ 'क्a', 'क' ],
                    [ 'x', 'k', 'क्ष' ],
                    [ 'k', 'क्' ],
                    [ '(z)(y)?q', '$2$1' ],
                ]
            };
            $.ime.register( t );
        }( jQuery ) );
    "#;

    #[test]
    fn a_small_file_and_its_escapes() {
        assert!(looks(SMALL));
        let r = RegexRules::parse(SMALL).unwrap();
        assert_eq!(("xx-test", "Test", 5, 1), (r.id.as_str(), r.name.as_str(), r.len(), r.context_length));
        // The context rule only fires after a k, and an unmatched group
        // writes nothing.
        for (keys, text) in [("kh", "ख्"), ("ka", "क"), ("kx", "क्क्ष"), ("x", "x"), ("zq", "z"), ("zyq", "yz"), ("", "")] {
            assert_eq!(text, r.run(keys), "{keys}");
        }
        // A group the pattern does not have stays as written.
        assert_eq!("$3", RegexRules::parse(&SMALL.replace("$2$1", "$3")).unwrap().run("zq"));
        assert_eq!("zz$q'", RegexRules::parse(&SMALL.replace("$2$1", r"$1$1$$q\'")).unwrap().run("zq"));
        assert_eq!(Some("ख्".to_string()), r.transliterate("क्h", ""));
        assert_eq!(None, r.transliterate("कh", ""));
    }

    #[test]
    fn xml_attributes_and_altgr_rules() {
        let r = RegexRules::parse(
            r#"<?xml version="1.0"?>
            <inputmethod id="xx-x" name="X" description="" version="1" contextLength="0" maxKeyLength="2">
              <pattern input="a" replacement="&lt;A&gt;&#x915;&"/>
              <pattern input="b" replacement="B" altGr="true"/>
            </inputmethod>"#,
        )
        .unwrap();
        assert_eq!((1, "<A>क&"), (r.len(), r.run("a").as_str()));
    }

    #[test]
    fn a_file_that_is_no_method_is_refused() {
        for text in ["", "var x = 1;", "$.ime.register({ id: 'x', patterns: [] })", "patterns: [", "patterns: [['a', 'b'", "patterns: ['\\"] {
            assert!(RegexRules::parse(text).is_none(), "{text}");
        }
        assert!(RegexRules::parse(&format!("patterns: {}", "[".repeat(100_000))).is_none());
        // A rule that cannot be read is left out and the rest still type.
        let deep = "(".repeat(100_000);
        let r = RegexRules::parse(&format!("patterns: [['{deep}', ''], ['a(', ''], ['a', 'b'], ['(a*)*b', 'c']]")).unwrap();
        assert_eq!((2, 2, "b"), (r.len(), r.skipped, r.run("a").as_str()));
        assert_eq!(None, r.transliterate(&("a".repeat(60) + "x"), ""));
    }

    #[test]
    fn how_far_back_an_expression_looks() {
        for (source, length) in [("([क-ह]़?)्a", 4), ("र्र्r", 5), ("(ओo|उu)", 2), (r"\\([A-Za-z\>_~\.0-9])", 2), ("a{2,3}b+(?=c)", 4)] {
            assert_eq!(length, Regex::parse(source).unwrap().longest(), "{source}");
        }
    }

    #[test]
    fn expressions_match_as_javascripts_do() {
        for (source, text, found) in [
            ("a|bc$", "xbc", Some((1, 3))), ("a+?$", "caaa", Some((1, 4))), ("[^a-c]", "abcd", Some((3, 4))), (r"\bk", "ak k", Some((3, 4))),
            ("(a)b\\1$", "abab", None), ("(a)b\\1", "xaba", Some((1, 4))), ("(?<=x)a", "axa", Some((2, 3))), ("(?<!x)a$", "xa", None),
            ("a(?!b)", "abac", Some((2, 3))), ("[]a]+", "b]a", Some((1, 3))), (r"[\d-]+$", "a1-2", Some((1, 4))), ("(a*)*b", "aab", Some((0, 3))),
            (r"\u0915\x61", "कa", Some((0, 2))), ("a{2}", "aaa", Some((0, 2))), ("", "", Some((0, 0))),
        ] {
            let text: Vec<char> = text.chars().collect();
            let regex = Regex::parse(source).expect(source);
            assert_eq!(found, regex.find(&text).map(|m| (m.start, m.end)), "{source}");
        }
        for source in ["(", "a)", "[a", "*a", "a{", "a{3,2}", "a**", r"\q", r"\1", r"\u12", "(?a)", "[b-a]", "\\"] {
            assert!(Regex::parse(source).is_none(), "{source}");
        }
    }
}
