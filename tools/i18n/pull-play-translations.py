#!/usr/bin/env python3
"""Pull Gemini-generated translations back out of a Play-built APK.

Play's automatic app strings translation injects translations into the app
bundle server-side. They never reach this repo, so the GitHub and F-Droid
builds ship English only. This script recovers them.

Get the APK from Play Console:
    Test and release > Latest releases and app bundles > App bundle explorer
    > pick the version > Downloads tab > "Signed, universal APK"

The universal APK merges every language split, so one file carries all locales.

    python3 tools/i18n/pull-play-translations.py path/to/universal.apk

Keys are matched against this repo's own values/strings*.xml, so strings from
AndroidX, Material and every other dependency are dropped automatically, and
each key lands back in the module that declares it.

A translation a person wrote is never lost to a pull. Play's text goes in
values-<locale>/strings.xml, people's in strings_by_hand.xml beside it, and
neither declares a key the other has (a duplicate resource fails the build).
A person does not have to know that: most pull requests edit strings.xml, since
that is where the words are (#1629). So before it writes anything, a pull
compares strings.xml as committed with what the last pull left there, and moves
every translation that differs into strings_by_hand.xml. To do only that:

    python3 tools/i18n/pull-play-translations.py --protect

What the last pull left is read from git: the commit that last changed
tools/i18n/last-pull.txt, which every pull rewrites. So commit a pull as it
comes, and put fixes to it in a commit of their own.

Play's text is taken only where the APK's English is the repo's English. An
older APK translates older words, and up to 0.6.7 each pull put hundreds of
settings back to what they said before they were changed. Where the English
differs, or the APK has no translation, what the repo holds stays.

Play translates a string once and never again. Between 0.6.8 and 0.6.9 the
English of 65 strings changed, and all 48 languages still said what the old
English said. Such a translation is left out too, and the string is listed in
tools/i18n/play-outdated.txt so that later pulls leave it out as well, until
Play's text for it changes. Only a string with a new name is translated anew, so
an English text whose meaning changes should get one.

Text that is not the language at all is left out: Gemini answers some strings
with filler such as "555", or in another language's letters (see nonsense()).

To hand a string back to Play, delete its line from strings_by_hand.xml, commit
and pull again. A pull lists the hand translations whose English has changed
since they were written: they are kept, and someone should read them again.

tools/i18n/test_pull.py covers all of this without an APK.
"""

from __future__ import annotations

import argparse
import hashlib
import html.entities
import json
import os
import re
import subprocess
import sys
import unicodedata
import xml.etree.ElementTree as ET
from collections import defaultdict
from pathlib import Path

REPO = Path(__file__).resolve().parents[2]
MODULES = ["app"] + [
    str(p.relative_to(REPO))
    for p in sorted(REPO.glob("core/*"))
    if (p / "src/main/res/values").is_dir()
] + [
    str(p.relative_to(REPO))
    for p in sorted(REPO.glob("feature/*"))
    if (p / "src/main/res/values").is_dir()
]

RES_LINE = re.compile(r"^\s+resource 0x[0-9a-f]+ (string|plurals)/(\S+)")
VAL_LINE = re.compile(r'^\s+\(([^)]*)\)\s+"(.*)"\s*$', re.S)
PLURAL_HEAD = re.compile(r"^\s+\(([^)]*)\)\s+\(plurals\) size=\d+")
PLURAL_ITEM = re.compile(r'^\s+(zero|one|two|few|many|other)="(.*)"\s*$', re.S)
# The first line of a value, and any line that starts something new.
VALUE_START = re.compile(r'^\s+(?:\([^)]*\)\s+|(?:zero|one|two|few|many|other)=)"')
STRUCTURE = re.compile(r'^(?:\s+(?:resource 0x|type |\([^)]*\)\s|(?:zero|one|two|few|many|other)=")|\S)')
# Captures position and conversion separately: "%1$s" -> ("1", "s").
PLACEHOLDER = re.compile(r"%(?:(\d+)\$)?([a-zA-Z])")
# Gemini sometimes emits "% s", which is not a valid conversion and throws.
MALFORMED = re.compile(r"%[ \t]+[a-zA-Z]")
DASHES = re.compile(r"[–—]")
# Translations a person wrote or checked, one file per values-<locale> folder.
# The pull leaves their keys alone; see the docstring.
HAND_FILE = "strings_by_hand.xml"
PLAY_FILE = "strings.xml"
# Rewritten by every pull, so its last commit is what the last pull left. A
# "base <commit>" line names that commit outright instead.
MARKER = "tools/i18n/last-pull.txt"
# Strings Play still translates from words the app no longer says: a name and a
# fingerprint of Play's translations, a line each. Rewritten by every pull.
OUTDATED = "tools/i18n/play-outdated.txt"
LOCALE_FILE = re.compile(r"^(.+)/src/main/res/values-([^/]+)/strings[^/]*\.xml$")
ENGLISH_FILE = re.compile(r"^(.+)/src/main/res/values/strings[^/]*\.xml$")
# One resource as it is written in the file, its indentation and newline too.
ELEMENT = re.compile(r'[ \t]*<(string|plurals)(?=\s)[^>]*?\bname="([^"]+)"[^>]*?'
                     r"(?:/>|>.*?</\1>)[ \t]*\n?", re.S)
