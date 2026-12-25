#!/usr/bin/env python3
"""Generate Compact QWERTY for every Latin-script language with a word list (issue #332).

Usage:
    python3 scripts/gen_compact_qwerty_layouts.py [--repo DIR] [--out DIR] [--dry-run]

English's Compact QWERTY (`builtin_compact`) folds QWERTY's rows two letters to
a key: `qw` `er` `ty` `ui` `op` / `as` `df` `gh` `jk` `l` / `zx` `cv` `bn` `m`.
This writes the same board for every other Latin-script language that has a
QWERTY-style layout and a word list to download. An ambiguous board decodes
nothing without one, exactly like T9, so the languages are the ones with a
list in DictionaryCatalog.kt or a Latin T9 keypad (T9 was only generated for
languages with a list, a57f64d1f, and the Tatoeba languages' lists are not in
the catalog).

Which grid is folded: the first layout on the language's own list (Language.kt
and CorpusLanguages.kt, in their order) whose letter rows are QWERTY, QWERTZ or
AZERTY, has no composer and no Keyman rules, and types one character a key. So
German folds its QWERTZ, French its AZERTY, Swedish its QWERTY with å ö ä, and
Sámi the Sámi grid that puts á š where q w are. The base's bottom row and any
layer of its own besides the letters come along. Built-in bases (German,
French, Spanish) are read from BuiltInLayouts.kt, their letters only, so
French's € symbols page stays with AZERTY.

How a row folds: the letter keys are paired left to right as they sit, so a
language's extra letters fold with their neighbour (Spanish `lñ`, Swedish `lö`)
and an odd one out keeps a key to itself (Swedish `å`, English's `l` and `m`).
A key that is not a letter (AZERTY's apostrophe) keeps a key of its own.

What each key carries:
- `letters`: its two letters, then the letters behind their holds (accents),
  so the decoder reads `é` as a press of the `er` key, the way the T9 keypads
  read `ä` as a press of 2. A letter with a key of its own elsewhere on the
  board is not added to another key's set or hold, and a hold letter shared by
  two keys goes to the first, which is where the glide and touch model place
  it (`letterOwners`).
- `longPress`: the first letter's digit or symbol (the corner hint), both
  letters, the second letter's digit or symbol, then the accents. Every letter
  of the set is in the hold, which is how a word the dictionary does not know
  is spelled. A base with no digits on its keys gets QWERTY's, by position.
- label: the pair in capitals, as English's board and the keypads draw it.

Every row is the same width. Shift and delete take what the bottom letter row
leaves (at least half a column, which on this grid is a normal key), a row
with fewer keys than the widest one is spread across it, and the bottom row is
scaled to it.

Left out, and printed with the reason: languages whose letters need a
standalone combining mark (Yoruba's tones, Guarani's g̃), which a two-letter
key cannot type; Klingon, whose keys are several letters each and whose case
is spelling; and any base the checks below refuse.

It also rewrites `core/language/.../script/CompactLayouts.kt`, which puts each
board on its language's shelf; a shipped layout that no language lists shows
on no Languages screen.
"""

from __future__ import annotations

import argparse
import json
import re
import sys
import unicodedata
from pathlib import Path

REPO = Path(__file__).resolve().parent.parent
LAYOUTS = Path("app/src/main/assets/layouts")
SCRIPT_DIR = Path("core/language/src/main/java/com/wasimaster/wmkeyboard/core/script")
LAYOUT_DIR = Path("core/language/src/main/java/com/wasimaster/wmkeyboard/core/layout")
CATALOG = Path("core/prediction/src/main/java/com/wasimaster/wmkeyboard/core/dictionaries/DictionaryCatalog.kt")
LANGUAGE_MAP = SCRIPT_DIR / "CompactLayouts.kt"
SUFFIX = ".wmlayout.json"

# English has the built-in board.
SKIP_LANGUAGES = {
    "en": "has builtin_compact",
    "tlh": "keys of several letters, and letter case is spelling",
}

