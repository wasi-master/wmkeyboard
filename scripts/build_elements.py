"""Builds the calculator's periodic table (#1574) from PubChem and Wikidata.

    python3 -I scripts/build_elements.py <folder for the downloads> \\
        core/tools/src/main/java/com/wasimaster/wmkeyboard/core/tools/ElementList.kt

What comes from where:

- Standard atomic weights: Wikidata (CC0), which has every digit of IUPAC's
  values where PubChem's table rounds them. Each has to agree with PubChem's.
  An element with no standard weight gets a mass number in its place, where
  both sources have the same one, and nothing where they do not.
- Symbols, categories, electron configurations, electronegativities, melting
  and boiling points and densities: PubChem's periodic table. Melting and
  boiling points are checked against the Los Alamos and Jefferson Lab values
  PubChem quotes and against Wikidata, and left out where no other source is
  within 10% of them. Electron configurations are checked against Wikidata's
  and left out where they differ, the ones PubChem calls predicted aside.

A value a source does not have stays empty. The names and descriptions are our
own, in core/tools/src/main/res/values/strings_elements.xml.

PubChem is a service of the US National Library of Medicine. Nothing here is
taken from the parts of its element pages under other terms (IUPAC's text on
isotopes). Files that are already in the folder are not downloaded again.
"""
import collections
import csv
import json
import os
import re
import sys
import time
import urllib.parse
import urllib.request
from decimal import Decimal

FOLDER, OUT = sys.argv[1:3]

PUBCHEM = "https://pubchem.ncbi.nlm.nih.gov/rest/pug"
TABLE = PUBCHEM + "/periodictable/CSV"
RECORD = PUBCHEM + "_view/data/element/%d/JSON"
WIKIDATA = "https://query.wikidata.org/sparql?query="
VALUES = """SELECT ?z ?prop ?amount ?unit ?rank WHERE {
  ?item wdt:P1086 ?z ; wdt:P31 wd:Q11344 .
  VALUES (?prop ?p ?psv) {
    (wd:P2067 p:P2067 psv:P2067) (wd:P2101 p:P2101 psv:P2101) (wd:P2102 p:P2102 psv:P2102)
  }
  ?item ?p ?st . ?st ?psv ?v ; wikibase:rank ?rank .
  ?v wikibase:quantityAmount ?amount ; wikibase:quantityUnit ?unit .
} ORDER BY ?z"""
SHELLS = "SELECT ?z ?conf WHERE { ?item wdt:P1086 ?z ; wdt:P31 wd:Q11344 ; wdt:P8000 ?conf } ORDER BY ?z"

# IUPAC gives no standard atomic weight for these: they have no stable isotope
# or natural mixture to take one from.
NO_WEIGHT = {43, 61, *range(84, 90), *range(93, 119)}
CLOSE = 0.1
NOBLE = {"He": 2, "Ne": 10, "Ar": 18, "Kr": 36, "Xe": 54, "Rn": 86}
CATEGORIES = {
    "Nonmetal": "NONMETAL", "Noble gas": "NOBLE_GAS", "Alkali metal": "ALKALI_METAL",
    "Alkaline earth metal": "ALKALINE_EARTH_METAL", "Metalloid": "METALLOID", "Halogen": "HALOGEN",
    "Post-transition metal": "POST_TRANSITION_METAL", "Transition metal": "TRANSITION_METAL",
    "Lanthanide": "LANTHANIDE", "Actinide": "ACTINIDE",
}


def fetch(name, url, accept="*/*"):
    path = os.path.join(FOLDER, name)
    if not os.path.exists(path):
        request = urllib.request.Request(url, headers={"User-Agent": "element-table-script/1.0", "Accept": accept})
        with urllib.request.urlopen(request, timeout=60) as reply:
            data = reply.read()
        with open(path, "wb") as file:
            file.write(data)
        time.sleep(0.5)  # PubChem asks for no more than five requests a second.
    with open(path, encoding="utf-8") as file:
        return file.read()


def kelvin(amount, unit):
    """amount in kelvin, for Wikidata's three temperature units."""
    unit = unit.rsplit("/", 1)[-1]
    if unit == "Q11579":
        return amount
    if unit == "Q25267":
        return amount + 273.15
    if unit == "Q42289":
        return (amount - 32) / 1.8 + 273.15
    return None


def record_temperatures(z):
    """The melting and boiling points on PubChem's page for element z, in kelvin."""
    found = collections.defaultdict(list)

    def walk(node):
        for section in node.get("Section", []):
            heading = section["TOCHeading"]
            if heading in ("Melting Point", "Boiling Point"):
                for info in section.get("Information", []):
                    text = "".join(part["String"] for part in info["Value"].get("StringWithMarkup", []))
                    text = text.replace("−", "-").replace(",", "")
                    in_kelvin = re.search(r"([\d.]+) ?K", text)
                    in_celsius = re.search(r"(-?[\d.]+) ?° ?C", text)
                    if in_kelvin:
                        found[heading].append(float(in_kelvin.group(1)))
                    elif in_celsius:
                        found[heading].append(float(in_celsius.group(1)) + 273.15)
            walk(section)

    walk(json.loads(fetch("element-%d.json" % z, RECORD % z))["Record"])
    return found