COMMENT = re.compile(r"<!--.*?-->", re.S)
# On an English string whose "%" is a per cent sign. aapt2 does not keep it, so
# the translation takes it from the English.
UNFORMATTED = ' formatted="false"'
# Characters XML 1.0 does not allow anywhere in a document, escaped or not.
# aapt2 hands back whatever Play stored, and 0.5.12 carried four Icelandic
# values that were nothing but U+0000, which failed every build at
# mergeResources with "An invalid XML character (Unicode: 0x0)".
FORBIDDEN = re.compile("[\x00-\x08\x0b\x0c\x0e-\x1f\ud800-\udfff\ufffe\uffff]")


def find_aapt2() -> str:
    env = os.environ.get("AAPT2")
    if env and Path(env).exists():
        return env
    roots = [
        Path(os.environ.get("ANDROID_HOME", "")),
        Path(os.environ.get("ANDROID_SDK_ROOT", "")),
        Path.home() / "Library/Android/sdk",
        Path.home() / "Android/Sdk",
    ]
    found = []
    for root in roots:
        if root and (root / "build-tools").is_dir():
            found += sorted((root / "build-tools").glob("*/aapt2"))
    if not found:
        sys.exit("No aapt2 found. Set AAPT2=/path/to/aapt2 or ANDROID_HOME.")
    return str(found[-1])


def dump(apk: Path) -> str:
    aapt2 = find_aapt2()
    out = subprocess.run(
        [aapt2, "dump", "resources", str(apk)],
        capture_output=True, text=True, check=False,
    )
    if out.returncode != 0:
        sys.exit(f"aapt2 failed:\n{out.stderr[:2000]}")
    return out.stdout


def _joined(text: str):
    """The dump's lines, with a value that holds newlines put back in one piece.

    aapt2 prints them as they are, so such a value runs over several lines. Read
    line by line it matched nothing, and every pull dropped it.
    """
    held = None
    for line in text.split("\n"):
        if held is not None:
            if held.rstrip().endswith('"') and STRUCTURE.match(line):
                yield held
                held = None
            else:
                held += "\n" + line
                continue
        if VALUE_START.match(line):
            held = line
        else:
            yield line
    if held is not None:
        yield held


def parse_dump(text: str) -> dict:
    """-> {(kind, key): {locale: str | {quantity: str}}}"""
    table: dict = {}
    kind = key = None
    plural_locale = None
    for line in _joined(text):
        m = RES_LINE.match(line)
        if m:
            kind, key = m.group(1), m.group(2)
            table.setdefault((kind, key), {})
            plural_locale = None
            continue
        if key is None:
            continue
        m = PLURAL_HEAD.match(line)
        if m:
            plural_locale = m.group(1)
            table[(kind, key)][plural_locale] = {}
            continue
        if plural_locale is not None:
            m = PLURAL_ITEM.match(line)
            if m:
                table[(kind, key)][plural_locale][m.group(1)] = m.group(2)
                continue
        m = VAL_LINE.match(line)
        if m:
            plural_locale = None
            table[(kind, key)][m.group(1)] = m.group(2)
    return table


def repo_keys() -> tuple[dict, set]:
    """-> ({(kind, key): module}, {keys marked translatable="false"})"""
    owner: dict = {}
    untranslatable: set = set()
    for module in MODULES:
        values = REPO / module / "src/main/res/values"
        for path in sorted(values.glob("strings*.xml")):
            try:
                root = ET.parse(path).getroot()
            except ET.ParseError as exc:
                print(f"  ! unparseable {path}: {exc}", file=sys.stderr)
                continue
            for node in root:
                if node.tag not in ("string", "plurals"):
                    continue
                name = node.get("name")
                if not name:
                    continue
                if node.get("translatable") == "false":
                    untranslatable.add((node.tag, name))
                    continue
                owner[(node.tag, name)] = module
    return owner, untranslatable


def git(*args: str, check: bool = True) -> str:
    out = subprocess.run(["git", "-C", str(REPO), *args],
                         capture_output=True, text=True, check=False)
    if check and out.returncode != 0:
        sys.exit(f"git {' '.join(args[:3])} failed:\n{out.stderr[:2000]}")
    return out.stdout


def elements(text: str) -> dict:
    """-> {(kind, key): the element as written}, comments left out."""
    return {(m.group(1), m.group(2)): m.group(0)
            for m in ELEMENT.finditer(COMMENT.sub("", text))}


def same(a: str | None, b: str | None) -> bool:
    """Whether two elements hold the same translation, however laid out."""
    def canon(raw):
        raw = raw.replace(UNFORMATTED, "", 1)
        return re.sub(r"\s+", " ", re.sub(r">\s+<", "><", raw)).strip()
    return a is not None and b is not None and canon(a) == canon(b)


def at_commit(commit: str, pattern: re.Pattern) -> dict:
    """-> {path: text} of the files of [commit] whose path fits [pattern]."""
    paths = [p for p in git("ls-tree", "-r", "--name-only", commit).splitlines()
             if pattern.match(p)]
    if not paths:
        return {}
    out = subprocess.run(["git", "-C", str(REPO), "cat-file", "--batch"],
                         input="".join(f"{commit}:{p}\n" for p in paths).encode(),
                         capture_output=True, check=True).stdout
    files, at = {}, 0
    for path in paths:
        end = out.index(b"\n", at)
        size = int(out[at:end].split()[2])
        files[path] = out[end + 1:end + 1 + size].decode("utf-8")
        at = end + 1 + size + 1
    return files


