#!/usr/bin/env python3
"""Generate the Wakalito layouts for toki pona from Keyman's Wakalito table (issue #1898).

Usage:
    python3 scripts/gen_wakalito_layouts.py <path to sp_wakalito_ucsur.kmn>

Wakalito is the shape input method for toki pona by jan Likipi, kala pona
Tonyu and jan Tepo (2020): a word is typed as the strokes its sitelen pona
glyph is drawn with, on 17 keys (1-6, Q-Y, A-G), and space turns the strokes
into the word. The stroke table is read from the Keyman keyboard
`experimental/s/sp_wakalito_ucsur` (https://github.com/keymanapp/keyboards),
MIT, Copyright 2024 jan Lepeka, which writes the original's table down rule by
rule; read as data, none of Keyman's code is used.

Writes:
- `app/src/main/assets/sequence_rules/wakalito.json`: strokes to the toki pona
  word in Latin letters with a space after it, as the original Wakalito types.
  Also the non-pu words the Keyman table leaves commented out for want of a
  UCSUR code point, which Latin letters do not need.
- `app/src/main/assets/sequence_rules/wakalito_ucsur.json`: strokes to the
  sitelen pona glyph (UCSUR, U+F1900 block), with Keyman's punctuation.
- `app/src/main/assets/layouts/tok_wakalito.wmlayout.json` and
  `tok_wakalito_ucsur.wmlayout.json`: the 17 stroke keys, one per rule set.

How the rules see a word: each stroke key types an open bracket 〚 and the
stroke as its full-width key letter (〚ｒ), and a rule joins a stroke typed
straight after another into one run (〚ｒｅ). The bracket marks where the run
starts, so 〚ｒｅ then space is kala and nothing else; the full-width letters
are legible without a sitelen pona font and never occur in toki pona text, so
a run can only be one the keys typed. A run no rule knows stays on screen for
Backspace.
"""

import json
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RULES_DIR = os.path.join(ROOT, "app/src/main/assets/sequence_rules")
LAYOUT_DIR = os.path.join(ROOT, "app/src/main/assets/layouts")

KEYS = "123456qwertyasdfg"
# Full-width forms of the key letters: what a stroke looks like in the field.
WIDE = {k: chr(ord(k) - 0x21 + 0xFF01) for k in KEYS}
OPEN = "〚"  # 〚

# The key caps: the stroke each key draws, as near as a common character gets
# without a sitelen pona font, with the desktop key in the corner.
CAPS = {
    "1": ")", "2": "—", "3": "•", "4": "∨", "5": "⌒", "6": "[",
    "q": "⋔", "w": "|", "e": "○", "r": ">", "t": "◡", "y": "]",
    "a": ":", "s": "⊔", "d": "▭", "f": "⺌", "g": ",",
}

# Keyman's punctuation stores, as it outputs them.
OUTS = {
    "zero_width_joiner": "‍",
    "ideographic_space": "　",
    "ideographic_comma": "、︁",
    "ideographic_full_stop": "。︁",
    "left_corner_bracket": "「",
    "right_corner_bracket": "」",
    "start_of_cartouche": "\U000f1990",
    "end_of_cartouche": "\U000f1991",
    "start_of_long_pi": "\U000f194d\U000f1997",
    "end_of_long_pi": "\U000f1998",
    "stacking_joiner": "\U000f1995",
    "scaling_joiner": "\U000f1996",
    "start_of_extension": "\U000f1997",
    "end_of_extension": "\U000f1998",
    "start_of_reverse_ext": "\U000f199a",
    "end_of_reverse_ext": "\U000f199b",
}

# The same punctuation in Latin letters, as the original Wakalito types it:
# (text, attaches to the word before, takes a space after). None: no Latin form.
LATIN_OUTS = {
    "zero_width_joiner": None,
    "ideographic_space": (" ", False, False),
    "ideographic_comma": (",", True, True),
    "ideographic_full_stop": (".", True, True),
    "left_corner_bracket": ("\"", False, False),
    "right_corner_bracket": ("\"", True, True),
    "start_of_cartouche": ("[", False, False),
    "end_of_cartouche": ("]", True, True),
    "start_of_long_pi": None,
    "end_of_long_pi": None,
    "stacking_joiner": None,
    "scaling_joiner": None,
    "start_of_extension": None,
    "end_of_extension": None,
    "start_of_reverse_ext": None,
    "end_of_reverse_ext": None,
}

RULE = re.compile(r"^(c )?\$RSS '([^']*)'\s+\$RSE \+ any\(tk\) > (\S+)\s*(?:c (.*))?$")


def read_table(path):
    """[(keys, ucsur output or None, latin output or None, attaches)] in file order."""
    text = open(path, encoding="utf-8-sig").read()
    radical = {m.group(2): m.group(1).lower() for m in re.finditer(r"store\(R_(\w)\) '(.)'", text)}
    rows = []
    for line in text.splitlines():
        m = RULE.match(line.strip())
        if not m:
            continue
        commented, strokes, out, comment = m.group(1), m.group(2), m.group(3), (m.group(4) or "").strip()
        keys = "".join(radical[ch] for ch in strokes)
        if out.startswith("outs("):
            name = out[5:-1]
            latin = LATIN_OUTS[name]
            rows.append((keys, None if commented else OUTS[name], latin))
            continue
        literal = out.strip("'")
        if comment and comment[0].isalpha():
            # A word, or words: the comment is its Latin spelling.
            rows.append((keys, None if commented else literal, (comment, False, True)))
        elif all(0xF1900 <= ord(c) < 0xF1A00 for c in literal):
            # Middle dots and the colon, written in sitelen pona's own forms.
            dots = literal.count("\U000f199c")
            latin = ("." * dots, True, True) if dots else (":", True, True)
            rows.append((keys, None if commented else literal, latin))
        else:
            # Emoticons, the same in both.
            rows.append((keys, None if commented else literal, (literal, False, True)))
    return rows


