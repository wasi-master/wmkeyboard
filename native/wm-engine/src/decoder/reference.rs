//! The tap decoder's search as it was before its states became plain data:
//! every state owns its letters and its words, every rank sorts whole states.
//! Slow and easy to follow, it is what the tests hold [`super::Session`] to:
//! the same readings with the same scores, to the last bit.

use super::*;

#[derive(Clone)]
struct State {
    src: usize,
    node: u32,
    /// The current word so far.
    cur: Vec<u16>,
    /// Words finished, oldest first.
    words: Vec<String>,
    score: f64,
    edits_here: u8,
    edits: u32,
    slips: u32,
    spaces: u32,
    lexical: f64,
    edge: u8,
    kinds: [u8; 5],
}

/// Per-tap channel prices: `price[pos][key]` for every letter key, and the
/// space bar's, each relative to the best key for that tap (0 at best).
#[derive(Clone, Default)]
struct Channel {
    letters: Vec<HashMap<u16, f64>>,
    space: Vec<f64>,
    nearest: Vec<u16>,
}

impl Channel {
    /// Prices one more tap.
    fn push(&mut self, tap: &Tap, geometry: &Geometry, params: &Params, adjacent: &dyn Fn(u16, u16) -> bool) {
        let sx2 = 2.0 * params.sigma_x * params.sigma_x;
        let sy2 = 2.0 * params.sigma_y * params.sigma_y;
        // ln of the core-and-tail mixture at a squared-and-scaled distance
        // `q` (the core's exponent), up to a constant.
        let (w, k2) = (params.tail_weight, params.tail_scale * params.tail_scale);
        let mix = |q: f64| -> f64 {
            if w <= 0.0 {
                -q
            } else {
                ((1.0 - w) * (-q).exp() + w / k2 * (-q / k2).exp()).ln()
            }
        };
        let mut m = HashMap::with_capacity(geometry.keys.len());
        match tap.at {
            Some(p) if !geometry.keys.is_empty() => {
                let mut best = f64::NEG_INFINITY;
                let mut best_key = tap.typed;
                for &(k, cx, cy) in &geometry.keys {
                    let dx = (p.0 - cx) as f64;
                    let dy = (p.1 - cy) as f64;
                    let ll = mix((dx * dx) / sx2 + (dy * dy) / sy2);
                    if ll > best {
                        best = ll;
                        best_key = k;
                    }
                    m.insert(k, ll);
                }
                let sp = geometry.space.map_or(f64::NEG_INFINITY, |(cx, cy, hw, hh)| {
                    let dx = ((p.0 - cx).abs() - hw).max(0.0) as f64;
                    let dy = ((p.1 - cy).abs() - hh).max(0.0) as f64;
                    mix((dx * dx) / sx2 + (dy * dy) / sy2)
                });
                let top = best.max(sp);
                for v in m.values_mut() {
                    *v = (*v - top).max(params.ln_far);
                }
                self.space.push((sp - top).max(params.ln_far));
                self.nearest.push(best_key);
            }
            _ => {
                // No coordinates: the typed key, its neighbours a slip away.
                for &(k, _, _) in &geometry.keys {
                    let v = if k == tap.typed {
                        0.0
                    } else if adjacent(k, tap.typed) {
                        (0.05f64).ln()
                    } else {
                        params.ln_far
                    };
                    m.insert(k, v);
                }
                self.space.push(params.ln_far);
                self.nearest.push(tap.typed);
            }
        }
        self.letters.push(m);
    }

    /// The price of reading the tap at `pos` as `key`. A letter no key
    /// carries is read on the key it is written on: `é` and `ü` one
    /// long-press from `e` and `u` ([`LN_ACCENT`]), and a capital (a German
    /// noun as a list spells it) on its own lower-case key, free.
    fn letter(&self, pos: usize, key: u16, params: &Params) -> f64 {
        let m = &self.letters[pos];
        if let Some(&v) = m.get(&key) {
            return v;
        }
        let lower = lower_unit(key);
        if lower != key {
            if let Some(&v) = m.get(&lower) {
                return v;
            }
        }
        let bare = crate::accents::bare(lower);
        if bare != lower {
            if let Some(&v) = m.get(&lower_unit(bare)) {
                return v + LN_ACCENT;
            }
        }
        params.ln_far
    }
}

