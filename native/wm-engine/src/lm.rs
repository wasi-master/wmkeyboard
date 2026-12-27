//! The neural context model: a small word-level transformer, read from a
//! `.wmlm` file (`tools/wmlm/export.py` writes one) and run here in int8.
//!
//! The model answers one question per committed word: given the words
//! before the caret, how likely is each word of its vocabulary to come next.
//! That one distribution serves the whole strip. A candidate the correction
//! walk found is scored by a lookup ([`Session::logprob`]); the next-word
//! strip is the head of the distribution ([`Session::top`]); a phrase to
//! offer is a few greedy steps of it ([`Session::generate`]). So the strip
//! costs one run of the model per word and a hash lookup per candidate.
//!
//! The tap decoder and the learned gate do ask per keystroke, and about
//! other contexts than the sentence's: a reading of two words asks what
//! follows the first, a word spelled in pieces what follows each piece. Those
//! run the model, so the session does no more than a question needs. A
//! context it is told to read costs nothing until something is asked in it,
//! and the last [`KNOWN_MAX`] contexts keep the vector the logits are read
//! from, so one word's probability in one of them is one dot product rather
//! than the whole vocabulary again.
//!
//! A word the vocabulary does not hold — a name, a word the user taught the
//! keyboard — gets no exposed distribution; the glide's [`Session::logprob`]
//! may still spell it through pieces, and that score is remembered for as
//! long as the context stands, because a preview asks a largely repeated
//! pool on every frame of one stroke. Where the model can read neither, the
//! word keeps no score (`None`), never a penalty: the lists and the user's
//! own lexicon decide those, as they always did.
//!
//! The arithmetic mirrors `tools/wmlm/model.py`: learned positions over
//! `ctx` tokens, pre-norm blocks of causal self-attention and a GELU (tanh
//! form) feed-forward, a final LayerNorm, logits against the tied embedding
//! table plus a bias. Weights are int8 with one scale per output row;
//! activations are quantised to int8 per vector before each matrix product,
//! so every product is the `dot_i8` kernel, `sdot` on the cores that have
//! it. Everything else is f32.
//!
//! The [`Session`] keeps the attention keys and values of the context it
//! last saw, so a context that grows by one word costs one token's forward
//! pass; a context that changed further back is recomputed from the point
//! it diverged.

use crate::kernels::dot::dot_i8;
use crate::vocab::Vocab;
use crate::word_key;
use std::collections::{HashMap, VecDeque};
use std::sync::Arc;

pub const MAGIC: &[u8; 4] = b"WMLM";
pub const VERSION: u32 = 1;

/// The sixteen tokens every model has first, in this order.
pub const PAD: u32 = 0;
pub const BOS: u32 = 1;
pub const EOS: u32 = 2;
pub const UNK: u32 = 3;
pub const NUM: u32 = 4;
pub const REG_NEUTRAL: u32 = 5;
pub const REG_CASUAL: u32 = 6;
pub const REG_FORMAL: u32 = 7;
pub const FIELD_OTHER: u32 = 8;
pub const FIELD_CHAT: u32 = 9;
pub const FIELD_EMAIL: u32 = 10;
pub const FIELD_SEARCH: u32 = 11;
pub const LANG_0: u32 = 12;
pub const SPECIALS: u32 = 16;
/// The markers subword pieces carry in the vocabulary: a word's first piece
/// and its continuations (`tools/wmlm/common.py`).
pub const PIECE_START: &str = "\u{2581}";
pub const PIECE_CONT: &str = "##";
/// The longest piece, in characters.
pub const MAX_PIECE: usize = 5;
/// The most pieces a word may be scored in; longer ones have no opinion.
pub const MAX_WORD_PIECES: usize = 6;

/// The most unlisted word keys one context remembers. A glide scores many
/// distinct candidates while its context stands still, so a word's piece
/// product is worth keeping; a typing session clears the map whenever its
/// context moves. At the cap the map is cleared whole, not evicted one by
/// one: a stroke that reaches 64 keys is already past the useful pool.
const SPELLED_CACHE_MAX: usize = 64;

/// The contexts a session remembers the final vector of: `d` bytes and the
/// tokens each, about 14 KB in all for the shipped models.
const KNOWN_MAX: usize = 32;

/// The conditioning tokens in front of a sentence: who is being written to,
/// where, and in which of the model's languages.
#[derive(Clone, Copy, Debug, PartialEq, Eq, Default)]
pub struct Prefix {
    /// 0 neutral, 1 casual, 2 formal.
    pub register: u8,
    /// 0 other, 1 chat, 2 email, 3 search.
    pub field: u8,
    /// Which of the model's `langs` the keyboard is on, 0..3.
    pub lang: u8,
}

pub(crate) struct I8Matrix {
    /// Byte offset of the first weight in the file.
    pub(crate) data: usize,
    pub(crate) rows: usize,
    pub(crate) cols: usize,
    pub(crate) scales: F32s,
}

struct Layer {
    ln1_w: F32s,
    ln1_b: F32s,
    qkv: I8Matrix,
    qkv_b: F32s,
    o: I8Matrix,
    o_b: F32s,
    ln2_w: F32s,
    ln2_b: F32s,
    w1: I8Matrix,
    w1_b: F32s,
    w2: I8Matrix,
    w2_b: F32s,
}

/// A model, read in place from its file's bytes.
pub struct Lm<B: AsRef<[u8]> = Vec<u8>> {
    bytes: B,
    pub d: usize,
    pub layers: usize,
    pub heads: usize,
    pub ff: usize,
    pub ctx: usize,
    pub name: String,
    /// The language ids the model's `<lang:n>` tokens stand for.
    pub langs: Vec<String>,
    /// The words and, for words the vocabulary lacks, subword pieces
    /// (`tools/wmlm/common.py`'s `Pieces`): a word is one start piece then
    /// continuation pieces, greedy longest match. A model without pieces
    /// reads such a word as `<unk>`. Read in place; see [`Vocab`].
    vocab: Vocab,
    emb: I8Matrix,
    pos: F32s,
    out_bias: F32s,
    blocks: Vec<Layer>,
    ln_w: F32s,
    ln_b: F32s,
}

pub(crate) fn u32_at(b: &[u8], at: usize) -> Option<u32> {
    Some(u32::from_le_bytes(b.get(at..at + 4)?.try_into().ok()?))
}

/// A table of f32s in a model's bytes, read where it lies. Copied out, as
/// all of them used to be, the tables were 354 KB of heap for the English
/// model, held while the keyboard was hidden and the file's pages had been
/// let go of. A copy is still what a table that does not start on four bytes
/// in memory gets, and every table on a big-endian machine.
pub(crate) enum F32s {
    InPlace { at: usize, len: usize },
    Copied(Box<[f32]>),
}

impl F32s {
    /// The `n` values at `at`; `None` when `b` does not hold them all.
    pub(crate) fn read(b: &[u8], at: usize, n: usize) -> Option<F32s> {
        let table = b.get(at..at.checked_add(n.checked_mul(4)?)?)?;
        if as_f32s(table).is_some() {
            return Some(F32s::InPlace { at, len: n });
        }
        Some(F32s::Copied(table.chunks_exact(4).map(|c| f32::from_le_bytes([c[0], c[1], c[2], c[3]])).collect()))
    }

    /// The values, `b` being the bytes [`F32s::read`] was given.
    pub(crate) fn of<'a>(&'a self, b: &'a [u8]) -> &'a [f32] {
        match self {
            // A mapping and a vector stay where they are for as long as the
            // model owns them, so this holds as it did at the open.
            F32s::InPlace { at, len } => as_f32s(&b[*at..*at + *len * 4]).expect("the model's bytes have not moved"),
            F32s::Copied(values) => values,
        }
    }
}

/// `table` as the f32s it holds, when this machine can read them in place.
fn as_f32s(table: &[u8]) -> Option<&[f32]> {
    if cfg!(target_endian = "big") {
        return None;
    }
    // SAFETY: any four bytes are an f32.
    let (before, values, after) = unsafe { table.align_to::<f32>() };
    (before.is_empty() && after.is_empty()).then_some(values)
}