def last_pull() -> str:
    """The commit holding the translations as the last pull left them."""
    path = REPO / MARKER
    named = re.search(r"^base ([0-9a-f]{7,40})$", path.read_text(encoding="utf-8"), re.M) \
        if path.exists() else None
    commit = named.group(1) if named else git("log", "-1", "--format=%H", "--", MARKER).strip()
    if not commit:
        sys.exit(f"{MARKER} is not in git, so nothing says which translations are "
                 "Play's and which a person changed. Restore it first.")
    if subprocess.run(["git", "-C", str(REPO), "merge-base", "--is-ancestor", commit, "HEAD"],
                      capture_output=True, check=False).returncode != 0:
        sys.exit(f"The last pull's commit {commit} is not in this history (a shallow "
                 "clone?). Without it a pull cannot tell what a person changed.")
    return commit


def fingerprint(locales: dict) -> str:
    """Names Play's translations of one string, whatever its English is."""
    rows = sorted((locale, value) for locale, value in locales.items() if locale)
    return hashlib.sha1(json.dumps(rows, sort_keys=True).encode("utf-8")).hexdigest()[:12]


def read_outdated() -> dict:
    """-> {key: the fingerprint its outdated translations had}"""
    path = REPO / OUTDATED
    lines = path.read_text(encoding="utf-8").splitlines() if path.exists() else []
    return dict(m.groups() for m in (re.match(r"(\w+) ([0-9a-f]{12})$", line) for line in lines) if m)


def refuse_uncommitted() -> None:
    """A hand edit is found by reading commits, so one not committed yet would
    be overwritten. So would a second pull read the first as hand edits."""
    dirty = [line[3:] for line in git("status", "--porcelain", "--untracked-files=all").splitlines()
             if LOCALE_FILE.match(line[3:]) or line[3:] == MARKER]
    if dirty:
        sys.exit("Commit or restore these translations first, a pull reads them "
                 "from git:\n  " + "\n  ".join(dirty[:10]))


def hand_edits(owner: dict) -> dict:
    """-> {(module, locale): {(kind, key): element}} changed or added in
    strings.xml since the last pull. A key whose English is gone is not one."""
    before: dict = {}
    for path, text in at_commit(last_pull(), LOCALE_FILE).items():
        locale = LOCALE_FILE.match(path).group(2)
        for name, raw in elements(text).items():
            before[(locale, name)] = raw
    found: dict = {}
    for path, text in at_commit("HEAD", LOCALE_FILE).items():
        module, locale = LOCALE_FILE.match(path).groups()
        if Path(path).name != PLAY_FILE:
            continue
        for name, raw in elements(text).items():
            # By locale alone: a string moved to another module is not an edit.
            if name in owner and not same(raw, before.get((locale, name))):
                found.setdefault((module, locale), {})[name] = raw
    return found


def protect(edits: dict, owner: dict, dry_run: bool) -> int:
    """Move hand edits from strings.xml to the hand file of the module that
    declares the English, which is the one beside it unless the string moved."""
    for (module, locale), changed in sorted(edits.items()):
        folder = REPO / module / "src/main/res" / f"values-{locale}"
        print(f"  {module} {locale}: " + ", ".join(sorted(k for _, k in changed)[:6])
              + (f" and {len(changed) - 6} more" if len(changed) > 6 else ""))
        if dry_run:
            continue
        play = folder / PLAY_FILE
        play.write_text(_without(play.read_text(encoding="utf-8"), set(changed)), encoding="utf-8")
        for home in sorted({owner[name] for name in changed}):
            hand = REPO / home / "src/main/res" / f"values-{locale}" / HAND_FILE
            text = hand.read_text(encoding="utf-8") if hand.exists() else HAND_HEADER
            # Already there too, which no build would accept: the hand file wins.
            fresh = [raw for name, raw in sorted(changed.items(), key=lambda r: r[0][1])
                     if owner[name] == home and name not in elements(text)]
            body = "".join(raw.rstrip() + "\n" for raw in fresh)
            at = text.rindex("</resources>")
            hand.parent.mkdir(parents=True, exist_ok=True)
            hand.write_text(_declare(text[:at] + body + text[at:]), encoding="utf-8")
    return sum(len(c) for c in edits.values())


NAMESPACES = {"xliff": "urn:oasis:names:tc:xliff:document:1.2",
              "tools": "http://schemas.android.com/tools"}


def _declare(text: str) -> str:
    """[text] with the namespaces its elements use declared on <resources>."""
    for prefix, uri in NAMESPACES.items():
        if f"{prefix}:" in text and f"xmlns:{prefix}=" not in text:
            text = text.replace("<resources", f'<resources xmlns:{prefix}="{uri}"', 1)
    return text


def _without(text: str, names: set) -> str:
    return ELEMENT.sub(lambda m: "" if (m.group(1), m.group(2)) in names else m.group(0), text)


