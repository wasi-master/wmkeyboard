#!/usr/bin/env python3
"""Turns rendered screens into the help pictures a setting's "?" dialog shows.

    ./gradlew :app:testEnDebugUnitTest -Pwmkb.docShots=true --tests "*HelpShots*" \
        -Pwmkb.helpShots.only='<regex>'
    python3 tools/helpvisuals/build.py [keys or regexes...] [--out DIR] [--sheet DIR]
    python3 tools/helpvisuals/build.py --take <key> <recording> [--dark <recording>]
        [--look dark] [--span START END] [--top PX] [--bottom PX]
    python3 tools/helpvisuals/build.py --stills <key> <kind> <label>=<picture>... \
        [--look dark] [--crop keyboard|diff] [--top PX] [--bottom PX]

HelpShots (app/src/docShots) leaves whole screens under app/build/helpshots/,
one directory per setting and look, with a small JSON beside each saying where
the keyboard is and how the picture wants to be cut. This script:

1. cuts each frame: the keyboard, or the part of the keyboard that differs
   between the off and on frames, or the line of text in the field set right
   over that part, or the whole screen;
2. scales it to at most 720 px wide and writes a lossy WebP (a still), or an
   animated WebP (a clip), named by the SHA-256 of its own bytes;
3. drops a comparison whose frames came out identical, and says so: the
   setting has nothing to show in that state, and gets no picture;
4. writes the files to <out>/help/files/, one pack per look to
   <out>/help/packs/, and the index the app ships to
   app/src/main/assets/help/visuals.tsv.

<out> is the checkout of the data repository the app downloads from
(../wmkeyboard-data beside this one, unless --out says otherwise). Nothing is
committed or pushed there: that stays a deliberate step.

The index is rebuilt from tools/helpvisuals/built.json, which remembers every
visual built so far. So a run that renders ten new settings adds ten, and the
other pictures stay as they are without their screens having to be rendered
again. `--forget <key>` takes a visual out.

`--take` files a recording made on a phone as a clip, for what the JVM cannot
draw: any video ffmpeg reads, cut and scaled the same way. `--stills` files
screenshots or frames pulled out of such a recording as a still, a comparison
or a gallery; a label is a string resource's name, or words behind `=` ("=4 dp"),
and `-` for none. `--top` and `--bottom` take the status bar, the app above the
keyboard and the gesture bar off a phone's screen, in the source's own pixels;
`--look dark` files what was recorded in the dark look, which the app then
shows to light-look readers too until a light one is filed. A visual filed
from a phone is marked so in built.json, and a later build of the JVM's
renders leaves it alone; `--forget` it to go back to a render.
"""
import argparse
import hashlib
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import zipfile

from PIL import Image, ImageChops

HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.dirname(os.path.dirname(HERE))
RENDERS = os.path.join(REPO, "app", "build", "helpshots")
INDEX = os.path.join(REPO, "app", "src", "main", "assets", "help", "visuals.tsv")
BUILT = os.path.join(HERE, "built.json")
DEFAULT_OUT = os.path.join(os.path.dirname(REPO), "wmkeyboard-data")

THEMES = ("light", "dark")
DP = 2.75  # the render device: 440 dpi
SCREEN_WIDTH = 1080
MAX_WIDTH = 720
STILL_QUALITY = 82
CLIP_QUALITY = 68
CLIP_WIDTH = 540
# A clip rests on its last frame this long before it loops.
CLIP_REST_MS = 1400
# Pixels that differ by less than this are the same pixel: dithering, not a change.
DIFF_THRESHOLD = 18
# A difference smaller than this many pixels is a cursor, not a setting.
MIN_DIFF_AREA = 900
# In the field one typed mark is the whole difference, a closing bracket say,
# so the floor there is only what a cursor's bar covers.
MIN_TEXT_AREA = 120
# The cursor is a bar this wide at most; a typed letter also moves the cursor, so it differs by more.
CARET_WIDTH = 8
DIFF_MARGIN = 36
# A cut narrower than this share of the screen keeps its own width; anything
# wider is the whole width: most of a row reads better as the row.
FULL_WIDTH_ABOVE = 0.42
MIN_CUT = (300, 150)
# A cut's top and bottom move out to the nearest row of one flat colour, the
# gap between two rows of keys, looked for this far, so no key is cut through.
SNAP_REACH = 190
SNAP_KEEP = 8
# Pixels of one row that differ by less than this are one colour.
FLAT = 10
# A keyboard cut keeps this much of the flat band above its first drawn row.
TOP_KEEP = 20


