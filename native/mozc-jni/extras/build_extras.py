#!/usr/bin/env python3
"""Builds the additions WM Keyboard bakes into Mozc's open-source dictionary.

Open-source Mozc leaves out what Google Japanese Input has in its internal
build (docs/about_branding.md, data/dictionary_oss/README.txt): the vocabulary
mined from the web, the collocation data and the suggestion filter, the last
two shipped as placeholders. (Postal codes are not missing, whatever that
README says: Mozc's OSS build fetches Japan Post's files itself, see
MODULE.bazel.) This script makes an
open stand-in for each, from sources whose licences allow it to be published
inside mozc.data, and packs them into one archive that build.sh --data applies
to the Mozc checkout before Bazel builds the dataset:

  ut.tsv                 words from the Mozc UT dictionaries (utuhiro78), in
                         Mozc's dictionary format, appended to dictionary00.txt
                         ("extended" dictionary only)
  collocation.txt        word pairs counted in a Leipzig corpus, replacing the
                         placeholder
  suggestion_filter.txt  words never offered as a prediction, replacing the
                         placeholder
  SOURCES.tsv            every input with its URL, SHA-256 and licence

The GPL-licensed UT sources (SKK-JISYO, alt-cannadic) are left out on
purpose: users import those files themselves (see the CJK docs).

  python3 build_extras.py --mozc-src MOZC/src --work DIR \\
      --corpus jpn-jp_web_2020_1M-sentences.txt --out mozc-extras.tar.xz

Needs Python 3.10+, and fugashi with the ipadic package for the collocations
(pip install fugashi ipadic). Downloads go to --work and are reused.
"""

from __future__ import annotations

import argparse
import bz2
import collections
import csv
import hashlib
import html
import io
import re
import sys
import tarfile
import time
import unicodedata
import urllib.request
from pathlib import Path

USER_AGENT = "dictionary-build/1"

# The UT dictionaries this build takes, each at a fixed commit of its
# repository so a rebuild reads the same words. Licences as their READMEs
# state them. The GPL ones (alt-cannadic, skk-jisyo) are not here, nor is
# personal-names: its repository says Apache-2.0 but not where the names came
# from, so nothing shows they are free of GPL data.
UT_SOURCES = [
    # name, commit, licence
    ("jawiki", "cd3c637e2e41042da3d66e6268891d619eb8951f", "CC BY-SA 4.0 (Japanese Wikipedia)"),
    ("sudachidict", "13129ddebe1cb8eabb63feccbe157adec4e1de01", "Apache-2.0 (SudachiDict)"),
    ("place-names", "7e2b4422837846ea2e78d1a34856d95001d5941a", "Public domain (Japan Post)"),
    ("neologd", "d8307abf02b830b185c9320822cffa0d0787c54e", "Apache-2.0 (mecab-ipadic-NEologd)"),
    ("edict2", "8fe8f7918baf513c3d7e243807dfcda2d5c30139", "CC BY-SA 4.0 (EDRDG EDICT2)"),
]

# Japanese Wikipedia's title index of one dump, which ranks the UT words the
# way merge-ut-dictionaries does: a title that many other titles start with
# is a word people use.
JAWIKI_DUMP = "20261101"
JAWIKI_INDEX = (
    f"https://dumps.wikimedia.org/jawiki/{JAWIKI_DUMP}/"
    f"jawiki-{JAWIKI_DUMP}-pages-articles-multistream-index.txt.bz2"
)

# MIT; Sexual.txt and Offensive.txt are taken whole.
INAPPROPRIATE_COMMIT = "e24de6e185135f92c3491ef61931c26905bd3b1f"
INAPPROPRIATE = "https://raw.githubusercontent.com/MosasoM/inappropriate-words-ja/{commit}/{name}"

# Words on those lists that people also use in a plain or medical sense. A
# filtered word is never offered as a completion and ranks lower even when its
# whole reading is typed, so a word with an ordinary use does more harm on the
# list than off it. The data repository's ja_offensive list is not used at
# all: it reads as machine-translated, and holds 女, 王, 曇り and 遅延.
ORDINARY_WORDS = set("""
カス ハゲ デブ バカ アホ ボケ マヌケ ブス クソ ジジイ ババア クソガキ でべそ ぎっちょ 土方 糖質 畜生 池沼 支那
SM SOD 3P NTR Tバック いやらしい おぼこ まんまん むらむら ムラムラ イク イチモツ イメージビデオ エクスタシー カウパー
クスコ コンドーム スワッピング リフレ ハーレム バイアグラ ナンパ ノーパン ペッティング インポテンツ ラブホ ラブホテル
アダルトビデオ 乳房 乳首 体位 個人撮影 催眠 処女 童貞 四十八手 媚薬 円光 座位 放置プレイ 射精 睾丸 陰茎 陰部 陰嚢
陰唇 陰核 陰毛 包茎 仮性包茎 真性包茎 カントン包茎 亀頭 早漏 遅漏 性行為 性交 性欲 性感 愛人 愛撫 発情 種付け 絶倫
緊縛 金玉 放尿 強姦 レイプ 援助交際 近親相姦 成人向け 貝合わせ 鶯の谷渡り 蟻の戸渡り 亀甲縛り
""".split())