def hand_keys(edits: dict, owner: dict) -> dict:
    """-> {(module, locale): {(kind, key)}} no pull may write: what the files
    beside strings.xml declare, and the edits on their way there."""
    found: dict = {}
    for (_, locale), changed in edits.items():
        for name in changed:
            found.setdefault((owner[name], locale), set()).add(name)
    for module in MODULES:
        for path in sorted((REPO / module / "src/main/res").glob("values-*/strings*.xml")):
            if path.name == PLAY_FILE:
                continue
            locale = path.parent.name[len("values-"):]
            try:
                root = ET.parse(path).getroot()
            except ET.ParseError as exc:
                # Unreadable, its keys cannot be protected: stop rather than
                # write a strings.xml that may duplicate them.
                sys.exit(f"Unparseable {path}: {exc}")
            keys = {(node.tag, node.get("name")) for node in root
                    if node.tag in ("string", "plurals") and node.get("name")}
            found.setdefault((module, locale), set()).update(keys)
    return found


def outdated_by_hand() -> list[str]:
    """Hand translations whose English changed after their line was written."""
    now = _english(at_commit("HEAD", ENGLISH_FILE))
    then: dict = {}
    found = []
    for path, text in sorted(at_commit("HEAD", LOCALE_FILE).items()):
        if Path(path).name == PLAY_FILE:
            continue
        commits = [line.split(" ", 1)[0].lstrip("^")
                   for line in git("blame", "-s", "-l", "HEAD", "--", path).splitlines()]
        for m in ELEMENT.finditer(text):
            name = (m.group(1), m.group(2))
            # Only whitespace can precede the tag in a match, never a newline.
            commit = commits[text.count("\n", 0, m.start())]
            if commit not in then:
                then[commit] = _english(at_commit(commit, ENGLISH_FILE))
            if name in now and name in then[commit] and now[name] != then[commit][name]:
                found.append(f"{LOCALE_FILE.match(path).group(2)}/{name[1]}")
    return found


def _english(files: dict) -> dict:
    """-> {(kind, key): its words, reduced by plain()}"""
    out = {}
    for text in files.values():
        for node in ET.fromstring(text):
            if node.tag == "string":
                out[(node.tag, node.get("name"))] = plain("".join(node.itertext()), xml=True)
            elif node.tag == "plurals":
                out[(node.tag, node.get("name"))] = {
                    item.get("quantity"): plain("".join(item.itertext()), xml=True) for item in node}
    return out


def plain(text: str, xml: bool) -> str:
    """The letters of a string, for asking whether two are the same words: as
    aapt2 prints it, or as an XML file escapes it. Quotes, backslashes and
    whitespace go, being what the two write differently."""
    def unescape(m):
        if len(m.group(1)) == 5:
            return chr(int(m.group(1)[1:], 16))
        return "" if m.group(1) in "nt" else m.group(1)
    if xml:
        text = re.sub(r"\\(u[0-9a-fA-F]{4}|.)", unescape, text, flags=re.S)
    return re.sub(r"[\s\"\\]+", "", text)