#[derive(Default)]
pub struct Session {
    key: u64,
    taps: Vec<Tap>,
    ch: Channel,
    /// States arriving at each position, not yet ranked.
    pending: Vec<Vec<State>>,
    /// Positions expanded for good.
    done: usize,
}

impl Session {
    /// The buffer's reading. `key` names everything but the taps (lists,
    /// context, words before, knobs, geometry); a different key starts over.
    #[allow(clippy::too_many_arguments)]
    pub fn decode(
        &mut self,
        key: u64,
        taps: &[Tap],
        geometry: &Geometry,
        sources: &[Source],
        context: &dyn Context,
        before: &[&str],
        params: &Params,
        adjacent: &dyn Fn(u16, u16) -> bool,
        limit: usize,
    ) -> Decoded {
        let n = taps.len();
        if n == 0 || sources.is_empty() {
            return Decoded::default();
        }
        let kept = self.taps.iter().zip(taps).take_while(|(a, b)| same_tap(a, b)).count();
        if key != self.key || kept < self.taps.len() || self.pending.is_empty() {
            self.key = key;
            self.taps.clear();
            self.ch = Channel::default();
            self.done = 0;
            self.pending = vec![sources
                .iter()
                .enumerate()
                .map(|(i, src)| State {
                    src: i,
                    node: src.walker.root(),
                    cur: Vec::new(),
                    words: Vec::new(),
                    score: 0.0,
                    edits_here: 0,
                    edits: 0,
                    slips: 0,
                    spaces: 0,
                    lexical: 0.0,
                    edge: 0,
                    kinds: [0; 5],
                })
                .collect()];
        }
        for tap in &taps[self.taps.len()..] {
            self.ch.push(tap, geometry, params, adjacent);
            self.taps.push(*tap);
        }
        if self.pending.len() < n + 1 {
            self.pending.resize_with(n + 1, Vec::new);
        }
        let typed: Vec<u16> = taps.iter().map(|t| t.typed).collect();
        let edges = Edges::of(&typed);
        if edges.letters(n).is_empty() {
            return Decoded::default();
        }
        let env = Env { sources, context, before, params, edges };
        let mut kids: Vec<(u16, u32)> = Vec::new();
        let mut grandkids: Vec<(u16, u32)> = Vec::new();
        // For good: every position whose next tap exists and will stay.
        while self.done + 2 <= n {
            let pos = self.done;
            let ranked = env.rank(std::mem::take(&mut self.pending[pos]));
            let (_, rest) = self.pending.split_at_mut(pos + 1);
            let (one, two) = rest.split_at_mut(1);
            for s in &ranked {
                env.expand(&self.ch, &typed, pos, s, true, &mut one[0], two.first_mut(), &mut kids, &mut grandkids);
            }
            self.done += 1;
        }
        // For now: the last tap and the end, on copies.
        let mut tail: Vec<Vec<State>> = self.pending[self.done..=n].to_vec();
        let mut finals: Vec<Reading> = Vec::new();
        for pos in self.done..=n {
            let ranked = env.rank(std::mem::take(&mut tail[pos - self.done]));
            if pos == n {
                for s in &ranked {
                    env.end(s, &mut finals, &mut kids);
                }
                continue;
            }
            let (_, rest) = tail.split_at_mut(pos - self.done + 1);
            let (one, two) = rest.split_at_mut(1);
            for s in &ranked {
                env.expand(&self.ch, &typed, pos, s, pos + 1 < n, &mut one[0], two.first_mut(), &mut kids, &mut grandkids);
            }
        }
        env.conclude(&self.ch, &typed, finals, limit)
    }
}

/// What the search reads besides the taps.
struct Env<'a, 'b> {
    sources: &'a [Source<'b>],
    context: &'a dyn Context,
    before: &'a [&'a str],
    params: &'a Params,
    edges: Edges,
}