def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for block in iter(lambda: f.read(1 << 20), b""):
            h.update(block)
    return h.hexdigest()


def run(*cmd):
    done = subprocess.run(cmd, capture_output=True, text=True)
    if done.returncode != 0:
        sys.exit(f"{' '.join(cmd[:3])}… failed:\n{done.stderr[-2000:]}")


def frames_of(key, theme):
    """The frame JSONs of one visual in one look, in order; [] when it was not rendered."""
    directory = os.path.join(RENDERS, key, theme)
    if not os.path.isdir(directory):
        return []
    metas = []
    for name in sorted(os.listdir(directory), key=lambda n: (len(n), n)):
        if re.fullmatch(r"\d+\.json", name):
            with open(os.path.join(directory, name)) as f:
                meta = json.load(f)
            meta["dir"] = directory
            meta["index"] = int(name.split(".")[0])
            metas.append(meta)
    if metas and len(metas) != metas[0]["frames"]:
        return []  # a frame failed: an incomplete visual is not built
    return metas


def render(path):
    """One rendered screen. A popup's window can be a hair wider than the screen, and the capture is as wide as the widest."""
    image = Image.open(path).convert("RGB")
    # A landscape render is as wide as it should be.
    if SCREEN_WIDTH < image.width < SCREEN_WIDTH + 40:
        image = image.crop((0, 0, SCREEN_WIDTH, image.height))
    return image


def keyboard_top(metas):
    """Where the tallest keyboard among the frames starts, with the room asked for above it."""
    return max(0, min(m["keyboardTop"] - round(m.get("above", 0) * DP) for m in metas))


def caret(box):
    """Whether a difference is only the field's cursor, caught lit in one frame and not in the other."""
    return box[2] - box[0] <= CARET_WIDTH and box[3] - box[1] >= 4 * CARET_WIDTH


def diff_box(images, region, least=MIN_DIFF_AREA):
    """What differs between the frames inside [region], as one box; None when less than [least] pixels do."""
    box = None
    first = images[0].crop(region)
    for other in images[1:]:
        diff = ImageChops.difference(first, other.crop(region)).convert("L").point(lambda v: 255 if v > DIFF_THRESHOLD else 0)
        found = diff.getbbox()
        if found is None or caret(found):
            continue
        box = found if box is None else (min(box[0], found[0]), min(box[1], found[1]), max(box[2], found[2]), max(box[3], found[3]))
    if box is None or (box[2] - box[0]) * (box[3] - box[1]) < least:
        return None
    return (box[0] + region[0], box[1] + region[1], box[2] + region[0], box[3] + region[1])


def flat_row(images, y, x0, x1):
    """Whether row [y] is one colour from [x0] to [x1] in every frame."""
    for image in images:
        for low, high in image.crop((x0, y, x1, y + 1)).getextrema():
            if high - low > FLAT:
                return False
    return True


def snapped(box, images, floor, ceiling):
    """[box] with its top and bottom moved out to the nearest flat rows, within [floor] and [ceiling]."""
    x0, y0, x1, y1 = box
    width = images[0].width
    for y in range(y0, max(floor, y0 - SNAP_REACH) - 1, -1):
        if flat_row(images, y, 0, width):
            y0 = max(floor, y - SNAP_KEEP)
            break
    for y in range(y1, min(ceiling, y1 + SNAP_REACH)):
        if flat_row(images, y, 0, width):
            y1 = min(ceiling, y + SNAP_KEEP)
            break
    return (x0, y0, x1, y1)


