#!/usr/bin/env python3
"""Give a Gboard Indic layout the page of vowel signs it shows after a consonant.

    python3 -I consonant_page.py <repo>

Gboard's Indic keyboards turn their vowel keys into the consonant just typed
wearing each sign: after க the keys that read அ ஆ இ read க் கா கி. generate.py
does not follow that state, so the `gb_*` assets only have the signs as the
first hold of each vowel key. This script builds the page from those holds: the
letters grid again, with each vowel key typing its sign and holding its vowel,
named by `afterConsonant` on the letters layer. It is the same page the `sam_*`
layouts have (tools/samsung-consonant-page), except that Gboard's boards have no
page key, so holding a sign's key is how a vowel is typed after a consonant.

Only the layouts in BOARDS are touched. Re-running changes nothing.
"""
import copy
import json
import sys
import unicodedata
from pathlib import Path

PAGE = "page2"
BOARDS = ["gb_ta_tamil"]
ZWNJ = "\u200c"


def sign_of(text):
    """The Indic vowel sign or virama [text] is, without the joiners Gboard pads it with, or None."""
    bare = text.strip(ZWNJ)
    if len(bare) != 1 or not 0x0900 <= ord(bare) <= 0x0DFF:
        return None
    return bare if unicodedata.category(bare) in ("Mn", "Mc") else None


def sign_key(key):
    """[key] as the consonant page has it: a vowel key types its sign, any other key is as it was."""
    holds = key.get("longPress") or []
    if key.get("action") or not holds or sign_of(key["label"]) or not sign_of(holds[0]):
        return copy.deepcopy(key)
    page_key = copy.deepcopy(key)
    page_key["label"] = sign_of(holds[0])
    page_key["longPress"] = [key["label"]] + holds[1:]
    page_key["hideHint"] = True
    return page_key


def apply(path):
    original = path.read_text(encoding="utf-8")
    doc = json.loads(original)
    layers = doc["layout"]["layers"]
    letters = layers["letters"]
    if layers.get(PAGE) and letters.get("afterConsonant") != PAGE:
        sys.exit(f"{path.name} has a {PAGE} of its own")
    letters["afterConsonant"] = PAGE
    layers[PAGE] = {"rows": [[sign_key(key) for key in row] for row in letters["rows"]]}
    updated = json.dumps(doc, ensure_ascii=False, indent=2) + "\n"
    if updated != original:
        path.write_text(updated, encoding="utf-8")


def main():
    layouts = Path(sys.argv[1]) / "app/src/main/assets/layouts"
    for board in BOARDS:
        apply(layouts / f"{board}.wmlayout.json")


if __name__ == "__main__":
    main()