pub(crate) fn pad4(n: usize) -> usize {
    (n + 3) & !3
}

impl<B: AsRef<[u8]>> Lm<B> {
    /// What it reads: the bridge gives a mapped file's pages back through
    /// this while the keyboard is hidden.
    pub fn bytes(&self) -> &B {
        &self.bytes
    }

    /// Reads a `.wmlm`; `None` when the bytes are not one this reader trusts.
    pub fn open(bytes: B) -> Option<Lm<B>> {
        let b = bytes.as_ref();
        if b.get(0..4)? != MAGIC || u32_at(b, 4)? != VERSION {
            return None;
        }
        let header_len = u32_at(b, 8)? as usize;
        let header_bytes = b.get(12..12 + header_len)?;
        let end = header_bytes.iter().rposition(|&c| c != 0).map_or(0, |i| i + 1);
        let header: serde_json::Value = serde_json::from_slice(&header_bytes[..end]).ok()?;
        let num = |k: &str| header.get(k)?.as_u64().map(|v| v as usize);
        let (d, layers, heads, ff, ctx, vocab_len) =
            (num("d")?, num("layers")?, num("heads")?, num("ff")?, num("ctx")?, num("vocab")?);
        if d == 0 || heads == 0 || d % heads != 0 || layers == 0 || ctx == 0 || vocab_len < SPECIALS as usize {
            return None;
        }
        let name = header.get("name").and_then(|v| v.as_str()).unwrap_or("").to_string();
        let langs: Vec<String> = header
            .get("langs")
            .and_then(|v| v.as_array())
            .map(|a| a.iter().filter_map(|s| s.as_str().map(str::to_string)).collect())
            .unwrap_or_default();

        // The vocabulary.
        let mut at = 12 + header_len;
        let count = u32_at(b, at)? as usize;
        if count != vocab_len {
            return None;
        }
        at += 4;
        let (vocab, at) = Vocab::read(b, at, count, |_, _| false)?;
        let data_start = pad4(at);

        // The tensors, by name.
        let tensors = header.get("tensors")?.as_array()?;
        let mut by_name: HashMap<&str, (&serde_json::Value, usize, usize)> = HashMap::new();
        for t in tensors {
            let tname = t.get("name")?.as_str()?;
            let offset = t.get("offset")?.as_u64()? as usize;
            let len = t.get("bytes")?.as_u64()? as usize;
            by_name.insert(tname, (t, data_start + offset, len));
        }
        let shape = |t: &serde_json::Value| -> Option<Vec<usize>> {
            t.get("shape")?.as_array()?.iter().map(|v| v.as_u64().map(|v| v as usize)).collect()
        };
        let f32_tensor = |tname: &str, n: usize| -> Option<F32s> {
            let (t, at, len) = *by_name.get(tname)?;
            if t.get("dtype")?.as_str()? != "f32" || len != n * 4 {
                return None;
            }
            F32s::read(b, at, n)
        };
        let i8_matrix = |tname: &str, rows: usize, cols: usize| -> Option<I8Matrix> {
            let (t, at, len) = *by_name.get(tname)?;
            if t.get("dtype")?.as_str()? != "i8" {
                return None;
            }
            let s = shape(t)?;
            let (r, c) = if s.len() == 2 { (s[0], s[1]) } else { return None };
            if r != rows || c != cols || len != rows * cols + rows * 4 || at + len > b.len() {
                return None;
            }
            Some(I8Matrix { data: at, rows, cols, scales: F32s::read(b, at + rows * cols, rows)? })
        };
        let emb = i8_matrix("emb", vocab_len, d)?;
        let pos = f32_tensor("pos", ctx * d)?;
        let out_bias = f32_tensor("out_bias", vocab_len)?;
        let mut blocks = Vec::with_capacity(layers);
        for i in 0..layers {
            blocks.push(Layer {
                ln1_w: f32_tensor(&format!("l{i}.ln1.w"), d)?,
                ln1_b: f32_tensor(&format!("l{i}.ln1.b"), d)?,
                qkv: i8_matrix(&format!("l{i}.qkv.w"), 3 * d, d)?,
                qkv_b: f32_tensor(&format!("l{i}.qkv.b"), 3 * d)?,
                o: i8_matrix(&format!("l{i}.o.w"), d, d)?,
                o_b: f32_tensor(&format!("l{i}.o.b"), d)?,
                ln2_w: f32_tensor(&format!("l{i}.ln2.w"), d)?,
                ln2_b: f32_tensor(&format!("l{i}.ln2.b"), d)?,
                w1: i8_matrix(&format!("l{i}.w1.w"), ff, d)?,
                w1_b: f32_tensor(&format!("l{i}.w1.b"), ff)?,
                w2: i8_matrix(&format!("l{i}.w2.w"), d, ff)?,
                w2_b: f32_tensor(&format!("l{i}.w2.b"), d)?,
            });
        }
        let ln_w = f32_tensor("ln.w", d)?;
        let ln_b = f32_tensor("ln.b", d)?;
        Some(Lm { bytes, d, layers, heads, ff, ctx, name, langs, vocab, emb, pos, out_bias, blocks, ln_w, ln_b })
    }

    pub fn vocab_size(&self) -> usize {
        self.vocab.len()
    }

    /// The word token `id` stands for.
    pub fn word(&self, id: u32) -> Option<&str> {
        self.vocab.text(self.bytes.as_ref(), id)
    }

    /// The id of exactly `key` (a word as [`token_key`] leaves it), if the
    /// vocabulary holds it.
    pub fn id_of(&self, key: &str) -> Option<u32> {
        self.vocab.word_id(self.bytes.as_ref(), key)
    }

    /// The token a word before the caret becomes: its id, `<num>` for a
    /// number, `<unk>` for anything the vocabulary lacks.
    pub fn token_of(&self, word: &str) -> u32 {
        match token_key(word) {
            None => UNK,
            Some(key) => self.id_of(&key).unwrap_or(UNK),
        }
    }

    /// The tokens a word becomes: its own id, or its pieces when the model
    /// has them and can spell it, else `<unk>`.
    pub fn tokens_of(&self, word: &str) -> Vec<u32> {
        let Some(key) = token_key(word) else { return vec![UNK] };
        if let Some(id) = self.id_of(&key) {
            return vec![id];
        }
        self.pieces_of(&key).unwrap_or_else(|| vec![UNK])
    }

    /// `key` spelled in pieces, greedy longest match from the left, or
    /// `None` when a letter has no piece (or the model has none).
    pub fn pieces_of(&self, key: &str) -> Option<Vec<u32>> {
        pieces_greedy(&self.vocab, self.bytes.as_ref(), key)
    }

    /// Whether token `id` is a subword piece rather than a word.
    pub fn is_piece(&self, id: u32) -> bool {
        self.vocab.is_piece(self.bytes.as_ref(), id)
    }

    pub fn has_pieces(&self) -> bool {
        self.vocab.has_pieces()
    }

    /// How many tokens of context the model reads: everything after the
    /// prefix and the sentence start, leaving room for the word predicted.
    pub fn max_words(&self) -> usize {
        self.ctx.saturating_sub(5)
    }


    fn row(&self, m: &I8Matrix, r: usize) -> &[i8] {
        let b = self.bytes.as_ref();
        let s = &b[m.data + r * m.cols..m.data + (r + 1) * m.cols];
        // SAFETY: i8 and u8 share size and alignment; the slice is the
        // matrix's own bytes.
        unsafe { std::slice::from_raw_parts(s.as_ptr() as *const i8, s.len()) }
    }

    /// `out = W x + b`, with `x` quantised to int8 once.
    fn matvec(&self, m: &I8Matrix, bias: &F32s, x: &[f32], xq: &mut Vec<i8>, out: &mut [f32]) {
        let b = self.bytes.as_ref();
        let (scales, bias) = (m.scales.of(b), bias.of(b));
        let sx = quantize(x, xq);
        for r in 0..m.rows {
            let acc = dot_i8(self.row(m, r), xq) as f32;
            out[r] = acc * sx * scales[r] + bias.get(r).copied().unwrap_or(0.0);
        }
    }

