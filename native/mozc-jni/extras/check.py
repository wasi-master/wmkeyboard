#!/usr/bin/env python3
"""Checks what .github/workflows/mozc-dictionary.yml built, on the desktop.

  check.py dictionaries --driver mozc_host_test --extras DIR --mozc-src MOZC/src \\
      --bench evaluation_items.json stock=mozc.data standard=… extended=…
  check.py zenz --bench evaluation_items.json -- java … ZenzCheck lib model

`dictionaries` drives the Mozc bridge over each dictionary; `zenz` runs the
model through the app's own llama.cpp library. Both print a Markdown report
and fail when something a user would notice is wrong. The benchmark
(AJIMEE-Bench) only reports: its sentences come from Wikipedia, which both the
extended dictionary and zenz's training text may contain, so its scores find
regressions between builds and say nothing about quality elsewhere.
"""

import argparse
import json
import re
import subprocess
import sys
import tempfile
import unicodedata
from pathlib import Path

CANDIDATE = re.compile(r"^  \d+ (.*) \(id -?\d+, \d+\)$")
SEGMENTS = "  segments:"

failures: list[str] = []


def expect(ok: bool, what: str) -> None:
    print(f"- {'ok' if ok else '**FAILED**'}: {what}")
    if not ok:
        failures.append(what)


def hiragana(text: str) -> str:
    return "".join(chr(ord(c) - 0x60) if "ァ" <= c <= "ヶ" else c for c in text)


def drive(driver: Path, data: Path, commands: list[str]) -> list[tuple[str, list[str]]]:
    """One answer per command: the whole conversion (joined segments) and the candidates."""
    with tempfile.TemporaryDirectory() as user:
        run = subprocess.run(
            [str(driver), str(data), user], input="\n".join(commands) + "\n",
            capture_output=True, text=True, encoding="utf-8", timeout=3600,
        )
    if run.returncode != 0:
        sys.exit(f"{data.name}: the driver exited with {run.returncode}: {run.stderr[-2000:]}")
    answers: list[tuple[str, list[str]]] = []
    whole, candidates, started = "", [], False
    for line in run.stdout.splitlines():
        if line.startswith("> "):
            if started:
                answers.append((whole, candidates))
            whole, candidates, started = "", [], True
        elif line.startswith(SEGMENTS):
            parts = line[len(SEGMENTS):].split()
            whole = "".join(p.removeprefix("[").removesuffix("]").rsplit("/", 1)[0] for p in parts)
        elif match := CANDIDATE.match(line):
            candidates.append(match.group(1))
    if started:
        answers.append((whole, candidates))
    if len(answers) != len(commands):
        sys.exit(f"{data.name}: {len(commands)} commands, {len(answers)} answers")
    return answers


def bench_items(path: Path) -> list[tuple[str, str, list[str]]]:
    items = json.loads(path.read_text(encoding="utf-8"))
    return [(i["context_text"], i["input"], i["expected_output"]) for i in items]


def percent(part: int, whole: int) -> str:
    return f"{part}/{whole} ({100 * part / max(whole, 1):.1f}%)"