# A pair must be seen this often in the corpus to become a collocation.
COLLOCATION_MIN_COUNT = 3

sources: list[tuple[str, str, str, str]] = []


def log(message: str) -> None:
    print(message, file=sys.stderr, flush=True)


def sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as f:
        for block in iter(lambda: f.read(1 << 20), b""):
            digest.update(block)
    return digest.hexdigest()


def fetch(url: str, dest: Path, licence: str) -> Path:
    """Downloads [url] once into [dest] and records it in SOURCES.tsv."""
    if not dest.exists():
        log(f"fetching {url}")
        request = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
        tmp = dest.with_suffix(dest.suffix + ".part")
        for attempt in range(5):
            try:
                with urllib.request.urlopen(request, timeout=120) as response, tmp.open("wb") as out:
                    while chunk := response.read(1 << 20):
                        out.write(chunk)
                break
            except OSError as e:
                if attempt == 4:
                    raise
                log(f"  {e}; retrying")
                time.sleep(10 * (attempt + 1))
        tmp.rename(dest)
    sources.append((dest.name, url, sha256(dest), licence))
    return dest


def normalize(text: str) -> str:
    """merge-ut-dictionaries' normalisation of a written form."""
    return unicodedata.normalize("NFKC", text).replace("~", "〜")


def usable_surface(text: str) -> bool:
    # One character is a kanji Mozc has already; over 25 makes the candidate
    # window too wide (merge-ut-dictionaries' bounds).
    return 2 <= len(text) <= 25


READING = re.compile(r"^[ぁ-ゖー゛゜ゝゞ]+$")
DECORATION = re.compile(r"[!?！？♪☆★♡♥〜~]")


def mozc_entries(mozc_src: Path) -> tuple[set[tuple[str, str]], str]:
    """Every (reading, written form) Mozc already lists, and its id of 名詞,一般."""
    noun_id = None
    with (mozc_src / "data/dictionary_oss/id.def").open(encoding="utf-8") as f:
        for line in f:
            if " 名詞,一般," in line:
                noun_id = line.split(" ", 1)[0]
                break
    if noun_id is None:
        sys.exit("id.def has no 名詞,一般")
    known: set[tuple[str, str]] = set()
    for path in sorted((mozc_src / "data/dictionary_oss").glob("dictionary0*.txt")):
        with path.open(encoding="utf-8") as f:
            for row in csv.reader(f, delimiter="\t", quoting=csv.QUOTE_NONE):
                if len(row) >= 5:
                    known.add((row[0], normalize(row[4])))
    return known, noun_id


def jawiki_hits(index: Path) -> dict[str, int]:
    """How many titles start with each title (capped later), as merge-ut-dictionaries counts."""
    skip = ("ファイル:", "Wikipedia:", "Template:", "Portal:", "Help:", "Category:", "プロジェクト:", "曖昧さ回避")
    titles = set()
    with bz2.open(index, "rt", encoding="utf-8") as f:
        for line in f:
            title = html.unescape(line.rstrip("\n").split(":", 2)[2])
            # "BEST (三浦大知のアルバム)" counts for 三浦大知 too.
            title = title.split(" (")[-1]
            if not usable_surface(title) or title.startswith(skip):
                continue
            titles.add(normalize(title))
    ordered = sorted(titles)
    hits: dict[str, int] = {}
    for i, title in enumerate(ordered):
        count = 1
        while i + count < len(ordered) and count < 31 and ordered[i + count].startswith(title):
            count += 1
        hits[title] = count
    return hits


def cost_for(cost: int, surface: str, hits: int) -> int | None:
    """merge-ut-dictionaries' costs: rarer on Wikipedia, dearer; unknown ASCII dropped."""
    hits = min(hits, 30)
    if surface.isascii():
        return None if hits == 0 else 9000 + cost // 20
    if hits == 0:
        return 9000 + cost // 20
    if hits == 1:
        return 8000 + cost // 20
    return 8000 - hits * 10


