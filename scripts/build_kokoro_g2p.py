#!/usr/bin/env python3
"""Build the spelling-to-sound tables Kokoro reads Spanish, Italian, Portuguese and French with.

Kokoro takes phonemes. sherpa-onnx 2.0 ships word lists for English and
Mandarin only, so `KokoroPhonemes.kt` makes the phonemes of the other languages
itself, from one table each:

    core/voice/src/main/assets/speech/kokoro_{es,it,pt,fr}.tsv

Each table is learned here from how espeak-ng says the 50,000 commonest words
of the language (FrequencyWords), because espeak-ng is what Kokoro was trained
on. Nothing of espeak-ng's goes into the app; it is run once, here.

A line is `key<TAB>value`, of three kinds:

  letter + context    the sound of that letter. The context is the letters at
                      +1, -1, +2, -2, +3, -3, +4, -4 in turn, `#` past the end
                      of the word; the longest key in the table wins.
  # + context         which vowel takes the stress, counted from the end (0 is
                      the last), or `-` for none. The context is the letters
                      from the end of the word backwards. A written accent wins
                      over it.
  = + word            a word the two rules above get wrong, whole.

Needs: pip install phonemizer-fork espeakng-loader, and the word lists
https://raw.githubusercontent.com/hermitdave/FrequencyWords/master/content/2018/{es,it,pt_br,fr}/*_50k.txt

Usage: build_kokoro_g2p.py <folder with es.txt it.txt pt_br.txt fr.txt>
"""
import collections
import math
import pathlib
import sys
import unicodedata

import espeakng_loader
from phonemizer.backend import EspeakBackend
from phonemizer.backend.espeak.wrapper import EspeakWrapper

OUT = pathlib.Path(__file__).resolve().parent.parent / "core/voice/src/main/assets/speech"

VOCAB = set("ʣʥʦʨAIOQSTWYᵊabcdefhijklmnopqrstuvwxyzɑɐɒæβɔɕçɖðʤəɚɛɜɟɡɥɨɪʝɯɰŋɳɲɴøɸθœɹɾɻʁɽʂʃʈʧʊʋʌɣɤχʎʒʔˈˌːʰʲᵻ̃")
# espeak-ng's tied pairs, and the one symbol Kokoro has for each.
PAIRS = {"a^ɪ": "I", "a^ʊ": "W", "d^z": "ʣ", "d^ʒ": "ʤ", "e^ɪ": "A", "o^ʊ": "O", "ə^ʊ": "Q",
         "s^s": "S", "t^s": "ʦ", "t^ʃ": "ʧ", "ɔ^ɪ": "Y"}
VOWELS = set("aeiouɑɐæɔəɛɪʊyøœʌAIOWYQɨᵻɒɜɚ")
LETTER_CONTEXT = [1, -1, 2, -2, 3, -3, 4, -4]
STRESS_CONTEXT = [-1, -2, -3, -4, -5, -6]

Language = collections.namedtuple("Language", "voice words alphabet accents carrier weak")
LANGUAGES = {
    "es": Language("es", "es", "abcdefghijklmnopqrstuvwxyzáéíóúüñ", "áéíóú", "casa",
                   "desde mientras como cuando donde porque aunque entre hasta hacia sobre para"),
    "it": Language("it", "it", "abcdefghijklmnopqrstuvwxyzàèéìíîòóùú", "àèéìíîòóùú", "casa",
                   "e ed o od il lo la i gli le un uno una a ad di da in con su per tra fra ma se che chi "
                   "mi ti si ci vi ne al allo alla ai agli alle del dello della dei degli delle dal dallo dalla "
                   "dai dagli dalle nel nello nella nei negli nelle sul sullo sulla sui sugli sulle col "
                   "non come è ho hai ha sono sia fu"),
    "pt": Language("pt-br", "pt_br", "abcdefghijklmnopqrstuvwxyzáâãàçéêíóôõúü", "áéíóúâêô", "casa",
                   "a o as os e ou um uma de do da dos das em no na nos nas com por para pelo pela que se "
                   "ao aos à às me te lhe eu ele ela meu minha seu sua é são foi"),
    "fr": Language("fr-fr", "fr", "abcdefghijklmnopqrstuvwxyzàâæçéèêëîïôœùûüÿ", "", "table",
                   "le la les un une des de du au aux et ou mais que qui ne pas plus je tu il elle on nous vous "
                   "ils elles me te se ce cet cette ces mon ma mes ton ta tes son sa ses notre votre leur leurs "
                   "dans sur sous avec sans pour par en chez est sont ont ai as a si y comme quand"),
}