    /// The scale and the bias of every token's logit, for [`Lm::logit`]:
    /// looked up once for a pass over the vocabulary.
    fn output(&self) -> (&[f32], &[f32]) {
        let b = self.bytes.as_ref();
        (self.emb.scales.of(b), self.out_bias.of(b))
    }

    /// Token `id`'s logit where the final vector is `last`, quantised at
    /// `scale`: what [`Lm::matvec`] over the embedding table puts in its row.
    fn logit(&self, (scales, bias): (&[f32], &[f32]), id: usize, last: &[i8], scale: f32) -> f32 {
        dot_i8(self.row(&self.emb, id), last) as f32 * scale * scales[id] + bias[id]
    }

    /// The embedding of token `id`, dequantised.
    fn embed(&self, id: u32, out: &mut [f32]) {
        let r = (id as usize).min(self.emb.rows - 1);
        let row = self.row(&self.emb, r);
        let s = self.emb.scales.of(self.bytes.as_ref())[r];
        for (o, &w) in out.iter_mut().zip(row) {
            *o = w as f32 * s;
        }
    }
}

/// `key` spelled in `vocab`'s pieces, greedy longest match from the left
/// (`tools/wmlm/common.py`'s `Pieces.encode`), or `None` when a letter has
/// no piece or the model has none. Shared with the punctuation model's reader
/// (`punct.rs`), whose vocabulary carries the same two kinds of piece.
pub(crate) fn pieces_greedy(vocab: &Vocab, b: &[u8], key: &str) -> Option<Vec<u32>> {
    if !vocab.has_pieces() || key == "<num>" {
        return None;
    }
    // Where each character starts, and the end: a piece is a run of whole
    // characters, sliced out of `key` without a copy.
    let bounds: Vec<usize> = key.char_indices().map(|(at, _)| at).chain(std::iter::once(key.len())).collect();
    let chars = bounds.len() - 1;
    let mut out = Vec::new();
    let mut i = 0;
    while i < chars {
        let mut taken = 0;
        for j in (i + 1..=chars.min(i + MAX_PIECE)).rev() {
            if let Some(id) = vocab.piece_id(b, i == 0, &key[bounds[i]..bounds[j]]) {
                out.push(id);
                taken = j;
                break;
            }
        }
        if taken == 0 {
            return None;
        }
        i = taken;
    }
    Some(out)
}

/// The key a word is scored under: the engine's fold ([`word_key::of_str`])
/// with the edges trimmed of punctuation, as `tools/wmlm/common.py` does it.
/// `None` for something that is not a word; a word with a digit in it is
/// `<num>`'s key.
pub fn token_key(word: &str) -> Option<String> {
    let folded = word_key::of_str(word).replace('\u{2019}', "'");
    let keep = |c: char| c.is_alphanumeric() || c == '\'' || c == '-' || c == '_';
    let trimmed = folded.trim_matches(|c: char| !keep(c));
    if trimmed.is_empty() || trimmed.chars().any(|c| !keep(c)) {
        return None;
    }
    if trimmed.chars().any(|c| c.is_ascii_digit() || c.is_numeric()) {
        return Some("<num>".to_string());
    }
    if trimmed.chars().all(|c| c == '\'' || c == '-') {
        return None;
    }
    Some(trimmed.to_string())
}

/// `x` as int8 into `out`; returns the scale (`x ≈ out * scale`).
pub(crate) fn quantize(x: &[f32], out: &mut Vec<i8>) -> f32 {
    out.clear();
    let max = x.iter().fold(0.0f32, |m, v| m.max(v.abs()));
    if max == 0.0 {
        out.resize(x.len(), 0);
        return 1.0;
    }
    let scale = max / 127.0;
    let inv = 1.0 / scale;
    out.extend(x.iter().map(|v| (v * inv).round().clamp(-127.0, 127.0) as i8));
    scale
}

pub(crate) fn layer_norm(x: &[f32], w: &[f32], b: &[f32], out: &mut [f32]) {
    let n = x.len() as f32;
    let mean = x.iter().sum::<f32>() / n;
    let var = x.iter().map(|v| (v - mean) * (v - mean)).sum::<f32>() / n;
    let inv = 1.0 / (var + 1e-5).sqrt();
    for i in 0..x.len() {
        out[i] = (x[i] - mean) * inv * w[i] + b[i];
    }
}

pub(crate) fn gelu(x: f32) -> f32 {
    const C: f32 = 0.797_884_56; // sqrt(2 / pi)
    0.5 * x * (1.0 + (C * (x + 0.044715 * x * x * x)).tanh())
}

/// What the model said after one context, kept small: its final vector as the
/// logits read it, and what normalises them.
struct Known {
    tokens: Vec<u32>,
    last: Vec<i8>,
    scale: f32,
    log_z: f32,
}

/// Every token's log-probability after `tokens`.
struct Dist {
    tokens: Vec<u32>,
    logprobs: Vec<f32>,
    entropy: Option<f32>,
}

/// A context read so far and the model's distribution over the word after
/// it. One per thread of use; it holds the attention cache.
pub struct Session<B: AsRef<[u8]> = Vec<u8>> {
    lm: Arc<Lm<B>>,
    /// The tokens the network has read.
    tokens: Vec<u32>,
    /// The context asked for, when the network has not been taken there yet
    /// ([`Session::arrive`]).
    want: Option<Vec<u32>>,
    /// The sentence's own context ([`Session::set_sentence`]), empty until one is named.
    sentence: Vec<u32>,
    /// Per layer, `T * d` keys and values of the tokens read.
    keys: Vec<Vec<f32>>,
    values: Vec<Vec<f32>>,
    /// The hidden state of the last token read, after the final norm.
    last: Vec<f32>,
    /// The last whole distribution worth keeping, whichever context the
    /// session has moved to since.
    dist: Option<Dist>,
    /// The contexts asked about last, oldest first.
    known: VecDeque<Known>,
    /// Piece-spelled scores for the context asked for, by [`token_key`].
    /// Cleared whenever that changes; spelling a word in
    /// [`Session::logprob`], which walks on and comes back, does not clear it.
    spelled: HashMap<String, Option<f32>>,
    /// Words read as if the vocabulary lacked them ([`Session::mask`]).
    masked: std::collections::HashSet<String>,
    // Scratch.
    x: Vec<f32>,
    h: Vec<f32>,
    qkv: Vec<f32>,
    attn: Vec<f32>,
    ff: Vec<f32>,
    tmp: Vec<f32>,
    xq: Vec<i8>,
    /// Tokens pushed through the network, for tests that prove a cache hit
    /// takes no step.
    #[cfg(test)]
    steps: usize,
}

impl<B: AsRef<[u8]>> Session<B> {
    pub fn new(lm: Arc<Lm<B>>) -> Session<B> {
        let d = lm.d;
        let layers = lm.layers;
        let ff = lm.ff;
        Session {
            lm,
            tokens: Vec::new(),
            want: None,
            sentence: Vec::new(),
            keys: vec![Vec::new(); layers],
            values: vec![Vec::new(); layers],
            last: vec![0.0; d],
            dist: None,
            known: VecDeque::new(),
            x: vec![0.0; d],
            h: vec![0.0; d],
            qkv: vec![0.0; 3 * d],
            attn: vec![0.0; d],
            ff: vec![0.0; ff],
            tmp: vec![0.0; d],
            xq: Vec::new(),
            spelled: HashMap::new(),
            masked: std::collections::HashSet::new(),
            #[cfg(test)]
            steps: 0,
        }
    }

    /// Reads `words` (as [`token_key`] leaves them) as if the vocabulary did
    /// not hold them: spelled in pieces, never listed, never ranked. For the
    /// sentence harness, so a word taken out of the word lists to stand for a
    /// name or a new word is one the model has not seen either.
    pub fn mask(&mut self, words: std::collections::HashSet<String>) {
        self.masked = words;
        self.spelled.clear();
    }