# Languages whose T9 keypad carries combining marks, because their word lists
# spell letters no single character exists for, but whose every letter does
# have one: Vietnamese's toned vowels are all precomposed, and the word lists
# are NFC, so the toned vowel on the vowel's key is enough.
PRECOMPOSED_ENOUGH = {"vi"}

# QWERTY's own digits and symbols, by position: what a base with none of its
# own gets as each letter's corner hint (BuiltInLayouts.qwertyRows).
POSITIONAL_LEADS = [
    list("1234567890"),
    ["@", "#", "$", "_", "&", "-", "+", "(", ")"],
    ["*", "\"", "'", ":", ";", "!", "?"],
]

FAMILIES = {"qwerty": "QWERTY", "qwertz": "QWERTZ", "azerty": "AZERTY"}

# BuiltInLayouts' bottomRow(), which the Kotlin grids end with.
STANDARD_BOTTOM_ROW = [
    {"label": "?123", "action": {"type": "symbols"}, "width": 1.5},
    {"label": ",", "longPress": ["!", "?"], "role": "Comma"},
    {"label": "🌐", "action": {"type": "language_switch"}},
    {"label": " ", "action": {"type": "space"}, "width": 4},
    {"label": ".", "longPress": ["…", ",", "?", "!", ":", ";", "।"], "role": "Period"},
    {"label": "⏎", "action": {"type": "enter"}, "width": 1.5},
]

KOTLIN_ACTIONS = {
    "Shift": "shift", "Delete": "delete", "Enter": "enter", "Space": "space",
    "Symbols": "symbols", "Letters": "letters", "LanguageSwitch": "language_switch",
    "Emoji": "emoji",
}


# ---------------------------------------------------------------------------
# Reading the Kotlin sources: the language lists and the built-in grids.
# ---------------------------------------------------------------------------

TOKEN = re.compile(r'\s+|//[^\n]*|/\*.*?\*/|"(?:\\.|[^"\\])*"|[A-Za-z_][\w.]*|-?\d+(?:\.\d+)?f?|.', re.S)


def kotlin_string(tok: str) -> str:
    body = tok[1:-1]
    out, i = [], 0
    while i < len(body):
        c = body[i]
        if c == "\\":
            n = body[i + 1]
            if n == "u":
                out.append(chr(int(body[i + 2:i + 6], 16)))
                i += 6
                continue
            out.append({"n": "\n", "t": "\t", "\\": "\\", '"': '"', "'": "'", "$": "$"}[n])
            i += 2
            continue
        out.append(c)
        i += 1
    return "".join(out)


def tokens(text: str) -> list[str]:
    return [t for t in TOKEN.findall(text) if t.strip() and not t.startswith(("//", "/*"))]


class Call:
    def __init__(self, fn, args, named):
        self.fn, self.args, self.named = fn, args, named


def parse_call_args(toks, i):
    """The arguments of the call whose `(` is at [i]; returns (args, named, next)."""
    args, named, j = [], {}, i + 1
    while toks[j] != ")":
        if re.fullmatch(r"[A-Za-z_]\w*", toks[j]) and toks[j + 1] == "=":
            name = toks[j]
            value, j = expr(toks, j + 2)
            named[name] = value
        else:
            value, j = expr(toks, j)
            args.append(value)
        if toks[j] == ",":
            j += 1
    return args, named, j + 1


def expr(toks, i):
    t = toks[i]
    if t.startswith('"'):
        return kotlin_string(t), i + 1
    if re.fullmatch(r"-?\d+(?:\.\d+)?f?", t):
        return float(t.rstrip("f")), i + 1
    if re.fullmatch(r"[A-Za-z_][\w.]*", t):
        if i + 1 < len(toks) and toks[i + 1] == "(":
            args, named, j = parse_call_args(toks, i + 1)
            return Call(t, args, named), j
        return t, i + 1
    raise ValueError(f"cannot read Kotlin at {toks[i:i + 8]}")


