#!/usr/bin/env python3
"""Keeps the numbers a settings link is written in: app/src/main/assets/share/setting-codes.txt.

    python3 scripts/setting_codes.py                     add new choices, list undecided settings
    python3 scripts/setting_codes.py --check             fail when the table is broken
    python3 scripts/setting_codes.py --share KEY...      give settings a number
    python3 scripts/setting_codes.py --private KEY...    note that settings never go in a link

A settings link (SettingsLink.kt) holds no names. It says "number 212 is on",
and the phone that opens it looks 212 up in this table. So the table only ever
grows at the end: a line that moved or went away would turn every link already
sent into something else. A setting that is gone keeps its line, marked retired
with a minus after its type ("b- old_key").

The table is also the list of what a link may carry. A setting that is not in
it is not shared, so a new one stays private until somebody runs --share.
Ask what the value says about the person before doing that. Passwords, server
addresses, names, places, lists of apps, and switches that guard privacy
belong in scripts/setting-codes-private.txt, which only keeps this script from
asking about them again.

A key line is "<type> <key>":

    b i l f    switch, whole number, long, decimal
    c          text made of choices: sent only when every part of it is a word
               below, a constant's name, a number, or four characters at most,
               so an id made on one phone never leaves it
    s          free text, sent as it is
    t          a set of texts

and may end in what most links will say of it, which then costs next to
nothing: "on" or "off", what a switch is until somebody touches it, or the
choices the setting offers, "SYSTEM,LIGHT,DARK". That is part of how the links
are read, so it is written with the line or never: a default that changes, or a
choice that is added, is not changed or added there, and still works.

A "w <word>" line is one choice (an enum constant or a built-in id), numbered
separately. Choices are read from the enums the "c" settings are stored from.
"""
import argparse
import glob
import os
import re
import subprocess
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
TABLE = "app/src/main/assets/share/setting-codes.txt"
PRIVATE = "scripts/setting-codes-private.txt"
SETTINGS = "core/settings/src/main/java/com/wasimaster/wmkeyboard/core/settings"

HEADER = """# The numbers a settings link is written in (SettingsLink.kt).
#
# Append only: a line's place is its number, and moving or deleting one changes
# what every link already sent says. A setting that is gone keeps its line as
# "b- old_key", and what follows the name never changes either. Only settings
# listed here can travel in a link.
# Written by scripts/setting_codes.py, which explains the line types.
"""

TYPES = {"boolean": "b", "int": "i", "long": "l", "float": "f", "string": "cs", "stringSet": "t"}
KEY_LINE = re.compile(r"^([bilfcst])(-?) ([a-z][a-z0-9_]*)(?: ([A-Za-z0-9_.,-]+))?$")
WORD_LINE = re.compile(r"^w ([A-Za-z0-9_.-]{2,64})$")

# Keys made from a base name and a screen shape or a side, which no literal in
# the source spells out in full.
SHAPES = ["landscape", "unfolded", "landscape_unfolded"]
SHAPED = {
    "int": ["key_height", "number_row_height", "bottom_padding", "keyboard_width_percent", "bottom_row_height",
            "toolbar_height"],
    "float": ["font_scale", "keyboard_scale", "key_gap_scale", "side_pad_left_scale", "side_pad_right_scale"],
    "string": ["keyboard_alignment"],
    "boolean": ["full_width_bars", "number_row", "allow_one_handed", "allow_split"],
}
SIDED = {"int": ["one_handed_width", "one_handed_height_scale"], "string": ["one_handed_side"]}


def read(rel):
    with open(os.path.join(ROOT, rel), encoding="utf-8") as f:
        return f.read()


def sources():
    out = {}
    for top in ("core", "feature"):
        for path in glob.glob(os.path.join(ROOT, top, "*/src/main/java/**/*.kt"), recursive=True):
            with open(path, encoding="utf-8") as f:
                out[path] = f.read()
    return out


def stored_keys(files):
    """Every preference key a literal names, to its type and its constant's name, in source order."""
    keys = {}
    pattern = re.compile(r'(?:val (\w+)[^=\n]*=\s*)?\b(\w+?)PreferencesKey\(\s*"([^"$]+)"')
    ordered = sorted(files, key=lambda p: (not p.endswith("/SettingsRepository.kt"), p))
    for path in ordered:
        if "/core/settings/" not in path:
            continue
        for const, kind, key in pattern.findall(files[path]):
            if kind in TYPES:
                keys.setdefault(key, (kind, const, path))
    for kind, bases in SHAPED.items():
        for base in bases:
            for shape in SHAPES:
                keys.setdefault(f"{base}_{shape}", (kind, "", ""))
    for kind, bases in SIDED.items():
        for base in bases:
            for side in ("portrait", "landscape"):
                keys.setdefault(f"{base}_{side}", (kind, "", ""))
    return keys