    /// The vocabulary id of `key`, unless it is masked.
    fn listed_id(&self, key: &str) -> Option<u32> {
        if !self.masked.is_empty() && self.masked.contains(key) {
            return None;
        }
        self.lm.id_of(key)
    }

    pub fn lm(&self) -> &Lm<B> {
        &self.lm
    }

    /// The tokens a context is read as: the prefix, `<s>`, then the last
    /// words that fit. A leading sentence sentinel is dropped (the `<s>` is
    /// always there); a word the vocabulary lacks is `<unk>`.
    pub fn tokens_for(&self, prefix: Prefix, words: &[&str]) -> Vec<u32> {
        let lm = &self.lm;
        let mut out = Vec::with_capacity(words.len() + 4);
        out.push(REG_NEUTRAL + (prefix.register.min(2) as u32));
        out.push(FIELD_OTHER + (prefix.field.min(3) as u32));
        out.push(LANG_0 + (prefix.lang.min(3) as u32));
        out.push(BOS);
        let mut body: Vec<u32> = Vec::with_capacity(words.len());
        for w in words.iter().copied().filter(|w| !w.starts_with('\u{1}') && !w.is_empty()) {
            body.extend(lm.tokens_of(w));
        }
        // The last tokens that fit; an unknown word spelled in pieces costs a
        // few of them.
        let keep = lm.max_words();
        let start = body.len().saturating_sub(keep);
        out.extend_from_slice(&body[start..]);
        out
    }

    /// Reads `words` (nearest the caret last) under `prefix`, reusing
    /// whatever of the previous context still stands.
    pub fn set_context(&mut self, prefix: Prefix, words: &[&str]) {
        let tokens = self.tokens_for(prefix, words);
        self.set_tokens(&tokens);
    }

    /// [`Session::set_context`] for the sentence being written, not a reading
    /// asked about in passing. A sentence grown by a word looks like a step
    /// aside from the one before it, and only this tells the two apart.
    pub fn set_sentence(&mut self, prefix: Prefix, words: &[&str]) {
        self.set_context(prefix, words);
        self.sentence = self.tokens().to_vec();
    }

    pub fn set_tokens(&mut self, tokens: &[u32]) {
        let tokens = &tokens[..tokens.len().min(self.lm.ctx)];
        if self.tokens() == tokens {
            return;
        }
        self.spelled.clear();
        self.want = Some(tokens.to_vec());
    }

    /// Takes the network to the context asked for. The common prefix's keys
    /// and values are kept and the rest read again; the last position's hidden
    /// state is only there for the last token, so that one is always read.
    fn arrive(&mut self) {
        let Some(tokens) = self.want.take() else { return };
        if tokens == self.tokens {
            return;
        }
        let common = self.tokens.iter().zip(&tokens).take_while(|(a, b)| a == b).count();
        let d = self.lm.d;
        let keep = common.min(tokens.len().saturating_sub(1));
        self.tokens.truncate(keep);
        for l in 0..self.lm.layers {
            self.keys[l].truncate(keep * d);
            self.values[l].truncate(keep * d);
        }
        for &t in &tokens[keep..] {
            self.step(t);
        }
    }

    /// One token through the network; its keys and values join the cache.
    fn step(&mut self, token: u32) {
        #[cfg(test)]
        {
            self.steps += 1;
        }
        let lm = self.lm.clone();
        let d = lm.d;
        let pos = self.tokens.len();
        self.tokens.push(token);
        let b = lm.bytes.as_ref();
        lm.embed(token, &mut self.x);
        let at_pos = &lm.pos.of(b)[pos * d..(pos + 1) * d];
        for i in 0..d {
            self.x[i] += at_pos[i];
        }
        let heads = lm.heads;
        let dh = d / heads;
        let scale = 1.0 / (dh as f32).sqrt();
        for (l, layer) in lm.blocks.iter().enumerate() {
            layer_norm(&self.x, layer.ln1_w.of(b), layer.ln1_b.of(b), &mut self.h);
            lm.matvec(&layer.qkv, &layer.qkv_b, &self.h, &mut self.xq, &mut self.qkv);
            let (q, kv) = self.qkv.split_at(d);
            let (k, v) = kv.split_at(d);
            self.keys[l].extend_from_slice(k);
            self.values[l].extend_from_slice(v);
            let t = pos + 1;
            let keys = &self.keys[l];
            let values = &self.values[l];
            // Causal attention of the new token over everything so far.
            for hd in 0..heads {
                let q = &q[hd * dh..(hd + 1) * dh];
                let mut scores: Vec<f32> = (0..t)
                    .map(|j| {
                        let kj = &keys[j * d + hd * dh..j * d + (hd + 1) * dh];
                        q.iter().zip(kj).map(|(a, b)| a * b).sum::<f32>() * scale
                    })
                    .collect();
                let max = scores.iter().cloned().fold(f32::NEG_INFINITY, f32::max);
                let mut sum = 0.0;
                for s in scores.iter_mut() {
                    *s = (*s - max).exp();
                    sum += *s;
                }
                let out = &mut self.attn[hd * dh..(hd + 1) * dh];
                out.iter_mut().for_each(|o| *o = 0.0);
                for (j, w) in scores.iter().enumerate() {
                    let w = w / sum;
                    let vj = &values[j * d + hd * dh..j * d + (hd + 1) * dh];
                    for (o, v) in out.iter_mut().zip(vj) {
                        *o += w * v;
                    }
                }
            }
            lm.matvec(&layer.o, &layer.o_b, &self.attn, &mut self.xq, &mut self.tmp);
            for i in 0..d {
                self.x[i] += self.tmp[i];
            }
            layer_norm(&self.x, layer.ln2_w.of(b), layer.ln2_b.of(b), &mut self.h);
            lm.matvec(&layer.w1, &layer.w1_b, &self.h, &mut self.xq, &mut self.ff);
            for v in self.ff.iter_mut() {
                *v = gelu(*v);
            }
            lm.matvec(&layer.w2, &layer.w2_b, &self.ff, &mut self.xq, &mut self.tmp);
            for i in 0..d {
                self.x[i] += self.tmp[i];
            }
        }
        layer_norm(&self.x, lm.ln_w.of(b), lm.ln_b.of(b), &mut self.last);
    }

    /// The log-probability of every token after the context asked for: the
    /// network's steps to it, unless it is one of the known ones, and a pass
    /// over the vocabulary.
    fn logprobs(&mut self) -> Vec<f32> {
        let lm = self.lm.clone();
        let mut at = self.known.iter().position(|k| k.tokens == self.tokens());
        if at.is_none() {
            self.arrive();
            if self.tokens.is_empty() {
                // Nothing read: an empty prefix with a sentence start.
                let t = self.tokens_for(Prefix::default(), &[]);
                for &tok in &t {
                    self.step(tok);
                }
                at = self.known.iter().position(|k| k.tokens == t);
            }
        }
        let at = at.unwrap_or_else(|| {
            if self.known.len() >= KNOWN_MAX {
                self.known.pop_front();
            }
            let mut last = Vec::with_capacity(lm.d);
            let scale = quantize(&self.last, &mut last);
            self.known.push_back(Known { tokens: self.tokens.clone(), last, scale, log_z: 0.0 });
            self.known.len() - 1
        });
        let known = &mut self.known[at];
        let output = lm.output();
        let mut out: Vec<f32> = (0..lm.vocab_size()).map(|id| lm.logit(output, id, &known.last, known.scale)).collect();
        // Padding is never the next word.
        out[PAD as usize] = f32::NEG_INFINITY;
        let max = out.iter().cloned().fold(f32::NEG_INFINITY, f32::max);
        let sum: f32 = out.iter().map(|v| (v - max).exp()).sum();
        known.log_z = max + sum.ln();
        for v in out.iter_mut() {
            *v -= known.log_z;
        }
        out
    }

    /// Whether `dist` is the context asked for's.
    fn dist_stands(&self) -> bool {
        self.dist.as_ref().is_some_and(|d| d.tokens == self.tokens())
    }