def flat_column(images, x, y0, y1):
    """Whether column [x] is one colour from [y0] to [y1] in every frame."""
    for image in images:
        for low, high in image.crop((x, y0, x + 1, y1)).getextrema():
            if high - low > FLAT:
                return False
    return True


def widened(box, images):
    """
    [box] with a side margin, no narrower than a picture can be read at, and
    full width past half a screen. A narrower cut's sides move out to the
    nearest column of one flat colour, the gap between two keys, and to the
    edge of the screen when there is none in reach, so no key is cut through.
    """
    w, h = images[0].size
    x0, y0, x1, y1 = box
    x0, x1 = x0 - DIFF_MARGIN, x1 + DIFF_MARGIN
    if x1 - x0 < MIN_CUT[0]:
        grow = (MIN_CUT[0] - (x1 - x0)) // 2
        x0, x1 = x0 - grow, x1 + grow
    if y1 - y0 < MIN_CUT[1]:
        grow = (MIN_CUT[1] - (y1 - y0)) // 2
        y0, y1 = y0 - grow, y1 + grow
    x0, y0, x1, y1 = max(0, x0), max(0, y0), min(w, x1), min(h, y1)
    if x1 - x0 > w * FULL_WIDTH_ABOVE:
        return (0, y0, w, y1)
    left = next((x for x in range(x0, max(0, x0 - SNAP_REACH) - 1, -1) if flat_column(images, x, y0, y1)), None)
    right = next((x for x in range(x1 - 1, min(w, x1 + SNAP_REACH)) if flat_column(images, x, y0, y1)), None)
    x0 = 0 if left is None else max(0, left - SNAP_KEEP)
    x1 = w if right is None else min(w, right + 1 + SNAP_KEEP)
    if x1 - x0 > w * FULL_WIDTH_ABOVE:
        return (0, y0, w, y1)
    return (x0, y0, x1, y1)


def screen_cut(images):
    """The whole screen below the band at its top that is empty in every frame."""
    w, h = images[0].size
    y = 0
    while y < h - 1 and flat_row(images, y, 0, w):
        y += 1
    return (0, max(0, y - TOP_KEEP), w, h)


def keyboard_cut(metas, images):
    """The keyboard from its first drawn row down: the flat band over it is left out."""
    w, h = images[0].size
    top = keyboard_top(metas)
    y = top
    while y < h - 1 and flat_row(images, y, 0, w):
        y += 1
    return (0, max(top, y - TOP_KEEP), w, h)


def cuts(metas, images):
    """
    The boxes every frame of a visual is cut to, stacked top to bottom into one
    picture, so its frames line up. One box as a rule; two for a change that
    lands in the text, the line in the field set right over the keyboard's part.
    None when the frames show no difference.
    """
    crop = metas[0]["crop"]
    w, h = images[0].size
    # Whatever the cut, frames with nothing between them are not a picture of a setting.
    if len(images) > 1 and diff_box(images, (0, 0, w, h), MIN_TEXT_AREA) is None:
        return None
    if crop == "screen":
        return [screen_cut(images)]
    if crop == "rows":
        rows = [m["rows"] for m in metas if m.get("rows")]
        if not rows:
            return [screen_cut(images)]
        return [(0, max(0, round(min(r[1] for r in rows)) - DIFF_MARGIN), w, min(h, round(max(r[3] for r in rows)) + DIFF_MARGIN))]
    if crop == "keyboard" or len(images) < 2:
        return [keyboard_cut(metas, images)]
    top = keyboard_top(metas)
    keys = diff_box(images, (0, top, w, h))
    text = diff_box(images, (0, 0, w, top), MIN_TEXT_AREA) if top > 0 else None
    # A chat's field sits right on the keys, inside the room left over them for the bubbles.
    if crop == "text" and keys is None and text is None:
        keys = diff_box(images, (0, top, w, h), MIN_TEXT_AREA)
    if keys is not None:
        keys = widened(snapped(keys, images, top, h), images)
    if crop == "text" or keys is None:
        if text is None:
            return None if keys is None else [keys]
        field = snapped(text, images, 0, top)
        field = (0, max(0, field[1] - DIFF_MARGIN), w, min(top, field[3] + DIFF_MARGIN))
        # The words changed and the keys did not: the strip the words came from still says where they were typed.
        if keys is not None:
            below = (0, keys[1], w, keys[3])
        else:
            first = keyboard_cut(metas, images)[1]
            below = snapped((0, first, w, min(h, first + MIN_CUT[1])), images, first, h)
        return [field, below]
    return [keys]