def build_ut(mozc_src: Path, work: Path) -> list[str]:
    known, noun_id = mozc_entries(mozc_src)
    log(f"mozc lists {len(known):,} words; 名詞,一般 is id {noun_id}")
    hits = jawiki_hits(fetch(JAWIKI_INDEX, work / f"jawiki-{JAWIKI_DUMP}-index.txt.bz2", "CC BY-SA (Wikipedia titles, used for ranking only)"))
    log(f"jawiki: {len(hits):,} titles")
    best: dict[tuple[str, str], int] = {}
    for name, commit, licence in UT_SOURCES:
        url = f"https://raw.githubusercontent.com/utuhiro78/mozcdic-ut-{name}/{commit}/mozcdic-ut-{name}.txt.bz2"
        path = fetch(url, work / f"mozcdic-ut-{name}.txt.bz2", licence)
        taken = 0
        with bz2.open(path, "rt", encoding="utf-8") as f:
            for row in csv.reader(f, delimiter="\t", quoting=csv.QUOTE_NONE):
                if len(row) != 5:
                    continue
                reading, _, _, cost, surface = row
                surface = normalize(surface)
                if not usable_surface(surface) or not READING.match(reading) or "\t" in surface:
                    continue
                key = (reading, surface)
                if key in known:
                    continue
                seen = hits.get(surface, 0)
                # Titles of songs and shows that nothing else on Wikipedia
                # names (おっパ!!) only crowd short readings' predictions.
                if seen == 0 and DECORATION.search(surface):
                    continue
                adjusted = cost_for(int(cost), surface, seen)
                if adjusted is None:
                    continue
                if key not in best or adjusted < best[key]:
                    best[key] = adjusted
                taken += 1
        log(f"  {name}: {taken:,} rows not in Mozc")
    lines = [f"{reading}\t{noun_id}\t{noun_id}\t{cost}\t{surface}" for (reading, surface), cost in sorted(best.items())]
    log(f"ut: {len(lines):,} words")
    return lines


def build_suggestion_filter(mozc_src: Path, work: Path) -> list[str]:
    words: set[str] = set()
    placeholder = mozc_src / "data/dictionary_oss/suggestion_filter.txt"
    for line in placeholder.read_text(encoding="utf-8").splitlines():
        if line and not line.startswith("#"):
            words.add(line.strip())
    for name in ("Sexual.txt", "Offensive.txt"):
        url = INAPPROPRIATE.format(commit=INAPPROPRIATE_COMMIT, name=name)
        path = fetch(url, work / f"inappropriate-{name}", "MIT (MosasoM/inappropriate-words-ja)")
        words.update(w.strip() for w in path.read_text(encoding="utf-8").splitlines())

    words = {unicodedata.normalize("NFKC", w) for w in words if w and "\t" not in w} - ORDINARY_WORDS
    log(f"suggestion filter: {len(words):,} words")
    return ["# Words never offered as a completion.", *sorted(words)]


# Collocations ----------------------------------------------------------------

CONTENT = {"名詞", "動詞", "形容詞", "副詞", "連体詞", "接頭詞", "感動詞"}
NUMBERS = set("〇一二三四五六七八九十百千万億兆0123456789０１２３４５６７８９")
KANJI = re.compile(r"[㐀-鿿豈-﫿々〆]")
KEEP = re.compile(r"[぀-ヿ㐀-鿿豈-﫿A-Za-z0-9０-９Ａ-Ｚａ-ｚ々〆%％〜～]")


def chunk(tokens: list[tuple[str, str, str, str]]) -> list[tuple[str, str, str]]:
    """
    Splits a tokenised sentence (surface, part of speech, its first
    subdivision, dictionary form) into bunsetsu: the whole surface, the
    content part as written, and the content part with a conjugated last
    word in its dictionary form (振っ → 振る), which is how Mozc's candidate
    for a verb ending the reading spells its content.
    """
    chunks: list[list[tuple[str, str, str, str]]] = []
    for surface, pos, sub, base in tokens:
        if not chunks:
            chunks.append([(surface, pos, sub, base)])
            continue
        _, prev_pos, prev_sub, _ = chunks[-1][-1]
        independent = pos in CONTENT and sub not in ("接尾", "非自立")
        # A content word opens a bunsetsu, except where Mozc keeps one going:
        # after a prefix, inside a compound noun, and する after a サ変 noun.
        joins = (
            prev_pos == "接頭詞"
            or (pos == "名詞" and prev_pos == "名詞")
            or (pos == "動詞" and prev_sub == "サ変接続")
        )
        if independent and not joins:
            chunks.append([])
        chunks[-1].append((surface, pos, sub, base))
    out = []
    for c in chunks:
        whole = "".join(t[0] for t in c)
        content = []
        for token in c:
            if token[1] in ("助詞", "助動詞", "記号"):
                break
            content.append(token)
        written = "".join(t[0] for t in content)
        lemma = written
        if content and content[-1][1] in ("動詞", "形容詞") and content[-1][3] not in ("", "*"):
            lemma = "".join(t[0] for t in content[:-1]) + content[-1][3]
        out.append((whole, written, lemma))
    return out


