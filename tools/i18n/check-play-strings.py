#!/usr/bin/env python3
"""List the strings of a Play-built APK that Android cannot format.

Play translates the app on its own after an upload, and has sent back strings
with a placeholder of the wrong kind, one too many, or a per cent sign it
halved. The app reads its format strings through safeString, so these show a
clumsy text and do not close it any more, but the words are still wrong.

    python3 tools/i18n/check-play-strings.py path/to/universal.apk

Where the APK comes from is in pull-play-translations.py. Exits 1 when a
string the code gives values to is broken.
"""

from __future__ import annotations

import importlib.util
import re
import subprocess
import sys
from collections import defaultdict
from pathlib import Path

REPO = Path(__file__).resolve().parents[2]
SPEC = re.compile(r"%(\d+\$)?([-#+ 0,(<]*)(\d+)?(\.\d+)?([a-zA-Z%])")
NAME = re.compile(r"\s*resource 0x\w+ (string|plurals)/(\S+)")
VALUE = re.compile(r'\s*\(([^)]*)\) "(.*)"\s*$')
PLURALS = re.compile(r"\s*\(([^)]*)\) \(plurals\)")
QUANTITY = re.compile(r'\s*(zero|one|two|few|many|other)="(.*)"\s*$')
NUMBERS = ("dox", "feg")


def parse(text: str) -> dict | None:
    """Each placeholder's number and kind, or None where Java's Formatter throws."""
    found, plain, at = {}, 0, 0
    while (start := text.find("%", at)) >= 0:
        match = SPEC.match(text, start)
        if not match or match[5] not in "%nbBhHsScCdoxXeEfgGaA":
            return None
        if match[5] == "%" and (match[1] or match[2]):
            return None
        if match[5] not in "%n":
            if match[1]:
                number = int(match[1][:-1])
            else:
                plain += 1
                number = plain
            found.setdefault(number, match[5])
        at = match.end()
    return found


def problem(english: dict, text: str) -> str | None:
    theirs = parse(text)
    if theirs is None:
        return "does not parse"
    if set(theirs) - set(english):
        return "asks for a value that is not given"
    for number, kind in theirs.items():
        if any(kind in group and english[number] not in group for group in NUMBERS):
            return "wants a number where a text is given"
    return None


def main() -> int:
    spec = importlib.util.spec_from_file_location("pull", REPO / "tools/i18n/pull-play-translations.py")
    pull = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(pull)

    code = "".join(
        p.read_text(encoding="utf-8")
        for top in ("app", "core", "feature")
        for p in (REPO / top).rglob("*.kt")
        if "/src/" in str(p) and "/build/" not in str(p)
    )
    formatted = set(re.findall(r"R\.(?:string|plurals)\.(\w+)\s*,", code))

    bad = defaultdict(list)
    name, english, locale = None, {}, ""
    dump = subprocess.Popen(
        [pull.find_aapt2(), "dump", "resources", sys.argv[1]], stdout=subprocess.PIPE, text=True, errors="replace"
    )
    for line in dump.stdout:
        if match := NAME.match(line):
            name, english = match[2], {}
            continue
        if match := PLURALS.match(line):
            locale = match[1]
            continue
        if match := VALUE.match(line):
            locale, text = match[1], match[2]
        elif match := QUANTITY.match(line):
            text = match[2]
        else:
            continue
        if name is None or "%" not in text and locale:
            continue
        if not locale:
            english.update(parse(text) or {})
        elif english and (what := problem(english, text)):
            bad[name].append(f"{locale}: {what}: {text}")
    if dump.wait():
        sys.exit("aapt2 failed")

    for key, rows in sorted(bad.items(), key=lambda entry: (entry[0] not in formatted, -len(entry[1]))):
        print(f"{key}{'' if key in formatted else ' (never given values)'}")
        for row in rows:
            print(f"    {row}")
    broken = sum(key in formatted for key in bad)
    print(f"{broken} strings the code gives values to are broken, {len(bad) - broken} others")
    return 1 if broken else 0


if __name__ == "__main__":
    sys.exit(main())