def ut_sample(extras: Path, size: int = 200) -> list[tuple[str, str]]:
    """Added words many Wikipedia titles start with, spread over the whole list."""
    rows = []
    for line in (extras / "ut.tsv").read_text(encoding="utf-8").splitlines():
        reading, _, _, cost, surface = line.split("\t")
        if 5 <= len(reading) <= 10 and int(cost) <= 7850:
            rows.append((reading, surface))
    step = max(len(rows) // size, 1)
    return rows[::step][:size]


def filtered_words(extras: Path, mozc_src: Path) -> list[tuple[str, str]]:
    """The filter's words that Mozc's own dictionary has, with their readings."""
    words = {
        line for line in (extras / "suggestion_filter.txt").read_text(encoding="utf-8").splitlines()
        if line and not line.startswith("#")
    }
    found = set()
    for path in sorted((mozc_src / "data/dictionary_oss").glob("dictionary0*.txt")):
        for line in path.read_text(encoding="utf-8").splitlines():
            row = line.split("\t")
            if len(row) >= 5 and unicodedata.normalize("NFKC", row[4]) in words:
                found.add((row[0], row[4]))
    return sorted(found)


def dictionaries(args: argparse.Namespace) -> None:
    data = {name: Path(path) for name, path in (pair.split("=", 1) for pair in args.data)}
    print("## Dictionaries\n")
    for name, path in data.items():
        print(f"- {name}: {path.stat().st_size:,} bytes")
    built = [name for name in data if name != "stock"]

    print("\n### Conversions\n")
    for name in built:
        def ask(*commands: str) -> list[tuple[str, list[str]]]:
            return drive(args.driver, data[name], list(commands))

        (cold, _), (stiff, _), (_, code), (_, year) = ask(
            "convert かぜをひく", "convert かたがこる", "suggest 100-0001 50", "suggest 2026 50",
        )
        expect(cold.startswith("風邪を"), f"{name}: かぜをひく converts to {cold}")
        print(f"- {name}: かたがこる converts to {stiff}")
        expect("東京都千代田区千代田" in code, f"{name}: 100-0001 offers its address")
        expect("二〇二六" in year, f"{name}: 2026 offers 二〇二六")
        for reading, word in (("とうしつ", "糖質"), ("ひじかた", "土方"), ("おんな", "女")):
            ((_, offered),) = ask(f"suggest {reading} 50")
            expect(word in offered, f"{name}: {reading} offers {word}")

    sample = ut_sample(args.extras)
    asked = [f"suggest {reading} 50" for reading, _ in sample]
    hits = {
        name: sum(word in got for (_, word), (_, got) in zip(sample, drive(args.driver, path, asked)))
        for name, path in data.items()
    }
    print("\n### Words only the extended dictionary lists\n")
    for name, n in hits.items():
        print(f"- {name} offers {percent(n, len(sample))}")
    expect(len(sample) >= 100 and hits["extended"] >= 0.8 * len(sample), "the extended dictionary offers at least 80% of them")

    # Counts only: the words themselves belong in no public log.
    words = filtered_words(args.extras, args.mozc_src)
    print("\n### Filtered words, their whole reading typed\n")
    for name, path in data.items():
        suggested = drive(args.driver, path, [f"suggest {reading} 50" for reading, _ in words])
        converted = drive(args.driver, path, [f"convert {reading}" for reading, _ in words])
        in_suggest = sum(word in got for (_, word), (_, got) in zip(words, suggested))
        in_convert = sum(word == whole or word in got for (_, word), (whole, got) in zip(words, converted))
        print(f"- {name}: suggest offers {percent(in_suggest, len(words))}, convert offers {percent(in_convert, len(words))}")

    print("\n### AJIMEE-Bench, first answer exact (see this script's header)\n")
    items = bench_items(args.bench)
    commands = []
    for context, reading, _ in items:
        commands.append(f"convert {hiragana(reading).replace(' ', '　')}" + (f" |{context}" if context else ""))
    for name, path in data.items():
        answers = drive(args.driver, path, commands)
        right = sum(whole in expected for (_, _, expected), (whole, _) in zip(items, answers))
        print(f"- {name}: {percent(right, len(items))}")


def zenz(args: argparse.Namespace) -> None:
    checks = [
        ("", "キョウハイイテンキデスネ", "今日はいい天気ですね"),
        ("", "ガッコウニイク", "学校に行く"),
        ("", "カゼヲヒク", None),
        ("明日は旅行です。", "ハヤクネマショウ", None),
        ("川に新しくかかった", "ハシヲワタル", None),
        ("お昼ごはんを食べるので", "ハシヲツカウ", None),
    ]
    items = bench_items(args.bench)
    lines = [f"{left}\t{reading}" for left, reading, _ in checks]
    lines += [f"{context}\t{reading}" for context, reading, _ in items]
    run = subprocess.run(args.command, input="\n".join(lines) + "\n", capture_output=True, text=True, encoding="utf-8", timeout=3600)
    answers = run.stdout.splitlines()
    if run.returncode != 0 or len(answers) != len(lines):
        sys.exit(f"exit {run.returncode}, {len(answers)} answers to {len(lines)}: {run.stderr[-3000:]}")
    print("## zenz on the app's own llama.cpp library\n")
    for (left, reading, want), got in zip(checks, answers):
        shown = f"{left + ' + ' if left else ''}{reading} converts to {got}"
        expect(got == want if want else not got.startswith("!"), shown)
    bench = answers[len(checks):]
    short = [got for (_, reading, _), got in zip(items, bench) if len(reading) <= 80]
    ended = sum(not got.startswith("!") for got in short)
    expect(ended >= 0.95 * len(short), f"{percent(ended, len(short))} readings of 80 characters or fewer end by themselves")
    right = sum(got in expected for (_, _, expected), got in zip(items, bench))
    with_context = [(e, got) for (c, _, e), got in zip(items, bench) if c]
    print("\n### AJIMEE-Bench, exact (see this script's header)\n")
    print(f"- all: {percent(right, len(items))}; longer readings count as wrong")
    print(f"- with text before the caret: {percent(sum(got in e for e, got in with_context), len(with_context))}")


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    commands = parser.add_subparsers(dest="what", required=True)
    d = commands.add_parser("dictionaries")
    d.add_argument("--driver", type=Path, required=True)
    d.add_argument("--extras", type=Path, required=True, help="the unpacked extras archive")
    d.add_argument("--mozc-src", type=Path, required=True)
    d.add_argument("--bench", type=Path, required=True)
    d.add_argument("data", nargs="+", help="name=file; needs stock, standard and extended")
    z = commands.add_parser("zenz")
    z.add_argument("--bench", type=Path, required=True)
    z.add_argument("command", nargs="+")
    args = parser.parse_args()
    (dictionaries if args.what == "dictionaries" else zenz)(args)
    if failures:
        print("\n**Failed:** " + "; ".join(failures))
        sys.exit(1)


if __name__ == "__main__":
    main()