def enums(files):
    """Enum name to its constants, and to the quoted id of each when it has one."""
    out = {}
    for text in files.values():
        for m in re.finditer(r"\benum class (\w+)[^{]*?\{", text):
            body = text[m.end():]
            depth, end = 1, 0
            for end, ch in enumerate(body):
                depth += (ch == "{") - (ch == "}")
                if depth == 0:
                    break
            body = re.sub(r"/\*.*?\*/|//[^\n]*", "", body[:end], flags=re.S)
            names, level, start = [], 0, 0
            for i, ch in enumerate(body + ","):
                if ch in "({[":
                    level += 1
                elif ch in ")}]":
                    level -= 1
                elif ch in ",;" and level == 0:
                    piece = re.sub(r"@\w+(\([^)]*\))?\s*", "", body[start:i]).strip()
                    entry = re.match(r'([A-Z][A-Za-z0-9_]*)\s*(?:\(\s*(?:id\s*=\s*)?"([^"]*)")?', piece)
                    if entry:
                        names.append((entry[1], entry[2]))
                    start = i + 1
                    if ch == ";":
                        break
            if names:
                out.setdefault(m[1], names)
    return out


def choices(files, keys, shared):
    """The enum constants the shared choice settings are stored from, most used first."""
    known = enums(files)
    wanted = {}
    for key in shared:
        kind, const, path = keys.get(key, ("", "", ""))
        if not const:
            continue
        text = files[path]
        near = set()
        for m in re.finditer(r"\b%s\b" % const, text):
            around = text[max(0, m.start() - 260):m.end() + 260]
            near.update(re.findall(r"\b([A-Z]\w+)(?:\.(?:valueOf|entries|of|parse|from\w*)|::)", around[200:]))
            setter = re.findall(r"fun \w+\(([^)]*)\)", around[:260])
            if setter:
                near.update(re.findall(r"\b([A-Z]\w+)", setter[-1]))
        for name in near & known.keys():  # the types in the setter, and those the reader parses
            wanted[name] = wanted.get(name, 0) + 1
    count = {}
    for name, uses in wanted.items():
        for constant, ident in known[name]:
            count[constant] = count.get(constant, 0) + uses
            if ident and WORD_LINE.match("w " + ident):
                count[ident] = count.get(ident, 0) + 1
    tools = [c for c, _ in known.get("ToolbarTool", [])]
    return tools, sorted((w for w in count if len(w) > 1), key=lambda w: (-count[w], w))


# Values of choice settings that no enum lists: the voice options, and the
# actions a key, a swipe or a held button can be given. An action that starts
# another app or a plugin is left out, so a link cannot carry one.
OPTIONS = """
default phone auto wired usb bluetooth recognition communication unprocessed mic panel strip bar ring wave off light
strong silero firered loudness cpu gpu gpu_cpu ultra high medium low none keyboard ask_ai look_up translate_screen
write_clip menu hide server gemini whisper whistle asr4all parakeet moonshine sherpa omnilingual qwen3 vosk block
interactive plain tool applet system device action label icon type true false text
""".split()
HELD_BACK = {"broadcast", "package", "plugin", "switch_input_method", "unknown", "layout", "custom", "app", "pair"}


COMMON = 24


def built_in_ids(files):
    """The built-in themes' ids, the key actions' names, the voice engines' ids and [OPTIONS]."""
    out = list(OPTIONS)
    for path, text in files.items():
        if "/core/theme/" in path:
            out += re.findall(r'\bid = "(builtin_[a-z0-9_]+)"', text)
        if "/core/layout/" in path and ("KeyActions" in path or "TextEdit" in path):
            out += re.findall(r'@SerialName\("([a-z0-9_]+)"\)', text)
        out += re.findall(r'const val ENGINE_\w+ = "([a-z0-9_-]+)"', text)
    return [w for w in dict.fromkeys(out) if w not in HELD_BACK and len(w) > 1]


def hinted(hint, table):
    """The choices in [hint] that have no number."""
    return [w for w in hint.split(",") if f"w {w}" not in table]