def kotlin_key(call: Call) -> dict:
    """A `Key(...)` call as the JSON the layout files use."""
    known = {"label", "output", "longPress", "action", "width", "role", "actionAlternates", "alternateColumns"}
    unknown = set(call.named) - known
    if unknown:
        raise ValueError(f"Key has arguments this reader does not know: {sorted(unknown)}")
    key: dict = {"label": call.args[0] if call.args else call.named["label"]}
    if "output" in call.named:
        key["output"] = call.named["output"]
    if "longPress" in call.named:
        key["longPress"] = list(call.named["longPress"].args)
    if "action" in call.named:
        key["action"] = {"type": KOTLIN_ACTIONS[call.named["action"].removeprefix("KeyAction.")]}
    if "role" in call.named:
        key["role"] = call.named["role"].removeprefix("KeyRole.")
    if "width" in call.named:
        key["width"] = call.named["width"]
    if "actionAlternates" in call.named:
        key["actionAlternates"] = [
            {"action": {"type": KOTLIN_ACTIONS[alt.args[0].removeprefix("KeyAction.")]}}
            for alt in call.named["actionAlternates"].args
        ]
    if "alternateColumns" in call.named:
        key["alternateColumns"] = int(call.named["alternateColumns"])
    return key


def builtin_letter_rows(source: str, layout_id: str) -> list[list[dict]] | None:
    """The letters layer of the built-in whose id is [layout_id], or None."""
    ids = dict(re.findall(r'const val (\w+_ID) = "([^"]+)"', source))
    const = next((name for name, value in ids.items() if value == layout_id), None)
    if const is None:
        return None
    spec = re.search(r"val \w+(?:: LayoutSpec by lazy \{\s*| = )LayoutSpec\(\s*id = " + const + r",(.*?)\n(?: {4}){1,2}\)", source, re.S)
    if spec is None:
        return None
    rows_name = re.search(r"LayoutLayer\.LETTERS\.key to LayerSpec\((\w+)(?:\(\))?\)", spec[1])
    if rows_name is None:
        return None
    start = re.search(rf"private (?:val|fun) {rows_name[1]}\b", source).start()
    toks = tokens(source[start:])
    value, _ = expr(toks, toks.index("listOf"))
    rows = []
    for row in value.args:
        if row.fn == "bottomRow" and not row.args and not row.named:
            rows.append(json.loads(json.dumps(STANDARD_BOTTOM_ROW)))
        elif row.fn == "listOf":
            rows.append([kotlin_key(k) for k in row.args])
        else:
            raise ValueError(f"{layout_id}: row {row.fn}(...) is not one this reader knows")
    return rows


class Language:
    def __init__(self, display: str, script: str, layout_ids: list[str]):
        self.display, self.script, self.layout_ids = display, script, layout_ids


def languages(repo: Path) -> dict[str, Language]:
    """Each hand-written and corpus language: its name, script and layout ids, in listed order."""
    consts = {}
    for name in ("AssetLayouts.kt", "BuiltInLayouts.kt"):
        text = (repo / LAYOUT_DIR / name).read_text(encoding="utf-8")
        for const, value in re.findall(r'const val (\w+) = "([^"]+)"', text):
            consts[f"{name.removesuffix('.kt')}.{const}"] = value
    out: dict[str, Language] = {}
    for name in ("Language.kt", "CorpusLanguages.kt"):
        text = (repo / SCRIPT_DIR / name).read_text(encoding="utf-8")
        pattern = (
            r'LanguageDef\(\s*id = "([^"]+)",\s*displayName = "([^"]+)",.*?'
            r'script = ScriptId\.(\w+),.*?layoutIds = listOf\((.*?)\)'
        )
        for m in re.finditer(pattern, text, re.S):
            ids = []
            for tok in re.findall(r'"[^"]+"|[A-Za-z]+\.[A-Z0-9_]+', m[4]):
                if tok.startswith('"'):
                    ids.append(tok.strip('"'))
                elif tok in consts:
                    ids.append(consts[tok])
                else:
                    raise ValueError(f"{m[1]}: {tok} is not a known layout id")
            out.setdefault(m[1], Language(m[2], m[3], ids))
    return out


