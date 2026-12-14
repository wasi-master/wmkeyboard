#!/usr/bin/env python3
"""Writes app/src/main/assets/layouts/signwriting.wmlayout.json.

Sutton SignWriting (U+1D800-1DAAF) has 672 characters, so the layout has four
pages: hands, movement, head and face, body and punctuation. A page has 36
symbol keys. Each key types the first character of a run and holds the rest of
that run, in Unicode order, so a page is described by where its runs start and
no character can be left out: the run ends where the next one starts.

The marks that go on a head (eyes, mouths) and the fill and rotation modifiers
are combining characters. Their keys draw them on a head or on a hand, and type
the mark alone.

    python3 scripts/gen_signwriting_layout.py
"""
import json
import pathlib
import unicodedata

OUT = pathlib.Path(__file__).resolve().parent.parent / "app/src/main/assets/layouts/signwriting.wmlayout.json"

HEAD = chr(0x1D9FF)
HAND = chr(0x1D800)
FILLS = range(0x1DA9B, 0x1DAA0)
ROTATIONS = range(0x1DAA1, 0x1DAB0)
LABEL_SCALE = 1.4

# Where each key's run starts, as offsets from U+1D000. The last number of a
# page is where its last run ends.
HANDS = [
    0x800, 0x806, 0x80B, 0x80E, 0x816, 0x81E, 0x828, 0x82D, 0x835, 0x83D,
    0x844, 0x84C, 0x853, 0x85A, 0x862, 0x866, 0x86C, 0x876, 0x87D, 0x886,
    0x88E, 0x898, 0x89F, 0x8A6, 0x8AB, 0x8B1, 0x8B7, 0x8C4, 0x8C8, 0x8D0,
    0x8DB, 0x8E6, 0x8EC, 0x8F5, 0x8FD, 0x903, 0x905,
]
MOVEMENT = [
    0x905, 0x908, 0x90B, 0x90E, 0x911, 0x914, 0x916, 0x91B, 0x921, 0x92A,
    0x92E, 0x938, 0x93F, 0x94B, 0x955, 0x95D, 0x965, 0x969, 0x973, 0x97B,
    0x981, 0x988, 0x98C, 0x992, 0x999, 0x9A2, 0x9A6, 0x9B1, 0x9B7, 0x9C6,
    0x9D5, 0x9E3, 0x9E7, 0x9ED, 0x9F1, 0x9F5, 0x9FF,
]
FACE = [
    0x9FF, 0xA00, 0xA04, 0xA07, 0xA0A, 0xA0D, 0xA11, 0xA14, 0xA17, 0xA1A,
    0xA1E, 0xA21, 0xA26, 0xA2A, 0xA2D, 0xA30, 0xA31, 0xA35, 0xA37, 0xA39,
    0xA3B, 0xA3E, 0xA41, 0xA44, 0xA47, 0xA4A, 0xA4D, 0xA50, 0xA53, 0xA56,
    0xA59, 0xA5D, 0xA61, 0xA65, 0xA68, 0xA6B, 0xA6D,
]
# The body page has a key for every character, with the head its two marks go
# on in front and the punctuation the block lacks at the end.
BODY = [HEAD] + [chr(c) for c in range(0x1DA6D, 0x1DA8C)] + ["?", "!", "(", ")"]

PAGES = [
    ("letters", HAND),
    ("movement", chr(0x1D92C)),
    ("face", HEAD + chr(0x1DA16) + chr(0x1DA3E)),
    ("body", chr(0x1DA85)),
]


def drawn(char):
    """What a key shows for [char]: a mark sits on the head."""
    return HEAD + char if unicodedata.category(char).startswith("M") else char


def symbol(chars):
    key = {"label": drawn(chars[0])}
    if key["label"] != chars[0]:
        key["output"] = chars[0]
    if len(chars) > 1:
        key["longPress"] = [c if drawn(c) == c else {"label": drawn(c), "text": c} for c in chars[1:]]
    if ord(chars[0]) > 0x7F:
        key["hideHint"] = True
        key["labelScale"] = LABEL_SCALE
    return key


def modifiers(points, columns):
    """A key for a run of modifiers, each drawn on the index hand it changes."""
    marks = [chr(c) for c in points]
    return {
        "label": HAND + marks[0],
        "output": marks[0],
        "width": 1.25,
        "longPress": [{"label": HAND + m, "text": m} for m in marks[1:]],
        "alternateColumns": columns,
        "hideHint": True,
        "labelScale": LABEL_SCALE,
    }


def runs(starts):
    return [
        symbol([chr(0x1D000 + c) for c in range(start, end)])
        for start, end in zip(starts, starts[1:])
    ]


def page(name, keys):
    assert len(keys) == 36, (name, len(keys))
    others = [
        {
            "label": label,
            "action": {"type": "letters"} if layer == "letters" else {"type": "layer", "layer": layer},
            "labelScale": 1.2,
        }
        for layer, label in PAGES if layer != name
    ]
    return {
        "rows": [
            keys[0:10],
            keys[10:20],
            keys[20:30],
            [modifiers(FILLS, 4), modifiers(ROTATIONS, 7)] + keys[30:36]
            + [{"label": "⌫", "action": {"type": "delete"}, "width": 1.5}],
            [{"label": "?123", "action": {"type": "symbols"}, "width": 1.25}] + others + [
                {"label": "🌐", "action": {"type": "language_switch"}},
                {"label": " ", "action": {"type": "space"}, "width": 2.5},
                {
                    "label": chr(0x1DA88),
                    "role": "Period",
                    "longPress": [chr(0x1DA87), chr(0x1DA89), chr(0x1DA8A), chr(0x1DA8B), ".", ",", "?", "!"],
                    "hideHint": True,
                },
                {"label": "⏎", "action": {"type": "enter"}, "width": 1.25},
            ],
        ],
        "bottomRowAsLaidOut": True,
    }


def main():
    layers = {
        "letters": page("letters", runs(HANDS)),
        "movement": page("movement", runs(MOVEMENT)),
        "face": page("face", runs(FACE)),
        "body": page("body", [symbol([c]) for c in BODY]),
    }
    typed = set()
    for layer in layers.values():
        for key in (k for row in layer["rows"] for k in row if "action" not in k):
            typed.add(key.get("output", key["label"]))
            typed.update(a if isinstance(a, str) else a["text"] for a in key.get("longPress", []))
    block = {chr(c) for c in range(0x1D800, 0x1DAB0) if unicodedata.name(chr(c), None)}
    assert len(block) == 672 and block <= typed, sorted(hex(ord(c)) for c in block - typed)
    document = {
        "format": "wmkeyboard-layout",
        "version": 1,
        "layout": {
            "id": "asset_signwriting",
            "name": "SignWriting",
            "langId": "signwriting",
            "version": 2,
            "layers": layers,
        },
    }
    OUT.write_text(json.dumps(document, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