def esc(value: str, backslashes: bool = False) -> str:
    """[value] as a resource file writes it. [backslashes] when the English
    holds one of its own; otherwise one is Play's copy of an escape."""
    if backslashes:
        value = value.replace("\\", r"\\")
    else:
        value = re.sub(r"\\(?=['\"])", "", value)
    out = (value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("'", r"\'").replace('"', r"\"")
                .replace("\n", r"\n").replace("\t", r"\t"))
    if out[:1] in ("@", "?"):
        out = "\\" + out
    if out != out.strip():
        out = f'"{out}"'
    return out


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__,
                                 formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("apk", type=Path, nargs="?", help="Signed universal APK from Play Console")
    ap.add_argument("--protect", action="store_true",
                    help="Only move hand edits into the hand files; needs no APK")
    ap.add_argument("--dry-run", action="store_true", help="Report only, write nothing")
    ap.add_argument("--locale", action="append", default=[],
                    help="Only this locale qualifier (repeatable), e.g. de, pt-rBR")
    args = ap.parse_args()

    if not args.protect and (args.apk is None or not args.apk.exists()):
        sys.exit(f"No APK at {args.apk}" if args.apk else "Give the APK, or --protect")

    if not args.dry_run:
        refuse_uncommitted()
    owner, untranslatable = repo_keys()
    edits = hand_edits(owner)
    if edits:
        print(f"Translations a person changed since the last pull, kept in {HAND_FILE}:")
    moved = protect(edits, owner, args.dry_run)
    print(f"{moved} hand edits {'found' if args.dry_run else 'moved'}")
    if args.protect:
        return 0

    print(f"Reading {args.apk} …")
    table = parse_dump(dump(args.apk))
    by_hand = hand_keys(edits, owner)
    english = _english({str(p): p.read_text(encoding="utf-8") for module in MODULES
                        for p in (REPO / module / "src/main/res/values").glob("strings*.xml")})
    unformatted = {node.get("name") for module in MODULES
                   for p in (REPO / module / "src/main/res/values").glob("strings*.xml")
                   for node in ET.parse(p).getroot() if node.get("formatted") == "false"}
    english_then = _english(at_commit(last_pull(), ENGLISH_FILE))
    listed = read_outdated()
    outdated: dict = {}
    pulled = {}
    for path, text in at_commit(last_pull(), LOCALE_FILE).items():
        for name, raw in elements(text).items():
            pulled[(LOCALE_FILE.match(path).group(2), name)] = raw
    print(f"  {len(table)} resources in APK, {len(owner)} translatable keys in repo, "
          f"{len(untranslatable)} marked translatable=false")

    # (module, locale) -> {(kind, key): element}, what strings.xml holds now,
    # under the module that declares the English, or not at all without one
    present: dict = {}
    for module in MODULES:
        for path in sorted((REPO / module / "src/main/res").glob(f"values-*/{PLAY_FILE}")):
            locale = path.parent.name[len("values-"):]
            present.setdefault((module, locale), {})
            for name, raw in elements(path.read_text(encoding="utf-8")).items():
                home = owner.get(name)
                if home and name not in by_hand.get((home, locale), ()):
                    present.setdefault((home, locale), {})[name] = raw

    # module -> locale -> [(kind, key, value, default)]
    buckets: dict = defaultdict(lambda: defaultdict(list))
    dropped: list[str] = []
    warnings: list[str] = []
    skipped_untranslatable = 0
    kept_by_hand = 0
    other_english: list[str] = []
    withdrawn = 0
    garbled: list[str] = []

    for (kind, key), locales in table.items():
        if (kind, key) in untranslatable:
            if any(loc for loc in locales if loc):
                skipped_untranslatable += 1
            continue
        module = owner.get((kind, key))
        if module is None:
            continue  # library string, or a key this build no longer declares
        default = locales.get("")
        mark = fingerprint(locales)
        if default is not None and not _same_english(default, english.get((kind, key))):
            other_english.append(key)
            if any(locales):
                outdated[key] = mark  # so is the next pull's, if Play says the same then
            continue  # it translates other words; the repo keeps what it has
        was = english_then.get((kind, key))
        had = {locale: pulled.get((locale, (kind, key))) for locale in locales if locale}
        if listed.get(key) == mark or (
                was is not None and was != english.get((kind, key)) and any(had.values())
                and all(old is None or same(old, _written(kind, key, locales[locale], default, unformatted))
                        for locale, old in had.items())):
            outdated[key] = mark
            for locale in had:
                held = present.get((module, locale), {})
                if same(held.get((kind, key)),
                        _written(kind, key, locales[locale], default, unformatted)):
                    del held[(kind, key)]
            continue
        for locale, value in locales.items():
            if not locale:
                continue
            if args.locale and locale not in args.locale:
                continue
            if (kind, key) in by_hand.get((module, locale), ()):
                kept_by_hand += 1
                continue  # a person's translation; see HAND_FILE
            value, decoded = _decode_entities(default, value)
            if decoded:
                warnings.append(f"{locale}/{key}: wrote its HTML entities as characters")
            value, escaped = _escape_percent(default, value)
            if escaped:
                warnings.append(f"{locale}/{key}: wrote a bare % as %%, as the default does")
            bad = list(_forbidden(value))
            if bad:
                # A plurals missing one of its quantities throws at runtime,
                # so one broken item takes the whole plurals back to English.
                for detail in bad:
                    dropped.append(f"{locale}/{key}{detail}")
                continue
            unsafe = False
            if default is not None:
                for severity, detail in _compare(default, value):
                    if severity == "error":
                        unsafe = True
                        dropped.append(f"{locale}/{key}{detail}")
                    else:
                        warnings.append(f"{locale}/{key}{detail}")
            if unsafe:
                continue  # fall back to English rather than crash
            flat = " ".join(value.values()) if isinstance(value, dict) else value
            if DASHES.search(flat):
                warnings.append(f"{locale}/{key}: en/em dash, house style forbids it")
            old = pulled.get((locale, (kind, key)))
            if old is not None and (kind, key) not in present.get((module, locale), ()) \
                    and same(old, _element(kind, key, value, default)):
                withdrawn += 1
                continue  # a person took this very translation out
            buckets[module][locale].append((kind, key, value, default))

    for module in buckets:
        for locale, rows in buckets[module].items():
            fillers = _fillers((key, _flat(default), _flat(value)) for _, key, value, default in rows)
            kept_rows = []
            for row in rows:
                _, key, value, default = row
                why = nonsense(locale, _flat(default), _flat(value)) or fillers.get(key)
                if why:
                    garbled.append(f"{locale}/{key}: {why}")
                else:
                    kept_rows.append(row)
            buckets[module][locale] = kept_rows

    if skipped_untranslatable:
        print(f"  skipped {skipped_untranslatable} keys marked translatable=false")
    if kept_by_hand:
        print(f"  left {kept_by_hand} translations to the {HAND_FILE} files")
    if withdrawn:
        print(f"  left out {withdrawn} translations a person had deleted")

    total = kept = 0
    written: list[Path] = []
    places = {(m, l) for m in buckets for l in buckets[m]} | set(present)
    for module, locale in sorted(places):
        if args.locale and locale not in args.locale:
            continue
        # What Play did not send stays, as long as its English is still here.
        rows = dict(present.get((module, locale), {}))
        fresh = {(kind, key): _element(kind, key, value, default, unformatted)
                 for kind, key, value, default in buckets.get(module, {}).get(locale, ())}
        kept += len(set(rows) - set(fresh))
        rows.update(fresh)
        out = REPO / module / "src/main/res" / f"values-{locale}" / PLAY_FILE
        if not rows and not out.exists():
            continue
        total += len(rows)
        print(f"  {out.relative_to(REPO)}  ({len(rows)})")
        if args.dry_run:
            continue
        out.parent.mkdir(parents=True, exist_ok=True)
        out.write_text(_render(rows), encoding="utf-8")
        written.append(out)
    if not args.dry_run:
        (REPO / MARKER).write_text(MARKER_TEXT.format(apk=args.apk.name), encoding="utf-8")
        (REPO / OUTDATED).write_text(
            OUTDATED_TEXT + "".join(f"{k} {v}\n" for k, v in sorted(outdated.items())), encoding="utf-8")

    print(f"\n{total} translated resources across "
          f"{len({l for _, l in places})} locales, {kept} of them kept from before"
          f"{' (dry run, nothing written)' if args.dry_run else ''}")

    def report(label, items, cap):
        if not items:
            return
        print(f"\n{len(items)} {label}:")
        for line in items[:cap]:
            print(f"  {line}")
        if len(items) > cap:
            print(f"  … and {len(items) - cap} more")

    report("warnings (kept; the translation is safe but lost an argument)",
           warnings, 15)
    report("DROPPED (would crash; these fall back to English)", dropped, 25)

    report("translations that are not words of the language; they fall back to "
           "English, or keep what the repo had", garbled, 25)
    report("strings Play translated from older English; give one a new name to "
           "have it translated again", sorted(set(outdated) - set(other_english)), 15)
    report("strings whose English in the APK is not the repo's; what the repo "
           "had for them is kept", sorted(other_english), 15)
    if not args.locale:
        report("hand translations whose English has changed since; read them again",
               outdated_by_hand(), 40)

    leaks = _scan_written(written)
    if leaks:
        print(f"\nFAILED: {len(leaks)} character(s) XML 1.0 forbids reached "
              "the written files; aapt will reject them:", file=sys.stderr)
        for line in leaks:
            print(f"  {line}", file=sys.stderr)
        return 1
    return 0