def word_lists(repo: Path) -> set[str]:
    """The languages DictionaryCatalog has a downloadable word list for."""
    text = (repo / CATALOG).read_text(encoding="utf-8")
    return set(re.findall(r'\b(?:entry|aosp)\(\s*"[^"]+",\s*"([^"]+)"', text))


# ---------------------------------------------------------------------------
# Folding.
# ---------------------------------------------------------------------------

def is_letter(s: str) -> bool:
    """One BMP letter, as Kotlin's Char.isLetter() sees it."""
    return len(s) == 1 and ord(s) < 0x10000 and unicodedata.category(s).startswith("L")


def is_latin(s: str) -> bool:
    """A Latin letter, or a modifier letter such as the ʻokina that Latin orthographies spell with."""
    return is_letter(s) and (unicodedata.name(s, "").startswith("LATIN") or unicodedata.category(s) == "Lm")


def needs_marks(keypad: dict) -> bool:
    """Whether the T9 keypad has a key for a combining mark: the word list needs one."""
    letters = "".join(k.get("letters", "") for row in keypad["layers"]["letters"]["rows"] for k in row)
    return any(unicodedata.category(c).startswith("M") for c in letters)


def lower(c: str) -> str:
    low = c.lower()
    return low if len(low) == 1 else c


def is_text(key: dict) -> bool:
    return "action" not in key


def key_char(key: dict) -> str:
    return key.get("output", key["label"])


def family_of(rows: list[list[dict]]) -> str | None:
    """QWERTY, QWERTZ or AZERTY, read off the three rows above the bottom one.

    Only the third letter onwards is compared, so a grid that puts its own
    letters where q and w are (Sámi's á š) still counts, as does one with a row
    of extra letters above (Kazakh Latin).
    """
    if len(rows) < 4:
        return None
    top = "".join(key_char(k) for k in rows[-4] if is_text(k))
    home = "".join(key_char(k) for k in rows[-3] if is_text(k))
    if top[2:4] != "er" or not home.startswith(("as", "qs")):
        return None
    if top.startswith("azert"):
        return "azerty"
    return "qwertz" if top[5:6] == "z" else "qwerty"


def apportion(widths: list[float], total: float) -> list[float]:
    """[widths] scaled to add up to [total] exactly, in hundredths (fitRowToGrid)."""
    target = round(total * 100)
    raw = [w * target / sum(widths) for w in widths]
    units = [int(r) for r in raw]
    order = sorted(range(len(raw)), key=lambda i: raw[i] - units[i], reverse=True)
    for i in order[: target - sum(units)]:
        units[i] += 1
    return [u / 100 for u in units]


def plain(width: float) -> float | int:
    return int(width) if width == int(width) else width


class Skip(Exception):
    pass


