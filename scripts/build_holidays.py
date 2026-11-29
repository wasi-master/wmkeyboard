#!/usr/bin/env python3
"""Builds app/src/main/assets/holidays/holidays.tsv, the Calendar tool's holidays (#1589).

The dates and names come from the `holidays` Python package (MIT):
https://github.com/vacanza/holidays

    python3 -m venv /tmp/h && /tmp/h/bin/pip install holidays==0.109
    /tmp/h/bin/python -I scripts/build_holidays.py

Run it with a newer release now and then: that is what brings in changed laws,
dates that were announced since, and later years. Move LAST_YEAR on with it,
and the release named in strings_about.xml (about_bundled_holidays_used).

The file, one line each, tab-separated:

    Y   first year   last year
    C   country code   language of its own names ("" when they are English)
    flags   English name   own name ("" when there is none)   dates

A holiday line belongs to the C line above it. `flags` is `p` for a public
holiday or `o` for one that is religious or optional, and then `m` for a date
worked out from a religious or lunar calendar, which can be a day off where it
is kept. `dates` is `=MMDD` when it is the same every year, else one entry a
year, separated by commas: empty for none, and `+` between several.
"""

import datetime
import re
import sys
from collections import Counter, defaultdict
from pathlib import Path

import holidays

FIRST_YEAR = 2025
LAST_YEAR = 2035

# Wider than what ships, so a date that moves is seen to move.
SEEN = range(2015, 2041)

OUT = Path(__file__).resolve().parent.parent / "app/src/main/assets/holidays/holidays.tsv"

# Religious days a country keeps beside its public ones, plus the ones it lets
# people choose from. Left out: bank, school, government, army and half days,
# working days moved to a weekend, and days nobody is off for.
OTHER = [
    "optional", "optional_women", "catholic", "protestant", "orthodox", "christian", "armenian", "islamic",
    "hebrew", "hindu", "sabian", "yazidi",
]

ESTIMATED = re.compile(r"\s*\((?:estimated|[^()]*estimated)\)")

# The day a working day was swapped for, written the American way round.
SWAPPED = re.compile(r"\s*\(substituted from [^()]*\)")

# A note at the end of a name in any script.
NOTE = re.compile(r"\s*[(（][^()（）]*[)）]\s*$")

# Days off that depend on the rest of the year rather than on a calendar.
IRREGULAR = re.compile(
    r"substitut|election|bridge|temporary|additional|special \(non|squeeze|"
    r"^(?:public|national) holiday$|census|inauguration|alternative holiday|^day off$", re.I,
)


def days(cls, categories, language, years):
    """{date: [names]} for a country, or {} where it has no such category or language."""
    kinds = tuple(c for c in categories if c in cls.supported_categories)
    if not kinds:
        return {}
    kwargs = {"years": years, "categories": kinds, "expand": False}
    if language in cls.supported_languages:
        kwargs["language"] = language
    table = cls(**kwargs)
    return {d: table.get_list(d) for d in table}


def moves(dates):
    """Whether a holiday on these dates follows another calendar.

    A fixed day, "the third Monday of", an equinox and a day moved to the
    nearest Monday all stay within a fortnight of the year. Easter wanders
    over five weeks, a lunar month over four, and the Islamic year round all
    of them. One moved for a single year, as Britain's May Day was in 2020, is
    still where it was, and one seen in fewer than five years says nothing.
    """
    first = {}
    for d in sorted(dates):
        first.setdefault(d.year, d)
    if len(first) < 5:
        return False
    # Days of a leap year, so each date is the same number every year.
    number = [datetime.date(2000, d.month, d.day).timetuple().tm_yday for d in first.values()]
    held = max(sum((n - start) % 366 < 15 for n in number) for start in number)
    return held < len(number) * 0.85


def drifts(dates):
    """moves(), and still does: a date that only changed once, years ago, is fixed now."""
    shipped = {d for d in dates if d.year >= FIRST_YEAR}
    return moves(dates) and (len({d.year for d in shipped}) < 5 or moves(shipped))


def base_name(name):
    """A day off in place of another moves with it."""
    return re.sub(r"\s*\((?:observed|in lieu|substitute|additional|joint holiday)[^()]*\)", "", name, flags=re.I).strip()


def country(code):
    cls = getattr(holidays, code)
    own = cls.default_language or ""
    english = "en_US" if "en_US" in cls.supported_languages else own
    if not (english or "en").startswith("en"):
        print(f"{code}: no English names, left out", file=sys.stderr)
        return None
    own_names = own if own and not own.startswith("en") else ""

    lines = []
    taken = set()
    for kind, categories in (("p", ["public"]), ("o", OTHER)):
        named = days(cls, categories, english, SEEN)
        local = days(cls, categories, own_names, SEEN) if own_names else {}
        dates = defaultdict(set)
        estimated = set()
        native = defaultdict(Counter)
        for day, names in named.items():
            twins = local.get(day, [])
            for name in names:
                clean = SWAPPED.sub("", ESTIMATED.sub("", name)).strip()
                if not clean or (day, clean) in taken:
                    continue
                taken.add((day, clean))
                if ESTIMATED.search(name):
                    estimated.add(clean)
                dates[clean].add(day)
                # Each language sorts a day's holidays its own way, so only a
                # day with one tells which name is which.
                if len(twins) == len(names) == 1:
                    native[clean][NOTE.sub("", twins[0]) if clean != name else twins[0]] += 1
        moving = {n for n, ds in dates.items() if n in estimated or not IRREGULAR.search(n) and drifts(ds)}
        for name in sorted(dates):
            shipped = sorted(d for d in dates[name] if FIRST_YEAR <= d.year <= LAST_YEAR)
            if not shipped:
                continue
            base = base_name(name)
            moved = (base if base in dates else name) in moving
            years = [
                "+".join(f"{d.month:02d}{d.day:02d}" for d in shipped if d.year == year)
                for year in range(FIRST_YEAR, LAST_YEAR + 1)
            ]
            when = "=" + years[0] if years[0] and len(set(years)) == 1 and len(years[0]) == 4 else ",".join(years).rstrip(",")
            mine = native[name].most_common(1)[0][0] if native[name] else ""
            if mine == name:
                mine = ""
            assert not any(c in t for t in (name, mine) for c in "\t\n"), name
            lines.append(f"{kind}{'m' if moved else ''}\t{name}\t{mine}\t{when}")
    if not lines:
        print(f"{code}: no holidays, left out", file=sys.stderr)
        return None
    return [f"C\t{code}\t{own_names.split('_')[0]}"] + lines


def main():
    out = [f"Y\t{FIRST_YEAR}\t{LAST_YEAR}"]
    count = 0
    for code in sorted(holidays.list_supported_countries(include_aliases=False)):
        block = country(code)
        if block:
            count += 1
            out += block
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text("\n".join(out) + "\n", encoding="utf-8")
    print(f"{count} countries, {len(out)} lines, {OUT.stat().st_size:,} bytes, holidays {holidays.__version__}")


if __name__ == "__main__":
    main()