def cut(image, boxes):
    """[image] cut to [boxes], one above the other."""
    if len(boxes) == 1:
        return image.crop(boxes[0])
    parts = [image.crop(box) for box in boxes]
    out = Image.new("RGB", (max(p.width for p in parts), sum(p.height for p in parts)))
    y = 0
    for part in parts:
        out.paste(part, (0, y))
        y += part.height
    return out


def scaled(image, limit):
    if image.width <= limit:
        return image
    return image.resize((limit, round(image.height * limit / image.width)), Image.LANCZOS)


def encode_still(image, work):
    png = os.path.join(work, "still.png")
    webp = os.path.join(work, "still.webp")
    image.save(png)
    run("cwebp", "-quiet", "-q", str(STILL_QUALITY), "-m", "6", "-sharp_yuv", png, "-o", webp)
    return webp


def encode_clip(images, durations, work):
    """An animated WebP. Runs of identical frames become one frame held longer."""
    kept = []
    for image, ms in zip(images, durations):
        if kept and ImageChops.difference(kept[-1][0], image).getbbox() is None:
            kept[-1][1] += ms
        else:
            kept.append([image, ms])
    kept[-1][1] += CLIP_REST_MS
    args = ["img2webp", "-loop", "0", "-lossy", "-q", str(CLIP_QUALITY), "-m", "6", "-kmin", "9", "-kmax", "40"]
    for n, (image, ms) in enumerate(kept):
        png = os.path.join(work, f"clip{n:04d}.png")
        image.save(png)
        args += ["-d", str(max(20, ms)), png]
    webp = os.path.join(work, "clip.webp")
    run(*args, "-o", webp)
    return webp


def store(webp, out):
    digest = sha256(webp)
    target = os.path.join(out, "help", "files", digest[:2], f"{digest}.webp")
    os.makedirs(os.path.dirname(target), exist_ok=True)
    if not os.path.exists(target):
        shutil.copyfile(webp, target)
    return {"sha": digest, "bytes": os.path.getsize(target)}


def shared_cuts(taken):
    """
    The boxes both looks of a still visual are cut to, or a reason there are none. The
    index holds one size for the two, and each look finds the change in its own
    colours, so one can end up with a word where the other has the whole strip.
    """
    found = []
    for theme, metas in taken.items():
        if metas[0]["kind"] == "clip":
            return None, None
        images = [render(os.path.join(m["dir"], f"{m['index']}.png")) for m in metas]
        boxes = cuts(metas, images)
        if boxes is None:
            return None, f"the {theme} frames are identical: nothing to show"
        found.append(boxes)
    if not found:
        return None, None
    most = max(len(boxes) for boxes in found)
    found = [boxes for boxes in found if len(boxes) == most]
    return [
        (min(b[0] for b in same), min(b[1] for b in same), max(b[2] for b in same), max(b[3] for b in same))
        for same in zip(*found)
    ], None