def fold(base_rows: list[list[dict]], turkish_case: bool) -> list[list[dict]]:
    """The base's letter rows folded two letters to a key, and its bottom row."""
    def upper(c: str) -> str:
        if turkish_case and c == "i":
            return "İ"
        if turkish_case and c == "ı":
            return "I"
        up = c.upper()
        return up if len(up) == 1 else c

    if len(base_rows) not in (4, 5):
        raise Skip(f"{len(base_rows)} rows, not three or four letter rows and a bottom row")
    letter_rows = base_rows[:-1]
    bottom = base_rows[-1]
    shift_row = letter_rows[-1]
    # QWERTY's rows are the last three; a row of extra letters above them
    # (Kazakh Latin) gets no positional digits.
    qwerty_row = {r: r - (len(letter_rows) - 3) for r in range(len(letter_rows))}
    actions = [k["action"]["type"] for k in shift_row if not is_text(k)]
    if actions != ["shift", "delete"] or "action" not in shift_row[0] or "action" not in shift_row[-1]:
        raise Skip(f"bottom letter row is not shift, keys, delete: {actions}")
    for row in letter_rows[:-1]:
        if any(not is_text(k) for k in row):
            raise Skip("an action key above the shift row")
    if [k.get("action", {}).get("type") for k in bottom].count("space") != 1:
        raise Skip("bottom row has no single spacebar")

    texts = [[k for k in row if is_text(k)] for row in letter_rows]
    single = {key_char(k) for row in texts for k in row if is_letter(key_char(k))}
    for r, row in enumerate(texts):
        kept = []
        for k in row:
            if k.get("letters") or k.get("labelShiftY"):
                raise Skip(f"key {k['label']} is not a plain letter key")
            if k.get("shiftLabel") and k["shiftLabel"] != upper(key_char(k)):
                raise Skip(f"key {k['label']} shifts to {k['shiftLabel']}")
            ch = key_char(k)
            if len(ch) > 1 and is_letter(ch[0]):
                # Uzbek's oʻ and gʻ: a letter with a modifier letter after it.
                # The letter has its own key, so the modifier gets one, once.
                mark = ch[1:]
                if ch[0] not in single or not is_letter(mark) or unicodedata.category(mark) != "Lm":
                    raise Skip(f"key {ch} types more than one character")
                if mark not in single:
                    single.add(mark)
                    kept.append({"label": mark})
                continue
            kept.append(k)
        texts[r] = kept

    main_letters = {lower(key_char(k)) for row in texts for k in row if is_letter(key_char(k))}
    has_digits = any(alt.isdigit() and len(alt) == 1 for row in texts for k in row for alt in k.get("longPress", []))

    def lead_and_rest(key: dict, row: int, col: int) -> tuple[str | None, list[str]]:
        holds = list(key.get("longPress", []))
        if holds and not is_letter(holds[0]):
            return holds[0], holds[1:]
        row = qwerty_row[row]
        if not has_digits and row >= 0 and col < len(POSITIONAL_LEADS[row]):
            return POSITIONAL_LEADS[row][col], holds
        return None, holds

    claimed: set[str] = set()
    folded: list[list[dict]] = []
    for r, row in enumerate(texts):
        out: list[dict] = []
        col = 0
        i = 0
        while i < len(row):
            key = row[i]
            ch = key_char(key)
            if not is_letter(ch):
                standalone = {k: v for k, v in key.items() if k != "width"}
                out.append(standalone)
                i += 1
                col += 1
                continue
            group = [key]
            if i + 1 < len(row) and is_letter(key_char(row[i + 1])):
                group.append(row[i + 1])
            pair = [lower(key_char(k)) for k in group]
            hold: list[str] = []
            extras: list[str] = []
            leads = []
            for n, k in enumerate(group):
                lead, rest = lead_and_rest(k, r, col + n)
                leads.append(lead)
                for alt in rest:
                    if is_letter(alt) and lower(alt) in main_letters:
                        continue  # it has a key of its own
                    # A letter written with a combining mark (Dutch j́) stays
                    # behind the hold, out of the set: a keystroke is one
                    # character. Languages whose words need them are left out
                    # before this (needs_marks).
                    if alt in hold or alt in pair:
                        continue
                    hold.append(alt)
                    # Latin letters only: French's y holds π, which no French
                    # word is spelled with.
                    if is_latin(alt) and lower(alt) not in claimed and lower(alt) not in extras:
                        extras.append(lower(alt))
            claimed.update(extras)
            letters = "".join(dict.fromkeys(pair + extras))
            long_press = ([leads[0]] if leads[0] else []) + [key_char(k) for k in group]
            if len(group) > 1 and leads[1]:
                long_press.append(leads[1])
            long_press += hold
            new = {
                "label": "".join(upper(c) for c in pair),
                "output": pair[0],
                "longPress": long_press,
            }
            if len(letters) > 1:
                new["letters"] = letters
            # Turkish dotted İ on a key of its own. A pair's label stays as
            # it is drawn whatever shift does, as English's does.
            if group[0].get("shiftLabel") and "letters" not in new:
                new["shiftLabel"] = group[0]["shiftLabel"]
            out.append(new)
            i += len(group)
            col += len(group)
        folded.append(out)

    shift_keys = len(folded[-1])
    width = max([len(row) for row in folded[:-1]] + [shift_keys + 1])
    rows: list[list[dict]] = []
    for row in folded[:-1]:
        for key, w in zip(row, apportion([1.0] * len(row), width)):
            if w != 1:
                key["width"] = plain(w)
        rows.append(row)
    flank = plain(round((width - shift_keys) / 2, 2))
    shift = dict(shift_row[0], width=flank)
    delete = dict(shift_row[-1], width=flank)
    rows.append([shift] + folded[-1] + [delete])
    scaled = apportion([float(k.get("width", 1)) for k in bottom], width)
    rows.append([dict(k, width=plain(w)) for k, w in zip(bottom, scaled)])
    for row in rows[-2:]:
        for key in row:
            if key.get("width") == 1:
                del key["width"]
    return rows