# What each language is written in, by the first word of its letters' Unicode
# names. A language not here is written in Latin.
SCRIPTS = {
    "ar": "ARABIC", "bg": "CYRILLIC", "bn": "BENGALI", "el": "GREEK", "fa": "ARABIC",
    "gu": "GUJARATI", "hi": "DEVANAGARI", "iw": "HEBREW", "ja": "CJK HIRAGANA KATAKANA",
    "kn": "KANNADA", "ko": "HANGUL CJK", "ml": "MALAYALAM", "mr": "DEVANAGARI",
    "pa": "GURMUKHI", "ru": "CYRILLIC", "ta": "TAMIL", "te": "TELUGU", "th": "THAI",
    "ug": "ARABIC", "uk": "CYRILLIC", "ur": "ARABIC", "zh": "CJK",
}
ALL_SCRIPTS = frozenset(" ".join(SCRIPTS.values()).split()) | {
    "LATIN", "ARMENIAN", "GEORGIAN", "MONGOLIAN", "ETHIOPIC", "KHMER", "LAO", "MYANMAR",
    "SINHALA", "ORIYA", "TIBETAN", "CHEROKEE", "CANADIAN", "SYRIAC", "THAANA"}


def _letters(text: str) -> dict:
    """-> {script: how many letters of it}, format arguments left out."""
    found: dict = defaultdict(int)
    for c in re.sub(r"%(?:\d+\$)?[a-zA-Z]", "", text):
        script = unicodedata.name(c, "").split(" ")[0] if c.isalpha() else ""
        if script in ALL_SCRIPTS:
            found[script] += 1
    return dict(found)


def nonsense(locale: str, english: str, value: str) -> str | None:
    """Why [value] cannot be a translation into [locale], or None.

    Gemini now and then answers with filler: "555" for a Telugu sentence,
    Mongolian letters in Korean, Armenian ones in Hebrew. Only what no reader
    of the language could take for words is named here; a bad translation in the
    right letters is for a person to correct.
    """
    own = SCRIPTS.get(locale.split("-")[0], "LATIN").split()
    source, got = _letters(english), _letters(value)
    # A lone Greek letter may be a symbol, Chinese characters are examples in
    # some strings, and a sentence that is fine but for one word is kept.
    stray = sorted(s for s in got if s not in own and s not in source and s not in ("LATIN", "CJK"))
    count = sum(got[s] for s in stray)
    if count > 1 and count * 10 > sum(got.values()):
        return f"holds {' and '.join(stray)} letters"
    if sum(source.values()) < 12 or any(s in got for s in [*own, "CJK"]):
        return None
    if not got:
        # "%1$d / %2$d" says all that "%1$d of %2$d" does.
        rest = re.sub(r"%(?:\d+\$)?[a-zA-Z]", "", value)
        if rest != value and all(unicodedata.category(c)[0] in "PZS" for c in rest):
            return None
        return "holds no letters"
    if own != ["LATIN"]:
        words = set(re.findall(r"\w+", english.lower()))
        if not words & set(re.findall(r"\w+", value.lower())):
            return "holds no word of the language, nor one of the English"
    return None