def normalized_left(text: str) -> str:
    """CollocationUtil::GetNormalizedScript for the left segment: script characters, no numbers."""
    text = "".join(ch for ch in text if KEEP.match(ch) and ch not in NUMBERS)
    return text.replace("％", "%").replace("～", "〜")


def build_collocations(corpus: Path, mozc_src: Path) -> list[str]:
    try:
        import fugashi
        import ipadic
    except ImportError:
        sys.exit("collocations need fugashi and ipadic: pip install fugashi ipadic")
    tagger = fugashi.GenericTagger(ipadic.MECAB_ARGS)
    counts: collections.Counter[str] = collections.Counter()
    sentences = 0
    with corpus.open(encoding="utf-8", errors="replace") as f:
        for line in f:
            text = line.rstrip("\n").split("\t", 1)[-1]
            if not text:
                continue
            sentences += 1
            tokens = []
            for word in tagger(text):
                feature = word.feature
                tokens.append((
                    word.surface,
                    feature[0],
                    feature[1] if len(feature) > 1 else "",
                    feature[6] if len(feature) > 6 else "",
                ))
            chunks = chunk(tokens)
            for (left, _, _), (_, written, lemma) in zip(chunks, chunks[1:]):
                left = normalized_left(left)
                for right in {written, lemma}:
                    if not left or not right or not (KANJI.search(left) or KANJI.search(right)):
                        continue
                    if len(left) > 12 or len(right) > 8:
                        continue
                    counts[left + right] += 1
            if sentences % 100_000 == 0:
                log(f"  {sentences:,} sentences, {len(counts):,} pairs")
    kept = {pair for pair, n in counts.items() if n >= COLLOCATION_MIN_COUNT}
    log(f"collocations: {len(kept):,} pairs seen {COLLOCATION_MIN_COUNT}+ times in {sentences:,} sentences")
    # Mozc's own sample pairs stay: Google picked them by hand.
    placeholder = mozc_src / "data/dictionary_oss/collocation.txt"
    kept.update(line.strip() for line in placeholder.read_text(encoding="utf-8").splitlines() if line.strip())
    return sorted(kept)


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--mozc-src", type=Path, required=True, help="the src/ directory of a Mozc checkout at build.sh's tag")
    parser.add_argument("--work", type=Path, required=True, help="where downloads are kept")
    parser.add_argument("--corpus", type=Path, required=True, help="a Leipzig Corpora Collection *-sentences.txt")
    parser.add_argument("--corpus-url", default="https://downloads.wortschatz-leipzig.de/corpora/jpn-jp_web_2020_1M.tar.gz")
    parser.add_argument("--out", type=Path, required=True)
    args = parser.parse_args()
    args.work.mkdir(parents=True, exist_ok=True)
    mozc_src = args.mozc_src.resolve()

    files = {
        "ut.tsv": build_ut(mozc_src, args.work),
        "suggestion_filter.txt": build_suggestion_filter(mozc_src, args.work),
        "collocation.txt": build_collocations(args.corpus, mozc_src),
    }
    sources.append((args.corpus.name, args.corpus_url, sha256(args.corpus), "CC BY 4.0 (Leipzig Corpora Collection)"))
    files["SOURCES.tsv"] = ["file\turl\tsha256\tlicence", *("\t".join(s) for s in sources)]

    # Fixed member order, times and owners, so the same inputs make the same archive.
    with tarfile.open(args.out, "w:xz", preset=9) as tar:
        for name in sorted(files):
            data = ("\n".join(files[name]) + "\n").encode("utf-8")
            info = tarfile.TarInfo(name)
            info.size = len(data)
            info.mtime = 0
            info.mode = 0o644
            tar.addfile(info, io.BytesIO(data))
    log(f"{args.out}: {args.out.stat().st_size:,} bytes, sha256 {sha256(args.out)}")


if __name__ == "__main__":
    main()