impl Env<'_, '_> {
    fn prev_of(&self, words: &[String], back: usize) -> Option<String> {
        if words.len() >= back {
            Some(words[words.len() - back].clone())
        } else {
            let rest = back - words.len();
            self.before.len().checked_sub(rest).map(|i| self.before[i].to_string())
        }
    }

    /// ln P(word) + context for a word finishing at `node` of `s`'s list.
    fn finish(&self, s: &State, node: u32, word: &str) -> Option<f64> {
        let src = &self.sources[s.src];
        if !src.walker.is_word(node) {
            return None;
        }
        let prior = (src.prior)(src.walker.frequency(node));
        let p1 = self.prev_of(&s.words, 1);
        let p2 = self.prev_of(&s.words, 2);
        let bonus = self.context.bonus(p2.as_deref(), p1.as_deref(), word);
        let extra = if s.words.is_empty() { 0.0 } else { self.params.ln_extra_word };
        Some(prior + bonus + extra)
    }

    fn bound(&self, s: &State) -> f64 {
        let src = &self.sources[s.src];
        s.score + (src.prior)(src.walker.max_subtree(s.node)) + self.context.cap()
    }

    /// Prune: merge equal states, keep the best `beam` by bound.
    fn rank(&self, beam: Vec<State>) -> Vec<State> {
        let mut seen: HashMap<(usize, u32, String), usize> = HashMap::new();
        let mut merged: Vec<State> = Vec::with_capacity(beam.len());
        for s in beam {
            let key = (s.src, s.node, s.words.join(" "));
            match seen.get(&key) {
                Some(&i) => {
                    if s.score > merged[i].score {
                        merged[i] = s;
                    }
                }
                None => {
                    seen.insert(key, merged.len());
                    merged.push(s);
                }
            }
        }
        let mut ranked: Vec<(f64, State)> = merged.into_iter().map(|s| (self.bound(&s), s)).collect();
        ranked.sort_by(|a, b| b.0.total_cmp(&a.0));
        ranked.truncate(self.params.beam);
        ranked.into_iter().map(|(_, s)| s).collect()
    }

    /// The end of the buffer: the word must be finished here, or one letter
    /// short of it.
    fn end(&self, s: &State, finals: &mut Vec<Reading>, kids: &mut Vec<(u16, u32)>) {
        let params = self.params;
        let walker = self.sources[s.src].walker;
        if s.cur.is_empty() {
            return;
        }
        let word = String::from_utf16_lossy(&s.cur);
        if let Some(add) = self.finish(s, s.node, &word) {
            finals.push(reading(s, &word, s.score + add, add));
        }
        if s.edits_here < params.max_edits {
            walker.children_into(s.node, kids);
            for &(c, child) in kids.iter() {
                let mut cur = s.cur.clone();
                cur.push(c);
                let w = String::from_utf16_lossy(&cur);
                if let Some(add) = self.finish(s, child, &w) {
                    let mut t = s.clone();
                    t.edits += 1;
                    t.kinds[EDIT_OMIT] = t.kinds[EDIT_OMIT].saturating_add(1);
                    finals.push(reading(&t, &w, s.score + params.ln_omit + add, add));
                }
            }
        }
    }