# ---------------------------------------------------------------------------
# Output.
# ---------------------------------------------------------------------------

def endonym(display: str) -> str:
    """"Deutsch · German" -> "Deutsch", the name the T9 keypads carry too.

    A script in brackets is dropped ("Qazaqşa (latyn)" -> "Qazaqşa"): the board
    is listed under that language already, and brackets inside the name's own
    brackets read badly.
    """
    return re.sub(r"\s*\([^()]*\)$", "", display.split(" · ")[0])


def needs_marks_in_holds(rows: list[list[dict]]) -> bool:
    """For a language with no keypad: whether its own grid offers letters only a mark can write."""
    for row in rows:
        for key in row:
            for alt in [key_char(key)] + key.get("longPress", []) if is_text(key) else []:
                if len(alt) > 1 and is_letter(alt[0]) and len(unicodedata.normalize("NFC", alt)) > 1 and all(
                    unicodedata.category(c).startswith("M") for c in alt[1:]
                ):
                    return True
    return False


def write_language_map(repo: Path, by_lang: dict[str, list[str]]):
    lines = [
        "package com.wasimaster.wmkeyboard.core.script",
        "",
        "/**",
        " * Compact QWERTY on each language's shelf (issue #332): the language's",
        " * QWERTY, QWERTZ or AZERTY folded two letters to a key, by the langId in",
        " * each file. Generated by `scripts/gen_compact_qwerty_layouts.py`; do not edit.",
        " */",
        "internal object CompactLayouts {",
        "",
        "    /** Built on every read: [LanguageRegistry] joins it on once and nothing else needs it. */",
        "    val extraLayoutIds: Map<String, List<String>> get() = mapOf(",
    ]
    for lang in sorted(by_lang):
        ids = ", ".join(f'"{i}"' for i in by_lang[lang])
        lines.append(f'        "{lang}" to listOf({ids}),')
    lines += ["    )", "}", ""]
    (repo / LANGUAGE_MAP).write_text("\n".join(lines), encoding="utf-8")