    /// [`Session::distribution`], with room for what else is known of it.
    fn dist(&mut self) -> &mut Dist {
        if !self.dist_stands() {
            // Gone before the next is made, so there is never a second one.
            self.dist = None;
            let logprobs = self.logprobs();
            self.dist = Some(Dist { tokens: self.tokens().to_vec(), logprobs, entropy: None });
        }
        self.dist.as_mut().expect("just made")
    }

    /// The log-probability of every token coming next, computed once per
    /// context.
    pub fn distribution(&mut self) -> &[f32] {
        &self.dist().logprobs
    }

    /// ln P(`id` next | context).
    pub fn logprob_id(&mut self, id: u32) -> f32 {
        if id == PAD || id as usize >= self.lm.vocab_size() {
            return f32::NEG_INFINITY;
        }
        if self.dist_stands() {
            return self.dist().logprobs[id as usize];
        }
        if let Some(k) = self.known.iter().find(|k| k.tokens == self.tokens()) {
            return self.lm.logit(self.lm.output(), id as usize, &k.last, k.scale) - k.log_z;
        }
        let logprobs = self.logprobs();
        let own = logprobs[id as usize];
        // Kept for a rank or an entropy to follow, unless this is a step
        // aside from the context `dist` is about: a reading's second word, or
        // a word's next piece, asks for one number and goes back. The
        // sentence's own context is never a step aside.
        if self.tokens() == self.sentence || !self.dist.as_ref().is_some_and(|d| self.tokens().starts_with(&d.tokens)) {
            self.dist = Some(Dist { tokens: self.tokens().to_vec(), logprobs, entropy: None });
        }
        own
    }

    /// ln P(`word` next | context): a lookup for a word the vocabulary holds,
    /// the product over its pieces for one it can spell (each piece scored
    /// after the ones before it, the context then put back), and `None` when
    /// it can do neither: the model has no opinion about a word it cannot
    /// read.
    pub fn logprob(&mut self, word: &str) -> Option<f32> {
        let key = token_key(word)?;
        if key == "<num>" {
            return None;
        }
        if let Some(id) = self.listed_id(&key) {
            return Some(self.logprob_id(id));
        }
        // A glide preview asks the same pool on every frame of one stroke,
        // and the context does not move until the word commits. The first
        // frame pays the pieces; the rest are lookups.
        if let Some(score) = self.spelled.get(&key) {
            return *score;
        }
        let score = self.logprob_pieces(&key);
        if self.spelled.len() >= SPELLED_CACHE_MAX {
            self.spelled.clear();
        }
        self.spelled.insert(key, score);
        score
    }

    /// How many piece-spelled scores the current context remembers.
    #[cfg(test)]
    fn spelled_len(&self) -> usize {
        self.spelled.len()
    }

    /// [`Session::logprob`] for a word the vocabulary holds as one token,
    /// `None` for any other: one lookup, never a forward step. The strip
    /// asks this on every keystroke for every candidate; spelling each
    /// unknown one in pieces there cost six forward steps per candidate
    /// (decide time rose six-fold on the harness), so pieces are kept for
    /// the gate's one typed word and the revision's few candidates.
    pub fn logprob_listed(&mut self, word: &str) -> Option<f32> {
        let key = token_key(word)?;
        if key == "<num>" {
            return None;
        }
        let id = self.listed_id(&key)?;
        Some(self.logprob_id(id))
    }

    fn logprob_pieces(&mut self, key: &str) -> Option<f32> {
        let lm = self.lm.clone();
        let pieces = lm.pieces_of(key)?;
        if pieces.len() > MAX_WORD_PIECES || self.tokens().len() + pieces.len() > lm.ctx {
            return None;
        }
        let mut total = self.logprob_id(pieces[0]);
        if pieces.len() > 1 {
            let before = self.tokens().to_vec();
            let mut walked = before.clone();
            for w in pieces.windows(2) {
                walked.push(w[0]);
                self.want = Some(walked.clone());
                total += self.logprob_id(w[1]);
            }
            self.want = Some(before);
        }
        Some(total)
    }

    /// How many words the model would put before `word` here: 0 when it is
    /// the likeliest next word. `None` for a word the vocabulary does not
    /// hold as one token. One pass over the vocabulary.
    pub fn rank_of(&mut self, word: &str) -> Option<u32> {
        let key = token_key(word)?;
        let id = self.listed_id(&key)?;
        let lm = self.lm.clone();
        let dist = self.distribution();
        let own = dist[id as usize];
        let rank = dist
            .iter()
            .enumerate()
            .skip(SPECIALS as usize)
            .filter(|(i, &lp)| lp > own && !lm.is_piece(*i as u32))
            .count();
        Some(rank as u32)
    }

    /// The entropy of the next-word distribution, in nats: low when the
    /// model is sure what comes next, high when anything could.
    pub fn entropy(&mut self) -> f32 {
        let dist = self.dist();
        let logprobs = &dist.logprobs;
        *dist
            .entropy
            .get_or_insert_with(|| -logprobs.iter().filter(|lp| lp.is_finite()).map(|&lp| lp.exp() * lp).sum::<f32>())
    }

    /// The `k` likeliest next words (specials left out) above `min_logprob`,
    /// best first.
    pub fn top(&mut self, k: usize, min_logprob: f32) -> Vec<(String, f32)> {
        let lm = self.lm.clone();
        let dist = self.distribution();
        let mut best: Vec<(u32, f32)> = Vec::with_capacity(k + 1);
        for (id, &lp) in dist.iter().enumerate().skip(SPECIALS as usize) {
            if lp < min_logprob || lm.is_piece(id as u32) {
                continue;
            }
            if best.len() < k || lp > best[best.len() - 1].1 {
                let at = best.partition_point(|(_, b)| *b >= lp);
                best.insert(at, (id as u32, lp));
                if best.len() > k {
                    best.pop();
                }
            }
        }
        best.into_iter().filter_map(|(id, lp)| self.lm.word(id).map(|w| (w.to_string(), lp))).collect()
    }

    /// Whether the model thinks the sentence is over: `</s>` leads the
    /// distribution.
    pub fn sentence_ends(&mut self) -> bool {
        let dist = self.distribution();
        let eos = dist[EOS as usize];
        dist.iter().enumerate().all(|(i, &v)| i == EOS as usize || v <= eos)
    }

    /// Up to `n` words the model would write next, greedily, each at least
    /// `min_prob` likely at its step, stopping at a sentence end. Returns the
    /// words and the joint log-probability. The context is left extended by
    /// them; call [`Session::set_context`] to go back.
    pub fn generate(&mut self, n: usize, min_prob: f32) -> (Vec<String>, f32) {
        // The context is left extended by the generated words, so a
        // piece-spelled score from before this call is no longer valid.
        self.spelled.clear();
        let mut out = Vec::new();
        let mut total = 0.0;
        let min_lp = min_prob.ln();
        for _ in 0..n {
            if self.tokens().len() >= self.lm.ctx {
                break;
            }
            let lm = self.lm.clone();
            let dist = self.distribution();
            let mut best = (EOS, f32::NEG_INFINITY);
            for (id, &lp) in dist.iter().enumerate() {
                let id = id as u32;
                if (id < SPECIALS && id != EOS) || id == UNK || lm.is_piece(id) {
                    continue;
                }
                if lp > best.1 {
                    best = (id, lp);
                }
            }
            if best.0 == EOS || best.1 < min_lp {
                break;
            }
            total += best.1;
            out.push(self.lm.word(best.0).unwrap_or("").to_string());
            let mut longer = self.tokens().to_vec();
            longer.push(best.0);
            self.want = Some(longer);
        }
        (out, total)
    }

    /// The context the session answers for, whether or not the network has
    /// read it yet.
    pub fn tokens(&self) -> &[u32] {
        self.want.as_deref().unwrap_or(&self.tokens)
    }

    /// How well each of `candidates` fits where the word before `follower`
    /// stands, after `context`: ln P(candidate | context) + ln P(follower |
    /// context, candidate). `None` for a candidate or follower the model does
    /// not know. The context the session held is put back afterwards.
    pub fn revise(&mut self, prefix: Prefix, context: &[&str], candidates: &[&str], follower: &str) -> Vec<Option<f32>> {
        self.revise_all(prefix, context, candidates, &[follower], f32::NEG_INFINITY)
    }