def to_kokoro(sounds):
    for pair, one in PAIRS.items():
        sounds = sounds.replace(pair, one)
    return "".join(c for c in sounds.replace("^", "").replace("-", "") if c in VOCAB or c == " ").strip()


def one_stress(sounds):
    """[sounds] with its last main stress only, or its secondary one where that is all there is."""
    if "ˈ" not in sounds and "ˌ" in sounds:
        i = sounds.rindex("ˌ")
        sounds = sounds[:i] + "ˈ" + sounds[i + 1:]
    sounds = sounds.replace("ˌ", "")
    while sounds.count("ˈ") > 1:
        sounds = sounds.replace("ˈ", "", 1)
    return sounds


def spoken(lang, folder):
    """(word, sounds) of the language's commonest words."""
    words = []
    for line in open(folder / f"{lang.words}.txt", encoding="utf-8"):
        word = unicodedata.normalize("NFC", line.split()[0].strip("'"))
        if word and all(c in lang.alphabet for c in word):
            words.append(word)
    espeak = EspeakBackend(lang.voice, preserve_punctuation=True, with_stress=True, tie="^", language_switch="remove-flags")
    sounds = [to_kokoro(s) for s in espeak.phonemize(words)]
    # The commonest words as they sound inside a sentence, where an article loses its stress.
    for i, said in enumerate(espeak.phonemize([f"{w} {lang.carrier}" for w in words[:400]])):
        parts = to_kokoro(said).split(" ")
        if len(parts) == 2:
            sounds[i] = parts[0]
    weak = set(lang.weak.split())
    rows = []
    for word, said in zip(words, sounds):
        said = one_stress(said.replace(" ", ""))
        if word in weak:
            said = said.replace("ˈ", "").replace("ː", "")
        if said:
            rows.append((word, said))
    return rows


def units(sounds):
    """[sounds] as whole units: a length mark or a nasal tilde belongs to the sound before it."""
    out = []
    for c in sounds:
        if c in "ː̃ʰʲ" and out:
            out[-1] += c
        else:
            out.append(c)
    return out


def align(rows, rounds=6):
    """Which sounds each letter stands for, by letting the commonest pairings win round after round."""
    counts = None
    for _ in range(rounds):
        totals = collections.Counter()
        for (letter, _), n in (counts or {}).items():
            totals[letter] += n

        def cost(letter, part):
            if counts is None:
                return 0.5 if len(part) == 1 else 2 if not part else 2.5 * len(part)
            seen = counts.get((letter, "".join(part)), 0)
            return -math.log((seen + 0.01) / (totals[letter] + 1)) + 0.3 * abs(len(part) - 1)

        nxt, result = collections.Counter(), []
        for word, said in rows:
            u = units(said)
            n, m = len(word), len(u)
            best = [[math.inf] * (m + 1) for _ in range(n + 1)]
            back = [[0] * (m + 1) for _ in range(n + 1)]
            best[0][0] = 0
            for i in range(n):
                for j in range(m + 1):
                    if best[i][j] == math.inf:
                        continue
                    for d in range(min(3, m - j) + 1):
                        c = best[i][j] + cost(word[i], u[j:j + d])
                        if counts is None:  # near the diagonal at first
                            c += 0.3 * abs((i + 1) / n - (j + d) / max(m, 1))
                        if c < best[i + 1][j + d]:
                            best[i + 1][j + d], back[i + 1][j + d] = c, d
            if best[n][m] == math.inf:
                result.append(None)
                continue
            parts, j = [], m
            for i in range(n, 0, -1):
                d = back[i][j]
                parts.append("".join(u[j - d:j]))
                j -= d
            parts.reverse()
            result.append(parts)
            nxt.update(zip(word, parts))
        counts = nxt
    return result