def build_visual(key, out, work):
    """One visual in both looks; None with a reason when it cannot be built."""
    looks = {}
    shape = None
    taken = {theme: metas for theme in THEMES if (metas := frames_of(key, theme))}
    common, why = shared_cuts(taken)
    if why:
        return None, why
    for theme, metas in taken.items():
        kind = metas[0]["kind"]
        if kind == "clip":
            meta = metas[0]
            names = sorted(n for n in os.listdir(meta["dir"]) if re.fullmatch(rf"{meta['index']}\.\d+\.png", n))
            if not names or len(names) != len(meta["durations"]):
                return None, "the clip's frames and durations do not match"
            images = [render(os.path.join(meta["dir"], n)) for n in names]
            boxes = [keyboard_cut([meta], images)] if meta["crop"] != "screen" else [(0, 0) + images[0].size]
            images = [scaled(cut(i, boxes), CLIP_WIDTH) for i in images]
            files = [store(encode_clip(images, meta["durations"], work), out)]
            size = [images[0].size]
        else:
            images = [render(os.path.join(m["dir"], f"{m['index']}.png")) for m in metas]
            images = [scaled(cut(i, common), MAX_WIDTH) for i in images]
            files = [store(encode_still(i, work), out) for i in images]
            size = [i.size for i in images]
        looks[theme] = files
        this = (kind, [m["label"] for m in metas], size)
        # Both looks are one layout: the same cut, so the dialog needs one size.
        if shape is None:
            shape = this
        elif shape[0] != this[0] or shape[1] != this[1]:
            return None, "light and dark disagree about the frames"
    if not looks:
        return None, "not rendered"
    kind, labels, sizes = shape
    frames = []
    for n, label in enumerate(labels):
        frames.append({
            "label": label,
            "width": sizes[n][0],
            "height": sizes[n][1],
            **{theme: looks[theme][n] for theme in looks},
        })
    return {"kind": kind, "frames": frames}, None


def take(key, light, dark, out, work, span=None, top=0, bottom=0):
    """A phone recording as a clip: frames out of the video, then the same encoder."""
    looks = {}
    size = None
    for theme, video in (("light", light), ("dark", dark)):
        if not video:
            continue
        frames_dir = os.path.join(work, theme)
        os.makedirs(frames_dir)
        window = ["-ss", str(span[0]), "-to", str(span[1])] if span else []
        crop = f"crop=iw:ih-{top + bottom}:0:{top}," if top or bottom else ""
        run("ffmpeg", "-loglevel", "error", *window, "-i", video, "-vf", f"{crop}fps=12,scale={CLIP_WIDTH}:-2", os.path.join(frames_dir, "%04d.png"))
        names = sorted(os.listdir(frames_dir))
        if not names:
            sys.exit(f"{video}: no frames")
        images = [Image.open(os.path.join(frames_dir, n)).convert("RGB") for n in names]
        looks[theme] = [store(encode_clip(images, [83] * len(images), work), out)]
        size = images[0].size
    return {
        "kind": "clip",
        "source": "phone",
        "frames": [{"label": None, "width": size[0], "height": size[1], **{t: looks[t][0] for t in looks}}],
    }


def stills(key, kind, pairs, theme, crop, top, bottom, out, work):
    """
    Screenshots, or frames pulled out of a phone recording, as a still, a
    comparison or a gallery: cut the way a rendered visual of [crop] is, with
    the keyboard taken to start [top] pixels down and [bottom] pixels of the
    screen's foot left out.
    """
    labels, images = [], []
    for pair in pairs:
        # The last "=" splits, so a literal label keeps its own: "=4 dp=a.png".
        label, _, path = pair.rpartition("=")
        if not path:
            sys.exit(f"{pair}: give <label>=<picture>, with - for no label")
        image = Image.open(path).convert("RGB")
        images.append(image.crop((0, 0, image.width, image.height - bottom)))
        labels.append(None if label == "-" else label)
    if len({i.size for i in images}) != 1:
        sys.exit("the pictures are not all one size")
    metas = [{"crop": crop, "keyboardTop": top, "above": 0} for _ in images]
    boxes = cuts(metas, images)
    if boxes is None:
        sys.exit("the pictures are identical: nothing to show")
    images = [scaled(cut(i, boxes), MAX_WIDTH) for i in images]
    files = [store(encode_still(i, work), out) for i in images]
    return {
        "kind": kind,
        "source": "phone",
        "frames": [
            {"label": label, "width": image.width, "height": image.height, theme: file}
            for label, image, file in zip(labels, images, files)
        ],
    }


