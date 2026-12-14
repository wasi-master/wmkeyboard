#!/usr/bin/env python3
"""Turns Tegaki's training strokes into samples for train.cpp.

    prepare.py handwriting-zh_CN.xml graphics.txt OUT_DIR

The XML is the one in Tegaki's own release archive: one drawing of each
character, from the Tomoe dictionary. graphics.txt is makemeahanzi's, read
only for the order the strokes of a character are written in.

One drawing a character is all Tegaki had, and where that drawing starts a
part with a stroke nobody starts it with (Tomoe's Simplified Chinese writes
the woman radical horizontal first), everyone who writes it the usual way
gets another character. So each drawing goes in as it is, and again with the
same strokes in the standard order where the two differ, and each of those
with a few shaky copies of itself.

Writes train.tsv, and test.tsv: every character as makemeahanzi draws it, in
shapes the training never saw.
"""
import json
import math
import random
import sys
import xml.etree.ElementTree as ET

SHAKY_COPIES = 3
SHAKE = 30
# How far apart two drawings' strokes may lie, on average, and still be
# taken for the same strokes in another order.
SAME_STROKES = 520


def fit(strokes):
    """Centred in zinnia's box as ZinniaInk.fit does it: 820 of 1000 units."""
    xs = [p[0] for s in strokes for p in s]
    ys = [p[1] for s in strokes for p in s]
    left, right, top, bottom = min(xs), max(xs), min(ys), max(ys)
    k = 820 / max(right - left, bottom - top, 1)

    def clip(v):
        return min(1000, max(0, round(v)))

    return [
        [(clip((x - (left + right) / 2) * k + 500), clip((y - (top + bottom) / 2) * k + 490)) for x, y in s]
        for s in strokes
    ]


def dense(stroke, step=40):
    """Points along the stroke as a finger leaves them, not only its corners."""
    out = []
    for a, b in zip(stroke, stroke[1:]):
        n = max(1, int(math.dist(a, b) / step))
        out += [(a[0] + (b[0] - a[0]) * i / n, a[1] + (b[1] - a[1]) * i / n) for i in range(n)]
    return out + [stroke[-1]]


def shake(strokes):
    """The same character from a less careful hand."""
    out = []
    ax, ay, slant = random.uniform(0.85, 1.1), random.uniform(0.85, 1.1), random.uniform(-0.12, 0.12)
    for s in strokes:
        dx, dy, k = random.gauss(0, SHAKE), random.gauss(0, SHAKE), random.uniform(0.88, 1.12)
        cx, cy = sum(p[0] for p in s) / len(s), sum(p[1] for p in s) / len(s)
        out.append([
            (
                (cx + (x - cx) * k + dx + random.gauss(0, SHAKE / 4)) * ax + slant * y,
                (cy + (y - cy) * k + dy + random.gauss(0, SHAKE / 4)) * ay,
            )
            for x, y in s
        ])
    return out


def standard_order(drawn, standard):
    """The order to write [drawn] in so it goes as [standard] does, or None."""
    if len(drawn) != len(standard):
        return None
    a, b, n = fit(drawn), fit(standard), len(drawn)

    def mid(s):
        return s[len(s) // 2] if len(s) > 2 else ((s[0][0] + s[-1][0]) / 2, (s[0][1] + s[-1][1]) / 2)

    cost = [
        [
            min(math.dist(a[i][0], b[j][0]) + math.dist(a[i][-1], b[j][-1]) + math.dist(mid(a[i]), mid(b[j])), 2000)
            for j in range(n)
        ]
        for i in range(n)
    ]
    order = list(range(n))
    better = True
    while better:
        better = False
        for x in range(n):
            for y in range(x + 1, n):
                kept = cost[order[x]][x] + cost[order[y]][y]
                if kept > cost[order[y]][x] + cost[order[x]][y] + 1e-6:
                    order[x], order[y] = order[y], order[x]
                    better = True
        for x in range(n):
            for y in range(n):
                for z in range(n):
                    if len({x, y, z}) < 3:
                        continue
                    kept = cost[order[x]][x] + cost[order[y]][y] + cost[order[z]][z]
                    if kept > cost[order[y]][x] + cost[order[z]][y] + cost[order[x]][z] + 1e-6:
                        order[x], order[y], order[z] = order[y], order[z], order[x]
                        better = True
    return order if sum(cost[order[j]][j] for j in range(n)) / n < SAME_STROKES else None


def line(char, strokes):
    ink = fit([dense(s) for s in strokes])
    return char + "\t" + ";".join(" ".join(f"{x},{y}" for x, y in s) for s in ink)


def main():
    xml, graphics, out = sys.argv[1:4]
    random.seed(7)
    standard = {}
    with open(graphics, encoding="utf-8") as f:
        for row in f:
            entry = json.loads(row)
            # Its y runs upwards, from 900.
            standard[entry["character"]] = [[(x, 900 - y) for x, y in s] for s in entry["medians"]]
    samples, tests, chars, other_order = [], [], set(), 0
    for node in ET.parse(xml).getroot().iter("character"):
        char = node.findtext("utf8")
        drawn = [[(int(p.get("x")), int(p.get("y"))) for p in s.iter("point")] for s in node.iter("stroke")]
        drawn = [s for s in drawn if s]
        if not char or not drawn:
            continue
        ways = [drawn]
        if char in standard:
            order = standard_order(drawn, standard[char])
            if order and order != sorted(order):
                ways.append([drawn[i] for i in order])
                other_order += 1
            if char not in chars:
                tests.append(line(char, standard[char]))
        chars.add(char)
        for strokes in ways:
            samples.append(line(char, strokes))
            samples += [line(char, shake(strokes)) for _ in range(SHAKY_COPIES)]
    with open(f"{out}/train.tsv", "w", encoding="utf-8") as f:
        f.write("\n".join(samples) + "\n")
    with open(f"{out}/test.tsv", "w", encoding="utf-8") as f:
        f.write("\n".join(tests) + "\n")
    print(f"{len(chars)} characters, {other_order} also in the standard order, "
          f"{len(samples)} samples, {len(tests)} tests")


if __name__ == "__main__":
    main()