def run_of(keys):
    return OPEN + "".join(WIDE[k] for k in keys)


def join_rules():
    return [
        # A stroke straight after another joins its run.
        {"pattern": "{k}" + OPEN + "{k}", "replace": "{k}{k}"},
        # A run backspaced away leaves its bracket; the next stroke reuses it.
        {"pattern": OPEN + OPEN + "{k}", "replace": OPEN + "{k}"},
    ]


def rule_set(set_id, name, description, triggers):
    return {
        "format": "wmkeyboard-sequence-rules",
        "id": set_id,
        "name": name,
        "description": description,
        "characterGroups": {"k": [WIDE[k] for k in KEYS]},
        "sequenceRules": join_rules() + triggers,
    }


def latin_rules(rows):
    out, seen = [], set()
    for keys, _, latin in rows:
        if latin is None or keys in seen:
            continue
        seen.add(keys)
        text, attaches, spaced = latin
        replace = text + (" " if spaced else "")
        if attaches:
            # Punctuation sits against the word before it, so the space that
            # word was typed with goes.
            out.append({"pattern": " " + run_of(keys) + " ", "replace": replace})
        out.append({"pattern": run_of(keys) + " ", "replace": replace})
    return out


def ucsur_rules(rows):
    out, seen = [], set()
    for keys, glyph, _ in rows:
        if glyph is None or keys in seen:
            continue
        seen.add(keys)
        out.append({"pattern": run_of(keys) + " ", "replace": glyph})
    return out


def layout(layout_id, name, rule_set_id):
    def stroke(k):
        # The same stroke under Shift: auto-capitals would otherwise type the
        # full-width capital, which no rule knows.
        return {
            "label": CAPS[k],
            "output": OPEN + WIDE[k],
            "shiftLabel": CAPS[k],
            "shiftText": OPEN + WIDE[k],
            "hint": k.upper(),
        }

    rows = [
        [stroke(k) for k in "123456"],
        [stroke(k) for k in "qwerty"],
        [stroke(k) for k in "asdfg"] + [{"label": "⌫", "action": {"type": "delete"}}],
        [
            {"label": "?123", "action": {"type": "symbols"}, "width": 1.5},
            {"label": "🌐", "action": {"type": "language_switch"}},
            {"label": " ", "action": {"type": "space"}, "width": 2.5},
            {"label": "⏎", "action": {"type": "enter"}, "width": 1},
        ],
    ]
    return {
        "format": "wmkeyboard-layout",
        "version": 1,
        "layout": {
            "id": layout_id,
            "name": name,
            "langId": "tok",
            "ruleSets": [rule_set_id],
            "version": 1,
            "layers": {"letters": {"rows": rows}},
        },
    }


def write(path, obj):
    with open(path, "w", encoding="utf-8") as f:
        json.dump(obj, f, ensure_ascii=False, indent=2)
        f.write("\n")


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    rows = read_table(sys.argv[1])
    credit = (
        "Wakalito by jan Likipi, kala pona Tonyu and jan Tepo; stroke table from "
        "jan Lepeka's Keyman keyboard sp_wakalito_ucsur (MIT)."
    )
    latin = rule_set(
        "wakalito",
        "Wakalito, toki pona words",
        "Strokes to the toki pona word in Latin letters on space. " + credit,
        latin_rules(rows),
    )
    ucsur = rule_set(
        "wakalito_ucsur",
        "Wakalito, sitelen pona",
        "Strokes to the sitelen pona glyph (UCSUR) on space; needs a font with sitelen pona. " + credit,
        ucsur_rules(rows),
    )
    for s in (latin, ucsur):
        assert len(s["sequenceRules"]) <= 500, (s["id"], len(s["sequenceRules"]))
        for r in s["sequenceRules"]:
            assert len(r["pattern"]) <= 32, r
    write(os.path.join(RULES_DIR, "wakalito.json"), latin)
    write(os.path.join(RULES_DIR, "wakalito_ucsur.json"), ucsur)
    write(
        os.path.join(LAYOUT_DIR, "tok_wakalito.wmlayout.json"),
        layout("asset_tok_wakalito", "Wakalito (Toki Pona)", "wakalito"),
    )
    write(
        os.path.join(LAYOUT_DIR, "tok_wakalito_ucsur.wmlayout.json"),
        layout("asset_tok_wakalito_ucsur", "Wakalito, sitelen pona (Toki Pona)", "wakalito_ucsur"),
    )
    print(f"wakalito: {len(latin['sequenceRules'])} rules, wakalito_ucsur: {len(ucsur['sequenceRules'])} rules")


if __name__ == "__main__":
    main()