    /// [`Session::revise`] with every word after the judged one in sight:
    /// ln P(candidate | context) + Σ ln P(follower_i | context, candidate,
    /// followers before it).
    ///
    /// `candidates[0]` is the word as typed, and the rest are asked for only
    /// as far as they can still beat it by `margin`: a log-probability is
    /// never above 0, so a sum that has fallen short stays short, and each
    /// further follower costs a step and a pass over the vocabulary. `None`
    /// where a word cannot be read, for a candidate that cannot reach the
    /// margin, and for all of them when the typed word cannot be read.
    pub fn revise_all(
        &mut self,
        prefix: Prefix,
        context: &[&str],
        candidates: &[&str],
        followers: &[&str],
        margin: f32,
    ) -> Vec<Option<f32>> {
        let before = self.tokens().to_vec();
        let mut out = vec![None; candidates.len()];
        let mut typed: Option<f32> = None;
        for (i, candidate) in candidates.iter().enumerate() {
            self.set_context(prefix, context);
            let mut score = self.logprob(candidate);
            let mut with: Vec<&str> = context.to_vec();
            with.push(candidate);
            for follower in followers {
                let Some(s) = score else { break };
                // The caller's own subtraction, so the two never disagree.
                if typed.is_some_and(|t| s - t < margin) {
                    score = None;
                    break;
                }
                self.set_context(prefix, &with);
                score = self.logprob(follower).map(|f| s + f);
                with.push(follower);
            }
            out[i] = score;
            if i == 0 {
                if score.is_none() {
                    break;
                }
                typed = score;
            }
        }
        self.set_tokens(&before);
        out
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn token_keys_follow_the_python_rules() {
        assert_eq!(Some("hello".to_string()), token_key("Hello,"));
        assert_eq!(Some("don't".to_string()), token_key("“Don’t”"));
        assert_eq!(Some("well-paid".to_string()), token_key("well-paid"));
        assert_eq!(Some("<num>".to_string()), token_key("2nd"));
        assert_eq!(None, token_key("..."));
        assert_eq!(None, token_key("--"));
        assert_eq!(None, token_key("a.b"));
    }

    #[test]
    fn quantisation_round_trips_within_a_step() {
        let x = [0.5f32, -1.0, 0.25, 3.0];
        let mut q = Vec::new();
        let s = quantize(&x, &mut q);
        for (v, &qv) in x.iter().zip(&q) {
            assert!((v - qv as f32 * s).abs() <= s / 2.0 + 1e-6);
        }
    }

    /// A tiny model written the way export.py writes one: d 4, one layer,
    /// two heads, ff 8, ctx 8, the sixteen specials plus two words.
    fn tiny_model() -> Vec<u8> {
        tiny_model_with(&[])
    }

    /// [`tiny_model`] with `extra` after its two words, for pieces.
    fn tiny_model_with(extra: &[&str]) -> Vec<u8> {
        let (d, ff, ctx, vocab) = (4usize, 8usize, 8usize, 18 + extra.len());
        let mut tensors = Vec::new();
        let mut data: Vec<u8> = Vec::new();
        let mut add = |name: &str, shape: &[usize], dtype: &str, data: &mut Vec<u8>| {
            let n: usize = shape.iter().product();
            let offset = data.len();
            let bytes = if dtype == "i8" {
                let rows = shape[0];
                let mut b: Vec<u8> = (0..n).map(|i| ((i * 7 % 13) as i8 - 6) as u8).collect();
                for _ in 0..rows {
                    b.extend_from_slice(&0.05f32.to_le_bytes());
                }
                b
            } else {
                let mut b = Vec::new();
                for i in 0..n {
                    let v = if name.ends_with(".w") || name == "ln.w" { 1.0f32 } else { (i % 3) as f32 * 0.01 };
                    b.extend_from_slice(&v.to_le_bytes());
                }
                b
            };
            let len = bytes.len();
            data.extend_from_slice(&bytes);
            while data.len() % 4 != 0 {
                data.push(0);
            }
            let shape_s: Vec<String> = shape.iter().map(|v| v.to_string()).collect();
            tensors.push(format!(
                "{{\"name\":\"{name}\",\"shape\":[{}],\"dtype\":\"{dtype}\",\"offset\":{offset},\"bytes\":{len}}}",
                shape_s.join(",")
            ));
        };
        add("emb", &[vocab, d], "i8", &mut data);
        add("pos", &[ctx, d], "f32", &mut data);
        add("out_bias", &[vocab], "f32", &mut data);
        add("l0.ln1.w", &[d], "f32", &mut data);
        add("l0.ln1.b", &[d], "f32", &mut data);
        add("l0.qkv.w", &[3 * d, d], "i8", &mut data);
        add("l0.qkv.b", &[3 * d], "f32", &mut data);
        add("l0.o.w", &[d, d], "i8", &mut data);
        add("l0.o.b", &[d], "f32", &mut data);
        add("l0.ln2.w", &[d], "f32", &mut data);
        add("l0.ln2.b", &[d], "f32", &mut data);
        add("l0.w1.w", &[ff, d], "i8", &mut data);
        add("l0.w1.b", &[ff], "f32", &mut data);
        add("l0.w2.w", &[d, ff], "i8", &mut data);
        add("l0.w2.b", &[d], "f32", &mut data);
        add("ln.w", &[d], "f32", &mut data);
        add("ln.b", &[d], "f32", &mut data);
        let header = format!(
            "{{\"d\":{d},\"layers\":1,\"heads\":2,\"ff\":{ff},\"ctx\":{ctx},\"vocab\":{vocab},\"name\":\"tiny\",\"langs\":[\"en\"],\"tensors\":[{}]}}",
            tensors.join(",")
        );
        let mut header_bytes = header.into_bytes();
        while header_bytes.len() % 4 != 0 {
            header_bytes.push(0);
        }
        let mut out = Vec::new();
        out.extend_from_slice(MAGIC);
        out.extend_from_slice(&VERSION.to_le_bytes());
        out.extend_from_slice(&(header_bytes.len() as u32).to_le_bytes());
        out.extend_from_slice(&header_bytes);
        let mut words = vec![
            "<pad>", "<s>", "</s>", "<unk>", "<num>", "<reg:neutral>", "<reg:casual>", "<reg:formal>", "<field:other>",
            "<field:chat>", "<field:email>", "<field:search>", "<lang:0>", "<lang:1>", "<lang:2>", "<lang:3>", "hello", "world",
        ];
        words.extend_from_slice(extra);
        out.extend_from_slice(&(words.len() as u32).to_le_bytes());
        for w in words {
            out.extend_from_slice(&(w.len() as u16).to_le_bytes());
            out.extend_from_slice(w.as_bytes());
        }
        while out.len() % 4 != 0 {
            out.push(0);
        }
        out.extend_from_slice(&data);
        out
    }

    #[test]
    fn a_tiny_model_opens_scores_and_reuses_its_context() {
        let lm = Arc::new(Lm::open(tiny_model()).expect("the tiny model opens"));
        assert_eq!(18, lm.vocab_size());
        assert_eq!(Some(16), lm.id_of("hello"));
        assert_eq!(UNK, lm.token_of("nothing"));
        let mut s = Session::new(lm.clone());
        s.set_context(Prefix::default(), &["hello"]);
        let dist = s.distribution().to_vec();
        let total: f64 = dist.iter().filter(|v| v.is_finite()).map(|v| (*v as f64).exp()).sum();
        assert!((total - 1.0).abs() < 1e-3, "a distribution sums to one: {total}");
        assert!(s.logprob("world").is_some());
        assert!(s.logprob("nothing").is_none());
        assert!(s.logprob("42").is_none());
        let tokens = s.tokens().to_vec();
        s.set_context(Prefix::default(), &["hello", "world"]);
        assert_eq!(tokens.len() + 1, s.tokens().len());
        let longer = s.tokens().to_vec();
        // Back to the shorter context: the common prefix is kept, the
        // distribution recomputed.
        s.set_context(Prefix::default(), &["hello"]);
        assert_eq!(tokens, s.tokens());
        let again = s.distribution().to_vec();
        assert_eq!(dist, again);
        // Revising puts the context back.
        s.set_tokens(&longer);
        let scores = s.revise(Prefix::default(), &["hello"], &["world", "hello", "nothing"], "world");
        assert!(scores[0].is_some() && scores[1].is_some() && scores[2].is_none());
        assert_eq!(longer, s.tokens());
        assert!(s.top(3, f32::NEG_INFINITY).len() == 2);
    }

    #[test]
    fn a_model_with_pieces_spells_and_remembers_the_words_it_does_not_list() {
        let lm = Arc::new(
            Lm::open(tiny_model_with(&["\u{2581}qu", "##ick", "\u{2581}a", "##a"])).expect("the tiny model opens"),
        );
        let (qu, ick) = (18, 19);
        assert_eq!(Some(vec![qu, ick]), lm.pieces_of("quick"));
        assert_eq!(vec![qu, ick], lm.tokens_of("quick"));
        // A word the vocabulary holds stays one token, and a letter with no
        // piece leaves the word unspellable.
        assert_eq!(vec![16], lm.tokens_of("hello"));
        assert_eq!(None, lm.pieces_of("zebra"));
        assert_eq!(vec![UNK], lm.tokens_of("zebra"));
        assert!(lm.is_piece(qu) && lm.is_piece(ick) && !lm.is_piece(16));

        let mut s = Session::new(lm.clone());
        s.set_context(Prefix::default(), &["hello"]);
        let tokens = s.tokens().to_vec();
        let dist = s.distribution().to_vec();
        let first = s.logprob_id(qu);
        let spelled = s.logprob("quick").expect("two pieces fit");
        assert!(spelled.is_finite() && spelled < first, "{spelled} costs more than its first piece {first}");
        // Spelling walks the session forward and has to put it back.
        assert_eq!(tokens, s.tokens());
        assert_eq!(dist, s.distribution().to_vec());
        assert_eq!(None, s.logprob_listed("quick"));
        // The score is remembered for this context: the second ask is a
        // lookup, not another forward pass.
        assert_eq!(1, s.spelled_len());
        let steps = s.steps;
        assert_eq!(Some(spelled), s.logprob("quick"));
        assert_eq!(steps, s.steps, "a remembered spelling takes no step");
        // Asking for the same context again is not a change: a preview that
        // re-reads it before every frame keeps the cache, even before the
        // distribution has been rebuilt.
        s.set_context(Prefix::default(), &["hello"]);
        assert_eq!(1, s.spelled_len());
        s.dist = None;
        s.set_context(Prefix::default(), &["hello"]);
        assert_eq!(1, s.spelled_len());
        assert_eq!(dist, s.distribution().to_vec(), "the same tokens rebuild the same distribution");
        // A second unlisted word keeps the first: the restore after spelling
        // must not look like a context change.
        assert!(s.logprob("aa").is_some());
        assert_eq!(2, s.spelled_len());
        // Generation extends the context, so scores from before it must go.
        s.generate(1, 0.0);
        assert_eq!(0, s.spelled_len());
        // Moving the context forgets every spelling made under the old one.
        s.set_context(Prefix::default(), &["world"]);
        assert_eq!(0, s.spelled_len());
        // Growing it does too: the next-word distribution has changed.
        s.set_context(Prefix::default(), &["hello"]);
        assert!(s.logprob("quick").is_some());
        assert_eq!(1, s.spelled_len());
        s.set_context(Prefix::default(), &["hello", "world"]);
        assert_eq!(0, s.spelled_len());
        // Past MAX_WORD_PIECES the model has no opinion.
        assert_eq!(None, s.logprob("aaaaaaa"));
        // Pieces are never offered as next words.
        assert_eq!(2, s.top(8, f32::NEG_INFINITY).len());
    }

    /// Every answer of a session that wanders is the one a session opened on
    /// that context gives, to the bit: over contexts left and come back to,
    /// prefixes, sentences past the context window, words spelled in pieces
    /// and masked ones.
    #[test]
    fn a_wandering_session_answers_as_a_fresh_one() {
        let words = ["hello", "world", "quick", "aa", "aquick", "zebra", "42", ""];
        let lm = Arc::new(
            Lm::open(tiny_model_with(&["\u{2581}qu", "##ick", "\u{2581}a", "##a", "##qu"])).expect("the tiny model opens"),
        );
        let mut seed = 0x2545_f491_4f6c_dd1du64;
        let mut roll = |n: usize| {
            seed ^= seed << 13;
            seed ^= seed >> 7;
            seed ^= seed << 17;
            (seed >> 33) as usize % n
        };
        let mut s = Session::new(lm.clone());
        let mut contexts: Vec<(Prefix, Vec<&str>)> = vec![(Prefix::default(), vec!["hello"])];
        s.set_context(contexts[0].0, &contexts[0].1);
        let mut here = contexts[0].clone();
        let mut masked = std::collections::HashSet::new();
        for turn in 0..4000 {
            if turn == 2000 {
                masked.insert("hello".to_string());
                s.mask(masked.clone());
            }
            if roll(3) > 0 {
                here = contexts[roll(contexts.len())].clone();
                match roll(5) {
                    0 => here.1.push(words[roll(words.len())]),
                    1 => drop(here.1.pop()),
                    2 => here.0.register = roll(3) as u8,
                    _ => {}
                }
                if roll(2) == 0 {
                    s.set_sentence(here.0, &here.1);
                } else {
                    s.set_context(here.0, &here.1);
                }
                contexts.push(here.clone());
                if contexts.len() > 60 {
                    contexts.remove(0);
                }
            }
            let mut fresh = Session::new(lm.clone());
            fresh.mask(masked.clone());
            fresh.set_context(here.0, &here.1);
            assert_eq!(fresh.tokens(), s.tokens());
            let word = words[roll(words.len())];
            let bits = |v: Option<f32>| v.map(f32::to_bits);
            match roll(8) {
                0 | 1 => assert_eq!(bits(fresh.logprob(word)), bits(s.logprob(word)), "{word} after {here:?}"),
                2 => assert_eq!(bits(fresh.logprob_listed(word)), bits(s.logprob_listed(word))),
                3 => assert_eq!(fresh.rank_of(word), s.rank_of(word)),
                4 => assert_eq!(fresh.entropy().to_bits(), s.entropy().to_bits()),
                5 => assert_eq!(fresh.top(3, -9.0), s.top(3, -9.0)),
                6 => {
                    let before = s.tokens().to_vec();
                    assert_eq!(fresh.generate(2, 0.0), s.generate(2, 0.0));
                    assert_eq!(fresh.tokens(), s.tokens());
                    s.set_tokens(&before);
                }
                _ => {
                    let candidates = [words[roll(6)], words[roll(6)]];
                    let context = contexts[roll(contexts.len())].clone();
                    let (a, b) = (
                        fresh.revise_all(context.0, &context.1, &candidates, &["world", "aa"], 0.5),
                        s.revise_all(context.0, &context.1, &candidates, &["world", "aa"], 0.5),
                    );
                    assert_eq!(a.iter().map(|v| bits(*v)).collect::<Vec<_>>(), b.iter().map(|v| bits(*v)).collect::<Vec<_>>());
                }
            }
            assert_eq!(fresh.sentence_ends(), {
                let ends = s.sentence_ends();
                assert!(s.known.len() <= KNOWN_MAX);
                ends
            });
        }
    }

    /// What the keyboard takes from a revision, the reading that beats the
    /// typed word by the margin and by the most, is the same whether the readings
    /// that cannot get there are followed to the end or not.
    #[test]
    fn a_revision_cut_short_offers_the_same_word() {
        // Few that cannot be read, and few that need room for their pieces.
        let words = ["hello", "world", "hello", "world", "hello", "world", "hello", "world", "quick", "aa", "zebra"];
        let lm = Arc::new(
            Lm::open(tiny_model_with(&["\u{2581}qu", "##ick", "\u{2581}a", "##a", "##qu"])).expect("the tiny model opens"),
        );
        let mut seed = 0x9e37_79b9_7f4a_7c15u64;
        let mut roll = |n: usize| {
            seed ^= seed << 13;
            seed ^= seed >> 7;
            seed ^= seed << 17;
            (seed >> 33) as usize % n
        };
        // As `SuggestionEngine.contextRevision` picks.
        let pick = |scores: &[Option<f32>], margin: f32| -> Option<usize> {
            let typed = scores[0]?;
            let (mut best, mut gain) = (None, margin);
            for (i, score) in scores.iter().enumerate().skip(1) {
                let Some(score) = score else { continue };
                if score - typed >= gain {
                    (best, gain) = (Some(i), score - typed);
                }
            }
            best
        };
        let (mut cut, mut offered, mut unread) = (0, 0, 0);
        for turn in 0..3000 {
            // The tiny model has no strong opinions, so small margins too.
            let margin = [0.0, 0.05, 0.3, 3.0][turn % 4];
            let mut some = |least: usize, most: usize| -> Vec<&str> {
                (0..least + roll(most - least + 1)).map(|_| words[roll(words.len())]).collect()
            };
            let (context, candidates, followers) = (some(0, 3), some(1, 6), some(1, 4));
            let mut whole = Session::new(lm.clone());
            let mut short = Session::new(lm.clone());
            short.set_sentence(Prefix::default(), &context);
            let held = short.tokens().to_vec();
            let all = whole.revise_all(Prefix::default(), &context, &candidates, &followers, f32::NEG_INFINITY);
            let kept = short.revise_all(Prefix::default(), &context, &candidates, &followers, margin);
            assert_eq!(held, short.tokens(), "the sentence is put back");
            assert_eq!(all.len(), kept.len());
            assert_eq!(all[0].map(f32::to_bits), kept[0].map(f32::to_bits));
            assert_eq!(pick(&all, margin), pick(&kept, margin), "{candidates:?} before {followers:?}");
            for (a, b) in all.iter().zip(&kept) {
                match (a, b) {
                    (Some(a), Some(b)) => assert_eq!(a.to_bits(), b.to_bits()),
                    (Some(a), None) => {
                        cut += 1;
                        assert!(all[0].is_none_or(|typed| a - typed < margin));
                    }
                    (None, b) => assert!(b.is_none()),
                }
            }
            offered += usize::from(pick(&kept, margin).is_some());
            unread += usize::from(all[0].is_none());
        }
        assert!(cut > 500 && offered > 100 && unread > 100, "{cut} cut, {offered} offered, {unread} unread");
    }

    #[test]
    fn a_context_costs_a_step_only_when_something_is_asked_in_it() {
        let lm = Arc::new(Lm::open(tiny_model()).expect("the tiny model opens"));
        let mut s = Session::new(lm);
        let (one, two) = (["hello"], ["hello", "world"]);
        s.set_context(Prefix::default(), &one);
        assert_eq!(0, s.steps);
        let first = s.logprob("world");
        // The prefix, `<s>` and the word.
        assert_eq!(5, s.steps);
        assert!(s.dist_stands(), "kept for a rank or an entropy to follow");
        // A step aside and back, as a reading of two words asks.
        s.set_context(Prefix::default(), &two);
        let second = s.logprob("hello");
        assert_eq!(6, s.steps);
        assert!(!s.dist_stands(), "the sentence's own distribution stays");
        s.set_context(Prefix::default(), &one);
        assert!(s.dist_stands());
        assert_eq!(first, s.logprob("world"));
        s.entropy();
        s.set_context(Prefix::default(), &two);
        assert_eq!(second, s.logprob("hello"));
        assert_eq!(6, s.steps, "both contexts are remembered");
        // Even the whole distribution of one needs no step.
        s.rank_of("hello");
        assert_eq!(6, s.steps);
    }

    /// The first question after a commit makes the pass that the rank and the
    /// entropy behind it read, though the new sentence begins with the old.
    #[test]
    fn a_sentence_grown_by_a_word_keeps_its_first_pass() {
        let lm = Arc::new(Lm::open(tiny_model()).expect("the tiny model opens"));
        let mut s = Session::new(lm);
        s.set_sentence(Prefix::default(), &["hello"]);
        s.entropy();
        s.set_sentence(Prefix::default(), &["hello", "world"]);
        s.logprob("hello");
        assert!(s.dist_stands());
        // A step aside from it is still thrown away.
        s.set_context(Prefix::default(), &["hello", "world", "hello"]);
        s.logprob("world");
        s.set_context(Prefix::default(), &["hello", "world"]);
        assert!(s.dist_stands());
        // A revision asked first leaves the distribution of a shorter context.
        s.set_sentence(Prefix::default(), &["hello", "world", "world"]);
        s.revise(Prefix::default(), &["hello"], &["world", "hello"], "world");
        assert!(!s.dist_stands());
        s.logprob("hello");
        assert!(s.dist_stands());
    }

    #[test]
    fn the_spelled_cache_clears_at_its_bound() {
        let mut pieces = Vec::new();
        for c in 'a'..='z' {
            pieces.push(format!("\u{2581}{c}"));
        }
        for c in 'a'..='z' {
            pieces.push(format!("##{c}"));
        }
        let refs: Vec<&str> = pieces.iter().map(String::as_str).collect();
        let lm = Arc::new(Lm::open(tiny_model_with(&refs)).expect("the tiny model opens"));
        let mut s = Session::new(lm);
        s.set_context(Prefix::default(), &["hello"]);
        for i in 0..65u8 {
            let word = format!("{}{}", (b'a' + i / 26) as char, (b'a' + i % 26) as char);
            assert!(s.logprob(&word).is_some(), "{word}");
            if i == 63 {
                assert_eq!(SPELLED_CACHE_MAX, s.spelled_len());
            }
        }
        // The 65th key cleared the 64 before it and was then inserted.
        assert_eq!(1, s.spelled_len());
    }

    /// A model's bytes at an address no f32 may be read from.
    struct Shifted(Vec<u8>, usize);

    impl AsRef<[u8]> for Shifted {
        fn as_ref(&self) -> &[u8] {
            &self.0[self.1..]
        }
    }

    impl Shifted {
        fn of(bytes: &[u8]) -> Shifted {
            // Room for any start, whatever address the vector gets.
            let mut room = vec![0u8; bytes.len() + 4];
            let by = (5 - room.as_ptr() as usize % 4) % 4;
            room.truncate(by);
            room.extend_from_slice(bytes);
            assert_eq!(1, room[by..].as_ptr() as usize % 4);
            Shifted(room, by)
        }
    }

    #[test]
    fn tables_read_in_place_and_copied_answer_the_same() {
        let bytes = tiny_model_with(&["\u{2581}qu", "##ick"]);
        let place = Lm::open(bytes.clone()).expect("opens");
        let copied = Lm::open(Shifted::of(&bytes)).expect("opens at any address");
        assert!(matches!(place.pos, F32s::InPlace { .. }) && matches!(place.emb.scales, F32s::InPlace { .. }));
        assert!(matches!(copied.pos, F32s::Copied(_)) && matches!(copied.emb.scales, F32s::Copied(_)));
        let bits = |v: &[f32]| v.iter().map(|x| x.to_bits()).collect::<Vec<_>>();
        let (mut a, mut b) = (Session::new(Arc::new(place)), Session::new(Arc::new(copied)));
        for words in [&["hello"][..], &["hello", "world"], &["quick", "hello"], &[]] {
            a.set_context(Prefix::default(), words);
            b.set_context(Prefix::default(), words);
            assert_eq!(a.logprob("quick").map(f32::to_bits), b.logprob("quick").map(f32::to_bits));
            assert_eq!(bits(a.distribution()), bits(b.distribution()));
        }
        // A model whose last table runs off the end is refused.
        assert!(Lm::open(bytes[..bytes.len() - 1].to_vec()).is_none());
    }

    #[test]
    fn a_model_the_reader_does_not_know_is_refused() {
        assert!(Lm::open(b"WMLX\0\0\0\0".to_vec()).is_none());
        assert!(Lm::open(Vec::new()).is_none());
    }
}