def _fillers(rows) -> dict:
    """-> {name: reason} for [(name, English, value)] of one language: a short
    text standing in for several much longer ones that say different things."""
    uses: dict = defaultdict(dict)
    for name, english, value in rows:
        source, got = sum(_letters(english).values()), sum(_letters(value).values())
        # Below this a short word for a short label could be meant: "Alerts" and
        # "Notifications" may well be one word, all the more in Chinese.
        if source >= 12 and got * 6 <= source and not {"CJK", "HANGUL"} & set(_letters(value)):
            uses[value.strip()][name] = english
    return {name: f"the same {value!r} stands for {len(set(names.values()))} different strings"
            for value, names in uses.items() if len(set(names.values())) > 1 for name in names}


def _forbidden(value):
    """Yield a detail line per string or plural item holding a character
    XML 1.0 forbids."""
    items = sorted(value.items()) if isinstance(value, dict) else [(None, value)]
    for quantity, text in items:
        found = sorted({f"U+{ord(c):04X}" for c in FORBIDDEN.findall(text)})
        if found:
            where = f" [{quantity}]" if quantity else ""
            yield f"{where} holds {', '.join(found)}, which XML 1.0 forbids"


def _scan_written(paths):
    """Re-read every strings.xml this run wrote and list any forbidden
    character still in it, so a gap in the per-value guard fails loudly
    here instead of at the next build's mergeResources."""
    leaks = []
    for path in paths:
        text = path.read_text(encoding="utf-8")
        # Not splitlines(): it also breaks on U+000B, U+000C and U+001C..1E,
        # which are exactly what this looks for.
        for m in FORBIDDEN.finditer(text):
            lineno = text.count("\n", 0, m.start()) + 1
            col = m.start() - text.rfind("\n", 0, m.start())
            leaks.append(f"{path.relative_to(REPO)}:{lineno}:{col} "
                         f"U+{ord(m.group()):04X}")
    return leaks


# What makes Android run a string through String.format, and the codes this
# project writes (StringFormatSafetyTest in :app holds the same two).
FORMAT_ARGUMENT = re.compile(r"%(\d+\$)?[-#+0,(]*\d*[sd]")
VALID_CODE = re.compile(r"%(?:\d+\$)?[-#+0,(]*\d*(?:\.\d+)?[sdfxXc]|%%")


def _escape_percent(default, value):
    """Return (value, changed): a literal "%" in a formatted string as "%%".

    The English writes "56%% of the time" because the string also takes an
    argument, and String.format reads every "%" as a code. Gemini copies the
    number and drops the escape ("56% of"), which throws when the string is
    drawn: 0.6.3's pull did it in seven languages of one string. Only where the
    English is formatted; a plain string keeps its single "%".
    """
    if default is None:
        return value, False
    if isinstance(value, dict):
        out, changed = {}, False
        for quantity, text in value.items():
            base = default.get(quantity, default.get("other", "")) if isinstance(default, dict) else default
            out[quantity], c = _escape_percent(base, text)
            changed |= c
        return out, changed
    base = " ".join(default.values()) if isinstance(default, dict) else default
    if not FORMAT_ARGUMENT.search(base):
        return value, False
    parts, last = [], 0
    for code in VALID_CODE.finditer(value):
        parts.append(value[last:code.start()].replace("%", "%%"))
        parts.append(code.group())
        last = code.end()
    parts.append(value[last:].replace("%", "%%"))
    fixed = "".join(parts)
    return fixed, fixed != value


# "&eacute;", "&#233;", "&#xe9;", and Gemini's own "&e9;" and "&#247b;".
ENTITY = re.compile(r"&(#[xX]?)?([0-9a-zA-Z]{2,8});")


def _entity(m) -> str:
    """The character an HTML entity stands for, or the entity if it is none."""
    sign, name = m.group(1), m.group(2)
    if sign is None:
        known = html.entities.html5.get(name + ";")
        if known is not None:
            return known
        # A character code that lost its "#x". Two letters of hex, no more: a
        # longer word is a word.
        return chr(int(name, 16)) if re.fullmatch(r"[a-f][0-9a-f]", name) else m.group()
    try:
        # "&#247b;" says decimal and writes hex.
        base = 10 if sign == "#" and name.isdigit() else 16
        return chr(int(name, base))
    except (ValueError, OverflowError):
        return m.group()


def _decode_entities(default, value):
    """Return (value, changed): HTML entities as the characters they stand for.

    Gemini writes some translations for a web page, "Schaltfl&auml;che", and
    Android draws that as it stands. An entity the English has too is there on
    purpose ("&lt;b&gt;" in a line about HTML) and stays.
    """
    if isinstance(value, dict):
        out, changed = {}, False
        for quantity, text in value.items():
            base = default.get(quantity, default.get("other", "")) if isinstance(default, dict) else default
            out[quantity], c = _decode_entities(base, text)
            changed |= c
        return out, changed
    base = " ".join(default.values()) if isinstance(default, dict) else default or ""
    fixed = ENTITY.sub(lambda m: m.group() if m.group() in base else _entity(m), value)
    return fixed, fixed != value


