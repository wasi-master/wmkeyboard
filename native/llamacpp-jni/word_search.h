// The whole words a small base model expects next, for the suggestion strip.
//
// A token can be part of a word, so the likeliest token is not the likeliest
// word. The search takes the likeliest tokens that start a word, decodes them
// side by side, and scores each as a finished word: its own probability times
// the probability that the next token ends it. The likeliest continuations go
// round again while they could still beat the third-best finished word.
//
// The sentence stays in sequence 0, so a sentence that grew by a word decodes
// only that word. Each candidate is a sequence of its own that shares the
// sentence's cells (kv_unified) and is dropped before the search returns.
//
// For vocabularies that spell a leading space as U+0120 (GPT-2, SmolLM2, Qwen)
// or as U+2581 (Gemma, Llama 2), and for words in Latin letters a to z. Which
// of the two a vocabulary uses is read off its tokens, not its type: some
// byte-pair vocabularies use U+2581. So is whether it has tokens like 't: one
// without them spells don't as don, ' and t. Only llama.h is needed here, so the
// search can be built against any llama.cpp at the pinned commit.

#pragma once

#include <algorithm>
#include <cmath>
#include <cstdint>
#include <cstdlib>
#include <cstring>
#include <limits>
#include <map>
#include <string>
#include <utility>
#include <vector>

#include "llama.h"

namespace wm {

class WordSearch {
public:
    using Words = std::vector<std::pair<std::string, double>>;

    // Over `model`, which must outlive it, or null when the vocabulary is of
    // another kind, the model is, or the context cannot be allocated.
    static WordSearch * open(llama_model * model, int threads) {
        // The search reads text left to right and drops the last tokens of a
        // sequence. An encoder does not write text, and a model whose state
        // runs over the whole sequence cannot go back.
        if (llama_model_has_encoder(model) || !llama_model_has_decoder(model) ||
            llama_model_is_recurrent(model) || llama_model_is_hybrid(model) ||
            llama_model_is_diffusion(model)) return nullptr;
        auto * s = new WordSearch();
        if (s->read_vocabulary(llama_model_get_vocab(model)) && s->open_context(model, threads)) return s;
        delete s;
        return nullptr;
    }

    ~WordSearch() {
        if (has_batch_) llama_batch_free(batch_);
        if (ctx_ != nullptr) llama_free(ctx_);
    }

    WordSearch(const WordSearch &) = delete;
    WordSearch & operator=(const WordSearch &) = delete;

    // The `count` likeliest words after `text`, in lower case, best first,
    // each with its probability. `text` ends with a finished word and no
    // space. Empty when there is nothing to read or a decode fails. Not
    // thread-safe.
    Words next(const std::string & text, size_t count) {
        std::vector<llama_token> tokens = tokenize(text);
        if (tokens.size() < 2 || count == 0) return {};
        Words words;
        if (!read_text(tokens) || !search(static_cast<int>(tokens.size()), words)) {
            // Some of it may be in the cache: start clean next time.
            llama_memory_clear(llama_get_memory(ctx_), true);
            cached_.clear();
            return {};
        }
        if (words.size() > count) words.resize(count);
        return words;
    }

private:
    static constexpr int FIRST = 4;       // tokens that start a word, tried side by side
    static constexpr int NEXT = 2;        // continuations read from each
    static constexpr int BEAM = 2;        // continuations kept for the next round
    static constexpr int ROUNDS = 2;      // so a word is at most this many tokens
    static constexpr int SPLIT_ROUNDS = 3;  // the same where don't is three: don, ' and t
    static constexpr size_t MAX_TEXT = 160;
    static constexpr int BATCH = 64;

    struct Beam {
        std::vector<llama_token> tokens;
        double logprob;
        int seq;  // the sequence its tokens so far are in
    };