def shells(text):
    """`[He]2s2 2p1` as its core, its shells in order, and whether it is a prediction."""
    superscripts = str.maketrans("⁰¹²³⁴⁵⁶⁷⁸⁹", "0123456789")
    text = text.translate(superscripts)
    predicted = "(" in text
    core = re.match(r"\s*\[(\w+)]", text)
    parts = re.findall(r"(\d)([spdf])(\d+)", text.split("(")[0])
    parts.sort(key=lambda part: (part[0], "spdf".index(part[1])))
    return core.group(1) if core else "", parts, predicted


def electrons(core, parts):
    return NOBLE.get(core, 0) + sum(int(count) for _, _, count in parts)


def number(text):
    return float(text) if text else None


def main():
    table = {int(row["AtomicNumber"]): row for row in csv.DictReader(fetch("table.csv", TABLE).splitlines())}
    assert sorted(table) == list(range(1, 119)), "the table has all 118 elements"
    weights = collections.defaultdict(dict)
    temperatures = collections.defaultdict(list)
    rows = fetch("values.csv", WIKIDATA + urllib.parse.quote(VALUES), "text/csv")
    for row in csv.DictReader(rows.splitlines()):
        z, prop = int(float(row["z"])), row["prop"].rsplit("/", 1)[-1]
        rank = row["rank"].rsplit("#", 1)[-1]
        if rank == "DeprecatedRank":
            continue
        if prop == "P2067":
            weights[z].setdefault(rank, set()).add(row["amount"])
        else:
            value = kelvin(float(row["amount"]), row["unit"])
            if value:
                temperatures[z, prop].append(value)
    configurations = collections.defaultdict(list)
    for row in csv.DictReader(fetch("shells.csv", WIKIDATA + urllib.parse.quote(SHELLS), "text/csv").splitlines()):
        configurations[int(float(row["z"]))].append(shells(row["conf"])[:2])

    out = []
    for z, row in table.items():
        symbol = row["Symbol"]
        fields = []

        ranked = weights[z].get("PreferredRank") or weights[z]["NormalRank"]
        assert len(ranked) == 1, (symbol, ranked)
        weight, other = ranked.pop(), row["AtomicWeight"]
        if z in NO_WEIGHT:
            mass = round(float(weight))
            if mass == round(float(other)):
                fields.append("massNumber = %d" % mass)
            else:
                print(symbol, "mass number left out:", weight, other)
        else:
            # The same number, to the digits that both have.
            digits = min(max(0, -Decimal(text).as_tuple().exponent) for text in (weight, other))
            assert abs(float(weight) - float(other)) <= 1.01 * 10 ** -digits, (symbol, weight, other)
            fields.append('weight = "%s"' % weight)

        core, parts, predicted = shells(row["ElectronConfiguration"])
        assert electrons(core, parts) == z, (symbol, parts)
        if not predicted and (core, parts) not in configurations[z]:
            print(symbol, "configuration left out:", core, parts, configurations[z])
        else:
            text = " ".join("%s%s%s" % part for part in parts)
            fields.append('configuration = "%s"' % ("[%s] %s" % (core, text) if core else text))
            if predicted:
                fields.append("predicted = true")

        if row["Electronegativity"]:
            fields.append('electronegativity = "%s"' % row["Electronegativity"])

        quoted = record_temperatures(z)
        for name, column, heading, prop in (
            ("melting", "MeltingPoint", "Melting Point", "P2101"),
            ("boiling", "BoilingPoint", "Boiling Point", "P2102"),
        ):
            value = row[column]
            if not value:
                continue
            kelvins = float(value)
            # The page repeats the table's own value, which is no second opinion.
            others = [v for v in quoted[heading] if abs(v - kelvins) > 0.02] + temperatures[z, prop]
            same = [v for v in quoted[heading] if abs(v - kelvins) <= 0.02]
            agrees = len(same) > 1 or any(abs(v - kelvins) <= kelvins * CLOSE for v in others)
            if others and not agrees:
                print(symbol, name, "left out:", value, others)
            else:
                fields.append('%s = "%s"' % (name, value))

        if row["Density"]:
            fields.append('density = "%s"' % row["Density"])
        if row["StandardState"] == "Gas":
            fields.append("gas = true")

        names = "R.string.core_tools_element_%s, R.string.core_tools_element_%s_about" % (symbol.lower(), symbol.lower())
        out.append('    Element(\n        %d, "%s", %s,\n        Category.%s, %s,\n    ),\n' % (
            z, symbol, names, CATEGORIES[row["GroupBlock"]], ", ".join(fields),
        ))

    text = '''package com.wasimaster.wmkeyboard.core.tools

import com.wasimaster.wmkeyboard.core.tools.PeriodicTable.Category
import com.wasimaster.wmkeyboard.core.tools.PeriodicTable.Element
import com.wasimaster.wmkeyboard.tools.R

/**
 * The elements, by atomic number. Generated by `scripts/build_elements.py`
 * from PubChem and Wikidata, which says what comes from where and what is
 * left out; change that and not this.
 */
internal val ELEMENT_LIST: List<Element> = listOf(
''' + "".join(out) + ")\n"
    with open(OUT, "w", encoding="utf-8") as file:
        file.write(text)
    print("%d elements written" % len(out))


main()