    /// Everything the tap at `pos` may have been for `s`, pushed to the
    /// position it leads to: `next` (pos + 1) or `after` (pos + 2, swaps).
    /// `has_next`: whether a tap follows this one.
    #[allow(clippy::too_many_arguments)]
    fn expand(
        &self,
        ch: &Channel,
        typed: &[u16],
        pos: usize,
        s: &State,
        has_next: bool,
        next: &mut Vec<State>,
        after: Option<&mut Vec<State>>,
        kids: &mut Vec<(u16, u32)>,
        grandkids: &mut Vec<(u16, u32)>,
    ) {
        let params = self.params;
        let walker = self.sources[s.src].walker;
        if !self.edges.letters(typed.len()).contains(&pos) {
            self.expand_edge(ch, typed.len(), pos, s, next, kids);
            return;
        }
        // Swaps and a tap meant for the bar need a letter after this one.
        let has_next = has_next && self.edges.letters(typed.len()).contains(&(pos + 1));
        walker.children_into(s.node, kids);
        let kids_now = kids.clone();
        // Match or slip: the tap at `pos` meant child `c`.
        for &(c, child) in &kids_now {
            let price = ch.letter(pos, c, params);
            if price <= params.ln_far && c != typed[pos] && s.edits_here >= params.max_edits {
                continue;
            }
            let mut t = s.clone();
            t.node = child;
            t.cur.push(c);
            t.score += price;
            if c != ch.nearest[pos] {
                t.slips += 1;
            }
            if price <= params.ln_far {
                t.edits_here += 1;
                t.edits += 1;
                t.kinds[EDIT_FAR] = t.kinds[EDIT_FAR].saturating_add(1);
            }
            next.push(t);
        }
        if s.edits_here < params.max_edits {
            // Omission: child `a` was never tapped; the tap meant its
            // child `b`.
            for &(a, child) in &kids_now {
                walker.children_into(child, grandkids);
                for &(b, grandchild) in grandkids.iter() {
                    let price = ch.letter(pos, b, params);
                    if price <= params.ln_far {
                        continue;
                    }
                    let mut t = s.clone();
                    t.node = grandchild;
                    t.cur.push(a);
                    t.cur.push(b);
                    t.score += params.ln_omit + price;
                    t.edits_here += 1;
                    t.edits += 1;
                    t.kinds[EDIT_OMIT] = t.kinds[EDIT_OMIT].saturating_add(1);
                    next.push(t);
                }
            }
            // Insertion: the tap belongs to no letter. A tap on the
            // letter just typed is a doubled key, the cheaper slip.
            if !s.cur.is_empty() {
                let doubled = s.cur.last() == Some(&ch.nearest[pos]);
                let mut t = s.clone();
                t.score += if doubled { params.ln_double } else { params.ln_insert };
                t.edits_here += 1;
                t.edits += 1;
                let kind = if doubled { EDIT_DOUBLE } else { EDIT_INSERT };
                t.kinds[kind] = t.kinds[kind].saturating_add(1);
                next.push(t);
            }
            // Swap: taps `pos` and `pos + 1` meant the next two letters
            // the other way round.
            if has_next {
                if let Some(after) = after {
                    for &(a, child) in &kids_now {
                        walker.children_into(child, grandkids);
                        for &(b, grandchild) in grandkids.iter() {
                            if a == b {
                                continue;
                            }
                            let price = ch.letter(pos, b, params) + ch.letter(pos + 1, a, params);
                            if price < 2.0 * params.ln_far + 1e-9 {
                                continue;
                            }
                            let mut t = s.clone();
                            t.node = grandchild;
                            t.cur.push(a);
                            t.cur.push(b);
                            t.score += params.ln_swap + price;
                            t.edits_here += 1;
                            t.edits += 1;
                            t.kinds[EDIT_SWAP] = t.kinds[EDIT_SWAP].saturating_add(1);
                            after.push(t);
                        }
                    }
                }
            }
        }
        // A word boundary: finish the word here and start the next.
        if !s.cur.is_empty() && s.words.len() + 1 < params.max_words {
            let word = String::from_utf16_lossy(&s.cur);
            if let Some(add) = self.finish(s, s.node, &word) {
                for (si, src) in self.sources.iter().enumerate() {
                    let mut base = s.clone();
                    base.words.push(word.clone());
                    base.cur.clear();
                    base.src = si;
                    base.node = src.walker.root();
                    base.edits_here = 0;
                    base.score += add;
                    base.lexical += add;
                    base.spaces += 1;
                    // The tap at `pos` was meant for the space bar.
                    if has_next {
                        let mut t = base.clone();
                        t.score += ch.space[pos];
                        next.push(t);
                    }
                    // No space was tapped: the tap at `pos` starts the
                    // next word.
                    src.walker.children_into(base.node, grandkids);
                    for &(c, child) in grandkids.iter() {
                        let price = ch.letter(pos, c, params);
                        if price <= params.ln_far {
                            continue;
                        }
                        let mut t = base.clone();
                        t.node = child;
                        t.cur.push(c);
                        t.score += params.ln_space_omit + price;
                        next.push(t);
                    }
                }
            }
        }
    }