def released_packs():
    """The names of the packs the index of any released version asks for."""
    names = set()
    git = ["git", "-C", REPO]
    tags = subprocess.run([*git, "tag", "--list", "v*"], capture_output=True, text=True, check=True).stdout.split()
    if not tags:
        # Without them every pack looks unused, and the ones the released apps download would go.
        sys.exit("this checkout has no version tags: git fetch --tags, so the packs of released versions are kept")
    for tag in tags:
        index = subprocess.run([*git, "show", f"{tag}:app/src/main/assets/help/visuals.tsv"], capture_output=True, text=True)
        for line in index.stdout.splitlines():
            cells = line.split("\t")
            if cells[0] == "pack":
                names.add(f"wmkb-help-{cells[1]}-{cells[2][:12]}.zip")
    return names


def write_pack(theme, built, out):
    """Every picture of one look in a zip whose bytes depend only on the pictures."""
    names = sorted({f[theme]["sha"] for v in built.values() for f in v["frames"] if theme in f})
    if not names:
        return None
    packs = os.path.join(out, "help", "packs")
    os.makedirs(packs, exist_ok=True)
    staged = os.path.join(packs, f".{theme}.zip")
    with zipfile.ZipFile(staged, "w", zipfile.ZIP_STORED) as archive:
        for name in names:
            source = os.path.join(out, "help", "files", name[:2], f"{name}.webp")
            if not os.path.exists(source):
                sys.exit(f"{source} is in built.json but not on disk; render and build that visual again, or --forget it")
            info = zipfile.ZipInfo(f"{name}.webp", date_time=(1980, 1, 1, 0, 0, 0))
            info.external_attr = 0o644 << 16
            with open(source, "rb") as f:
                archive.writestr(info, f.read())
    digest = sha256(staged)
    final = os.path.join(packs, f"wmkb-help-{theme}-{digest[:12]}.zip")
    os.replace(staged, final)
    # One pack per look, and the ones a released app downloads: its index names
    # them, so without the file its "Get all" fails.
    keep = released_packs()
    for name in os.listdir(packs):
        if name.startswith(f"wmkb-help-{theme}-") and os.path.join(packs, name) != final and name not in keep:
            os.remove(os.path.join(packs, name))
    return {"sha": digest, "bytes": os.path.getsize(final)}


def write_index(built, packs):
    lines = ["# Written by tools/helpvisuals/build.py. Do not edit.", "wmhelp\t1"]
    for theme in THEMES:
        if packs.get(theme):
            lines.append(f"pack\t{theme}\t{packs[theme]['sha']}\t{packs[theme]['bytes']}")
    for key in sorted(built):
        visual = built[key]
        lines.append(f"visual\t{key}\t{visual['kind']}")
        for frame in visual["frames"]:
            cells = ["frame", frame["label"] or "-", str(frame["width"]), str(frame["height"])]
            for theme in THEMES:
                file = frame.get(theme)
                cells += [file["sha"], str(file["bytes"])] if file else ["-", "0"]
            lines.append("\t".join(cells))
    os.makedirs(os.path.dirname(INDEX), exist_ok=True)
    with open(INDEX, "w") as f:
        f.write("\n".join(lines) + "\n")