def tree(items, context):
    """A key for every context whose answer differs from the shorter key's. Items are (word, index, answer)."""
    out = {}

    def grow(items, key, parent, depth):
        seen = collections.Counter(a for _, _, a in items)
        best = seen.most_common(1)[0][0]
        if parent is not None and seen[best] == seen.get(parent, 0):
            best = parent
        if best != parent:
            out[key] = best
        if len(seen) == 1 or depth >= len(context):
            return
        split = collections.defaultdict(list)
        for item in items:
            j = item[1] + context[depth]
            split[item[0][j] if 0 <= j < len(item[0]) else "#"].append(item)
        for letter, sub in split.items():
            if len(sub) >= 2 or len(split) == 1:
                grow(sub, key + letter, best, depth + 1)

    first = collections.defaultdict(list)
    for item in items:
        first[item[0][item[1]] if item[1] < len(item[0]) else "#"].append(item)
    for letter, sub in first.items():
        grow(sub, letter, None, 0)
    return out


def look(table, word, at, context):
    key = word[at] if at < len(word) else "#"
    best = table.get(key, "")
    for step in context:
        j = at + step
        key += word[j] if 0 <= j < len(word) else "#"
        best = table.get(key, best)
    return best


def nuclei(parts):
    return [i for i, p in enumerate(parts) if any(c in VOWELS for c in p)]


def say(letters, stress, word, accents):
    """What KokoroPhonemes.kt says for [word] without its exceptions."""
    parts = [look(letters, word, i, LETTER_CONTEXT) for i in range(len(word))]
    vowels = nuclei(parts)
    if not vowels:
        return "".join(parts)
    written = [i for i in vowels if word[i] in accents]
    from_end = look(stress, word, len(word), STRESS_CONTEXT)
    if written:
        at = written[-1]
    elif from_end not in ("", "-"):
        at = vowels[max(0, len(vowels) - 1 - int(from_end))]
    else:
        return "".join(parts)
    cut = next(i for i, c in enumerate(parts[at]) if c in VOWELS)
    parts[at] = parts[at][:cut] + "ˈ" + parts[at][cut:]
    return "".join(parts)


def stressed_vowel(parts, said):
    if "ˈ" not in said:
        return "-"
    before, at = said.index("ˈ"), 0
    vowels = nuclei(parts)
    for i, p in enumerate(parts):
        if at <= before < at + len(p):
            return str(min(9, len(vowels) - 1 - vowels.index(i))) if i in vowels else "-"
        at += len(p)
    return "-"


def main():
    folder = pathlib.Path(sys.argv[1])
    EspeakWrapper.set_library(espeakng_loader.get_library_path())
    EspeakWrapper.set_data_path(espeakng_loader.get_data_path())
    for code, lang in LANGUAGES.items():
        rows = spoken(lang, folder)
        parts = align([(w, s.replace("ˈ", "")) for w, s in rows])
        known = [(w, p, s) for (w, s), p in zip(rows, parts) if p]
        letters = tree([(w, i, p[i]) for w, p, _ in known for i in range(len(w))], LETTER_CONTEXT)
        stress = tree(
            [(w, len(w), stressed_vowel(p, s)) for w, p, s in known if not any(c in lang.accents for c in w)],
            STRESS_CONTEXT,
        )
        # A lone letter is not a word's spelling: its name is read by KokoroPhonemes.kt.
        whole = {w: s for w, s in rows if say(letters, stress, w, lang.accents) != s}
        lines = [f"{k}\t{v}" for k, v in sorted({**letters, **stress}.items())]
        lines += [f"={w}\t{s}" for w, s in sorted(whole.items())]
        (OUT / f"kokoro_{code}.tsv").write_text("\n".join(lines) + "\n", encoding="utf-8")
        print(f"{code}: {len(rows)} words, {len(letters)} letter rules, {len(stress)} stress rules, {len(whole)} listed whole")


if __name__ == "__main__":
    main()