def _compare(default, value):
    """Yield (severity, detail) for placeholder drift.

    "error" means the translation would throw at runtime, so it is dropped and
    the string falls back to English. A missing translation is always better
    than a crash. "warn" means the translation is safe but lost something.

    Plural quantities are compared like for like, since English "one"
    legitimately differs from English "other" ("Every day" vs "Every %d days"),
    and quantities English lacks fall back to its "other".
    """
    if isinstance(default, dict) != isinstance(value, dict):
        yield "error", ": one is a plurals, the other a string"
        return
    if isinstance(default, dict):
        for quantity, text in sorted(value.items()):
            base = default.get(quantity, default.get("other", ""))
            yield from _placeholders(base, text, quantity)
        return
    yield from _placeholders(default, value, None)


def _placeholders(base, text, quantity):
    """Compare one translated string against its English source.

    Three things crash: a conversion the default never supplies, the same
    position with a different conversion (%1$d against a String argument
    throws IllegalFormatConversionException), and a malformed conversion.
    """
    where = f" [{quantity}]" if quantity else ""
    # "%%" is an escaped percent sign, not a conversion. Drop those first so
    # that a literal "50%% done" is not misread as a malformed "% d".
    base, text = base.replace("%%", ""), text.replace("%%", "")

    # A "%" followed by a space is not a conversion. Several English strings
    # carry one on purpose ("This setting is 100% by default") and are read
    # with stringResource(id), never String.format, so they never throw. Only
    # flag it where the English has none, which means Gemini broke a real
    # conversion rather than copied a literal percent sign.
    if MALFORMED.search(text) and not MALFORMED.search(base):
        bad = MALFORMED.findall(text) or ["%  ?"]
        yield "error", f"{where} malformed conversion {bad!r}, a space after %"
        return

    def index(spec):
        out = {}
        for position, conversion in PLACEHOLDER.findall(spec):
            out.setdefault(position or "_", set()).add(conversion)
        return out

    want, got = index(base), index(text)

    extra = sorted(set(got) - set(want))
    if extra:
        yield "error", (f"{where} uses argument(s) {extra} the default never "
                        f"supplies (has {sorted(want)})")
        return

    for position in sorted(set(got) & set(want)):
        if got[position] != want[position]:
            yield "error", (f"{where} argument {position} is "
                            f"{sorted(got[position])}, default is "
                            f"{sorted(want[position])}")
            return

    missing = sorted(set(want) - set(got))
    if missing:
        yield "warn", f"{where} drops argument(s) {missing} of {sorted(want)}"


def _flat(value) -> str:
    return " ".join(value.values()) if isinstance(value, dict) else value or ""


def _same_english(default, words) -> bool:
    if words is None or isinstance(default, dict) != isinstance(words, dict):
        return False
    if isinstance(default, dict):
        return {q: plain(t, xml=False) for q, t in default.items()} == words
    return plain(default, xml=False) == words


def _element(kind, key, value, default, unformatted=frozenset()) -> str:
    source = " ".join(default.values()) if isinstance(default, dict) else default or ""
    slash = "\\" in source
    if kind == "string":
        plain_percent = UNFORMATTED if key in unformatted else ""
        return f'    <string name="{key}"{plain_percent}>{esc(value, slash)}</string>\n'
    lines = [f'    <plurals name="{key}">']
    for quantity in ("zero", "one", "two", "few", "many", "other"):
        if quantity in value:
            lines.append(f'        <item quantity="{quantity}">{esc(value[quantity], slash)}</item>')
    return "\n".join(lines + ["    </plurals>"]) + "\n"


def _written(kind, key, value, default, unformatted) -> str:
    """[value] as a pull writes it, for comparing with what one wrote."""
    value, _ = _decode_entities(default, value)
    value, _ = _escape_percent(default, value)
    return _element(kind, key, value, default, unformatted)


HAND_HEADER = """<?xml version="1.0" encoding="utf-8"?>
<!-- Translations a person wrote or checked. tools/i18n/pull-play-translations.py
     never writes these keys into strings.xml beside this file, so a Play pull
     keeps them. A key here must not also be in that strings.xml: a resource
     declared twice fails the build. -->
<resources>
</resources>
"""

PLAY_HEADER = f"""<?xml version="1.0" encoding="utf-8"?>
<!-- Machine translated by Google Play, pulled with
     tools/i18n/pull-play-translations.py. To correct a string, change it here
     or put it in {HAND_FILE} beside this file instead: the next pull keeps
     either, and moves a change made here to that file. -->
<resources>
"""

MARKER_TEXT = """Which Play build the translations in values-*/strings.xml were last pulled from.
tools/i18n/pull-play-translations.py rewrites this file on every pull, and reads
the translations in the commit that last changed it as what Play sent. Anything
different since is a person's, and is kept. Do not edit it by hand.

{apk}
"""


OUTDATED_TEXT = """Strings whose English changed after Google Play translated them. Play never
translates a string again, so what it has for these is of the older words, and a
pull leaves it out. tools/i18n/pull-play-translations.py rewrites this file. The
second word of a line stands for Play's translations: when they change, the
string comes back by itself.

"""


def _render(rows: dict) -> str:
    body = "".join(raw.rstrip() + "\n" for _, raw in sorted(rows.items(), key=lambda r: r[0][1]))
    return _declare(PLAY_HEADER + body + "</resources>\n")


if __name__ == "__main__":
    sys.exit(main())