    /// A space tap before or after the letters: a space, priced where it
    /// landed, or, for the one next to the letters, the word's first or last
    /// letter. A lone space tap read as a letter leaves the words without a
    /// space between them.
    fn expand_edge(&self, ch: &Channel, n: usize, pos: usize, s: &State, next: &mut Vec<State>, kids: &mut Vec<(u16, u32)>) {
        let params = self.params;
        let walker = self.sources[s.src].walker;
        let mut t = s.clone();
        t.score += ch.space[pos];
        // The second of two space taps, both read as spaces.
        let lead_pair = self.edges.lead == 2 && pos == 1;
        let trail_pair = self.edges.trail == 2 && pos + 1 == n && s.edge & 2 == 0;
        if lead_pair || trail_pair {
            t.score += params.ln_double_space;
        }
        next.push(t);
        let (letter_here, block, bit) = if pos < self.edges.lead {
            (pos + 1 == self.edges.lead && s.cur.is_empty() && s.words.is_empty(), self.edges.lead, 1u8)
        } else {
            (pos == n - self.edges.trail && !s.cur.is_empty() && s.edge & 2 == 0, self.edges.trail, 2u8)
        };
        if !letter_here {
            return;
        }
        let extra = if block == 1 { params.ln_space_omit } else { 0.0 };
        walker.children_into(s.node, kids);
        for &(c, child) in kids.iter() {
            let price = ch.letter(pos, c, params);
            if price <= params.ln_far {
                continue;
            }
            let mut t = s.clone();
            t.node = child;
            t.cur.push(c);
            t.score += price + extra;
            t.slips += 1;
            t.edge |= bit;
            next.push(t);
        }
    }

    /// The readings found, best first, with the literal's score beside them.
    fn conclude(&self, ch: &Channel, typed: &[u16], mut finals: Vec<Reading>, limit: usize) -> Decoded {
        let params = self.params;
        let all = typed;
        let letters = self.edges.letters(all.len());
        let typed = &all[letters.clone()];
        let n = typed.len();
        let typed_word = String::from_utf16_lossy(typed);
        let mut out = Decoded::default();
        // The literal reading: listed, or unknown.
        let literal_listed =
            self.sources.iter().any(|src| node_of(src.walker, typed).is_some_and(|nd| src.walker.is_word(nd)));
        let p1 = self.before.last().copied();
        let p2 = self.before.len().checked_sub(2).map(|i| self.before[i]);
        let mut literal = params.ln_unknown_word + params.ln_unknown_letter * n as f64;
        for src in self.sources {
            if let Some(nd) = node_of(src.walker, typed) {
                if src.walker.is_word(nd) {
                    let listed = (src.prior)(src.walker.frequency(nd)) + self.context.bonus(p2, p1, &typed_word);
                    literal = literal.max(listed);
                }
            }
        }
        let literal_lexical = literal;
        // Spatial price of the literal: every tap on the key it typed, which
        // is the nearest key unless coordinates say otherwise.
        for (pos, &t) in all.iter().enumerate() {
            literal += if letters.contains(&pos) { ch.letter(pos, t, params) } else { ch.space[pos] };
        }
        for block in [self.edges.lead, self.edges.trail] {
            if block == 2 {
                literal += params.ln_double_space;
            }
        }
        finals.sort_by(|a, b| b.score.total_cmp(&a.score).then_with(|| a.text.cmp(&b.text)));
        let mut seen = std::collections::HashSet::new();
        for r in finals {
            if seen.insert(r.text.clone()) {
                out.readings.push(r);
                if out.readings.len() >= limit {
                    break;
                }
            }
        }
        out.literal = literal;
        out.literal_listed = literal_listed;
        out.literal_lexical = literal_lexical;
        out
    }
}

fn reading(s: &State, last: &str, score: f64, last_lexical: f64) -> Reading {
    let mut text = s.words.join(" ");
    if !text.is_empty() {
        text.push(' ');
    }
    text.push_str(last);
    Reading {
        text,
        score,
        edits: s.edits,
        slips: s.slips,
        spaces: s.spaces,
        lexical: s.lexical + last_lexical,
        model: 0.0,
        edge: s.edge,
        kinds: s.kinds,
    }
}