    llama_context * ctx_ = nullptr;
    const llama_vocab * vocab_ = nullptr;
    llama_batch batch_{};
    bool has_batch_ = false;
    llama_token start_ = LLAMA_TOKEN_NULL;  // what opens a document in training: <|endoftext|>, else <bos>
    size_t space_bytes_ = 0;                // the length of the space a word starts with, as the vocabulary writes it
    int n_vocab_ = 0;
    int rounds_ = ROUNDS;
    std::vector<std::string> text_;
    std::vector<char> first_, more_, ends_;
    std::vector<char> quote_;  // an apostrophe by itself that goes on with a word; empty where 't is one token
    std::vector<llama_token> cached_;
    std::vector<std::pair<float, int>> pool_;

    WordSearch() = default;

    static bool letter(char c) { return (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z'); }

    static bool letters(const std::string & s, size_t from) {
        return from < s.size() && std::all_of(s.begin() + static_cast<long>(from), s.end(), letter);
    }

    static bool opens(const std::string & s, const char * prefix) {
        return s.compare(0, std::strlen(prefix), prefix) == 0;
    }

    bool read_vocabulary(const llama_vocab * vocab) {
        vocab_ = vocab;
        const auto type = llama_vocab_type(vocab);
        if (type != LLAMA_VOCAB_TYPE_BPE && type != LLAMA_VOCAB_TYPE_SPM) return false;
        n_vocab_ = llama_vocab_n_tokens(vocab);
        const size_t n = static_cast<size_t>(n_vocab_);
        text_.resize(n);
        first_.assign(n, 0);
        more_.assign(n, 0);
        ends_.assign(n, 0);
        // The space marker that starts more words is the vocabulary's own.
        static const char * const SPACES[] = {"\xC4\xA0", "\xE2\x96\x81"};
        size_t starts[] = {0, 0};
        bool contractions = false;  // 't, 's
        for (size_t t = 0; t < n; ++t) {
            const char * raw = llama_vocab_get_text(vocab, static_cast<llama_token>(t));
            const std::string & s = text_[t] = raw != nullptr ? raw : "";
            for (size_t i = 0; i < 2; ++i) {
                if (opens(s, SPACES[i]) && letters(s, std::strlen(SPACES[i]))) ++starts[i];
            }
            if (!s.empty() && s[0] == '\'' && letters(s, 1)) contractions = true;
            if (s == "<|endoftext|>") start_ = static_cast<llama_token>(t);
        }
        if (!contractions) {
            rounds_ = SPLIT_ROUNDS;
            quote_.assign(n, 0);
        }
        const size_t kind = starts[1] > starts[0] ? 1 : 0;
        const char * space = SPACES[kind];
        space_bytes_ = std::strlen(space);
        for (size_t t = 0; t < n; ++t) {
            const std::string & s = text_[t];
            if (s.empty()) continue;
            // A control token (<eos>, <|im_end|>) is never part of a word.
            if (llama_vocab_is_control(vocab, static_cast<llama_token>(t)) || opens(s, "<|")) {
                ends_[t] = 1;
                continue;
            }
            // One raw byte of a character with no token of its own, written
            // <0xE2>. Only the bytes under 0x80 can end a word.
            if (type == LLAMA_VOCAB_TYPE_SPM && s.size() == 6 && opens(s, "<0x")) {
                const char high = s[3];
                ends_[t] = high >= '0' && high <= '7' && !letter(static_cast<char>(std::strtol(s.c_str() + 3, nullptr, 16)));
                continue;
            }
            // Without this, don would be offered as a word, and don't never.
            if (!contractions && (s == "'" || s == "\xE2\x80\x99")) {
                quote_[t] = more_[t] = 1;
                continue;
            }
            first_[t] = opens(s, space) && letters(s, space_bytes_);
            more_[t] = letters(s, s[0] == '\'' ? 1 : 0);
            if (s[0] == '\'' && s.size() > 1 && letter(s[1])) {
                ends_[t] = 0;  // 't, 's: the same word goes on
            } else {
                // A space, or ASCII that is no letter. A GPT-2 vocabulary also
                // writes a newline, tab and return as letters of its own.
                ends_[t] = opens(s, space) || (static_cast<unsigned char>(s[0]) < 128 && !letter(s[0])) ||
                           (kind == 0 && (opens(s, "\xC4\x8A") || opens(s, "\xC4\x89") || opens(s, "\xC4\x8D")));
            }
        }
        if (start_ == LLAMA_TOKEN_NULL || type == LLAMA_VOCAB_TYPE_SPM) start_ = llama_vocab_bos(vocab);
        // A vocabulary that marks its spaces some other way has none.
        return start_ != LLAMA_TOKEN_NULL && starts[kind] > 1000;
    }

    bool open_context(llama_model * model, int threads) {
        llama_context_params params = llama_context_default_params();
        params.n_ctx = 256;
        params.n_batch = BATCH;
        params.n_ubatch = BATCH;
        params.n_seq_max = 1 + 2 * FIRST;
        params.n_threads = threads;
        params.n_threads_batch = threads;
        params.kv_unified = true;  // candidates share the sentence's cells
        params.offload_kqv = false;
        params.op_offload = false;
        params.no_perf = true;
        ctx_ = llama_init_from_model(model, params);
        if (ctx_ == nullptr) return false;
        batch_ = llama_batch_init(BATCH, 0, 1);
        has_batch_ = true;
        return true;
    }

    std::vector<llama_token> tokenize(const std::string & text) const {
        std::vector<llama_token> out(text.size() + 1);
        const int32_t n = llama_tokenize(vocab_, text.data(), static_cast<int32_t>(text.size()),
                                         out.data(), static_cast<int32_t>(out.size()), false, false);
        if (n <= 0) return {};
        out.resize(static_cast<size_t>(n));
        if (out.size() > MAX_TEXT) out.erase(out.begin(), out.end() - static_cast<long>(MAX_TEXT));
        out.insert(out.begin(), start_);
        return out;
    }

    void add(llama_token token, int pos, int seq, bool logits) {
        const int n = batch_.n_tokens++;
        batch_.token[n] = token;
        batch_.pos[n] = pos;
        batch_.n_seq_id[n] = 1;
        batch_.seq_id[n][0] = seq;
        batch_.logits[n] = logits ? 1 : 0;
    }

    // Makes sequence 0 hold `tokens`, decoding only what changed. The last
    // one is always decoded again: the search reads its logits.
    bool read_text(const std::vector<llama_token> & tokens) {
        size_t keep = 0;
        while (keep < cached_.size() && keep + 1 < tokens.size() && cached_[keep] == tokens[keep]) ++keep;
        if (!llama_memory_seq_rm(llama_get_memory(ctx_), 0, static_cast<llama_pos>(keep), -1)) return false;
        cached_.resize(keep);
        while (keep < tokens.size()) {
            const size_t to = std::min(tokens.size(), keep + static_cast<size_t>(BATCH));
            batch_.n_tokens = 0;
            for (size_t i = keep; i < to; ++i) add(tokens[i], static_cast<int>(i), 0, i + 1 == tokens.size());
            if (llama_decode(ctx_, batch_) != 0) return false;
            cached_.insert(cached_.end(), tokens.begin() + static_cast<long>(keep), tokens.begin() + static_cast<long>(to));
            keep = to;
        }
        return true;
    }

    // The log of the sum of exp(logits), and the share of it on tokens that end a word.
    void normalise(const float * logits, double & log_sum, double & end_share) const {
        const float max = *std::max_element(logits, logits + n_vocab_);
        double sum = 0.0;
        double end = 0.0;
        for (int t = 0; t < n_vocab_; ++t) {
            const double v = std::exp(static_cast<double>(logits[t] - max));
            sum += v;
            if (ends_[static_cast<size_t>(t)]) end += v;
        }
        log_sum = max + std::log(sum);
        end_share = end / sum;
    }

    // Leaves the `k` best logits among the tokens `allowed` marks in pool_, best first.
    void best(const float * logits, const std::vector<char> & allowed, int k) {
        pool_.clear();
        for (int t = 0; t < n_vocab_; ++t) {
            if (allowed[static_cast<size_t>(t)]) pool_.emplace_back(logits[t], t);
        }
        const size_t n = std::min(static_cast<size_t>(k), pool_.size());
        std::partial_sort(pool_.begin(), pool_.begin() + static_cast<long>(n), pool_.end(),
                          [](const auto & a, const auto & b) { return a.first > b.first; });
        pool_.resize(n);
    }

    // The words after the `length` tokens sequence 0 holds. Every other
    // sequence is dropped on the way out. False when a decode fails.
    bool search(int length, Words & out) {
        llama_memory_t mem = llama_get_memory(ctx_);
        const float * logits = llama_get_logits_ith(ctx_, -1);
        if (logits == nullptr) return false;
        double log_sum = 0.0;
        double end_share = 0.0;
        normalise(logits, log_sum, end_share);
        best(logits, first_, FIRST);
        std::vector<Beam> beam;
        for (const auto & p : pool_) beam.push_back({{p.second}, p.first - log_sum, 0});

        std::map<std::string, double> done;
        bool ok = true;
        for (int round = 0; round < rounds_ && !beam.empty(); ++round) {
            // Two banks of sequences in turn: a continuation copies its
            // parent's cells out of the other bank before that one is dropped.
            const int bank = 1 + (round % 2) * FIRST;
            const int other = 1 + ((round + 1) % 2) * FIRST;
            batch_.n_tokens = 0;
            for (size_t j = 0; j < beam.size(); ++j) {
                const int seq = bank + static_cast<int>(j);
                llama_memory_seq_cp(mem, beam[j].seq, seq, -1, -1);
                beam[j].seq = seq;
                add(beam[j].tokens.back(), length + round, seq, true);
            }
            if (round > 0) {
                for (int j = 0; j < FIRST; ++j) llama_memory_seq_rm(mem, other + j, -1, -1);
            }
            if (llama_decode(ctx_, batch_) != 0) {
                ok = false;
                break;
            }
            std::vector<Beam> next;
            for (size_t j = 0; j < beam.size(); ++j) {
                const float * l = llama_get_logits_ith(ctx_, static_cast<int32_t>(j));
                if (l == nullptr) {
                    ok = false;
                    break;
                }
                normalise(l, log_sum, end_share);
                // The same word with and without a capital is one word. One
                // that stops at its apostrophe is not a word yet.
                const bool open = quoted(beam[j].tokens.back());
                if (!open) done[spell(beam[j].tokens)] += std::exp(beam[j].logprob) * end_share;
                if (round + 1 == rounds_) continue;
                best(l, more_, NEXT);
                for (const auto & p : pool_) {
                    if (open && quoted(p.second)) continue;
                    Beam longer = beam[j];
                    longer.tokens.push_back(p.second);
                    longer.logprob += p.first - log_sum;
                    next.push_back(std::move(longer));
                }
            }
            if (!ok) break;
            const double third = third_best(done);
            std::sort(next.begin(), next.end(), [](const Beam & a, const Beam & b) { return a.logprob > b.logprob; });
            beam.clear();
            for (Beam & b : next) {
                if (static_cast<int>(beam.size()) == BEAM || std::exp(b.logprob) <= third) break;
                beam.push_back(std::move(b));
            }
        }
        for (int seq = 1; seq <= 2 * FIRST; ++seq) llama_memory_seq_rm(mem, seq, -1, -1);
        if (!ok) return false;
        out.assign(done.begin(), done.end());
        std::sort(out.begin(), out.end(), [](const auto & a, const auto & b) { return a.second > b.second; });
        return true;
    }

    static double third_best(const std::map<std::string, double> & done) {
        std::vector<double> p;
        for (const auto & d : done) p.push_back(d.second);
        if (p.size() < 3) return 0.0;
        std::nth_element(p.begin(), p.begin() + 2, p.end(), [](double a, double b) { return a > b; });
        return p[2];
    }

    bool quoted(llama_token t) const { return !quote_.empty() && quote_[static_cast<size_t>(t)]; }

    std::string spell(const std::vector<llama_token> & tokens) const {
        std::string word;
        for (const llama_token t : tokens) {
            if (quoted(t)) word += '\'';
            else word += text_[static_cast<size_t>(t)];
        }
        word.erase(0, space_bytes_);
        for (char & c : word) {
            if (c >= 'A' && c <= 'Z') c = static_cast<char>(c + ('a' - 'A'));
        }
        return word;
    }
};

}  // namespace wm