def lines_of(text):
    return [line for line in text.split("\n") if line and not line.startswith("#")]


def main():
    args = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    args.add_argument("--check", action="store_true")
    args.add_argument("--share", nargs="+", default=[], metavar="KEY")
    args.add_argument("--private", nargs="+", default=[], metavar="KEY")
    args.add_argument("--text", action="store_true", help="with --share: free text (s), not choices (c)")
    args = args.parse_args()

    table = lines_of(read(TABLE)) if os.path.exists(os.path.join(ROOT, TABLE)) else []
    private = lines_of(read(PRIVATE)) if os.path.exists(os.path.join(ROOT, PRIVATE)) else []
    files = sources()
    keys = stored_keys(files)
    backup = read(f"{SETTINGS}/SettingsBackup.kt")
    secret_block = backup[backup.index("val SECRET_KEYS"):]
    secrets = set(re.findall(r'^\s+"(\w+)"', secret_block[:secret_block.index("\n    )")], re.M))

    problems, seen, shared, words = [], set(), {}, set()
    for line in table:
        key, word = KEY_LINE.match(line), WORD_LINE.match(line)
        name = key[3] if key else word and "w " + word[1]
        if not name:
            problems.append(f'not a line this reads: "{line}"')
            continue
        if name in seen:
            problems.append(f'twice: "{line}"')
        seen.add(name)
        if word:
            words.add(word[1])
        elif key[4] and (key[4] not in ("on", "off") if key[1] == "b" else key[1] != "c" or hinted(key[4], table)):
            problems.append(f'neither a default nor choices of the table: "{line}"')
        if key and not key[2]:
            shared[key[3]] = key[1]
    for key, kind in shared.items():
        if key in secrets:
            problems.append(f"{key} is a password or key and must never be in a link")
        if key in private:
            problems.append(f"{key} is in both lists")
        if key not in keys:
            problems.append(f'no setting is called {key} any more: mark its line "{kind}- {key}"')
        elif kind not in TYPES[keys[key][0]]:
            problems.append(f"{key} is a {keys[key][0]}, not {kind}")
    try:
        old = lines_of(subprocess.run(["git", "show", f"HEAD:{TABLE}"], cwd=ROOT, capture_output=True, text=True,
                                      check=True).stdout)
        plain = lambda line: re.sub(r"^([bilfcst])- ", r"\1 ", line)
        if [plain(x) for x in table[:len(old)]] != [plain(x) for x in old]:
            problems.append("lines moved, changed or went away since the last commit")
    except subprocess.CalledProcessError:
        pass  # not committed yet

    if problems:
        for p in problems:
            print("FAIL ", p)
        return 1
    if args.check:
        print(f"ok    {len(shared)} settings and {len(words)} choices have a number")
        return 0

    for key in args.share:
        if key not in keys or key in secrets:
            print("FAIL ", key, "is a secret" if key in secrets else "is not a setting")
            return 1
        if key in shared:
            continue
        letter = TYPES[keys[key][0]]
        letter = letter if len(letter) == 1 else ("s" if args.text else "c")
        table.append(f"{letter} {key}")
        shared[key] = letter
        private = [p for p in private if p != key]
    private = sorted(set(private) | {k for k in args.private if k not in shared})

    tools, found = choices(files, keys, [k for k, t in shared.items() if t in "ct"])
    # The first 128 choices take one byte in a link: the constants most settings
    # share, then the tools, which a toolbar is a long list of.
    fresh = [w for w in dict.fromkeys(found[:COMMON] + tools + found + built_in_ids(files))
             if w not in words and w not in HELD_BACK and WORD_LINE.match("w " + w)]
    table += [f"w {w}" for w in fresh]
    with open(os.path.join(ROOT, TABLE), "w", encoding="utf-8") as f:
        f.write(HEADER + "".join(line + "\n" for line in table))
    with open(os.path.join(ROOT, PRIVATE), "w", encoding="utf-8") as f:
        f.write("# Settings that never go in a settings link. See scripts/setting_codes.py.\n")
        f.write("".join(line + "\n" for line in private))
    undecided = [k for k in keys if k not in shared and k not in private and k not in secrets]
    print(f"{TABLE}: {len(shared)} settings, {len(words) + len(fresh)} choices, {len(fresh)} of them new")
    if undecided:
        print(f"{len(undecided)} settings are in neither list, and stay out of links until they are:")
        print("  " + " ".join(undecided))
    return 0


if __name__ == "__main__":
    sys.exit(main())
