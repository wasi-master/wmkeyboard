#!/usr/bin/env python3
"""English (Gboard): the board Gboard opens with on a phone, bottom row included.

    python3 -I english.py <repo>

generate.py skips it, because its letters are our own QWERTY's, so for a while
the only English board named after Gboard was its PC one (#1598). This writes
gb_en_qwerty from what gb_en_pcqwerty already holds of Gboard's English: the
letters' accents and the two symbol pages. Run it after symbols.py.

What it adds is the rest of the phone board: the digits leading the top row's
holds (the only corner hints Gboard draws), and Gboard's own bottom rows,

    ?123  ,  (emoji)  space  .  enter
    ABC   ,  1234     space  .  enter
    ABC   <  1234     space  >  enter

kept as laid out (bottomRowAsLaidOut), so the Bottom row settings that move keys
leave them alone. The emoji key is stored as the language key, which "Emoji key
instead of" turns into the emoji key and "Show the language key" off does too.
"""
import copy
import json
import os
import sys

ROWS = ("qwertyuiop", "asdfghjkl", "zxcvbnm")
DIGITS = "1234567890"


def main():
    assets = os.path.join(sys.argv[1], "app/src/main/assets/layouts")
    with open(os.path.join(assets, "gb_en_pcqwerty.wmlayout.json"), encoding="utf-8") as fh:
        pc = json.load(fh)["layout"]
    accents = {k["label"]: k.get("longPress") or [] for row in pc["layers"]["letters"]["rows"] for k in row}

    def letter(char, digit=None):
        held = ([digit] if digit else []) + accents[char]
        key = {"label": char, "longPress": held} if held else {"label": char}
        return key if digit else quiet(key)

    def quiet(key):
        """Gboard draws no corner hint for anything but a digit on a letter."""
        return {**key, "hideHint": True} if key.get("longPress") else key

    top, home, low = ROWS
    letters = [
        [letter(c, d) for c, d in zip(top, DIGITS)],
        [letter(c) for c in home],
        [{"label": "⇧", "action": {"type": "shift"}, "width": 1.5}]
        + [letter(c) for c in low]
        + [{"label": "⌫", "action": {"type": "delete"}, "width": 1.5}],
        # The PC board's is drawn for a wider grid, so its spacebar is too wide here.
        [
            {**k, "width": 4} if k.get("action") == {"type": "space"} else quiet(k)
            for k in copy.deepcopy(pc["layers"]["letters"]["rows"][-1])
        ],
    ]

    def page(name):
        rows = copy.deepcopy(pc["layers"][name]["rows"])
        rows[-1] = [
            {"label": "1234", "action": {"type": "numpad"}} if k.get("action") == {"type": "language_switch"} else k
            for k in rows[-1]
        ]
        return {"rows": [[quiet(k) for k in row] for row in rows], "bottomRowAsLaidOut": True}

    doc = {
        "format": "wmkeyboard-layout",
        "version": 1,
        "layout": {
            "id": "asset_gb_en_qwerty",
            "name": "English (Gboard)",
            "langId": "en",
            "version": 1,
            "layers": {
                "letters": {"rows": letters, "bottomRowAsLaidOut": True},
                "symbols": page("symbols"),
                "symbols2": page("symbols2"),
            },
        },
    }
    with open(os.path.join(assets, "gb_en_qwerty.wmlayout.json"), "w", encoding="utf-8") as fh:
        fh.write(json.dumps(doc, ensure_ascii=False, indent=2) + "\n")


if __name__ == "__main__":
    main()