def contact_sheet(built, out, sheet):
    """Every picture of every visual on one page per visual, for a person to look over."""
    os.makedirs(sheet, exist_ok=True)
    for key, visual in built.items():
        tiles = []
        for theme in THEMES:
            for frame in visual["frames"]:
                if theme in frame:
                    name = frame[theme]["sha"]
                    tiles.append(Image.open(os.path.join(out, "help", "files", name[:2], f"{name}.webp")).convert("RGB"))
        if not tiles:
            continue
        gap = 12
        width = max(t.width for t in tiles)
        page = Image.new("RGB", (width, sum(t.height for t in tiles) + gap * (len(tiles) - 1)), (128, 128, 128))
        y = 0
        for tile in tiles:
            page.paste(tile, (0, y))
            y += tile.height + gap
        page.save(os.path.join(sheet, f"{key}.png"))


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("only", nargs="*", help="keys or regexes; default every rendered visual")
    parser.add_argument("--out", default=DEFAULT_OUT, help="the data repository checkout")
    parser.add_argument("--sheet", help="also write one PNG per visual here, to look over")
    parser.add_argument("--forget", action="append", default=[], help="take a visual out of the index")
    parser.add_argument("--take", nargs=2, metavar=("KEY", "VIDEO"), help="file a phone recording as a clip")
    parser.add_argument("--dark", help="with --take: the same recording in the dark look")
    parser.add_argument("--stills", nargs="+", metavar="ARG", help="<key> <still|compare|gallery> <label>=<picture>...")
    parser.add_argument("--look", choices=THEMES, default="light", help="with --take or --stills: the look the source was recorded in")
    parser.add_argument("--crop", choices=("keyboard", "diff"), default="keyboard", help="with --stills: how to cut")
    parser.add_argument("--span", nargs=2, type=float, metavar=("START", "END"), help="with --take: seconds of the recording to keep")
    parser.add_argument("--top", type=int, default=0, help="with --take or --stills: source pixels above the keyboard to leave out")
    parser.add_argument("--bottom", type=int, default=0, help="with --take or --stills: source pixels at the foot to leave out")
    args = parser.parse_args()
    if not os.path.isdir(args.out):
        sys.exit(f"{args.out} is not a directory; pass --out <data repository checkout>")

    built = {}
    if os.path.exists(BUILT):
        with open(BUILT) as f:
            built = json.load(f)
    for key in args.forget:
        built.pop(key, None)

    dropped = []
    with tempfile.TemporaryDirectory() as work:
        if args.take:
            light, dark = (args.take[1], args.dark) if args.look == "light" else (None, args.take[1])
            built[args.take[0]] = take(args.take[0], light, dark, args.out, work, args.span, args.top, args.bottom)
        elif args.stills:
            if len(args.stills) < 3 or args.stills[1] not in ("still", "compare", "gallery"):
                sys.exit("--stills <key> <still|compare|gallery> <label>=<picture>...")
            built[args.stills[0]] = stills(
                args.stills[0], args.stills[1], args.stills[2:], args.look, args.crop,
                args.top, args.bottom, args.out, work,
            )
        elif os.path.isdir(RENDERS):
            patterns = [re.compile(p) for p in args.only]
            for key in sorted(os.listdir(RENDERS)):
                if patterns and not any(p.search(key) for p in patterns):
                    continue
                # Filed from a phone: a JVM render of the same setting is the
                # one the phone was asked for because it showed nothing.
                if built.get(key, {}).get("source") == "phone":
                    continue
                visual, why = build_visual(key, args.out, work)
                if visual is None:
                    dropped.append((key, why))
                    built.pop(key, None)
                else:
                    built[key] = visual

    packs = {theme: write_pack(theme, built, args.out) for theme in THEMES}
    write_index(built, packs)
    with open(BUILT, "w") as f:
        json.dump(built, f, indent=1, sort_keys=True)
        f.write("\n")
    if args.sheet:
        contact_sheet(built, args.out, args.sheet)

    for key, why in dropped:
        print(f"no picture  {key}: {why}")
    kinds = {}
    for visual in built.values():
        kinds[visual["kind"]] = kinds.get(visual["kind"], 0) + 1
    print(f"{len(built)} visuals ({', '.join(f'{n} {k}' for k, n in sorted(kinds.items())) or 'none'})")
    for theme in THEMES:
        if packs[theme]:
            print(f"{theme} pack: {packs[theme]['bytes'] / 1e6:.2f} MB")


if __name__ == "__main__":
    main()