def main():
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument("--repo", type=Path, default=REPO, help="the checkout read from")
    ap.add_argument("--out", type=Path, help="where the boards go (default: the repo's layouts)")
    ap.add_argument("--dry-run", action="store_true")
    a = ap.parse_args()
    repo: Path = a.repo
    layouts = repo / LAYOUTS
    out_dir = a.out or layouts
    builtin_source = (repo / LAYOUT_DIR / "BuiltInLayouts.kt").read_text(encoding="utf-8")
    langs = languages(repo)

    # The T9 keypads in Latin script, ours before Samsung's and Gboard's.
    keypads = {}
    for path in sorted(layouts.glob(f"*_t9{SUFFIX}"), key=lambda p: p.name.startswith(("sam_", "gb_"))):
        spec = json.loads(path.read_text(encoding="utf-8"))["layout"]
        letters = "".join(k.get("letters", "") for row in spec["layers"]["letters"]["rows"] for k in row)
        if any(unicodedata.name(c, "").startswith("LATIN") for c in letters):
            keypads.setdefault(spec["langId"], spec)
    with_list = set(keypads) | {
        lang for lang in word_lists(repo) if lang in langs and langs[lang].script == "LATIN"
    }

    written: list[str] = []
    skipped: list[tuple[str, str]] = []
    by_lang: dict[str, list[str]] = {}
    for lang in sorted(with_list):
        if lang in SKIP_LANGUAGES:
            skipped.append((lang, SKIP_LANGUAGES[lang]))
            continue
        if lang not in langs:
            skipped.append((lang, "no hand-written or corpus language lists it"))
            continue
        if lang in keypads and needs_marks(keypads[lang]) and lang not in PRECOMPOSED_ENOUGH:
            skipped.append((lang, "its words are spelled with standalone combining marks"))
            continue
        reasons = []
        result = None
        for layout_id in langs[lang].layout_ids:
            if layout_id.startswith("builtin_"):
                rows = builtin_letter_rows(builtin_source, layout_id)
                spec = {"layers": {}} if rows else None
            else:
                path = layouts / f"{layout_id.removeprefix('asset_')}{SUFFIX}"
                if not path.exists():
                    continue
                spec = json.loads(path.read_text(encoding="utf-8"))["layout"]
                if any(spec.get(f) for f in ("composer", "keyman", "inputMethod", "sequenceRules", "strip", "grid")):
                    continue
                rows = spec["layers"].get("letters", {}).get("rows")
            if not rows or len(rows) < 3:
                continue
            family = family_of(rows)
            if family is None:
                continue
            if lang not in keypads and needs_marks_in_holds(rows):
                reasons.append(f"{layout_id}: has letters only a combining mark writes, and no keypad says the list needs none")
                continue
            outputs = {key_char(k) for row in rows for k in row if is_text(k)}
            try:
                folded = fold(rows, turkish_case={"i", "ı"} <= outputs)
            except Skip as e:
                reasons.append(f"{layout_id}: {e}")
                continue
            result = (layout_id, family, folded, spec)
            break
        if result is None:
            skipped.append((lang, "; ".join(reasons) or "no QWERTY, QWERTZ or AZERTY layout"))
            continue
        layout_id, family, folded, spec = result
        stem = f"{lang.lower().replace('-', '_')}_compact_{family}"
        layers = {"letters": {"rows": folded}}
        for name, layer in spec["layers"].items():
            if name != "letters":
                layers[name] = layer
        doc = {
            "format": "wmkeyboard-layout",
            "version": 1,
            "layout": {
                "id": f"asset_{stem}",
                "name": f"Compact {FAMILIES[family]} ({endonym(langs[lang].display)})",
                "langId": lang,
                "layers": layers,
                # As builtin_compact: Tab, caps lock and a mirrored shift
                # bolted onto a five-column grid make it neither.
                "tabletExpand": False,
            },
        }
        text = json.dumps(doc, ensure_ascii=False, indent=2) + "\n"
        json.loads(text)
        if not a.dry_run:
            (out_dir / f"{stem}{SUFFIX}").write_text(text, encoding="utf-8")
        by_lang.setdefault(lang, []).append(f"asset_{stem}")
        written.append(f"{stem} <- {layout_id}")

    if not a.dry_run:
        write_language_map(repo, by_lang)
    print(f"{len(written)} Compact boards written")
    for w in written:
        print("  +", w)
    print(f"{len(skipped)} languages left out:")
    for lang, why in skipped:
        print(f"  - {lang}: {why}")


if __name__ == "__main__":
    sys.exit(main())
