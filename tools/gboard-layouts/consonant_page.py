#!/usr/bin/env python3
"""Give the Gboard Indic layouts the page of vowel signs shown after a consonant.

    python3 -I consonant_page.py <repo>

Gboard's Indic keyboards turn their vowel keys into the consonant just typed
wearing each sign: after க the keys that read அ ஆ இ read க் கா கி. generate.py
does not follow that state, so the `gb_*` assets only have the signs as holds
of the vowel keys. This script builds the page from those holds: the letters
grid again, with each vowel key typing its sign and holding its vowel, named by
`afterConsonant` on the letters layer. It is the same page the `sam_*` layouts
have (tools/samsung-consonant-page).

A board with no key for the virama gets it on the vowel A's key of that page,
where Samsung's boards have it: A is the vowel a consonant has already, so it
has no sign of its own.

A layout qualifies when at least nine of its keys are vowels holding a sign.
Re-running changes nothing.
"""
import copy
import json
import re
import sys
import unicodedata
from pathlib import Path

MIN_SIGNS = 9
# Its consonant keys type the pulli too (க்), so no text it types ends in a bare
# consonant for the page to come up after.
SKIP = {"gb_ta_tamil_phonetic"}
JOINERS = "\u200c\u200d"
# On Telugu's A, but not a sign of it: the length mark is half of an older ఏ.
NOT_A_SIGN = {"\u0c55"}
# By script, the vowel A and the virama.
INHERENT = {
    "অ": "\u09cd", "અ": "\u0acd", "ಅ": "\u0ccd",
}


def sign_of(text):
    """The Indic sign or virama [text] is, without the joiners Gboard pads it with, or None."""
    bare = text.strip(JOINERS)
    if len(bare) != 1 or not 0x0900 <= ord(bare) <= 0x0DFF or bare in NOT_A_SIGN:
        return None
    return bare if unicodedata.category(bare) in ("Mn", "Mc") else None


def typed(key):
    return None if key.get("action") else key.get("output", key["label"])


def is_short(char):
    return "SHORT" in unicodedata.name(char)


def sign_hold(key):
    """Which hold of a vowel key is its sign, or None for any other key.

    The first that is a sign, except that Sanskrit's ए and ओ hold the short
    ॆ and ॊ ahead of their own.
    """
    label = typed(key)
    if not label or sign_of(label) or not 0x0900 <= ord(label[0]) <= 0x0DFF:
        return None
    signs = [i for i, hold in enumerate(key.get("longPress") or []) if sign_of(hold)]
    own = [i for i in signs if is_short(label[0]) or not is_short(sign_of(key["longPress"][i]))]
    return (own or signs or [None])[0]


def turned(key, sign, holds):
    page_key = copy.deepcopy(key)
    page_key["label"] = sign
    page_key["longPress"] = [key["label"]] + holds
    page_key["hideHint"] = True
    return page_key


def sign_key(key, needs_virama):
    """[key] as the consonant page has it: a vowel key types its sign, any other key is as it was."""
    at = sign_hold(key)
    holds = key.get("longPress") or []
    if at is not None:
        return turned(key, sign_of(holds[at]), holds[:at] + holds[at + 1:])
    if needs_virama and typed(key) in INHERENT:
        return turned(key, INHERENT[typed(key)], holds)
    return copy.deepcopy(key)


def apply(path):
    """Write the page into [path]; whether the layout is one that has it."""
    original = path.read_text(encoding="utf-8")
    doc = json.loads(original)
    layers = doc["layout"]["layers"]
    letters = layers["letters"]
    keys = [key for row in letters["rows"] for key in row]
    if sum(sign_hold(key) is not None for key in keys) < MIN_SIGNS:
        return False
    # Some boards have pages of conjuncts already, so the first number that is free.
    page = letters.get("afterConsonant") or next(
        name for name in (f"page{n}" for n in range(2, 100)) if name not in layers)
    needs_virama = not any(
        re.search("VIRAMA|AL-LAKUNA", unicodedata.name(sign_of(typed(key)), ""))
        for key in keys if typed(key) and sign_of(typed(key)))
    letters["afterConsonant"] = page
    layers[page] = {k: copy.deepcopy(v) for k, v in letters.items() if k != "afterConsonant"}
    layers[page]["rows"] = [[sign_key(key, needs_virama) for key in row] for row in letters["rows"]]
    updated = json.dumps(doc, ensure_ascii=False, indent=2) + "\n"
    if updated != original:
        path.write_text(updated, encoding="utf-8")
    return True


def main():
    layouts = Path(sys.argv[1]) / "app/src/main/assets/layouts"
    paths = [p for p in sorted(layouts.glob("gb_*.wmlayout.json")) if p.name.split(".")[0] not in SKIP]
    print(sum(apply(path) for path in paths), "layouts have a consonant page")


if __name__ == "__main__":
    main()
